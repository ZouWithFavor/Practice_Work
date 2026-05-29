package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record PredictionRequest(
        @JsonProperty("event_id")
        @Size(max = 64, message = "事件名称或编号最多 64 个字符")
        String eventId,
        @JsonProperty("model_language")
        @Size(max = 8, message = "模型语言编码最多 8 个字符")
        String modelLanguage,
        @JsonProperty("artifact_path")
        String artifactPath,
        @JsonProperty("source_post")
        @Valid
        PostRequest sourcePost,
        @JsonProperty("propagation_posts")
        @Valid
        List<PostRequest> propagationPosts,
        @Valid
        List<PostRequest> posts,
        @JsonProperty("top_k")
        @Positive(message = "重点展示数量至少为 1")
        @Max(value = 20, message = "重点展示数量最多为 20")
        Integer topK,
        @JsonProperty("reference_context")
        @Valid
        PredictionReferenceContext referenceContext
) {
    public PredictionRequest {
        propagationPosts = propagationPosts == null ? List.of() : List.copyOf(propagationPosts);
        posts = posts == null ? List.of() : List.copyOf(posts);
        topK = topK == null ? 8 : topK;
        modelLanguage = modelLanguage == null || modelLanguage.isBlank() ? "en" : modelLanguage.trim().toLowerCase();
        artifactPath = artifactPath == null || artifactPath.isBlank() ? null : artifactPath.trim();
    }
}
