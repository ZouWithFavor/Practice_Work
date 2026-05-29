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
@Table(name = "operation_log")
@TableName("operation_log")
public class OperationLogEntity {

    public OperationLogEntity() {
    }

    @TableId(type = IdType.AUTO)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "operator_user_id")
    private Long operatorUserId;

    @Column(name = "role_code", length = 50)
    private String roleCode;

    @Column(name = "module_name", nullable = false, length = 50)
    private String moduleName;

    @Column(name = "operation_name", nullable = false, length = 100)
    private String operationName;

    @Column(name = "biz_type", length = 50)
    private String bizType;

    @Column(name = "biz_id", length = 64)
    private String bizId;

    @Column(name = "request_method", length = 10)
    private String requestMethod;

    @Column(name = "request_uri", length = 255)
    private String requestUri;

    @Column(name = "request_params_json", columnDefinition = "json")
    private String requestParamsJson;

    @Column(name = "result_status", nullable = false, length = 20)
    private String resultStatus;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "ip", length = 64)
    private String ip;

    @Column(name = "user_agent", length = 500)
    private String userAgent;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (resultStatus == null || resultStatus.isBlank()) {
            resultStatus = "SUCCESS";
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public void setRoleCode(String roleCode) {
        this.roleCode = roleCode;
    }

    public void setOperatorUserId(Long operatorUserId) {
        this.operatorUserId = operatorUserId;
    }

    public void setModuleName(String moduleName) {
        this.moduleName = moduleName;
    }

    public void setOperationName(String operationName) {
        this.operationName = operationName;
    }

    public void setBizType(String bizType) {
        this.bizType = bizType;
    }

    public void setBizId(String bizId) {
        this.bizId = bizId;
    }

    public void setRequestMethod(String requestMethod) {
        this.requestMethod = requestMethod;
    }

    public void setRequestUri(String requestUri) {
        this.requestUri = requestUri;
    }

    public void setRequestParamsJson(String requestParamsJson) {
        this.requestParamsJson = requestParamsJson;
    }

    public void setResultStatus(String resultStatus) {
        this.resultStatus = resultStatus;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public Long getId() {
        return id;
    }

    public Long getOperatorUserId() {
        return operatorUserId;
    }

    public String getRoleCode() {
        return roleCode;
    }

    public String getModuleName() {
        return moduleName;
    }

    public String getOperationName() {
        return operationName;
    }

    public String getBizType() {
        return bizType;
    }

    public String getBizId() {
        return bizId;
    }

    public String getRequestMethod() {
        return requestMethod;
    }

    public String getRequestUri() {
        return requestUri;
    }

    public String getRequestParamsJson() {
        return requestParamsJson;
    }

    public String getResultStatus() {
        return resultStatus;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getIp() {
        return ip;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
