<script setup>
import { computed, ref, watch } from "vue";

const props = defineProps({
  points: {
    type: Array,
    default: () => []
  }
});

const chartWidth = 640;
const chartHeight = 360;
const padding = 42;
const activePosition = ref(null);
const axisSteps = [0, 25, 50, 75, 100];

watch(
  () => props.points,
  points => {
    activePosition.value = points[0]?.position ?? null;
  },
  { immediate: true }
);

const chartPoints = computed(() => {
  return props.points.map(point => {
    const x = normalizeCoordinate(point.x);
    const y = normalizeCoordinate(point.y);
    const attention = typeof point.attention === "number" ? Math.max(0, point.attention) : 0;

    return {
      ...point,
      label: point.display_name || point.screen_name || `节点 ${point.position}`,
      cx: padding + x * (chartWidth - padding * 2),
      cy: chartHeight - padding - y * (chartHeight - padding * 2),
      radius: point.is_source_post ? 16 : Math.min(14, 7 + attention * 42),
      fill: point.is_source_post ? "#1d4ed8" : buildNodeFill(attention, point.verified),
      stroke: point.is_source_post ? "#1e3a8a" : (point.verified ? "#065f46" : "#334155")
    };
  });
});

const activePoint = computed(() => {
  return chartPoints.value.find(point => point.position === activePosition.value) || chartPoints.value[0] || null;
});

function normalizeCoordinate(value) {
  if (typeof value !== "number" || Number.isNaN(value)) {
    return 0.5;
  }

  return Math.max(0, Math.min(1, value));
}

function buildNodeFill(attention, verified) {
  const alpha = Math.max(0.72, Math.min(0.96, 0.72 + attention * 0.24));
  return verified ? `rgba(4, 120, 87, ${alpha})` : `rgba(71, 85, 105, ${alpha})`;
}

function setActive(point) {
  activePosition.value = point.position;
}

function formatPercent(value) {
  if (typeof value !== "number") {
    return "-";
  }

  return `${(value * 100).toFixed(2)}%`;
}
</script>

<template>
  <section class="analysis-chart-shell">
    <div class="analysis-chart-copy">
      <p>
        节点投影基于账号特征、传播位置和模型关注度生成距离越近，表示它们在传播行为和账号特征上越相似
      </p>
      <div class="analysis-legend">
        <span><i class="legend-dot source-dot"></i>原始内容</span>
        <span><i class="legend-dot verified-dot"></i>认证或高可信节点</span>
        <span><i class="legend-dot regular-dot"></i>普通传播节点</span>
      </div>
    </div>

    <div v-if="chartPoints.length" class="analysis-chart-grid">
      <div class="analysis-chart-stage">
        <svg class="analysis-svg" :viewBox="`0 0 ${chartWidth} ${chartHeight}`" role="img" aria-label="节点投影图">
          <g class="analysis-grid-lines">
            <line
              v-for="step in axisSteps"
              :key="`vertical-${step}`"
              :x1="padding + (step / 100) * (chartWidth - padding * 2)"
              :x2="padding + (step / 100) * (chartWidth - padding * 2)"
              :y1="padding"
              :y2="chartHeight - padding"
            />
            <line
              v-for="step in axisSteps"
              :key="`horizontal-${step}`"
              :x1="padding"
              :x2="chartWidth - padding"
              :y1="padding + (step / 100) * (chartHeight - padding * 2)"
              :y2="padding + (step / 100) * (chartHeight - padding * 2)"
            />
          </g>

          <g v-for="point in chartPoints" :key="point.position" class="analysis-node">
            <circle
              :cx="point.cx"
              :cy="point.cy"
              :r="point.radius"
              :fill="point.fill"
              :stroke="point.stroke"
              stroke-width="2"
              tabindex="0"
              @mouseenter="setActive(point)"
              @focus="setActive(point)"
            >
              <title>{{ `${point.label} / 层级 ${point.path_length} / 关注度 ${formatPercent(point.attention)}` }}</title>
            </circle>
            <text :x="point.cx" :y="point.cy + 4" text-anchor="middle">{{ point.position }}</text>
          </g>
        </svg>
      </div>

      <article v-if="activePoint" class="analysis-detail-card">
        <span class="mini-label">当前聚焦节点</span>
        <strong>{{ activePoint.label }}</strong>
        <p>{{ activePoint.post_preview || "该节点暂时没有可预览的内容" }}</p>
        <div class="analysis-detail-meta">
          <span>节点序号 {{ activePoint.position }}</span>
          <span>传播层级 {{ activePoint.path_length }}</span>
          <span>模型关注度 {{ formatPercent(activePoint.attention) }}</span>
        </div>
      </article>
    </div>

    <div v-else class="chart-empty">
      当前没有可展示的节点投影结果
    </div>
  </section>
</template>

<style scoped>
.analysis-chart-shell {
  display: grid;
  gap: 16px;
}

.analysis-chart-copy {
  display: grid;
  gap: 10px;
}

.analysis-chart-copy p,
.analysis-detail-card p {
  margin: 0;
  line-height: 1.7;
  color: var(--muted);
}

.analysis-legend,
.analysis-detail-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.analysis-legend span,
.analysis-detail-meta span {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: #f8fafc;
  color: #334155;
  font-size: 0.92rem;
}

.legend-dot {
  width: 10px;
  height: 10px;
  border-radius: 999px;
}

.source-dot {
  background: var(--primary);
}

.verified-dot {
  background: var(--accent);
}

.regular-dot {
  background: #475569;
}

.analysis-chart-grid {
  display: grid;
  gap: 16px;
}

.analysis-chart-stage {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 12px;
  background:
    linear-gradient(rgba(148, 163, 184, 0.22) 1px, transparent 1px),
    linear-gradient(90deg, rgba(148, 163, 184, 0.22) 1px, transparent 1px),
    #ffffff;
  background-size: 24px 24px, 24px 24px, 100% 100%;
}

.analysis-svg {
  display: block;
  width: 100%;
  height: auto;
}

.analysis-grid-lines line {
  stroke: #cbd5e1;
  stroke-width: 1;
}

.analysis-node circle {
  cursor: pointer;
  transition: transform 0.18s ease, stroke-width 0.18s ease;
}

.analysis-node circle:hover,
.analysis-node circle:focus {
  transform: scale(1.04);
  stroke-width: 3;
  outline: none;
}

.analysis-node text {
  fill: #fff;
  font-size: 12px;
  font-weight: 800;
  pointer-events: none;
}

.analysis-detail-card {
  display: grid;
  gap: 10px;
  min-width: 0;
  padding: 18px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: #f8fafc;
}

.analysis-detail-card strong {
  font-size: 1.12rem;
}

.chart-empty {
  padding: 18px;
  border-radius: 12px;
  border: 1px solid var(--line);
  background: #f8fafc;
  color: var(--muted);
}

@media (max-width: 720px) {
  .analysis-legend,
  .analysis-detail-meta {
    flex-direction: column;
  }
}
</style>
