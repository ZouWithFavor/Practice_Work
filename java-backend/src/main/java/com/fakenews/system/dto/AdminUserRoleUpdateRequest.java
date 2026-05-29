package com.fakenews.system.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record AdminUserRoleUpdateRequest(
        @NotNull
        List<String> roles
) {
}
