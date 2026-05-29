package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.List;

public record AdminUserSummaryResponse(
        Long id,
        String username,
        @JsonProperty("real_name")
        String realName,
        Integer status,
        @JsonProperty("status_display")
        String statusDisplay,
        List<String> roles,
        @JsonProperty("role_display_names")
        List<String> roleDisplayNames,
        @JsonProperty("has_admin_role")
        Boolean hasAdminRole,
        @JsonProperty("primary_role")
        String primaryRole,
        @JsonProperty("primary_role_display")
        String primaryRoleDisplay,
        @JsonProperty("last_login_ip")
        String lastLoginIp,
        @JsonProperty("last_login_at")
        LocalDateTime lastLoginAt,
        @JsonProperty("created_at")
        LocalDateTime createdAt
) {
}
