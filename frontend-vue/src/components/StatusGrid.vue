<script setup>
import { computed } from "vue";

const props = defineProps({
  status: {
    type: Object,
    required: true
  }
});

function isHealthy(value) {
  const text = String(value || "");
  return text.includes("已连接") || text.includes("已就绪") || text.toLowerCase().includes("ok");
}

const cards = computed(() => {
  return [
    {
      title: "检测服务",
      value: props.status.gatewayValue,
      detail: props.status.gatewayDetail,
      tone: isHealthy(props.status.gatewayValue) ? "success" : "neutral"
    },
    {
      title: "模型状态",
      value: props.status.modelValue,
      detail: props.status.modelDetail,
      tone: isHealthy(props.status.modelValue) ? "success" : "neutral"
    },
    {
      title: "在线模型",
      value: props.status.artifactName,
      detail: props.status.artifactDetail,
      tone: "neutral"
    },
    {
      title: "结果窗口",
      value: props.status.windowStatus,
      detail: props.status.windowDetail,
      tone: "neutral"
    }
  ];
});
</script>

<template>
  <div class="status-grid">
    <article v-for="card in cards" :key="card.title" class="status-card">
      <span class="status-label">{{ card.title }}</span>
      <strong class="status-value" :class="`tone-${card.tone}`">{{ card.value || "-" }}</strong>
      <p class="status-detail">{{ card.detail || "等待状态刷新" }}</p>
    </article>
  </div>
</template>
