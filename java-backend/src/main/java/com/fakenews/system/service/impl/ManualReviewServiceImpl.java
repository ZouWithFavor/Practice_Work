package com.fakenews.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fakenews.system.dto.AdminManualReviewCompleteRequest;
import com.fakenews.system.dto.ManualReviewApplyRequest;
import com.fakenews.system.dto.ManualReviewRequestResponse;
import com.fakenews.system.entity.DetectResultEntity;
import com.fakenews.system.entity.DetectTaskEntity;
import com.fakenews.system.entity.ManualReviewRecordEntity;
import com.fakenews.system.entity.ManualReviewRequestEntity;
import com.fakenews.system.entity.NewsEventEntity;
import com.fakenews.system.entity.SysUserEntity;
import com.fakenews.system.error.ApiStatusException;
import com.fakenews.system.mapper.DetectResultMapper;
import com.fakenews.system.mapper.DetectTaskMapper;
import com.fakenews.system.mapper.ManualReviewRecordMapper;
import com.fakenews.system.mapper.ManualReviewRequestMapper;
import com.fakenews.system.mapper.NewsEventMapper;
import com.fakenews.system.mapper.SysUserMapper;
import com.fakenews.system.service.AccessControlService;
import com.fakenews.system.service.ManualReviewService;
import com.fakenews.system.service.OperationLogService;
import com.fakenews.system.support.CurrentUserHolder;
import com.fakenews.system.support.MapperQuerySupport;
import com.fakenews.system.support.PersistenceCallbackSupport;
import com.fakenews.system.support.PresentationTextSupport;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.stream.Collectors;

@Service
public class ManualReviewServiceImpl implements ManualReviewService {

    private static final Set<String> ACTIVE_STATUSES = Set.of("PENDING", "ASSIGNED", "IN_REVIEW");
    private static final Set<String> ALL_STATUSES = Set.of("PENDING", "ASSIGNED", "IN_REVIEW", "FINISHED", "REJECTED");
    private static final Set<String> ADMIN_ROLES = Set.of("ADMIN", "SUPER_ADMIN");
    private static final Set<String> FINAL_LABELS = Set.of("rumour", "non-rumour");

    private final AccessControlService accessControlService;
    private final ManualReviewRequestMapper manualReviewRequestMapper;
    private final ManualReviewRecordMapper manualReviewRecordMapper;
    private final DetectResultMapper detectResultMapper;
    private final DetectTaskMapper detectTaskMapper;
    private final NewsEventMapper newsEventMapper;
    private final SysUserMapper sysUserMapper;
    private final OperationLogService operationLogService;

    public ManualReviewServiceImpl(
            AccessControlService accessControlService,
            ManualReviewRequestMapper manualReviewRequestMapper,
            ManualReviewRecordMapper manualReviewRecordMapper,
            DetectResultMapper detectResultMapper,
            DetectTaskMapper detectTaskMapper,
            NewsEventMapper newsEventMapper,
            SysUserMapper sysUserMapper,
            OperationLogService operationLogService
    ) {
        this.accessControlService = accessControlService;
        this.manualReviewRequestMapper = manualReviewRequestMapper;
        this.manualReviewRecordMapper = manualReviewRecordMapper;
        this.detectResultMapper = detectResultMapper;
        this.detectTaskMapper = detectTaskMapper;
        this.newsEventMapper = newsEventMapper;
        this.sysUserMapper = sysUserMapper;
        this.operationLogService = operationLogService;
    }

    @Transactional
    public void createAutomaticReviewRequest(Long resultId, Long applicantUserId, String applyReason) {
        if (resultId == null) {
            return;
        }

        DetectResultEntity result = detectResultMapper.selectById(resultId);
        if (result == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "Detection result does not exist.");
        }
        NewsEventEntity event = newsEventMapper.selectById(result.getEventId());
        if (event == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "Event does not exist.");
        }

        Long effectiveApplicantUserId = applicantUserId != null ? applicantUserId : event.getCreatorUserId();
        if (effectiveApplicantUserId == null) {
            return;
        }

        if (existsActiveReviewRequest(event.getId())) {
            updateEventStatus(event.getId(), "REVIEWING");
            return;
        }

        ManualReviewRequestEntity entity = new ManualReviewRequestEntity();
        entity.setEventId(event.getId());
        entity.setResultId(result.getId());
        entity.setApplicantUserId(effectiveApplicantUserId);
        entity.setApplyReason(resolveAutomaticApplyReason(applyReason, result));
        entity.setStatus("PENDING");
        PersistenceCallbackSupport.insert(manualReviewRequestMapper, entity);

        updateEventStatus(event.getId(), "REVIEWING");
        saveRecord(entity.getId(), effectiveApplicantUserId, "AUTO_CREATE", entity.getApplyReason(), null, entity.getStatus());

        operationLogService.logSuccess(
                "MANUAL_REVIEW",
                "AUTO_CREATE_REVIEW_REQUEST",
                "MANUAL_REVIEW_REQUEST",
                String.valueOf(entity.getId()),
                Map.of("resultId", resultId)
        );
    }

    @Transactional
    public ManualReviewRequestResponse createReviewRequest(ManualReviewApplyRequest request) {
        CurrentUserHolder.CurrentUser currentUser = accessControlService.requireCurrentUser();

        DetectResultEntity result = detectResultMapper.selectById(request.resultId());
        if (result == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "Detection result does not exist.");
        }
        NewsEventEntity event = newsEventMapper.selectById(result.getEventId());
        if (event == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "Event does not exist.");
        }
        DetectTaskEntity task = detectTaskMapper.selectById(result.getTaskId());
        if (task == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "Detection task does not exist.");
        }

        validateUserCanApply(currentUser, event, task);

        if (existsActiveReviewRequest(event.getId())) {
            throw new ApiStatusException(HttpStatus.CONFLICT, "This event already has a manual review request in progress.");
        }

        ManualReviewRequestEntity entity = new ManualReviewRequestEntity();
        entity.setEventId(event.getId());
        entity.setResultId(result.getId());
        entity.setApplicantUserId(currentUser.userId());
        entity.setApplyReason(resolveApplyReason(request.applyReason(), result));
        entity.setStatus("PENDING");
        PersistenceCallbackSupport.insert(manualReviewRequestMapper, entity);

        updateEventStatus(event.getId(), "REVIEWING");
        saveRecord(entity.getId(), currentUser.userId(), "COMMENT", entity.getApplyReason(), null, entity.getStatus());

        operationLogService.logSuccess(
                "MANUAL_REVIEW",
                "CREATE_REVIEW_REQUEST",
                "MANUAL_REVIEW_REQUEST",
                String.valueOf(entity.getId()),
                request
        );
        return toResponses(List.of(entity)).get(0);
    }

    @Transactional(readOnly = true)
    public List<ManualReviewRequestResponse> listMyReviewRequests(String eventCode) {
        CurrentUserHolder.CurrentUser currentUser = accessControlService.requireCurrentUser();
        Long eventIdFilter = resolveEventId(eventCode);
        if (StringUtils.hasText(eventCode) && eventIdFilter == null) {
            return List.of();
        }

        return toResponses(
                manualReviewRequestMapper.selectList(
                                new QueryWrapper<ManualReviewRequestEntity>()
                                        .eq("applicant_user_id", currentUser.userId())
                                        .orderByDesc("applied_at")
                                        .last("limit 50")
                        ).stream()
                        .filter(item -> eventIdFilter == null || Objects.equals(item.getEventId(), eventIdFilter))
                        .sorted(Comparator.comparing(ManualReviewRequestEntity::getAppliedAt).reversed())
                        .toList()
        );
    }

    @Transactional(readOnly = true)
    public List<ManualReviewRequestResponse> listAdminReviewRequests(String status, boolean mineOnly) {
        CurrentUserHolder.CurrentUser currentAdmin = accessControlService.requireAdmin();
        String normalizedStatus = normalizeStatus(status);

        return toResponses(
                manualReviewRequestMapper.selectList(
                                new QueryWrapper<ManualReviewRequestEntity>()
                                        .orderByDesc("applied_at")
                                        .last("limit 100")
                        ).stream()
                        .filter(item -> normalizedStatus == null || normalizedStatus.equals(item.getStatus()))
                        .filter(item -> !mineOnly || Objects.equals(item.getAssignedAdminId(), currentAdmin.userId()))
                        .toList()
        );
    }

    @Transactional
    public ManualReviewRequestResponse claimReviewRequest(Long reviewRequestId) {
        CurrentUserHolder.CurrentUser currentAdmin = accessControlService.requireAdmin();
        ManualReviewRequestEntity entity = manualReviewRequestMapper.selectById(reviewRequestId);
        if (entity == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "Manual review request does not exist.");
        }

        if ("FINISHED".equals(entity.getStatus())) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "This manual review request has already been completed.");
        }
        if (entity.getAssignedAdminId() != null && !Objects.equals(entity.getAssignedAdminId(), currentAdmin.userId())) {
            throw new ApiStatusException(HttpStatus.CONFLICT, "This request has already been claimed by another administrator.");
        }

        String beforeStatus = entity.getStatus();
        entity.setAssignedAdminId(currentAdmin.userId());
        if (entity.getAssignedAt() == null) {
            entity.setAssignedAt(LocalDateTime.now());
        }
        entity.setStatus("IN_REVIEW");
        PersistenceCallbackSupport.updateById(manualReviewRequestMapper, entity);

        updateEventStatus(entity.getEventId(), "REVIEWING");
        saveRecord(entity.getId(), currentAdmin.userId(), "CLAIM", null, beforeStatus, entity.getStatus());

        operationLogService.logSuccess(
                "MANUAL_REVIEW",
                "CLAIM_REVIEW_REQUEST",
                "MANUAL_REVIEW_REQUEST",
                String.valueOf(entity.getId()),
                Map.of("reviewRequestId", reviewRequestId)
        );
        return toResponses(List.of(entity)).get(0);
    }

    @Transactional
    public ManualReviewRequestResponse completeReviewRequest(Long reviewRequestId, AdminManualReviewCompleteRequest request) {
        CurrentUserHolder.CurrentUser currentAdmin = accessControlService.requireAdmin();
        ManualReviewRequestEntity entity = manualReviewRequestMapper.selectById(reviewRequestId);
        if (entity == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "Manual review request does not exist.");
        }
        DetectResultEntity result = detectResultMapper.selectById(entity.getResultId());
        if (result == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "Detection result does not exist.");
        }

        if ("FINISHED".equals(entity.getStatus())) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "This manual review request has already been completed.");
        }
        if (entity.getAssignedAdminId() != null && !Objects.equals(entity.getAssignedAdminId(), currentAdmin.userId())) {
            throw new ApiStatusException(HttpStatus.CONFLICT, "This request has already been assigned to another administrator.");
        }

        String beforeStatus = entity.getStatus();
        String finalLabel = normalizeFinalLabel(request.finalLabel());
        String finalComment = normalizeRequiredText(request.finalComment(), "Final review comment is required.");

        if (entity.getAssignedAdminId() == null) {
            entity.setAssignedAdminId(currentAdmin.userId());
        }
        if (entity.getAssignedAt() == null) {
            entity.setAssignedAt(LocalDateTime.now());
        }
        entity.setStatus("FINISHED");
        entity.setFinishedAt(LocalDateTime.now());
        entity.setFinalLabel(finalLabel);
        entity.setFinalComment(finalComment);
        PersistenceCallbackSupport.updateById(manualReviewRequestMapper, entity);

        updateEventStatus(entity.getEventId(), "CLOSED");
        saveRecord(
                entity.getId(),
                currentAdmin.userId(),
                Objects.equals(normalizeLabel(result.getLabel()), finalLabel) ? "APPROVE" : "REJECT",
                finalComment,
                beforeStatus,
                entity.getStatus()
        );

        operationLogService.logSuccess(
                "MANUAL_REVIEW",
                "COMPLETE_REVIEW_REQUEST",
                "MANUAL_REVIEW_REQUEST",
                String.valueOf(entity.getId()),
                request
        );
        return toResponses(List.of(entity)).get(0);
    }

    private void validateUserCanApply(
            CurrentUserHolder.CurrentUser currentUser,
            NewsEventEntity event,
            DetectTaskEntity task
    ) {
        boolean owner = Objects.equals(event.getCreatorUserId(), currentUser.userId())
                || Objects.equals(task.getSubmitterUserId(), currentUser.userId());
        boolean admin = accessControlService.hasAnyRole(currentUser, ADMIN_ROLES.toArray(String[]::new));
        if (!owner && !admin) {
            throw new ApiStatusException(HttpStatus.FORBIDDEN, "You can only request manual review for your own detection results.");
        }
    }

    private void updateEventStatus(Long eventId, String status) {
        NewsEventEntity event = newsEventMapper.selectById(eventId);
        if (event != null) {
            event.setEventStatus(status);
            PersistenceCallbackSupport.updateById(newsEventMapper, event);
        }
    }

    private void saveRecord(
            Long reviewRequestId,
            Long reviewerUserId,
            String actionType,
            String actionContent,
            String beforeStatus,
            String afterStatus
    ) {
        ManualReviewRecordEntity record = new ManualReviewRecordEntity();
        record.setReviewRequestId(reviewRequestId);
        record.setReviewerUserId(reviewerUserId);
        record.setActionType(actionType);
        record.setActionContent(truncate(actionContent, 1000));
        record.setBeforeStatus(beforeStatus);
        record.setAfterStatus(afterStatus);
        PersistenceCallbackSupport.insert(manualReviewRecordMapper, record);
    }

    private List<ManualReviewRequestResponse> toResponses(List<ManualReviewRequestEntity> requests) {
        if (requests.isEmpty()) {
            return List.of();
        }

        Map<Long, NewsEventEntity> eventsById = PersistenceCallbackSupport.selectBatchIds(
                        newsEventMapper,
                        requests.stream()
                                .map(ManualReviewRequestEntity::getEventId)
                                .distinct()
                                .toList()
                ).stream()
                .collect(Collectors.toMap(NewsEventEntity::getId, Function.identity()));
        Map<Long, DetectResultEntity> resultsById = PersistenceCallbackSupport.selectBatchIds(
                        detectResultMapper,
                        requests.stream()
                                .map(ManualReviewRequestEntity::getResultId)
                                .distinct()
                                .toList()
                ).stream()
                .collect(Collectors.toMap(DetectResultEntity::getId, Function.identity()));
        Map<Long, SysUserEntity> usersById = PersistenceCallbackSupport.selectBatchIds(
                        sysUserMapper,
                        requests.stream()
                                .flatMap(item -> Stream.of(item.getApplicantUserId(), item.getAssignedAdminId()))
                                .filter(Objects::nonNull)
                                .distinct()
                                .toList()
                ).stream()
                .collect(Collectors.toMap(SysUserEntity::getId, Function.identity()));

        return requests.stream()
                .sorted(Comparator.comparing(ManualReviewRequestEntity::getAppliedAt).reversed())
                .map(item -> toResponse(item, eventsById, resultsById, usersById))
                .toList();
    }

    private ManualReviewRequestResponse toResponse(
            ManualReviewRequestEntity item,
            Map<Long, NewsEventEntity> eventsById,
            Map<Long, DetectResultEntity> resultsById,
            Map<Long, SysUserEntity> usersById
    ) {
        NewsEventEntity event = eventsById.get(item.getEventId());
        DetectResultEntity result = resultsById.get(item.getResultId());
        SysUserEntity applicant = usersById.get(item.getApplicantUserId());
        SysUserEntity assignedAdmin = item.getAssignedAdminId() == null ? null : usersById.get(item.getAssignedAdminId());

        return new ManualReviewRequestResponse(
                item.getId(),
                item.getEventId(),
                event == null ? null : event.getEventCode(),
                event == null ? null : event.getTitle(),
                event == null ? null : event.getSourceSummary(),
                item.getResultId(),
                result == null ? null : result.getLabel(),
                PresentationTextSupport.labelDisplay(result == null ? null : result.getLabel()),
                result == null ? null : toDouble(result.getConfidence()),
                result != null && Boolean.TRUE.equals(result.getNeedManualReview()),
                result == null ? null : result.getManualReviewReason(),
                item.getApplicantUserId(),
                resolveDisplayName(item.getApplicantUserId(), applicant),
                item.getApplyReason(),
                item.getStatus(),
                PresentationTextSupport.reviewStatusDisplay(
                        item.getStatus(),
                        result != null && Boolean.TRUE.equals(result.getNeedManualReview())
                ),
                item.getAssignedAdminId(),
                resolveDisplayName(item.getAssignedAdminId(), assignedAdmin),
                item.getAppliedAt(),
                item.getAssignedAt(),
                item.getFinishedAt(),
                item.getFinalLabel(),
                PresentationTextSupport.labelDisplay(item.getFinalLabel()),
                item.getFinalComment()
        );
    }

    private Long resolveEventId(String eventCode) {
        if (!StringUtils.hasText(eventCode)) {
            return null;
        }
        NewsEventEntity event = MapperQuerySupport.selectFirst(
                newsEventMapper,
                new QueryWrapper<NewsEventEntity>().eq("event_code", eventCode.trim())
        );
        return event == null ? null : event.getId();
    }

    private String normalizeStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!ALL_STATUSES.contains(normalized)) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "Unsupported manual review status: " + normalized);
        }
        return normalized;
    }

    private String normalizeFinalLabel(String label) {
        String normalized = normalizeRequiredText(label, "Final review label is required.").toLowerCase(Locale.ROOT);
        if (!FINAL_LABELS.contains(normalized)) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, "Final review label must be rumour or non-rumour.");
        }
        return normalized;
    }

    private String normalizeLabel(String label) {
        if (!StringUtils.hasText(label)) {
            return null;
        }
        return label.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeRequiredText(String value, String message) {
        String normalized = normalizeOptionalText(value);
        if (!StringUtils.hasText(normalized)) {
            throw new ApiStatusException(HttpStatus.BAD_REQUEST, message);
        }
        return normalized;
    }

    private String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private String resolveApplyReason(String applyReason, DetectResultEntity result) {
        String normalized = normalizeOptionalText(applyReason);
        if (StringUtils.hasText(normalized)) {
            return truncate(normalized, 500);
        }
        if (StringUtils.hasText(result.getManualReviewReason())) {
            return truncate(result.getManualReviewReason(), 500);
        }
        return "User requested manual review for the current detection result.";
    }

    private String resolveAutomaticApplyReason(String applyReason, DetectResultEntity result) {
        String normalized = normalizeOptionalText(applyReason);
        if (StringUtils.hasText(normalized)) {
            return truncate("System auto-routed this result to manual review: " + normalized, 500);
        }
        if (StringUtils.hasText(result.getManualReviewReason())) {
            return truncate("System auto-routed this result to manual review: " + result.getManualReviewReason(), 500);
        }
        return "System auto-routed this detection result to manual review due to low confidence.";
    }

    private String resolveDisplayName(Long userId, SysUserEntity user) {
        if (userId == null) {
            return null;
        }
        if (user == null) {
            return "User#" + userId;
        }
        return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }

    private Double toDouble(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private boolean existsActiveReviewRequest(Long eventId) {
        return MapperQuerySupport.exists(
                manualReviewRequestMapper,
                new QueryWrapper<ManualReviewRequestEntity>()
                        .eq("event_id", eventId)
                        .in("status", ACTIVE_STATUSES)
        );
    }
}
