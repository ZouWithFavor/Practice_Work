package com.fakenews.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fakenews.system.config.StorageProperties;
import com.fakenews.system.entity.DetectTaskEntity;
import com.fakenews.system.entity.OperationLogEntity;
import com.fakenews.system.entity.SysCaptchaEntity;
import com.fakenews.system.entity.SysLoginSessionEntity;
import com.fakenews.system.mapper.DetectTaskMapper;
import com.fakenews.system.mapper.OperationLogMapper;
import com.fakenews.system.mapper.SysCaptchaMapper;
import com.fakenews.system.mapper.SysLoginSessionMapper;
import com.fakenews.system.service.DetectionHistoryService;
import com.fakenews.system.service.StorageCleanupService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class StorageCleanupServiceImpl implements StorageCleanupService {

    private static final int DETECTION_HISTORY_CLEANUP_BATCH_SIZE = 200;

    private final StorageProperties storageProperties;
    private final DetectionHistoryService detectionHistoryService;
    private final DetectTaskMapper detectTaskMapper;
    private final SysCaptchaMapper sysCaptchaMapper;
    private final SysLoginSessionMapper sysLoginSessionMapper;
    private final OperationLogMapper operationLogMapper;

    public StorageCleanupServiceImpl(
            StorageProperties storageProperties,
            DetectionHistoryService detectionHistoryService,
            DetectTaskMapper detectTaskMapper,
            SysCaptchaMapper sysCaptchaMapper,
            SysLoginSessionMapper sysLoginSessionMapper,
            OperationLogMapper operationLogMapper
    ) {
        this.storageProperties = storageProperties;
        this.detectionHistoryService = detectionHistoryService;
        this.detectTaskMapper = detectTaskMapper;
        this.sysCaptchaMapper = sysCaptchaMapper;
        this.sysLoginSessionMapper = sysLoginSessionMapper;
        this.operationLogMapper = operationLogMapper;
    }

    @Scheduled(cron = "${storage.cleanup-cron:0 15 3 * * *}")
    public void cleanupExpiredRecords() {
        if (!storageProperties.isCleanupEnabled()) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        cleanupExpiredDetectionHistory(now);
        sysCaptchaMapper.delete(new QueryWrapper<SysCaptchaEntity>()
                .lt("expire_at", now.minus(storageProperties.getCaptchaRetention())));
        sysLoginSessionMapper.delete(new QueryWrapper<SysLoginSessionEntity>()
                .lt("expire_at", now.minus(storageProperties.getSessionRetention())));
        operationLogMapper.delete(new QueryWrapper<OperationLogEntity>()
                .lt("created_at", now.minus(storageProperties.getOperationLogRetention())));
    }

    private void cleanupExpiredDetectionHistory(LocalDateTime now) {
        LocalDateTime cutoff = now.minus(storageProperties.getDetectionHistoryRetention());
        while (true) {
            List<Long> taskIds = detectTaskMapper.selectList(
                    new QueryWrapper<DetectTaskEntity>()
                            .select("id")
                            .isNotNull("finished_at")
                            .lt("finished_at", cutoff)
                            .orderByAsc("finished_at")
                            .orderByAsc("id")
                            .last("limit " + DETECTION_HISTORY_CLEANUP_BATCH_SIZE)
            ).stream()
                    .map(DetectTaskEntity::getId)
                    .filter(id -> id != null)
                    .toList();

            if (taskIds.isEmpty()) {
                return;
            }

            for (Long taskId : taskIds) {
                detectionHistoryService.cleanupDetectionHistory(taskId);
            }
        }
    }
}
