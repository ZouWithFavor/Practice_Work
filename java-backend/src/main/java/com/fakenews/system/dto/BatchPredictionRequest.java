package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record BatchPredictionRequest(
        @NotEmpty
        @Valid
        List<PredictionRequest> items,
        @JsonProperty("model_language")
        String modelLanguage,
        @JsonProperty("artifact_path")
        String artifactPath,
        @JsonProperty("top_k")
        @Positive(message = "重点展示数量至少为 1")
        @Max(value = 20, message = "重点展示数量最多为 20")
        Integer topK,
        @JsonProperty("include_explanation")
        Boolean includeExplanation
) {
    public BatchPredictionRequest {
        items = items == null ? List.of() : List.copyOf(items);
        modelLanguage = modelLanguage == null || modelLanguage.isBlank() ? null : modelLanguage.trim().toLowerCase();
        artifactPath = artifactPath == null || artifactPath.isBlank() ? null : artifactPath.trim();
        topK = topK == null ? 8 : topK;
        includeExplanation = includeExplanation == null ? false : includeExplanation;
    }
}
