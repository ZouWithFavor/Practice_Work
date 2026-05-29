package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record ManualReviewRequestResponse(
        Long id,
        @JsonProperty("event_id")
        Long eventId,
        @JsonProperty("event_code")
        String eventCode,
        @JsonProperty("event_title")
        String eventTitle,
        @JsonProperty("source_summary")
        String sourceSummary,
        @JsonProperty("result_id")
        Long resultId,
        @JsonProperty("predicted_label")
        String predictedLabel,
        @JsonProperty("predicted_label_display")
        String predictedLabelDisplay,
        @JsonProperty("predicted_confidence")
        Double predictedConfidence,
        @JsonProperty("need_manual_review")
        Boolean needManualReview,
        @JsonProperty("system_review_reason")
        String systemReviewReason,
        @JsonProperty("applicant_user_id")
        Long applicantUserId,
        @JsonProperty("applicant_name")
        String applicantName,
        @JsonProperty("apply_reason")
        String applyReason,
        String status,
        @JsonProperty("status_display")
        String statusDisplay,
        @JsonProperty("assigned_admin_id")
        Long assignedAdminId,
        @JsonProperty("assigned_admin_name")
        String assignedAdminName,
        @JsonProperty("applied_at")
        LocalDateTime appliedAt,
        @JsonProperty("assigned_at")
        LocalDateTime assignedAt,
        @JsonProperty("finished_at")
        LocalDateTime finishedAt,
        @JsonProperty("final_label")
        String finalLabel,
        @JsonProperty("final_label_display")
        String finalLabelDisplay,
        @JsonProperty("final_comment")
        String finalComment
) {
}
