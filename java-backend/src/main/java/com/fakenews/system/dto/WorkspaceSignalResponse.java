package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record WorkspaceSignalResponse(
        String title,
        String detail,
        String tone
) {
}
