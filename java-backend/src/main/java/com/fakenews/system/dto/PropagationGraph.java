package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PropagationGraph(
        List<PropagationGraphNode> nodes,
        List<PropagationGraphEdge> edges,
        @JsonProperty("max_path_length")
        Integer maxPathLength
) {
}
