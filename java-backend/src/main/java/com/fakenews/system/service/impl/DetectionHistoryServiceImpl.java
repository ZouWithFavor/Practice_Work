package com.fakenews.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fakenews.system.dto.DetectionHistoryDetailResponse;
import com.fakenews.system.dto.DetectionHistorySummaryResponse;
import com.fakenews.system.dto.ExplanationResponse;
import com.fakenews.system.dto.NodeAttention;
import com.fakenews.system.dto.PostRequest;
import com.fakenews.system.dto.PredictionRequest;
import com.fakenews.system.dto.PredictionResponse;
import com.fakenews.system.dto.ProjectionPoint;
import com.fakenews.system.dto.PropagationGraph;
import com.fakenews.system.dto.PropagationGraphEdge;
import com.fakenews.system.dto.PropagationGraphNode;
import com.fakenews.system.dto.TokenAttention;
import com.fakenews.system.dto.UserRequest;
import com.fakenews.system.entity.DetectResultEntity;
import com.fakenews.system.entity.DetectTaskEntity;
import com.fakenews.system.entity.EventPostEntity;
import com.fakenews.system.entity.ManualReviewRecordEntity;
import com.fakenews.system.entity.ManualReviewRequestEntity;
import com.fakenews.system.entity.ModelVersionEntity;
import com.fakenews.system.entity.NewsEventEntity;
import com.fakenews.system.entity.PostUserProfileEntity;
import com.fakenews.system.entity.ResultExplainNodeEntity;
import com.fakenews.system.entity.ResultExplainTokenEntity;
import com.fakenews.system.entity.SocialAccountEntity;
import com.fakenews.system.entity.SysUserEntity;
import com.fakenews.system.error.ApiStatusException;
import com.fakenews.system.mapper.DetectResultMapper;
import com.fakenews.system.mapper.DetectTaskMapper;
import com.fakenews.system.mapper.EventPostMapper;
import com.fakenews.system.mapper.ManualReviewRecordMapper;
import com.fakenews.system.mapper.ManualReviewRequestMapper;
import com.fakenews.system.mapper.ModelVersionMapper;
import com.fakenews.system.mapper.NewsEventMapper;
import com.fakenews.system.mapper.PostUserProfileMapper;
import com.fakenews.system.mapper.ResultExplainNodeMapper;
import com.fakenews.system.mapper.ResultExplainTokenMapper;
import com.fakenews.system.mapper.ResultGraphEdgeMapper;
import com.fakenews.system.mapper.SocialAccountMapper;
import com.fakenews.system.mapper.SysUserMapper;
import com.fakenews.system.service.AccessControlService;
import com.fakenews.system.service.DetectionHistoryService;
import com.fakenews.system.support.MapperQuerySupport;
import com.fakenews.system.support.PersistenceCallbackSupport;
import com.fakenews.system.support.PresentationTextSupport;
import com.fakenews.system.support.CurrentUserHolder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DetectionHistoryServiceImpl implements DetectionHistoryService {

    private static final String SCOPE_ALL = "all";
    private static final int HISTORY_LIMIT = 100;
    private static final DateTimeFormatter FALLBACK_DATE_TIME_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final AccessControlService accessControlService;
    private final DetectTaskMapper detectTaskMapper;
    private final DetectResultMapper detectResultMapper;
    private final NewsEventMapper newsEventMapper;
    private final EventPostMapper eventPostMapper;
    private final SocialAccountMapper socialAccountMapper;
    private final PostUserProfileMapper postUserProfileMapper;
    private final SysUserMapper sysUserMapper;
    private final ManualReviewRequestMapper manualReviewRequestMapper;
    private final ManualReviewRecordMapper manualReviewRecordMapper;
    private final ResultExplainTokenMapper resultExplainTokenMapper;
    private final ResultExplainNodeMapper resultExplainNodeMapper;
    private final ResultGraphEdgeMapper resultGraphEdgeMapper;
    private final ModelVersionMapper modelVersionMapper;
    private final ObjectMapper objectMapper;

    public DetectionHistoryServiceImpl(
            AccessControlService accessControlService,
            DetectTaskMapper detectTaskMapper,
            DetectResultMapper detectResultMapper,
            NewsEventMapper newsEventMapper,
            EventPostMapper eventPostMapper,
            SocialAccountMapper socialAccountMapper,
            PostUserProfileMapper postUserProfileMapper,
            SysUserMapper sysUserMapper,
            ManualReviewRequestMapper manualReviewRequestMapper,
            ManualReviewRecordMapper manualReviewRecordMapper,
            ResultExplainTokenMapper resultExplainTokenMapper,
            ResultExplainNodeMapper resultExplainNodeMapper,
            ResultGraphEdgeMapper resultGraphEdgeMapper,
            ModelVersionMapper modelVersionMapper,
            ObjectMapper objectMapper
    ) {
        this.accessControlService = accessControlService;
        this.detectTaskMapper = detectTaskMapper;
        this.detectResultMapper = detectResultMapper;
        this.newsEventMapper = newsEventMapper;
        this.eventPostMapper = eventPostMapper;
        this.socialAccountMapper = socialAccountMapper;
        this.postUserProfileMapper = postUserProfileMapper;
        this.sysUserMapper = sysUserMapper;
        this.manualReviewRequestMapper = manualReviewRequestMapper;
        this.manualReviewRecordMapper = manualReviewRecordMapper;
        this.resultExplainTokenMapper = resultExplainTokenMapper;
        this.resultExplainNodeMapper = resultExplainNodeMapper;
        this.resultGraphEdgeMapper = resultGraphEdgeMapper;
        this.modelVersionMapper = modelVersionMapper;
        this.objectMapper = objectMapper;
    }

    public List<DetectionHistorySummaryResponse> listDetectionHistory(
            String scope,
            String keyword,
            String taskStatus,
            String label
    ) {
        CurrentUserHolder.CurrentUser currentUser = accessControlService.requireCurrentUser();
        boolean allScope = canViewAll(scope, currentUser);
        List<Long> taskIds = listRecentTaskIds(allScope, currentUser.userId(), taskStatus);
        if (taskIds.isEmpty()) {
            return List.of();
        }

        Map<Long, DetectTaskEntity> tasksById = PersistenceCallbackSupport.selectBatchIds(detectTaskMapper, taskIds).stream()
                .collect(Collectors.toMap(DetectTaskEntity::getId, Function.identity()));
        List<DetectTaskEntity> tasks = taskIds.stream()
                .map(tasksById::get)
                .filter(Objects::nonNull)
                .toList();

        if (tasks.isEmpty()) {
            return List.of();
        }

        Map<Long, NewsEventEntity> eventsById = PersistenceCallbackSupport.selectBatchIds(
                        newsEventMapper,
                        tasks.stream().map(DetectTaskEntity::getEventId).distinct().toList()
                ).stream()
                .collect(Collectors.toMap(NewsEventEntity::getId, Function.identity()));

        Map<Long, DetectResultEntity> resultsByTaskId = detectResultMapper.selectList(
                        new QueryWrapper<DetectResultEntity>()
                                .in("task_id", tasks.stream().map(DetectTaskEntity::getId).toList())
                ).stream()
                .collect(Collectors.toMap(DetectResultEntity::getTaskId, Function.identity(), (left, right) -> right));

        Map<Long, SysUserEntity> usersById = loadUsers(tasks.stream()
                .map(DetectTaskEntity::getSubmitterUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());

        Map<Long, ManualReviewRequestEntity> reviewsByResultId = loadLatestReviews(
                resultsByTaskId.values().stream()
                        .map(DetectResultEntity::getId)
                        .filter(Objects::nonNull)
                        .toList()
        );

        return tasks.stream()
                .filter(task -> matchesFilters(
                        task,
                        eventsById.get(task.getEventId()),
                        resultsByTaskId.get(task.getId()),
                        usersById.get(task.getSubmitterUserId()),
                        keyword,
                        taskStatus,
                        label
                ))
                .map(task -> {
                    DetectResultEntity result = resultsByTaskId.get(task.getId());
                    ManualReviewRequestEntity review = result == null ? null : reviewsByResultId.get(result.getId());
                    return toSummaryResponse(
                            task,
                            eventsById.get(task.getEventId()),
                            result,
                            usersById.get(task.getSubmitterUserId()),
                            review
                    );
                })
                .toList();
    }

    private List<Long> listRecentTaskIds(boolean allScope, Long currentUserId, String taskStatus) {
        QueryWrapper<DetectTaskEntity> wrapper = new QueryWrapper<DetectTaskEntity>()
                .select("id")
                .orderByDesc("created_at")
                .orderByDesc("id")
                .last("LIMIT " + HISTORY_LIMIT);
        if (!allScope) {
            wrapper.eq("submitter_user_id", currentUserId);
        }
        if (StringUtils.hasText(taskStatus)) {
            wrapper.eq("task_status", taskStatus.trim());
        }
        return detectTaskMapper.selectList(wrapper).stream()
                .map(DetectTaskEntity::getId)
                .filter(Objects::nonNull)
                .toList();
    }

    public DetectionHistoryDetailResponse getDetectionHistoryDetail(Long taskId) {
        CurrentUserHolder.CurrentUser currentUser = accessControlService.requireCurrentUser();
        DetectTaskEntity task = detectTaskMapper.selectById(taskId);
        if (task == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "Detection task does not exist.");
        }
        NewsEventEntity event = newsEventMapper.selectById(task.getEventId());
        if (event == null) {
            throw new ApiStatusException(HttpStatus.NOT_FOUND, "Detection event does not exist.");
        }

        validateHistoryAccess(currentUser, task, event);

        List<EventPostEntity> posts = listEventPosts(event.getId());
        PredictionRequest payload = deserializePayload(task, event, posts);
        DetectResultEntity resultEntity = findResultByTaskId(task.getId());
        ManualReviewRequestEntity review = resultEntity == null
                ? null
                : loadLatestReviews(List.of(resultEntity.getId())).get(resultEntity.getId());
        SysUserEntity submitter = task.getSubmitterUserId() == null ? null : sysUserMapper.selectById(task.getSubmitterUserId());

        return new DetectionHistoryDetailResponse(
                task.getId(),
                task.getTaskNo(),
                resultEntity == null ? null : resultEntity.getId(),
                firstNonBlank(event.getEventCode(), payload.eventId()),
                task.getSubmitterUserId(),
                resolveSubmitterName(task.getSubmitterUserId(), submitter),
                task.getRequestMode(),
                PresentationTextSupport.requestModeDisplay(task.getRequestMode()),
                task.getTopK(),
                task.getTaskStatus(),
                PresentationTextSupport.taskStatusDisplay(task.getTaskStatus()),
                task.getErrorMessage(),
                review == null ? null : review.getStatus(),
                PresentationTextSupport.reviewStatusDisplay(
                        review == null ? null : review.getStatus(),
                        resultEntity == null ? null : resultEntity.getNeedManualReview()
                ),
                review == null ? null : review.getFinalLabel(),
                PresentationTextSupport.labelDisplay(review == null ? null : review.getFinalLabel()),
                review == null ? null : review.getFinalComment(),
                task.getCreatedAt(),
                task.getFinishedAt(),
                payload,
                resultEntity == null ? null : buildPredictionResponse(event, payload, resultEntity, review, posts)
        );
    }

    @Transactional
    public void deleteDetectionHistory(Long taskId) {
        CurrentUserHolder.CurrentUser currentUser = accessControlService.requireCurrentUser();
        deleteDetectionHistoryInternal(taskId, currentUser, true);
    }

    @Transactional
    public void cleanupDetectionHistory(Long taskId) {
        deleteDetectionHistoryInternal(taskId, null, false);
    }

    private void deleteDetectionHistoryInternal(
            Long taskId,
            CurrentUserHolder.CurrentUser currentUser,
            boolean validateAccess
    ) {
        DetectTaskEntity task = detectTaskMapper.selectById(taskId);
        if (task == null) {
            if (validateAccess) {
                throw new ApiStatusException(HttpStatus.NOT_FOUND, "Detection task does not exist.");
            }
            return;
        }
        NewsEventEntity event = newsEventMapper.selectById(task.getEventId());
        if (event == null) {
            if (validateAccess) {
                throw new ApiStatusException(HttpStatus.NOT_FOUND, "Detection event does not exist.");
            }
            deleteTaskTree(task, null);
            return;
        }

        if (validateAccess) {
            validateHistoryAccess(currentUser, task, event);
        }

        deleteTaskTree(task, event);
    }

    private void deleteTaskTree(DetectTaskEntity task, NewsEventEntity event) {
        DetectResultEntity result = findResultByTaskId(task.getId());
        Long deletedResultId = result == null ? null : result.getId();

        if (result != null) {
            List<ManualReviewRequestEntity> reviews = manualReviewRequestMapper.selectList(
                    new QueryWrapper<ManualReviewRequestEntity>().eq("result_id", result.getId())
            );
            if (!reviews.isEmpty()) {
                List<Long> reviewIds = reviews.stream()
                        .map(ManualReviewRequestEntity::getId)
                        .toList();
                manualReviewRecordMapper.delete(
                        new QueryWrapper<ManualReviewRecordEntity>().in("review_request_id", reviewIds)
                );
                manualReviewRequestMapper.deleteByIds(reviewIds);
            }

            resultExplainTokenMapper.delete(new QueryWrapper<ResultExplainTokenEntity>().eq("result_id", result.getId()));
            resultExplainNodeMapper.delete(new QueryWrapper<ResultExplainNodeEntity>().eq("result_id", result.getId()));
            resultGraphEdgeMapper.delete(new QueryWrapper<com.fakenews.system.entity.ResultGraphEdgeEntity>().eq("result_id", result.getId()));
            detectResultMapper.deleteById(result.getId());
        }

        detectTaskMapper.deleteById(task.getId());

        if (event == null) {
            return;
        }

        DetectTaskEntity remainingTask = MapperQuerySupport.selectFirst(
                detectTaskMapper,
                new QueryWrapper<DetectTaskEntity>()
                        .select("id")
                        .eq("event_id", event.getId())
        );
        if (remainingTask == null) {
            deleteEventTree(event.getId());
            return;
        }

        if (deletedResultId != null && Objects.equals(event.getLatestResultId(), deletedResultId)) {
            DetectResultEntity latestResult = MapperQuerySupport.selectFirst(
                    detectResultMapper,
                    new QueryWrapper<DetectResultEntity>()
                            .eq("event_id", event.getId())
                            .orderByDesc("created_at")
                            .orderByDesc("id")
            );
            event.setLatestResultId(latestResult == null ? null : latestResult.getId());
            if (latestResult == null) {
                event.setEventStatus("DRAFT");
            } else {
                event.setEventStatus(Boolean.TRUE.equals(latestResult.getNeedManualReview()) ? "REVIEWING" : "DETECTED");
            }
            PersistenceCallbackSupport.updateById(newsEventMapper, event);
        }
    }

    private void deleteEventTree(Long eventId) {
        List<EventPostEntity> posts = eventPostMapper.selectList(
                new QueryWrapper<EventPostEntity>().eq("event_id", eventId)
        );
        List<Long> postIds = posts.stream()
                .map(EventPostEntity::getId)
                .filter(Objects::nonNull)
                .toList();
        Set<Long> accountIds = posts.stream()
                .map(EventPostEntity::getAccountId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!postIds.isEmpty()) {
            postUserProfileMapper.selectList(
                    new QueryWrapper<PostUserProfileEntity>().in("post_id", postIds)
            ).stream()
                    .map(PostUserProfileEntity::getAccountId)
                    .filter(Objects::nonNull)
                    .forEach(accountIds::add);
        }

        if (!postIds.isEmpty()) {
            postUserProfileMapper.delete(new QueryWrapper<PostUserProfileEntity>().in("post_id", postIds));
        }
        eventPostMapper.delete(new QueryWrapper<EventPostEntity>().eq("event_id", eventId));
        deleteOrphanSocialAccounts(accountIds);
        newsEventMapper.deleteById(eventId);
    }

    private void deleteOrphanSocialAccounts(Collection<Long> accountIds) {
        if (accountIds == null || accountIds.isEmpty()) {
            return;
        }

        for (Long accountId : accountIds.stream().filter(Objects::nonNull).distinct().toList()) {
            boolean stillReferenced = MapperQuerySupport.exists(
                    eventPostMapper,
                    new QueryWrapper<EventPostEntity>().eq("account_id", accountId)
            ) || MapperQuerySupport.exists(
                    postUserProfileMapper,
                    new QueryWrapper<PostUserProfileEntity>().eq("account_id", accountId)
            );
            if (!stillReferenced) {
                socialAccountMapper.deleteById(accountId);
            }
        }
    }

    private DetectionHistorySummaryResponse toSummaryResponse(
            DetectTaskEntity task,
            NewsEventEntity event,
            DetectResultEntity result,
            SysUserEntity submitter,
            ManualReviewRequestEntity review
    ) {
        return new DetectionHistorySummaryResponse(
                task.getId(),
                task.getTaskNo(),
                result == null ? null : result.getId(),
                event == null ? null : event.getEventCode(),
                event == null ? null : firstNonBlank(event.getTitle(), event.getEventCode()),
                event == null ? null : event.getSourceSummary(),
                task.getSubmitterUserId(),
                resolveSubmitterName(task.getSubmitterUserId(), submitter),
                task.getRequestMode(),
                task.getTopK(),
                task.getTaskStatus(),
                PresentationTextSupport.taskStatusDisplay(task.getTaskStatus()),
                result == null ? null : result.getLabel(),
                PresentationTextSupport.labelDisplay(result == null ? null : result.getLabel()),
                toDouble(result == null ? null : result.getConfidence()),
                result == null ? null : result.getNeedManualReview(),
                result == null ? null : result.getManualReviewReason(),
                review == null ? null : review.getStatus(),
                PresentationTextSupport.reviewStatusDisplay(
                        review == null ? null : review.getStatus(),
                        result == null ? null : result.getNeedManualReview()
                ),
                review == null ? null : review.getFinalLabel(),
                PresentationTextSupport.labelDisplay(review == null ? null : review.getFinalLabel()),
                PresentationTextSupport.requestModeDisplay(task.getRequestMode()),
                task.getErrorMessage(),
                task.getCreatedAt(),
                task.getFinishedAt()
        );
    }

    private PredictionResponse buildPredictionResponse(
            NewsEventEntity event,
            PredictionRequest payload,
            DetectResultEntity result,
            ManualReviewRequestEntity review,
            List<EventPostEntity> posts
    ) {
        DetectTaskEntity task = result == null ? null : detectTaskMapper.selectById(result.getTaskId());
        ModelVersionEntity modelVersion = task == null || task.getModelVersionId() == null
                ? null
                : modelVersionMapper.selectById(task.getModelVersionId());
        boolean reviewFinished = hasFinalReviewedDecision(review);
        String label = result.getLabel();
        Integer labelId = result.getLabelId();
        Double confidence = toDouble(result.getConfidence());
        Map<String, Double> probabilities = parseProbabilities(result.getProbabilitiesJson());
        Boolean needManualReview = result.getNeedManualReview();
        String manualReviewReason = result.getManualReviewReason();

        if (reviewFinished) {
            label = normalizeLabel(review.getFinalLabel());
            labelId = Objects.equals(normalizeLabel(result.getLabel()), label) ? result.getLabelId() : null;
            confidence = 1.0;
            probabilities = buildReviewedProbabilities(probabilities, label);
            needManualReview = Boolean.FALSE;
            manualReviewReason = firstNonBlank(review.getFinalComment(), "人工复核已确认最终判定。");
        }

        var manualReview = PresentationTextSupport.buildManualReviewGuidance(
                label,
                confidence,
                needManualReview,
                manualReviewReason,
                payload.referenceContext()
        );
        var explanation = buildExplanationResponse(result.getId(), payload, posts);

        return new PredictionResponse(
                firstNonBlank(event.getEventCode(), payload.eventId()),
                label,
                labelId,
                confidence,
                probabilities,
                result.getArtifactPath(),
                resolveTaskLanguage(task, payload),
                modelVersion == null ? null : modelVersion.getVersionCode(),
                result.getId(),
                needManualReview,
                manualReviewReason,
                PresentationTextSupport.labelDisplay(label),
                PresentationTextSupport.probabilitiesDisplay(probabilities),
                PresentationTextSupport.resultTone(label),
                PresentationTextSupport.resultTitle(label),
                PresentationTextSupport.resultSummary(label, confidence),
                PresentationTextSupport.resultAdviceItems(label),
                manualReview,
                reviewFinished
                        ? PresentationTextSupport.reviewedWorkspaceSignal(label, review == null ? null : review.getFinalComment())
                        : PresentationTextSupport.workspaceSignal(label, confidence, manualReview),
                PresentationTextSupport.analysisCards(
                        label,
                        confidence,
                        needManualReview,
                        reviewFinished,
                        explanation
                ),
                PresentationTextSupport.analysisInsights(explanation),
                PresentationTextSupport.analysisChartSummary(explanation),
                PresentationTextSupport.analysisFocusWords(explanation, 10),
                explanation
        );
    }

    private String resolveTaskLanguage(DetectTaskEntity task, PredictionRequest payload) {
        if (task != null && StringUtils.hasText(task.getRequestedLanguage())) {
            return task.getRequestedLanguage();
        }
        if (payload != null && StringUtils.hasText(payload.modelLanguage())) {
            return payload.modelLanguage();
        }
        return "en";
    }

    private boolean hasFinalReviewedDecision(ManualReviewRequestEntity review) {
        return review != null
                && "FINISHED".equalsIgnoreCase(review.getStatus())
                && StringUtils.hasText(review.getFinalLabel());
    }

    private Map<String, Double> buildReviewedProbabilities(Map<String, Double> baseProbabilities, String finalLabel) {
        LinkedHashMap<String, Double> reviewedProbabilities = new LinkedHashMap<>();
        String normalizedFinalLabel = normalizeLabel(finalLabel);
        if (normalizedFinalLabel == null) {
            return reviewedProbabilities;
        }

        reviewedProbabilities.put(normalizedFinalLabel, 1.0);

        if (baseProbabilities != null && !baseProbabilities.isEmpty()) {
            baseProbabilities.keySet().stream()
                    .map(this::normalizeLabel)
                    .filter(Objects::nonNull)
                    .filter(label -> !Objects.equals(label, normalizedFinalLabel))
                    .forEach(label -> reviewedProbabilities.putIfAbsent(label, 0.0));
        }

        if (!reviewedProbabilities.containsKey("rumour")) {
            reviewedProbabilities.put("rumour", Objects.equals(normalizedFinalLabel, "rumour") ? 1.0 : 0.0);
        }
        if (!reviewedProbabilities.containsKey("non-rumour")) {
            reviewedProbabilities.put("non-rumour", Objects.equals(normalizedFinalLabel, "non-rumour") ? 1.0 : 0.0);
        }

        return reviewedProbabilities;
    }

    private ExplanationResponse buildExplanationResponse(Long resultId, PredictionRequest payload, List<EventPostEntity> posts) {
        List<ResultExplainTokenEntity> tokenEntities =
                resultExplainTokenMapper.selectList(
                        new QueryWrapper<ResultExplainTokenEntity>()
                                .eq("result_id", resultId)
                                .orderByAsc("token_type", "rank_no", "position")
                );
        List<ResultExplainNodeEntity> nodeEntities =
                resultExplainNodeMapper.selectList(
                        new QueryWrapper<ResultExplainNodeEntity>()
                                .eq("result_id", resultId)
                                .orderByAsc("rank_no", "id")
                );

        List<TokenAttention> sourceAttentionTokens = tokenEntities.stream()
                .filter(item -> Objects.equals("SOURCE_ATTENTION", item.getTokenType()))
                .map(this::toTokenAttention)
                .toList();
        List<TokenAttention> topWords = tokenEntities.stream()
                .filter(item -> Objects.equals("TOP_WORD", item.getTokenType()))
                .map(this::toTokenAttention)
                .toList();

        Map<Long, EventPostEntity> postById = posts.stream()
                .collect(Collectors.toMap(EventPostEntity::getId, Function.identity()));
        Map<Long, Integer> pathLengthByPostId = computePathLengths(posts);
        Map<Long, ResultExplainNodeEntity> explainNodeByPostId = nodeEntities.stream()
                .filter(item -> item.getPostId() != null)
                .collect(Collectors.toMap(ResultExplainNodeEntity::getPostId, Function.identity(), (left, right) -> left));

        List<NodeAttention> topNodes = nodeEntities.stream()
                .filter(item -> Boolean.TRUE.equals(item.getTopNode()))
                .map(item -> toNodeAttention(item, postById.get(item.getPostId()), pathLengthByPostId))
                .filter(Objects::nonNull)
                .toList();

        List<ProjectionPoint> projectionPoints = nodeEntities.stream()
                .filter(item -> item.getProjectionX() != null || item.getProjectionY() != null)
                .map(item -> toProjectionPoint(item, postById.get(item.getPostId()), pathLengthByPostId))
                .filter(Objects::nonNull)
                .toList();

        List<PropagationGraphNode> graphNodes = posts.stream()
                .map(post -> toGraphNode(post, explainNodeByPostId.get(post.getId()), pathLengthByPostId))
                .toList();
        List<PropagationGraphEdge> graphEdges = buildGraphEdges(posts);
        int maxPathLength = graphNodes.stream()
                .map(PropagationGraphNode::pathLength)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0);

        return new ExplanationResponse(
                payload.sourcePost() == null ? null : payload.sourcePost().text(),
                sourceAttentionTokens,
                topWords,
                topNodes,
                projectionPoints,
                new PropagationGraph(graphNodes, graphEdges, maxPathLength),
                posts.size(),
                payload.topK()
        );
    }

    private List<PropagationGraphEdge> buildGraphEdges(List<EventPostEntity> posts) {
        Map<Long, EventPostEntity> postById = posts.stream()
                .collect(Collectors.toMap(EventPostEntity::getId, Function.identity()));
        List<PropagationGraphEdge> edges = new ArrayList<>();
        for (EventPostEntity post : posts) {
            if (post.getParentPostId() == null) {
                continue;
            }
            EventPostEntity parentPost = postById.get(post.getParentPostId());
            if (parentPost == null || parentPost.getSortNo() == null || post.getSortNo() == null) {
                continue;
            }
            edges.add(new PropagationGraphEdge(parentPost.getSortNo(), post.getSortNo()));
        }
        return List.copyOf(edges);
    }

    private PropagationGraphNode toGraphNode(
            EventPostEntity post,
            ResultExplainNodeEntity explainNode,
            Map<Long, Integer> pathLengthByPostId
    ) {
        return new PropagationGraphNode(
                post.getSortNo(),
                post.getScreenName(),
                post.getDisplayName(),
                resolvePathLength(explainNode, post, pathLengthByPostId),
                isSourcePost(post),
                resolvePostPreview(explainNode, post),
                explainNode == null ? null : toDouble(explainNode.getAttentionScore()),
                post.getVerified()
        );
    }

    private NodeAttention toNodeAttention(
            ResultExplainNodeEntity explainNode,
            EventPostEntity post,
            Map<Long, Integer> pathLengthByPostId
    ) {
        if (post == null || post.getSortNo() == null) {
            return null;
        }
        return new NodeAttention(
                explainNode.getRankNo(),
                post.getSortNo(),
                firstNonBlank(explainNode.getScreenName(), post.getScreenName()),
                post.getDisplayName(),
                resolvePathLength(explainNode, post, pathLengthByPostId),
                isSourcePost(post),
                resolvePostPreview(explainNode, post),
                toDouble(explainNode.getAttentionScore()),
                post.getVerified()
        );
    }

    private ProjectionPoint toProjectionPoint(
            ResultExplainNodeEntity explainNode,
            EventPostEntity post,
            Map<Long, Integer> pathLengthByPostId
    ) {
        if (post == null || post.getSortNo() == null) {
            return null;
        }
        return new ProjectionPoint(
                post.getSortNo(),
                firstNonBlank(explainNode.getScreenName(), post.getScreenName()),
                post.getDisplayName(),
                resolvePathLength(explainNode, post, pathLengthByPostId),
                isSourcePost(post),
                resolvePostPreview(explainNode, post),
                toDouble(explainNode.getAttentionScore()),
                post.getVerified(),
                toDouble(explainNode.getProjectionX()),
                toDouble(explainNode.getProjectionY())
        );
    }

    private TokenAttention toTokenAttention(ResultExplainTokenEntity entity) {
        return new TokenAttention(
                entity.getRankNo(),
                entity.getPosition(),
                entity.getToken(),
                toDouble(entity.getAttentionScore())
        );
    }

    private PredictionRequest deserializePayload(DetectTaskEntity task, NewsEventEntity event, List<EventPostEntity> posts) {
        if (StringUtils.hasText(task.getRequestPayloadJson())) {
            try {
                PredictionRequest request = objectMapper.readValue(task.getRequestPayloadJson(), PredictionRequest.class);
                if (request != null && request.sourcePost() != null) {
                    return request;
                }
            } catch (JsonProcessingException ignored) {
            }
        }
        return buildRequestFromPosts(event.getEventCode(), posts, task.getTopK());
    }

    private PredictionRequest buildRequestFromPosts(String eventCode, List<EventPostEntity> posts, Integer topK) {
        if (posts == null || posts.isEmpty()) {
            return new PredictionRequest(eventCode, "en", null, null, List.of(), List.of(), topK, null);
        }

        Map<Long, EventPostEntity> postById = posts.stream()
                .collect(Collectors.toMap(EventPostEntity::getId, Function.identity()));
        List<PostRequest> requestPosts = posts.stream()
                .map(post -> new PostRequest(
                        firstNonBlank(post.getPlatformPostId(), "post_" + post.getSortNo()),
                        firstNonBlank(post.getPlatformPostId(), "post_" + post.getSortNo()),
                        post.getTextContent(),
                        formatDateTime(post.getPostTime()),
                        resolveParentPlatformPostId(post, postById),
                        resolveParentPlatformPostId(post, postById),
                        new UserRequest(
                                post.getScreenName(),
                                post.getDisplayName(),
                                post.getAccountDescription(),
                                post.getFollowersCount(),
                                post.getFriendsCount(),
                                post.getStatusesCount(),
                                post.getVerified(),
                                post.getGeoEnabled(),
                                formatDateTime(post.getAccountCreatedAt())
                        )
                ))
                .toList();

        PostRequest sourcePost = requestPosts.get(0);
        List<PostRequest> propagationPosts = requestPosts.size() <= 1
                ? List.of()
                : requestPosts.subList(1, requestPosts.size());

        return new PredictionRequest(
                firstNonBlank(eventCode, sourcePost.idStr()),
                "en",
                null,
                sourcePost,
                propagationPosts,
                requestPosts,
                topK,
                null
        );
    }

    private Map<Long, Integer> computePathLengths(List<EventPostEntity> posts) {
        Map<Long, EventPostEntity> postById = posts.stream()
                .collect(Collectors.toMap(EventPostEntity::getId, Function.identity()));
        Map<Long, Integer> pathLengthByPostId = new LinkedHashMap<>();
        for (EventPostEntity post : posts) {
            resolvePathLength(post, postById, pathLengthByPostId);
        }
        return pathLengthByPostId;
    }

    private int resolvePathLength(
            EventPostEntity post,
            Map<Long, EventPostEntity> postById,
            Map<Long, Integer> pathLengthByPostId
    ) {
        if (post == null || post.getId() == null) {
            return 0;
        }
        Integer cached = pathLengthByPostId.get(post.getId());
        if (cached != null) {
            return cached;
        }
        if (isSourcePost(post) || post.getParentPostId() == null) {
            pathLengthByPostId.put(post.getId(), 0);
            return 0;
        }
        EventPostEntity parent = postById.get(post.getParentPostId());
        int pathLength = parent == null ? 1 : resolvePathLength(parent, postById, pathLengthByPostId) + 1;
        pathLengthByPostId.put(post.getId(), pathLength);
        return pathLength;
    }

    private Integer resolvePathLength(
            ResultExplainNodeEntity explainNode,
            EventPostEntity post,
            Map<Long, Integer> pathLengthByPostId
    ) {
        if (explainNode != null && explainNode.getPathLength() != null) {
            return explainNode.getPathLength();
        }
        return post == null ? null : pathLengthByPostId.getOrDefault(post.getId(), 0);
    }

    private Map<Long, ManualReviewRequestEntity> loadLatestReviews(Collection<Long> resultIds) {
        if (resultIds == null || resultIds.isEmpty()) {
            return Map.of();
        }
        return manualReviewRequestMapper.selectList(
                        new QueryWrapper<ManualReviewRequestEntity>().in("result_id", resultIds)
                ).stream()
                .collect(Collectors.toMap(
                        ManualReviewRequestEntity::getResultId,
                        Function.identity(),
                        (left, right) -> {
                            LocalDateTime leftTime = left.getAppliedAt();
                            LocalDateTime rightTime = right.getAppliedAt();
                            if (leftTime == null) {
                                return right;
                            }
                            if (rightTime == null) {
                                return left;
                            }
                            return leftTime.isAfter(rightTime) ? left : right;
                        }
                ));
    }

    private Map<Long, SysUserEntity> loadUsers(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return PersistenceCallbackSupport.selectBatchIds(sysUserMapper, userIds).stream()
                .collect(Collectors.toMap(SysUserEntity::getId, Function.identity()));
    }

    private List<EventPostEntity> hydratePostProfiles(List<EventPostEntity> posts) {
        if (posts == null || posts.isEmpty()) {
            return posts == null ? List.of() : posts;
        }

        List<Long> postIds = posts.stream()
                .map(EventPostEntity::getId)
                .filter(Objects::nonNull)
                .toList();
        Map<Long, PostUserProfileEntity> profilesByPostId = postIds.isEmpty()
                ? Map.of()
                : postUserProfileMapper.selectList(
                        new QueryWrapper<PostUserProfileEntity>().in("post_id", postIds)
                ).stream()
                .collect(Collectors.toMap(PostUserProfileEntity::getPostId, Function.identity(), (left, right) -> right));

        LinkedHashSet<Long> accountIds = posts.stream()
                .map(EventPostEntity::getAccountId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        profilesByPostId.values().stream()
                .map(PostUserProfileEntity::getAccountId)
                .filter(Objects::nonNull)
                .forEach(accountIds::add);

        Map<Long, SocialAccountEntity> accountsById = accountIds.isEmpty()
                ? Map.of()
                : PersistenceCallbackSupport.selectBatchIds(socialAccountMapper, accountIds).stream()
                .collect(Collectors.toMap(SocialAccountEntity::getId, Function.identity()));

        for (EventPostEntity post : posts) {
            PostUserProfileEntity profile = profilesByPostId.get(post.getId());
            Long accountId = post.getAccountId() != null
                    ? post.getAccountId()
                    : profile == null ? null : profile.getAccountId();
            applyAccountAndProfile(post, accountsById.get(accountId), profile);
        }
        return posts;
    }

    private void applyAccountAndProfile(
            EventPostEntity post,
            SocialAccountEntity account,
            PostUserProfileEntity profile
    ) {
        if (post == null) {
            return;
        }
        if (account != null) {
            post.setScreenName(account.getScreenName());
            post.setDisplayName(account.getDisplayName());
        }
        if (profile != null) {
            post.setAccountDescription(profile.getAccountDescription());
            post.setFollowersCount(profile.getFollowersCount());
            post.setFriendsCount(profile.getFriendsCount());
            post.setStatusesCount(profile.getStatusesCount());
            post.setVerified(profile.getVerified());
            post.setGeoEnabled(profile.getGeoEnabled());
            post.setAccountCreatedAt(profile.getAccountCreatedAt());
            return;
        }
        post.setFollowersCount(0);
        post.setFriendsCount(0);
        post.setStatusesCount(0);
        post.setVerified(Boolean.FALSE);
        post.setGeoEnabled(Boolean.FALSE);
    }

    private boolean matchesFilters(
            DetectTaskEntity task,
            NewsEventEntity event,
            DetectResultEntity result,
            SysUserEntity submitter,
            String keyword,
            String taskStatus,
            String label
    ) {
        return matchesKeyword(task, event, submitter, keyword)
                && matchesIgnoreCase(task.getTaskStatus(), taskStatus)
                && matchesIgnoreCase(result == null ? null : result.getLabel(), label);
    }

    private boolean matchesKeyword(
            DetectTaskEntity task,
            NewsEventEntity event,
            SysUserEntity submitter,
            String keyword
    ) {
        if (!StringUtils.hasText(keyword)) {
            return true;
        }
        String normalizedKeyword = keyword.trim().toLowerCase(Locale.ROOT);
        return contains(task.getTaskNo(), normalizedKeyword)
                || contains(event == null ? null : event.getEventCode(), normalizedKeyword)
                || contains(event == null ? null : event.getTitle(), normalizedKeyword)
                || contains(event == null ? null : event.getSourceSummary(), normalizedKeyword)
                || contains(task.getErrorMessage(), normalizedKeyword)
                || contains(submitter == null ? null : submitter.getUsername(), normalizedKeyword)
                || contains(submitter == null ? null : submitter.getRealName(), normalizedKeyword);
    }

    private boolean contains(String value, String keyword) {
        return StringUtils.hasText(value)
                && value.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private boolean matchesIgnoreCase(String actual, String expected) {
        if (!StringUtils.hasText(expected)) {
            return true;
        }
        return StringUtils.hasText(actual) && actual.equalsIgnoreCase(expected.trim());
    }

    private boolean canViewAll(String scope, CurrentUserHolder.CurrentUser currentUser) {
        return SCOPE_ALL.equalsIgnoreCase(scope)
                && accessControlService.hasAnyRole(currentUser, "ADMIN", "SUPER_ADMIN");
    }

    private void validateHistoryAccess(
            CurrentUserHolder.CurrentUser currentUser,
            DetectTaskEntity task,
            NewsEventEntity event
    ) {
        if (accessControlService.hasAnyRole(currentUser, "ADMIN", "SUPER_ADMIN")) {
            return;
        }
        boolean isOwner = Objects.equals(task.getSubmitterUserId(), currentUser.userId())
                || Objects.equals(event.getCreatorUserId(), currentUser.userId());
        if (!isOwner) {
            throw new ApiStatusException(HttpStatus.FORBIDDEN, "You do not have permission to view this history record.");
        }
    }

    private String resolveSubmitterName(Long submitterUserId, SysUserEntity submitter) {
        if (submitter != null) {
            return firstNonBlank(submitter.getRealName(), submitter.getUsername());
        }
        return submitterUserId == null ? "Unknown" : "User#" + submitterUserId;
    }

    private String resolveParentPlatformPostId(EventPostEntity post, Map<Long, EventPostEntity> postById) {
        if (post.getParentPostId() == null) {
            return null;
        }
        EventPostEntity parent = postById.get(post.getParentPostId());
        if (parent == null) {
            return null;
        }
        return firstNonBlank(parent.getPlatformPostId(), "post_" + parent.getSortNo());
    }

    private String resolvePostPreview(ResultExplainNodeEntity explainNode, EventPostEntity post) {
        if (explainNode != null && StringUtils.hasText(explainNode.getPostPreview())) {
            return explainNode.getPostPreview();
        }
        return post == null ? null : truncate(post.getTextContent(), 180);
    }

    private boolean isSourcePost(EventPostEntity post) {
        return post != null && "SOURCE".equalsIgnoreCase(post.getPostType());
    }

    private Map<String, Double> parseProbabilities(String probabilitiesJson) {
        if (!StringUtils.hasText(probabilitiesJson)) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(probabilitiesJson, new TypeReference<LinkedHashMap<String, Double>>() {
            });
        } catch (JsonProcessingException ex) {
            return Map.of();
        }
    }

    private Double toDouble(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }

    private String formatDateTime(LocalDateTime value) {
        return value == null ? null : value.format(FALLBACK_DATE_TIME_FORMATTER);
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private String normalizeLabel(String label) {
        if (!StringUtils.hasText(label)) {
            return null;
        }
        return label.trim().toLowerCase(Locale.ROOT);
    }

    private DetectResultEntity findResultByTaskId(Long taskId) {
        return MapperQuerySupport.selectFirst(
                detectResultMapper,
                new QueryWrapper<DetectResultEntity>().eq("task_id", taskId)
        );
    }

    private List<EventPostEntity> listEventPosts(Long eventId) {
        return hydratePostProfiles(eventPostMapper.selectList(
                new QueryWrapper<EventPostEntity>()
                        .eq("event_id", eventId)
                        .orderByAsc("sort_no")
        ));
    }
}
