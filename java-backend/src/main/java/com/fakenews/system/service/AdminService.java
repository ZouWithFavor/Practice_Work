package com.fakenews.system.service;

import com.fakenews.system.dto.AdminModelVersionResponse;
import com.fakenews.system.dto.AdminOperationLogResponse;
import com.fakenews.system.dto.AdminSwitchModelRequest;
import com.fakenews.system.dto.AdminTrainingJobRequest;
import com.fakenews.system.dto.AdminTrainingJobLogResponse;
import com.fakenews.system.dto.AdminTrainingJobResponse;
import com.fakenews.system.dto.AdminUserRoleUpdateRequest;
import com.fakenews.system.dto.AdminUserStatusUpdateRequest;
import com.fakenews.system.dto.AdminUserSummaryResponse;

import java.util.List;

public interface AdminService {

    List<AdminUserSummaryResponse> listUsers(String keyword, Integer status);

    AdminUserSummaryResponse updateUserStatus(Long userId, AdminUserStatusUpdateRequest request);

    AdminUserSummaryResponse updateUserRoles(Long userId, AdminUserRoleUpdateRequest request);

    List<AdminOperationLogResponse> listLogs();

    void deleteLog(Long logId);

    List<AdminModelVersionResponse> listModels();

    AdminModelVersionResponse switchModel(AdminSwitchModelRequest request);

    void deleteModel(Long modelVersionId);

    AdminTrainingJobResponse startTraining(AdminTrainingJobRequest request);

    List<AdminTrainingJobResponse> listTrainingJobs();

    AdminTrainingJobLogResponse getTrainingJobLog(Long jobId, Integer lines);
}
