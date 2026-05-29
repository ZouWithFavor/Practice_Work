package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record AuthSessionResponse(
        String token,
        @JsonProperty("expire_at")
        LocalDateTime expireAt,
        CurrentUserResponse user
) {
}
