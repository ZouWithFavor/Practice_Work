package com.fakenews.system.controller;

import com.fakenews.system.dto.AuthCaptchaResponse;
import com.fakenews.system.dto.AuthSessionResponse;
import com.fakenews.system.dto.CurrentUserResponse;
import com.fakenews.system.dto.LoginRequest;
import com.fakenews.system.dto.RegisterRequest;
import com.fakenews.system.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping(value = "/captcha", produces = MediaType.APPLICATION_JSON_VALUE)
    public AuthCaptchaResponse captcha(
            @RequestParam(defaultValue = "LOGIN") String scene,
            HttpServletRequest request
    ) {
        return authService.createCaptcha(scene, request);
    }

    @PostMapping(value = "/register", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public AuthSessionResponse register(
            @Valid @RequestBody RegisterRequest requestBody,
            HttpServletRequest request
    ) {
        return authService.register(requestBody, request);
    }

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public AuthSessionResponse login(
            @Valid @RequestBody LoginRequest requestBody,
            HttpServletRequest request
    ) {
        return authService.login(requestBody, request);
    }

    @PostMapping(value = "/logout", produces = MediaType.APPLICATION_JSON_VALUE)
    public void logout() {
        authService.logoutCurrentSession();
    }

    @GetMapping(value = "/me", produces = MediaType.APPLICATION_JSON_VALUE)
    public CurrentUserResponse me() {
        return authService.currentUser();
    }
}
