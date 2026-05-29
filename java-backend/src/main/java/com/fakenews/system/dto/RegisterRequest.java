package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "请填写账号")
        @Size(min = 4, max = 50, message = "账号长度需为 4 到 50 位")
        String username,
        @NotBlank(message = "请填写密码")
        @Size(min = 6, max = 64, message = "密码长度需为 6 到 64 位")
        String password,
        @JsonProperty("confirm_password")
        @NotBlank(message = "请再次输入密码")
        @Size(min = 6, max = 64, message = "确认密码长度需为 6 到 64 位")
        String confirmPassword,
        @JsonProperty("real_name")
        @Size(max = 100, message = "姓名最多 100 个字符")
        String realName,
        @JsonProperty("captcha_key")
        @NotBlank(message = "请先获取验证码")
        String captchaKey,
        @JsonProperty("captcha_code")
        @NotBlank(message = "请填写验证码")
        @Size(min = 4, max = 6, message = "验证码长度需为 4 到 6 位")
        String captchaCode
) {
}
