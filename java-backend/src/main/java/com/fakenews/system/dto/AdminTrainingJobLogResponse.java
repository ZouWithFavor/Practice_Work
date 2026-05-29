package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.List;

public record AdminTrainingJobLogResponse(
        Long id,
        @JsonProperty("job_no")
        String jobNo,
        @JsonProperty("job_name")
        String jobName,
        @JsonProperty("dataset_key")
        String datasetKey,
        @JsonProperty("dataset_name")
        String datasetName,
        @JsonProperty("language_code")
        String languageCode,
        String status,
        @JsonProperty("status_display")
        String statusDisplay,
        @JsonProperty("current_stage")
        String currentStage,
        @JsonProperty("stage_display")
        String stageDisplay,
        @JsonProperty("current_epoch")
        Integer currentEpoch,
        @JsonProperty("total_epochs")
        Integer totalEpochs,
        @JsonProperty("progress_percent")
        Double progressPercent,
        @JsonProperty("latest_line")
        String latestLine,
        @JsonProperty("checkpoint_path")
        String checkpointPath,
        @JsonProperty("artifact_path")
        String artifactPath,
        @JsonProperty("report_path")
        String reportPath,
        @JsonProperty("log_path")
        String logPath,
        @JsonProperty("started_at")
        LocalDateTime startedAt,
        @JsonProperty("ended_at")
        LocalDateTime endedAt,
        List<String> lines
) {
}
