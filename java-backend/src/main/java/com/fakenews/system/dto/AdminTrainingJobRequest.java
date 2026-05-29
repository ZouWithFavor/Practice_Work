package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record AdminTrainingJobRequest(
        @JsonProperty("job_name")
        @NotBlank
        String jobName,
        @JsonProperty("dataset_key")
        String datasetKey,
        @Min(1)
        Integer epochs,
        @JsonProperty("min_diffusion_size")
        @Min(1)
        Integer minDiffusionSize
) {
}
