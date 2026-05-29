package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PredictionReferenceContext(
        String dataset,
        @JsonProperty("example_number")
        Integer exampleNumber,
        @JsonProperty("reference_label")
        String referenceLabel
) {
}
