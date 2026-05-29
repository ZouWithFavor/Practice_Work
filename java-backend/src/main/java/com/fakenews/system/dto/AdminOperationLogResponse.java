package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record AdminOperationLogResponse(
        Long id,
        @JsonProperty("operator_user_id")
        Long operatorUserId,
        @JsonProperty("operator_name")
        String operatorName,
        @JsonProperty("role_code")
        String roleCode,
        @JsonProperty("role_display")
        String roleDisplay,
        @JsonProperty("module_name")
        String moduleName,
        @JsonProperty("operation_name")
        String operationName,
        @JsonProperty("biz_type")
        String bizType,
        @JsonProperty("biz_id")
        String bizId,
        @JsonProperty("request_method")
        String requestMethod,
        @JsonProperty("request_uri")
        String requestUri,
        @JsonProperty("result_status")
        String resultStatus,
        @JsonProperty("result_status_display")
        String resultStatusDisplay,
        @JsonProperty("error_message")
        String errorMessage,
        @JsonProperty("created_at")
        LocalDateTime createdAt
) {
}
