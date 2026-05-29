import html
import importlib
import json
import os
from contextlib import nullcontext
from datetime import datetime

from dependency_hints import build_missing_dependency_message


def import_required_module(module_name):
    try:
        return importlib.import_module(module_name)
    except ImportError as exc:
        raise ImportError(build_missing_dependency_message(module_name)) from exc


np = import_required_module("numpy")
torch = import_required_module("torch")
tqdm = import_required_module("tqdm").tqdm
sklearn_metrics = import_required_module("sklearn.metrics")
accuracy_score = sklearn_metrics.accuracy_score
confusion_matrix = sklearn_metrics.confusion_matrix
f1_score = sklearn_metrics.f1_score
precision_score = sklearn_metrics.precision_score
recall_score = sklearn_metrics.recall_score

from data.Preprocess import (
    PHEME_Dataset,
    build_source_tokenizer,
    build_source_vectorizer,
    collect_dataset,
    fit_user_feature_stats,
    large_diffsuion_filter,
    load_fixed_split_data,
)
from model.GCAN import GCAN
from serving.runtime import (
    DEFAULT_BERT_FINE_TUNE,
    DEFAULT_BERT_MODEL_NAME,
    DEFAULT_TEXT_ENCODER_TYPE,
    build_model_config,
)

"""
This local project keeps the PHEME rumor dataset, but the model defaults below
follow the GCAN paper where the current data and implementation directly allow.
"""

DEVICE = 'cuda' if torch.cuda.is_available() else 'cpu'
AMP_ENABLED = DEVICE == 'cuda' and os.getenv('GCAN_ENABLE_AMP', '0') == '1'
NUM_RUNS = int(os.getenv('GCAN_NUM_RUNS', '1'))
DEFAULT_NUM_EPOCHS = 20
NUM_EPOCHS = DEFAULT_NUM_EPOCHS
BATCH_SIZE = int(os.getenv('GCAN_BATCH_SIZE', '4'))
NUM_WORKERS = int(os.getenv('GCAN_NUM_WORKERS', '0'))
DISABLE_TQDM = os.getenv('GCAN_DISABLE_TQDM', '0') == '1'
EARLY_STOPPING_PATIENCE = int(os.getenv('GCAN_EARLY_STOPPING_PATIENCE', '5'))
CHECKPOINT_DIR = os.getenv('GCAN_CHECKPOINT_DIR', 'checkpoints')
REPORT_DIR = os.getenv('GCAN_REPORT_DIR', 'reports')
MIN_DIFFUSION_SIZE = int(os.getenv('GCAN_MIN_DIFFUSION_SIZE', '3'))
USE_WEIGHTED_SAMPLER = os.getenv('GCAN_USE_WEIGHTED_SAMPLER', '1') == '1'
GENERATE_EXPLAINABILITY_REPORT = os.getenv('GCAN_GENERATE_EXPLAINABILITY', '1') == '1'
EXPLANATION_TOP_K = int(os.getenv('GCAN_EXPLANATION_TOP_K', '8'))
EXPLANATION_SAMPLE_LIMIT = int(os.getenv('GCAN_EXPLANATION_SAMPLE_LIMIT', '0'))
PAPER_USER_LENGTH = 40
PAPER_MODEL_DIM = 32
CNN_FILTER_SIZE = 3
TEXT_ENCODER_TYPE = os.getenv('GCAN_TEXT_ENCODER_TYPE', DEFAULT_TEXT_ENCODER_TYPE).strip().lower() or DEFAULT_TEXT_ENCODER_TYPE
BERT_MODEL_NAME = os.getenv('GCAN_BERT_MODEL_NAME', DEFAULT_BERT_MODEL_NAME).strip() or DEFAULT_BERT_MODEL_NAME
BERT_FINE_TUNE = os.getenv('GCAN_BERT_FINE_TUNE', '1' if DEFAULT_BERT_FINE_TUNE else '0') == '1'
SOURCE_MAX_LENGTH = int(os.getenv('GCAN_SOURCE_MAX_LENGTH', '64'))
PROJECT_DATA_DIR = os.getenv('GCAN_PROJECT_DATA_DIR', 'project-data')
TRAIN_DATA_FILE = os.getenv('GCAN_TRAIN_FILE', 'train.data.jsonl')
DEV_DATA_FILE = os.getenv('GCAN_DEV_FILE', 'dev.data.jsonl')
TEST_DATA_FILE = os.getenv('GCAN_TEST_FILE', 'test.data.jsonl')
LABEL_FILE = os.getenv('GCAN_LABEL_FILE', 'PHEME_label.json')
MODEL_LANGUAGE = os.getenv('GCAN_MODEL_LANGUAGE', 'en').strip().lower() or 'en'

if AMP_ENABLED:
    torch.backends.cudnn.benchmark = True
if hasattr(torch, 'set_float32_matmul_precision'):
    torch.set_float32_matmul_precision('high')


def prompt_num_epochs():
    env_value = os.getenv('GCAN_NUM_EPOCHS', '').strip()
    if env_value:
        try:
            num_epochs = int(env_value)
        except ValueError as exc:
            raise ValueError('GCAN_NUM_EPOCHS must be a positive integer.') from exc

        if num_epochs <= 0:
            raise ValueError('GCAN_NUM_EPOCHS must be a positive integer.')

        print(f'using GCAN_NUM_EPOCHS={num_epochs}')
        return num_epochs

    while True:
        try:
            raw_value = input(f'请输入训练轮次，直接默认 {DEFAULT_NUM_EPOCHS} 轮: ').strip()
        except EOFError:
            print(f'未检测到输入，使用默认训练轮次 {DEFAULT_NUM_EPOCHS}。')
            return DEFAULT_NUM_EPOCHS

        if not raw_value:
            return DEFAULT_NUM_EPOCHS

        try:
            num_epochs = int(raw_value)
        except ValueError:
            print('训练轮次必须是正整数，请重新输入。')
            continue

        if num_epochs <= 0:
            print('训练轮次必须是正整数，请重新输入。')
            continue

        return num_epochs


class NoOpGradScaler:
    def scale(self, loss):
        return loss

    def step(self, optimizer):
        optimizer.step()

    def update(self):
        return None


def amp_autocast():
    if not AMP_ENABLED:
        return nullcontext()

    torch_amp = getattr(torch, 'amp', None)
    if torch_amp is not None and hasattr(torch_amp, 'autocast'):
        try:
            return torch_amp.autocast(device_type='cuda', enabled=True)
        except TypeError:
            return torch_amp.autocast(enabled=True)

    cuda_amp = getattr(getattr(torch, 'cuda', None), 'amp', None)
    if cuda_amp is not None and hasattr(cuda_amp, 'autocast'):
        return cuda_amp.autocast(enabled=True)

    print('AMP requested but autocast is unavailable in this PyTorch build. Falling back to FP32.')
    return nullcontext()


def build_grad_scaler():
    if not AMP_ENABLED:
        return NoOpGradScaler()

    torch_amp = getattr(torch, 'amp', None)
    if torch_amp is not None and hasattr(torch_amp, 'GradScaler'):
        try:
            return torch_amp.GradScaler('cuda', enabled=True)
        except TypeError:
            return torch_amp.GradScaler(enabled=True)

    cuda_amp = getattr(getattr(torch, 'cuda', None), 'amp', None)
    if cuda_amp is not None and hasattr(cuda_amp, 'GradScaler'):
        return cuda_amp.GradScaler(enabled=True)

    print('AMP requested but GradScaler is unavailable in this PyTorch build. Falling back to FP32.')
    return NoOpGradScaler()


def move_source_inputs_to_device(source_inputs):
    return {
        key: value.to(DEVICE, non_blocking=AMP_ENABLED)
        for key, value in source_inputs.items()
    }


def build_model(source_vocab_dim, user_feature_dim):
    return GCAN(
        gcn_in_dim=user_feature_dim,
        gcn_hid_dim=PAPER_MODEL_DIM,
        gcn_out_dim=PAPER_MODEL_DIM,
        source_gru_in_dim=source_vocab_dim,
        source_gru_mid_dim=PAPER_MODEL_DIM,
        source_gru_hid_dim=PAPER_MODEL_DIM,
        cnn_filter_size=CNN_FILTER_SIZE,
        cnn_in_dim=user_feature_dim,
        cnn_kernel_size=PAPER_MODEL_DIM,
        propagation_gru_in_dim=user_feature_dim,
        propagation_gru_hid_dim=PAPER_MODEL_DIM,
        source_gcn_coattn_dim=PAPER_MODEL_DIM,
        source_cnn_coattn_dim=PAPER_MODEL_DIM,
        fc_out_dim=2,
        text_encoder_type=TEXT_ENCODER_TYPE,
        bert_model_name=BERT_MODEL_NAME,
        fine_tune_bert=BERT_FINE_TUNE,
    ).to(DEVICE)


def set_random_seed(seed):
    np.random.seed(seed)
    torch.manual_seed(seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(seed)


def build_data_loader(dataset, shuffle=False, seed=None, sample_labels=None):
    generator = None
    if seed is not None:
        generator = torch.Generator()
        generator.manual_seed(seed)

    sampler = None
    if sample_labels is not None and USE_WEIGHTED_SAMPLER:
        class_counts = np.bincount(sample_labels, minlength=2)
        sample_weights = 1.0 / np.maximum(class_counts[sample_labels], 1)
        sampler = torch.utils.data.WeightedRandomSampler(
            weights=torch.as_tensor(sample_weights, dtype=torch.double),
            num_samples=len(sample_weights),
            replacement=True,
            generator=generator,
        )
        shuffle = False
        generator = None

    return torch.utils.data.DataLoader(
        dataset=dataset,
        batch_size=BATCH_SIZE,
        shuffle=shuffle,
        sampler=sampler,
        num_workers=NUM_WORKERS,
        pin_memory=AMP_ENABLED,
        persistent_workers=NUM_WORKERS > 0,
        generator=generator,
    )


def save_checkpoint(model, path, epoch, val_metrics, serving_assets=None):
    serialized_metrics = {}
    for key, value in val_metrics.items():
        if isinstance(value, np.ndarray):
            serialized_metrics[key] = value.tolist()
        elif isinstance(value, np.generic):
            serialized_metrics[key] = value.item()
        else:
            serialized_metrics[key] = value

    checkpoint = {
        'epoch': epoch,
        'model_state_dict': model.state_dict(),
        'val_metrics': serialized_metrics,
    }
    if serving_assets is not None:
        checkpoint['serving_assets'] = serving_assets
    torch.save(checkpoint, path)


def load_checkpoint(path):
    try:
        return torch.load(path, map_location=DEVICE, weights_only=False)
    except TypeError:
        return torch.load(path, map_location=DEVICE)


def evaluate_model(model, data_loader, criterion):
    model.eval()
    loss_sum = 0.0
    batch_count = 0
    pred_list = []
    true_list = []

    with torch.no_grad():
        for batch in data_loader:
            source_batch = move_source_inputs_to_device(batch[0])
            user_batch = batch[1].to(DEVICE, non_blocking=AMP_ENABLED)
            tree_adj_batch = batch[2].to(DEVICE, non_blocking=AMP_ENABLED)
            user_mask_batch = batch[3].to(DEVICE, non_blocking=AMP_ENABLED)
            label_batch = batch[4].to(DEVICE, non_blocking=AMP_ENABLED).squeeze(dim=1)

            with amp_autocast():
                model_output = model(
                    source_batch,
                    user_batch,
                    tree_adj_batch=tree_adj_batch,
                    user_mask=user_mask_batch,
                )
            batch_loss = criterion(model_output.float(), label_batch)

            loss_sum += batch_loss.item()
            batch_count += 1

            _, batch_pred = model_output.max(dim=1)
            pred_list.extend(batch_pred.to('cpu').tolist())
            true_list.extend(label_batch.to('cpu').tolist())

    if not batch_count:
        return {
            'loss': 0.0,
            'accuracy': 0.0,
            'precision': 0.0,
            'recall': 0.0,
            'f1': 0.0,
            'rumour_recall': 0.0,
            'non_rumour_recall': 0.0,
            'pred_distribution': np.zeros(2, dtype=np.int64),
            'confusion_matrix': np.zeros((2, 2), dtype=np.int64),
        }

    cm = confusion_matrix(true_list, pred_list, labels=[0, 1])
    class_totals = cm.sum(axis=1)
    class_recalls = np.divide(
        cm.diagonal(),
        class_totals,
        out=np.zeros_like(class_totals, dtype=np.float64),
        where=class_totals > 0,
    )

    return {
        'loss': loss_sum / batch_count,
        'accuracy': accuracy_score(true_list, pred_list),
        'precision': precision_score(true_list, pred_list, zero_division=0),
        'recall': recall_score(true_list, pred_list, zero_division=0),
        'f1': f1_score(true_list, pred_list, zero_division=0),
        'rumour_recall': class_recalls[0],
        'non_rumour_recall': class_recalls[1],
        'pred_distribution': np.bincount(pred_list, minlength=2),
        'confusion_matrix': cm,
    }


def build_split_summary(split_name, samples):
    label_distribution = np.bincount([sample['y'] for sample in samples], minlength=2)
    return (
        f'{split_name}={len(samples)} '
        f'rumour={int(label_distribution[0])} '
        f'non_rumour={int(label_distribution[1])}'
    )


def build_fixed_split_datasets(train_data, dev_data, test_data, source_length):
    source_tokenizer = build_source_tokenizer(BERT_MODEL_NAME) if TEXT_ENCODER_TYPE == 'bert' else None
    vectorizer = None if TEXT_ENCODER_TYPE == 'bert' else build_source_vectorizer(train_data)
    user_feature_stats = fit_user_feature_stats(train_data)

    train_dataset = PHEME_Dataset(
        pheme_data=train_data,
        Count_Vectorizer=vectorizer,
        user_feature_stats=user_feature_stats,
        user_length=PAPER_USER_LENGTH,
        source_length=source_length,
        source_tokenizer=source_tokenizer,
        text_encoder_type=TEXT_ENCODER_TYPE,
    )
    dev_dataset = PHEME_Dataset(
        pheme_data=dev_data,
        Count_Vectorizer=vectorizer,
        user_feature_stats=user_feature_stats,
        user_length=PAPER_USER_LENGTH,
        source_length=source_length,
        source_tokenizer=source_tokenizer,
        text_encoder_type=TEXT_ENCODER_TYPE,
    )
    test_dataset = PHEME_Dataset(
        pheme_data=test_data,
        Count_Vectorizer=vectorizer,
        user_feature_stats=user_feature_stats,
        user_length=PAPER_USER_LENGTH,
        source_length=source_length,
        source_tokenizer=source_tokenizer,
        text_encoder_type=TEXT_ENCODER_TYPE,
    )
    return train_dataset, dev_dataset, test_dataset, vectorizer, user_feature_stats


def label_name(label_id):
    return 'rumour' if int(label_id) == 0 else 'non-rumour'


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
    clean_text = ' '.join(str(text or '').split())
    if len(clean_text) <= limit:
        return clean_text
    return clean_text[: limit - 3] + '...'


def build_sample_explanation(model, dataset, sample_index):
    source_inputs, user_tensor, tree_adj_tensor, user_mask_tensor, label_tensor = dataset[sample_index]
    source_inputs = move_source_inputs_to_device({
        key: value.unsqueeze(0) for key, value in source_inputs.items()
    })
    user_tensor = user_tensor.unsqueeze(0).to(DEVICE, non_blocking=AMP_ENABLED)
    tree_adj_tensor = tree_adj_tensor.unsqueeze(0).to(DEVICE, non_blocking=AMP_ENABLED)
    user_mask_tensor = user_mask_tensor.unsqueeze(0).to(DEVICE, non_blocking=AMP_ENABLED)
    true_label = int(label_tensor.item())

    with torch.no_grad():
        with amp_autocast():
            logits, attention = model(
                source_inputs,
                user_tensor,
                tree_adj_batch=tree_adj_tensor,
                user_mask=user_mask_tensor,
                return_attention=True,
            )

    probabilities = torch.softmax(logits.float(), dim=1)[0].detach().cpu().numpy()
    predicted_label = int(np.argmax(probabilities))

    source_length, user_length = dataset.get_actual_lengths(sample_index)
    source_tokens = dataset.get_source_tokens(sample_index)[:source_length]
    node_meta_list = dataset.get_node_metadata(sample_index)[:user_length]

    source_gcn_attention = attention['source_gcn_attention'][0, 0, :source_length].detach().cpu().numpy()
    source_cnn_attention = attention['source_cnn_attention'][0, 0, :source_length].detach().cpu().numpy()
    user_gcn_attention = attention['user_gcn_attention'][0, 0, :user_length].detach().cpu().numpy()
    valid_window_count = max(user_length - CNN_FILTER_SIZE + 1, 0)
    user_cnn_window_attention = attention['user_cnn_attention'][0, 0, :valid_window_count].detach().cpu().numpy()
    user_cnn_attention = distribute_window_attention(
        user_cnn_window_attention,
        user_length,
        CNN_FILTER_SIZE,
    )

    source_attention = average_attention(source_gcn_attention, source_cnn_attention)
    user_attention = average_attention(user_gcn_attention, user_cnn_attention)

    source_attention_tokens = []
    for token_index, token in enumerate(source_tokens):
        source_attention_tokens.append({
            'position': token_index + 1,
            'token': token,
            'combined_attention': float(source_attention[token_index]) if len(source_attention) else 0.0,
        })

    top_word_indices = np.argsort(-source_attention)[: min(EXPLANATION_TOP_K, len(source_attention))] if len(source_attention) else []
    top_words = [
        {
            'rank': rank,
            **source_attention_tokens[int(token_index)],
        }
        for rank, token_index in enumerate(top_word_indices, start=1)
    ]

    propagation_nodes = []
    for node_index, node_meta in enumerate(node_meta_list):
        propagation_nodes.append({
            'position': node_index + 1,
            'screen_name': node_meta.get('screen_name') or node_meta.get('display_name') or f'user_{node_index + 1}',
            'path_length': int(node_meta.get('path_length', 0)),
            'is_source_post': bool(node_meta.get('is_source_post', False)),
            'post_text': node_meta.get('text') or '',
            'post_preview': truncate_preview(node_meta.get('text') or ''),
            'combined_attention': float(user_attention[node_index]) if len(user_attention) else 0.0,
        })

    top_nodes = sorted(propagation_nodes, key=lambda item: item['combined_attention'], reverse=True)[:EXPLANATION_TOP_K]
    for rank, node in enumerate(top_nodes, start=1):
        node['rank'] = rank

    return {
        'sample_id': dataset.get_sample_id(sample_index) or f'sample_{sample_index + 1}',
        'source_text': ' '.join(source_tokens),
        'true_label': true_label,
        'true_label_name': label_name(true_label),
        'predicted_label': predicted_label,
        'predicted_label_name': label_name(predicted_label),
        'predicted_probability': float(probabilities[predicted_label]),
        'source_attention_tokens': source_attention_tokens,
        'top_words': top_words,
        'propagation_nodes': propagation_nodes,
        'top_nodes': top_nodes,
    }


def build_report_html(report_payload):
    html_parts = [
        '<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">',
        '<title>GCAN Explainability</title>',
        '<style>body{font-family:Segoe UI,PingFang SC,sans-serif;background:#f7f3ea;color:#1f2937;margin:0;padding:24px;}',
        '.wrap{max-width:1120px;margin:0 auto;}.hero,.card{background:#fffdf8;border:1px solid #dccfbd;border-radius:16px;box-shadow:0 10px 30px rgba(31,41,55,.06);}',
        '.hero{padding:20px 22px;margin-bottom:18px;}.hero h1{margin:0 0 10px;font-size:28px;}.hero p{margin:0 0 12px;line-height:1.6;}',
        '.meta{display:flex;flex-wrap:wrap;gap:10px;}.meta span{background:#f3e3d7;border-radius:999px;padding:6px 10px;font-size:13px;}',
        '.card{padding:18px 20px;margin-bottom:16px;}.card h2{margin:0 0 10px;font-size:17px;}.token{display:inline-block;margin:0 6px 6px 0;padding:4px 8px;border-radius:999px;background:#f0d6c8;}',
        'table{width:100%;border-collapse:collapse;font-size:13px;}th,td{border-top:1px solid #eadfcf;padding:10px 8px;text-align:left;vertical-align:top;}th{border-top:none;color:#6b7280;}',
        '.label{display:inline-block;margin-right:8px;padding:4px 8px;border-radius:999px;background:#efe3d0;font-size:12px;}.muted{color:#6b7280;}</style></head><body><div class="wrap">'
    ]
    html_parts.append('<section class="hero">')
    html_parts.append('<h1>GCAN Explainability Report</h1>')
    html_parts.append(
        '<p>Source words are ranked by the average of the two source attention branches. '
        'Propagation key nodes are ranked by averaging the GCN node attention with the CNN path-window attention projected back to nodes.</p>'
    )
    html_parts.append(
        '<div class="meta">'
        f'<span>run {html.escape(report_payload["run_name"])}</span>'
        f'<span>split {html.escape(report_payload["split_name"])}</span>'
        f'<span>samples {report_payload["sample_count"]}</span>'
        f'<span>accuracy {report_payload["accuracy"]:.4f}</span>'
        f'<span>generated {html.escape(report_payload["generated_at"])}</span>'
        '</div>'
    )
    html_parts.append('</section>')

    for sample in report_payload['samples']:
        html_parts.append('<section class="card">')
        html_parts.append(
            f'<h2>{html.escape(sample["sample_id"])}</h2>'
            f'<div><span class="label">pred {html.escape(sample["predicted_label_name"])}</span>'
            f'<span class="label">true {html.escape(sample["true_label_name"])}</span>'
            f'<span class="label">confidence {sample["predicted_probability"]:.4f}</span></div>'
        )
        html_parts.append(f'<p>{html.escape(sample["source_text"])}</p>')
        html_parts.append('<div>')
        max_source_score = max(
            (token_info['combined_attention'] for token_info in sample['source_attention_tokens']),
            default=0.0,
        )
        max_source_score = max(max_source_score, 1e-8)
        for token_info in sample['source_attention_tokens']:
            alpha = 0.14 + 0.66 * (token_info['combined_attention'] / max_source_score)
            html_parts.append(
                f'<span class="token" style="background: rgba(176, 58, 46, {alpha:.3f})">'
                f'{html.escape(token_info["token"])}</span>'
            )
        html_parts.append('</div>')
        if sample['top_words']:
            html_parts.append(
                '<p class="muted">Top words: '
                + ', '.join(html.escape(word['token']) for word in sample['top_words'])
                + '</p>'
            )
        html_parts.append('<table><thead><tr><th>Rank</th><th>User</th><th>Depth</th><th>Attention</th><th>Post</th></tr></thead><tbody>')
        for node in sample['top_nodes']:
            user_label = html.escape(node["screen_name"])
            if node.get('is_source_post'):
                user_label += ' [source]'
            html_parts.append(
                '<tr>'
                f'<td>{node["rank"]}</td>'
                f'<td>{user_label}</td>'
                f'<td>{node["path_length"]}</td>'
                f'<td>{node["combined_attention"]:.4f}</td>'
                f'<td>{html.escape(node["post_preview"])}</td>'
                '</tr>'
            )
        html_parts.append('</tbody></table></section>')

    html_parts.append('</div></body></html>')
    return ''.join(html_parts)


def generate_explainability_report(model, dataset, split_name, run_name):
    os.makedirs(REPORT_DIR, exist_ok=True)
    sample_limit = len(dataset) if EXPLANATION_SAMPLE_LIMIT <= 0 else min(len(dataset), EXPLANATION_SAMPLE_LIMIT)
    samples = [build_sample_explanation(model, dataset, sample_index) for sample_index in range(sample_limit)]
    accuracy = float(np.mean([sample['predicted_label'] == sample['true_label'] for sample in samples])) if samples else 0.0

    report_payload = {
        'run_name': run_name,
        'split_name': split_name,
        'generated_at': datetime.now().isoformat(timespec='seconds'),
        'sample_count': len(samples),
        'accuracy': accuracy,
        'samples': samples,
    }

    json_report_path = os.path.join(REPORT_DIR, f'{run_name}_{split_name}_explainability.json')
    html_report_path = os.path.join(REPORT_DIR, f'{run_name}_{split_name}_explainability.html')
    with open(json_report_path, 'w', encoding='utf-8') as json_file:
        json.dump(report_payload, json_file, ensure_ascii=False, indent=2)
    with open(html_report_path, 'w', encoding='utf-8') as html_file:
        html_file.write(build_report_html(report_payload))

    return {
        'explainability_json': json_report_path,
        'explainability_html': html_report_path,
        'explainability_samples': len(samples),
    }


def run_fixed_split(train_dataset, dev_dataset, test_dataset, train_labels, run_seed, vectorizer, user_feature_stats, source_length):
    set_random_seed(run_seed)

    train_loader = build_data_loader(
        train_dataset,
        shuffle=True,
        seed=run_seed,
        sample_labels=np.asarray(train_labels, dtype=np.int64),
    )
    dev_loader = build_data_loader(dev_dataset, shuffle=False)
    test_loader = build_data_loader(test_dataset, shuffle=False)

    source_vocab_dim = train_dataset.source_vocab_size
    user_feature_dim = train_dataset.user_feature_dim
    model = build_model(source_vocab_dim, user_feature_dim)

    train_label_counts = np.bincount(np.asarray(train_labels, dtype=np.int64), minlength=2)
    class_weights = train_label_counts.sum() / (len(train_label_counts) * np.maximum(train_label_counts, 1))
    criterion = torch.nn.CrossEntropyLoss(
        weight=torch.tensor(class_weights, dtype=torch.float32, device=DEVICE)
    )
    optimizer = torch.optim.Adam(model.parameters(), lr=0.001, weight_decay=1e-4)
    scaler = build_grad_scaler()
    os.makedirs(CHECKPOINT_DIR, exist_ok=True)
    checkpoint_path = os.path.join(CHECKPOINT_DIR, f'fixed_split_run_{run_seed + 1:02d}_best.pt')
    best_val_loss = float('inf')
    best_epoch = 0
    epochs_without_improvement = 0
    serving_assets = {
        'vectorizer': vectorizer,
        'user_feature_stats': user_feature_stats,
        'config': build_model_config(
            source_vocab_dim=source_vocab_dim,
            user_feature_dim=user_feature_dim,
            source_length=source_length,
            user_length=PAPER_USER_LENGTH,
            text_encoder_type=TEXT_ENCODER_TYPE,
            bert_model_name=BERT_MODEL_NAME,
            fine_tune_bert=BERT_FINE_TUNE,
        ),
    }

    print(
        f'run {run_seed + 1}/{NUM_RUNS} '
        f'fixed_split train={len(train_dataset)} '
        f'dev={len(dev_dataset)} '
        f'test={len(test_dataset)} '
        f'vocab={source_vocab_dim}'
    )

    for epoch in range(NUM_EPOCHS):
        model.train()
        loss_sum = 0.0
        batch_count = 0

        for batch in tqdm(
            train_loader,
            leave=False,
            disable=DISABLE_TQDM,
            desc=f'run {run_seed + 1}/{NUM_RUNS} epoch {epoch + 1}/{NUM_EPOCHS}',
        ):
            source_batch = move_source_inputs_to_device(batch[0])
            user_batch = batch[1].to(DEVICE, non_blocking=AMP_ENABLED)
            tree_adj_batch = batch[2].to(DEVICE, non_blocking=AMP_ENABLED)
            user_mask_batch = batch[3].to(DEVICE, non_blocking=AMP_ENABLED)
            label_batch = batch[4].to(DEVICE, non_blocking=AMP_ENABLED).squeeze(dim=1)

            optimizer.zero_grad(set_to_none=True)
            with amp_autocast():
                model_output = model(
                    source_batch,
                    user_batch,
                    tree_adj_batch=tree_adj_batch,
                    user_mask=user_mask_batch,
                )
            loss = criterion(model_output.float(), label_batch)

            scaler.scale(loss).backward()
            scaler.step(optimizer)
            scaler.update()

            loss_sum += loss.item()
            batch_count += 1

        avg_train_loss = loss_sum / batch_count if batch_count else 0.0
        val_metrics = evaluate_model(model, dev_loader, criterion)
        print(
            f'run {run_seed + 1}/{NUM_RUNS} '
            f'epoch {epoch + 1}/{NUM_EPOCHS} '
            f'train_loss={avg_train_loss:.4f} '
            f'dev_loss={val_metrics["loss"]:.4f} '
            f'dev_accuracy={val_metrics["accuracy"]:.4f} '
            f'dev_f1={val_metrics["f1"]:.4f} '
            f'dev_rumour_recall={val_metrics["rumour_recall"]:.4f} '
            f'dev_non_rumour_recall={val_metrics["non_rumour_recall"]:.4f} '
            f'dev_pred_dist={val_metrics["pred_distribution"].tolist()}'
        )

        if val_metrics['loss'] < best_val_loss:
            best_val_loss = val_metrics['loss']
            best_epoch = epoch + 1
            epochs_without_improvement = 0
            save_checkpoint(model, checkpoint_path, best_epoch, val_metrics, serving_assets=serving_assets)
        else:
            epochs_without_improvement += 1

        if EARLY_STOPPING_PATIENCE > 0 and epochs_without_improvement >= EARLY_STOPPING_PATIENCE:
            print(
                f'run {run_seed + 1}/{NUM_RUNS} early_stopped '
                f'at_epoch={epoch + 1} '
                f'best_epoch={best_epoch} '
                f'best_dev_loss={best_val_loss:.4f}'
            )
            break

    if best_epoch > 0 and os.path.exists(checkpoint_path):
        checkpoint = load_checkpoint(checkpoint_path)
        model.load_state_dict(checkpoint['model_state_dict'])
    else:
        print(
            f'run {run_seed + 1}/{NUM_RUNS} '
            f'no_checkpoint_saved '
            f'using_last_epoch_model_for_test'
        )

    metrics = evaluate_model(model, test_loader, criterion)
    metrics['best_epoch'] = best_epoch
    metrics['checkpoint_path'] = checkpoint_path
    print(
        f'run {run_seed + 1}/{NUM_RUNS} '
        f'best_epoch={best_epoch} '
        f'accuracy={metrics["accuracy"]:.4f} '
        f'precision={metrics["precision"]:.4f} '
        f'recall={metrics["recall"]:.4f} '
        f'f1={metrics["f1"]:.4f} '
        f'loss={metrics["loss"]:.4f} '
        f'rumour_recall={metrics["rumour_recall"]:.4f} '
        f'non_rumour_recall={metrics["non_rumour_recall"]:.4f} '
        f'pred_dist={metrics["pred_distribution"].tolist()}'
    )

    if GENERATE_EXPLAINABILITY_REPORT:
        run_name = f'fixed_split_run_{run_seed + 1:02d}'
        report_info = generate_explainability_report(model, test_dataset, 'test', run_name)
        metrics.update(report_info)
        print(
            f'run {run_seed + 1}/{NUM_RUNS} '
            f'explainability_html={report_info["explainability_html"]} '
            f'explainability_json={report_info["explainability_json"]}'
        )

    return metrics


if __name__ == "__main__":
    NUM_EPOCHS = prompt_num_epochs()

    raw_train, raw_dev, raw_test, raw_pheme_label = load_fixed_split_data(
        PROJECT_DATA_DIR,
        TRAIN_DATA_FILE,
        DEV_DATA_FILE,
        TEST_DATA_FILE,
        LABEL_FILE,
    )

    filtered_train, filtered_train_label = large_diffsuion_filter(
        PHEME=raw_train,
        PHEME_label=raw_pheme_label,
        diffuse_size=MIN_DIFFUSION_SIZE,
    )
    filtered_dev, filtered_dev_label = large_diffsuion_filter(
        PHEME=raw_dev,
        PHEME_label=raw_pheme_label,
        diffuse_size=MIN_DIFFUSION_SIZE,
    )
    filtered_test, filtered_test_label = large_diffsuion_filter(
        PHEME=raw_test,
        PHEME_label=raw_pheme_label,
        diffuse_size=MIN_DIFFUSION_SIZE,
    )

    train_data = collect_dataset(filtered_train, filtered_train_label)
    dev_data = collect_dataset(filtered_dev, filtered_dev_label)
    test_data = collect_dataset(filtered_test, filtered_test_label)

    if not train_data or not dev_data or not test_data:
        raise RuntimeError('One or more fixed splits are empty after filtering. Lower GCAN_MIN_DIFFUSION_SIZE and retry.')

    source_length = SOURCE_MAX_LENGTH if TEXT_ENCODER_TYPE == 'bert' else max(max(len(sample['source_text'].split()), 1) for sample in train_data)
    train_dataset, dev_dataset, test_dataset, vectorizer, user_feature_stats = build_fixed_split_datasets(
        train_data,
        dev_data,
        test_data,
        source_length,
    )
    print(
        f'using device: {DEVICE} '
        f'amp={AMP_ENABLED} '
        f'batch_size={BATCH_SIZE} '
        f'epochs={NUM_EPOCHS} '
        f'runs={NUM_RUNS} '
        f'num_workers={NUM_WORKERS} '
        f'early_stopping_patience={EARLY_STOPPING_PATIENCE} '
        f'checkpoint_dir={CHECKPOINT_DIR} '
        f'report_dir={REPORT_DIR} '
        f'min_diffusion_size={MIN_DIFFUSION_SIZE} '
        f'weighted_sampler={USE_WEIGHTED_SAMPLER} '
        f'fixed_split=True '
        f'explainability={GENERATE_EXPLAINABILITY_REPORT} '
        f'model_language={MODEL_LANGUAGE} '
        f'project_data_dir={PROJECT_DATA_DIR} '
        f'label_file={LABEL_FILE} '
        f'text_encoder={TEXT_ENCODER_TYPE} '
        f'bert_model={BERT_MODEL_NAME if TEXT_ENCODER_TYPE == "bert" else "disabled"} '
        f'source_length={source_length}'
    )
    print(build_split_summary('train', train_data))
    print(build_split_summary('dev', dev_data))
    print(build_split_summary('test', test_data))

    all_metrics = []
    for run_idx in range(NUM_RUNS):
        all_metrics.append(
            run_fixed_split(
                train_dataset=train_dataset,
                dev_dataset=dev_dataset,
                test_dataset=test_dataset,
                train_labels=filtered_train_label,
                run_seed=run_idx,
                vectorizer=vectorizer,
                user_feature_stats=user_feature_stats,
                source_length=source_length,
            )
        )

    if NUM_RUNS == 1:
        metric = all_metrics[0]
        print(
            'fixed split metrics: accuracy={:.4f} precision={:.4f} recall={:.4f} f1={:.4f} loss={:.4f}'.format(
                metric['accuracy'],
                metric['precision'],
                metric['recall'],
                metric['f1'],
                metric['loss'],
            )
        )
    else:
        print('average metrics over fixed split runs:')
        print(
            'accuracy={:.4f} precision={:.4f} recall={:.4f} f1={:.4f} loss={:.4f}'.format(
                np.mean([metric['accuracy'] for metric in all_metrics]),
                np.mean([metric['precision'] for metric in all_metrics]),
                np.mean([metric['recall'] for metric in all_metrics]),
                np.mean([metric['f1'] for metric in all_metrics]),
                np.mean([metric['loss'] for metric in all_metrics]),
            )
        )
