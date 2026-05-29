<script setup>
import { computed, ref, watch } from "vue";

const props = defineProps({
  graph: {
    type: Object,
    default: () => ({
      nodes: [],
      edges: [],
      maxPathLength: 0
    })
  }
});

const paddingX = 68;
const paddingY = 56;
const minWidth = 720;
const layerGap = 180;
const activePosition = ref(null);

watch(
  () => props.graph?.nodes,
  nodes => {
    activePosition.value = nodes?.[0]?.position ?? null;
  },
  { immediate: true }
);

const normalizedGraph = computed(() => {
  const nodes = Array.isArray(props.graph?.nodes) ? props.graph.nodes : [];
  const edges = Array.isArray(props.graph?.edges) ? props.graph.edges : [];
  const grouped = new Map();

  for (const node of nodes) {
    const layer = Math.max(0, Number(node.path_length) || 0);
    if (!grouped.has(layer)) {
      grouped.set(layer, []);
    }
    grouped.get(layer).push(node);
  }

  const maxPathLength = Math.max(
    Number(props.graph?.maxPathLength) || 0,
    ...Array.from(grouped.keys(), value => Number(value) || 0)
  );
  const maxLayerSize = Math.max(1, ...Array.from(grouped.values(), layerNodes => layerNodes.length));
  const width = Math.max(minWidth, paddingX * 2 + Math.max(1, maxPathLength) * layerGap + 120);
  const height = Math.max(360, paddingY * 2 + Math.max(1, maxLayerSize - 1) * 104 + 40);

  const nodeByPosition = new Map();
  const chartNodes = [];

  for (const [layer, layerNodes] of Array.from(grouped.entries()).sort((left, right) => left[0] - right[0])) {
    const orderedNodes = [...layerNodes].sort((left, right) => {
      if (Boolean(right.is_source_post) !== Boolean(left.is_source_post)) {
        return Number(Boolean(right.is_source_post)) - Number(Boolean(left.is_source_post));
      }
      return (Number(right.attention) || 0) - (Number(left.attention) || 0);
    });
    const spacing = orderedNodes.length <= 1 ? 0 : (height - paddingY * 2) / (orderedNodes.length - 1);

    orderedNodes.forEach((node, index) => {
      const attention = typeof node.attention === "number" ? Math.max(0, node.attention) : 0;
      const chartNode = {
        ...node,
        label: node.display_name || node.screen_name || `节点 ${node.position}`,
        cx: paddingX + layer * layerGap,
        cy: orderedNodes.length <= 1 ? height / 2 : paddingY + index * spacing,
        radius: node.is_source_post ? 18 : Math.min(15, 8 + attention * 40),
        fill: node.is_source_post ? "#1d4ed8" : (node.verified ? "#047857" : "#475569")
      };
      chartNodes.push(chartNode);
      nodeByPosition.set(chartNode.position, chartNode);
    });
  }

  const chartEdges = edges
    .map(edge => {
      const source = nodeByPosition.get(edge.source_position);
      const target = nodeByPosition.get(edge.target_position);
      if (!source || !target) {
        return null;
      }

      return {
        key: `${edge.source_position}-${edge.target_position}`,
        x1: source.cx,
        y1: source.cy,
        x2: target.cx,
        y2: target.cy
      };
    })
    .filter(Boolean);

  const layerLabels = Array.from({ length: maxPathLength + 1 }, (_, index) => ({
    index,
    x: paddingX + index * layerGap
  }));

  return {
    width,
    height,
    nodes: chartNodes,
    edges: chartEdges,
    layerLabels
  };
});

const activeNode = computed(() => {
  return normalizedGraph.value.nodes.find(node => node.position === activePosition.value) || normalizedGraph.value.nodes[0] || null;
});

function setActive(node) {
  activePosition.value = node.position;
}

function formatPercent(value) {
  if (typeof value !== "number") {
    return "-";
  }

  return `${(value * 100).toFixed(2)}%`;
}
</script>

<template>
  <section class="graph-chart-shell">
    <div v-if="normalizedGraph.nodes.length" class="graph-chart-grid">
      <div class="graph-stage">
        <svg
          class="graph-svg"
          :viewBox="`0 0 ${normalizedGraph.width} ${normalizedGraph.height}`"
          role="img"
          aria-label="传播路径图"
        >
          <g class="graph-layer-guides">
            <line
              v-for="layer in normalizedGraph.layerLabels"
              :key="`guide-${layer.index}`"
              :x1="layer.x"
              :x2="layer.x"
              y1="28"
              :y2="normalizedGraph.height - 28"
            />
            <text
              v-for="layer in normalizedGraph.layerLabels"
              :key="`label-${layer.index}`"
              :x="layer.x"
              y="24"
              text-anchor="middle"
            >
              {{ `层级 ${layer.index}` }}
            </text>
          </g>

          <g class="graph-edges">
            <line
              v-for="edge in normalizedGraph.edges"
              :key="edge.key"
              :x1="edge.x1"
              :y1="edge.y1"
              :x2="edge.x2"
              :y2="edge.y2"
            />
          </g>

          <g v-for="node in normalizedGraph.nodes" :key="node.position" class="graph-node">
            <circle
              :cx="node.cx"
              :cy="node.cy"
              :r="node.radius"
              :fill="node.fill"
              tabindex="0"
              @mouseenter="setActive(node)"
              @focus="setActive(node)"
            >
              <title>{{ `${node.label} / 层级 ${node.path_length} / 关注度 ${formatPercent(node.attention)}` }}</title>
            </circle>
            <text :x="node.cx" :y="node.cy + 4" text-anchor="middle">{{ node.position }}</text>
          </g>
        </svg>
      </div>

      <article v-if="activeNode" class="graph-detail-card">
        <span class="mini-label">节点详情</span>
        <strong>{{ activeNode.label }}</strong>
        <p>{{ activeNode.post_preview || "该节点暂时没有可预览的内容" }}</p>
        <div class="graph-meta">
          <span>节点序号 {{ activeNode.position }}</span>
          <span>传播层级 {{ activeNode.path_length }}</span>
          <span>模型关注度 {{ formatPercent(activeNode.attention) }}</span>
        </div>
      </article>
    </div>

    <div v-else class="graph-empty">
      当前没有可展示的传播路径结果
    </div>
  </section>
</template>

<style scoped>
.graph-chart-shell {
  display: grid;
  gap: 16px;
}

.graph-chart-grid {
  display: grid;
  gap: 16px;
}

.graph-stage {
  overflow-x: auto;
  border: 1px solid var(--line);
  border-radius: 12px;
  background:
    linear-gradient(rgba(148, 163, 184, 0.22) 1px, transparent 1px),
    linear-gradient(90deg, rgba(148, 163, 184, 0.22) 1px, transparent 1px),
    #ffffff;
  background-size: 24px 24px, 24px 24px, 100% 100%;
}

.graph-svg {
  display: block;
  width: 100%;
  min-width: 680px;
  height: auto;
}

.graph-layer-guides line {
  stroke: #cbd5e1;
  stroke-width: 1;
}

.graph-layer-guides text {
  fill: #475569;
  font-size: 12px;
  font-weight: 700;
}

.graph-edges line {
  stroke: #64748b;
  stroke-width: 3;
  stroke-linecap: round;
}

.graph-node circle {
  cursor: pointer;
  stroke: #1f2937;
  stroke-width: 2;
  transition: stroke-width 0.14s ease;
}

.graph-node circle:hover,
.graph-node circle:focus {
  stroke-width: 3;
  outline: none;
}

.graph-node text {
  fill: #fff;
  font-size: 12px;
  font-weight: 800;
  pointer-events: none;
}

.graph-detail-card {
  display: grid;
  gap: 10px;
  min-width: 0;
  padding: 18px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: #f8fafc;
}

.graph-detail-card strong {
  font-size: 1.12rem;
}

.graph-detail-card p {
  margin: 0;
  color: var(--muted);
  line-height: 1.7;
}

.graph-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.graph-meta span {
  padding: 8px 12px;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: #f8fafc;
  color: #334155;
  font-size: 0.92rem;
}

.graph-empty {
  padding: 18px;
  border-radius: 12px;
  border: 1px solid var(--line);
  background: #f8fafc;
  color: var(--muted);
}

@media (max-width: 720px) {
  .graph-meta {
    flex-direction: column;
  }
}
</style>
