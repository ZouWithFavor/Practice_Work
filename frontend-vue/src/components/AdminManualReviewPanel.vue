<script setup>
import { onMounted, reactive } from "vue";

import {
  getAdminManualReviewRequests,
  postAdminManualReviewClaim,
  postAdminManualReviewComplete
} from "../api/systemApi";
import { useAuthStore } from "../stores/authStore";

const auth = useAuthStore();

const state = reactive({
  loading: false,
  actionId: null,
  error: "",
  success: "",
  status: "",
  mineOnly: false,
  items: [],
  forms: {}
});

function setMessage({ error = "", success = "" }) {
  state.error = error;
  state.success = success;
}

function ensureForm(item) {
  if (!state.forms[item.id]) {
    state.forms[item.id] = {
      final_label: item.final_label || item.predicted_label || "rumour",
      final_comment: item.final_comment || ""
    };
  }

  return state.forms[item.id];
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

function canClaim(item) {
  return item.status !== "FINISHED" && !item.assigned_admin_id;
}

function canComplete(item) {
  if (item.status === "FINISHED") {
    return false;
  }

  return !item.assigned_admin_id || item.assigned_admin_id === auth.state.user?.id;
}

async function loadRequests() {
  state.loading = true;
  setMessage({});

  try {
    state.items = await getAdminManualReviewRequests({
      status: state.status || undefined,
      mine: state.mineOnly ? true : undefined
    });
    state.items.forEach(item => ensureForm(item));
  } catch (error) {
    state.items = [];
    setMessage({ error: error.message || "人工复核队列加载失败" });
  } finally {
    state.loading = false;
  }
}

async function claimRequest(item) {
  state.actionId = item.id;
  setMessage({});

  try {
    const updated = await postAdminManualReviewClaim(item.id);
    await loadRequests();
    ensureForm(updated);
    setMessage({ success: `申请单 #${updated.id} 已由当前管理员接单` });
  } catch (error) {
    setMessage({ error: error.message || "接单失败" });
  } finally {
    state.actionId = null;
  }
}

async function completeRequest(item) {
  const form = ensureForm(item);
  if (!String(form.final_comment || "").trim()) {
    setMessage({ error: "请填写复核意见后再提交" });
    return;
  }

  state.actionId = item.id;
  setMessage({});

  try {
    const updated = await postAdminManualReviewComplete(item.id, {
      final_label: form.final_label,
      final_comment: form.final_comment.trim()
    });
    await loadRequests();
    ensureForm(updated);
    setMessage({ success: `申请单 #${updated.id} 已完成人工复核` });
  } catch (error) {
    setMessage({ error: error.message || "提交复核结论失败" });
  } finally {
    state.actionId = null;
  }
}

onMounted(() => {
  window.setTimeout(() => {
    void loadRequests();
  }, 0);
});
</script>

<template>
  <section class="surface-card admin-review-panel">
    <div class="section-head wide-head">
      <div>
        <p class="section-kicker">人工复核队列</p>
        <h3>接单、复核并提交最终结论</h3>
      </div>

      <div class="admin-review-toolbar">
        <select v-model="state.status">
          <option value="">全部状态</option>
          <option value="PENDING">待处理</option>
          <option value="IN_REVIEW">复核中</option>
          <option value="FINISHED">已完成</option>
        </select>

        <label class="review-toggle">
          <input v-model="state.mineOnly" type="checkbox" />
          <span>只看我负责的</span>
        </label>

        <button class="soft-button" type="button" :disabled="state.loading" @click="loadRequests">
          {{ state.loading ? "刷新中" : "刷新复核队列" }}
        </button>
      </div>
    </div>

    <p class="panel-copy">
      这里展示用户提交的人工复核申请
      管理员可以先接单，再结合事件摘要、用户说明和系统建议给出最终判定与复核意见
    </p>

    <p v-if="state.error" class="inline-feedback error-text">{{ state.error }}</p>
    <p v-if="state.success" class="inline-feedback success-text">{{ state.success }}</p>

    <div class="admin-review-list">
      <article
        v-for="item in state.items"
        :key="item.id"
        v-memo="[item.id, item.status, item.assigned_admin_id, state.actionId === item.id]"
        class="admin-review-card"
      >
        <div class="admin-review-head">
          <div>
            <strong>申请单 #{{ item.id }}</strong>
            <p>{{ item.event_code || "-" }}</p>
          </div>
          <span class="review-status" :class="`status-${String(item.status || '').toLowerCase()}`">
            {{ item.status_display || item.status || "-" }}
          </span>
        </div>

        <div class="admin-review-meta">
          <span>申请人：{{ item.applicant_name || `用户 #${item.applicant_user_id}` }}</span>
          <span>申请时间：{{ formatDateTime(item.applied_at) }}</span>
          <span>处理管理员：{{ item.assigned_admin_name || "待接单" }}</span>
          <span>模型结论：{{ item.predicted_label_display || item.predicted_label || "-" }} / {{ formatPercent(item.predicted_confidence) }}</span>
        </div>

        <div class="admin-review-grid">
          <div class="review-block">
            <strong>事件摘要</strong>
            <p>{{ item.source_summary || "暂无事件摘要" }}</p>
          </div>

          <div class="review-block">
            <strong>用户申请说明</strong>
            <p>{{ item.apply_reason || "用户没有补充说明" }}</p>
          </div>

          <div class="review-block">
            <strong>系统建议原因</strong>
            <p>{{ item.system_review_reason || "当前结果没有记录到额外的系统复核原因" }}</p>
          </div>

          <div v-if="item.status === 'FINISHED'" class="review-block">
            <strong>最终结论</strong>
            <p>最终判定：{{ item.final_label_display || item.final_label || "-" }}</p>
            <p>复核意见：{{ item.final_comment || "未填写" }}</p>
            <p>完成时间：{{ formatDateTime(item.finished_at) }}</p>
          </div>
        </div>

        <div class="review-action-row">
          <button
            v-if="canClaim(item)"
            class="soft-button"
            type="button"
            :disabled="state.actionId === item.id"
            @click="claimRequest(item)"
          >
            {{ state.actionId === item.id ? "处理中" : "接单复核" }}
          </button>

          <span v-else-if="item.assigned_admin_id && item.assigned_admin_id !== auth.state.user?.id" class="helper-text">
            当前由其他管理员处理
          </span>
        </div>

        <div v-if="canComplete(item)" class="review-form">
          <label class="field compact-field">
            <span>最终判定</span>
            <select v-model="ensureForm(item).final_label">
              <option value="rumour">谣言</option>
              <option value="non-rumour">非谣言</option>
            </select>
          </label>

          <label class="field">
            <span>复核意见</span>
            <textarea
              v-model="ensureForm(item).final_comment"
              maxlength="500"
              placeholder="请填写复核意见，例如依据的传播特征、内容疑点或来源核查结果"
            ></textarea>
          </label>

          <div class="action-group">
            <button
              class="accent-button"
              type="button"
              :disabled="state.actionId === item.id"
              @click="completeRequest(item)"
            >
              {{ state.actionId === item.id ? "提交中" : "提交复核结论" }}
            </button>
          </div>
        </div>
      </article>

      <div v-if="!state.items.length && !state.loading" class="empty-state-panel compact-empty">
        <p>当前没有符合条件的人工复核申请</p>
      </div>
    </div>
  </section>
</template>

<style scoped>
.admin-review-panel,
.admin-review-list,
.admin-review-grid,
.review-form {
  display: grid;
  gap: 16px;
}

.admin-review-toolbar,
.admin-review-head,
.admin-review-meta,
.review-action-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
}

.admin-review-toolbar {
  justify-content: flex-end;
}

.admin-review-toolbar > *,
.admin-review-head > *,
.admin-review-meta > * {
  min-width: 0;
}

.panel-copy,
.admin-review-card p {
  margin: 0;
  line-height: 1.7;
}

.admin-review-card {
  display: grid;
  gap: 14px;
  padding: 18px;
  border-radius: var(--radius-lg);
  border: 1px solid var(--line);
  background: #ffffff;
}

.admin-review-meta {
  color: var(--muted);
  font-size: 0.93rem;
}

.admin-review-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.review-block {
  display: grid;
  gap: 8px;
  padding: 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: #f8fafc;
}

.review-status {
  display: inline-flex;
  align-items: center;
  min-height: 34px;
  padding: 0 12px;
  border-radius: 999px;
  font-size: 0.88rem;
  font-weight: 700;
}

.status-pending,
.status-assigned {
  background: rgba(245, 158, 11, 0.12);
  color: #92400e;
}

.status-in_review {
  background: rgba(56, 189, 248, 0.12);
  color: var(--teal);
}

.status-finished {
  background: rgba(29, 122, 88, 0.12);
  color: var(--success);
}

.status-rejected {
  background: rgba(184, 53, 53, 0.12);
  color: var(--danger);
}

.review-toggle {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 46px;
  padding: 0 14px;
  border-radius: 999px;
  background: rgba(199, 210, 254, 0.07);
  border: 1px solid rgba(199, 210, 254, 0.14);
}

.review-toggle input {
  width: auto;
  margin: 0;
}

.helper-text {
  color: var(--muted);
  font-size: 0.93rem;
  overflow-wrap: anywhere;
}

@media (max-width: 820px) {
  .admin-review-grid {
    grid-template-columns: 1fr;
  }

  .admin-review-toolbar {
    justify-content: flex-start;
  }
}
</style>
