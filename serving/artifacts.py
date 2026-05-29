from datetime import datetime
import os

import torch

from data.Preprocess import (
    build_source_vectorizer,
    collect_dataset,
    fit_user_feature_stats,
    large_diffsuion_filter,
    load_fixed_split_data,
)
from serving.runtime import (
    DEFAULT_BERT_FINE_TUNE,
    DEFAULT_BERT_MODEL_NAME,
    DEFAULT_TEXT_ENCODER_TYPE,
    PAPER_USER_LENGTH,
    build_model_config,
    load_torch_file,
)


DEFAULT_MIN_DIFFUSION_SIZE = 3
DEFAULT_PROJECT_DATA_DIR = os.getenv("GCAN_PROJECT_DATA_DIR", "project-data")
DEFAULT_TRAIN_FILE = os.getenv("GCAN_TRAIN_FILE", "train.data.jsonl")
DEFAULT_DEV_FILE = os.getenv("GCAN_DEV_FILE", "dev.data.jsonl")
DEFAULT_TEST_FILE = os.getenv("GCAN_TEST_FILE", "test.data.jsonl")
DEFAULT_LABEL_FILE = os.getenv("GCAN_LABEL_FILE", "PHEME_label.json")
DEFAULT_MODEL_LANGUAGE = os.getenv("GCAN_MODEL_LANGUAGE", "en").strip().lower() or "en"
DEFAULT_DATASET_NAME = os.getenv("GCAN_DATASET_NAME", "PHEME_FIXED_SPLIT")


def prepare_fixed_split_serving_assets(
    project_data_dir=DEFAULT_PROJECT_DATA_DIR,
    min_diffusion_size=DEFAULT_MIN_DIFFUSION_SIZE,
    text_encoder_type=DEFAULT_TEXT_ENCODER_TYPE,
    train_file=DEFAULT_TRAIN_FILE,
    dev_file=DEFAULT_DEV_FILE,
    test_file=DEFAULT_TEST_FILE,
    label_file=DEFAULT_LABEL_FILE,
):
    raw_train, raw_dev, raw_test, raw_pheme_label = load_fixed_split_data(
        project_data_dir,
        train_file,
        dev_file,
        test_file,
        label_file,
    )

    filtered_train, filtered_train_label = large_diffsuion_filter(
        PHEME=raw_train,
        PHEME_label=raw_pheme_label,
        diffuse_size=min_diffusion_size,
    )
    filtered_dev, filtered_dev_label = large_diffsuion_filter(
        PHEME=raw_dev,
        PHEME_label=raw_pheme_label,
        diffuse_size=min_diffusion_size,
    )
    filtered_test, filtered_test_label = large_diffsuion_filter(
        PHEME=raw_test,
        PHEME_label=raw_pheme_label,
        diffuse_size=min_diffusion_size,
    )

    train_data = collect_dataset(filtered_train, filtered_train_label)
    dev_data = collect_dataset(filtered_dev, filtered_dev_label)
    test_data = collect_dataset(filtered_test, filtered_test_label)

    if not train_data:
        raise RuntimeError("Training split is empty after filtering; cannot build serving artifact.")

    if text_encoder_type == "bert":
        source_length = int(os.getenv("GCAN_SOURCE_MAX_LENGTH", "64"))
        vectorizer = None
    else:
        source_length = max(max(len(sample["source_text"].split()), 1) for sample in train_data)
        vectorizer = build_source_vectorizer(train_data)
    user_feature_stats = fit_user_feature_stats(train_data)

    return {
        "train_data": train_data,
        "dev_data": dev_data,
        "test_data": test_data,
        "vectorizer": vectorizer,
        "user_feature_stats": user_feature_stats,
        "source_length": source_length,
        "user_length": PAPER_USER_LENGTH,
    }


def build_serving_artifact(
    checkpoint_path,
    project_data_dir=DEFAULT_PROJECT_DATA_DIR,
    min_diffusion_size=DEFAULT_MIN_DIFFUSION_SIZE,
    train_file=DEFAULT_TRAIN_FILE,
    dev_file=DEFAULT_DEV_FILE,
    test_file=DEFAULT_TEST_FILE,
    label_file=DEFAULT_LABEL_FILE,
    model_language=DEFAULT_MODEL_LANGUAGE,
    dataset_name=DEFAULT_DATASET_NAME,
):
    checkpoint = load_torch_file(checkpoint_path)
    checkpoint_config = checkpoint.get("serving_assets", {}).get("config", {})
    legacy_vectorizer = checkpoint.get("serving_assets", {}).get("vectorizer")
    text_encoder_type = checkpoint_config.get(
        "text_encoder_type",
        "count_gru" if legacy_vectorizer is not None else DEFAULT_TEXT_ENCODER_TYPE,
    )
    bert_model_name = checkpoint_config.get("bert_model_name", DEFAULT_BERT_MODEL_NAME)
    fine_tune_bert = bool(checkpoint_config.get("fine_tune_bert", DEFAULT_BERT_FINE_TUNE))
    serving_assets = prepare_fixed_split_serving_assets(
        project_data_dir=project_data_dir,
        min_diffusion_size=min_diffusion_size,
        text_encoder_type=text_encoder_type,
        train_file=train_file,
        dev_file=dev_file,
        test_file=test_file,
        label_file=label_file,
    )
    config = build_model_config(
        source_vocab_dim=0 if serving_assets["vectorizer"] is None else len(serving_assets["vectorizer"].vocabulary_),
        user_feature_dim=len(serving_assets["user_feature_stats"]["mean"]),
        source_length=serving_assets["source_length"],
        user_length=serving_assets["user_length"],
        text_encoder_type=text_encoder_type,
        bert_model_name=bert_model_name,
        fine_tune_bert=fine_tune_bert,
    )

    return {
        "artifact_type": "gcan_serving",
        "artifact_version": 2,
        "created_at": datetime.now().isoformat(timespec="seconds"),
        "checkpoint_path": checkpoint_path,
        "checkpoint_epoch": checkpoint.get("epoch", 0),
        "checkpoint_metrics": checkpoint.get("val_metrics", {}),
        "metadata": {
            "model_language": model_language,
            "dataset_name": dataset_name,
            "project_data_dir": project_data_dir,
            "train_file": train_file,
            "dev_file": dev_file,
            "test_file": test_file,
            "label_file": label_file,
            "min_diffusion_size": int(min_diffusion_size),
        },
        "model_state_dict": checkpoint["model_state_dict"],
        "vectorizer": serving_assets["vectorizer"],
        "user_feature_stats": serving_assets["user_feature_stats"],
        "config": config,
    }


def save_serving_artifact(output_path, artifact_payload):
    output_dir = os.path.dirname(output_path)
    if output_dir:
        os.makedirs(output_dir, exist_ok=True)
    torch.save(artifact_payload, output_path)
    return output_path


def load_serving_artifact(artifact_path):
    artifact_payload = load_torch_file(artifact_path)
    if artifact_payload.get("artifact_type") != "gcan_serving":
        raise RuntimeError(f"Unsupported artifact type in {artifact_path}")
    return artifact_payload
