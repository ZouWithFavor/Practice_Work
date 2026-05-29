package com.fakenews.system.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConfigurationProperties(prefix = "storage")
public class StorageProperties {

    private Duration detectionDedupWindow = Duration.ofMinutes(10);
    private Duration detectionHistoryRetention = Duration.ofDays(90);
    private Duration captchaRetention = Duration.ofDays(1);
    private Duration sessionRetention = Duration.ofDays(30);
    private Duration operationLogRetention = Duration.ofDays(30);
    private boolean cleanupEnabled = true;

    public Duration getDetectionDedupWindow() {
        return detectionDedupWindow;
    }

    public void setDetectionDedupWindow(Duration detectionDedupWindow) {
        this.detectionDedupWindow = detectionDedupWindow;
    }

    public Duration getCaptchaRetention() {
        return captchaRetention;
    }

    public void setCaptchaRetention(Duration captchaRetention) {
        this.captchaRetention = captchaRetention;
    }

    public Duration getDetectionHistoryRetention() {
        return detectionHistoryRetention;
    }

    public void setDetectionHistoryRetention(Duration detectionHistoryRetention) {
        this.detectionHistoryRetention = detectionHistoryRetention;
    }

    public Duration getSessionRetention() {
        return sessionRetention;
    }

    public void setSessionRetention(Duration sessionRetention) {
        this.sessionRetention = sessionRetention;
    }

    public Duration getOperationLogRetention() {
        return operationLogRetention;
    }

    public void setOperationLogRetention(Duration operationLogRetention) {
        this.operationLogRetention = operationLogRetention;
    }

    public boolean isCleanupEnabled() {
        return cleanupEnabled;
    }

    public void setCleanupEnabled(boolean cleanupEnabled) {
        this.cleanupEnabled = cleanupEnabled;
    }
}
