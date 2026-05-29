package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AnalysisCardResponse(
        String title,
        String value,
        String detail
) {
}
