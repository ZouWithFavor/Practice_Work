import torch
import torch.nn as nn
import torch.nn.functional as F
from torch_geometric.nn import GCNConv

from dependency_hints import build_missing_dependency_message


def ensure_hf_cache_dir():
    import os

    hf_home = os.getenv("HF_HOME")
    if not hf_home:
        hf_home = os.path.abspath(os.path.join(".runtime", "hf-home"))
        os.environ["HF_HOME"] = hf_home
    os.environ.setdefault("HF_HUB_DISABLE_SYMLINKS_WARNING", "1")
    os.environ.setdefault("HF_ENDPOINT", os.getenv("GCAN_HF_ENDPOINT", "https://hf-mirror.com"))
    os.makedirs(hf_home, exist_ok=True)
    return hf_home


def masked_sequence_mean(sequence, mask):
    if mask is None:
        return torch.mean(sequence, dim=1)

    mask = mask.to(dtype=sequence.dtype, device=sequence.device).unsqueeze(-1)
    denom = mask.sum(dim=1).clamp_min(1.0)
    return (sequence * mask).sum(dim=1) / denom


class CoAttentionNetwork(nn.Module):
    def __init__(self, hidden_v_dim, hidden_q_dim, co_attention_dim):
        super().__init__()
        self.hidden_v_dim = hidden_v_dim
        self.hidden_q_dim = hidden_q_dim
        self.co_attention_dim = co_attention_dim

        self.W_b = nn.Parameter(torch.randn(self.hidden_q_dim, self.hidden_v_dim))
        self.W_v = nn.Parameter(torch.randn(self.co_attention_dim, self.hidden_v_dim))
        self.W_q = nn.Parameter(torch.randn(self.co_attention_dim, self.hidden_q_dim))
        self.w_hv = nn.Parameter(torch.randn(self.co_attention_dim, 1))
        self.w_hq = nn.Parameter(torch.randn(self.co_attention_dim, 1))

    def _masked_softmax(self, logits, mask):
        if mask is None:
            return F.softmax(logits, dim=2)

        mask = mask.to(device=logits.device, dtype=torch.bool)
        if mask.dim() == 2:
            mask = mask.unsqueeze(1)
        empty_rows = ~mask.any(dim=2).squeeze(1)
        if empty_rows.any():
            mask = mask.clone()
            empty_indices = torch.nonzero(empty_rows, as_tuple=False).squeeze(1)
            mask[empty_indices, 0, 0] = True

        masked_logits = logits.masked_fill(~mask, torch.finfo(logits.dtype).min)
        return F.softmax(masked_logits, dim=2)

    def forward(self, V, Q, v_mask=None, q_mask=None):
        V = V.permute(0, 2, 1)
        C = torch.matmul(Q, torch.matmul(self.W_b, V))
        H_v = torch.tanh(torch.matmul(self.W_v, V) + torch.matmul(torch.matmul(self.W_q, Q.permute(0, 2, 1)), C))
        H_q = torch.tanh(
            torch.matmul(self.W_q, Q.permute(0, 2, 1)) + torch.matmul(torch.matmul(self.W_v, V), C.permute(0, 2, 1))
        )
        a_v = self._masked_softmax(torch.matmul(torch.t(self.w_hv), H_v), v_mask)
        a_q = self._masked_softmax(torch.matmul(torch.t(self.w_hq), H_q), q_mask)
        v = torch.matmul(a_v, V.permute(0, 2, 1)).squeeze(1)
        q = torch.matmul(a_q, Q).squeeze(1)
        return a_v, a_q, v, q


class GCN(torch.nn.Module):
    def __init__(self, in_feat_dim=10, hid_feat_dim=32, out_feat_dim=32):
        super().__init__()
        self.GCN_l1 = GCNConv(in_feat_dim, hid_feat_dim)
        self.GCN_l2 = GCNConv(hid_feat_dim, out_feat_dim)
        self._edge_mask_cache = {}
        self._batched_edge_index_cache = {}

    @staticmethod
    def _device_key(device):
        return device.type, device.index

    def _get_edge_mask(self, num_nodes, device):
        cache_key = (num_nodes, *self._device_key(device))
        if cache_key not in self._edge_mask_cache:
            self._edge_mask_cache[cache_key] = ~torch.eye(num_nodes, dtype=torch.bool, device=device)
        return self._edge_mask_cache[cache_key]

    def _get_batched_edge_index(self, batch_size, num_nodes, device):
        cache_key = (batch_size, num_nodes, *self._device_key(device))
        if cache_key not in self._batched_edge_index_cache:
            node_ids = torch.arange(num_nodes, device=device)
            source_nodes = node_ids.repeat_interleave(num_nodes)
            target_nodes = node_ids.repeat(num_nodes)
            non_diagonal_mask = source_nodes != target_nodes
            edge_index = torch.stack(
                [source_nodes[non_diagonal_mask], target_nodes[non_diagonal_mask]],
                dim=0,
            )
            offsets = (torch.arange(batch_size, device=device) * num_nodes).view(batch_size, 1, 1)
            batched_edge_index = edge_index.unsqueeze(0) + offsets
            self._batched_edge_index_cache[cache_key] = batched_edge_index.permute(1, 0, 2).reshape(2, -1)
        return self._batched_edge_index_cache[cache_key]

    def _cal_full_edge_weight(self, user_batch):
        batch_size, num_nodes, _ = user_batch.shape
        if num_nodes <= 1:
            return user_batch.new_empty(batch_size, 0)

        user_batch = F.normalize(user_batch, p=2, dim=-1, eps=1e-6)
        cosine_similarity = torch.matmul(user_batch, user_batch.transpose(1, 2))
        cosine_similarity = ((cosine_similarity + 1.0) * 0.5).clamp_min(0.0)
        edge_mask = self._get_edge_mask(num_nodes, user_batch.device)
        edge_weight = cosine_similarity[:, edge_mask]
        return F.normalize(edge_weight, dim=1, eps=1e-6)

    def _build_tree_edges(self, user_batch, tree_adj_batch):
        batch_size, num_nodes, _ = user_batch.shape
        if tree_adj_batch is None:
            return self._get_batched_edge_index(batch_size, num_nodes, user_batch.device), self._cal_full_edge_weight(user_batch).reshape(-1)

        edge_mask = tree_adj_batch.to(device=user_batch.device) > 0
        if edge_mask.ndim != 3:
            raise ValueError("tree_adj_batch must have shape [batch_size, num_nodes, num_nodes].")

        cosine_similarity = torch.matmul(
            F.normalize(user_batch, p=2, dim=-1, eps=1e-6),
            F.normalize(user_batch, p=2, dim=-1, eps=1e-6).transpose(1, 2),
        )
        cosine_similarity = ((cosine_similarity + 1.0) * 0.5).clamp_min(1e-6)

        edge_index_list = []
        edge_weight_list = []
        for batch_index in range(batch_size):
            sample_mask = edge_mask[batch_index]
            sample_indices = torch.nonzero(sample_mask, as_tuple=False)
            if sample_indices.numel() == 0:
                continue
            offset = batch_index * num_nodes
            edge_index_list.append((sample_indices.t() + offset).to(user_batch.device))
            sample_weights = cosine_similarity[batch_index][sample_mask]
            edge_weight_list.append(sample_weights)

        if not edge_index_list:
            return user_batch.new_zeros((2, 0), dtype=torch.long), user_batch.new_zeros((0,), dtype=user_batch.dtype)

        return torch.cat(edge_index_list, dim=1), torch.cat(edge_weight_list, dim=0)

    def forward(self, user_batch, tree_adj_batch=None):
        batch_size, num_nodes, _ = user_batch.shape
        edge_index, edge_weight = self._build_tree_edges(user_batch, tree_adj_batch)
        user_batch = user_batch.reshape(batch_size * num_nodes, -1)
        gcn_output1 = self.GCN_l1(user_batch, edge_index, edge_weight=edge_weight if edge_weight.numel() else None)
        gcn_output2 = self.GCN_l2(gcn_output1, edge_index, edge_weight=edge_weight if edge_weight.numel() else None)
        return gcn_output2.reshape(batch_size, num_nodes, -1)


class CountSourceEncoder(torch.nn.Module):
    def __init__(self, in_dim=3347, mid_dim=32, hid_dim=32):
        super().__init__()
        self.fc = torch.nn.Linear(in_dim, mid_dim)
        self.gru_encoder = torch.nn.GRU(input_size=mid_dim, hidden_size=hid_dim, batch_first=True)

    def forward(self, source_inputs):
        source_text = source_inputs["features"].float()
        source_text = torch.tanh(self.fc(source_text))
        return self.gru_encoder(source_text)[0], source_inputs["attention_mask"].bool()


class BertSourceEncoder(torch.nn.Module):
    def __init__(self, model_name="bert-base-chinese", mid_dim=32, hid_dim=32, fine_tune=False):
        super().__init__()
        ensure_hf_cache_dir()
        try:
            from transformers import AutoModel
        except ImportError as exc:
            raise ImportError(
                "transformers is required for the BERT text encoder.\n"
                f"{build_missing_dependency_message('transformers')}"
            ) from exc

        self.bert = AutoModel.from_pretrained(model_name)
        self.project = torch.nn.Linear(self.bert.config.hidden_size, mid_dim)
        self.gru_encoder = torch.nn.GRU(input_size=mid_dim, hidden_size=hid_dim, batch_first=True)
        self.fine_tune = fine_tune
        if not self.fine_tune:
            for parameter in self.bert.parameters():
                parameter.requires_grad = False

    def forward(self, source_inputs):
        input_ids = source_inputs["input_ids"].long()
        attention_mask = source_inputs["attention_mask"].long()
        if self.fine_tune:
            bert_output = self.bert(input_ids=input_ids, attention_mask=attention_mask).last_hidden_state
        else:
            self.bert.eval()
            with torch.no_grad():
                bert_output = self.bert(input_ids=input_ids, attention_mask=attention_mask).last_hidden_state

        projected = torch.tanh(self.project(bert_output))
        return self.gru_encoder(projected)[0], attention_mask.bool()


class CNN_Encoder(torch.nn.Module):
    def __init__(self, filter_size, input_dim, kernel_size):
        super().__init__()
        self.filter_size = filter_size
        self.input_dim = input_dim
        self.kernel_size = kernel_size
        self.filter = torch.nn.Parameter(torch.rand(self.filter_size, self.input_dim))
        self.W_k = torch.nn.Parameter(torch.rand(self.filter_size * input_dim, self.kernel_size))
        self.b_k = torch.nn.Parameter(torch.rand(self.kernel_size))

    def forward(self, user_batch):
        batch_size, len_user_batch, _ = user_batch.shape
        if len_user_batch < self.filter_size:
            return user_batch.new_zeros((batch_size, 0, self.kernel_size))

        windows = user_batch.unfold(1, self.filter_size, 1).permute(0, 1, 3, 2).contiguous()
        multiply_res = windows * self.filter.view(1, 1, self.filter_size, self.input_dim)
        res = multiply_res.reshape(batch_size, len_user_batch - self.filter_size + 1, -1)
        return F.relu(torch.matmul(res, self.W_k) + self.b_k)


class GRU_Encoder(torch.nn.Module):
    def __init__(self, in_dim=10, hid_dim=32):
        super().__init__()
        self.gru_encoder = torch.nn.GRU(input_size=in_dim, hidden_size=hid_dim, batch_first=True)

    def forward(self, user_batch):
        return self.gru_encoder(user_batch)[0]


class GCAN(torch.nn.Module):
    def __init__(
        self,
        gcn_in_dim,
        gcn_hid_dim,
        gcn_out_dim,
        source_gru_in_dim,
        source_gru_mid_dim,
        source_gru_hid_dim,
        cnn_filter_size,
        cnn_in_dim,
        cnn_kernel_size,
        propagation_gru_in_dim,
        propagation_gru_hid_dim,
        source_gcn_coattn_dim,
        source_cnn_coattn_dim,
        fc_out_dim,
        text_encoder_type="count_gru",
        bert_model_name="bert-base-chinese",
        fine_tune_bert=False,
    ):
        super().__init__()
        self.text_encoder_type = (text_encoder_type or "count_gru").strip().lower()
        self.cnn_filter_size = cnn_filter_size
        self.fc_in_dim = gcn_out_dim + 2 * source_gru_hid_dim + cnn_kernel_size + propagation_gru_hid_dim
        self.gcn_module = GCN(gcn_in_dim, gcn_hid_dim, gcn_out_dim)
        if self.text_encoder_type == "bert":
            self.source_gru = BertSourceEncoder(
                model_name=bert_model_name,
                mid_dim=source_gru_mid_dim,
                hid_dim=source_gru_hid_dim,
                fine_tune=fine_tune_bert,
            )
        else:
            self.source_gru = CountSourceEncoder(source_gru_in_dim, source_gru_mid_dim, source_gru_hid_dim)
        self.cnn_module = CNN_Encoder(cnn_filter_size, cnn_in_dim, cnn_kernel_size)
        self.user_gru = GRU_Encoder(propagation_gru_in_dim, propagation_gru_hid_dim)
        self.source_gcn_coattn = CoAttentionNetwork(source_gru_hid_dim, gcn_out_dim, source_gcn_coattn_dim)
        self.source_cnn_coattn = CoAttentionNetwork(source_gru_hid_dim, cnn_kernel_size, source_cnn_coattn_dim)
        self.fc_layer = torch.nn.Linear(self.fc_in_dim, fc_out_dim)

    def _build_window_mask(self, user_mask, num_windows):
        if user_mask is None or num_windows <= 0:
            return None

        user_lengths = user_mask.sum(dim=1).long()
        window_mask = torch.zeros((user_mask.shape[0], num_windows), dtype=torch.bool, device=user_mask.device)
        for batch_index, user_length in enumerate(user_lengths.tolist()):
            valid_window_count = max(user_length - self.cnn_filter_size + 1, 0)
            if valid_window_count > 0:
                window_mask[batch_index, :valid_window_count] = True
        return window_mask

    def forward(self, source_inputs, user_batch, tree_adj_batch=None, user_mask=None, return_attention=False):
        gcn_output = self.gcn_module(user_batch, tree_adj_batch)
        source_output, source_mask = self.source_gru(source_inputs)
        cnn_output = self.cnn_module(user_batch)
        gru_output = self.user_gru(user_batch)
        cnn_mask = self._build_window_mask(user_mask, cnn_output.shape[1]) if cnn_output.ndim == 3 else None

        source_word_attn1, user_graph_attn, source_output1, gcn_output1 = self.source_gcn_coattn(
            source_output,
            gcn_output,
            v_mask=source_mask,
            q_mask=user_mask,
        )
        source_word_attn2, user_conv_attn, source_output2, cnn_output1 = self.source_cnn_coattn(
            source_output,
            cnn_output,
            v_mask=source_mask,
            q_mask=cnn_mask,
        )
        gru_output2 = masked_sequence_mean(gru_output, user_mask)
        whole_rep = torch.cat([source_output1, gcn_output1, source_output2, cnn_output1, gru_output2], dim=1)
        logits = self.fc_layer(whole_rep)
        if return_attention:
            return logits, {
                "source_gcn_attention": source_word_attn1,
                "user_gcn_attention": user_graph_attn,
                "source_cnn_attention": source_word_attn2,
                "user_cnn_attention": user_conv_attn,
            }
        return logits
