package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record AdminModelVersionResponse(
        Long id,
        @JsonProperty("model_name")
        String modelName,
        @JsonProperty("version_code")
        String versionCode,
        @JsonProperty("algorithm_type")
        String algorithmType,
        @JsonProperty("language_code")
        String languageCode,
        @JsonProperty("dataset_name")
        String datasetName,
        @JsonProperty("artifact_path")
        String artifactPath,
        @JsonProperty("checkpoint_path")
        String checkpointPath,
        String status,
        @JsonProperty("status_display")
        String statusDisplay,
        @JsonProperty("is_current")
        Boolean isCurrent,
        Boolean switchable,
        @JsonProperty("created_by")
        Long createdBy,
        @JsonProperty("created_at")
        LocalDateTime createdAt,
        @JsonProperty("updated_at")
        LocalDateTime updatedAt
) {
}
