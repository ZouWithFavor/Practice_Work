package com.fakenews.system.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fakenews.system.error.ApiErrorResponse;
import com.fakenews.system.error.ApiStatusException;
import com.fakenews.system.service.AuthService;
import com.fakenews.system.support.CurrentUserHolder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

@Component
public class AuthenticationInterceptor implements HandlerInterceptor {

    private static final List<String> PUBLIC_PATH_PREFIXES = List.of(
            "/api/auth/captcha",
            "/api/auth/login",
            "/api/auth/register",
            "/api/system/health",
            "/api/system/version",
            "/api/system/examples/test"
    );

    private final AuthService authService;
    private final ObjectMapper objectMapper;

    public AuthenticationInterceptor(AuthService authService, ObjectMapper objectMapper) {
        this.authService = authService;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = extractToken(request);
        boolean publicPath = isPublicPath(request.getRequestURI());

        if (!StringUtils.hasText(token)) {
            if (publicPath) {
                return true;
            }
            writeUnauthorized(response, request, "请先登录");
            return false;
        }

        try {
            CurrentUserHolder.set(authService.authenticate(token));
            return true;
        } catch (ApiStatusException ex) {
            if (publicPath) {
                CurrentUserHolder.clear();
                return true;
            }
            writeError(response, request, ex.getStatus(), ex.getMessage());
            return false;
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        CurrentUserHolder.clear();
    }

    private boolean isPublicPath(String uri) {
        return PUBLIC_PATH_PREFIXES.stream().anyMatch(uri::startsWith);
    }

    private String extractToken(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(authorization) && authorization.startsWith("Bearer ")) {
            return authorization.substring(7).trim();
        }

        String token = request.getHeader("X-Auth-Token");
        return StringUtils.hasText(token) ? token.trim() : null;
    }

    private void writeUnauthorized(HttpServletResponse response, HttpServletRequest request, String message) throws IOException {
        writeError(response, request, HttpStatus.UNAUTHORIZED, message);
    }

    private void writeError(HttpServletResponse response, HttpServletRequest request, HttpStatus status, String message) throws IOException {
        HttpStatus resolvedStatus = status == null ? HttpStatus.UNAUTHORIZED : status;
        response.setStatus(resolvedStatus.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), new ApiErrorResponse(
                Instant.now(),
                resolvedStatus.value(),
                resolvedStatus.getReasonPhrase(),
                message,
                request.getRequestURI(),
                null
        ));
    }
}
