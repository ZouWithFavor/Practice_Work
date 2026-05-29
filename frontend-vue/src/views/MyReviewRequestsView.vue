<script setup>
defineOptions({
  name: "MyReviewRequestsView"
});

import { computed, onMounted, reactive } from "vue";

import { getMyManualReviewRequests } from "../api/systemApi";

const state = reactive({
  loading: false,
  error: "",
  items: [],
  filters: {
    status: "",
    keyword: ""
  }
});

const filteredItems = computed(() => {
  const keyword = state.filters.keyword.trim().toLowerCase();
  const status = state.filters.status;

  return state.items.filter(item => {
    const matchesStatus = !status || item.status === status;
    const text = [
      item.id,
      item.event_code,
      item.event_title,
      item.source_summary,
      item.apply_reason,
      item.final_comment,
      item.assigned_admin_name,
      item.predicted_label_display,
      item.final_label_display
    ].filter(value => value !== undefined && value !== null).join(" ").toLowerCase();

    return matchesStatus && (!keyword || text.includes(keyword));
  });
});

const summaryCards = computed(() => {
  const pendingCount = state.items.filter(item => ["PENDING", "ASSIGNED", "IN_REVIEW"].includes(item.status)).length;
  const finishedCount = state.items.filter(item => item.status === "FINISHED").length;

  return [
    {
      title: "我的申请",
      value: `${state.items.length}`,
      detail: "仅展示当前登录账号提交的人工复核申请"
    },
    {
      title: "处理中",
      value: `${pendingCount}`,
      detail: pendingCount ? "等待管理员接单或提交结论" : "当前没有待处理申请"
    },
    {
      title: "已完成",
      value: `${finishedCount}`,
      detail: finishedCount ? "可查看最终判定与复核意见" : "暂无已完成复核结果"
    }
  ];
});

async function loadRequests() {
  state.loading = true;
  state.error = "";

  try {
    state.items = await getMyManualReviewRequests();
  } catch (error) {
    state.items = [];
    state.error = error.message || "我的申请加载失败";
  } finally {
    state.loading = false;
  }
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

onMounted(() => {
  window.setTimeout(() => {
    void loadRequests();
  }, 0);
});
</script>

<template>
  <section class="page-stack">
    <section class="surface-card">
      <div class="section-head wide-head">
        <div>
          <p class="section-kicker">我的申请</p>
          <h3>查看已提交的人工复核进度</h3>
        </div>
        <div class="hero-button-row">
          <button class="primary-button" type="button" :disabled="state.loading" @click="loadRequests">
            {{ state.loading ? "刷新中" : "刷新申请" }}
          </button>
        </div>
      </div>

      <div class="mini-card-grid">
        <article v-for="card in summaryCards" :key="card.title" class="mini-card">
          <span class="mini-label">{{ card.title }}</span>
          <strong class="mini-value">{{ card.value }}</strong>
          <p class="mini-detail">{{ card.detail }}</p>
        </article>
      </div>
    </section>

    <p v-if="state.error" class="inline-feedback error-text">{{ state.error }}</p>

    <section class="surface-card">
      <div class="section-head wide-head">
        <div>
          <p class="section-kicker">申请筛选</p>
          <h3>按状态或关键词查找申请单</h3>
        </div>

        <div class="review-request-toolbar">
          <input
            v-model="state.filters.keyword"
            type="text"
            placeholder="申请单 / 事件 / 复核意见"
          />
          <select v-model="state.filters.status">
            <option value="">全部状态</option>
            <option value="PENDING">待处理</option>
            <option value="ASSIGNED">已接单</option>
            <option value="IN_REVIEW">复核中</option>
            <option value="FINISHED">已完成</option>
            <option value="REJECTED">已驳回</option>
          </select>
        </div>
      </div>

      <div class="my-review-list">
        <article
          v-for="item in filteredItems"
          :key="item.id"
          class="my-review-card"
          v-memo="[item.id, item.status, item.final_label, item.final_comment]"
        >
          <div class="my-review-head">
            <div>
              <strong>申请单 #{{ item.id }}</strong>
              <p>{{ item.event_code || "未命名事件" }}</p>
            </div>
            <span class="request-status" :class="`status-${String(item.status || '').toLowerCase()}`">
              {{ item.status_display || item.status || "-" }}
            </span>
          </div>

          <div class="request-meta">
            <span>模型结论：{{ item.predicted_label_display || item.predicted_label || "-" }}</span>
            <span>置信度：{{ formatPercent(item.predicted_confidence) }}</span>
            <span>申请时间：{{ formatDateTime(item.applied_at) }}</span>
            <span>处理管理员：{{ item.assigned_admin_name || "待分配" }}</span>
          </div>

          <div class="my-review-grid">
            <div class="request-block">
              <strong>事件摘要</strong>
              <p>{{ item.source_summary || item.event_title || "暂无事件摘要" }}</p>
            </div>
            <div class="request-block">
              <strong>申请说明</strong>
              <p>{{ item.apply_reason || "未填写补充说明" }}</p>
            </div>
            <div class="request-block">
              <strong>系统建议原因</strong>
              <p>{{ item.system_review_reason || "当前结果没有记录额外的系统复核原因" }}</p>
            </div>
            <div class="request-block request-result-block">
              <strong>最终复核结果</strong>
              <template v-if="item.status === 'FINISHED'">
                <p>最终判定：{{ item.final_label_display || item.final_label || "-" }}</p>
                <p>复核意见：{{ item.final_comment || "未填写" }}</p>
                <p>完成时间：{{ formatDateTime(item.finished_at) }}</p>
              </template>
              <p v-else>管理员完成复核后，这里会显示最终判定和复核意见。</p>
            </div>
          </div>
        </article>

        <div v-if="!filteredItems.length && !state.loading" class="empty-state-panel compact-empty">
          <p>当前没有符合条件的人工复核申请</p>
        </div>
      </div>
    </section>
  </section>
</template>

<style scoped>
.review-request-toolbar {
  display: grid;
  gap: 0.9rem;
  grid-template-columns: minmax(220px, 1fr) minmax(150px, 0.35fr);
  align-items: center;
}

.my-review-list,
.my-review-card,
.my-review-grid {
  display: grid;
  gap: 16px;
}

.my-review-card {
  padding: 18px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: #ffffff;
}

.my-review-head,
.request-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}

.my-review-head p,
.request-block p {
  margin: 0;
  line-height: 1.7;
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

.my-review-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.request-block {
  display: grid;
  gap: 8px;
  padding: 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: #f8fafc;
}

.request-result-block {
  border-color: rgba(15, 118, 110, 0.32);
  background: #f0fdfa;
}

@media (max-width: 820px) {
  .review-request-toolbar,
  .my-review-grid {
    grid-template-columns: 1fr;
  }
}
</style>
