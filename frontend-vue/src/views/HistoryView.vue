<script setup>
defineOptions({
  name: "HistoryView"
});

import { computed, onMounted, reactive } from "vue";
import { useRouter } from "vue-router";

import {
  deleteDetectionHistory,
  getDetectionHistory,
  getDetectionHistoryDetail
} from "../api/systemApi";
import { useAuthStore } from "../stores/authStore";
import { useConsoleStore } from "../stores/consoleStore";

const router = useRouter();
const auth = useAuthStore();
const store = useConsoleStore();

const state = reactive({
  loading: false,
  openingTaskId: null,
  deletingTaskId: null,
  error: "",
  items: [],
  filters: {
    scope: "mine",
    keyword: "",
    taskStatus: "",
    label: ""
  }
});

const summaryCards = computed(() => {
  const successCount = state.items.filter(item => item.task_status === "SUCCESS").length;
  const reviewCount = state.items.filter(item => item.need_manual_review && item.review_status !== "FINISHED").length;
  const failedCount = state.items.filter(item => item.task_status === "FAILED").length;

  return [
    {
      title: "当前记录",
      value: `${state.items.length}`,
      detail: auth.isAdmin.value && state.filters.scope === "all"
        ? "当前查看的是管理员可见的全部历史记录"
        : "当前列表仅展示你自己的记录"
    },
    {
      title: "已完成任务",
      value: `${successCount}`,
      detail: failedCount ? `另有 ${failedCount} 条失败任务` : "当前没有失败任务"
    },
    {
      title: "待复核记录",
      value: `${reviewCount}`,
      detail: reviewCount ? "这些记录仍在等待人工复核" : "当前没有待复核记录"
    }
  ];
});

const emptyMessage = computed(() => {
  if (state.loading) {
    return "正在加载历史记录";
  }

  return "当前筛选条件下还没有历史记录";
});

async function loadHistory() {
  state.loading = true;
  state.error = "";

  try {
    state.items = await getDetectionHistory(buildParams());
  } catch (error) {
    state.error = error.message || "历史记录加载失败";
  } finally {
    state.loading = false;
  }
}

async function openRecord(item, target = "results") {
  if (!item?.task_id || item.task_status !== "SUCCESS" || !item.result_id) {
    return;
  }

  state.openingTaskId = item.task_id;
  state.error = "";

  try {
    const detail = await getDetectionHistoryDetail(item.task_id);
    store.loadHistoricalDetection(detail);
    router.push({ name: target });
  } catch (error) {
    state.error = error.message || "打开所选记录失败";
  } finally {
    state.openingTaskId = null;
  }
}

async function deleteRecord(item) {
  if (!item?.task_id) {
    return;
  }

  const taskName = item.task_no || `任务 ${item.task_id}`;
  const confirmed = typeof window === "undefined"
    ? true
    : window.confirm(`确认删除 ${taskName} 吗？删除后会一并移除保存的检测结果和解释数据`);

  if (!confirmed) {
    return;
  }

  state.deletingTaskId = item.task_id;
  state.error = "";

  try {
    await deleteDetectionHistory(item.task_id);
    state.items = state.items.filter(current => current.task_id !== item.task_id);
  } catch (error) {
    state.error = error.message || "删除所选记录失败";
  } finally {
    state.deletingTaskId = null;
  }
}

function buildParams() {
  return {
    scope: auth.isAdmin.value ? state.filters.scope : "mine",
    keyword: state.filters.keyword.trim(),
    task_status: state.filters.taskStatus,
    label: state.filters.label
  };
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

function canOpen(item) {
  return item.task_status === "SUCCESS" && Boolean(item.result_id);
}

function canDelete(item) {
  return Boolean(item?.task_id);
}

onMounted(() => {
  window.setTimeout(() => {
    void loadHistory();
  }, 0);
});
</script>

<template>
  <section class="page-stack">
    <section class="surface-card">
      <div class="section-head wide-head">
        <div>
          <p class="section-kicker">历史记录</p>
          <h3>筛选并打开过去的检测任务</h3>
        </div>
        <div class="hero-button-row">
          <button class="primary-button" type="button" :disabled="state.loading" @click="loadHistory">
            {{ state.loading ? "刷新中" : "刷新历史记录" }}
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
          <p class="section-kicker">筛选条件</p>
          <h3>快速找到目标记录</h3>
        </div>

        <div class="history-toolbar">
          <input
            v-model="state.filters.keyword"
            type="text"
            placeholder="任务编号 / 事件编号 / 提交人"
            @keyup.enter="loadHistory"
          />
          <select v-model="state.filters.taskStatus">
            <option value="">全部状态</option>
            <option value="SUCCESS">已完成</option>
            <option value="RUNNING">处理中</option>
            <option value="FAILED">失败</option>
          </select>
          <select v-model="state.filters.label">
            <option value="">全部标签</option>
            <option value="rumour">谣言</option>
            <option value="non-rumour">非谣言</option>
          </select>
          <select v-if="auth.isAdmin.value" v-model="state.filters.scope">
            <option value="mine">只看我的</option>
            <option value="all">查看全部</option>
          </select>
          <button class="soft-button" type="button" :disabled="state.loading" @click="loadHistory">应用筛选</button>
        </div>
      </div>

      <div class="admin-table-wrap">
        <table class="admin-table">
          <thead>
            <tr>
              <th>任务</th>
              <th>事件</th>
              <th v-if="auth.isAdmin.value && state.filters.scope === 'all'">提交人</th>
              <th>结果</th>
              <th>复核状态</th>
              <th>时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in state.items"
              :key="item.task_id"
              v-memo="[item.task_id, item.task_status, item.review_status, state.openingTaskId, state.deletingTaskId]"
            >
              <td>
                <strong>{{ item.task_no }}</strong>
                <div class="table-subtext">模式：{{ item.request_mode_display || item.request_mode || "-" }}</div>
                <div class="table-subtext">重点数量：{{ item.top_k || "-" }}</div>
              </td>
              <td>
                <strong>{{ item.event_id || "-" }}</strong>
                <div class="table-subtext">{{ item.event_title || "-" }}</div>
                <div class="history-summary">{{ item.source_summary || "-" }}</div>
              </td>
              <td v-if="auth.isAdmin.value && state.filters.scope === 'all'">
                <strong>{{ item.submitter_name || "-" }}</strong>
                <div class="table-subtext">用户 ID：{{ item.submitter_user_id || "-" }}</div>
              </td>
              <td>
                <div class="badge-row">
                  <span
                    class="status-badge"
                    :class="item.task_status === 'SUCCESS' ? 'is-success' : item.task_status === 'FAILED' ? 'is-danger' : 'is-warn'"
                  >
                    {{ item.task_status_display || item.task_status || "-" }}
                  </span>
                </div>
                <div class="table-subtext">{{ item.review_final_label ? "模型标签" : "结果标签" }}：{{ item.label_display || item.label || "-" }}</div>
                <div class="table-subtext">置信度：{{ formatPercent(item.confidence) }}</div>
                <div v-if="item.error_message" class="table-subtext">{{ item.error_message }}</div>
              </td>
              <td>
                <div class="table-subtext">{{ item.review_status_display || item.review_status || "-" }}</div>
                <div v-if="item.review_final_label" class="table-subtext">最终标签：{{ item.review_final_label_display || item.review_final_label || "-" }}</div>
                <div v-if="item.manual_review_reason" class="history-summary">{{ item.manual_review_reason }}</div>
              </td>
              <td>
                <div class="table-subtext">创建：{{ formatDateTime(item.created_at) }}</div>
                <div class="table-subtext">完成：{{ formatDateTime(item.finished_at) }}</div>
              </td>
              <td>
                <div class="action-group">
                  <button
                    class="soft-button admin-action-button"
                    type="button"
                    :disabled="!canOpen(item) || state.openingTaskId === item.task_id || state.deletingTaskId === item.task_id"
                    @click="openRecord(item, 'results')"
                  >
                    {{ state.openingTaskId === item.task_id ? "打开中" : "查看结果" }}
                  </button>
                  <button
                    class="accent-button admin-action-button"
                    type="button"
                    :disabled="!canOpen(item) || state.openingTaskId === item.task_id || state.deletingTaskId === item.task_id"
                    @click="openRecord(item, 'analysis')"
                  >
                    打开分析
                  </button>
                  <button
                    class="soft-button admin-action-button"
                    type="button"
                    :disabled="!canDelete(item) || state.openingTaskId === item.task_id || state.deletingTaskId === item.task_id"
                    @click="deleteRecord(item)"
                  >
                    {{ state.deletingTaskId === item.task_id ? "删除中" : "删除" }}
                  </button>
                </div>
              </td>
            </tr>
            <tr v-if="state.items.length === 0">
              <td :colspan="auth.isAdmin.value && state.filters.scope === 'all' ? 7 : 6" class="table-empty">
                {{ emptyMessage }}
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </section>
</template>

<style scoped>
.history-toolbar {
  display: grid;
  gap: 0.9rem;
  grid-template-columns: minmax(220px, 1.4fr) repeat(3, minmax(150px, 0.7fr)) auto;
  align-items: center;
}

.history-toolbar > * {
  min-width: 0;
}

.history-summary {
  margin-top: 0.35rem;
  color: rgba(203, 213, 225, 0.72);
  line-height: 1.5;
  overflow-wrap: anywhere;
}

@media (max-width: 960px) {
  .history-toolbar {
    grid-template-columns: 1fr;
  }
}
</style>
