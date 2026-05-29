package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record CurrentUserResponse(
        Long id,
        String username,
        @JsonProperty("real_name")
        String realName,
        @JsonProperty("display_name")
        String displayName,
        List<String> roles,
        @JsonProperty("primary_role")
        String primaryRole
) {
}
