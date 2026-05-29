package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record DetectionHistoryDetailResponse(
        @JsonProperty("task_id")
        Long taskId,
        @JsonProperty("task_no")
        String taskNo,
        @JsonProperty("result_id")
        Long resultId,
        @JsonProperty("event_id")
        String eventId,
        @JsonProperty("submitter_user_id")
        Long submitterUserId,
        @JsonProperty("submitter_name")
        String submitterName,
        @JsonProperty("request_mode")
        String requestMode,
        @JsonProperty("request_mode_display")
        String requestModeDisplay,
        @JsonProperty("top_k")
        Integer topK,
        @JsonProperty("task_status")
        String taskStatus,
        @JsonProperty("task_status_display")
        String taskStatusDisplay,
        @JsonProperty("error_message")
        String errorMessage,
        @JsonProperty("review_status")
        String reviewStatus,
        @JsonProperty("review_status_display")
        String reviewStatusDisplay,
        @JsonProperty("review_final_label")
        String reviewFinalLabel,
        @JsonProperty("review_final_label_display")
        String reviewFinalLabelDisplay,
        @JsonProperty("review_final_comment")
        String reviewFinalComment,
        @JsonProperty("created_at")
        LocalDateTime createdAt,
        @JsonProperty("finished_at")
        LocalDateTime finishedAt,
        PredictionRequest payload,
        PredictionResponse result
) {
}
