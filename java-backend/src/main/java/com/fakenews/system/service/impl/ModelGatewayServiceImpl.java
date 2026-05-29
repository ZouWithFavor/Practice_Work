package com.fakenews.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fakenews.system.dto.BatchPredictionRequest;
import com.fakenews.system.dto.BatchPredictionResponse;
import com.fakenews.system.dto.DatasetExampleDetailResponse;
import com.fakenews.system.dto.DatasetExampleListResponse;
import com.fakenews.system.dto.DatasetExampleSummary;
import com.fakenews.system.dto.HealthResponse;
import com.fakenews.system.dto.PredictionRequest;
import com.fakenews.system.dto.PredictionResponse;
import com.fakenews.system.dto.VersionResponse;
import com.fakenews.system.entity.ModelVersionEntity;
import com.fakenews.system.error.ModelGatewayException;
import com.fakenews.system.mapper.ModelVersionMapper;
import com.fakenews.system.service.DetectionHistoryService;
import com.fakenews.system.service.ModelGatewayService;
import com.fakenews.system.service.OperationLogService;
import com.fakenews.system.service.PredictionPersistenceService;
import com.fakenews.system.support.MapperQuerySupport;
import com.fakenews.system.support.PresentationTextSupport;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ModelGatewayServiceImpl implements ModelGatewayService {

    private final RestClient restClient;
    private final PredictionPersistenceService predictionPersistenceService;
    private final DetectionHistoryService detectionHistoryService;
    private final OperationLogService operationLogService;
    private final ModelVersionMapper modelVersionMapper;

    public ModelGatewayServiceImpl(
            RestClient modelRestClient,
            PredictionPersistenceService predictionPersistenceService,
            DetectionHistoryService detectionHistoryService,
            OperationLogService operationLogService,
            ModelVersionMapper modelVersionMapper
    ) {
        this.restClient = modelRestClient;
        this.predictionPersistenceService = predictionPersistenceService;
        this.detectionHistoryService = detectionHistoryService;
        this.operationLogService = operationLogService;
        this.modelVersionMapper = modelVersionMapper;
    }

    public HealthResponse health() {
        try {
            HealthResponse response = get("/api/model/health", HealthResponse.class);
            operationLogService.logSuccess("HEALTH", "SYSTEM", "health", Map.of("modelPath", "/api/model/health"));
            return response;
        } catch (RuntimeException ex) {
            operationLogService.logFailure("HEALTH", "SYSTEM", "health", Map.of("modelPath", "/api/model/health"), ex);
            throw ex;
        }
    }

    public VersionResponse version() {
        try {
            VersionResponse response = get("/api/model/version", VersionResponse.class);
            operationLogService.logSuccess("VERSION", "SYSTEM", "version", Map.of("modelPath", "/api/model/version"));
            return response;
        } catch (RuntimeException ex) {
            operationLogService.logFailure("VERSION", "SYSTEM", "version", Map.of("modelPath", "/api/model/version"), ex);
            throw ex;
        }
    }

    public DatasetExampleListResponse listTestExamples(String language) {
        String resolvedLanguage = normalizeLanguage(language);
        try {
            DatasetExampleListResponse response = enrichDatasetExampleList(
                    get("/api/model/examples/test?language=" + resolvedLanguage, DatasetExampleListResponse.class)
            );
            operationLogService.logSuccess("LIST_TEST_EXAMPLES", "DATASET_EXAMPLE", "test", Map.of("dataset", "test", "language", resolvedLanguage));
            return response;
        } catch (RuntimeException ex) {
            operationLogService.logFailure("LIST_TEST_EXAMPLES", "DATASET_EXAMPLE", "test", Map.of("dataset", "test", "language", resolvedLanguage), ex);
            throw ex;
        }
    }

    public DatasetExampleDetailResponse getTestExample(int index, String language) {
        String resolvedLanguage = normalizeLanguage(language);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dataset", "test");
        payload.put("language", resolvedLanguage);
        payload.put("index", index);
        try {
            DatasetExampleDetailResponse response = enrichDatasetExampleDetail(
                    get("/api/model/examples/test/" + index + "?language=" + resolvedLanguage, DatasetExampleDetailResponse.class)
            );
            operationLogService.logSuccess("GET_TEST_EXAMPLE", "DATASET_EXAMPLE", String.valueOf(index), payload);
            return response;
        } catch (RuntimeException ex) {
            operationLogService.logFailure("GET_TEST_EXAMPLE", "DATASET_EXAMPLE", String.valueOf(index), payload, ex);
            throw ex;
        }
    }

    public PredictionResponse predict(PredictionRequest requestBody) {
        return executeSinglePrediction(requestBody, "PREDICT", "/api/model/predict");
    }

    public PredictionResponse explain(PredictionRequest requestBody) {
        return executeSinglePrediction(requestBody, "EXPLAIN", "/api/model/explain");
    }

    public BatchPredictionResponse predictBatch(BatchPredictionRequest requestBody) {
        List<PredictionPersistenceService.DetectionContext> contexts = predictionPersistenceService.startBatchTasks(requestBody);
        List<PredictionRequest> normalizedItems = contexts.stream()
                .map(PredictionPersistenceService.DetectionContext::request)
                .toList();
        Map<String, Object> payload = new LinkedHashMap<>();

        try {
            String batchLanguage = requireSingleLanguage(normalizedItems, requestBody.modelLanguage());
            ModelVersionEntity modelVersion = requireCurrentModel(batchLanguage);
            List<PredictionRequest> modelRequestItems = normalizedItems.stream()
                    .map(item -> requestForModelService(item, modelVersion))
                    .toList();
            BatchPredictionRequest normalizedRequest = new BatchPredictionRequest(
                    modelRequestItems,
                    batchLanguage,
                    modelVersion.getArtifactPath(),
                    requestBody.topK(),
                    requestBody.includeExplanation()
            );
            payload.put("batchSize", normalizedItems.size());
            payload.put("topK", requestBody.topK());
            payload.put("includeExplanation", requestBody.includeExplanation());
            payload.put("modelLanguage", batchLanguage);
            payload.put("modelVersion", modelVersion.getVersionCode());

            BatchPredictionResponse response = post("/api/model/predict/batch", normalizedRequest, BatchPredictionResponse.class);
            if (response.results() == null || response.results().size() != contexts.size()) {
                throw new IllegalStateException("Batch prediction response count does not match request count.");
            }

            List<PredictionResponse> normalizedResults = new ArrayList<>();
            for (int index = 0; index < contexts.size(); index++) {
                PredictionPersistenceService.DetectionContext context = contexts.get(index);
                PredictionResponse rawResponse = response.results().get(index);
                PredictionPersistenceService.PersistedResult persistedResult = predictionPersistenceService.completeTaskSuccess(
                        context,
                        normalizeResponseEventId(context.eventCode(), context.request(), rawResponse, null, modelVersion)
                );
                normalizedResults.add(
                        normalizeResponseEventId(context.eventCode(), context.request(), rawResponse, persistedResult, modelVersion)
                );
            }

            BatchPredictionResponse normalizedBatchResponse = new BatchPredictionResponse(normalizedResults.size(), normalizedResults);
            String bizId = contexts.isEmpty() ? "unknown" : contexts.get(0).taskNo();
            operationLogService.logSuccess("PREDICT_BATCH", "DETECT_TASK_BATCH", bizId, payload);
            return normalizedBatchResponse;
        } catch (RuntimeException ex) {
            for (PredictionPersistenceService.DetectionContext context : contexts) {
                predictionPersistenceService.completeTaskFailure(context.taskId(), ex.getMessage());
            }
            String bizId = contexts.isEmpty() ? "unknown" : contexts.get(0).taskNo();
            operationLogService.logFailure("PREDICT_BATCH", "DETECT_TASK_BATCH", bizId, payload, ex);
            throw ex;
        }
    }

    private PredictionResponse executeSinglePrediction(PredictionRequest requestBody, String requestMode, String modelPath) {
        PredictionRequest normalizedRequest = predictionPersistenceService.normalizeRequest(requestBody);
        ModelVersionEntity modelVersion = requireCurrentModel(normalizedRequest.modelLanguage());
        boolean explanationRequired = "EXPLAIN".equalsIgnoreCase(requestMode);
        PredictionPersistenceService.ReusableDetection cachedDetection =
                predictionPersistenceService.findReusableDetection(normalizedRequest, explanationRequired);
        if (cachedDetection != null) {
            Map<String, Object> cachePayload = buildPayload(cachedDetection.taskNo(), normalizedRequest.eventId(), normalizedRequest.topK(), requestMode, normalizedRequest.modelLanguage(), modelVersion.getVersionCode());
            PredictionResponse cachedResponse = loadStoredPredictionResponse(cachedDetection.taskId());
            operationLogService.logSuccess(requestMode + "_CACHE_HIT", "DETECT_TASK", cachedDetection.taskNo(), cachePayload);
            return cachedResponse;
        }

        if (explanationRequired) {
            PredictionPersistenceService.ReusableDetection baseDetection =
                    predictionPersistenceService.findReusableDetection(normalizedRequest, false);
            if (baseDetection != null) {
                Map<String, Object> enrichPayload = buildPayload(baseDetection.taskNo(), normalizedRequest.eventId(), normalizedRequest.topK(), requestMode, normalizedRequest.modelLanguage(), modelVersion.getVersionCode());
                enrichPayload.put("reuseMode", "ATTACH_EXPLANATION");
                try {
                    PredictionResponse response = post(modelPath, requestForModelService(normalizedRequest, modelVersion), PredictionResponse.class);
                    PredictionPersistenceService.PersistedResult persistedResult =
                            predictionPersistenceService.enrichExistingResultWithExplanation(baseDetection.taskId(), response);
                    PredictionResponse normalizedResponse = normalizeResponseEventId(
                            normalizedRequest.eventId(),
                            normalizedRequest,
                            response,
                            persistedResult,
                            modelVersion
                    );
                    operationLogService.logSuccess(requestMode + "_REUSE", "DETECT_TASK", baseDetection.taskNo(), enrichPayload);
                    return normalizedResponse;
                } catch (RuntimeException ex) {
                    operationLogService.logFailure(requestMode + "_REUSE", "DETECT_TASK", baseDetection.taskNo(), enrichPayload, ex);
                    throw ex;
                }
            }
        }

        PredictionPersistenceService.DetectionContext context =
                predictionPersistenceService.startNormalizedTask(normalizedRequest, requestMode);
        Map<String, Object> payload = buildPayload(
                context.taskNo(),
                context.eventCode(),
                context.request().topK(),
                requestMode,
                normalizedRequest.modelLanguage(),
                modelVersion.getVersionCode()
        );

        try {
            PredictionResponse response = post(modelPath, requestForModelService(context.request(), modelVersion), PredictionResponse.class);
            PredictionPersistenceService.PersistedResult persistedResult = predictionPersistenceService.completeTaskSuccess(
                    context,
                    normalizeResponseEventId(context.eventCode(), context.request(), response, null, modelVersion)
            );
            PredictionResponse normalizedResponse = normalizeResponseEventId(
                    context.eventCode(),
                    context.request(),
                    response,
                    persistedResult,
                    modelVersion
            );
            operationLogService.logSuccess(requestMode, "DETECT_TASK", context.taskNo(), payload);
            return normalizedResponse;
        } catch (RuntimeException ex) {
            predictionPersistenceService.completeTaskFailure(context.taskId(), ex.getMessage());
            operationLogService.logFailure(requestMode, "DETECT_TASK", context.taskNo(), payload, ex);
            throw ex;
        }
    }

    private Map<String, Object> buildPayload(
            String taskNo,
            String eventCode,
            Integer topK,
            String requestMode,
            String modelLanguage,
            String modelVersionCode
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskNo", taskNo);
        payload.put("eventCode", eventCode);
        payload.put("topK", topK);
        payload.put("requestMode", requestMode);
        payload.put("modelLanguage", modelLanguage);
        payload.put("modelVersionCode", modelVersionCode);
        return payload;
    }

    private PredictionResponse loadStoredPredictionResponse(Long taskId) {
        PredictionResponse stored = detectionHistoryService.getDetectionHistoryDetail(taskId).result();
        if (stored == null) {
            throw new IllegalStateException("Cached detection record has no persisted result.");
        }
        return stored;
    }

    private PredictionResponse normalizeResponseEventId(
            String eventCode,
            PredictionRequest requestBody,
            PredictionResponse response,
            PredictionPersistenceService.PersistedResult persistedResult,
            ModelVersionEntity modelVersion
    ) {
        Boolean effectiveNeedManualReview = persistedResult == null
                ? response.needManualReview()
                : Boolean.valueOf(persistedResult.needManualReview());
        String effectiveManualReviewReason = persistedResult == null ? response.manualReviewReason() : persistedResult.manualReviewReason();
        var manualReview = PresentationTextSupport.buildManualReviewGuidance(
                response.label(),
                response.confidence(),
                effectiveNeedManualReview,
                effectiveManualReviewReason,
                requestBody == null ? null : requestBody.referenceContext()
        );
        var explanation = response.explanation();
        return new PredictionResponse(
                eventCode,
                response.label(),
                response.labelId(),
                response.confidence(),
                response.probabilities(),
                response.artifactPath(),
                firstNonBlank(response.modelLanguage(), requestBody == null ? null : requestBody.modelLanguage(), modelVersion == null ? null : modelVersion.getLanguageCode()),
                firstNonBlank(response.modelVersionCode(), modelVersion == null ? null : modelVersion.getVersionCode()),
                persistedResult == null ? null : persistedResult.resultId(),
                effectiveNeedManualReview,
                effectiveManualReviewReason,
                PresentationTextSupport.labelDisplay(response.label()),
                PresentationTextSupport.probabilitiesDisplay(response.probabilities()),
                PresentationTextSupport.resultTone(response.label()),
                PresentationTextSupport.resultTitle(response.label()),
                PresentationTextSupport.resultSummary(response.label(), response.confidence()),
                PresentationTextSupport.resultAdviceItems(response.label()),
                manualReview,
                PresentationTextSupport.workspaceSignal(response.label(), response.confidence(), manualReview),
                PresentationTextSupport.analysisCards(
                        response.label(),
                        response.confidence(),
                        effectiveNeedManualReview,
                        false,
                        explanation
                ),
                PresentationTextSupport.analysisInsights(explanation),
                PresentationTextSupport.analysisChartSummary(explanation),
                PresentationTextSupport.analysisFocusWords(explanation, 10),
                explanation
        );
    }

    private PredictionRequest requestForModelService(PredictionRequest request, ModelVersionEntity modelVersion) {
        if (request == null) {
            return null;
        }
        return new PredictionRequest(
                request.eventId(),
                normalizeLanguage(request.modelLanguage()),
                modelVersion == null ? request.artifactPath() : modelVersion.getArtifactPath(),
                request.sourcePost(),
                request.propagationPosts(),
                request.posts(),
                request.topK(),
                null
        );
    }

    private DatasetExampleListResponse enrichDatasetExampleList(DatasetExampleListResponse response) {
        if (response == null) {
            return null;
        }
        List<DatasetExampleSummary> items = response.items().stream()
                .map(this::enrichDatasetExampleSummary)
                .toList();
        return new DatasetExampleListResponse(response.dataset(), response.language(), response.count(), items);
    }

    private DatasetExampleSummary enrichDatasetExampleSummary(DatasetExampleSummary item) {
        if (item == null) {
            return null;
        }
        return new DatasetExampleSummary(
                item.index(),
                item.datasetKey(),
                item.modelLanguage(),
                item.eventId(),
                item.sourcePostId(),
                item.sourceScreenName(),
                item.groundTruthLabel(),
                PresentationTextSupport.labelDisplay(item.groundTruthLabel()),
                item.postCount(),
                item.propagationCount(),
                item.sourceCreatedAt(),
                item.sourceTextPreview()
        );
    }

    private DatasetExampleDetailResponse enrichDatasetExampleDetail(DatasetExampleDetailResponse response) {
        if (response == null) {
            return null;
        }
        return new DatasetExampleDetailResponse(
                response.dataset(),
                response.index(),
                response.datasetKey(),
                response.modelLanguage(),
                response.eventId(),
                response.sourcePostId(),
                response.groundTruthLabel(),
                PresentationTextSupport.labelDisplay(response.groundTruthLabel()),
                response.postCount(),
                response.propagationCount(),
                response.payload()
        );
    }

    private String requireSingleLanguage(List<PredictionRequest> items, String fallbackLanguage) {
        String resolvedLanguage = normalizeLanguage(fallbackLanguage);
        for (PredictionRequest item : items) {
            String itemLanguage = normalizeLanguage(item == null ? null : item.modelLanguage());
            if (resolvedLanguage == null) {
                resolvedLanguage = itemLanguage;
                continue;
            }
            if (itemLanguage != null && !resolvedLanguage.equals(itemLanguage)) {
                throw new IllegalArgumentException("Batch prediction does not support mixed model languages.");
            }
        }
        return normalizeLanguage(resolvedLanguage);
    }

    private ModelVersionEntity requireCurrentModel(String language) {
        String normalizedLanguage = normalizeLanguage(language);
        ModelVersionEntity model = MapperQuerySupport.selectFirst(
                modelVersionMapper,
                new QueryWrapper<ModelVersionEntity>()
                        .eq("language_code", normalizedLanguage)
                        .eq("is_current", true)
                        .orderByDesc("updated_at")
        );
        if (model != null) {
            return model;
        }
        model = MapperQuerySupport.selectFirst(
                modelVersionMapper,
                new QueryWrapper<ModelVersionEntity>()
                        .eq("language_code", normalizedLanguage)
                        .eq("status", "AVAILABLE")
                        .orderByDesc("updated_at")
        );
        if (model == null) {
            throw new IllegalStateException("No available model found for language: " + normalizedLanguage);
        }
        return model;
    }

    private String normalizeLanguage(String language) {
        if (!StringUtils.hasText(language)) {
            return "en";
        }
        return language.trim().toLowerCase();
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private <T> T get(String path, Class<T> responseType) {
        try {
            return restClient.get()
                    .uri(path)
                    .retrieve()
                    .body(responseType);
        } catch (RestClientResponseException ex) {
            throw ModelGatewayException.fromModelService(ex);
        } catch (ResourceAccessException ex) {
            throw ModelGatewayException.timeout(ex);
        }
    }

    private <T> T post(String path, Object requestBody, Class<T> responseType) {
        try {
            return restClient.post()
                    .uri(path)
                    .body(requestBody)
                    .retrieve()
                    .body(responseType);
        } catch (RestClientResponseException ex) {
            throw ModelGatewayException.fromModelService(ex);
        } catch (ResourceAccessException ex) {
            throw ModelGatewayException.timeout(ex);
        }
    }
}
