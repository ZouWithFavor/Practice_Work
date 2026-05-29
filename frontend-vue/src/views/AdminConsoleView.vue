<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from "vue";

import AdminManualReviewPanel from "../components/AdminManualReviewPanel.vue";
import {
  deleteAdminLog,
  deleteAdminModel,
  getAdminLogs,
  getAdminModels,
  getAdminTrainingJobLog,
  getAdminTrainingJobs,
  getAdminUsers,
  postAdminSwitchModel,
  postAdminTrainingJob,
  postAdminUserRoles,
  postAdminUserStatus
} from "../api/systemApi";
import { useAuthStore } from "../stores/authStore";

const auth = useAuthStore();
const TRAINING_REFRESH_INTERVAL_MS = 1800;

const tabs = [
  { key: "overview", label: "管理员主页" },
  { key: "training", label: "模型训练" },
  { key: "reviews", label: "人工复核" },
  { key: "models", label: "模型管理" },
  { key: "users", label: "用户管理" },
  { key: "logs", label: "系统日志" }
];

const state = reactive({
  loading: false,
  error: "",
  success: "",
  activeTab: "overview",
  users: [],
  models: [],
  trainingJobs: [],
  logs: [],
  deletingLogId: null,
  deletingModelId: null,
  userKeyword: "",
  userStatus: "",
  trainingForm: {
    job_name: "传播结构模型训练任务",
    dataset_key: "EN_PHEME",
    epochs: 20,
    min_diffusion_size: 3
  },
  trainingMonitor: {
    selectedJobId: null,
    loading: false,
    latestLine: "",
    stageDisplay: "",
    currentEpoch: null,
    totalEpochs: null,
    progressPercent: null,
    lines: [],
    checkpointPath: "",
    artifactPath: "",
    reportPath: "",
    logPath: "",
    statusDisplay: ""
  }
});

let trainingPollTimer = null;
const loadedTabs = new Set();
const trainingConsoleRef = ref(null);

const selectedTrainingJob = computed(() => {
  return state.trainingJobs.find(job => job.id === state.trainingMonitor.selectedJobId) || state.trainingJobs[0] || null;
});

const displayedTrainingLines = computed(() => {
  return state.trainingMonitor.lines.map(formatTrainingLogLine);
});

const summaryCards = computed(() => {
  const adminCount = state.users.filter(user => user.has_admin_role).length;
  const enabledUserCount = state.users.filter(user => user.status === 1).length;
  const runningJobs = state.trainingJobs.filter(job => job.status === "RUNNING").length;
  const currentModel = state.models.find(model => model.is_current);
  const pendingReviews = state.logs.filter(log => log.biz_type === "MANUAL_REVIEW_REQUEST").length;

  return [
    {
      title: "启用用户",
      value: `${enabledUserCount}`,
      detail: `管理员 ${adminCount} 人`
    },
    {
      title: "训练任务",
      value: `${state.trainingJobs.length}`,
      detail: runningJobs ? `运行中 ${runningJobs} 个` : "当前没有运行中的任务"
    },
    {
      title: "当前模型",
      value: currentModel?.version_code || "未上线",
      detail: currentModel ? displayDataset(currentModel.dataset_name) : "等待模型切换"
    },
    {
      title: "后台事件",
      value: `${pendingReviews}`,
      detail: "最近日志中的复核相关操作"
    }
  ];
});

const trainingTimeline = computed(() => {
  const stage = state.trainingMonitor.stageDisplay || "等待日志";
  const epochText = state.trainingMonitor.currentEpoch && state.trainingMonitor.totalEpochs
    ? `第 ${state.trainingMonitor.currentEpoch} / ${state.trainingMonitor.totalEpochs} 轮`
    : "尚未进入训练轮次";

  return [
    {
      title: "当前阶段",
      value: stage,
      detail: state.trainingMonitor.statusDisplay || selectedTrainingJob.value?.status_display || "-"
    },
    {
      title: "训练轮次",
      value: epochText,
      detail: state.trainingMonitor.progressPercent != null
        ? `已完成 ${state.trainingMonitor.progressPercent.toFixed(1)}%`
        : "等待进度信息"
    },
    {
      title: "最新输出",
      value: formatTrainingLogLine(state.trainingMonitor.latestLine) || "暂无输出",
      detail: selectedTrainingJob.value?.job_no || "-"
    }
  ];
});

function formatDateTime(value) {
  if (!value) {
    return "-";
  }
  return String(value).replace("T", " ").slice(0, 19);
}

function displayLanguage(code) {
  const normalized = String(code || "").trim().toLowerCase();
  if (normalized === "zh") {
    return "中文";
  }
  if (normalized === "en") {
    return "英文";
  }
  return code || "-";
}

function displayDataset(value) {
  const normalized = String(value || "").trim().toUpperCase();
  if (normalized === "EN_PHEME" || normalized === "PHEME_FIXED_SPLIT") {
    return "英文固定划分数据集";
  }
  if (normalized === "ZH_WEIBO" || normalized === "WEIBO_FIXED_SPLIT") {
    return "中文固定划分数据集";
  }
  return value || "-";
}

function displayModelName(value) {
  return String(value || "-").replaceAll("GCAN", "传播结构模型");
}

function displayBizType(value) {
  const normalized = String(value || "").trim().toUpperCase();
  const map = {
    SYS_USER: "用户账号",
    SYS_USER_ROLE: "用户角色",
    MODEL_VERSION: "模型版本",
    TRAINING_JOB: "训练任务",
    MANUAL_REVIEW_REQUEST: "人工复核申请",
    DETECT_TASK: "检测任务",
    DETECT_RESULT: "检测结果"
  };
  return map[normalized] || value || "";
}

function formatLogTarget(log) {
  if (log.biz_type || log.biz_id) {
    return [displayBizType(log.biz_type), log.biz_id].filter(Boolean).join(" / ");
  }
  return "操作信息已记录";
}

function formatTrainingLogLine(line) {
  const text = String(line || "").trim();
  if (!text) {
    return "";
  }

  const lower = text.toLowerCase();
  const exactMap = new Map([
    ["[system] training job created", "训练任务已创建"],
    ["[system] dataset preparation started", "数据集准备已开始"],
    ["[system] dataset preparation finished", "数据集准备已完成"],
    ["[system] dataset preparation failed", "数据集准备失败"],
    ["[system] training started", "模型训练已开始"],
    ["[system] training process failed", "模型训练进程失败"],
    ["[system] artifact export started", "推理模型导出已开始"],
    ["[system] artifact export failed", "推理模型导出失败"],
    ["[system] training finished", "模型训练已完成"]
  ]);

  if (exactMap.has(lower)) {
    return exactMap.get(lower);
  }

  if (lower.startsWith("[system] training failed:")) {
    return text.replace(/^\[SYSTEM\]\s*training failed:/i, "模型训练失败：");
  }
  if (lower.startsWith("[system] model version archived before training finished")) {
    return "训练完成前模型版本已删除";
  }

  return text
    .replace(/\bEpoch\s+(\d+)\/(\d+)\b/gi, "第 $1 / $2 轮")
    .replace(/\bfixed split metrics:/gi, "固定划分指标：")
    .replace(/\baverage metrics over fixed split runs/gi, "固定划分平均指标")
    .replace(/\bexplainability_html=/gi, "解释报告：")
    .replace(/\bcheckpoint\b/gi, "检查点")
    .replace(/\bartifact\b/gi, "推理模型文件")
    .replace(/\breport\b/gi, "报告")
    .replace(/\blog\b/gi, "日志")
    .replaceAll("GCAN", "传播结构模型")
    .replace(/\u3002/g, "");
}

function setMessage({ error = "", success = "" }) {
  state.error = error;
  state.success = success;
}

function selectTab(key) {
  state.activeTab = key;
  void loadTabData(key);
  updateTrainingPolling();
}

async function handleLogout() {
  await auth.logout();
  window.location.href = "/login";
}

async function loadUsers() {
  const params = {};
  if (state.userKeyword.trim()) {
    params.keyword = state.userKeyword.trim();
  }
  if (state.userStatus !== "") {
    params.status = state.userStatus;
  }
  state.users = await getAdminUsers(params);
}

async function loadModels() {
  state.models = await getAdminModels();
}

async function loadTrainingJobs() {
  state.trainingJobs = await getAdminTrainingJobs();
  if (!state.trainingMonitor.selectedJobId && state.trainingJobs.length) {
    state.trainingMonitor.selectedJobId = state.trainingJobs[0].id;
  }
}

async function loadLogs() {
  state.logs = await getAdminLogs();
}

async function loadTrainingMonitor(jobId = state.trainingMonitor.selectedJobId) {
  if (!jobId) {
    return;
  }

  state.trainingMonitor.loading = true;

  try {
    const response = await getAdminTrainingJobLog(jobId, { lines: 240 });
    state.trainingMonitor.selectedJobId = response.id;
    state.trainingMonitor.latestLine = response.latest_line || "";
    state.trainingMonitor.stageDisplay = response.stage_display || "";
    state.trainingMonitor.currentEpoch = response.current_epoch;
    state.trainingMonitor.totalEpochs = response.total_epochs;
    state.trainingMonitor.progressPercent = response.progress_percent;
    state.trainingMonitor.lines = Array.isArray(response.lines) ? response.lines : [];
    state.trainingMonitor.checkpointPath = response.checkpoint_path || "";
    state.trainingMonitor.artifactPath = response.artifact_path || "";
    state.trainingMonitor.reportPath = response.report_path || "";
    state.trainingMonitor.logPath = response.log_path || "";
    state.trainingMonitor.statusDisplay = response.status_display || response.status || "";
    await scrollTrainingConsoleToBottom();
  } catch (error) {
    setMessage({ error: error.message || "训练日志加载失败" });
  } finally {
    state.trainingMonitor.loading = false;
  }
}

async function scrollTrainingConsoleToBottom() {
  await nextTick();
  const consoleElement = trainingConsoleRef.value;
  if (!consoleElement) {
    return;
  }
  consoleElement.scrollTop = consoleElement.scrollHeight;
}

function startTrainingPolling() {
  stopTrainingPolling();
  trainingPollTimer = window.setInterval(async () => {
    const current = selectedTrainingJob.value;
    if (!current) {
      return;
    }

    if (current.status === "RUNNING") {
      await Promise.all([loadTrainingJobs(), loadTrainingMonitor(current.id)]);
    }
  }, TRAINING_REFRESH_INTERVAL_MS);
}

function stopTrainingPolling() {
  if (trainingPollTimer) {
    window.clearInterval(trainingPollTimer);
    trainingPollTimer = null;
  }
}

function updateTrainingPolling() {
  if (state.activeTab === "training") {
    startTrainingPolling();
    return;
  }

  stopTrainingPolling();
}

async function loadOverviewData() {
  await Promise.all([loadUsers(), loadModels(), loadTrainingJobs(), loadLogs()]);
}

async function loadTabData(tab = state.activeTab, options = {}) {
  const { force = false } = options;

  if (!force && loadedTabs.has(tab)) {
    return;
  }

  state.loading = true;
  setMessage({});

  try {
    if (tab === "overview") {
      await loadOverviewData();
    } else if (tab === "training") {
      await loadTrainingJobs();
      await loadTrainingMonitor();
    } else if (tab === "models") {
      await loadModels();
    } else if (tab === "users") {
      await loadUsers();
    } else if (tab === "logs") {
      await loadLogs();
    }

    loadedTabs.add(tab);
  } catch (error) {
    setMessage({ error: error.message || "后台数据加载失败" });
  } finally {
    state.loading = false;
  }
}

async function removeLog(log) {
  if (!log?.id) {
    return;
  }

  const confirmed = typeof window === "undefined"
    ? true
    : window.confirm(`确认删除日志 #${log.id} 吗？`);
  if (!confirmed) {
    return;
  }

  state.deletingLogId = log.id;
  setMessage({});
  try {
    await deleteAdminLog(log.id);
    state.logs = state.logs.filter(item => item.id !== log.id);
    setMessage({ success: `日志 #${log.id} 已删除` });
  } catch (error) {
    setMessage({ error: error.message || "删除所选日志失败" });
  } finally {
    state.deletingLogId = null;
  }
}

async function refreshAll() {
  loadedTabs.delete(state.activeTab);
  await loadTabData(state.activeTab, { force: true });
}

function isCurrentUser(user) {
  return user.id === auth.state.user?.id;
}

async function toggleUserStatus(user) {
  try {
    const updated = await postAdminUserStatus(user.id, {
      status: user.status === 1 ? 0 : 1
    });
    state.users = state.users.map(item => item.id === updated.id ? updated : item);
    setMessage({ success: `已更新用户 ${updated.username} 的账号状态` });
  } catch (error) {
    setMessage({ error: error.message || "更新用户状态失败" });
  }
}

async function toggleAdminRole(user) {
  const nextRoles = new Set(user.roles || ["USER"]);
  nextRoles.add("USER");
  if (user.has_admin_role) {
    nextRoles.delete("ADMIN");
  } else {
    nextRoles.add("ADMIN");
  }

  try {
    const updated = await postAdminUserRoles(user.id, {
      roles: Array.from(nextRoles)
    });
    state.users = state.users.map(item => item.id === updated.id ? updated : item);
    setMessage({ success: `已更新用户 ${updated.username} 的角色权限` });
  } catch (error) {
    setMessage({ error: error.message || "更新用户角色失败" });
  }
}

async function submitTrainingJob() {
  setMessage({});
  try {
    const response = await postAdminTrainingJob(state.trainingForm);
    await Promise.all([loadTrainingJobs(), loadModels()]);
    loadedTabs.delete("models");
    loadedTabs.delete("overview");
    state.trainingMonitor.selectedJobId = response.id;
    await loadTrainingMonitor(response.id);
    state.activeTab = "training";
    loadedTabs.add("training");
    updateTrainingPolling();
    setMessage({ success: `训练任务 ${response.job_no} 已创建` });
  } catch (error) {
    setMessage({ error: error.message || "创建训练任务失败" });
  }
}

async function switchModel(model) {
  try {
    const updated = await postAdminSwitchModel({
      model_version_id: model.id,
      switch_reason: "管理员在工作台手动切换模型"
    });
    await loadModels();
    loadedTabs.delete("overview");
    setMessage({ success: `已切换到模型 ${updated.version_code}` });
  } catch (error) {
    setMessage({ error: error.message || "切换模型失败" });
  }
}

async function removeModel(model) {
  if (!model?.id || model.is_current) {
    return;
  }

  const confirmed = typeof window === "undefined"
    ? true
    : window.confirm(`确认删除模型 ${model.version_code} 吗？删除后会从模型列表移除`);
  if (!confirmed) {
    return;
  }

  state.deletingModelId = model.id;
  setMessage({});
  try {
    await deleteAdminModel(model.id);
    state.models = state.models.filter(item => item.id !== model.id);
    loadedTabs.delete("overview");
    setMessage({ success: `模型 ${model.version_code} 已删除` });
  } catch (error) {
    setMessage({ error: error.message || "删除模型失败" });
  } finally {
    state.deletingModelId = null;
  }
}

async function handleSelectTrainingJob(job) {
  state.trainingMonitor.selectedJobId = job.id;
  await loadTrainingMonitor(job.id);
}

onMounted(async () => {
  window.setTimeout(() => {
    void loadTabData("overview");
  }, 0);
});

watch(
  () => state.trainingMonitor.lines.length,
  () => {
    if (state.activeTab === "training") {
      void scrollTrainingConsoleToBottom();
    }
  }
);

onBeforeUnmount(() => {
  stopTrainingPolling();
});
</script>

<template>
  <section class="page-stack">
    <section class="surface-card admin-console-shell">
      <div class="section-head wide-head admin-page-head">
        <div>
          <p class="section-kicker">管理后台</p>
          <h3>后台工作区</h3>
          <p class="section-copy">通过分区处理用户、训练、复核、模型与日志，选择功能后在右侧执行具体操作</p>
        </div>
        <div class="admin-head-actions">
          <button class="primary-button" type="button" :disabled="state.loading" @click="refreshAll">
            {{ state.loading ? "刷新中" : "刷新后台数据" }}
          </button>
          <button class="topbar-logout-button" type="button" @click="handleLogout">
            退出登录
          </button>
        </div>
      </div>

      <div class="feature-hero-side admin-summary-strip">
        <article v-for="card in summaryCards" :key="card.title" class="mini-card">
          <span class="mini-label">{{ card.title }}</span>
          <strong class="mini-value">{{ card.value }}</strong>
          <p class="mini-detail">{{ card.detail }}</p>
        </article>
      </div>

      <p v-if="state.error" class="inline-feedback error-text">{{ state.error }}</p>
      <p v-if="state.success" class="inline-feedback success-text">{{ state.success }}</p>

      <div class="admin-workbench-grid">
        <aside class="admin-workbench-nav">
          <div class="admin-nav-list">
            <button
              v-for="tab in tabs"
              :key="tab.key"
              class="admin-nav-button"
              :class="{ 'is-active': state.activeTab === tab.key }"
              type="button"
              @click="selectTab(tab.key)"
            >
              {{ tab.label }}
            </button>
          </div>
        </aside>

        <div class="admin-workbench-content">
          <section v-if="state.activeTab === 'overview'" class="surface-card admin-console-panel">
            <div class="section-head">
              <div>
                <p class="section-kicker">工作台概览</p>
                <h3>当前后台核心状态</h3>
              </div>
            </div>

            <div class="admin-panel-grid">
              <article class="admin-stage-card">
                <strong>运行中的训练</strong>
                <p>{{ state.trainingJobs.filter(job => job.status === "RUNNING").length }} 个任务正在执行</p>
              </article>
              <article class="admin-stage-card">
                <strong>当前在线模型</strong>
                <p>{{ state.models.find(model => model.is_current)?.version_code || "暂无在线模型" }}</p>
              </article>
              <article class="admin-stage-card">
                <strong>用户状态</strong>
                <p>{{ state.users.filter(user => user.status === 1).length }} 个账号处于启用状态</p>
              </article>
              <article class="admin-stage-card">
                <strong>最近日志</strong>
                <p>{{ state.logs[0]?.operation_name || "暂无操作记录" }}</p>
              </article>
            </div>
          </section>

          <section v-if="state.activeTab === 'training'" class="surface-card admin-console-panel">
            <div class="section-head">
              <div>
                <p class="section-kicker">模型训练</p>
                <h3>创建训练任务并查看训练输出</h3>
              </div>
            </div>

            <div class="admin-form-grid training-form-grid">
              <label class="field">
                <span>任务名称</span>
                <input v-model="state.trainingForm.job_name" type="text" maxlength="100" />
              </label>
              <label class="field">
                <span>训练数据集</span>
                <select v-model="state.trainingForm.dataset_key">
                  <option value="EN_PHEME">英文数据集</option>
                  <option value="ZH_WEIBO">中文数据集</option>
                </select>
              </label>
              <label class="field">
                <span>训练轮数</span>
                <input v-model.number="state.trainingForm.epochs" type="number" min="1" />
              </label>
              <label class="field">
                <span>最小传播规模</span>
                <input v-model.number="state.trainingForm.min_diffusion_size" type="number" min="1" />
              </label>
              <button class="primary-button" type="button" @click="submitTrainingJob">创建训练任务</button>
            </div>

            <div class="training-monitor">
              <div class="admin-table-wrap">
                <table class="admin-table">
                  <thead>
                    <tr>
                      <th>任务</th>
                      <th>语种 / 数据集</th>
                      <th>状态</th>
                      <th>时间</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr
                      v-for="job in state.trainingJobs"
                      :key="job.id"
                      v-memo="[job.id, job.status, job.status_display, state.trainingMonitor.selectedJobId]"
                      class="selectable-row"
                      :class="{ 'is-selected': state.trainingMonitor.selectedJobId === job.id }"
                      @click="handleSelectTrainingJob(job)"
                    >
                      <td>
                        <strong>{{ job.job_no }}</strong>
                        <div class="table-subtext">{{ job.job_name }}</div>
                      </td>
                      <td>
                        <div class="table-subtext">{{ displayLanguage(job.language_code) }}</div>
                        <div class="table-subtext">{{ displayDataset(job.dataset_key || job.dataset_name) }}</div>
                      </td>
                      <td>
                        <span class="status-badge" :class="job.status === 'SUCCESS' ? 'is-success' : job.status === 'FAILED' ? 'is-danger' : 'is-warn'">
                          {{ job.status_display || job.status || "-" }}
                        </span>
                      </td>
                      <td>
                        <div class="table-subtext">开始：{{ formatDateTime(job.started_at) }}</div>
                        <div class="table-subtext">结束：{{ formatDateTime(job.ended_at) }}</div>
                      </td>
                    </tr>
                    <tr v-if="state.trainingJobs.length === 0">
                      <td colspan="4" class="table-empty">暂无训练任务</td>
                    </tr>
                  </tbody>
                </table>
              </div>

              <div class="training-log-panel">
                <div class="mini-card-grid">
                  <article v-for="card in trainingTimeline" :key="card.title" class="mini-card">
                    <span class="mini-label">{{ card.title }}</span>
                    <strong class="mini-value">{{ card.value }}</strong>
                    <p class="mini-detail">{{ card.detail }}</p>
                  </article>
                </div>

                <div class="admin-panel-grid compact-panel-grid">
                  <article class="admin-stage-card">
                    <strong>检查点文件</strong>
                    <p class="path-text">{{ state.trainingMonitor.checkpointPath || "-" }}</p>
                  </article>
                  <article class="admin-stage-card">
                    <strong>推理模型文件</strong>
                    <p class="path-text">{{ state.trainingMonitor.artifactPath || "-" }}</p>
                  </article>
                  <article class="admin-stage-card">
                    <strong>报告文件</strong>
                    <p class="path-text">{{ state.trainingMonitor.reportPath || "-" }}</p>
                  </article>
                  <article class="admin-stage-card">
                    <strong>日志文件</strong>
                    <p class="path-text">{{ state.trainingMonitor.logPath || "-" }}</p>
                  </article>
                </div>

                <section class="surface-card training-log-console-card">
                  <div class="section-head wide-head">
                    <div>
                      <p class="section-kicker">训练控制台</p>
                      <h3>直接查看最近输出</h3>
                    </div>
                    <button
                      class="soft-button"
                      type="button"
                      :disabled="!state.trainingMonitor.selectedJobId || state.trainingMonitor.loading"
                      @click="loadTrainingMonitor()"
                    >
                      {{ state.trainingMonitor.loading ? "读取中" : "刷新控制台" }}
                    </button>
                  </div>

                  <pre ref="trainingConsoleRef" class="training-log-console">{{ displayedTrainingLines.join("\n") || "暂无训练输出" }}</pre>
                </section>
              </div>
            </div>
          </section>

          <section v-if="state.activeTab === 'reviews'" class="admin-console-panel">
            <AdminManualReviewPanel />
          </section>

          <section v-if="state.activeTab === 'models'" class="surface-card admin-console-panel">
            <div class="section-head">
              <div>
                <p class="section-kicker">模型管理</p>
                <h3>查看可用版本并切换当前服务模型</h3>
              </div>
            </div>

            <div class="admin-table-wrap">
              <table class="admin-table">
                <thead>
                  <tr>
                    <th>版本</th>
                    <th>语种 / 数据集</th>
                    <th>状态</th>
                    <th>模型文件</th>
                    <th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="model in state.models" :key="model.id" v-memo="[model.id, model.status, model.is_current, model.switchable, state.deletingModelId === model.id]">
                    <td>
                      <strong>{{ model.version_code }}</strong>
                      <div class="table-subtext">{{ displayModelName(model.model_name) }}</div>
                    </td>
                    <td>
                      <div class="table-subtext">{{ displayLanguage(model.language_code) }}</div>
                      <div class="table-subtext">{{ displayDataset(model.dataset_name) }}</div>
                    </td>
                    <td>
                      <div class="badge-row">
                        <span class="status-badge" :class="model.status === 'ONLINE' ? 'is-success' : 'is-warn'">
                          {{ model.status_display || model.status || "-" }}
                        </span>
                        <span v-if="model.is_current" class="role-badge current-badge">当前在线</span>
                      </div>
                    </td>
                    <td><div class="path-text">{{ model.artifact_path || "-" }}</div></td>
                    <td>
                      <div class="action-group model-action-group">
                        <button
                          class="accent-button admin-action-button"
                          type="button"
                          :disabled="model.is_current || !model.switchable"
                          @click="switchModel(model)"
                        >
                          {{ model.is_current ? "当前模型" : "切换到此模型" }}
                        </button>
                        <button
                          class="danger-button admin-action-button"
                          type="button"
                          :disabled="model.is_current || state.deletingModelId === model.id"
                          @click="removeModel(model)"
                        >
                          {{ state.deletingModelId === model.id ? "删除中" : "删除模型" }}
                        </button>
                      </div>
                    </td>
                  </tr>
                  <tr v-if="state.models.length === 0">
                    <td colspan="5" class="table-empty">暂无模型记录</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>

          <section v-if="state.activeTab === 'users'" class="surface-card admin-console-panel">
            <div class="section-head wide-head">
              <div>
                <p class="section-kicker">用户管理</p>
                <h3>启停账号并调整后台权限</h3>
              </div>
              <div class="admin-toolbar">
                <input v-model="state.userKeyword" type="text" placeholder="搜索账号或真实姓名" />
                <select v-model="state.userStatus">
                  <option value="">全部状态</option>
                  <option value="1">启用</option>
                  <option value="0">停用</option>
                </select>
                <button class="soft-button" type="button" @click="loadUsers">筛选用户</button>
              </div>
            </div>

            <div class="admin-table-wrap">
              <table class="admin-table">
                <thead>
                  <tr>
                    <th>账号</th>
                    <th>角色</th>
                    <th>状态</th>
                    <th>最近登录</th>
                    <th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="user in state.users" :key="user.id" v-memo="[user.id, user.status, user.has_admin_role]">
                    <td>
                      <strong>{{ user.username }}</strong>
                      <div class="table-subtext">{{ user.real_name || "未填写真实姓名" }}</div>
                    </td>
                    <td>
                      <div class="badge-row">
                        <span
                          v-for="role in (user.role_display_names || user.roles || [])"
                          :key="role"
                          class="role-badge"
                        >{{ role }}</span>
                      </div>
                    </td>
                    <td>
                      <span class="status-badge" :class="user.status === 1 ? 'is-success' : 'is-danger'">
                        {{ user.status_display || user.status || "-" }}
                      </span>
                    </td>
                    <td>{{ formatDateTime(user.last_login_at) }}</td>
                    <td>
                      <div class="action-group">
                        <button
                          class="soft-button admin-action-button"
                          type="button"
                          :disabled="isCurrentUser(user)"
                          @click="toggleUserStatus(user)"
                        >
                          {{ user.status === 1 ? "停用账号" : "启用账号" }}
                        </button>
                        <button
                          class="accent-button admin-action-button"
                          type="button"
                          :disabled="isCurrentUser(user)"
                          @click="toggleAdminRole(user)"
                        >
                          {{ user.has_admin_role ? "取消管理员" : "设为管理员" }}
                        </button>
                      </div>
                    </td>
                  </tr>
                  <tr v-if="state.users.length === 0">
                    <td colspan="5" class="table-empty">暂无符合条件的用户</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>

          <section v-if="state.activeTab === 'logs'" class="surface-card admin-console-panel">
            <div class="section-head">
              <div>
                <p class="section-kicker">系统日志</p>
                <h3>查看最近后台操作与检测日志</h3>
              </div>
            </div>

            <div class="admin-table-wrap">
              <table class="admin-table">
                <thead>
                  <tr>
                    <th>时间</th>
                    <th>操作人</th>
                    <th>模块</th>
                    <th>动作</th>
                    <th>结果</th>
                    <th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="log in state.logs" :key="log.id" v-memo="[log.id, log.result_status, state.deletingLogId === log.id]">
                    <td>{{ formatDateTime(log.created_at) }}</td>
                    <td>
                      <strong>{{ log.operator_name || "匿名用户" }}</strong>
                      <div class="table-subtext">{{ log.role_display || log.role_code || "-" }}</div>
                    </td>
                    <td>{{ log.module_name }}</td>
                    <td>
                      <strong>{{ log.operation_name }}</strong>
                      <div class="table-subtext">{{ formatLogTarget(log) }}</div>
                    </td>
                    <td>
                      <span class="status-badge" :class="log.result_status === 'SUCCESS' ? 'is-success' : 'is-danger'">
                        {{ log.result_status_display || log.result_status || "-" }}
                      </span>
                      <div class="table-subtext">{{ log.error_message || "-" }}</div>
                    </td>
                    <td>
                      <button
                        class="soft-button admin-action-button"
                        type="button"
                        :disabled="state.deletingLogId === log.id"
                        @click="removeLog(log)"
                      >
                        {{ state.deletingLogId === log.id ? "删除中" : "删除" }}
                      </button>
                    </td>
                  </tr>
                  <tr v-if="state.logs.length === 0">
                    <td colspan="6" class="table-empty">暂无日志记录</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>
        </div>
      </div>
    </section>
  </section>
</template>

<style scoped>
.admin-console-shell,
.admin-workbench-grid,
.admin-workbench-nav,
.admin-nav-list,
.admin-console-panel,
.admin-panel-grid,
.admin-stage-card,
.training-monitor,
.training-log-panel {
  display: grid;
  gap: 16px;
}

.admin-console-shell {
  grid-template-rows: auto auto auto auto minmax(0, 1fr);
  height: calc(100vh - 32px);
  min-height: 0;
  overflow: hidden;
}

.admin-console-shell > * {
  min-height: 0;
}

.admin-page-head {
  padding-bottom: 16px;
  border-bottom: 1px solid rgba(199, 210, 254, 0.12);
}

.admin-head-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 10px;
}

.admin-summary-strip {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.admin-workbench-grid {
  grid-row: 5;
  grid-template-columns: minmax(240px, 300px) minmax(0, 1fr);
  align-items: stretch;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.admin-workbench-nav {
  align-content: start;
  max-height: 100%;
  min-height: 0;
  overflow-y: auto;
  padding-right: 2px;
}

.admin-workbench-content {
  display: block;
  height: 100%;
  max-height: 100%;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: scroll;
  overscroll-behavior: contain;
  padding-right: 4px;
}

.admin-console-panel {
  min-height: 0;
}

.admin-workbench-content,
.admin-workbench-nav {
  scrollbar-width: thin;
  scrollbar-color: rgba(129, 140, 248, 0.46) rgba(199, 210, 254, 0.08);
}

.admin-workbench-content::-webkit-scrollbar,
.admin-workbench-nav::-webkit-scrollbar {
  width: 8px;
}

.admin-workbench-content::-webkit-scrollbar-thumb,
.admin-workbench-nav::-webkit-scrollbar-thumb {
  border-radius: 999px;
  background: rgba(129, 140, 248, 0.46);
}

.admin-nav-list {
  gap: 10px;
}

.admin-nav-button {
  width: 100%;
  min-height: 46px;
  padding: 11px 14px;
  border: 1px solid rgba(199, 210, 254, 0.14);
  border-radius: var(--radius-md);
  background: rgba(199, 210, 254, 0.07);
  text-align: left;
  color: var(--text);
  cursor: pointer;
  font-weight: 800;
  line-height: 1.35;
  transition: background-color 0.14s ease, border-color 0.14s ease;
}

.admin-nav-button:hover,
.admin-nav-button.is-active {
  border-color: rgba(129, 140, 248, 0.52);
  background: linear-gradient(135deg, rgba(99, 102, 241, 0.22), rgba(56, 189, 248, 0.08));
}

.admin-panel-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.compact-panel-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.admin-stage-card {
  padding: 18px;
  border: 1px solid rgba(199, 210, 254, 0.12);
  border-radius: var(--radius-lg);
  background: rgba(199, 210, 254, 0.07);
}

.admin-stage-card strong,
.admin-stage-card p {
  margin: 0;
}

.admin-stage-card p {
  margin-top: 8px;
  color: var(--muted);
}

.training-form-grid {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.training-monitor {
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.1fr);
  align-items: start;
  min-height: 0;
}

.training-monitor > *,
.training-log-panel {
  min-height: 0;
}

.training-monitor .admin-table-wrap {
  overflow-x: auto;
  overflow-y: visible;
}

.training-log-console-card {
  gap: 14px;
}

.training-log-console {
  min-height: 340px;
  max-height: 520px;
  overflow-y: auto;
  margin: 0;
  padding: 16px;
  border-radius: var(--radius-lg);
  border: 1px solid rgba(199, 210, 254, 0.12);
  background: #0d1828;
  color: #eaf2ff;
  font-family: "Consolas", "Cascadia Code", "Aptos Mono", monospace;
  font-size: 0.88rem;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.selectable-row {
  cursor: pointer;
}

.selectable-row.is-selected {
  background: rgba(99, 102, 241, 0.14);
}

@media (max-width: 1180px) {
  .admin-workbench-grid,
  .training-monitor,
  .training-form-grid,
  .admin-panel-grid,
  .compact-panel-grid,
  .admin-summary-strip {
    grid-template-columns: 1fr;
  }
}
</style>
