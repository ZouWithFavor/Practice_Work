package com.fakenews.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "detect_task",
        indexes = {
                @Index(name = "idx_detect_task_created_id", columnList = "created_at, id"),
                @Index(name = "idx_detect_task_submitter_created_id", columnList = "submitter_user_id, created_at, id"),
                @Index(name = "idx_detect_task_status_created_id", columnList = "task_status, created_at, id"),
                @Index(name = "idx_detect_task_submitter_status_created_id", columnList = "submitter_user_id, task_status, created_at, id"),
                @Index(name = "idx_detect_task_submitter_fingerprint_status_created", columnList = "submitter_user_id, request_fingerprint, task_status, created_at"),
                @Index(name = "idx_detect_task_finished_id", columnList = "finished_at, id"),
                @Index(name = "idx_detect_task_event_id", columnList = "event_id")
        }
)
@TableName("detect_task")
public class DetectTaskEntity {

    public DetectTaskEntity() {
    }

    @TableId(type = IdType.AUTO)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_no", nullable = false, length = 64)
    private String taskNo;

    @Column(name = "batch_no", length = 64)
    private String batchNo;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(name = "submitter_user_id")
    private Long submitterUserId;

    @Column(name = "request_mode", nullable = false, length = 20)
    private String requestMode;

    @Column(name = "model_version_id")
    private Long modelVersionId;

    @Column(name = "requested_language", length = 8)
    private String requestedLanguage;

    @Column(name = "top_k", nullable = false)
    private Integer topK;

    @Column(name = "request_payload_json", columnDefinition = "json")
    private String requestPayloadJson;

    @Column(name = "request_fingerprint", length = 64)
    private String requestFingerprint;

    @Column(name = "task_status", nullable = false, length = 20)
    private String taskStatus;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "finished_at")
    private LocalDateTime finishedAt;

    @PrePersist
    public void prePersist() {
        if (taskStatus == null || taskStatus.isBlank()) {
            taskStatus = "RUNNING";
        }
        if (requestedLanguage == null || requestedLanguage.isBlank()) {
            requestedLanguage = "en";
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (topK == null || topK <= 0) {
            topK = 8;
        }
    }

    public Long getId() {
        return id;
    }

    public String getTaskNo() {
        return taskNo;
    }

    public void setTaskNo(String taskNo) {
        this.taskNo = taskNo;
    }

    public String getBatchNo() {
        return batchNo;
    }

    public void setBatchNo(String batchNo) {
        this.batchNo = batchNo;
    }

    public Long getEventId() {
        return eventId;
    }

    public void setEventId(Long eventId) {
        this.eventId = eventId;
    }

    public Long getSubmitterUserId() {
        return submitterUserId;
    }

    public void setSubmitterUserId(Long submitterUserId) {
        this.submitterUserId = submitterUserId;
    }

    public String getRequestMode() {
        return requestMode;
    }

    public void setRequestMode(String requestMode) {
        this.requestMode = requestMode;
    }

    public Long getModelVersionId() {
        return modelVersionId;
    }

    public void setModelVersionId(Long modelVersionId) {
        this.modelVersionId = modelVersionId;
    }

    public String getRequestedLanguage() {
        return requestedLanguage;
    }

    public void setRequestedLanguage(String requestedLanguage) {
        this.requestedLanguage = requestedLanguage;
    }

    public Integer getTopK() {
        return topK;
    }

    public void setTopK(Integer topK) {
        this.topK = topK;
    }

    public String getRequestPayloadJson() {
        return requestPayloadJson;
    }

    public void setRequestPayloadJson(String requestPayloadJson) {
        this.requestPayloadJson = requestPayloadJson;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public void setRequestFingerprint(String requestFingerprint) {
        this.requestFingerprint = requestFingerprint;
    }

    public String getTaskStatus() {
        return taskStatus;
    }

    public void setTaskStatus(String taskStatus) {
        this.taskStatus = taskStatus;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(LocalDateTime finishedAt) {
        this.finishedAt = finishedAt;
    }
}
