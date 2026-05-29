package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record LoginRequest(
        String username,
        String password,
        @JsonProperty("captcha_key")
        String captchaKey,
        @JsonProperty("captcha_code")
        String captchaCode
) {
}
