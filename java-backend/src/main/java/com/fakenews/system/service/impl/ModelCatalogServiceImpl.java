package com.fakenews.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fakenews.system.dto.VersionResponse;
import com.fakenews.system.entity.ModelSwitchLogEntity;
import com.fakenews.system.entity.ModelVersionEntity;
import com.fakenews.system.error.ApiStatusException;
import com.fakenews.system.error.ModelGatewayException;
import com.fakenews.system.mapper.ModelSwitchLogMapper;
import com.fakenews.system.mapper.ModelVersionMapper;
import com.fakenews.system.service.ModelCatalogService;
import com.fakenews.system.service.ModelRuntimeService;
import com.fakenews.system.support.MapperQuerySupport;
import com.fakenews.system.support.PersistenceCallbackSupport;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class ModelCatalogServiceImpl implements ModelCatalogService {

    private final ModelVersionMapper modelVersionMapper;
    private final ModelSwitchLogMapper modelSwitchLogMapper;
    private final ModelRuntimeService modelRuntimeService;
    private final ObjectMapper objectMapper;

    public ModelCatalogServiceImpl(
            ModelVersionMapper modelVersionMapper,
            ModelSwitchLogMapper modelSwitchLogMapper,
            ModelRuntimeService modelRuntimeService,
            ObjectMapper objectMapper
    ) {
        this.modelVersionMapper = modelVersionMapper;
        this.modelSwitchLogMapper = modelSwitchLogMapper;
        this.modelRuntimeService = modelRuntimeService;
        this.objectMapper = objectMapper;
    }

    public List<ModelVersionEntity> listModelVersions() {
        return modelVersionMapper.selectList(new QueryWrapper<ModelVersionEntity>()
                .ne("status", "ARCHIVED")
                .orderByDesc("created_at"));
    }

    public ModelVersionEntity switchModel(Long modelVersionId, Long operatorUserId, String switchReason) {
        ModelVersionEntity targetModel = modelVersionMapper.selectById(modelVersionId);
        if (targetModel == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "模型版本不存在");
        }

        if (targetModel.getArtifactPath() == null || targetModel.getArtifactPath().isBlank()) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "所选模型缺少推理模型文件路径");
        }

        Path artifactPath = Paths.get(targetModel.getArtifactPath());
        if (!Files.exists(artifactPath)) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "推理模型文件不存在：" + artifactPath);
        }

        if ("ARCHIVED".equalsIgnoreCase(targetModel.getStatus())) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "所选模型已删除");
        }

        String targetLanguage = targetModel.getLanguageCode() == null || targetModel.getLanguageCode().isBlank()
                ? "en"
                : targetModel.getLanguageCode();
        ModelVersionEntity previousModel = MapperQuerySupport.selectFirst(
                modelVersionMapper,
                new QueryWrapper<ModelVersionEntity>()
                        .eq("is_current", true)
                        .eq("language_code", targetLanguage)
                        .orderByDesc("updated_at")
        );

        try {
            VersionResponse runtimeVersion = trySwitchRuntimeArtifact(targetModel.getArtifactPath());
            String runtimeArtifactPath = runtimeVersion == null
                    || runtimeVersion.artifactPath() == null
                    || runtimeVersion.artifactPath().isBlank()
                    ? targetModel.getArtifactPath()
                    : runtimeVersion.artifactPath();

            List<ModelVersionEntity> changedModels = new ArrayList<>(
                    modelVersionMapper.selectList(new QueryWrapper<ModelVersionEntity>().orderByDesc("created_at"))
            );
            for (ModelVersionEntity model : changedModels) {
                if (Objects.equals(model.getId(), targetModel.getId())) {
                    model.setCurrentFlag(Boolean.TRUE);
                    model.setStatus("ONLINE");
                    model.setArtifactPath(runtimeArtifactPath);
                    if (runtimeVersion != null) {
                        model.setConfigJson(toJson(runtimeVersion.config()));
                    }
                    model.setLanguageCode(targetLanguage);
                    if (runtimeVersion != null && runtimeVersion.datasetName() != null && !runtimeVersion.datasetName().isBlank()) {
                        model.setDatasetName(runtimeVersion.datasetName());
                    }
                } else if (Boolean.TRUE.equals(model.getCurrentFlag()) && Objects.equals(targetLanguage, model.getLanguageCode())) {
                    model.setCurrentFlag(Boolean.FALSE);
                    if ("ONLINE".equalsIgnoreCase(model.getStatus())) {
                        model.setStatus("AVAILABLE");
                    }
                }
            }
            for (ModelVersionEntity model : changedModels) {
                PersistenceCallbackSupport.updateById(modelVersionMapper, model);
            }

            ModelSwitchLogEntity switchLog = new ModelSwitchLogEntity();
            switchLog.setFromModelId(previousModel == null ? null : previousModel.getId());
            switchLog.setToModelId(targetModel.getId());
            switchLog.setOperatorUserId(operatorUserId);
            switchLog.setSwitchReason(switchReason);
            switchLog.setSwitchStatus("SUCCESS");
            PersistenceCallbackSupport.insert(modelSwitchLogMapper, switchLog);

            ModelVersionEntity refreshed = modelVersionMapper.selectById(targetModel.getId());
            return refreshed == null ? targetModel : refreshed;
        } catch (RuntimeException ex) {
            ModelSwitchLogEntity switchLog = new ModelSwitchLogEntity();
            switchLog.setFromModelId(previousModel == null ? null : previousModel.getId());
            switchLog.setToModelId(targetModel.getId());
            switchLog.setOperatorUserId(operatorUserId);
            switchLog.setSwitchReason(switchReason);
            switchLog.setSwitchStatus("FAILED");
            PersistenceCallbackSupport.insert(modelSwitchLogMapper, switchLog);
            throw ex;
        }
    }

    public void deleteModel(Long modelVersionId, Long operatorUserId) {
        ModelVersionEntity model = modelVersionMapper.selectById(modelVersionId);
        if (model == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "模型版本不存在");
        }
        if (Boolean.TRUE.equals(model.getCurrentFlag())) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "当前正在使用的模型不能删除，请先切换到其他模型");
        }

        model.setCurrentFlag(Boolean.FALSE);
        model.setStatus("ARCHIVED");
        PersistenceCallbackSupport.updateById(modelVersionMapper, model);
    }

    public ModelVersionEntity syncCurrentRuntimeModel() {
        VersionResponse runtimeVersion = modelRuntimeService.version();
        if (runtimeVersion.artifactPath() == null || runtimeVersion.artifactPath().isBlank()) {
            return null;
        }

        String artifactPath = runtimeVersion.artifactPath();
        String languageCode = runtimeVersion.modelLanguage() == null || runtimeVersion.modelLanguage().isBlank()
                ? "en"
                : runtimeVersion.modelLanguage();
        ModelVersionEntity currentModel = MapperQuerySupport.selectFirst(
                modelVersionMapper,
                new QueryWrapper<ModelVersionEntity>().eq("artifact_path", artifactPath)
        );
        if (currentModel == null) {
            currentModel = new ModelVersionEntity();
        }
        if (currentModel.getVersionCode() == null || currentModel.getVersionCode().isBlank()) {
            currentModel.setVersionCode(deriveVersionCode(artifactPath));
            currentModel.setModelName(runtimeVersion.service() == null || runtimeVersion.service().isBlank() ? "GCAN" : runtimeVersion.service());
        }

        currentModel.setAlgorithmType("GCAN");
        currentModel.setLanguageCode(languageCode);
        currentModel.setDatasetName(runtimeVersion.datasetName());
        currentModel.setArtifactPath(artifactPath);
        currentModel.setConfigJson(toJson(runtimeVersion.config()));
        currentModel.setStatus("ONLINE");
        currentModel.setCurrentFlag(Boolean.TRUE);
        if (currentModel.getId() == null) {
            PersistenceCallbackSupport.insert(modelVersionMapper, currentModel);
        } else {
            PersistenceCallbackSupport.updateById(modelVersionMapper, currentModel);
        }

        List<ModelVersionEntity> allModels = modelVersionMapper.selectList(
                new QueryWrapper<ModelVersionEntity>().orderByDesc("created_at")
        );
        for (ModelVersionEntity model : allModels) {
            if (Objects.equals(model.getId(), currentModel.getId())) {
                continue;
            }
            if (Boolean.TRUE.equals(model.getCurrentFlag()) && Objects.equals(languageCode, model.getLanguageCode())) {
                model.setCurrentFlag(Boolean.FALSE);
            }
            if ("ONLINE".equalsIgnoreCase(model.getStatus()) && Objects.equals(languageCode, model.getLanguageCode())) {
                model.setStatus("AVAILABLE");
            }
        }
        for (ModelVersionEntity model : allModels) {
            PersistenceCallbackSupport.updateById(modelVersionMapper, model);
        }
        return currentModel;
    }

    private String deriveVersionCode(String artifactPath) {
        Path path = Paths.get(artifactPath);
        String fileName = path.getFileName() == null ? "GCAN" : path.getFileName().toString();
        String sanitized = fileName.replaceAll("[^A-Za-z0-9]+", "_")
                .replaceAll("^_+", "")
                .replaceAll("_+$", "")
                .toUpperCase(Locale.ROOT);
        if (sanitized.isBlank()) {
            sanitized = "GCAN";
        }
        return "AUTO_" + sanitized + "_" + Integer.toUnsignedString(artifactPath.hashCode(), 16).toUpperCase(Locale.ROOT);
    }

    private VersionResponse trySwitchRuntimeArtifact(String artifactPath) {
        try {
            return modelRuntimeService.switchArtifact(artifactPath);
        } catch (ModelGatewayException ex) {
            if (ex.getStatusCode() >= 500 || ex.getStatusCode() == HttpStatus.GATEWAY_TIMEOUT.value()) {
                return null;
            }
            throw new ApiStatusException(
                    HttpStatus.BAD_REQUEST,
                    "模型服务拒绝加载所选文件：" + readableModelGatewayMessage(ex)
            );
        }
    }

    private String readableModelGatewayMessage(ModelGatewayException ex) {
        if (ex.getResponseBody() != null && !ex.getResponseBody().isBlank()) {
            try {
                JsonNode root = objectMapper.readTree(ex.getResponseBody());
                JsonNode detail = root.get("detail");
                if (detail != null && !detail.isNull()) {
                    return detail.isTextual() ? detail.asText() : detail.toString();
                }
            } catch (JsonProcessingException ignored) {
            }
            return ex.getResponseBody();
        }
        return ex.getMessage();
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("模型元数据序列化失败", ex);
        }
    }
}
