import json
import os
from datetime import datetime, timezone
from functools import lru_cache

import numpy as np
import torch
from sklearn.feature_extraction.text import CountVectorizer
from torch.utils.data import Dataset

from dependency_hints import build_missing_dependency_message

TWITTER_TIME_FORMAT = "%a %b %d %H:%M:%S %z %Y"
FALLBACK_TIME_FORMATS = (
    "%Y-%m-%d %H:%M:%S",
    "%Y/%m/%d %H:%M:%S",
    "%Y-%m-%d",
    "%Y/%m/%d",
)
USER_BINARY_FEATURE_INDICES = (6, 7)
USER_LOG1P_FEATURE_INDICES = (2, 3, 4, 5, 8, 9)
USER_STANDARDIZE_FEATURE_INDICES = (0, 1, 2, 3, 4, 5, 8, 9)
DEFAULT_MODEL_LANGUAGE = os.getenv("GCAN_MODEL_LANGUAGE", "en").strip().lower() or "en"
DEFAULT_TEXT_ENCODER_TYPE = os.getenv("GCAN_TEXT_ENCODER_TYPE", "bert").strip().lower() or "bert"
DEFAULT_BERT_MODEL_NAME = os.getenv(
    "GCAN_BERT_MODEL_NAME",
    "bert-base-chinese" if DEFAULT_MODEL_LANGUAGE == "zh" else "bert-base-uncased",
).strip() or ("bert-base-chinese" if DEFAULT_MODEL_LANGUAGE == "zh" else "bert-base-uncased")


def ensure_hf_cache_dir():
    hf_home = os.getenv("HF_HOME")
    if not hf_home:
        hf_home = os.path.abspath(os.path.join(".runtime", "hf-home"))
        os.environ["HF_HOME"] = hf_home
    os.environ.setdefault("HF_HUB_DISABLE_SYMLINKS_WARNING", "1")
    os.environ.setdefault("HF_ENDPOINT", os.getenv("GCAN_HF_ENDPOINT", "https://hf-mirror.com"))
    os.makedirs(hf_home, exist_ok=True)
    return hf_home


def time_stamp(time_str):
    if not time_str:
        return 0
    for fmt in (TWITTER_TIME_FORMAT, *FALLBACK_TIME_FORMATS):
        try:
            parsed = datetime.strptime(time_str, fmt)
            if parsed.tzinfo is None:
                parsed = parsed.replace(tzinfo=timezone.utc)
            return int(parsed.timestamp())
        except ValueError:
            continue
    return 0


def count_words(text):
    if not text:
        return 0
    return len(str(text).split())


def post_id_str(post_dict):
    post_id = post_dict.get("id_str")
    if post_id is not None:
        return str(post_id)
    post_id = post_dict.get("id")
    if post_id is not None:
        return str(post_id)
    return None


def parent_post_id(post_dict):
    parent_id = post_dict.get("in_reply_to_status_id_str")
    if parent_id is not None:
        return str(parent_id)
    parent_id = post_dict.get("in_reply_to_status_id")
    if parent_id is not None:
        return str(parent_id)
    return None


def build_path_length_map(sample):
    # PHEME stores reply chains instead of native retweet paths, so we recover
    # the observed depth from the source post through parent pointers.
    if not sample:
        return {}

    root_id = post_id_str(sample[0])
    parent_by_id = {}
    for post in sample:
        current_id = post_id_str(post)
        if current_id is None:
            continue
        parent_by_id[current_id] = parent_post_id(post)

    path_lengths = {}

    def resolve_depth(node_id, visiting=None):
        if node_id in path_lengths:
            return path_lengths[node_id]
        if node_id == root_id:
            path_lengths[node_id] = 0
            return 0

        if visiting is None:
            visiting = set()
        if node_id in visiting:
            path_lengths[node_id] = 1
            return 1

        visiting.add(node_id)
        parent_id = parent_by_id.get(node_id)
        if parent_id is None or parent_id == root_id:
            depth = 1
        elif parent_id in parent_by_id:
            depth = resolve_depth(parent_id, visiting) + 1
        else:
            depth = 1
        visiting.remove(node_id)

        path_lengths[node_id] = depth
        return depth

    for node_id in parent_by_id:
        resolve_depth(node_id)
    return path_lengths


def clean_doc(doc):
    if doc is None:
        return ""
    return " ".join(str(doc).split())


@lru_cache(maxsize=4)
def load_source_tokenizer(model_name=DEFAULT_BERT_MODEL_NAME):
    ensure_hf_cache_dir()
    try:
        from transformers import AutoTokenizer
    except ImportError as exc:
        message = build_missing_dependency_message("transformers")
        raise ImportError(
            "transformers is required for the BERT text encoder.\n"
            f"{message}"
        ) from exc

    return AutoTokenizer.from_pretrained(model_name)


def build_source_tokenizer(model_name=DEFAULT_BERT_MODEL_NAME):
    # Keep the old training entrypoint working after the tokenizer helper was renamed.
    return load_source_tokenizer(model_name)


def tokenize_source_text(text, tokenizer=None, max_length=64):
    clean_text = clean_doc(text)
    if tokenizer is None:
        tokens = clean_text.split()
        truncated_tokens = tokens[:max_length]
        actual_length = min(len(truncated_tokens), max_length)
        return {
            "tokens": truncated_tokens,
            "actual_length": actual_length,
        }

    tokens = tokenizer.tokenize(clean_text)
    truncated_tokens = tokens[:max_length]
    token_ids = tokenizer.convert_tokens_to_ids(truncated_tokens)
    actual_length = min(len(token_ids), max_length)
    pad_id = tokenizer.pad_token_id
    if pad_id is None:
        pad_id = tokenizer.convert_tokens_to_ids(tokenizer.unk_token or "[UNK]")

    padded_ids = token_ids + [pad_id] * (max_length - len(token_ids))
    attention_mask = [1] * len(token_ids) + [0] * (max_length - len(token_ids))
    return {
        "tokens": truncated_tokens,
        "input_ids": np.asarray(padded_ids, dtype=np.int64),
        "attention_mask": np.asarray(attention_mask, dtype=np.int64),
        "actual_length": actual_length,
    }


def build_tree_adjacency_from_nodes(node_meta_list, user_length):
    adjacency = np.zeros((user_length, user_length), dtype=np.float32)
    if not node_meta_list or user_length <= 1:
        return adjacency

    truncated_nodes = list(node_meta_list)[:user_length]
    actual_length = len(truncated_nodes)
    position_by_post_id = {}
    source_position = 0

    for index, node_meta in enumerate(truncated_nodes):
        post_id = node_meta.get("post_id") or f"post_{index + 1}"
        position_by_post_id[post_id] = index
        if node_meta.get("is_source_post"):
            source_position = index

    for index, node_meta in enumerate(truncated_nodes):
        if index == source_position:
            continue
        parent_position = position_by_post_id.get(node_meta.get("parent_post_id"))
        if parent_position is None:
            parent_position = source_position
        if parent_position == index:
            continue
        adjacency[parent_position, index] = 1.0
        adjacency[index, parent_position] = 1.0

    if actual_length > 1 and not np.any(adjacency[:actual_length, :actual_length]):
        for index in range(actual_length):
            if index == source_position:
                continue
            adjacency[source_position, index] = 1.0
            adjacency[index, source_position] = 1.0

    return adjacency


path = os.getenv("GCAN_PROJECT_DATA_DIR", "project-data/")
train_data_path = os.getenv("GCAN_TRAIN_FILE", "train.data.jsonl")
dev_data_path = os.getenv("GCAN_DEV_FILE", "dev.data.jsonl")
test_data_path = os.getenv("GCAN_TEST_FILE", "test.data.jsonl")
label_data_path = os.getenv("GCAN_LABEL_FILE", "PHEME_label.json")


def _load_sorted_split(file_path):
    split_data = []
    with open(file_path, "r", encoding="utf-8") as reader:
        for raw_line in reader:
            raw_line = raw_line.strip()
            if not raw_line:
                continue
            split_data.append(json.loads(raw_line))

    for idx in range(len(split_data)):
        split_data[idx] = sorted(split_data[idx], key=lambda tree_node: time_stamp(tree_node["created_at"]))
    return split_data


def load_fixed_split_data(path, train_data_path, dev_data_path, test_data_path, label_path=None):
    label_path = label_path or label_data_path
    train_data = _load_sorted_split(os.path.join(path, train_data_path))
    print("length of traininig data:", len(train_data))

    dev_data = _load_sorted_split(os.path.join(path, dev_data_path))
    print("length of devolop data: ", len(dev_data))

    test_data = _load_sorted_split(os.path.join(path, test_data_path))
    print("length of test data: ", len(test_data))

    with open(os.path.join(path, label_path), encoding="utf-8") as f:
        PHEME_label = json.load(f)

    return train_data, dev_data, test_data, PHEME_label


def load_sort_data(path, train_data_path, dev_data_path, test_data_path):
    train_data, dev_data, test_data, PHEME_label = load_fixed_split_data(
        path,
        train_data_path,
        dev_data_path,
        test_data_path,
    )

    PHEME = train_data + dev_data + test_data
    print("length of whole data: ", len(PHEME))

    return PHEME, PHEME_label


def large_diffsuion_filter(PHEME, PHEME_label, diffuse_size):
    # The diffusions in PHEME can be very small, lets select those with larger diffusion size.
    mini_PHEME = []
    mini_PHEME_label = []

    for sample in PHEME:
        if len(sample) >= diffuse_size:
            mini_PHEME.append(sample)
            if PHEME_label[sample[0]["id_str"]] == "rumour":
                mini_PHEME_label.append(0)
            else:
                mini_PHEME_label.append(1)
    assert len(mini_PHEME) == len(mini_PHEME_label)
    print("number of rumors: ", len([i for i in mini_PHEME_label if i == 0]), "over all samples: ", len(mini_PHEME))
    return mini_PHEME, mini_PHEME_label


def extract_usr_attributes(post_dict, source_post_time, path_length):
    user_dict = post_dict["user"]
    reply_post_time = time_stamp(post_dict["created_at"])
    account_created_time = time_stamp(user_dict.get("created_at"))

    # The feature set follows Section 4.1 of the GCAN paper as closely as the
    # available PHEME fields allow.
    return [
        count_words(user_dict.get("description")),
        count_words(user_dict.get("screen_name")),
        user_dict.get("followers_count", 0),
        user_dict.get("friends_count", 0),
        user_dict.get("statuses_count", 0),
        max(0, reply_post_time - account_created_time),
        1 if user_dict.get("verified") else 0,
        1 if user_dict.get("geo_enabled") else 0,
        max(0, reply_post_time - source_post_time),
        path_length,
    ]


def build_node_metadata(post_dict, source_post_time, path_length, is_source_post):
    user_dict = post_dict.get("user", {})
    reply_post_time = time_stamp(post_dict.get("created_at"))
    return {
        "post_id": post_id_str(post_dict),
        "parent_post_id": parent_post_id(post_dict),
        "screen_name": user_dict.get("screen_name") or "",
        "display_name": user_dict.get("name") or "",
        "text": clean_doc(post_dict.get("text")),
        "created_at": post_dict.get("created_at") or "",
        "path_length": int(path_length),
        "is_source_post": bool(is_source_post),
        "verified": bool(user_dict.get("verified")),
        "geo_enabled": bool(user_dict.get("geo_enabled")),
        "followers_count": int(user_dict.get("followers_count", 0) or 0),
        "friends_count": int(user_dict.get("friends_count", 0) or 0),
        "time_since_source": int(max(0, reply_post_time - source_post_time)),
    }


def collect_dataset(mini_PHEME, mini_PHEME_label):
    mini_data = []
    for idx in range(len(mini_PHEME)):
        sample = mini_PHEME[idx]
        cur_dict = {}
        cur_dict["source_text"] = sample[0]["text"]
        cur_dict["sample_id"] = post_id_str(sample[0])
        user_info = []
        node_info = []
        source_post_time = time_stamp(sample[0]["created_at"])
        path_length_map = build_path_length_map(sample)
        for post_idx, post in enumerate(sample):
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
                    is_source_post=post_idx == 0,
                )
            )
        cur_dict["user_info"] = user_info
        cur_dict["nodes"] = node_info
        cur_dict["y"] = mini_PHEME_label[idx]
        mini_data.append(cur_dict)

    assert len(mini_data) == len(mini_PHEME)
    for sam_dict in mini_data:
        sam_dict["source_text"] = clean_doc(sam_dict["source_text"])

    return mini_data


def build_source_vectorizer(train_samples):
    train_texts = [sample["source_text"] for sample in train_samples if sample["source_text"]]
    vectorizer = CountVectorizer()
    if train_texts:
        vectorizer.fit(train_texts)
    else:
        vectorizer.fit(["placeholder"])
    return vectorizer


def _apply_user_feature_transforms(user_array):
    transformed = np.asarray(user_array, dtype=np.float32).copy()
    if transformed.size == 0:
        return transformed

    transformed[:, USER_LOG1P_FEATURE_INDICES] = np.log1p(
        np.clip(transformed[:, USER_LOG1P_FEATURE_INDICES], a_min=0.0, a_max=None)
    )
    return transformed


def fit_user_feature_stats(train_samples):
    user_arrays = [
        np.asarray(sample["user_info"], dtype=np.float32)
        for sample in train_samples
        if sample["user_info"]
    ]
    if not user_arrays:
        return {
            "mean": np.zeros(10, dtype=np.float32),
            "std": np.ones(10, dtype=np.float32),
        }

    stacked_user_features = np.concatenate(user_arrays, axis=0)
    transformed_user_features = _apply_user_feature_transforms(stacked_user_features)
    feature_dim = transformed_user_features.shape[1]

    mean = np.zeros(feature_dim, dtype=np.float32)
    std = np.ones(feature_dim, dtype=np.float32)
    mean[list(USER_STANDARDIZE_FEATURE_INDICES)] = transformed_user_features[:, USER_STANDARDIZE_FEATURE_INDICES].mean(axis=0)
    std[list(USER_STANDARDIZE_FEATURE_INDICES)] = transformed_user_features[:, USER_STANDARDIZE_FEATURE_INDICES].std(axis=0)
    std[std < 1e-6] = 1.0
    return {"mean": mean, "std": std}


def normalize_user_features(user_array, user_feature_stats):
    transformed = _apply_user_feature_transforms(user_array)
    if transformed.size == 0:
        return transformed.astype(np.float32)

    normalized = (transformed - user_feature_stats["mean"]) / user_feature_stats["std"]
    normalized[:, USER_BINARY_FEATURE_INDICES] = transformed[:, USER_BINARY_FEATURE_INDICES]
    return normalized.astype(np.float32)


class PHEME_Dataset(Dataset):
    def __init__(
        self,
        pheme_data,
        Count_Vectorizer=None,
        user_feature_stats=None,
        user_length=40,
        source_length=40,
        source_tokenizer=None,
        text_encoder_type=DEFAULT_TEXT_ENCODER_TYPE,
    ):
        self.raw_data = pheme_data
        self.user_length = user_length
        self.source_length = source_length
        self.vectorizer = Count_Vectorizer
        self.source_tokenizer = source_tokenizer
        self.text_encoder_type = (text_encoder_type or DEFAULT_TEXT_ENCODER_TYPE).strip().lower()
        self.source_vocab_size = 0 if self.vectorizer is None else len(self.vectorizer.vocabulary_)
        self.user_feature_dim = len(self.raw_data[0]["user_info"][0]) if self.raw_data else 0
        self.source_inputs = []
        self.user_arrays = []
        self.tree_adj_tensors = []
        self.user_mask_tensors = []
        self.label_tensors = []
        self.sample_ids = []
        self.source_token_lists = []
        self.actual_source_lengths = []
        self.node_meta_lists = []
        self.actual_user_lengths = []

        for sample in self.raw_data:
            source_text = sample["source_text"]
            source_payload = self._build_source_payload(source_text)
            self.source_inputs.append(source_payload)
            self.source_token_lists.append(list(source_payload["tokens"]))
            self.actual_source_lengths.append(int(source_payload["actual_length"]))

            user_array = np.asarray(sample["user_info"], dtype=np.float32)
            if user_feature_stats is not None:
                user_array = normalize_user_features(user_array, user_feature_stats)
            self.user_arrays.append(user_array)
            self.label_tensors.append(torch.LongTensor([sample["y"]]))
            self.sample_ids.append(sample.get("sample_id"))

            node_meta_list = list(sample.get("nodes", []))[: self.user_length]
            actual_user_length = min(len(sample.get("user_info", [])), self.user_length)
            user_mask = np.zeros(self.user_length, dtype=np.float32)
            user_mask[:actual_user_length] = 1.0
            self.node_meta_lists.append(node_meta_list)
            self.actual_user_lengths.append(actual_user_length)
            self.user_mask_tensors.append(torch.from_numpy(user_mask))
            self.tree_adj_tensors.append(
                torch.from_numpy(build_tree_adjacency_from_nodes(node_meta_list, self.user_length))
            )

    def _build_source_payload(self, source_text):
        if self.text_encoder_type == "bert":
            tokenized = tokenize_source_text(
                source_text,
                tokenizer=self.source_tokenizer,
                max_length=self.source_length,
            )
            return {
                "input_ids": torch.from_numpy(tokenized["input_ids"]),
                "attention_mask": torch.from_numpy(tokenized["attention_mask"]),
                "tokens": tokenized["tokens"],
                "actual_length": tokenized["actual_length"],
            }

        source_list = clean_doc(source_text).split()
        truncated_source_list = source_list[: self.source_length]
        if source_list:
            source_rep = self.vectorizer.transform(source_list).toarray().astype(np.float32)
        else:
            source_rep = np.zeros((0, self.source_vocab_size), dtype=np.float32)

        actual_length = min(len(source_rep), self.source_length)
        attention_mask = np.zeros(self.source_length, dtype=np.int64)
        attention_mask[:actual_length] = 1
        if len(source_rep) >= self.source_length:
            source_rep = source_rep[: self.source_length]
        else:
            zero_pad = np.zeros((self.source_length - len(source_rep), self.source_vocab_size), dtype=np.float32)
            source_rep = np.concatenate((source_rep, zero_pad), axis=0)

        return {
            "features": torch.from_numpy(source_rep),
            "attention_mask": torch.from_numpy(attention_mask),
            "tokens": truncated_source_list,
            "actual_length": actual_length,
        }

    def __len__(self):
        return len(self.raw_data)

    def __getitem__(self, index):
        source_payload = {
            key: value.clone() if torch.is_tensor(value) else value
            for key, value in self.source_inputs[index].items()
            if torch.is_tensor(value)
        }
        user_rep = self.user_arrays[index]
        if len(user_rep) == 0:
            padded_user_rep = np.zeros((self.user_length, self.user_feature_dim), dtype=np.float32)
        elif len(user_rep) >= self.user_length:
            padded_user_rep = user_rep[: self.user_length]
        else:
            zero_pad = np.zeros((self.user_length - len(user_rep), self.user_feature_dim), dtype=np.float32)
            padded_user_rep = np.concatenate((user_rep, zero_pad), axis=0)

        return (
            source_payload,
            torch.from_numpy(padded_user_rep.copy()),
            self.tree_adj_tensors[index].clone(),
            self.user_mask_tensors[index].clone(),
            self.label_tensors[index],
        )

    def get_source_tokens(self, index):
        return list(self.source_token_lists[index])

    def get_node_metadata(self, index):
        return [dict(node_meta) for node_meta in self.node_meta_lists[index]]

    def get_actual_lengths(self, index):
        return self.actual_source_lengths[index], self.actual_user_lengths[index]

    def get_sample_id(self, index):
        return self.sample_ids[index]
