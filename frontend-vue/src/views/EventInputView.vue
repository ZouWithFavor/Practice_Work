<script setup>
defineOptions({
  name: "EventInputView"
});

import { computed, ref, watch } from "vue";
import { useRouter } from "vue-router";

import PropagationNodeCard from "../components/PropagationNodeCard.vue";
import { useConsoleStore } from "../stores/consoleStore";

const router = useRouter();
const store = useConsoleStore();
const exampleQuery = ref("");
const examplePage = ref(1);
const examplePageSize = 20;
const exampleListExpanded = ref(false);
const propagationPage = ref(1);
const propagationPageSize = 12;
const expandedNodeIndex = ref(null);

const selectedDatasetExample = computed(() => store.selectedDatasetExample.value);
const selectedExampleNumber = computed({
  get() {
    const index = Number.parseInt(String(store.state.selectedDatasetExampleIndex || ""), 10);
    return Number.isInteger(index) ? String(index + 1) : "";
  },
  set(value) {
    const digits = String(value ?? "").replace(/[^\d]/g, "");

    if (!digits) {
      store.state.selectedDatasetExampleIndex = "";
      return;
    }

    const nextNumber = Number.parseInt(digits, 10);

    if (!Number.isInteger(nextNumber) || nextNumber <= 0) {
      store.state.selectedDatasetExampleIndex = "";
      return;
    }

    store.state.selectedDatasetExampleIndex = String(nextNumber - 1);
  }
});

const importCards = computed(() => {
  return [
    {
      title: "参考样例",
      value: store.state.datasetExamplesLoaded ? `${store.state.datasetExamples.length} 条` : "未加载",
      detail: store.state.datasetExamplesLoading
        ? "正在读取样例库"
        : (store.state.datasetExamplesLoaded ? "可直接导入为当前事件" : "按需加载，避免首页堆积内容")
    },
    {
      title: "正文长度",
      value: `${store.sourceTextLength.value} 字`,
      detail: store.sourceTextLength.value ? "核心新闻内容已填写" : "还没有填写原始内容"
    },
    {
      title: "传播节点",
      value: `${store.propagationCount.value} 个`,
      detail: store.propagationCount.value ? "已补充传播线索" : "可继续添加传播节点"
    }
  ];
});

const matchedDatasetExamples = computed(() => {
  if (!store.state.datasetExamplesLoaded) {
    return [];
  }

  const query = exampleQuery.value.trim().toLowerCase();

  if (!query) {
    return store.state.datasetExamples;
  }

  return store.state.datasetExamples.filter(item => {
    const searchableText = [
      `样例 ${item.index + 1}`,
      String(item.index + 1),
      resolveExampleLabel(item),
      item.source_screen_name || "",
      item.source_text_preview || ""
    ].join(" ").toLowerCase();

    return searchableText.includes(query);
  });
});

const totalExamplePages = computed(() => {
  return Math.max(1, Math.ceil(matchedDatasetExamples.value.length / examplePageSize));
});

const visibleDatasetExamples = computed(() => {
  const start = (examplePage.value - 1) * examplePageSize;
  return matchedDatasetExamples.value.slice(start, start + examplePageSize);
});

const selectedExampleValid = computed(() => {
  const index = Number.parseInt(String(store.state.selectedDatasetExampleIndex || ""), 10);
  return Number.isInteger(index) && index >= 0 && index < store.state.datasetExamples.length;
});

const totalPropagationPages = computed(() => {
  return Math.max(1, Math.ceil(store.state.propagationPosts.length / propagationPageSize));
});

const visiblePropagationPosts = computed(() => {
  const start = (propagationPage.value - 1) * propagationPageSize;

  return store.state.propagationPosts.slice(start, start + propagationPageSize).map((post, offset) => ({
    post,
    index: start + offset
  }));
});

const propagationRange = computed(() => {
  if (!store.state.propagationPosts.length) {
    return "0 / 0";
  }

  const start = (propagationPage.value - 1) * propagationPageSize + 1;
  const end = Math.min(store.state.propagationPosts.length, propagationPage.value * propagationPageSize);
  return `${start}-${end} / ${store.state.propagationPosts.length}`;
});

const exampleRange = computed(() => {
  if (!matchedDatasetExamples.value.length) {
    return "0 / 0";
  }

  const start = (examplePage.value - 1) * examplePageSize + 1;
  const end = Math.min(matchedDatasetExamples.value.length, examplePage.value * examplePageSize);
  return `${start}-${end} / ${matchedDatasetExamples.value.length}`;
});

watch(
  () => store.state.propagationPosts.length,
  length => {
    if (!length) {
      propagationPage.value = 1;
      expandedNodeIndex.value = null;
      return;
    }

    if (propagationPage.value > totalPropagationPages.value) {
      propagationPage.value = totalPropagationPages.value;
    }

    if (expandedNodeIndex.value !== null && expandedNodeIndex.value >= length) {
      expandedNodeIndex.value = null;
    }
  }
);

watch(propagationPage, page => {
  const start = (page - 1) * propagationPageSize;
  const end = start + propagationPageSize;

  if (expandedNodeIndex.value !== null && (expandedNodeIndex.value < start || expandedNodeIndex.value >= end)) {
    expandedNodeIndex.value = null;
  }
});

watch(exampleQuery, () => {
  examplePage.value = 1;
});

watch(
  () => matchedDatasetExamples.value.length,
  length => {
    if (!length) {
      examplePage.value = 1;
      return;
    }

    if (examplePage.value > totalExamplePages.value) {
      examplePage.value = totalExamplePages.value;
    }
  }
);

function resolveExampleLabel(item) {
  return item?.ground_truth_label_display || item?.ground_truth_label || "未知";
}

function formatExampleMeta(item) {
  const segments = [`${item.post_count} 个节点`];

  if (item.source_screen_name) {
    segments.push(`@${item.source_screen_name}`);
  }

  return segments.join(" / ");
}

function selectExample(index) {
  store.state.selectedDatasetExampleIndex = String(index);
}

async function loadExamples(force = false) {
  try {
    await store.fetchTestExamples(force);
    exampleListExpanded.value = true;
    examplePage.value = 1;
  } catch {
  }
}

async function refreshExamples() {
  await loadExamples(true);
}

async function handleImportExample() {
  try {
    await store.importTestExample();
    propagationPage.value = 1;
    expandedNodeIndex.value = null;
  } catch {
  }
}

async function handlePredict() {
  try {
    await store.submitPrediction("predict");
    router.push({ name: "results" });
  } catch {
  }
}

function addPropagationPost() {
  store.addPropagationPost();
  const lastIndex = store.state.propagationPosts.length - 1;
  propagationPage.value = Math.floor(lastIndex / propagationPageSize) + 1;
  expandedNodeIndex.value = lastIndex;
}

function removePropagationPost(index) {
  store.removePropagationPost(index);

  if (expandedNodeIndex.value === index) {
    expandedNodeIndex.value = null;
    return;
  }

  if (expandedNodeIndex.value !== null && expandedNodeIndex.value > index) {
    expandedNodeIndex.value -= 1;
  }
}

function toggleNodeEditor(index) {
  expandedNodeIndex.value = expandedNodeIndex.value === index ? null : index;
}

function goToPreviousPage() {
  if (propagationPage.value > 1) {
    propagationPage.value -= 1;
  }
}

function goToNextPage() {
  if (propagationPage.value < totalPropagationPages.value) {
    propagationPage.value += 1;
  }
}

function goToPreviousExamplePage() {
  if (examplePage.value > 1) {
    examplePage.value -= 1;
  }
}

function goToNextExamplePage() {
  if (examplePage.value < totalExamplePages.value) {
    examplePage.value += 1;
  }
}

function toggleExampleList() {
  exampleListExpanded.value = !exampleListExpanded.value;
}
</script>

<template>
  <section class="page-stack">
    <section class="surface-card highlight-card">
      <div class="section-head wide-head">
        <div>
          <p class="section-kicker">样例与检测</p>
          <h3>导入样例或直接检测当前事件</h3>
          <p class="section-copy">可以先加载测试样例快速体验，也可以手动填写真实新闻内容</p>
        </div>
      </div>

      <div class="mini-card-grid">
        <article v-for="card in importCards" :key="card.title" class="mini-card">
          <span class="mini-label">{{ card.title }}</span>
          <strong class="mini-value">{{ card.value }}</strong>
          <p class="mini-detail">{{ card.detail }}</p>
        </article>
      </div>

      <div class="example-toolbar">
        <label class="field compact-field">
          <span>模型语言</span>
          <select :value="store.state.modelLanguage" @change="store.setModelLanguage($event.target.value)">
            <option value="en">英文模型</option>
            <option value="zh">中文模型</option>
          </select>
        </label>

        <label class="field">
          <span>搜索样例</span>
          <input
            v-model="exampleQuery"
            type="text"
            placeholder="输入样例编号、账号或内容关键词"
            :disabled="!store.state.datasetExamplesLoaded || store.state.datasetExamplesLoading"
          />
        </label>

        <label class="field compact-field">
          <span>样例编号</span>
          <input
            v-model="selectedExampleNumber"
            type="number"
            min="1"
            :max="store.state.datasetExamplesLoaded ? store.state.datasetExamples.length : undefined"
            placeholder="例如 12"
            :disabled="!store.state.datasetExamplesLoaded || store.state.datasetExamplesLoading"
          />
        </label>

        <div class="action-group">
          <button class="soft-button" type="button" :disabled="store.state.datasetExamplesLoading" @click="refreshExamples">
            {{ store.state.datasetExamplesLoaded ? "刷新样例库" : "加载样例库" }}
          </button>
          <button
            v-if="store.state.datasetExamplesLoaded"
            class="soft-button"
            type="button"
            @click="toggleExampleList"
          >
            {{ exampleListExpanded ? "收起样例列表" : "展开样例列表" }}
          </button>
          <button
            class="primary-button"
            type="button"
            :disabled="store.state.datasetExampleImporting || !selectedExampleValid"
            @click="handleImportExample"
          >
            导入当前样例
          </button>
          <button
            class="accent-button"
            type="button"
            :disabled="store.state.isSubmitting"
            @click="handlePredict"
          >
            开始检测
          </button>
        </div>
      </div>

      <p v-if="store.state.datasetExamplesError" class="inline-feedback error-text">
        {{ store.state.datasetExamplesError }}
      </p>

      <div v-if="store.state.validationErrors.length" class="validation-panel" role="alert">
        <strong>请先调整这些内容</strong>
        <ul>
          <li v-for="error in store.state.validationErrors" :key="error">{{ error }}</li>
        </ul>
      </div>

      <div v-if="store.state.datasetExamplesLoaded && exampleListExpanded" class="example-browser">
        <div class="stack-toolbar">
          <span class="mini-label">当前显示 {{ exampleRange }}</span>

          <div class="action-group">
            <button class="soft-button" type="button" :disabled="examplePage === 1" @click="goToPreviousExamplePage">
              上一页
            </button>
            <span class="pager-text">第 {{ examplePage }} / {{ totalExamplePages }} 页</span>
            <button
              class="soft-button"
              type="button"
              :disabled="examplePage === totalExamplePages"
              @click="goToNextExamplePage"
            >
              下一页
            </button>
          </div>
        </div>

        <div v-if="visibleDatasetExamples.length" class="example-list">
          <button
            v-for="item in visibleDatasetExamples"
            :key="item.index"
            v-memo="[item.index, store.state.selectedDatasetExampleIndex, item.source_text_preview]"
            class="example-item"
            :class="{ 'is-active': String(item.index) === String(store.state.selectedDatasetExampleIndex) }"
            type="button"
            @click="selectExample(item.index)"
          >
            <div class="example-item-head">
              <strong>样例 {{ item.index + 1 }}</strong>
              <span>{{ resolveExampleLabel(item) }}</span>
            </div>
            <p>{{ item.source_text_preview }}</p>
            <small>{{ formatExampleMeta(item) }}</small>
          </button>
        </div>

        <div v-else class="empty-state-panel compact-empty">
          <p>没有找到匹配样例换个关键词试试，或直接输入样例编号</p>
        </div>

        <p class="inline-feedback">共匹配 {{ matchedDatasetExamples.length }} 条，每页显示 20 条</p>
      </div>

      <div v-if="selectedDatasetExample" class="example-focus">
        <div class="example-meta">
          <span>参考标签：{{ resolveExampleLabel(selectedDatasetExample) }}</span>
          <span>传播节点：{{ selectedDatasetExample.post_count }}</span>
          <span>来源账号：{{ selectedDatasetExample.source_screen_name || "-" }}</span>
        </div>
        <p>{{ selectedDatasetExample.source_text_preview }}</p>
      </div>
    </section>

    <section class="surface-card">
      <div class="section-head">
        <div>
          <p class="section-kicker">事件设置</p>
          <h3>确认事件编号与解释范围</h3>
        </div>
      </div>

      <div class="field-grid two-column">
        <label class="field">
          <span>事件名称或编号</span>
          <input v-model="store.state.eventId" type="text" maxlength="64" placeholder="例如：事件一号" />
        </label>
        <label class="field">
          <span>重点展示数量</span>
          <input v-model.number="store.state.topK" type="number" min="1" max="20" step="1" inputmode="numeric" />
        </label>
      </div>
    </section>

    <section class="surface-card">
      <div class="section-head">
        <div>
          <p class="section-kicker">原始内容</p>
          <h3>填写最初发布的新闻内容</h3>
        </div>
      </div>

      <div class="field-grid two-column">
        <label class="field">
          <span>原始内容编号</span>
          <input
            v-model="store.state.sourcePost.id_str"
            type="text"
            maxlength="64"
            placeholder="例如：0001"
          />
        </label>
        <label class="field">
          <span>发布时间</span>
          <input
            v-model="store.state.sourcePost.created_at"
            type="text"
            maxlength="40"
            placeholder="例如：2015-01-07 12:13:01"
          />
        </label>
      </div>

      <label class="field">
        <span>原始内容正文</span>
        <textarea
          v-model="store.state.sourcePost.text"
          rows="6"
          maxlength="5000"
          placeholder="请输入待分析事件的原始新闻内容"
        ></textarea>
      </label>

      <div class="field-grid three-column">
        <label class="field">
          <span>账号名称</span>
          <input v-model="store.state.sourcePost.user.screen_name" type="text" maxlength="100" placeholder="例如：来源账号" />
        </label>
        <label class="field">
          <span>显示名称</span>
          <input v-model="store.state.sourcePost.user.name" type="text" maxlength="100" placeholder="例如：来源账号" />
        </label>
        <label class="field">
          <span>账号创建时间</span>
          <input
            v-model="store.state.sourcePost.user.created_at"
            type="text"
            maxlength="40"
            placeholder="例如：2009-07-26 12:40:25"
          />
        </label>
      </div>

      <label class="field">
        <span>账号简介</span>
        <input v-model="store.state.sourcePost.user.description" type="text" maxlength="500" placeholder="例如：新闻观察者" />
      </label>

      <div class="field-grid three-column">
        <label class="field">
          <span>粉丝数</span>
          <input v-model.number="store.state.sourcePost.user.followers_count" type="number" min="0" step="1" inputmode="numeric" />
        </label>
        <label class="field">
          <span>关注数</span>
          <input v-model.number="store.state.sourcePost.user.friends_count" type="number" min="0" step="1" inputmode="numeric" />
        </label>
        <label class="field">
          <span>发帖数</span>
          <input v-model.number="store.state.sourcePost.user.statuses_count" type="number" min="0" step="1" inputmode="numeric" />
        </label>
      </div>

      <div class="toggle-row">
        <label class="checkbox-field">
          <input v-model="store.state.sourcePost.user.verified" type="checkbox" />
          <span>已认证账号</span>
        </label>
        <label class="checkbox-field">
          <input v-model="store.state.sourcePost.user.geo_enabled" type="checkbox" />
          <span>开启地理位置</span>
        </label>
      </div>
    </section>

    <section class="surface-card">
      <div class="section-head wide-head">
        <div>
          <p class="section-kicker">传播线索</p>
          <h3>补充扩散路径中的关键节点</h3>
        </div>

        <button class="soft-button" type="button" @click="addPropagationPost()">
          新增传播节点
        </button>
      </div>

      <div v-if="!store.state.propagationPosts.length" class="empty-state-panel">
        <strong>还没有传播节点</strong>
        <p>可以先导入样例，也可以手动新增第一条传播记录</p>
      </div>

      <div v-else class="page-stack">
        <div class="stack-toolbar">
          <span class="mini-label">当前显示 {{ propagationRange }}</span>

          <div class="action-group">
            <button class="soft-button" type="button" :disabled="propagationPage === 1" @click="goToPreviousPage">
              上一页
            </button>
            <span class="pager-text">第 {{ propagationPage }} / {{ totalPropagationPages }} 页</span>
            <button
              class="soft-button"
              type="button"
              :disabled="propagationPage === totalPropagationPages"
              @click="goToNextPage"
            >
              下一页
            </button>
          </div>
        </div>

        <div class="propagation-stack">
          <PropagationNodeCard
            v-for="item in visiblePropagationPosts"
            :key="`${item.index}-${item.post.id_str}`"
            v-memo="[item.index, item.post.id_str, expandedNodeIndex === item.index]"
            :post="item.post"
            :index="item.index"
            :expanded="expandedNodeIndex === item.index"
            @remove="removePropagationPost"
            @toggle="toggleNodeEditor"
          />
        </div>
      </div>
    </section>
  </section>
</template>
