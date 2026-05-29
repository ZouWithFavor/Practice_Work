package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record HealthResponse(
        String status,
        @JsonProperty("artifact_path")
        String artifactPath,
        @JsonProperty("source_length")
        Integer sourceLength,
        @JsonProperty("user_length")
        Integer userLength,
        @JsonProperty("text_encoder_type")
        String textEncoderType,
        @JsonProperty("graph_mode")
        String graphMode
) {
}
