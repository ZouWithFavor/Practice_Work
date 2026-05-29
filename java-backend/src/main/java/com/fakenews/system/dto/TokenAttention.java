package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TokenAttention(
        Integer rank,
        Integer position,
        String token,
        Double attention
) {
}
