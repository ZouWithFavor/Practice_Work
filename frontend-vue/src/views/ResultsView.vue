<script setup>
defineOptions({
  name: "ResultsView"
});

import { computed } from "vue";
import { RouterLink, useRouter } from "vue-router";

import ManualReviewRequestPanel from "../components/ManualReviewRequestPanel.vue";
import { useAuthStore } from "../stores/authStore";
import { useConsoleStore } from "../stores/consoleStore";

const router = useRouter();
const auth = useAuthStore();
const store = useConsoleStore();

const probabilityEntries = computed(() => Object.entries(store.state.result.probabilities || {}));
const manualReview = computed(() => store.state.result.manualReview);
const isHistoryRecord = computed(() => store.state.recordContext.source === "history");
const resultLabelCode = computed(() => String(store.state.result.labelCode || "").toLowerCase());

const fallbackResultTone = computed(() => {
  if (resultLabelCode.value === "rumour") {
    return "risk";
  }

  if (resultLabelCode.value === "non-rumour") {
    return "safe";
  }

  return "neutral";
});

const fallbackResultTitle = computed(() => {
  if (!store.resultAvailable.value) {
    return "还没有可展示的检测结果";
  }

  if (resultLabelCode.value === "rumour") {
    return "该事件存在较高失真传播风险";
  }

  if (resultLabelCode.value === "non-rumour") {
    return "该事件更接近可信传播";
  }

  return "检测已完成";
});

const fallbackResultDescription = computed(() => {
  if (!store.resultAvailable.value) {
    return "请先在事件录入页整理原始内容和传播节点，再开始检测";
  }

  const confidence = typeof store.state.result.confidence === "number"
    ? `${(store.state.result.confidence * 100).toFixed(2)}%`
    : "暂未返回";

  if (resultLabelCode.value === "rumour") {
    return `系统当前更倾向于将该事件判定为虚假新闻，置信度为 ${confidence}建议优先核查原始来源、关键扩散账号和事实出处`;
  }

  if (resultLabelCode.value === "non-rumour") {
    return `系统当前更倾向于将该事件判定为非虚假新闻，置信度为 ${confidence}仍建议结合权威信息源继续交叉确认`;
  }

  return `系统已经完成判断，当前置信度为 ${confidence}`;
});

const fallbackAdviceItems = computed(() => {
  if (resultLabelCode.value === "rumour") {
    return [
      "优先核查原始内容是否来自权威渠道，避免继续扩散未经证实的信息",
      "重点查看高权重传播节点，识别推动扩散的关键账号和转发链路",
      "结合时间线和外部事实来源，对影响较大的关键词逐项核验"
    ];
  }

  if (resultLabelCode.value === "non-rumour") {
    return [
      "继续观察后续传播节点，确认讨论中是否出现误导性改写",
      "即使结果偏向非虚假新闻，也建议保留权威来源作为最终依据",
      "如果事件仍在快速扩散，可以补充新节点后重新分析"
    ];
  }

  return [
    "先前往事件录入页填写原始内容和传播节点",
    "如果想快速体验流程，可以先导入参考样例",
    "准备完成后，重新发起检测或直接打开深度分析"
  ];
});

const reviewMetaItems = computed(() => {
  const items = [];

  if (manualReview.value.exampleNumber) {
    items.push(`参考样例：${manualReview.value.exampleNumber}`);
  }

  if (manualReview.value.referenceLabel) {
    items.push(`参考标签：${manualReview.value.referenceLabel}`);
  }

  if (typeof manualReview.value.confidence === "number") {
    items.push(`当前置信度：${formatPercent(manualReview.value.confidence)}`);
  }

  return items;
});

const canShowManualReviewPanel = computed(() => {
  if (!isHistoryRecord.value) {
    return true;
  }

  return store.state.recordContext.submitterUserId === auth.state.user?.id;
});

const resolvedResultTone = computed(() => store.state.result.tone || fallbackResultTone.value);
const resolvedResultTitle = computed(() => store.state.result.title || fallbackResultTitle.value);
const resolvedResultDescription = computed(() => store.state.result.summary || fallbackResultDescription.value);
const resolvedAdviceItems = computed(() => {
  return store.state.result.adviceItems?.length ? store.state.result.adviceItems : fallbackAdviceItems.value;
});

const resolvedHistoryMetaItems = computed(() => {
  if (!isHistoryRecord.value) {
    return [];
  }

  const items = [];

  if (store.state.recordContext.taskNo) {
    items.push(`任务编号：${store.state.recordContext.taskNo}`);
  }

  if (store.state.recordContext.submitterName) {
    items.push(`提交人：${store.state.recordContext.submitterName}`);
  }

  if (store.state.recordContext.taskStatusDisplay || store.state.recordContext.taskStatus) {
    items.push(`任务状态：${store.state.recordContext.taskStatusDisplay || store.state.recordContext.taskStatus}`);
  }

  if (store.state.recordContext.reviewStatusDisplay || store.state.recordContext.reviewStatus) {
    items.push(`复核状态：${store.state.recordContext.reviewStatusDisplay || store.state.recordContext.reviewStatus}`);
  }

  if (store.state.recordContext.reviewFinalLabelDisplay || store.state.recordContext.reviewFinalLabel) {
    items.push(`最终判定：${store.state.recordContext.reviewFinalLabelDisplay || store.state.recordContext.reviewFinalLabel}`);
  }

  if (store.state.recordContext.finishedAt) {
    items.push(`完成时间：${formatDateTime(store.state.recordContext.finishedAt)}`);
  }

  return items;
});

const resolvedReviewResolution = computed(() => {
  if (store.state.recordContext.reviewStatus !== "FINISHED" || !store.state.recordContext.reviewFinalLabel) {
    return null;
  }

  return {
    finalLabel: store.state.recordContext.reviewFinalLabelDisplay || store.state.recordContext.reviewFinalLabel,
    finalComment: store.state.recordContext.reviewFinalComment || ""
  };
});

async function handleExplain() {
  if (store.analysisAvailable.value) {
    router.push({ name: "analysis" });
    return;
  }

  try {
    await store.submitPrediction("explain");
    router.push({ name: "analysis" });
  } catch {
  }
}

function formatPercent(value) {
  if (typeof value !== "number") {
    return "-";
  }

  return `${(value * 100).toFixed(2)}%`;
}

function formatScore(value) {
  if (typeof value !== "number") {
    return "-";
  }

  return value.toFixed(4);
}

function formatDateTime(value) {
  if (!value) {
    return "-";
  }

  return String(value).replace("T", " ").slice(0, 19);
}

function displayModelLanguage(value) {
  const normalized = String(value || "").trim().toLowerCase();
  if (normalized === "zh") {
    return "中文模型";
  }
  if (normalized === "en") {
    return "英文模型";
  }
  return value || "-";
}
</script>

<template>
  <section class="page-stack">
    <p
      v-if="store.state.message.text"
      class="inline-feedback"
      :class="store.state.message.type === 'error' ? 'error-text' : store.state.message.type === 'success' ? 'success-text' : ''"
    >
      {{ store.state.message.text }}
    </p>

    <section v-if="!store.resultAvailable.value" class="surface-card empty-state-panel spacious-empty">
      <strong>还没有可展示的检测结果</strong>
      <p>
        {{
          store.eventReady.value
            ? "当前事件内容已经准备好你可以回到事件录入页发起检测，或直接生成深度分析"
            : "请先完成事件录入，然后在事件录入页点击开始检测"
        }}
      </p>
      <div class="action-group">
        <button
          v-if="store.eventReady.value"
          class="accent-button"
          type="button"
          :disabled="store.state.isSubmitting"
          @click="handleExplain"
        >
          {{ store.state.isSubmitting ? "生成中" : "生成深度分析" }}
        </button>
        <RouterLink class="link-button primary-button" to="/event">前往事件录入</RouterLink>
      </div>
    </section>

    <template v-else>
      <section class="result-hero" :class="`tone-${resolvedResultTone}`">
        <div class="result-copy">
          <p class="section-kicker">检测结论</p>
          <h3>{{ resolvedResultTitle }}</h3>
          <p>{{ resolvedResultDescription }}</p>
        </div>

        <div class="result-summary-grid">
          <article class="result-mini-card result-primary-card">
            <span class="mini-label">结论标签</span>
            <strong class="mini-value">{{ store.state.result.label || "-" }}</strong>
          </article>
          <article class="result-mini-card">
            <span class="mini-label">置信度</span>
            <strong class="mini-value">{{ formatPercent(store.state.result.confidence) }}</strong>
          </article>
          <article class="result-mini-card">
            <span class="mini-label">事件编号</span>
            <strong class="mini-value">{{ store.state.result.eventId || store.state.eventId || "-" }}</strong>
          </article>
          <article class="result-mini-card">
            <span class="mini-label">模型</span>
            <strong class="mini-value">{{ displayModelLanguage(store.state.result.modelLanguage || store.state.modelLanguage) }}</strong>
            <small>{{ store.state.result.modelVersionCode || "-" }}</small>
          </article>
          <button
            class="accent-button"
            type="button"
            :disabled="store.state.isSubmitting"
            @click="handleExplain"
          >
            {{ store.state.isSubmitting ? "生成中" : "打开深度分析" }}
          </button>
        </div>
      </section>

      <section v-if="isHistoryRecord" class="surface-card">
        <div class="section-head">
          <div>
            <p class="section-kicker">历史上下文</p>
            <h3>当前内容来自已保存的历史记录</h3>
          </div>
        </div>

        <div class="example-meta">
          <span v-for="item in resolvedHistoryMetaItems" :key="item">{{ item }}</span>
        </div>
      </section>

      <section v-if="resolvedReviewResolution" class="surface-card review-callout">
        <div class="section-head">
          <div>
            <p class="section-kicker">人工复核结果</p>
            <h3>这条记录已经完成复核，页面展示最终判定</h3>
          </div>
        </div>

        <div class="example-meta">
          <span>最终标签：{{ resolvedReviewResolution.finalLabel }}</span>
          <span>复核状态：已完成</span>
        </div>

        <p class="review-reason">
          {{ resolvedReviewResolution.finalComment || "管理员已完成复核，后续同类新闻再次检测时可参考这条最终判定" }}
        </p>
      </section>

      <section v-if="manualReview.needed" class="surface-card review-callout">
        <div class="section-head">
          <div>
            <p class="section-kicker">人工复核</p>
            <h3>{{ manualReview.title }}</h3>
          </div>
        </div>

        <p class="review-reason">{{ manualReview.reason }}</p>

        <div v-if="reviewMetaItems.length" class="example-meta">
          <span v-for="item in reviewMetaItems" :key="item">{{ item }}</span>
        </div>
      </section>

      <ManualReviewRequestPanel
        v-if="canShowManualReviewPanel"
        :event-id="store.state.result.eventId || store.state.eventId"
        :result-id="store.state.result.resultId"
        :manual-review="manualReview"
      />

      <div class="results-grid">
        <section class="surface-card">
          <div class="section-head">
            <div>
              <p class="section-kicker">判断概率</p>
              <h3>模型对不同类别的倾向</h3>
            </div>
          </div>

          <div v-if="probabilityEntries.length" class="probability-list">
            <article v-for="[label, value] in probabilityEntries" :key="label" class="probability-card">
              <div class="probability-head">
                <strong>{{ label }}</strong>
                <span>{{ formatPercent(value) }}</span>
              </div>
              <div class="probability-bar">
                <div class="probability-fill" :style="{ width: `${Math.max(0, Math.min(100, value * 100))}%` }"></div>
              </div>
            </article>
          </div>
          <div v-else class="empty-state-panel compact-empty">
            <p>当前还没有可展示的概率结果</p>
          </div>
        </section>

        <section class="surface-card">
          <div class="section-head">
            <div>
              <p class="section-kicker">输入概览</p>
              <h3>本次检测使用的事件信息</h3>
            </div>
          </div>

          <div class="snapshot-grid">
            <article class="snapshot-card">
              <span class="mini-label">来源账号</span>
              <strong class="mini-value">
                {{ store.state.sourcePost.user.name || store.state.sourcePost.user.screen_name || "未填写" }}
              </strong>
            </article>
            <article class="snapshot-card">
              <span class="mini-label">传播节点</span>
              <strong class="mini-value">{{ store.propagationCount.value }} 个</strong>
            </article>
            <article class="snapshot-card">
              <span class="mini-label">展示范围</span>
              <strong class="mini-value">重点 {{ store.state.topK }} 条</strong>
            </article>
          </div>

          <article class="preview-card">
            <strong>原始内容</strong>
            <p>{{ store.state.sourcePost.text || "未填写原始内容" }}</p>
          </article>
        </section>
      </div>

      <div class="results-grid">
        <section class="surface-card">
          <div class="section-head">
            <div>
              <p class="section-kicker">关键文本线索</p>
              <h3>最影响当前判断的词语</h3>
            </div>
          </div>

          <div v-if="store.state.result.topWords.length" class="word-cloud-grid">
            <article
              v-for="word in store.state.result.topWords"
              :key="`${word.rank}-${word.token}`"
              v-memo="[word.rank, word.token, word.attention]"
              class="word-chip"
            >
              <span class="chip-rank">第 {{ word.rank }} 位</span>
              <strong>{{ word.token }}</strong>
              <small>位置 {{ word.position }} / 权重 {{ formatScore(word.attention) }}</small>
            </article>
          </div>
          <div v-else class="empty-state-panel compact-empty">
            <p>当前还没有词语解释结果需要更多影响因素时，请打开深度分析</p>
          </div>
        </section>

        <section class="surface-card">
          <div class="section-head">
            <div>
              <p class="section-kicker">下一步建议</p>
              <h3>优先关注的核查动作</h3>
            </div>
          </div>

          <div class="advice-list">
            <article v-for="item in resolvedAdviceItems" :key="item" class="advice-card">
              <p>{{ item }}</p>
            </article>
          </div>
        </section>
      </div>

      <section class="surface-card">
        <div class="section-head">
          <div>
            <p class="section-kicker">关键传播节点</p>
            <h3>最值得重点查看的扩散位置</h3>
          </div>
        </div>

        <div v-if="store.state.result.topNodes.length" class="node-insight-list">
          <article
            v-for="node in store.state.result.topNodes"
            :key="`${node.rank}-${node.screen_name}`"
            v-memo="[node.rank, node.screen_name, node.attention]"
            class="node-insight-card"
          >
            <div class="node-insight-head">
              <div>
                <span class="chip-rank">第 {{ node.rank }} 位</span>
                <strong>{{ node.screen_name || "匿名节点" }}</strong>
              </div>
              <span class="node-score">权重 {{ formatScore(node.attention) }}</span>
            </div>
            <p>{{ node.post_preview }}</p>
            <small>距离原始内容 {{ node.path_length }} 跳</small>
          </article>
        </div>
        <div v-else class="empty-state-panel compact-empty">
          <p>当前还没有传播节点解释结果打开深度分析后可以查看更完整的结构信息</p>
        </div>
      </section>
    </template>
  </section>
</template>
