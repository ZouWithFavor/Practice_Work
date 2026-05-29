package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BatchPredictionResponse(
        Integer count,
        List<PredictionResponse> results
) {
}
