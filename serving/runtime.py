import os
from contextlib import nullcontext

import torch

from model.GCAN import GCAN


DEVICE = "cuda" if torch.cuda.is_available() else "cpu"
AMP_ENABLED = DEVICE == "cuda" and os.getenv("GCAN_ENABLE_AMP", "0") == "1"
PAPER_USER_LENGTH = 40
PAPER_MODEL_DIM = 32
CNN_FILTER_SIZE = 3
DEFAULT_LABEL_MAP = {0: "rumour", 1: "non-rumour"}
DEFAULT_MODEL_LANGUAGE = os.getenv("GCAN_MODEL_LANGUAGE", "en").strip().lower() or "en"
DEFAULT_TEXT_ENCODER_TYPE = os.getenv("GCAN_TEXT_ENCODER_TYPE", "bert").strip().lower() or "bert"
DEFAULT_BERT_MODEL_NAME = os.getenv(
    "GCAN_BERT_MODEL_NAME",
    "bert-base-chinese" if DEFAULT_MODEL_LANGUAGE == "zh" else "bert-base-uncased",
).strip() or ("bert-base-chinese" if DEFAULT_MODEL_LANGUAGE == "zh" else "bert-base-uncased")
DEFAULT_BERT_FINE_TUNE = os.getenv("GCAN_BERT_FINE_TUNE", "0") == "1"
DEFAULT_GRAPH_MODE = "reply_tree"


if AMP_ENABLED:
    torch.backends.cudnn.benchmark = True
if hasattr(torch, "set_float32_matmul_precision"):
    torch.set_float32_matmul_precision("high")


def amp_autocast():
    if not AMP_ENABLED:
        return nullcontext()

    torch_amp = getattr(torch, "amp", None)
    if torch_amp is not None and hasattr(torch_amp, "autocast"):
        try:
            return torch_amp.autocast(device_type="cuda", enabled=True)
        except TypeError:
            return torch_amp.autocast(enabled=True)

    cuda_amp = getattr(getattr(torch, "cuda", None), "amp", None)
    if cuda_amp is not None and hasattr(cuda_amp, "autocast"):
        return cuda_amp.autocast(enabled=True)

    return nullcontext()


def build_model(
    source_vocab_dim,
    user_feature_dim,
    model_dim=PAPER_MODEL_DIM,
    cnn_filter_size=CNN_FILTER_SIZE,
    text_encoder_type=DEFAULT_TEXT_ENCODER_TYPE,
    bert_model_name=DEFAULT_BERT_MODEL_NAME,
    fine_tune_bert=DEFAULT_BERT_FINE_TUNE,
):
    return GCAN(
        gcn_in_dim=user_feature_dim,
        gcn_hid_dim=model_dim,
        gcn_out_dim=model_dim,
        source_gru_in_dim=source_vocab_dim,
        source_gru_mid_dim=model_dim,
        source_gru_hid_dim=model_dim,
        cnn_filter_size=cnn_filter_size,
        cnn_in_dim=user_feature_dim,
        cnn_kernel_size=model_dim,
        propagation_gru_in_dim=user_feature_dim,
        propagation_gru_hid_dim=model_dim,
        source_gcn_coattn_dim=model_dim,
        source_cnn_coattn_dim=model_dim,
        fc_out_dim=2,
        text_encoder_type=text_encoder_type,
        bert_model_name=bert_model_name,
        fine_tune_bert=fine_tune_bert,
    ).to(DEVICE)


def load_torch_file(path):
    try:
        return torch.load(path, map_location=DEVICE, weights_only=False)
    except TypeError:
        return torch.load(path, map_location=DEVICE)


def build_model_config(
    source_vocab_dim,
    user_feature_dim,
    source_length,
    user_length=PAPER_USER_LENGTH,
    text_encoder_type=DEFAULT_TEXT_ENCODER_TYPE,
    bert_model_name=DEFAULT_BERT_MODEL_NAME,
    fine_tune_bert=DEFAULT_BERT_FINE_TUNE,
):
    return {
        "source_vocab_dim": int(source_vocab_dim),
        "user_feature_dim": int(user_feature_dim),
        "source_length": int(source_length),
        "user_length": int(user_length),
        "model_dim": int(PAPER_MODEL_DIM),
        "cnn_filter_size": int(CNN_FILTER_SIZE),
        "text_encoder_type": text_encoder_type,
        "bert_model_name": bert_model_name,
        "fine_tune_bert": bool(fine_tune_bert),
        "graph_mode": DEFAULT_GRAPH_MODE,
        "label_map": dict(DEFAULT_LABEL_MAP),
    }


def label_name(label_id, label_map=None):
    current_map = DEFAULT_LABEL_MAP if label_map is None else label_map
    return current_map.get(int(label_id), str(label_id))
