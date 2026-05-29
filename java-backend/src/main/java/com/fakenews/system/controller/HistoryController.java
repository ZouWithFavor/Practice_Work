package com.fakenews.system.controller;

import com.fakenews.system.dto.DetectionHistoryDetailResponse;
import com.fakenews.system.dto.DetectionHistorySummaryResponse;
import com.fakenews.system.service.DetectionHistoryService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/history")
public class HistoryController {

    private final DetectionHistoryService detectionHistoryService;

    public HistoryController(DetectionHistoryService detectionHistoryService) {
        this.detectionHistoryService = detectionHistoryService;
    }

    @GetMapping(value = "/detections", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<DetectionHistorySummaryResponse> listDetections(
            @RequestParam(defaultValue = "mine") String scope,
            @RequestParam(required = false) String keyword,
            @RequestParam(name = "task_status", required = false) String taskStatus,
            @RequestParam(required = false) String label
    ) {
        return detectionHistoryService.listDetectionHistory(scope, keyword, taskStatus, label);
    }

    @GetMapping(value = "/detections/{taskId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public DetectionHistoryDetailResponse getDetectionDetail(@PathVariable Long taskId) {
        return detectionHistoryService.getDetectionHistoryDetail(taskId);
    }

    @DeleteMapping("/detections/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDetection(@PathVariable Long taskId) {
        detectionHistoryService.deleteDetectionHistory(taskId);
    }
}
