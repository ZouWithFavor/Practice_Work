package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record AdminTrainingJobResponse(
        Long id,
        @JsonProperty("job_no")
        String jobNo,
        @JsonProperty("job_name")
        String jobName,
        @JsonProperty("model_version_id")
        Long modelVersionId,
        @JsonProperty("dataset_key")
        String datasetKey,
        @JsonProperty("dataset_name")
        String datasetName,
        @JsonProperty("dataset_version")
        String datasetVersion,
        @JsonProperty("language_code")
        String languageCode,
        String status,
        @JsonProperty("status_display")
        String statusDisplay,
        @JsonProperty("started_at")
        LocalDateTime startedAt,
        @JsonProperty("ended_at")
        LocalDateTime endedAt,
        @JsonProperty("checkpoint_path")
        String checkpointPath,
        @JsonProperty("artifact_path")
        String artifactPath,
        @JsonProperty("log_path")
        String logPath,
        @JsonProperty("created_at")
        LocalDateTime createdAt
) {
}
