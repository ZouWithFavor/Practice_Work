package com.fakenews.system.service;

import com.fakenews.system.dto.BatchPredictionRequest;
import com.fakenews.system.dto.PredictionRequest;
import com.fakenews.system.dto.PredictionResponse;
import com.fakenews.system.entity.EventPostEntity;

import java.util.List;
import java.util.Map;

public interface PredictionPersistenceService {

    PredictionRequest normalizeRequest(PredictionRequest request);

    DetectionContext startTask(PredictionRequest request, String requestMode);

    DetectionContext startNormalizedTask(PredictionRequest request, String requestMode);

    List<DetectionContext> startBatchTasks(BatchPredictionRequest batchRequest);

    ReusableDetection findReusableDetection(PredictionRequest request, boolean explanationRequired);

    PersistedResult completeTaskSuccess(DetectionContext context, PredictionResponse response);

    PersistedResult enrichExistingResultWithExplanation(Long taskId, PredictionResponse response);

    void completeTaskFailure(Long taskId, String errorMessage);

    record DetectionContext(
            PredictionRequest request,
            Long eventId,
            String eventCode,
            Long taskId,
            String taskNo,
            Map<Integer, EventPostEntity> positionToPostMap
    ) {
    }

    record PersistedResult(
            Long resultId,
            boolean needManualReview,
            String manualReviewReason
    ) {
    }

    record ReusableDetection(
            Long taskId,
            String taskNo,
            Long eventId,
            Long resultId
    ) {
    }
}
