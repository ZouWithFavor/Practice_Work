package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record AuthCaptchaResponse(
        @JsonProperty("captcha_key")
        String captchaKey,
        @JsonProperty("image_data_url")
        String imageDataUrl,
        String scene,
        @JsonProperty("expire_at")
        LocalDateTime expireAt
) {
}
