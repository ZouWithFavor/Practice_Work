package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record VersionResponse(
        String service,
        @JsonProperty("artifact_path")
        String artifactPath,
        @JsonProperty("model_language")
        String modelLanguage,
        @JsonProperty("dataset_name")
        String datasetName,
        Map<String, Object> config
) {
}
