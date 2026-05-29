import { computed, markRaw, reactive } from "vue";

import {
  getSystemHealth,
  getSystemVersion,
  getTestExample,
  getTestExamples,
  postExplanation,
  postPrediction
} from "../api/systemApi";
import {
  SAMPLE_REQUEST,
  clonePayload,
  createEmptyPropagationPost,
  createEmptySourcePost
} from "../utils/requestTemplates";

const EMPTY_RAW_LIST = markRaw([]);
const POST_ID_PATTERN = /^[A-Za-z0-9_.:-]{1,64}$/;
const TWITTER_DATE_PATTERN = /^[A-Z][a-z]{2} [A-Z][a-z]{2} \d{2} \d{2}:\d{2}:\d{2} [+-]\d{4} \d{4}$/;
const ISO_DATE_TIME_PATTERN = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}/;

function createEmptyPayload() {
  return {
    event_id: "",
    model_language: "en",
    source_post: createEmptySourcePost(),
    propagation_posts: [],
    top_k: 5
  };
}

function createEmptyPropagationGraph() {
  return markRaw({
    nodes: EMPTY_RAW_LIST,
    edges: EMPTY_RAW_LIST,
    maxPathLength: 0
  });
}

function normalizePropagationGraph(graph) {
  return markRaw({
    nodes: Array.isArray(graph?.nodes) ? markRaw(graph.nodes) : EMPTY_RAW_LIST,
    edges: Array.isArray(graph?.edges) ? markRaw(graph.edges) : EMPTY_RAW_LIST,
    maxPathLength: Number(graph?.maxPathLength ?? graph?.max_path_length) || 0
  });
}

function createEmptyRecordContext() {
  return {
    source: "live",
    taskId: null,
    taskNo: "",
    taskStatus: "",
    taskStatusDisplay: "",
    requestMode: "",
    requestModeDisplay: "",
    submitterUserId: null,
    submitterName: "",
    reviewStatus: "",
    reviewStatusDisplay: "",
    reviewFinalLabel: "",
    reviewFinalLabelDisplay: "",
    reviewFinalComment: "",
    createdAt: "",
    finishedAt: ""
  };
}

function createEmptyManualReview() {
  return {
    needed: false,
    title: "",
    reason: "",
    confidence: null,
    referenceLabel: "",
    exampleNumber: null
  };
}

function createEmptyWorkspaceSignal() {
  return {
    title: "",
    detail: "",
    tone: "neutral"
  };
}

function normalizeDisplayObject(value) {
  return value && typeof value === "object" && !Array.isArray(value) ? markRaw(value) : markRaw({});
}

function normalizeList(value) {
  return Array.isArray(value) ? markRaw(value) : EMPTY_RAW_LIST;
}

function cleanDisplayText(value) {
  return String(value || "")
    .replace(/\u3002/g, "")
    .replaceAll("GCAN", "传播结构模型")
    .replace(/\bnon-rumour\b/gi, "非虚假新闻")
    .replace(/\brumour\b/gi, "虚假新闻")
    .replace(/\ben\b/gi, "英文")
    .replace(/\bzh\b/gi, "中文");
}

function cleanDisplayValue(value) {
  if (typeof value === "string") {
    return cleanDisplayText(value);
  }
  if (Array.isArray(value)) {
    return markRaw(value.map(item => cleanDisplayValue(item)));
  }
  if (value && typeof value === "object") {
    return markRaw(Object.fromEntries(
      Object.entries(value).map(([key, item]) => [key, cleanDisplayValue(item)])
    ));
  }
  return value;
}

function normalizeDisplayList(value) {
  return Array.isArray(value) ? markRaw(value.map(item => cleanDisplayValue(item))) : EMPTY_RAW_LIST;
}

function normalizeProbabilityDisplay(value) {
  const raw = value && typeof value === "object" && !Array.isArray(value) ? value : {};
  return markRaw(Object.fromEntries(
    Object.entries(raw).map(([key, item]) => [cleanDisplayText(key), item])
  ));
}

const state = reactive({
  initialized: false,
  eventId: "",
  modelLanguage: "en",
  topK: 5,
  sourcePost: createEmptySourcePost(),
  propagationPosts: [],
  datasetExamples: [],
  datasetExamplesLoaded: false,
  datasetExamplesLoading: false,
  datasetExampleImporting: false,
  datasetExamplesError: "",
  validationErrors: [],
  selectedDatasetExampleIndex: "",
  importedExampleContext: {
    dataset: "",
    index: null,
    exampleNumber: null,
    referenceLabel: "",
    referenceLabelDisplay: ""
  },
  message: {
    text: "欢迎使用虚假新闻检测控制台",
    type: "neutral"
  },
  status: {
    gatewayValue: "待连接",
    gatewayDetail: "请先启动后端服务",
    modelValue: "待连接",
    modelDetail: "等待状态刷新",
    artifactName: "未识别",
    artifactDetail: "刷新状态后显示当前模型",
    windowStatus: "重点 5 条",
    windowDetail: "默认展示最重要的 5 条解释线索"
  },
  result: {
    resultId: null,
    labelCode: "",
    label: "",
    confidence: null,
    eventId: "",
    modelLanguage: "",
    modelVersionCode: "",
    probabilities: markRaw({}),
    tone: "neutral",
    title: "",
    summary: "",
    adviceItems: EMPTY_RAW_LIST,
    workspaceSignal: createEmptyWorkspaceSignal(),
    analysisCards: EMPTY_RAW_LIST,
    analysisInsights: EMPTY_RAW_LIST,
    analysisChartSummary: EMPTY_RAW_LIST,
    analysisFocusWords: EMPTY_RAW_LIST,
    sourceAttentionTokens: EMPTY_RAW_LIST,
    topWords: EMPTY_RAW_LIST,
    topNodes: EMPTY_RAW_LIST,
    projectionPoints: EMPTY_RAW_LIST,
    propagationGraph: createEmptyPropagationGraph(),
    manualReview: createEmptyManualReview()
  },
  recordContext: createEmptyRecordContext(),
  isSubmitting: false
});

function setMessage(text, type = "neutral") {
  state.message.text = cleanDisplayText(text);
  state.message.type = type;
}

function setValidationErrors(errors) {
  state.validationErrors = Array.isArray(errors) ? errors : [];
}

function normalizeEmpty(value) {
  const next = String(value || "").trim();
  return next ? next : null;
}

function toInt(value, fallback = 0) {
  const parsed = Number.parseInt(value, 10);
  return Number.isFinite(parsed) ? parsed : fallback;
}

function shortArtifactName(path) {
  if (!path) {
    return "未识别";
  }

  const parts = path.split(/[\\/]/);
  return parts[parts.length - 1];
}

function clearResult() {
  state.result.resultId = null;
  state.result.labelCode = "";
  state.result.label = "";
  state.result.confidence = null;
  state.result.eventId = "";
  state.result.modelLanguage = "";
  state.result.modelVersionCode = "";
  state.result.probabilities = markRaw({});
  state.result.tone = "neutral";
  state.result.title = "";
  state.result.summary = "";
  state.result.adviceItems = EMPTY_RAW_LIST;
  state.result.workspaceSignal = createEmptyWorkspaceSignal();
  state.result.analysisCards = EMPTY_RAW_LIST;
  state.result.analysisInsights = EMPTY_RAW_LIST;
  state.result.analysisChartSummary = EMPTY_RAW_LIST;
  state.result.analysisFocusWords = EMPTY_RAW_LIST;
  state.result.sourceAttentionTokens = EMPTY_RAW_LIST;
  state.result.topWords = EMPTY_RAW_LIST;
  state.result.topNodes = EMPTY_RAW_LIST;
  state.result.projectionPoints = EMPTY_RAW_LIST;
  state.result.propagationGraph = createEmptyPropagationGraph();
  state.result.manualReview = createEmptyManualReview();
}

function clearRecordContext() {
  state.recordContext = createEmptyRecordContext();
}

function clearImportedExampleContext() {
  state.importedExampleContext = {
    dataset: "",
    index: null,
    exampleNumber: null,
    referenceLabel: "",
    referenceLabelDisplay: ""
  };
}

function isImportedDatasetExample() {
  return Number.isInteger(state.importedExampleContext.index)
    || state.importedExampleContext.exampleNumber !== null;
}

function hasControlCharacters(value) {
  return /[\u0000-\u001F\u007F]/.test(String(value || ""));
}

function isLikelyDateTime(value) {
  const text = String(value || "").trim();
  if (!text) {
    return true;
  }

  return TWITTER_DATE_PATTERN.test(text)
    || ISO_DATE_TIME_PATTERN.test(text)
    || !Number.isNaN(Date.parse(text));
}

function validatePostId(value, label, errors) {
  const text = String(value || "").trim();
  if (!text) {
    return;
  }

  if (!POST_ID_PATTERN.test(text)) {
    errors.push(`${label}只能使用字母、数字、下划线、短横线、点号或冒号，长度不超过 64`);
  }
}

function validateShortText(value, label, maxLength, errors, options = {}) {
  const text = String(value || "").trim();
  if (text.length > maxLength) {
    errors.push(`${label}最多 ${maxLength} 个字符，建议再精简一些`);
  }
  if (!options.allowDatasetArtifacts && hasControlCharacters(text)) {
    errors.push(`${label}包含不可见控制字符，请删除后再提交`);
  }
}

function validateNonNegativeInteger(value, label, errors) {
  if (value === "" || value === null || value === undefined) {
    return;
  }

  const number = Number(value);
  if (!Number.isInteger(number) || number < 0) {
    errors.push(`${label}请填写 0 或更大的整数`);
  }
}

function validateUserInput(user, prefix, errors, options = {}) {
  const nextUser = user || {};
  validateShortText(nextUser.screen_name, `${prefix}账号名称`, 100, errors, options);
  validateShortText(nextUser.name, `${prefix}显示名称`, 100, errors, options);
  validateShortText(nextUser.description, `${prefix}账号简介`, 500, errors, options);
  validateNonNegativeInteger(nextUser.followers_count, `${prefix}粉丝数`, errors);
  validateNonNegativeInteger(nextUser.friends_count, `${prefix}关注数`, errors);
  validateNonNegativeInteger(nextUser.statuses_count, `${prefix}发帖数`, errors);

  if (!isLikelyDateTime(nextUser.created_at)) {
    errors.push(`${prefix}账号创建时间格式看起来不太对，可使用 2015-01-07 12:13:01`);
  }
}

function validateCurrentInput(options = {}) {
  const errors = [];
  const allowDatasetArtifacts = Boolean(options.allowDatasetArtifacts);
  const eventId = String(state.eventId || "").trim();
  const sourceText = String(state.sourcePost.text || "").trim();
  const topK = Number(state.topK);

  validateShortText(eventId, "事件名称或编号", 64, errors, { allowDatasetArtifacts });
  if (!Number.isInteger(topK) || topK < 1 || topK > 20) {
    errors.push("重点展示数量请填写 1 到 20 之间的整数");
  }

  validatePostId(state.sourcePost.id_str, "原始内容编号", errors);
  if (!sourceText) {
    errors.push("原始内容还没有填写，先补充新闻正文再检测");
  } else if (sourceText.length < 5) {
    errors.push("原始内容太短了，请至少补充一句完整新闻内容");
  } else if (sourceText.length > 5000) {
    errors.push("原始内容超过 5000 个字符，建议截取和事件最相关的正文");
  }

  if (!isLikelyDateTime(state.sourcePost.created_at)) {
    errors.push("原始内容发布时间格式看起来不太对，可使用 2015-01-07 12:13:01");
  }
  validateUserInput(state.sourcePost.user, "原始内容", errors, { allowDatasetArtifacts });

  const allIds = new Set();
  const sourceId = String(state.sourcePost.id_str || "").trim();
  if (sourceId) {
    allIds.add(sourceId);
  }

  state.propagationPosts.forEach((post, index) => {
    const number = index + 1;
    const nodeLabel = `第 ${number} 个传播节点`;
    const postId = String(post.id_str || "").trim();
    const parentId = String(post.in_reply_to_status_id_str || "").trim();
    const text = String(post.text || "").trim();

    validatePostId(postId, `${nodeLabel}编号`, errors);
    if (!allowDatasetArtifacts) {
      validatePostId(parentId, `${nodeLabel}回复对象编号`, errors);
    }
    if (!text) {
      errors.push(`${nodeLabel}还没有填写传播内容，补充文字或删除该节点`);
    } else if (text.length > 3000) {
      errors.push(`${nodeLabel}传播内容超过 3000 个字符，建议保留关键内容`);
    }
    if (!isLikelyDateTime(post.created_at)) {
      errors.push(`${nodeLabel}发布时间格式看起来不太对，可使用 2015-01-07 12:20:01`);
    }
    validateUserInput(post.user, nodeLabel, errors, { allowDatasetArtifacts });

    if (postId) {
      if (allIds.has(postId)) {
        errors.push(`${nodeLabel}编号和已有节点重复，请换成唯一编号`);
      }
      allIds.add(postId);
    }
  });

  if (!allowDatasetArtifacts) {
    state.propagationPosts.forEach((post, index) => {
      const parentId = String(post.in_reply_to_status_id_str || "").trim();
      if (parentId && !allIds.has(parentId)) {
        errors.push(`第 ${index + 1} 个传播节点的回复对象编号找不到，请填写原始内容编号或某个已存在传播节点编号`);
      }
    });
  }

  return errors;
}

function updateWindowState(explanation) {
  const topK = explanation?.top_k || state.topK || 5;
  const totalNodes = explanation?.total_nodes ?? (state.propagationPosts.length + 1);

  state.status.windowStatus = `重点 ${topK} 条`;
  state.status.windowDetail = explanation
    ? `当前分析覆盖 ${totalNodes} 个节点，重点展示前 ${topK} 条解释线索`
    : `当前会优先展示前 ${topK} 条解释线索`;
}

function buildPayload() {
  const payload = {
    event_id: normalizeEmpty(state.eventId),
    model_language: state.modelLanguage || "en",
    source_post: {
      id_str: normalizeEmpty(state.sourcePost.id_str),
      text: String(state.sourcePost.text || "").trim(),
      created_at: normalizeEmpty(state.sourcePost.created_at),
      user: {
        screen_name: normalizeEmpty(state.sourcePost.user.screen_name),
        name: normalizeEmpty(state.sourcePost.user.name),
        description: normalizeEmpty(state.sourcePost.user.description),
        followers_count: toInt(state.sourcePost.user.followers_count),
        friends_count: toInt(state.sourcePost.user.friends_count),
        statuses_count: toInt(state.sourcePost.user.statuses_count),
        verified: Boolean(state.sourcePost.user.verified),
        geo_enabled: Boolean(state.sourcePost.user.geo_enabled),
        created_at: normalizeEmpty(state.sourcePost.user.created_at)
      }
    },
    propagation_posts: state.propagationPosts.map(post => ({
      id_str: normalizeEmpty(post.id_str),
      text: normalizeEmpty(post.text) || "",
      created_at: normalizeEmpty(post.created_at),
      in_reply_to_status_id_str: normalizeEmpty(post.in_reply_to_status_id_str),
      user: {
        screen_name: normalizeEmpty(post.user.screen_name),
        name: normalizeEmpty(post.user.name),
        description: normalizeEmpty(post.user.description),
        followers_count: toInt(post.user.followers_count),
        friends_count: toInt(post.user.friends_count),
        statuses_count: toInt(post.user.statuses_count),
        verified: Boolean(post.user.verified),
        geo_enabled: Boolean(post.user.geo_enabled),
        created_at: normalizeEmpty(post.user.created_at)
      }
    })),
    top_k: Math.max(1, toInt(state.topK, 5))
  };

  if (state.importedExampleContext.referenceLabel) {
    payload.reference_context = {
      dataset: state.importedExampleContext.dataset || null,
      example_number: state.importedExampleContext.exampleNumber,
      reference_label: state.importedExampleContext.referenceLabel
    };
  }

  return payload;
}

const selectedDatasetExample = computed(() => {
  const selectedIndex = Number.parseInt(String(state.selectedDatasetExampleIndex || ""), 10);
  if (!Number.isInteger(selectedIndex)) {
    return null;
  }

  return state.datasetExamples.find(item => item.index === selectedIndex) || null;
});

const sourceTextLength = computed(() => String(state.sourcePost.text || "").trim().length);
const propagationCount = computed(() => state.propagationPosts.length);

const resultAvailable = computed(() => {
  return Boolean(
    state.result.label
    || state.result.confidence !== null
    || Object.keys(state.result.probabilities).length
    || state.result.sourceAttentionTokens.length
    || state.result.topWords.length
    || state.result.topNodes.length
  );
});

const analysisAvailable = computed(() => {
  return Boolean(
    state.result.sourceAttentionTokens.length
    || state.result.topWords.length
    || state.result.topNodes.length
    || state.result.projectionPoints.length
    || state.result.propagationGraph.nodes.length
  );
});

const eventReady = computed(() => sourceTextLength.value > 0);

function applyPayload(payload, options = {}) {
  const nextPayload = clonePayload(payload || {});
  const sourcePost = nextPayload.source_post || createEmptySourcePost();
  const sourceUser = sourcePost.user || createEmptySourcePost().user;
  const nextTopK = options.preserveTopK ? state.topK : (nextPayload.top_k || 5);

  state.eventId = nextPayload.event_id || "";
  state.modelLanguage = nextPayload.model_language || nextPayload.modelLanguage || "en";
  state.topK = nextTopK;
  state.sourcePost = {
    id_str: sourcePost.id_str || sourcePost.id || "",
    text: sourcePost.text || "",
    created_at: sourcePost.created_at || "",
    user: {
      screen_name: sourceUser.screen_name || "",
      name: sourceUser.name || "",
      description: sourceUser.description || "",
      followers_count: sourceUser.followers_count || 0,
      friends_count: sourceUser.friends_count || 0,
      statuses_count: sourceUser.statuses_count || 0,
      verified: Boolean(sourceUser.verified),
      geo_enabled: Boolean(sourceUser.geo_enabled),
      created_at: sourceUser.created_at || ""
    }
  };
  state.propagationPosts = (nextPayload.propagation_posts || []).map(post => ({
    id_str: post.id_str || post.id || "",
    text: post.text || "",
    created_at: post.created_at || "",
    in_reply_to_status_id_str: post.in_reply_to_status_id_str || post.in_reply_to_status_id || "",
    user: {
      screen_name: post.user?.screen_name || "",
      name: post.user?.name || "",
      description: post.user?.description || "",
      followers_count: post.user?.followers_count || 0,
      friends_count: post.user?.friends_count || 0,
      statuses_count: post.user?.statuses_count || 0,
      verified: Boolean(post.user?.verified),
      geo_enabled: Boolean(post.user?.geo_enabled),
      created_at: post.user?.created_at || ""
    }
  }));
  clearRecordContext();
  clearResult();
  setValidationErrors([]);
}

function initialize() {
  if (state.initialized) {
    return;
  }

  applyPayload(createEmptyPayload());
  state.initialized = true;
}

function loadSample() {
  applyPayload(SAMPLE_REQUEST);
  state.selectedDatasetExampleIndex = "";
  clearImportedExampleContext();
  setMessage("已加载系统样例，你可以继续编辑后再开始检测", "success");
}

function resetForm() {
  applyPayload(createEmptyPayload());
  state.selectedDatasetExampleIndex = "";
  clearImportedExampleContext();
  setMessage("已清空当前事件内容", "neutral");
}

function addPropagationPost() {
  state.propagationPosts.push(createEmptyPropagationPost());
}

function removePropagationPost(index) {
  state.propagationPosts.splice(index, 1);
}

async function fetchTestExamples(force = false) {
  if (state.datasetExamplesLoading) {
    return state.datasetExamples;
  }

  if (state.datasetExamplesLoaded && !force) {
    return state.datasetExamples;
  }

  state.datasetExamplesLoading = true;
  state.datasetExamplesError = "";

  try {
    const response = await getTestExamples(state.modelLanguage);
    state.datasetExamples = Array.isArray(response.items) ? markRaw(response.items) : EMPTY_RAW_LIST;
    state.datasetExamplesLoaded = true;

    const hasSelectedExample = state.datasetExamples.some(
      item => String(item.index) === String(state.selectedDatasetExampleIndex)
    );

    if (!hasSelectedExample) {
      state.selectedDatasetExampleIndex = state.datasetExamples.length ? String(state.datasetExamples[0].index) : "";
    }

    return state.datasetExamples;
  } catch (error) {
    state.datasetExamplesLoaded = false;
    state.datasetExamplesError = error.message;
    setMessage(`样例库加载失败：${error.message}`, "error");
    throw error;
  } finally {
    state.datasetExamplesLoading = false;
  }
}

async function importTestExample() {
  const index = Number.parseInt(String(state.selectedDatasetExampleIndex || ""), 10);
  if (!Number.isInteger(index) || index < 0) {
    throw new Error("请先选择一条样例");
  }

  state.datasetExampleImporting = true;
  setMessage(`正在导入样例 ${index + 1}`, "neutral");

  try {
    const response = await getTestExample(index, state.modelLanguage);
    const payload = clonePayload(response.payload || {});
    payload.model_language = state.modelLanguage;
    payload.top_k = state.topK || payload.top_k || 5;
    applyPayload(payload, { preserveTopK: true });
    state.selectedDatasetExampleIndex = String(index);

    const label = response.ground_truth_label_display
      || response.groundTruthLabelDisplay
      || response.ground_truth_label
      || "未知";

    state.importedExampleContext = {
      dataset: response.dataset || "test",
      index,
      exampleNumber: index + 1,
      referenceLabel: response.ground_truth_label || "",
      referenceLabelDisplay: label
    };

    setMessage(`已导入样例 ${index + 1}，参考标签为“${label}”`, "success");
    return response;
  } catch (error) {
    setMessage(`样例导入失败：${error.message}`, "error");
    throw error;
  } finally {
    state.datasetExampleImporting = false;
  }
}

function normalizeManualReviewResponse(response) {
  const manualReviewResponse = response?.manual_review || response?.manualReview || {};
  const needed = Boolean(
    manualReviewResponse.needed
    ?? manualReviewResponse.need_manual_review
    ?? manualReviewResponse.needManualReview
    ?? response?.need_manual_review
    ?? response?.needManualReview
  );

  if (!needed) {
    return createEmptyManualReview();
  }

  return {
    needed: true,
    title: cleanDisplayText(manualReviewResponse.title || "建议人工复核"),
    reason: cleanDisplayText(manualReviewResponse.reason || response?.manual_review_reason || response?.manualReviewReason || ""),
    confidence: typeof (manualReviewResponse.confidence ?? response?.confidence) === "number"
      ? (manualReviewResponse.confidence ?? response?.confidence)
      : null,
    referenceLabel: cleanDisplayText(manualReviewResponse.reference_label_display
      || manualReviewResponse.referenceLabelDisplay
      || manualReviewResponse.reference_label
      || manualReviewResponse.referenceLabel
      || ""),
    exampleNumber: manualReviewResponse.reference_example_number
      || manualReviewResponse.referenceExampleNumber
      || null
  };
}

function applyPredictionResponse(response, payload) {
  const explanation = response?.explanation || {};
  const manualReview = normalizeManualReviewResponse(response || {});

  state.result.resultId = response?.result_id || response?.resultId || null;
  state.result.labelCode = response?.label || "";
  state.result.label = cleanDisplayText(response?.label_display || response?.labelDisplay || response?.label || "");
  state.result.confidence = typeof response?.confidence === "number" ? response.confidence : null;
  state.result.eventId = response?.event_id || response?.eventId || payload?.event_id || state.eventId || "历史记录";
  state.result.modelLanguage = response?.model_language || response?.modelLanguage || payload?.model_language || state.modelLanguage || "";
  state.result.modelVersionCode = response?.model_version_code || response?.modelVersionCode || "";
  state.result.probabilities = normalizeProbabilityDisplay(
    response?.probabilities_display || response?.probabilitiesDisplay || response?.probabilities
  );
  state.result.tone = response?.result_tone || response?.resultTone || "neutral";
  state.result.title = cleanDisplayText(response?.result_title || response?.resultTitle || "");
  state.result.summary = cleanDisplayText(response?.result_summary || response?.resultSummary || "");
  state.result.adviceItems = normalizeDisplayList(response?.result_advice_items || response?.resultAdviceItems);
  state.result.workspaceSignal = cleanDisplayValue(response?.workspace_signal || response?.workspaceSignal || createEmptyWorkspaceSignal());
  state.result.analysisCards = normalizeDisplayList(response?.analysis_cards || response?.analysisCards);
  state.result.analysisInsights = normalizeDisplayList(response?.analysis_insights || response?.analysisInsights);
  state.result.analysisChartSummary = normalizeDisplayList(response?.analysis_chart_summary || response?.analysisChartSummary);
  state.result.analysisFocusWords = normalizeList(response?.analysis_focus_words || response?.analysisFocusWords);
  state.result.sourceAttentionTokens = normalizeList(explanation.source_attention_tokens);
  state.result.topWords = normalizeList(explanation.top_words);
  state.result.topNodes = normalizeList(explanation.top_nodes);
  state.result.projectionPoints = normalizeList(explanation.projection_points);
  state.result.propagationGraph = normalizePropagationGraph(explanation.propagation_graph);
  state.result.manualReview = manualReview;
  updateWindowState(explanation);
  return manualReview;
}

function loadHistoricalDetection(detail) {
  const payload = detail?.payload || {};
  applyPayload(payload);
  clearImportedExampleContext();

  state.recordContext = {
    source: "history",
    taskId: detail?.task_id || detail?.taskId || null,
    taskNo: detail?.task_no || detail?.taskNo || "",
    taskStatus: detail?.task_status || detail?.taskStatus || "",
    taskStatusDisplay: cleanDisplayText(detail?.task_status_display || detail?.taskStatusDisplay || detail?.task_status || detail?.taskStatus || ""),
    requestMode: detail?.request_mode || detail?.requestMode || "",
    requestModeDisplay: cleanDisplayText(detail?.request_mode_display || detail?.requestModeDisplay || detail?.request_mode || detail?.requestMode || ""),
    submitterUserId: detail?.submitter_user_id || detail?.submitterUserId || null,
    submitterName: detail?.submitter_name || detail?.submitterName || "",
    reviewStatus: detail?.review_status || detail?.reviewStatus || "",
    reviewStatusDisplay: cleanDisplayText(detail?.review_status_display || detail?.reviewStatusDisplay || detail?.review_status || detail?.reviewStatus || ""),
    reviewFinalLabel: detail?.review_final_label || detail?.reviewFinalLabel || "",
    reviewFinalLabelDisplay: cleanDisplayText(detail?.review_final_label_display || detail?.reviewFinalLabelDisplay || detail?.review_final_label || detail?.reviewFinalLabel || ""),
    reviewFinalComment: cleanDisplayText(detail?.review_final_comment || detail?.reviewFinalComment || ""),
    createdAt: detail?.created_at || detail?.createdAt || "",
    finishedAt: detail?.finished_at || detail?.finishedAt || ""
  };

  if (detail?.result) {
    const manualReview = applyPredictionResponse(detail.result, payload);
    setMessage(
      state.recordContext.reviewStatus === "FINISHED" && state.recordContext.reviewFinalLabel
        ? "已加载历史记录，当前展示的是人工复核后的最终判定"
        : (manualReview.needed ? "已加载历史记录，建议继续人工复核" : "已加载历史记录"),
      manualReview.needed ? "neutral" : "success"
    );
    return detail.result;
  }

  clearResult();
  setMessage("所选历史记录没有可恢复的结果数据", "neutral");
  return null;
}

async function refreshStatus() {
  state.status.gatewayValue = "检查中";
  state.status.gatewayDetail = "正在连接检测服务";
  state.status.modelValue = "检查中";
  state.status.modelDetail = "正在读取模型状态";

  try {
    const [health, version] = await Promise.all([getSystemHealth(), getSystemVersion()]);
    state.status.gatewayValue = "已连接";
    state.status.gatewayDetail = "检测服务可正常访问";
    state.status.modelValue = health.status === "ok" ? "已就绪" : (health.status || "已连接");
    state.status.modelDetail = `文本特征 ${health.source_length ?? "-"} 维，用户特征 ${health.user_length ?? "-"} 维`;
    state.status.artifactName = shortArtifactName(health.artifact_path || version.artifact_path);
    state.status.artifactDetail = health.artifact_path || version.artifact_path || "服务暂未返回模型信息";
    state.status.windowStatus = `重点 ${state.topK || 5} 条`;
    state.status.windowDetail = `当前会展示最关键的 ${state.topK || 5} 条解释线索`;
    setMessage("检测服务状态已刷新", "success");
  } catch (error) {
    state.status.gatewayValue = "未连接";
    state.status.gatewayDetail = error.message;
    state.status.modelValue = "未知";
    state.status.modelDetail = "暂时无法确认模型状态";
    state.status.artifactName = "不可用";
    state.status.artifactDetail = "请先启动后端服务";
    setMessage(`状态刷新失败：${error.message}`, "error");
  }
}

async function submitPrediction(mode) {
  const validationErrors = validateCurrentInput({ allowDatasetArtifacts: isImportedDatasetExample() });
  setValidationErrors(validationErrors);

  if (validationErrors.length) {
    setMessage("有几项内容需要先调整，按提示修正后就可以提交", "error");
    throw new Error(validationErrors[0]);
  }

  const payload = buildPayload();
  state.isSubmitting = true;
  setMessage(
    mode === "explain" ? "正在生成检测结论与传播分析" : "正在生成检测结论",
    "neutral"
  );

  try {
    const response = mode === "explain" ? await postExplanation(payload) : await postPrediction(payload);
    clearRecordContext();
    const manualReview = applyPredictionResponse(response, payload);
    setMessage(
      manualReview.needed
        ? "检测完成，建议人工复核"
        : (mode === "explain" ? "分析完成，已生成传播解释" : "检测完成"),
      manualReview.needed ? "neutral" : "success"
    );
    return response;
  } catch (error) {
    clearRecordContext();
    clearResult();
    setMessage(`检测失败：${error.message}`, "error");
    throw error;
  } finally {
    state.isSubmitting = false;
  }
}

function setModelLanguage(language) {
  const nextLanguage = String(language || "en").trim().toLowerCase() === "zh" ? "zh" : "en";
  if (state.modelLanguage === nextLanguage) {
    return;
  }
  state.modelLanguage = nextLanguage;
  state.datasetExamplesLoaded = false;
  state.datasetExamples = EMPTY_RAW_LIST;
  state.selectedDatasetExampleIndex = "";
  clearImportedExampleContext();
}

export function useConsoleStore() {
  return {
    state,
    selectedDatasetExample,
    sourceTextLength,
    propagationCount,
    resultAvailable,
    analysisAvailable,
    eventReady,
    initialize,
    loadSample,
    resetForm,
    addPropagationPost,
    removePropagationPost,
    fetchTestExamples,
    importTestExample,
    refreshStatus,
    submitPrediction,
    loadHistoricalDetection,
    setModelLanguage,
    setMessage
  };
}
