package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record DatasetExampleDetailResponse(
        String dataset,
        int index,
        @JsonProperty("dataset_key")
        String datasetKey,
        @JsonProperty("model_language")
        String modelLanguage,
        @JsonProperty("event_id")
        String eventId,
        @JsonProperty("source_post_id")
        String sourcePostId,
        @JsonProperty("ground_truth_label")
        String groundTruthLabel,
        @JsonProperty("ground_truth_label_display")
        String groundTruthLabelDisplay,
        @JsonProperty("post_count")
        int postCount,
        @JsonProperty("propagation_count")
        int propagationCount,
        PredictionRequest payload
) {
}
