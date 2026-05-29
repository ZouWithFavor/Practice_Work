<script setup>
defineOptions({
  name: "AnalysisView"
});

import { computed } from "vue";
import { RouterLink } from "vue-router";

import AnalysisProjectionChart from "../components/AnalysisProjectionChart.vue";
import PropagationGraphChart from "../components/PropagationGraphChart.vue";
import { useConsoleStore } from "../stores/consoleStore";

const store = useConsoleStore();

const manualReview = computed(() => store.state.result.manualReview);
const probabilityEntries = computed(() => Object.entries(store.state.result.probabilities));
const focusWords = computed(() => {
  if (store.state.result.analysisFocusWords?.length) {
    return store.state.result.analysisFocusWords;
  }
  if (store.state.result.topWords?.length) {
    return store.state.result.topWords.slice(0, 10);
  }
  return store.state.result.sourceAttentionTokens || [];
});

const maxWordAttention = computed(() => {
  return Math.max(0.0001, ...focusWords.value.map(item => Number(item.attention) || 0));
});

const analysisCards = computed(() => store.state.result.analysisCards || []);
const analysisInsights = computed(() => store.state.result.analysisInsights || []);
const chartSummary = computed(() => store.state.result.analysisChartSummary || []);
const heroSummary = computed(() => {
  return analysisInsights.value[0] || store.state.result.summary || "当前分析结果已生成";
});

async function handleExplain() {
  try {
    await store.submitPrediction("explain");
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

    <section
      v-if="!store.eventReady.value && !store.resultAvailable.value"
      class="surface-card empty-state-panel spacious-empty"
    >
      <strong>还没有可分析的事件</strong>
      <p>请先前往事件录入页填写内容，或导入参考样例后再生成深度分析</p>
      <div class="action-group">
        <RouterLink class="link-button primary-button" to="/event">前往事件录入</RouterLink>
        <RouterLink class="link-button soft-button" to="/results">查看检测结果</RouterLink>
      </div>
    </section>

    <section
      v-else-if="!store.analysisAvailable.value"
      class="surface-card empty-state-panel spacious-empty"
    >
      <strong>还没有生成深度分析</strong>
      <p>
        当前已经有事件内容，但还没有图形化分析结果点击下方按钮后，系统会补充传播结构和关键影响因素
      </p>
      <div class="action-group">
        <button class="accent-button" type="button" :disabled="store.state.isSubmitting" @click="handleExplain">
          {{ store.state.isSubmitting ? "生成中" : "生成深度分析" }}
        </button>
        <RouterLink class="link-button soft-button" to="/results">返回检测结果</RouterLink>
      </div>
    </section>

    <template v-else>
      <section class="feature-hero analysis-hero">
        <div class="feature-hero-main">
          <p class="section-kicker">深度分析</p>
          <h3>结合文本信号与传播结构，观察事件如何扩散</h3>
          <p>{{ heroSummary }}</p>

          <div class="hero-button-row">
            <button class="accent-button" type="button" :disabled="store.state.isSubmitting" @click="handleExplain">
              {{ store.state.isSubmitting ? "生成中" : "重新生成分析" }}
            </button>
            <RouterLink class="link-button soft-button" to="/results">返回检测结果</RouterLink>
          </div>

          <div class="analysis-summary-meta">
            <span v-for="item in chartSummary" :key="item">{{ item }}</span>
          </div>
        </div>

        <div class="feature-hero-side">
          <article v-for="card in analysisCards" :key="card.title" class="mini-card">
            <span class="mini-label">{{ card.title }}</span>
            <strong class="mini-value">{{ card.value }}</strong>
            <p class="mini-detail">{{ card.detail }}</p>
          </article>
        </div>
      </section>

      <section v-if="manualReview.needed" class="surface-card review-callout">
        <div class="section-head">
          <div>
            <p class="section-kicker">人工复核</p>
            <h3>{{ manualReview.title }}</h3>
          </div>
        </div>
        <p class="review-reason">{{ manualReview.reason }}</p>
      </section>

      <div class="results-grid">
        <section class="surface-card analysis-chart-card">
          <div class="section-head">
            <div>
              <p class="section-kicker">节点投影图</p>
              <h3>节点在同一特征空间中的相对位置</h3>
            </div>
          </div>

          <AnalysisProjectionChart :points="store.state.result.projectionPoints" />
        </section>

        <section class="surface-card analysis-chart-card">
          <div class="section-head">
            <div>
              <p class="section-kicker">传播路径图</p>
              <h3>事件扩散的结构轮廓</h3>
            </div>
          </div>

          <PropagationGraphChart :graph="store.state.result.propagationGraph" />
        </section>
      </div>

      <div class="results-grid">
        <section class="surface-card">
          <div class="section-head">
            <div>
              <p class="section-kicker">关键词影响</p>
              <h3>最值得关注的文本信号</h3>
            </div>
          </div>

          <div v-if="focusWords.length" class="analysis-bar-list">
            <article v-for="word in focusWords" :key="`${word.rank || word.position}-${word.token}`" class="analysis-bar-card">
              <div class="analysis-bar-head">
                <strong>{{ word.token }}</strong>
                <span>{{ formatScore(word.attention) }}</span>
              </div>
              <div class="probability-bar analysis-impact-bar">
                <div
                  class="probability-fill analysis-impact-fill"
                  :style="{ width: `${Math.max(8, ((word.attention || 0) / maxWordAttention) * 100)}%` }"
                ></div>
              </div>
                <small>位置 {{ word.position }}{{ word.rank ? ` / 第 ${word.rank} 位` : "" }}</small>
            </article>
          </div>
          <div v-else class="empty-state-panel compact-empty">
            <p>当前还没有可展示的关键词影响结果</p>
          </div>
        </section>

        <section class="surface-card">
          <div class="section-head">
            <div>
              <p class="section-kicker">分析摘要</p>
              <h3>建议优先核查的线索</h3>
            </div>
          </div>

          <div class="advice-list">
            <article v-for="item in analysisInsights" :key="item" class="advice-card">
              <p>{{ item }}</p>
            </article>
          </div>

          <div v-if="probabilityEntries.length" class="analysis-probability-strip">
            <span v-for="[label, value] in probabilityEntries" :key="label">
              {{ label }} {{ formatPercent(value) }}
            </span>
          </div>
        </section>
      </div>
    </template>
  </section>
</template>

<style scoped>
.analysis-hero {
  align-items: stretch;
}

.analysis-summary-meta,
.analysis-probability-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.analysis-summary-meta span,
.analysis-probability-strip span {
  padding: 8px 12px;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: #f8fafc;
  color: #334155;
  font-size: 0.92rem;
}

.analysis-chart-card {
  background: #ffffff;
  border-color: #cbd5e1;
}

.analysis-bar-list {
  display: grid;
  gap: 12px;
}

.analysis-bar-card {
  display: grid;
  gap: 10px;
  padding: 16px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #f8fafc;
}

.analysis-bar-head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 12px;
  align-items: flex-start;
}

.analysis-bar-head span,
.analysis-bar-card small {
  color: var(--muted);
}

.analysis-impact-bar {
  height: 12px;
}

.analysis-impact-fill {
  background: linear-gradient(90deg, var(--primary), var(--accent));
}

@media (max-width: 820px) {
  .analysis-summary-meta,
  .analysis-probability-strip {
    flex-direction: column;
  }
}
</style>
