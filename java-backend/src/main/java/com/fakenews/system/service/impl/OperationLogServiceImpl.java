package com.fakenews.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fakenews.system.entity.OperationLogEntity;
import com.fakenews.system.mapper.OperationLogMapper;
import com.fakenews.system.service.OperationLogService;
import com.fakenews.system.support.PersistenceCallbackSupport;
import com.fakenews.system.support.ClientRequestSupport;
import com.fakenews.system.support.CurrentUserHolder;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
public class OperationLogServiceImpl implements OperationLogService {

    private static final String DEFAULT_MODULE_NAME = "MODEL_GATEWAY";

    private final OperationLogMapper operationLogMapper;
    private final ObjectMapper objectMapper;

    public OperationLogServiceImpl(OperationLogMapper operationLogMapper, ObjectMapper objectMapper) {
        this.operationLogMapper = operationLogMapper;
        this.objectMapper = objectMapper;
    }

    public void logSuccess(String operationName, String bizType, String bizId, Object requestPayload) {
        save(DEFAULT_MODULE_NAME, operationName, bizType, bizId, requestPayload, "SUCCESS", null);
    }

    public void logSuccess(String moduleName, String operationName, String bizType, String bizId, Object requestPayload) {
        save(moduleName, operationName, bizType, bizId, requestPayload, "SUCCESS", null);
    }

    public void logFailure(String operationName, String bizType, String bizId, Object requestPayload, Exception exception) {
        save(DEFAULT_MODULE_NAME, operationName, bizType, bizId, requestPayload, "FAILED", exception == null ? null : exception.getMessage());
    }

    public void logFailure(String moduleName, String operationName, String bizType, String bizId, Object requestPayload, Exception exception) {
        save(moduleName, operationName, bizType, bizId, requestPayload, "FAILED", exception == null ? null : exception.getMessage());
    }

    private void save(
            String moduleName,
            String operationName,
            String bizType,
            String bizId,
            Object requestPayload,
            String resultStatus,
            String errorMessage
    ) {
        OperationLogEntity entity = new OperationLogEntity();
        entity.setOperatorUserId(CurrentUserHolder.getUserId());
        entity.setRoleCode(CurrentUserHolder.getPrimaryRole() == null ? "ANONYMOUS" : CurrentUserHolder.getPrimaryRole());
        entity.setModuleName(moduleName);
        entity.setOperationName(operationName);
        entity.setBizType(bizType);
        entity.setBizId(bizId);
        entity.setRequestParamsJson(toJson(requestPayload));
        entity.setResultStatus(resultStatus);
        entity.setErrorMessage(truncate(errorMessage, 1000));

        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            HttpServletRequest request = attributes.getRequest();
            entity.setRequestMethod(request.getMethod());
            entity.setRequestUri(request.getRequestURI());
            entity.setIp(ClientRequestSupport.resolveClientIp(request));
            entity.setUserAgent(request.getHeader("User-Agent"));
        }

        PersistenceCallbackSupport.insert(operationLogMapper, entity);
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize operation log payload.", ex);
        }
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
