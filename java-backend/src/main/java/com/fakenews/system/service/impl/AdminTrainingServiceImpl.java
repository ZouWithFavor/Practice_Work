package com.fakenews.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fakenews.system.config.AdminProperties;
import com.fakenews.system.dto.AdminTrainingJobRequest;
import com.fakenews.system.entity.ModelVersionEntity;
import com.fakenews.system.entity.TrainingJobEntity;
import com.fakenews.system.error.ApiStatusException;
import com.fakenews.system.mapper.ModelVersionMapper;
import com.fakenews.system.mapper.TrainingJobMapper;
import com.fakenews.system.service.AdminTrainingService;
import com.fakenews.system.support.PersistenceCallbackSupport;
import com.fakenews.system.support.CurrentUserHolder;
import jakarta.annotation.PreDestroy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class AdminTrainingServiceImpl implements AdminTrainingService {

    private static final DateTimeFormatter NUMBER_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final String DATASET_EN = "EN_PHEME";
    private static final String DATASET_ZH = "ZH_WEIBO";

    private final AdminProperties adminProperties;
    private final TrainingJobMapper trainingJobMapper;
    private final ModelVersionMapper modelVersionMapper;
    private final ObjectMapper objectMapper;
    private final ExecutorService executorService = Executors.newCachedThreadPool();

    public AdminTrainingServiceImpl(
            AdminProperties adminProperties,
            TrainingJobMapper trainingJobMapper,
            ModelVersionMapper modelVersionMapper,
            ObjectMapper objectMapper
    ) {
        this.adminProperties = adminProperties;
        this.trainingJobMapper = trainingJobMapper;
        this.modelVersionMapper = modelVersionMapper;
        this.objectMapper = objectMapper;
    }

    public TrainingJobEntity startTraining(CurrentUserHolder.CurrentUser currentUser, AdminTrainingJobRequest request) {
        Path projectRoot = resolveProjectRoot();
        Path pythonExecutable = resolveAgainstProjectRoot(projectRoot, adminProperties.getTraining().getPythonExecutable());
        if (!Files.exists(pythonExecutable)) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "未找到训练运行程序：" + pythonExecutable);
        }
        TrainingDatasetConfig datasetConfig = resolveDatasetConfig(projectRoot, request.datasetKey());

        String jobNo = generateBusinessNo("TRAIN");
        int epochs = request.epochs() == null || request.epochs() <= 0
                ? adminProperties.getTraining().getDefaultEpochs()
                : request.epochs();
        int minDiffusionSize = request.minDiffusionSize() == null || request.minDiffusionSize() <= 0
                ? adminProperties.getTraining().getDefaultMinDiffusionSize()
                : request.minDiffusionSize();

        Path checkpointDir = resolveAgainstProjectRoot(projectRoot, adminProperties.getTraining().getCheckpointBaseDir()).resolve(jobNo);
        Path reportDir = resolveAgainstProjectRoot(projectRoot, adminProperties.getTraining().getReportBaseDir()).resolve(jobNo);
        Path artifactPath = resolveAgainstProjectRoot(projectRoot, adminProperties.getTraining().getArtifactBaseDir()).resolve(jobNo + "_serving.pt");
        Path logPath = projectRoot.resolve("runtime-logs").resolve("training-" + jobNo + ".log");
        Path checkpointPath = checkpointDir.resolve("fixed_split_run_01_best.pt");

        ModelVersionEntity modelVersion = new ModelVersionEntity();
        modelVersion.setModelName("传播结构模型-" + datasetConfig.languageDisplay());
        modelVersion.setVersionCode(jobNo);
        modelVersion.setAlgorithmType("GCAN");
        modelVersion.setLanguageCode(datasetConfig.languageCode());
        modelVersion.setDatasetName(datasetConfig.datasetName());
        modelVersion.setArtifactPath(artifactPath.toString());
        modelVersion.setCheckpointPath(checkpointPath.toString());
        modelVersion.setConfigJson(toJson(Map.of(
                "epochs", epochs,
                "min_diffusion_size", minDiffusionSize,
                "job_no", jobNo,
                "dataset_key", datasetConfig.datasetKey(),
                "dataset_name", datasetConfig.datasetName(),
                "language_code", datasetConfig.languageCode(),
                "project_data_dir", datasetConfig.projectDataDir().toString(),
                "label_file", datasetConfig.labelFile()
        )));
        modelVersion.setStatus("TRAINING");
        modelVersion.setCurrentFlag(Boolean.FALSE);
        modelVersion.setCreatedBy(currentUser.userId());
        PersistenceCallbackSupport.insert(modelVersionMapper, modelVersion);

        TrainingJobEntity job = new TrainingJobEntity();
        job.setJobNo(jobNo);
        job.setJobName(request.jobName().trim());
        job.setModelVersionId(modelVersion.getId());
        job.setDatasetName(datasetConfig.datasetName());
        job.setLanguageCode(datasetConfig.languageCode());
        job.setDatasetVersion(datasetConfig.datasetKey());
        job.setHyperParamsJson(toJson(Map.of(
                "epochs", epochs,
                "min_diffusion_size", minDiffusionSize,
                "dataset_key", datasetConfig.datasetKey(),
                "language_code", datasetConfig.languageCode()
        )));
        job.setStatus("RUNNING");
        job.setStartedBy(currentUser.userId());
        job.setStartedAt(LocalDateTime.now());
        job.setCheckpointPath(checkpointPath.toString());
        job.setReportPath(reportDir.toString());
        job.setLogPath(logPath.toString());
        PersistenceCallbackSupport.insert(trainingJobMapper, job);

        final Long jobId = job.getId();
        final Long modelVersionId = modelVersion.getId();
        executorService.submit(
                () -> executeTraining(
                        jobId,
                        modelVersionId,
                        pythonExecutable,
                        projectRoot,
                        checkpointDir,
                        reportDir,
                        artifactPath,
                        logPath,
                        epochs,
                        minDiffusionSize,
                        datasetConfig
                )
        );
        return job;
    }

    @PreDestroy
    public void shutdownExecutor() {
        executorService.shutdownNow();
    }

    private void executeTraining(
            Long jobId,
            Long modelVersionId,
            Path pythonExecutable,
            Path projectRoot,
            Path checkpointDir,
            Path reportDir,
            Path artifactPath,
            Path logPath,
            int epochs,
            int minDiffusionSize,
            TrainingDatasetConfig datasetConfig
    ) {
        try {
            Files.createDirectories(checkpointDir);
            Files.createDirectories(reportDir);
            Files.createDirectories(artifactPath.getParent());
            Files.createDirectories(logPath.getParent());
            appendLogLine(logPath, "训练任务已创建");

            if (datasetConfig.prepareWeibo()) {
                appendLogLine(logPath, "数据集准备已开始");
                int prepareExitCode = runProcess(
                        pythonExecutable,
                        projectRoot,
                        logPath,
                        Map.of(),
                        "scripts/prepare_weibo_dataset.py",
                        "--weibo-dir", projectRoot.resolve("project-data").resolve("weibo").toString(),
                        "--output-dir", datasetConfig.projectDataDir().toString()
                );
                if (prepareExitCode != 0) {
                    appendLogLine(logPath, "数据集准备失败");
                    markFailure(jobId, modelVersionId);
                    return;
                }
                appendLogLine(logPath, "数据集准备已完成");
            }

        Map<String, String> trainingEnv = new LinkedHashMap<>();
        trainingEnv.put("PYTHONUNBUFFERED", "1");
        trainingEnv.put("PYTHONIOENCODING", "utf-8");
        trainingEnv.put("GCAN_NUM_EPOCHS", String.valueOf(epochs));
            trainingEnv.put("GCAN_NUM_RUNS", "1");
            trainingEnv.put("GCAN_DISABLE_TQDM", "1");
            trainingEnv.put("GCAN_CHECKPOINT_DIR", checkpointDir.toString());
            trainingEnv.put("GCAN_REPORT_DIR", reportDir.toString());
            trainingEnv.put("GCAN_MIN_DIFFUSION_SIZE", String.valueOf(minDiffusionSize));
            trainingEnv.put("GCAN_MODEL_LANGUAGE", datasetConfig.languageCode());
            trainingEnv.put("GCAN_PROJECT_DATA_DIR", datasetConfig.projectDataDir().toString());
            trainingEnv.put("GCAN_TRAIN_FILE", datasetConfig.trainFile());
            trainingEnv.put("GCAN_DEV_FILE", datasetConfig.devFile());
            trainingEnv.put("GCAN_TEST_FILE", datasetConfig.testFile());
            trainingEnv.put("GCAN_LABEL_FILE", datasetConfig.labelFile());
            trainingEnv.put("GCAN_TEXT_ENCODER_TYPE", "bert");
            trainingEnv.put("GCAN_BERT_MODEL_NAME", datasetConfig.bertModelName());
            trainingEnv.put("GCAN_DATASET_NAME", datasetConfig.datasetName());

            appendLogLine(logPath, "模型训练已开始");
            int trainingExitCode = runProcess(
                    pythonExecutable,
                    projectRoot,
                    logPath,
                    trainingEnv,
                    "main.py"
            );
            if (trainingExitCode != 0) {
                appendLogLine(logPath, "模型训练进程失败");
                markFailure(jobId, modelVersionId);
                return;
            }

            appendLogLine(logPath, "推理模型导出已开始");
            int exportExitCode = runProcess(
                    pythonExecutable,
                    projectRoot,
                    logPath,
                    Map.of(),
                    "scripts/export_serving_artifact.py",
                    "--checkpoint", checkpointDir.resolve("fixed_split_run_01_best.pt").toString(),
                    "--output", artifactPath.toString(),
                    "--project-data-dir", datasetConfig.projectDataDir().toString(),
                    "--train-file", datasetConfig.trainFile(),
                    "--dev-file", datasetConfig.devFile(),
                    "--test-file", datasetConfig.testFile(),
                    "--label-file", datasetConfig.labelFile(),
                    "--min-diffusion-size", String.valueOf(minDiffusionSize),
                    "--model-language", datasetConfig.languageCode(),
                    "--dataset-name", datasetConfig.datasetName()
            );

            if (exportExitCode != 0) {
                appendLogLine(logPath, "推理模型导出失败");
                markFailure(jobId, modelVersionId);
                return;
            }

            TrainingJobEntity job = trainingJobMapper.selectById(jobId);
            if (job == null) {
                throw new IllegalStateException("训练任务不存在：" + jobId);
            }
            job.setStatus("SUCCESS");
            job.setEndedAt(LocalDateTime.now());
            PersistenceCallbackSupport.updateById(trainingJobMapper, job);

            ModelVersionEntity modelVersion = modelVersionMapper.selectById(modelVersionId);
            if (modelVersion == null) {
                throw new IllegalStateException("模型版本不存在：" + modelVersionId);
            }
            if ("ARCHIVED".equalsIgnoreCase(modelVersion.getStatus())) {
                appendLogLine(logPath, "训练完成前模型版本已删除");
                return;
            }
            modelVersion.setStatus("AVAILABLE");
            modelVersion.setArtifactPath(artifactPath.toString());
            modelVersion.setCheckpointPath(checkpointDir.resolve("fixed_split_run_01_best.pt").toString());
            PersistenceCallbackSupport.updateById(modelVersionMapper, modelVersion);
            appendLogLine(logPath, "模型训练已完成");
        } catch (Exception ex) {
            appendLogLine(logPath, "模型训练失败：" + ex.getMessage());
            markFailure(jobId, modelVersionId);
        }
    }

    private void markFailure(Long jobId, Long modelVersionId) {
        TrainingJobEntity job = trainingJobMapper.selectById(jobId);
        if (job != null) {
            job.setStatus("FAILED");
            job.setEndedAt(LocalDateTime.now());
            PersistenceCallbackSupport.updateById(trainingJobMapper, job);
        }
        ModelVersionEntity modelVersion = modelVersionMapper.selectById(modelVersionId);
        if (modelVersion != null) {
            if ("ARCHIVED".equalsIgnoreCase(modelVersion.getStatus())) {
                return;
            }
            modelVersion.setStatus("OFFLINE");
            PersistenceCallbackSupport.updateById(modelVersionMapper, modelVersion);
        }
    }

    private int runProcess(
            Path pythonExecutable,
            Path projectRoot,
            Path logPath,
            Map<String, String> environmentVariables,
            String... arguments
    ) throws Exception {
        String[] command = new String[arguments.length + 2];
        command[0] = pythonExecutable.toString();
        command[1] = "-u";
        System.arraycopy(arguments, 0, command, 2, arguments.length);

        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.directory(projectRoot.toFile());
        processBuilder.redirectErrorStream(true);
        processBuilder.redirectOutput(ProcessBuilder.Redirect.appendTo(logPath.toFile()));
        processBuilder.environment().put("PYTHONUNBUFFERED", "1");
        processBuilder.environment().put("PYTHONIOENCODING", "utf-8");
        processBuilder.environment().putAll(environmentVariables);

        Process process = processBuilder.start();
        return process.waitFor();
    }

    private Path resolveProjectRoot() {
        Path configuredRoot = Paths.get(adminProperties.getTraining().getProjectRoot()).toAbsolutePath().normalize();
        if (isGcanProjectRoot(configuredRoot)) {
            return configuredRoot;
        }

        Path workingDirectory = Paths.get("").toAbsolutePath().normalize();
        Path[] candidates = new Path[] {
                workingDirectory,
                workingDirectory.getParent(),
                configuredRoot.getParent()
        };

        for (Path candidate : candidates) {
            if (candidate != null && isGcanProjectRoot(candidate.normalize())) {
                return candidate.normalize();
            }
        }

        throw new ApiStatusException(
                HttpStatus.BAD_REQUEST,
                "未找到模型项目根目录，请将 ADMIN_TRAIN_PROJECT_ROOT 配置到包含 main.py 和 project-data 的目录"
        );
    }

    private Path resolveAgainstProjectRoot(Path projectRoot, String rawPath) {
        Path path = Paths.get(rawPath);
        return path.isAbsolute() ? path.normalize() : projectRoot.resolve(path).normalize();
    }

    private boolean isGcanProjectRoot(Path path) {
        return path != null
                && Files.isRegularFile(path.resolve("main.py"))
                && Files.isDirectory(path.resolve("project-data"));
    }

    private String generateBusinessNo(String prefix) {
        return prefix + "_" + LocalDateTime.now().format(NUMBER_FORMATTER) + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private TrainingDatasetConfig resolveDatasetConfig(Path projectRoot, String datasetKey) {
        String normalizedKey = datasetKey == null || datasetKey.isBlank() ? DATASET_EN : datasetKey.trim().toUpperCase();
        return switch (normalizedKey) {
            case DATASET_ZH -> new TrainingDatasetConfig(
                    DATASET_ZH,
                    "WEIBO_FIXED_SPLIT",
                    "zh",
                    projectRoot.resolve("project-data").resolve("weibo").resolve("processed"),
                    "train.data.jsonl",
                    "dev.data.jsonl",
                    "test.data.jsonl",
                    "label.json",
                    "bert-base-chinese",
                    true
            );
            case DATASET_EN -> new TrainingDatasetConfig(
                    DATASET_EN,
                    "PHEME_FIXED_SPLIT",
                    "en",
                    projectRoot.resolve("project-data"),
                    "train.data.jsonl",
                    "dev.data.jsonl",
                    "test.data.jsonl",
                    "PHEME_label.json",
                    "bert-base-uncased",
                    false
            );
            default -> throw new ApiStatusException(HttpStatus.BAD_REQUEST, "不支持的训练数据集：" + datasetKey);
        };
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("训练元数据序列化失败", ex);
        }
    }

    private void appendLogLine(Path logPath, String line) {
        try {
            Files.writeString(
                    logPath,
                    line + System.lineSeparator(),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND
            );
        } catch (IOException ignored) {
        }
    }

    private record TrainingDatasetConfig(
            String datasetKey,
            String datasetName,
            String languageCode,
            Path projectDataDir,
            String trainFile,
            String devFile,
            String testFile,
            String labelFile,
            String bertModelName,
            boolean prepareWeibo
    ) {
        private String languageDisplay() {
            if ("zh".equalsIgnoreCase(languageCode)) {
                return "中文";
            }
            if ("en".equalsIgnoreCase(languageCode)) {
                return "英文";
            }
            return "通用";
        }
    }
}
