package com.fakenews.system.service;

import com.fakenews.system.dto.DetectionHistoryDetailResponse;
import com.fakenews.system.dto.DetectionHistorySummaryResponse;

import java.util.List;

public interface DetectionHistoryService {

    List<DetectionHistorySummaryResponse> listDetectionHistory(
            String scope,
            String keyword,
            String taskStatus,
            String label
    );

    DetectionHistoryDetailResponse getDetectionHistoryDetail(Long taskId);

    void deleteDetectionHistory(Long taskId);

    void cleanupDetectionHistory(Long taskId);
}
