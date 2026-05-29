<script setup>
defineOptions({
  name: "OverviewView"
});

import { computed } from "vue";
import { RouterLink } from "vue-router";

import StatusGrid from "../components/StatusGrid.vue";
import { useConsoleStore } from "../stores/consoleStore";

const store = useConsoleStore();

const progressCards = computed(() => {
  return [
    {
      title: "当前事件",
      value: store.state.eventId || "未命名",
      detail: store.eventReady.value ? "原始内容已准备，可以发起检测" : "等待录入新闻正文"
    },
    {
      title: "传播节点",
      value: `${store.propagationCount.value} 个`,
      detail: store.propagationCount.value ? "已补充传播路径线索" : "可导入样例或手动添加节点"
    },
    {
      title: "解释窗口",
      value: `重点 ${store.state.topK} 条`,
      detail: "结果页和分析页会优先展示最关键线索"
    },
    {
      title: "当前结论",
      value: store.resultAvailable.value ? (store.state.result.label || "已完成") : "待检测",
      detail: store.resultAvailable.value ? "可进入结果页查看模型解释" : "提交事件后生成模型判断"
    }
  ];
});
</script>

<template>
  <section class="page-stack">
    <section class="hero-panel overview-hero">
      <div class="hero-copy">
        <p class="hero-kicker">传播路径建模 / 虚假新闻检测</p>
        <h1>用传播结构和文本信号定位可疑新闻</h1>
        <p class="hero-description">
          <br>点击录入事件开始进行虚假新闻检测
        </p>
        <div class="hero-button-row">
          <RouterLink class="link-button primary-button" to="/event">录入事件</RouterLink>
          <RouterLink class="link-button soft-button" to="/results">查看结果</RouterLink>
          <RouterLink class="link-button soft-button" to="/analysis">深度分析</RouterLink>
        </div>
      </div>

      <div class="hero-data-grid">
        <article v-for="card in progressCards" :key="card.title" class="hero-data-card">
          <span class="mini-label">{{ card.title }}</span>
          <strong class="mini-value">{{ card.value }}</strong>
          <p class="mini-detail">{{ card.detail }}</p>
        </article>
      </div>
    </section>

    <StatusGrid :status="store.state.status" />

    <section class="surface-card">
      <div class="section-head wide-head">
        <div>
          <p class="section-kicker">快速入口</p>
          <h3>按检测流程继续工作</h3>
          <p class="section-copy">从录入开始，也可以直接回看最近一次结果或历史任务</p>
        </div>

        <div class="hero-button-row">
          <RouterLink class="link-button primary-button" to="/event">录入事件</RouterLink>
          <RouterLink class="link-button soft-button" to="/results">检测结果</RouterLink>
          <RouterLink class="link-button soft-button" to="/history">历史记录</RouterLink>
        </div>
      </div>
    </section>
  </section>
</template>
