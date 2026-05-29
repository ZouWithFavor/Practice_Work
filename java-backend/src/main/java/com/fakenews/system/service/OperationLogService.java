package com.fakenews.system.service;

public interface OperationLogService {

    void logSuccess(String operationName, String bizType, String bizId, Object requestPayload);

    void logSuccess(String moduleName, String operationName, String bizType, String bizId, Object requestPayload);

    void logFailure(String operationName, String bizType, String bizId, Object requestPayload, Exception exception);

    void logFailure(String moduleName, String operationName, String bizType, String bizId, Object requestPayload, Exception exception);
}
