package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ManualReviewGuidanceResponse(
        Boolean needed,
        String title,
        String reason,
        Double confidence,
        @JsonProperty("reference_label")
        String referenceLabel,
        @JsonProperty("reference_label_display")
        String referenceLabelDisplay,
        @JsonProperty("reference_example_number")
        Integer referenceExampleNumber
) {
}
