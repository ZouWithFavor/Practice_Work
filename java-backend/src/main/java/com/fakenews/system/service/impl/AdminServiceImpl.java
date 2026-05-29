package com.fakenews.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fakenews.system.dto.AdminModelVersionResponse;
import com.fakenews.system.dto.AdminOperationLogResponse;
import com.fakenews.system.dto.AdminSwitchModelRequest;
import com.fakenews.system.dto.AdminTrainingJobRequest;
import com.fakenews.system.dto.AdminTrainingJobLogResponse;
import com.fakenews.system.dto.AdminTrainingJobResponse;
import com.fakenews.system.dto.AdminUserRoleUpdateRequest;
import com.fakenews.system.dto.AdminUserStatusUpdateRequest;
import com.fakenews.system.dto.AdminUserSummaryResponse;
import com.fakenews.system.entity.ModelVersionEntity;
import com.fakenews.system.entity.OperationLogEntity;
import com.fakenews.system.entity.SysRoleEntity;
import com.fakenews.system.entity.SysUserEntity;
import com.fakenews.system.entity.SysUserRoleEntity;
import com.fakenews.system.entity.TrainingJobEntity;
import com.fakenews.system.error.ApiStatusException;
import com.fakenews.system.mapper.ModelVersionMapper;
import com.fakenews.system.mapper.OperationLogMapper;
import com.fakenews.system.mapper.SysRoleMapper;
import com.fakenews.system.mapper.SysUserMapper;
import com.fakenews.system.mapper.SysUserRoleMapper;
import com.fakenews.system.mapper.TrainingJobMapper;
import com.fakenews.system.service.AccessControlService;
import com.fakenews.system.service.AdminService;
import com.fakenews.system.service.AdminTrainingService;
import com.fakenews.system.service.ModelCatalogService;
import com.fakenews.system.service.OperationLogService;
import com.fakenews.system.support.MapperQuerySupport;
import com.fakenews.system.support.PersistenceCallbackSupport;
import com.fakenews.system.support.CurrentUserHolder;
import com.fakenews.system.support.PresentationTextSupport;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AdminServiceImpl implements AdminService {

    private static final Set<String> EDITABLE_ROLE_CODES = Set.of("USER", "ADMIN");
    private static final Pattern EPOCH_PATTERN = Pattern.compile("\\bepoch\\s+(\\d+)/(\\d+)\\b", Pattern.CASE_INSENSITIVE);
    private static final int DEFAULT_LOG_LINES = 160;

    private final AccessControlService accessControlService;
    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysUserRoleMapper sysUserRoleMapper;
    private final OperationLogMapper operationLogMapper;
    private final TrainingJobMapper trainingJobMapper;
    private final ModelVersionMapper modelVersionMapper;
    private final OperationLogService operationLogService;
    private final AdminTrainingService adminTrainingService;
    private final ModelCatalogService modelCatalogService;

    public AdminServiceImpl(
            AccessControlService accessControlService,
            SysUserMapper sysUserMapper,
            SysRoleMapper sysRoleMapper,
            SysUserRoleMapper sysUserRoleMapper,
            OperationLogMapper operationLogMapper,
            TrainingJobMapper trainingJobMapper,
            ModelVersionMapper modelVersionMapper,
            OperationLogService operationLogService,
            AdminTrainingService adminTrainingService,
            ModelCatalogService modelCatalogService
    ) {
        this.accessControlService = accessControlService;
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.operationLogMapper = operationLogMapper;
        this.trainingJobMapper = trainingJobMapper;
        this.modelVersionMapper = modelVersionMapper;
        this.operationLogService = operationLogService;
        this.adminTrainingService = adminTrainingService;
        this.modelCatalogService = modelCatalogService;
    }

    public List<AdminUserSummaryResponse> listUsers(String keyword, Integer status) {
        accessControlService.requireAdmin();
        String normalizedKeyword = normalizeKeyword(keyword);
        QueryWrapper<SysUserEntity> queryWrapper = new QueryWrapper<>();
        if (StringUtils.hasText(normalizedKeyword)) {
            queryWrapper.and(wrapper -> wrapper.like("username", normalizedKeyword).or().like("real_name", normalizedKeyword));
        }
        if (status != null) {
            queryWrapper.eq("status", status);
        }
        queryWrapper.orderByDesc("created_at");
        return sysUserMapper.selectList(queryWrapper).stream()
                .map(this::toAdminUser)
                .toList();
    }

    public AdminUserSummaryResponse updateUserStatus(Long userId, AdminUserStatusUpdateRequest request) {
        CurrentUserHolder.CurrentUser currentAdmin = accessControlService.requireAdmin();
        if (Objects.equals(currentAdmin.userId(), userId) && !Objects.equals(request.status(), 1)) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "不能停用当前登录的管理员账号");
        }

        SysUserEntity user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "用户不存在");
        }
        user.setStatus(request.status());
        PersistenceCallbackSupport.updateById(sysUserMapper, user);
        operationLogService.logSuccess("ADMIN_CONSOLE", "UPDATE_USER_STATUS", "SYS_USER", String.valueOf(userId), request);
        return toAdminUser(user);
    }

    public AdminUserSummaryResponse updateUserRoles(Long userId, AdminUserRoleUpdateRequest request) {
        CurrentUserHolder.CurrentUser currentAdmin = accessControlService.requireAdmin();
        if (Objects.equals(currentAdmin.userId(), userId)) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "不能在这里修改当前登录账号的管理员权限");
        }

        SysUserEntity user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "用户不存在");
        }

        LinkedHashSet<String> normalizedRoles = normalizeRoleCodes(request.roles());
        List<SysRoleEntity> targetRoles = sysRoleMapper.selectList(
                new QueryWrapper<SysRoleEntity>().in("role_code", normalizedRoles)
        );
        if (targetRoles.size() != normalizedRoles.size()) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "存在不支持的角色编码");
        }

        Map<String, SysRoleEntity> roleByCode = targetRoles.stream()
                .collect(Collectors.toMap(SysRoleEntity::getRoleCode, Function.identity()));
        List<SysUserRoleEntity> currentMappings = sysUserRoleMapper.selectList(
                new QueryWrapper<SysUserRoleEntity>().eq("user_id", userId)
        );
        Set<Long> targetRoleIds = normalizedRoles.stream()
                .map(roleByCode::get)
                .filter(Objects::nonNull)
                .map(SysRoleEntity::getId)
                .collect(Collectors.toSet());

        for (SysUserRoleEntity mapping : currentMappings) {
            if (!targetRoleIds.contains(mapping.getRoleId())) {
                sysUserRoleMapper.delete(new QueryWrapper<SysUserRoleEntity>()
                        .eq("user_id", userId)
                        .eq("role_id", mapping.getRoleId()));
            }
        }

        for (SysRoleEntity role : targetRoles) {
            boolean mappingExists = MapperQuerySupport.exists(
                    sysUserRoleMapper,
                    new QueryWrapper<SysUserRoleEntity>()
                            .eq("user_id", userId)
                            .eq("role_id", role.getId())
            );
            if (!mappingExists) {
                SysUserRoleEntity mapping = new SysUserRoleEntity();
                mapping.setUserId(userId);
                mapping.setRoleId(role.getId());
                mapping.setAssignedBy(currentAdmin.userId());
                PersistenceCallbackSupport.insert(sysUserRoleMapper, mapping);
            }
        }

        operationLogService.logSuccess("ADMIN_CONSOLE", "UPDATE_USER_ROLE", "SYS_USER_ROLE", String.valueOf(userId), request);
        return toAdminUser(user);
    }

    public List<AdminOperationLogResponse> listLogs() {
        accessControlService.requireAdmin();
        List<OperationLogEntity> logs = operationLogMapper.selectList(
                new QueryWrapper<OperationLogEntity>().orderByDesc("created_at").last("limit 100")
        );
        Map<Long, SysUserEntity> usersById = sysUserMapper.selectBatchIds(
                        logs.stream()
                                .map(OperationLogEntity::getOperatorUserId)
                                .filter(Objects::nonNull)
                                .distinct()
                                .toList()
                ).stream()
                .collect(Collectors.toMap(SysUserEntity::getId, Function.identity()));

        return logs.stream()
                .map(log -> new AdminOperationLogResponse(
                        log.getId(),
                        log.getOperatorUserId(),
                        resolveOperatorName(log.getOperatorUserId(), usersById),
                        log.getRoleCode(),
                        PresentationTextSupport.adminRoleDisplay(log.getRoleCode()),
                        displayOperationModule(log.getModuleName()),
                        displayOperationName(log.getOperationName()),
                        log.getBizType(),
                        log.getBizId(),
                        log.getRequestMethod(),
                        log.getRequestUri(),
                        log.getResultStatus(),
                        PresentationTextSupport.operationResultDisplay(log.getResultStatus()),
                        log.getErrorMessage(),
                        log.getCreatedAt()
                ))
                .toList();
    }

    public void deleteLog(Long logId) {
        accessControlService.requireAdmin();
        OperationLogEntity log = operationLogMapper.selectById(logId);
        if (log == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "日志记录不存在");
        }
        operationLogMapper.deleteById(logId);
    }

    public List<AdminModelVersionResponse> listModels() {
        accessControlService.requireAdmin();
        return modelCatalogService.listModelVersions().stream()
                .map(this::toAdminModel)
                .toList();
    }

    public AdminModelVersionResponse switchModel(AdminSwitchModelRequest request) {
        CurrentUserHolder.CurrentUser currentAdmin = accessControlService.requireAdmin();
        try {
            ModelVersionEntity model = modelCatalogService.switchModel(
                    request.modelVersionId(),
                    currentAdmin.userId(),
                    request.switchReason()
            );
            operationLogService.logSuccess("ADMIN_CONSOLE", "SWITCH_MODEL", "MODEL_VERSION", String.valueOf(request.modelVersionId()), request);
            return toAdminModel(model);
        } catch (RuntimeException ex) {
            operationLogService.logFailure("ADMIN_CONSOLE", "SWITCH_MODEL", "MODEL_VERSION", String.valueOf(request.modelVersionId()), request, ex);
            throw ex;
        }
    }

    public void deleteModel(Long modelVersionId) {
        CurrentUserHolder.CurrentUser currentAdmin = accessControlService.requireAdmin();
        try {
            modelCatalogService.deleteModel(modelVersionId, currentAdmin.userId());
            operationLogService.logSuccess("ADMIN_CONSOLE", "DELETE_MODEL", "MODEL_VERSION", String.valueOf(modelVersionId), Map.of("model_version_id", modelVersionId));
        } catch (RuntimeException ex) {
            operationLogService.logFailure("ADMIN_CONSOLE", "DELETE_MODEL", "MODEL_VERSION", String.valueOf(modelVersionId), Map.of("model_version_id", modelVersionId), ex);
            throw ex;
        }
    }

    public AdminTrainingJobResponse startTraining(AdminTrainingJobRequest request) {
        CurrentUserHolder.CurrentUser currentAdmin = accessControlService.requireAdmin();
        TrainingJobEntity job = adminTrainingService.startTraining(currentAdmin, request);
        operationLogService.logSuccess("ADMIN_CONSOLE", "START_TRAINING", "TRAINING_JOB", job.getJobNo(), request);
        return toAdminTrainingJob(job, loadModelMap());
    }

    public List<AdminTrainingJobResponse> listTrainingJobs() {
        accessControlService.requireAdmin();
        Map<Long, ModelVersionEntity> modelMap = loadModelMap();
        return trainingJobMapper.selectList(
                        new QueryWrapper<TrainingJobEntity>().orderByDesc("created_at").last("limit 100")
                ).stream()
                .map(job -> toAdminTrainingJob(job, modelMap))
                .toList();
    }

    public AdminTrainingJobLogResponse getTrainingJobLog(Long jobId, Integer lines) {
        accessControlService.requireAdmin();
        TrainingJobEntity job = trainingJobMapper.selectById(jobId);
        if (job == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "训练任务不存在");
        }

        ModelVersionEntity model = job.getModelVersionId() == null ? null : loadModelMap().get(job.getModelVersionId());
        int tailLines = lines == null ? DEFAULT_LOG_LINES : Math.max(20, Math.min(lines, 400));
        AdminTrainingLogSnapshot snapshot = readTrainingLogSnapshot(job.getLogPath(), job.getStatus(), tailLines);

        return new AdminTrainingJobLogResponse(
                job.getId(),
                job.getJobNo(),
                job.getJobName(),
                resolveDatasetKey(job.getLanguageCode(), job.getDatasetName()),
                job.getDatasetName(),
                job.getLanguageCode(),
                job.getStatus(),
                PresentationTextSupport.trainingStatusDisplay(job.getStatus()),
                snapshot.stage(),
                displayTrainingStage(snapshot.stage()),
                snapshot.currentEpoch(),
                snapshot.totalEpochs(),
                snapshot.progressPercent(),
                snapshot.latestLine(),
                job.getCheckpointPath(),
                model == null ? null : model.getArtifactPath(),
                job.getReportPath(),
                job.getLogPath(),
                job.getStartedAt(),
                job.getEndedAt(),
                snapshot.lines()
        );
    }

    private AdminUserSummaryResponse toAdminUser(SysUserEntity user) {
        List<String> roleCodes = findRoleCodes(user.getId());
        String primaryRole = resolvePrimaryRole(roleCodes);
        return new AdminUserSummaryResponse(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                user.getStatus(),
                PresentationTextSupport.userStatusDisplay(user.getStatus()),
                roleCodes,
                roleCodes.stream()
                        .map(PresentationTextSupport::adminRoleDisplay)
                        .toList(),
                hasAdminRole(roleCodes),
                primaryRole,
                PresentationTextSupport.adminRoleDisplay(primaryRole),
                user.getLastLoginIp(),
                user.getLastLoginAt(),
                user.getCreatedAt()
        );
    }

    private AdminModelVersionResponse toAdminModel(ModelVersionEntity model) {
        return new AdminModelVersionResponse(
                model.getId(),
                model.getModelName(),
                model.getVersionCode(),
                model.getAlgorithmType(),
                model.getLanguageCode(),
                model.getDatasetName(),
                model.getArtifactPath(),
                model.getCheckpointPath(),
                model.getStatus(),
                PresentationTextSupport.modelStatusDisplay(model.getStatus()),
                model.getCurrentFlag(),
                canSwitchModel(model),
                model.getCreatedBy(),
                model.getCreatedAt(),
                model.getUpdatedAt()
        );
    }

    private AdminTrainingJobResponse toAdminTrainingJob(TrainingJobEntity job, Map<Long, ModelVersionEntity> modelMap) {
        ModelVersionEntity model = job.getModelVersionId() == null ? null : modelMap.get(job.getModelVersionId());
        return new AdminTrainingJobResponse(
                job.getId(),
                job.getJobNo(),
                job.getJobName(),
                job.getModelVersionId(),
                resolveDatasetKey(job.getLanguageCode(), job.getDatasetName()),
                job.getDatasetName(),
                job.getDatasetVersion(),
                job.getLanguageCode(),
                job.getStatus(),
                PresentationTextSupport.trainingStatusDisplay(job.getStatus()),
                job.getStartedAt(),
                job.getEndedAt(),
                job.getCheckpointPath(),
                model == null ? null : model.getArtifactPath(),
                job.getLogPath(),
                job.getCreatedAt()
        );
    }

    private String resolveDatasetKey(String languageCode, String datasetName) {
        if ("zh".equalsIgnoreCase(languageCode)) {
            return "ZH_WEIBO";
        }
        if ("en".equalsIgnoreCase(languageCode)) {
            return "EN_PHEME";
        }
        if (datasetName == null) {
            return null;
        }
        return datasetName;
    }

    private Map<Long, ModelVersionEntity> loadModelMap() {
        return modelVersionMapper.selectList(null).stream()
                .collect(Collectors.toMap(ModelVersionEntity::getId, Function.identity()));
    }

    private AdminTrainingLogSnapshot readTrainingLogSnapshot(String rawLogPath, String status, int tailLines) {
        if (!StringUtils.hasText(rawLogPath)) {
            return emptyTrainingLogSnapshot(status);
        }

        Path logPath = Path.of(rawLogPath);
        if (!Files.exists(logPath) || !Files.isRegularFile(logPath)) {
            return emptyTrainingLogSnapshot(status);
        }

        ArrayDeque<String> queue = new ArrayDeque<>(tailLines);
        String latestLine = "";
        Integer currentEpoch = null;
        Integer totalEpochs = null;
        String stage = stageFromStatus(status);

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Files.newInputStream(logPath),
                StandardCharsets.UTF_8
                        .newDecoder()
                        .onMalformedInput(CodingErrorAction.REPLACE)
                        .onUnmappableCharacter(CodingErrorAction.REPLACE)
        ))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) {
                    latestLine = trimmed;
                    stage = resolveStageFromLogLine(trimmed, stage);
                    Matcher matcher = EPOCH_PATTERN.matcher(trimmed);
                    if (matcher.find()) {
                        currentEpoch = Integer.parseInt(matcher.group(1));
                        totalEpochs = Integer.parseInt(matcher.group(2));
                    }
                }

                if (queue.size() == tailLines) {
                    queue.removeFirst();
                }
                queue.addLast(line);
            }
        } catch (IOException ex) {
            return new AdminTrainingLogSnapshot(
                    stageFromStatus(status),
                    null,
                    null,
                    null,
                    "读取训练日志失败：" + ex.getMessage(),
                    List.of("读取训练日志失败：" + ex.getMessage())
            );
        }

        Double progressPercent = null;
        if ("SUCCESS".equalsIgnoreCase(status)) {
            progressPercent = 100.0;
            stage = "COMPLETED";
        } else if ("FAILED".equalsIgnoreCase(status)) {
            progressPercent = computeProgressPercent(currentEpoch, totalEpochs);
            stage = "FAILED";
        } else if (currentEpoch != null && totalEpochs != null) {
            progressPercent = computeProgressPercent(currentEpoch, totalEpochs);
        }

        return new AdminTrainingLogSnapshot(
                stage,
                currentEpoch,
                totalEpochs,
                progressPercent,
                latestLine,
                List.copyOf(queue)
        );
    }

    private AdminTrainingLogSnapshot emptyTrainingLogSnapshot(String status) {
        return new AdminTrainingLogSnapshot(
                stageFromStatus(status),
                null,
                null,
                null,
                "",
                List.of()
        );
    }

    private String stageFromStatus(String status) {
        if ("SUCCESS".equalsIgnoreCase(status)) {
            return "COMPLETED";
        }
        if ("FAILED".equalsIgnoreCase(status)) {
            return "FAILED";
        }
        if ("RUNNING".equalsIgnoreCase(status)) {
            return "PREPARING";
        }
        return "PENDING";
    }

    private String resolveStageFromLogLine(String line, String currentStage) {
        String normalized = line.toLowerCase(Locale.ROOT);
        if (normalized.contains("[system] dataset preparation started") || line.contains("数据集准备已开始")) {
            return "PREPARING_DATASET";
        }
        if (normalized.contains("[system] training started") || line.contains("模型训练已开始")) {
            return "TRAINING";
        }
        if (normalized.contains("[system] artifact export started") || line.contains("推理模型导出已开始")) {
            return "EXPORTING";
        }
        if (normalized.contains("[system] training finished") || line.contains("模型训练已完成")) {
            return "COMPLETED";
        }
        if (normalized.contains("[system] training failed")
                || normalized.contains("[system] dataset preparation failed")
                || normalized.contains("[system] artifact export failed")
                || line.contains("模型训练失败")
                || line.contains("模型训练进程失败")
                || line.contains("数据集准备失败")
                || line.contains("推理模型导出失败")) {
            return "FAILED";
        }
        if (EPOCH_PATTERN.matcher(line).find()) {
            return "TRAINING";
        }
        if (normalized.contains("fixed split metrics:")
                || normalized.contains("average metrics over fixed split runs")
                || normalized.contains("explainability_html=")) {
            return "EXPORTING";
        }
        return currentStage;
    }

    private Double computeProgressPercent(Integer currentEpoch, Integer totalEpochs) {
        if (currentEpoch == null || totalEpochs == null || totalEpochs <= 0) {
            return null;
        }
        double ratio = Math.max(0.0, Math.min(1.0, (double) currentEpoch / (double) totalEpochs));
        return Math.min(99.0, Math.max(1.0, ratio * 100.0));
    }

    private String displayTrainingStage(String stage) {
        return switch (stage == null ? "" : stage.toUpperCase(Locale.ROOT)) {
            case "PENDING" -> "等待启动";
            case "PREPARING" -> "准备中";
            case "PREPARING_DATASET" -> "准备数据";
            case "TRAINING" -> "训练中";
            case "EXPORTING" -> "导出产物";
            case "COMPLETED" -> "已完成";
            case "FAILED" -> "已失败";
            default -> "处理中";
        };
    }

    private String displayOperationModule(String moduleName) {
        String normalized = normalizeCode(moduleName);
        if ("admin_console".equals(normalized)) {
            return "管理后台";
        }
        if ("auth".equals(normalized)) {
            return "用户认证";
        }
        if ("captcha".equals(normalized)) {
            return "验证码";
        }
        if ("system".equals(normalized)) {
            return "检测服务";
        }
        if ("manual_review".equals(normalized)) {
            return "人工复核";
        }
        return StringUtils.hasText(moduleName) ? moduleName.trim() : null;
    }

    private String displayOperationName(String operationName) {
        String normalized = normalizeCode(operationName);
        return switch (normalized == null ? "" : normalized) {
            case "login" -> "用户登录";
            case "logout" -> "退出登录";
            case "register" -> "用户注册";
            case "auth" -> "获取验证码";
            case "update_user_status" -> "更新用户状态";
            case "update_user_role" -> "更新用户角色";
            case "switch_model" -> "切换模型";
            case "delete_model" -> "删除模型";
            case "start_training" -> "创建训练任务";
            case "delete_log" -> "删除日志";
            case "predict" -> "发起检测";
            case "explain" -> "生成分析";
            case "manual_review_request" -> "提交复核申请";
            case "manual_review_claim" -> "接单复核";
            case "manual_review_complete" -> "完成复核";
            default -> StringUtils.hasText(operationName) ? operationName.trim() : null;
        };
    }

    private List<String> findRoleCodes(Long userId) {
        LinkedHashSet<String> roles = new LinkedHashSet<>();
        List<SysUserRoleEntity> mappings = sysUserRoleMapper.selectList(
                new QueryWrapper<SysUserRoleEntity>().eq("user_id", userId)
        );
        for (SysUserRoleEntity mapping : mappings) {
            SysRoleEntity role = sysRoleMapper.selectById(mapping.getRoleId());
            if (role != null && StringUtils.hasText(role.getRoleCode())) {
                roles.add(role.getRoleCode());
            }
        }
        if (roles.isEmpty()) {
            roles.add("USER");
        }
        return List.copyOf(roles);
    }

    private String resolvePrimaryRole(List<String> roleCodes) {
        return roleCodes.stream()
                .min(Comparator.comparingInt(this::rolePriority))
                .orElse("USER");
    }

    private boolean hasAdminRole(Collection<String> roleCodes) {
        return roleCodes.stream()
                .filter(StringUtils::hasText)
                .map(roleCode -> roleCode.trim().toUpperCase(Locale.ROOT))
                .anyMatch(roleCode -> "ADMIN".equals(roleCode) || "SUPER_ADMIN".equals(roleCode));
    }

    private boolean canSwitchModel(ModelVersionEntity model) {
        return StringUtils.hasText(model.getArtifactPath())
                && ("AVAILABLE".equalsIgnoreCase(model.getStatus()) || "ONLINE".equalsIgnoreCase(model.getStatus()));
    }

    private int rolePriority(String roleCode) {
        return switch (roleCode) {
            case "SUPER_ADMIN" -> 0;
            case "ADMIN" -> 1;
            case "USER" -> 2;
            default -> 99;
        };
    }

    private String normalizeKeyword(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return null;
        }
        return keyword.trim();
    }

    private String normalizeCode(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private LinkedHashSet<String> normalizeRoleCodes(Collection<String> roleCodes) {
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        normalized.add("USER");
        if (roleCodes != null) {
            for (String roleCode : roleCodes) {
                if (!StringUtils.hasText(roleCode)) {
                    continue;
                }
                String normalizedRole = roleCode.trim().toUpperCase(Locale.ROOT);
                if (!EDITABLE_ROLE_CODES.contains(normalizedRole)) {
                    throw new ApiStatusException(HttpStatus.BAD_REQUEST, "不支持的角色编码：" + normalizedRole);
                }
                normalized.add(normalizedRole);
            }
        }
        return normalized;
    }

    private String resolveOperatorName(Long operatorUserId, Map<Long, SysUserEntity> usersById) {
        if (operatorUserId == null) {
            return "匿名用户";
        }
        SysUserEntity user = usersById.get(operatorUserId);
        if (user == null) {
            return "用户#" + operatorUserId;
        }
        return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }
}
