package com.fakenews.system.error;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientResponseException;

public class ModelGatewayException extends RuntimeException {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final int statusCode;
    private final String responseBody;

    public ModelGatewayException(int statusCode, String message, String responseBody, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.responseBody = responseBody;
    }

    public static ModelGatewayException fromModelService(RestClientResponseException ex) {
        String responseBody = ex.getResponseBodyAsString();
        String message = extractDetail(responseBody);
        if (message == null || message.isBlank()) {
            message = ex.getStatusText();
        }
        if (message == null || message.isBlank()) {
            HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
            message = status != null ? status.getReasonPhrase() : "Model service request failed";
        }
        return new ModelGatewayException(ex.getStatusCode().value(), message, responseBody, ex);
    }

    public static ModelGatewayException timeout(Throwable cause) {
        return new ModelGatewayException(
                HttpStatus.GATEWAY_TIMEOUT.value(),
                "Model service is unavailable or timed out.",
                null,
                cause
        );
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getResponseBody() {
        return responseBody;
    }

    private static String extractDetail(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return null;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(responseBody);
            JsonNode detail = root.get("detail");
            if (detail == null || detail.isNull()) {
                return null;
            }
            return detail.isTextual() ? detail.asText() : detail.toString();
        } catch (JsonProcessingException ignored) {
            return null;
        }
    }
}
