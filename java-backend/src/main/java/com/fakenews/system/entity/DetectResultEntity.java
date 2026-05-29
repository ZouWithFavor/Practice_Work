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

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "detect_result",
        indexes = {
                @Index(name = "idx_detect_result_event_created", columnList = "event_id, created_at, id")
        }
)
@TableName("detect_result")
public class DetectResultEntity {

    public DetectResultEntity() {
    }

    @TableId(type = IdType.AUTO)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(name = "label", nullable = false, length = 50)
    private String label;

    @Column(name = "label_id")
    private Integer labelId;

    @Column(name = "confidence", precision = 10, scale = 6)
    private BigDecimal confidence;

    @Column(name = "probabilities_json", columnDefinition = "json")
    private String probabilitiesJson;

    @Column(name = "artifact_path", length = 255)
    private String artifactPath;

    @Column(name = "need_manual_review", nullable = false)
    private Boolean needManualReview;

    @Column(name = "manual_review_reason", length = 500)
    private String manualReviewReason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (needManualReview == null) {
            needManualReview = Boolean.FALSE;
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Long getTaskId() {
        return taskId;
    }

    public void setTaskId(Long taskId) {
        this.taskId = taskId;
    }

    public Long getEventId() {
        return eventId;
    }

    public void setEventId(Long eventId) {
        this.eventId = eventId;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public Integer getLabelId() {
        return labelId;
    }

    public void setLabelId(Integer labelId) {
        this.labelId = labelId;
    }

    public BigDecimal getConfidence() {
        return confidence;
    }

    public void setConfidence(BigDecimal confidence) {
        this.confidence = confidence;
    }

    public String getProbabilitiesJson() {
        return probabilitiesJson;
    }

    public void setProbabilitiesJson(String probabilitiesJson) {
        this.probabilitiesJson = probabilitiesJson;
    }

    public String getArtifactPath() {
        return artifactPath;
    }

    public void setArtifactPath(String artifactPath) {
        this.artifactPath = artifactPath;
    }

    public Boolean getNeedManualReview() {
        return needManualReview;
    }

    public void setNeedManualReview(Boolean needManualReview) {
        this.needManualReview = needManualReview;
    }

    public String getManualReviewReason() {
        return manualReviewReason;
    }

    public void setManualReviewReason(String manualReviewReason) {
        this.manualReviewReason = manualReviewReason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
