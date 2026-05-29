import copy
import json
import os
from functools import lru_cache

from data.Preprocess import clean_doc, post_id_str, time_stamp


DEFAULT_PROJECT_DATA_DIR = "project-data"
DEFAULT_TEST_DATASET_FILE = "test.data.jsonl"
DEFAULT_LABEL_FILE = "PHEME_label.json"
DEFAULT_TOP_K = 5
PREVIEW_LIMIT = 96
DEFAULT_EN_DATASET_KEY = "EN_PHEME"
DEFAULT_ZH_DATASET_KEY = "ZH_WEIBO"


def _normalize_string(value):
    if value is None:
        return None
    return str(value)


def _to_int(value):
    try:
        return int(value or 0)
    except (TypeError, ValueError):
        return 0


def _truncate_preview(text, limit=PREVIEW_LIMIT):
    preview = clean_doc(text)
    if len(preview) <= limit:
        return preview
    return preview[: limit - 3] + "..."


def _build_user_payload(raw_user):
    raw_user = raw_user or {}
    return {
        "screen_name": raw_user.get("screen_name"),
        "name": raw_user.get("name"),
        "description": raw_user.get("description"),
        "followers_count": _to_int(raw_user.get("followers_count")),
        "friends_count": _to_int(raw_user.get("friends_count")),
        "statuses_count": _to_int(raw_user.get("statuses_count")),
        "verified": bool(raw_user.get("verified", False)),
        "geo_enabled": bool(raw_user.get("geo_enabled", False)),
        "created_at": raw_user.get("created_at"),
    }


def _build_post_payload(raw_post):
    raw_post = raw_post or {}
    parent_id = raw_post.get("in_reply_to_status_id_str")
    if parent_id is None:
        parent_id = raw_post.get("in_reply_to_status_id")

    return {
        "id_str": post_id_str(raw_post),
        "text": clean_doc(raw_post.get("text")),
        "created_at": raw_post.get("created_at"),
        "in_reply_to_status_id_str": _normalize_string(parent_id),
        "user": _build_user_payload(raw_post.get("user")),
    }


def _build_prediction_payload(sample):
    source_post = sample[0]
    source_post_id = post_id_str(source_post) or "test_example"
    return {
        "event_id": source_post_id,
        "source_post": _build_post_payload(source_post),
        "propagation_posts": [_build_post_payload(post) for post in sample[1:]],
        "top_k": DEFAULT_TOP_K,
    }


def _dataset_configs():
    return {
        DEFAULT_EN_DATASET_KEY: {
            "project_data_dir": os.getenv("GCAN_EXAMPLE_EN_PROJECT_DATA_DIR", DEFAULT_PROJECT_DATA_DIR),
            "test_file": os.getenv("GCAN_EXAMPLE_EN_TEST_FILE", DEFAULT_TEST_DATASET_FILE),
            "label_file": os.getenv("GCAN_EXAMPLE_EN_LABEL_FILE", DEFAULT_LABEL_FILE),
            "language": "en",
        },
        DEFAULT_ZH_DATASET_KEY: {
            "project_data_dir": os.getenv("GCAN_EXAMPLE_ZH_PROJECT_DATA_DIR", "project-data/weibo/processed"),
            "test_file": os.getenv("GCAN_EXAMPLE_ZH_TEST_FILE", DEFAULT_TEST_DATASET_FILE),
            "label_file": os.getenv("GCAN_EXAMPLE_ZH_LABEL_FILE", "label.json"),
            "language": "zh",
        },
    }


def resolve_dataset_key(language=None, dataset_key=None):
    if dataset_key:
        normalized = str(dataset_key).strip().upper()
        if normalized in _dataset_configs():
            return normalized
    normalized_language = (language or "en").strip().lower()
    return DEFAULT_ZH_DATASET_KEY if normalized_language == "zh" else DEFAULT_EN_DATASET_KEY


def _load_label_map(project_data_dir, label_file):
    label_path = os.path.join(project_data_dir, label_file)
    with open(label_path, "r", encoding="utf-8") as file:
        return json.load(file)


def _load_test_samples(project_data_dir, test_file):
    dataset_path = os.path.join(project_data_dir, test_file)
    samples = []
    with open(dataset_path, "r", encoding="utf-8") as file:
        for line in file:
            raw_line = line.strip()
            if not raw_line:
                continue

            sample = json.loads(raw_line)
            sample = sorted(sample, key=lambda post: time_stamp(post.get("created_at") or ""))
            if sample:
                samples.append(sample)
    return samples


@lru_cache(maxsize=4)
def load_test_examples(dataset_key=DEFAULT_EN_DATASET_KEY):
    dataset_config = _dataset_configs()[dataset_key]
    project_data_dir = dataset_config["project_data_dir"]
    label_map = _load_label_map(project_data_dir, dataset_config["label_file"])
    raw_samples = _load_test_samples(project_data_dir, dataset_config["test_file"])
    examples = []

    for index, sample in enumerate(raw_samples):
        source_post = sample[0]
        source_post_id = post_id_str(source_post) or f"test_example_{index + 1}"
        source_user = source_post.get("user") or {}
        payload = _build_prediction_payload(sample)
        payload["model_language"] = dataset_config["language"]
        examples.append(
            {
                "dataset": dataset_key.lower(),
                "dataset_key": dataset_key,
                "model_language": dataset_config["language"],
                "index": index,
                "event_id": payload["event_id"],
                "source_post_id": source_post_id,
                "source_screen_name": source_user.get("screen_name") or source_user.get("name") or "",
                "ground_truth_label": label_map.get(source_post_id),
                "post_count": len(sample),
                "propagation_count": max(0, len(sample) - 1),
                "source_created_at": source_post.get("created_at"),
                "source_text_preview": _truncate_preview(source_post.get("text")),
                "payload": payload,
            }
        )

    return examples


def list_test_example_summaries(language=None, dataset_key=None):
    resolved_dataset_key = resolve_dataset_key(language=language, dataset_key=dataset_key)
    return [
        {
            key: value
            for key, value in example.items()
            if key != "payload"
        }
        for example in load_test_examples(resolved_dataset_key)
    ]


def get_test_example_detail(index, language=None, dataset_key=None):
    resolved_dataset_key = resolve_dataset_key(language=language, dataset_key=dataset_key)
    examples = load_test_examples(resolved_dataset_key)
    if index < 0 or index >= len(examples):
        raise IndexError(index)

    example = examples[index]
    return {
        "dataset": example["dataset"],
        "index": example["index"],
        "event_id": example["event_id"],
        "source_post_id": example["source_post_id"],
        "ground_truth_label": example["ground_truth_label"],
        "post_count": example["post_count"],
        "propagation_count": example["propagation_count"],
        "payload": copy.deepcopy(example["payload"]),
    }
