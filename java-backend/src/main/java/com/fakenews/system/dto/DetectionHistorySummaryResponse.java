package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record DetectionHistorySummaryResponse(
        @JsonProperty("task_id")
        Long taskId,
        @JsonProperty("task_no")
        String taskNo,
        @JsonProperty("result_id")
        Long resultId,
        @JsonProperty("event_id")
        String eventId,
        @JsonProperty("event_title")
        String eventTitle,
        @JsonProperty("source_summary")
        String sourceSummary,
        @JsonProperty("submitter_user_id")
        Long submitterUserId,
        @JsonProperty("submitter_name")
        String submitterName,
        @JsonProperty("request_mode")
        String requestMode,
        @JsonProperty("top_k")
        Integer topK,
        @JsonProperty("task_status")
        String taskStatus,
        @JsonProperty("task_status_display")
        String taskStatusDisplay,
        String label,
        @JsonProperty("label_display")
        String labelDisplay,
        Double confidence,
        @JsonProperty("need_manual_review")
        Boolean needManualReview,
        @JsonProperty("manual_review_reason")
        String manualReviewReason,
        @JsonProperty("review_status")
        String reviewStatus,
        @JsonProperty("review_status_display")
        String reviewStatusDisplay,
        @JsonProperty("review_final_label")
        String reviewFinalLabel,
        @JsonProperty("review_final_label_display")
        String reviewFinalLabelDisplay,
        @JsonProperty("request_mode_display")
        String requestModeDisplay,
        @JsonProperty("error_message")
        String errorMessage,
        @JsonProperty("created_at")
        LocalDateTime createdAt,
        @JsonProperty("finished_at")
        LocalDateTime finishedAt
) {
}
