package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PropagationGraphEdge(
        @JsonProperty("source_position")
        Integer sourcePosition,
        @JsonProperty("target_position")
        Integer targetPosition
) {
}
