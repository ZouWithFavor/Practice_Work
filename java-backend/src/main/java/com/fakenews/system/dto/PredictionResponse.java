package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PredictionResponse(
        @JsonProperty("event_id")
        String eventId,
        String label,
        @JsonProperty("label_id")
        Integer labelId,
        Double confidence,
        Map<String, Double> probabilities,
        @JsonProperty("artifact_path")
        String artifactPath,
        @JsonProperty("model_language")
        String modelLanguage,
        @JsonProperty("model_version_code")
        String modelVersionCode,
        @JsonProperty("result_id")
        Long resultId,
        @JsonProperty("need_manual_review")
        Boolean needManualReview,
        @JsonProperty("manual_review_reason")
        String manualReviewReason,
        @JsonProperty("label_display")
        String labelDisplay,
        @JsonProperty("probabilities_display")
        Map<String, Double> probabilitiesDisplay,
        @JsonProperty("result_tone")
        String resultTone,
        @JsonProperty("result_title")
        String resultTitle,
        @JsonProperty("result_summary")
        String resultSummary,
        @JsonProperty("result_advice_items")
        List<String> resultAdviceItems,
        @JsonProperty("manual_review")
        ManualReviewGuidanceResponse manualReview,
        @JsonProperty("workspace_signal")
        WorkspaceSignalResponse workspaceSignal,
        @JsonProperty("analysis_cards")
        List<AnalysisCardResponse> analysisCards,
        @JsonProperty("analysis_insights")
        List<String> analysisInsights,
        @JsonProperty("analysis_chart_summary")
        List<String> analysisChartSummary,
        @JsonProperty("analysis_focus_words")
        List<TokenAttention> analysisFocusWords,
        ExplanationResponse explanation
) {
}
