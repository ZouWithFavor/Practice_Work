package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

public record AdminSwitchModelRequest(
        @JsonProperty("model_version_id")
        @NotNull
        Long modelVersionId,
        @JsonProperty("switch_reason")
        String switchReason
) {
}
