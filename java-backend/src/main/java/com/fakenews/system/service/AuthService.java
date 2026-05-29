package com.fakenews.system.service;

import com.fakenews.system.dto.AuthCaptchaResponse;
import com.fakenews.system.dto.AuthSessionResponse;
import com.fakenews.system.dto.CurrentUserResponse;
import com.fakenews.system.dto.LoginRequest;
import com.fakenews.system.dto.RegisterRequest;
import com.fakenews.system.support.CurrentUserHolder;
import jakarta.servlet.http.HttpServletRequest;

public interface AuthService {

    AuthCaptchaResponse createCaptcha(String scene, HttpServletRequest request);

    AuthSessionResponse register(RegisterRequest requestBody, HttpServletRequest request);

    AuthSessionResponse login(LoginRequest requestBody, HttpServletRequest request);

    CurrentUserResponse currentUser();

    void logoutCurrentSession();

    CurrentUserHolder.CurrentUser authenticate(String token);
}
