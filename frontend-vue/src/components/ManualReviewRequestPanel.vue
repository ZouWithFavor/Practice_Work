<script setup>
import { computed, reactive, watch } from "vue";

import {
  getMyManualReviewRequests,
  postManualReviewRequest
} from "../api/systemApi";

const props = defineProps({
  eventId: {
    type: String,
    default: ""
  },
  resultId: {
    type: Number,
    default: null
  },
  manualReview: {
    type: Object,
    default: () => ({})
  }
});

const state = reactive({
  loading: false,
  submitting: false,
  error: "",
  success: "",
  applyReason: "",
  requests: []
});

const activeRequest = computed(() => {
  return state.requests.find(item => ["PENDING", "ASSIGNED", "IN_REVIEW"].includes(item.status));
});

const suggestedReason = computed(() => {
  return props.manualReview?.reason || "希望管理员对当前检测结果进行人工复核";
});

const canSubmit = computed(() => {
  return Boolean(props.resultId) && !state.submitting && !activeRequest.value;
});

function setMessage({ error = "", success = "" }) {
  state.error = error;
  state.success = success;
}

function formatDateTime(value) {
  if (!value) {
    return "-";
  }

  return String(value).replace("T", " ").slice(0, 19);
}

function formatPercent(value) {
  if (typeof value !== "number") {
    return "-";
  }

  return `${(value * 100).toFixed(2)}%`;
}

async function loadRequests() {
  if (!props.eventId) {
    state.requests = [];
    return;
  }

  state.loading = true;
  setMessage({});

  try {
    state.requests = await getMyManualReviewRequests({
      event_id: props.eventId
    });
  } catch (error) {
    state.requests = [];
    setMessage({ error: error.message || "人工复核记录加载失败" });
  } finally {
    state.loading = false;
  }
}

async function submitRequest() {
  if (!props.resultId) {
    setMessage({ error: "当前结果还没有对应的检测记录，无法提交人工复核申请" });
    return;
  }

  state.submitting = true;
  setMessage({});

  try {
    await postManualReviewRequest({
      result_id: props.resultId,
      apply_reason: state.applyReason.trim() || suggestedReason.value
    });
    await loadRequests();
    state.applyReason = suggestedReason.value;
    setMessage({ success: "人工复核申请已提交，管理员会在后台继续处理" });
  } catch (error) {
    await loadRequests();
    setMessage({ error: error.message || "人工复核申请提交失败" });
  } finally {
    state.submitting = false;
  }
}

watch(
  () => [props.eventId, props.resultId],
  async () => {
    if (!state.applyReason) {
      state.applyReason = suggestedReason.value;
    }

    await loadRequests();
  },
  { immediate: true }
);

watch(
  () => props.manualReview?.reason,
  reason => {
    if (!state.applyReason && reason) {
      state.applyReason = reason;
    }
  },
  { immediate: true }
);
</script>

<template>
  <section class="surface-card manual-review-panel">
    <div class="section-head wide-head">
      <div>
        <p class="section-kicker">人工复核申请</p>
        <h3>对结果有疑问时，可以提交人工复核</h3>
      </div>
      <button class="soft-button" type="button" :disabled="state.loading" @click="loadRequests">
        {{ state.loading ? "刷新中" : "刷新申请记录" }}
      </button>
    </div>

    <p class="panel-copy">
      当你认为当前结果仍需人工判断，或系统已经提示建议复核时，可以在这里提交申请管理员会结合检测结论、触发原因和补充说明给出最终意见
    </p>

    <p v-if="state.error" class="inline-feedback error-text">{{ state.error }}</p>
    <p v-if="state.success" class="inline-feedback success-text">{{ state.success }}</p>

    <article v-if="activeRequest" class="request-banner">
      <strong>当前事件已有一条处理中或待处理的人工复核申请</strong>
      <p>
        状态：{{ activeRequest.status_display || activeRequest.status || "-" }} /
        处理管理员：{{ activeRequest.assigned_admin_name || "待管理员接单" }} /
        申请时间：{{ formatDateTime(activeRequest.applied_at) }}
      </p>
    </article>

    <div v-else class="review-form">
      <label class="field">
        <span>申请说明</span>
        <textarea
          v-model="state.applyReason"
          maxlength="500"
          placeholder="请写明希望重点核查的内容，例如来源真实性、异常传播节点或关键措辞"
        ></textarea>
      </label>

      <div class="action-group">
        <button class="accent-button" type="button" :disabled="!canSubmit" @click="submitRequest">
          {{ state.submitting ? "提交中" : "提交人工复核申请" }}
        </button>
        <span class="helper-text">
          {{ props.manualReview?.needed ? "当前结果已经触发系统的人工复核提示" : "即使系统没有主动提示，也可以手动提交申请" }}
        </span>
      </div>
    </div>

    <div class="request-history">
      <article v-for="item in state.requests" :key="item.id" class="request-card">
        <div class="request-head">
          <div>
            <strong>申请单 #{{ item.id }}</strong>
            <p>{{ item.event_code || props.eventId || "-" }}</p>
          </div>
          <span class="request-status" :class="`status-${String(item.status || '').toLowerCase()}`">
            {{ item.status_display || item.status || "-" }}
          </span>
        </div>

        <div class="request-meta">
          <span>模型结论：{{ item.predicted_label_display || item.predicted_label || "-" }}</span>
          <span>置信度：{{ formatPercent(item.predicted_confidence) }}</span>
          <span>提交时间：{{ formatDateTime(item.applied_at) }}</span>
          <span>处理管理员：{{ item.assigned_admin_name || "待分配" }}</span>
        </div>

        <div class="request-grid">
          <div class="request-block">
            <strong>申请说明</strong>
            <p>{{ item.apply_reason || "未填写补充说明" }}</p>
          </div>

          <div class="request-block">
            <strong>系统建议原因</strong>
            <p>{{ item.system_review_reason || "当前结果没有记录额外的系统复核原因" }}</p>
          </div>
        </div>

        <div v-if="item.status === 'FINISHED'" class="request-result">
          <strong>管理员复核结果</strong>
          <p>最终判定：{{ item.final_label_display || item.final_label || "-" }}</p>
          <p>复核意见：{{ item.final_comment || "未填写" }}</p>
          <p>完成时间：{{ formatDateTime(item.finished_at) }}</p>
        </div>
      </article>

      <div v-if="!state.requests.length && !state.loading" class="empty-state-panel compact-empty">
        <p>当前事件还没有人工复核申请记录</p>
      </div>
    </div>
  </section>
</template>

<style scoped>
.manual-review-panel,
.review-form,
.request-history,
.request-grid {
  display: grid;
  gap: 16px;
}

.panel-copy,
.request-card p {
  margin: 0;
  line-height: 1.7;
}

.request-banner,
.request-card {
  display: grid;
  gap: 12px;
  padding: 18px;
  border-radius: 12px;
  border: 1px solid var(--line);
  background: #ffffff;
}

.request-banner {
  border-color: #f59e0b;
  background: #fffbeb;
}

.request-head,
.request-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}

.request-meta {
  color: var(--muted);
  font-size: 0.93rem;
  justify-content: flex-start;
}

.request-status {
  display: inline-flex;
  align-items: center;
  min-height: 32px;
  padding: 0 12px;
  border-radius: 999px;
  font-size: 0.86rem;
  font-weight: 800;
}

.status-pending,
.status-assigned {
  background: rgba(245, 158, 11, 0.12);
  color: #b45309;
}

.status-in_review {
  background: rgba(14, 165, 233, 0.12);
  color: var(--primary-strong);
}

.status-finished {
  background: var(--success-soft);
  color: var(--success);
}

.status-rejected {
  background: var(--danger-soft);
  color: var(--danger);
}

.request-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.request-block,
.request-result {
  display: grid;
  gap: 8px;
  padding: 16px;
  border-radius: 10px;
  border: 1px solid var(--line);
  background: #f8fafc;
}

.helper-text {
  color: var(--muted);
  font-size: 0.93rem;
  overflow-wrap: anywhere;
}

@media (max-width: 820px) {
  .request-grid {
    grid-template-columns: 1fr;
  }
}
</style>
