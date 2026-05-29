package com.fakenews.system.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fakenews.system.config.AuthProperties;
import com.fakenews.system.error.ApiStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class JwtTokenSupport {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder BASE64_URL_DECODER = Base64.getUrlDecoder();

    private final AuthProperties authProperties;
    private final ObjectMapper objectMapper;

    public JwtTokenSupport(AuthProperties authProperties, ObjectMapper objectMapper) {
        this.authProperties = authProperties;
        this.objectMapper = objectMapper;
    }

    public String createToken(
            Long userId,
            String username,
            String realName,
            String tokenId,
            List<String> roles,
            String primaryRole,
            LocalDateTime expireAt
    ) {
        Instant now = Instant.now();
        Instant expiresAt = expireAt == null
                ? now.plus(authProperties.getSessionTtl())
                : expireAt.atZone(ZoneId.systemDefault()).toInstant();
        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "HS256");
        header.put("typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("iss", resolveIssuer());
        payload.put("sub", username);
        payload.put("uid", userId);
        payload.put("username", username);
        payload.put("real_name", realName);
        payload.put("roles", roles == null ? List.of() : roles);
        payload.put("primary_role", primaryRole);
        payload.put("jti", tokenId);
        payload.put("iat", now.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());

        String unsignedToken = base64Url(toJsonBytes(header)) + "." + base64Url(toJsonBytes(payload));
        return unsignedToken + "." + sign(unsignedToken);
    }

    public JwtClaims verify(String token) {
        if (!StringUtils.hasText(token)) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }

        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "登录凭证格式不正确");
        }

        String unsignedToken = parts[0] + "." + parts[1];
        String expectedSignature = sign(unsignedToken);
        if (!MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8)
        )) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "登录凭证签名无效");
        }

        Map<String, Object> payload = parsePayload(parts[1]);
        String issuer = asString(payload.get("iss"));
        if (!resolveIssuer().equals(issuer)) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "登录凭证来源无效");
        }

        long expiresAt = asLong(payload.get("exp"));
        if (expiresAt <= Instant.now().getEpochSecond()) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "登录已过期，请重新登录");
        }

        String tokenId = asString(payload.get("jti"));
        if (!StringUtils.hasText(tokenId)) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "登录凭证缺少会话编号");
        }

        return new JwtClaims(
                asLongObject(payload.get("uid")),
                asString(payload.get("username")),
                tokenId,
                asStringList(payload.get("roles")),
                asString(payload.get("primary_role")),
                Instant.ofEpochSecond(expiresAt)
        );
    }

    private String resolveIssuer() {
        return StringUtils.hasText(authProperties.getJwtIssuer())
                ? authProperties.getJwtIssuer().trim()
                : "fake-news-detection-system";
    }

    private byte[] toJsonBytes(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsBytes(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JWT 序列化失败", ex);
        }
    }

    private Map<String, Object> parsePayload(String encodedPayload) {
        try {
            byte[] payloadBytes = BASE64_URL_DECODER.decode(encodedPayload);
            return objectMapper.readValue(payloadBytes, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (IllegalArgumentException | IOException ex) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "登录凭证内容无效");
        }
    }

    private String sign(String unsignedToken) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(resolveSecret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return base64Url(mac.doFinal(unsignedToken.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("JWT 签名失败", ex);
        }
    }

    private String resolveSecret() {
        if (!StringUtils.hasText(authProperties.getJwtSecret()) || authProperties.getJwtSecret().length() < 32) {
            throw new IllegalStateException("JWT 密钥长度不能少于 32 个字符");
        }
        return authProperties.getJwtSecret();
    }

    private String base64Url(byte[] bytes) {
        return BASE64_URL_ENCODER.encodeToString(bytes);
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private long asLong(Object value) {
        Long parsed = asLongObject(value);
        return parsed == null ? 0L : parsed;
    }

    private Long asLongObject(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private List<String> asStringList(Object value) {
        if (!(value instanceof List<?> rawList)) {
            return List.of();
        }
        return rawList.stream()
                .map(this::asString)
                .filter(StringUtils::hasText)
                .toList();
    }

    public record JwtClaims(
            Long userId,
            String username,
            String tokenId,
            List<String> roles,
            String primaryRole,
            Instant expiresAt
    ) {
    }
}
