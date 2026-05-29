package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ManualReviewApplyRequest(
        @JsonProperty("result_id")
        @NotNull
        Long resultId,
        @JsonProperty("apply_reason")
        @Size(max = 500)
        String applyReason
) {
}
