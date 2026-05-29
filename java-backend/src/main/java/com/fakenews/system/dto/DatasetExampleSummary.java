package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record DatasetExampleSummary(
        int index,
        @JsonProperty("dataset_key")
        String datasetKey,
        @JsonProperty("model_language")
        String modelLanguage,
        @JsonProperty("event_id")
        String eventId,
        @JsonProperty("source_post_id")
        String sourcePostId,
        @JsonProperty("source_screen_name")
        String sourceScreenName,
        @JsonProperty("ground_truth_label")
        String groundTruthLabel,
        @JsonProperty("ground_truth_label_display")
        String groundTruthLabelDisplay,
        @JsonProperty("post_count")
        int postCount,
        @JsonProperty("propagation_count")
        int propagationCount,
        @JsonProperty("source_created_at")
        String sourceCreatedAt,
        @JsonProperty("source_text_preview")
        String sourceTextPreview
) {
}
