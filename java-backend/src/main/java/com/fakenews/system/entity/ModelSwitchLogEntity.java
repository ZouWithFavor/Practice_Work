package com.fakenews.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "model_switch_log")
@TableName("model_switch_log")
public class ModelSwitchLogEntity {

    @TableId(type = IdType.AUTO)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "from_model_id")
    private Long fromModelId;

    @Column(name = "to_model_id", nullable = false)
    private Long toModelId;

    @Column(name = "operator_user_id", nullable = false)
    private Long operatorUserId;

    @Column(name = "switch_reason", length = 500)
    private String switchReason;

    @Column(name = "switch_status", nullable = false, length = 20)
    private String switchStatus;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (switchStatus == null || switchStatus.isBlank()) {
            switchStatus = "SUCCESS";
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public void setFromModelId(Long fromModelId) {
        this.fromModelId = fromModelId;
    }

    public void setToModelId(Long toModelId) {
        this.toModelId = toModelId;
    }

    public void setOperatorUserId(Long operatorUserId) {
        this.operatorUserId = operatorUserId;
    }

    public void setSwitchReason(String switchReason) {
        this.switchReason = switchReason;
    }

    public void setSwitchStatus(String switchStatus) {
        this.switchStatus = switchStatus;
    }
}
