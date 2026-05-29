package com.fakenews.system.error;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ModelGatewayException.class)
    public ResponseEntity<ApiErrorResponse> handleModelGatewayException(
            ModelGatewayException ex,
            HttpServletRequest request
    ) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode());
        HttpStatus resolvedStatus = status != null && status.is4xxClientError() ? status : HttpStatus.BAD_GATEWAY;
        return ResponseEntity.status(resolvedStatus)
                .body(new ApiErrorResponse(
                        Instant.now(),
                        resolvedStatus.value(),
                        resolvedStatus.getReasonPhrase(),
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getResponseBody()
                ));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationException(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        String message = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(this::formatFieldError)
                .collect(Collectors.joining("; "));
        return buildError(HttpStatus.BAD_REQUEST, message, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableJson(
            HttpMessageNotReadableException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.BAD_REQUEST, "Request body is missing or malformed JSON.", request);
    }

    @ExceptionHandler(ApiStatusException.class)
    public ResponseEntity<ApiErrorResponse> handleApiStatusException(
            ApiStatusException ex,
            HttpServletRequest request
    ) {
        return buildError(ex.getStatus(), ex.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(
            IllegalArgumentException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpectedException(
            Exception ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), request);
    }

    private ResponseEntity<ApiErrorResponse> buildError(HttpStatus status, String message, HttpServletRequest request) {
        return ResponseEntity.status(status)
                .body(new ApiErrorResponse(
                        Instant.now(),
                        status.value(),
                        status.getReasonPhrase(),
                        message,
                        request.getRequestURI(),
                        null
                ));
    }

    private String formatFieldError(FieldError fieldError) {
        String defaultMessage = fieldError.getDefaultMessage();
        if (defaultMessage == null || defaultMessage.isBlank()) {
            defaultMessage = "is invalid";
        }
        return fieldDisplayName(fieldError.getField()) + "：" + defaultMessage;
    }

    private String fieldDisplayName(String field) {
        return switch (field) {
            case "username" -> "账号";
            case "password" -> "密码";
            case "confirmPassword" -> "确认密码";
            case "captchaKey" -> "验证码";
            case "captchaCode" -> "验证码";
            case "eventId" -> "事件名称或编号";
            case "modelLanguage" -> "模型语言";
            case "topK" -> "重点展示数量";
            default -> field;
        };
    }
}
