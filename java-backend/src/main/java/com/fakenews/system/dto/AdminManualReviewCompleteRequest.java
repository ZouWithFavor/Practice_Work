package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminManualReviewCompleteRequest(
        @JsonProperty("final_label")
        @NotBlank
        String finalLabel,
        @JsonProperty("final_comment")
        @NotBlank
        @Size(max = 500)
        String finalComment
) {
}
