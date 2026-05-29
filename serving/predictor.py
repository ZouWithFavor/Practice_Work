import numpy as np
import torch
from sklearn.manifold import TSNE

from data.Preprocess import (
    build_node_metadata,
    build_path_length_map,
    build_tree_adjacency_from_nodes,
    clean_doc,
    extract_usr_attributes,
    load_source_tokenizer,
    normalize_user_features,
    post_id_str,
    time_stamp,
    tokenize_source_text,
)
from serving.artifacts import load_serving_artifact
from serving.runtime import DEVICE, amp_autocast, build_model, label_name


def average_attention(*vectors):
    valid_vectors = [np.asarray(vector, dtype=np.float64) for vector in vectors if len(vector)]
    if not valid_vectors:
        return np.zeros(0, dtype=np.float64)
    if len(valid_vectors) == 1:
        return valid_vectors[0]
    return np.mean(np.stack(valid_vectors, axis=0), axis=0)


def distribute_window_attention(window_attention, num_nodes, window_size):
    if num_nodes <= 0:
        return np.zeros(0, dtype=np.float64)
    if len(window_attention) == 0:
        return np.zeros(num_nodes, dtype=np.float64)

    node_scores = np.zeros(num_nodes, dtype=np.float64)
    node_counts = np.zeros(num_nodes, dtype=np.float64)
    for start_index, score in enumerate(window_attention):
        end_index = min(start_index + window_size, num_nodes)
        node_scores[start_index:end_index] += score
        node_counts[start_index:end_index] += 1.0

    node_counts[node_counts == 0.0] = 1.0
    return node_scores / node_counts


def truncate_preview(text, limit=120):
    clean_text = " ".join(str(text or "").split())
    if len(clean_text) <= limit:
        return clean_text
    return clean_text[: limit - 3] + "..."


def _stringify_number(value, fallback):
    if value is None:
        return fallback
    return str(value)


def normalize_projection_axis(values):
    values = np.asarray(values, dtype=np.float64)
    if values.size == 0:
        return values

    min_value = float(np.min(values))
    max_value = float(np.max(values))
    if np.isclose(max_value, min_value):
        return np.full(values.shape, 0.5, dtype=np.float64)

    return (values - min_value) / (max_value - min_value)


def fallback_projection(feature_array):
    feature_array = np.asarray(feature_array, dtype=np.float64)
    if feature_array.ndim == 1:
        feature_array = feature_array.reshape(-1, 1)

    num_nodes = len(feature_array)
    if num_nodes == 0:
        return np.zeros((0, 2), dtype=np.float64)
    if num_nodes == 1:
        return np.array([[0.5, 0.5]], dtype=np.float64)
    if num_nodes == 2:
        return np.array([[0.25, 0.5], [0.75, 0.5]], dtype=np.float64)

    centered = feature_array - np.mean(feature_array, axis=0, keepdims=True)
    if centered.shape[1] == 0 or np.allclose(centered, 0.0):
        angles = np.linspace(0.0, 2.0 * np.pi, num_nodes, endpoint=False)
        coordinates = np.stack((np.cos(angles), np.sin(angles)), axis=1)
    else:
        try:
            _, _, right_vectors = np.linalg.svd(centered, full_matrices=False)
            basis = right_vectors[: min(2, right_vectors.shape[0])].T
            coordinates = centered @ basis
        except np.linalg.LinAlgError:
            coordinates = np.column_stack(
                (
                    np.arange(num_nodes, dtype=np.float64),
                    np.linspace(0.0, 1.0, num_nodes, dtype=np.float64),
                )
            )
        if coordinates.shape[1] == 1:
            coordinates = np.column_stack(
                (
                    coordinates[:, 0],
                    np.linspace(-1.0, 1.0, num_nodes, dtype=np.float64),
                )
            )

    return np.column_stack(
        (
            normalize_projection_axis(coordinates[:, 0]),
            normalize_projection_axis(coordinates[:, 1]),
        )
    )


def build_node_payload(position, node_meta, attention, rank=None):
    return {
        "rank": rank,
        "position": int(position),
        "screen_name": node_meta.get("screen_name") or node_meta.get("display_name") or f"user_{position}",
        "display_name": node_meta.get("display_name") or "",
        "path_length": int(node_meta.get("path_length", 0)),
        "is_source_post": bool(node_meta.get("is_source_post", False)),
        "post_preview": truncate_preview(node_meta.get("text") or ""),
        "attention": float(attention),
        "verified": bool(node_meta.get("verified", False)),
    }


def build_projection_points(node_meta_list, normalized_user_array, user_attention):
    num_nodes = len(node_meta_list)
    if num_nodes == 0:
        return []

    feature_array = np.asarray(normalized_user_array[:num_nodes], dtype=np.float64)
    if feature_array.ndim == 1:
        feature_array = feature_array.reshape(-1, 1)

    attention_array = np.asarray(user_attention[:num_nodes], dtype=np.float64) if len(user_attention) else np.zeros(num_nodes, dtype=np.float64)
    attention_feature = attention_array.reshape(num_nodes, 1)
    if feature_array.size == 0:
        feature_array = attention_feature
    else:
        feature_array = np.concatenate((feature_array, attention_feature), axis=1)

    coordinates = fallback_projection(feature_array)
    if num_nodes >= 3 and not np.allclose(feature_array, feature_array[0]):
        perplexity = max(2.0, min(30.0, float(num_nodes - 1)))
        try:
            tsne_coordinates = TSNE(
                n_components=2,
                init="pca",
                learning_rate=200.0,
                perplexity=perplexity,
                random_state=42,
            ).fit_transform(feature_array)
            coordinates = np.column_stack(
                (
                    normalize_projection_axis(tsne_coordinates[:, 0]),
                    normalize_projection_axis(tsne_coordinates[:, 1]),
                )
            )
        except Exception:
            coordinates = fallback_projection(feature_array)

    projection_points = []
    for node_index, node_meta in enumerate(node_meta_list):
        point = build_node_payload(
            position=node_index + 1,
            node_meta=node_meta,
            attention=attention_array[node_index] if len(attention_array) else 0.0,
        )
        point["x"] = float(coordinates[node_index, 0])
        point["y"] = float(coordinates[node_index, 1])
        projection_points.append(point)

    return projection_points


def build_propagation_graph(node_meta_list, user_attention):
    graph_nodes = []
    position_by_post_id = {}
    source_position = None

    for node_index, node_meta in enumerate(node_meta_list):
        position = node_index + 1
        current_post_id = node_meta.get("post_id") or f"post_{position}"
        position_by_post_id[current_post_id] = position
        graph_node = build_node_payload(
            position=position,
            node_meta=node_meta,
            attention=user_attention[node_index] if len(user_attention) else 0.0,
        )
        graph_nodes.append(graph_node)
        if graph_node["is_source_post"]:
            source_position = position

    graph_edges = []
    for node_index, node_meta in enumerate(node_meta_list):
        target_position = node_index + 1
        if graph_nodes[node_index]["is_source_post"]:
            continue

        parent_position = position_by_post_id.get(node_meta.get("parent_post_id"))
        if parent_position is None:
            parent_position = source_position
        if parent_position is None or parent_position == target_position:
            continue

        graph_edges.append(
            {
                "source_position": int(parent_position),
                "target_position": int(target_position),
            }
        )

    return {
        "nodes": graph_nodes,
        "edges": graph_edges,
        "max_path_length": max((node["path_length"] for node in graph_nodes), default=0),
    }


def sanitize_user(raw_user):
    raw_user = raw_user or {}
    return {
        "screen_name": raw_user.get("screen_name") or "",
        "name": raw_user.get("name") or "",
        "description": raw_user.get("description") or "",
        "followers_count": int(raw_user.get("followers_count", 0) or 0),
        "friends_count": int(raw_user.get("friends_count", 0) or 0),
        "statuses_count": int(raw_user.get("statuses_count", 0) or 0),
        "verified": bool(raw_user.get("verified", False)),
        "geo_enabled": bool(raw_user.get("geo_enabled", False)),
        "created_at": raw_user.get("created_at") or "Thu Jan 01 00:00:00 +0000 1970",
    }


def sanitize_post(raw_post, fallback_post_id):
    sanitized_user = sanitize_user(raw_post.get("user"))
    created_at = raw_post.get("created_at") or "Thu Jan 01 00:00:00 +0000 1970"
    post_id = _stringify_number(raw_post.get("id_str") or raw_post.get("id"), fallback_post_id)
    parent_id = raw_post.get("in_reply_to_status_id_str")
    if parent_id is None and raw_post.get("in_reply_to_status_id") is not None:
        parent_id = str(raw_post["in_reply_to_status_id"])

    return {
        "id_str": post_id,
        "id": post_id,
        "text": clean_doc(raw_post.get("text")),
        "created_at": created_at,
        "in_reply_to_status_id_str": parent_id,
        "in_reply_to_status_id": parent_id,
        "user": sanitized_user,
    }


def assemble_posts(payload):
    if payload.get("posts"):
        posts = payload["posts"]
    else:
        source_post = payload.get("source_post")
        if source_post is None:
            raise ValueError("Request must include either `posts` or `source_post`.")
        propagation_posts = payload.get("propagation_posts", [])
        posts = [source_post] + list(propagation_posts)

    if not posts:
        raise ValueError("At least one post is required for prediction.")

    sanitized_posts = [sanitize_post(post, fallback_post_id=f"post_{index + 1}") for index, post in enumerate(posts)]
    sanitized_posts[0]["in_reply_to_status_id_str"] = None
    sanitized_posts[0]["in_reply_to_status_id"] = None

    source_id = sanitized_posts[0]["id_str"]
    for index in range(1, len(sanitized_posts)):
        if not sanitized_posts[index]["in_reply_to_status_id_str"]:
            sanitized_posts[index]["in_reply_to_status_id_str"] = source_id
            sanitized_posts[index]["in_reply_to_status_id"] = source_id

    return sanitized_posts


class GCANServingPredictor:
    def __init__(self, artifact_path):
        artifact_payload = load_serving_artifact(artifact_path)
        self.artifact_path = artifact_path
        self.metadata = artifact_payload.get("metadata", {})
        self.vectorizer = artifact_payload.get("vectorizer")
        self.user_feature_stats = artifact_payload["user_feature_stats"]
        self.config = artifact_payload["config"]
        self.text_encoder_type = self.config.get("text_encoder_type", "count_gru")
        self.source_tokenizer = (
            load_source_tokenizer(self.config.get("bert_model_name", "bert-base-chinese"))
            if self.text_encoder_type == "bert"
            else None
        )
        self.label_map = {
            int(key): value for key, value in artifact_payload["config"].get("label_map", {0: "rumour", 1: "non-rumour"}).items()
        }
        self.model = build_model(
            source_vocab_dim=self.config["source_vocab_dim"],
            user_feature_dim=self.config["user_feature_dim"],
            model_dim=self.config["model_dim"],
            cnn_filter_size=self.config["cnn_filter_size"],
            text_encoder_type=self.text_encoder_type,
            bert_model_name=self.config.get("bert_model_name", "bert-base-chinese"),
            fine_tune_bert=bool(self.config.get("fine_tune_bert", False)),
        )
        self.model.load_state_dict(artifact_payload["model_state_dict"])
        self.model.eval()

    def _build_single_sample(self, payload):
        posts = assemble_posts(payload)
        sample_id = payload.get("event_id") or post_id_str(posts[0]) or "event_1"
        source_post_time = time_stamp(posts[0]["created_at"])
        path_length_map = build_path_length_map(posts)

        user_info = []
        node_info = []
        for index, post in enumerate(posts):
            current_post_id = post_id_str(post)
            path_length = path_length_map.get(current_post_id, 0)
            user_info.append(
                extract_usr_attributes(
                    post,
                    source_post_time,
                    path_length,
                )
            )
            node_info.append(
                build_node_metadata(
                    post,
                    source_post_time,
                    path_length,
                    is_source_post=index == 0,
                )
            )

        return {
            "sample_id": sample_id,
            "source_text": clean_doc(posts[0].get("text")),
            "user_info": user_info,
            "nodes": node_info,
        }

    def _build_source_inputs(self, source_text):
        source_length = self.config["source_length"]
        if self.text_encoder_type == "bert":
            tokenized = tokenize_source_text(
                source_text,
                tokenizer=self.source_tokenizer,
                max_length=source_length,
            )
            return {
                "source_inputs": {
                    "input_ids": torch.from_numpy(tokenized["input_ids"]).unsqueeze(0).to(DEVICE),
                    "attention_mask": torch.from_numpy(tokenized["attention_mask"]).unsqueeze(0).to(DEVICE),
                },
                "source_tokens": tokenized["tokens"],
                "actual_source_length": tokenized["actual_length"],
            }

        source_tokens = source_text.split()
        truncated_source_tokens = source_tokens[:source_length]
        if source_tokens:
            source_rep = self.vectorizer.transform(source_tokens).toarray().astype(np.float32)
        else:
            source_rep = np.zeros((0, self.config["source_vocab_dim"]), dtype=np.float32)

        actual_source_length = min(len(source_rep), source_length)
        attention_mask = np.zeros(source_length, dtype=np.int64)
        attention_mask[:actual_source_length] = 1
        if len(source_rep) >= source_length:
            source_rep = source_rep[:source_length]
        else:
            zero_pad = np.zeros((source_length - len(source_rep), self.config["source_vocab_dim"]), dtype=np.float32)
            source_rep = np.concatenate((source_rep, zero_pad), axis=0)

        return {
            "source_inputs": {
                "features": torch.from_numpy(source_rep).unsqueeze(0).to(DEVICE),
                "attention_mask": torch.from_numpy(attention_mask).unsqueeze(0).to(DEVICE),
            },
            "source_tokens": truncated_source_tokens,
            "actual_source_length": actual_source_length,
        }

    def _build_model_inputs(self, sample):
        user_length = self.config["user_length"]
        source_payload = self._build_source_inputs(sample["source_text"])

        user_array = np.asarray(sample["user_info"], dtype=np.float32)
        user_array = normalize_user_features(user_array, self.user_feature_stats)
        actual_user_length = min(len(user_array), user_length)
        user_mask = np.zeros(user_length, dtype=np.float32)
        user_mask[:actual_user_length] = 1.0

        if len(user_array) == 0:
            padded_user_array = np.zeros((user_length, self.config["user_feature_dim"]), dtype=np.float32)
        elif len(user_array) >= user_length:
            padded_user_array = user_array[:user_length]
        else:
            zero_pad = np.zeros((user_length - len(user_array), self.config["user_feature_dim"]), dtype=np.float32)
            padded_user_array = np.concatenate((user_array, zero_pad), axis=0)

        tree_adj = build_tree_adjacency_from_nodes(sample["nodes"], user_length)

        return {
            "source_inputs": source_payload["source_inputs"],
            "source_tokens": source_payload["source_tokens"],
            "actual_source_length": source_payload["actual_source_length"],
            "user_tensor": torch.from_numpy(padded_user_array).unsqueeze(0).to(DEVICE),
            "tree_adj_tensor": torch.from_numpy(tree_adj).unsqueeze(0).to(DEVICE),
            "user_mask_tensor": torch.from_numpy(user_mask).unsqueeze(0).to(DEVICE),
            "actual_user_length": actual_user_length,
            "node_meta_list": list(sample["nodes"])[:user_length],
            "normalized_user_array": user_array[:user_length],
        }

    def predict(self, payload, include_explanation=True, top_k=8):
        if top_k <= 0:
            raise ValueError("top_k must be greater than 0.")

        sample = self._build_single_sample(payload)
        model_inputs = self._build_model_inputs(sample)

        with torch.no_grad():
            if include_explanation:
                with amp_autocast():
                    logits, attention = self.model(
                        model_inputs["source_inputs"],
                        model_inputs["user_tensor"],
                        tree_adj_batch=model_inputs["tree_adj_tensor"],
                        user_mask=model_inputs["user_mask_tensor"],
                        return_attention=True,
                    )
            else:
                with amp_autocast():
                    logits = self.model(
                        model_inputs["source_inputs"],
                        model_inputs["user_tensor"],
                        tree_adj_batch=model_inputs["tree_adj_tensor"],
                        user_mask=model_inputs["user_mask_tensor"],
                    )
                attention = None

        probabilities = torch.softmax(logits.float(), dim=1)[0].detach().cpu().numpy()
        predicted_label = int(np.argmax(probabilities))
        response = {
            "event_id": sample["sample_id"],
            "label": label_name(predicted_label, self.label_map),
            "label_id": predicted_label,
            "confidence": float(probabilities[predicted_label]),
            "probabilities": {
                label_name(index, self.label_map): float(probability)
                for index, probability in enumerate(probabilities.tolist())
            },
            "artifact_path": self.artifact_path,
            "model_language": self.metadata.get("model_language", "en"),
        }

        if not include_explanation:
            return response

        source_length = model_inputs["actual_source_length"]
        user_length = model_inputs["actual_user_length"]
        source_tokens = model_inputs["source_tokens"][:source_length]
        node_meta_list = model_inputs["node_meta_list"][:user_length]

        source_gcn_attention = attention["source_gcn_attention"][0, 0, :source_length].detach().cpu().numpy()
        source_cnn_attention = attention["source_cnn_attention"][0, 0, :source_length].detach().cpu().numpy()
        user_gcn_attention = attention["user_gcn_attention"][0, 0, :user_length].detach().cpu().numpy()
        valid_window_count = max(user_length - self.config["cnn_filter_size"] + 1, 0)
        user_cnn_window_attention = attention["user_cnn_attention"][0, 0, :valid_window_count].detach().cpu().numpy()
        user_cnn_attention = distribute_window_attention(
            user_cnn_window_attention,
            user_length,
            self.config["cnn_filter_size"],
        )

        source_attention = average_attention(source_gcn_attention, source_cnn_attention)
        user_attention = average_attention(user_gcn_attention, user_cnn_attention)

        source_attention_tokens = []
        for token_index, token in enumerate(source_tokens):
            source_attention_tokens.append(
                {
                    "position": token_index + 1,
                    "token": token,
                    "attention": float(source_attention[token_index]) if len(source_attention) else 0.0,
                }
            )

        top_word_indices = np.argsort(-source_attention)[: min(top_k, len(source_attention))] if len(source_attention) else []
        top_words = [
            {
                "rank": rank,
                **source_attention_tokens[int(token_index)],
            }
            for rank, token_index in enumerate(top_word_indices, start=1)
        ]

        normalized_user_array = model_inputs["normalized_user_array"][:user_length]
        propagation_nodes = [
            build_node_payload(
                position=node_index + 1,
                node_meta=node_meta,
                attention=float(user_attention[node_index]) if len(user_attention) else 0.0,
            )
            for node_index, node_meta in enumerate(node_meta_list)
        ]
        top_nodes = sorted(propagation_nodes, key=lambda item: item["attention"], reverse=True)[:top_k]
        for rank, node in enumerate(top_nodes, start=1):
            node["rank"] = rank

        response["explanation"] = {
            "source_text": sample["source_text"],
            "source_attention_tokens": source_attention_tokens,
            "top_words": top_words,
            "top_nodes": top_nodes,
            "projection_points": build_projection_points(node_meta_list, normalized_user_array, user_attention),
            "propagation_graph": build_propagation_graph(node_meta_list, user_attention),
            "total_nodes": int(user_length),
            "top_k": int(top_k),
        }
        return response

    def predict_batch(self, payloads, include_explanation=False, top_k=8):
        return [self.predict(payload, include_explanation=include_explanation, top_k=top_k) for payload in payloads]
