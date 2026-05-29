package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ExplanationResponse(
        @JsonProperty("source_text")
        String sourceText,
        @JsonProperty("source_attention_tokens")
        List<TokenAttention> sourceAttentionTokens,
        @JsonProperty("top_words")
        List<TokenAttention> topWords,
        @JsonProperty("top_nodes")
        List<NodeAttention> topNodes,
        @JsonProperty("projection_points")
        List<ProjectionPoint> projectionPoints,
        @JsonProperty("propagation_graph")
        PropagationGraph propagationGraph,
        @JsonProperty("total_nodes")
        Integer totalNodes,
        @JsonProperty("top_k")
        Integer topK
) {
}
