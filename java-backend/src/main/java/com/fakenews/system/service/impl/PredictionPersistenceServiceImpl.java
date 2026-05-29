package com.fakenews.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fakenews.system.config.StorageProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fakenews.system.dto.BatchPredictionRequest;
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
import com.fakenews.system.entity.DetectResultEntity;
import com.fakenews.system.entity.DetectTaskEntity;
import com.fakenews.system.entity.EventPostEntity;
import com.fakenews.system.entity.ManualReviewRequestEntity;
import com.fakenews.system.entity.ModelVersionEntity;
import com.fakenews.system.entity.NewsEventEntity;
import com.fakenews.system.entity.PostUserProfileEntity;
import com.fakenews.system.entity.ResultExplainNodeEntity;
import com.fakenews.system.entity.ResultExplainTokenEntity;
import com.fakenews.system.entity.ResultGraphEdgeEntity;
import com.fakenews.system.entity.SocialAccountEntity;
import com.fakenews.system.mapper.DetectResultMapper;
import com.fakenews.system.mapper.DetectTaskMapper;
import com.fakenews.system.mapper.EventPostMapper;
import com.fakenews.system.mapper.ManualReviewRequestMapper;
import com.fakenews.system.mapper.ModelVersionMapper;
import com.fakenews.system.mapper.NewsEventMapper;
import com.fakenews.system.mapper.PostUserProfileMapper;
import com.fakenews.system.mapper.ResultExplainNodeMapper;
import com.fakenews.system.mapper.ResultExplainTokenMapper;
import com.fakenews.system.mapper.ResultGraphEdgeMapper;
import com.fakenews.system.mapper.SocialAccountMapper;
import com.fakenews.system.service.ManualReviewService;
import com.fakenews.system.service.PredictionPersistenceService;
import com.fakenews.system.service.PredictionPersistenceService.DetectionContext;
import com.fakenews.system.service.PredictionPersistenceService.PersistedResult;
import com.fakenews.system.service.PredictionPersistenceService.ReusableDetection;
import com.fakenews.system.support.FlexibleDateTimeParser;
import com.fakenews.system.support.CurrentUserHolder;
import com.fakenews.system.support.MapperQuerySupport;
import com.fakenews.system.support.ManualReviewPolicy;
import com.fakenews.system.support.PersistenceCallbackSupport;
import com.fakenews.system.support.PredictionRequestNormalizer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PredictionPersistenceServiceImpl implements PredictionPersistenceService {

    private static final DateTimeFormatter NUMBER_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final NewsEventMapper newsEventMapper;
    private final EventPostMapper eventPostMapper;
    private final SocialAccountMapper socialAccountMapper;
    private final PostUserProfileMapper postUserProfileMapper;
    private final DetectTaskMapper detectTaskMapper;
    private final DetectResultMapper detectResultMapper;
    private final ManualReviewRequestMapper manualReviewRequestMapper;
    private final ResultExplainTokenMapper resultExplainTokenMapper;
    private final ResultExplainNodeMapper resultExplainNodeMapper;
    private final ResultGraphEdgeMapper resultGraphEdgeMapper;
    private final ModelVersionMapper modelVersionMapper;
    private final PredictionRequestNormalizer requestNormalizer;
    private final FlexibleDateTimeParser dateTimeParser;
    private final ManualReviewPolicy manualReviewPolicy;
    private final ManualReviewService manualReviewService;
    private final ObjectMapper objectMapper;
    private final StorageProperties storageProperties;

    public PredictionPersistenceServiceImpl(
            NewsEventMapper newsEventMapper,
            EventPostMapper eventPostMapper,
            SocialAccountMapper socialAccountMapper,
            PostUserProfileMapper postUserProfileMapper,
            DetectTaskMapper detectTaskMapper,
            DetectResultMapper detectResultMapper,
            ManualReviewRequestMapper manualReviewRequestMapper,
            ResultExplainTokenMapper resultExplainTokenMapper,
            ResultExplainNodeMapper resultExplainNodeMapper,
            ResultGraphEdgeMapper resultGraphEdgeMapper,
            ModelVersionMapper modelVersionMapper,
            PredictionRequestNormalizer requestNormalizer,
            FlexibleDateTimeParser dateTimeParser,
            ManualReviewPolicy manualReviewPolicy,
            ManualReviewService manualReviewService,
            ObjectMapper objectMapper,
            StorageProperties storageProperties
    ) {
        this.newsEventMapper = newsEventMapper;
        this.eventPostMapper = eventPostMapper;
        this.socialAccountMapper = socialAccountMapper;
        this.postUserProfileMapper = postUserProfileMapper;
        this.detectTaskMapper = detectTaskMapper;
        this.detectResultMapper = detectResultMapper;
        this.manualReviewRequestMapper = manualReviewRequestMapper;
        this.resultExplainTokenMapper = resultExplainTokenMapper;
        this.resultExplainNodeMapper = resultExplainNodeMapper;
        this.resultGraphEdgeMapper = resultGraphEdgeMapper;
        this.modelVersionMapper = modelVersionMapper;
        this.requestNormalizer = requestNormalizer;
        this.dateTimeParser = dateTimeParser;
        this.manualReviewPolicy = manualReviewPolicy;
        this.manualReviewService = manualReviewService;
        this.objectMapper = objectMapper;
        this.storageProperties = storageProperties;
    }

    public PredictionRequest normalizeRequest(PredictionRequest request) {
        return requestNormalizer.normalize(request);
    }

    @Transactional
    public DetectionContext startTask(PredictionRequest request, String requestMode) {
        return startTask(normalizeRequest(request), requestMode, null);
    }

    @Transactional
    public DetectionContext startNormalizedTask(PredictionRequest request, String requestMode) {
        return startTask(request, requestMode, null);
    }

    @Transactional
    public List<DetectionContext> startBatchTasks(BatchPredictionRequest batchRequest) {
        String batchNo = generateBusinessNo("BATCH");
        List<DetectionContext> contexts = new ArrayList<>();
        for (PredictionRequest item : batchRequest.items()) {
            PredictionRequest normalized = requestNormalizer.normalize(item, batchRequest.topK());
            contexts.add(startTask(normalized, "BATCH", batchNo));
        }
        return List.copyOf(contexts);
    }

    @Transactional(readOnly = true)
    public ReusableDetection findReusableDetection(PredictionRequest request, boolean explanationRequired) {
        Long currentUserId = CurrentUserHolder.getUserId();
        if (currentUserId == null || request == null) {
            return null;
        }

        LocalDateTime cutoff = LocalDateTime.now().minus(storageProperties.getDetectionDedupWindow());

        for (DetectTaskEntity task : findCandidateTasks(currentUserId, request)) {
            if (!"SUCCESS".equalsIgnoreCase(task.getTaskStatus())) {
                continue;
            }

            DetectResultEntity result = findResultByTaskId(task.getId());
            if (result == null) {
                continue;
            }
            ManualReviewRequestEntity latestReview = loadLatestReview(result.getId());
            if (task.getCreatedAt() != null
                    && task.getCreatedAt().isBefore(cutoff)
                    && !hasFinalReviewedDecision(latestReview)) {
                continue;
            }
            if (explanationRequired && !hasPersistedExplanation(result.getId())) {
                continue;
            }

            return new ReusableDetection(task.getId(), task.getTaskNo(), task.getEventId(), result.getId());
        }

        return null;
    }

    @Transactional
    public PersistedResult completeTaskSuccess(DetectionContext context, PredictionResponse response) {
        DetectTaskEntity task = detectTaskMapper.selectById(context.taskId());
        if (task == null) {
            throw new IllegalStateException("Detection task not found: " + context.taskId());
        }
        task.setTaskStatus("SUCCESS");
        task.setErrorMessage(null);
        task.setFinishedAt(LocalDateTime.now());
        PersistenceCallbackSupport.updateById(detectTaskMapper, task);

        ManualReviewPolicy.ReviewDecision reviewDecision = manualReviewPolicy.evaluate(response);

        DetectResultEntity result = new DetectResultEntity();
        result.setTaskId(task.getId());
        result.setEventId(context.eventId());
        result.setLabel(response.label());
        result.setLabelId(response.labelId());
        result.setConfidence(toBigDecimal(response.confidence()));
        result.setProbabilitiesJson(toJson(response.probabilities()));
        result.setArtifactPath(response.artifactPath());
        result.setNeedManualReview(reviewDecision.needed());
        result.setManualReviewReason(reviewDecision.reason());
        PersistenceCallbackSupport.insert(detectResultMapper, result);

        if (reviewDecision.needed()) {
            manualReviewService.createAutomaticReviewRequest(
                    result.getId(),
                    task.getSubmitterUserId(),
                    reviewDecision.reason()
            );
        }

        persistExplanation(result.getId(), context.positionToPostMap(), response.explanation());

        NewsEventEntity event = newsEventMapper.selectById(context.eventId());
        if (event == null) {
            throw new IllegalStateException("News event not found: " + context.eventId());
        }
        event.setEventStatus(reviewDecision.needed() ? "REVIEWING" : "DETECTED");
        event.setSourceSummary(truncate(context.request().sourcePost().text(), 500));
        event.setLatestResultId(result.getId());
        PersistenceCallbackSupport.updateById(newsEventMapper, event);

        return new PersistedResult(
                result.getId(),
                Boolean.TRUE.equals(result.getNeedManualReview()),
                result.getManualReviewReason()
        );
    }

    @Transactional
    public PersistedResult enrichExistingResultWithExplanation(Long taskId, PredictionResponse response) {
        DetectTaskEntity task = detectTaskMapper.selectById(taskId);
        if (task == null) {
            throw new IllegalStateException("Detection task not found: " + taskId);
        }
        DetectResultEntity result = findResultByTaskId(taskId);
        if (result == null) {
            throw new IllegalStateException("Detection result not found for task: " + taskId);
        }
        ManualReviewPolicy.ReviewDecision reviewDecision = manualReviewPolicy.evaluate(response);

        result.setLabel(response.label());
        result.setLabelId(response.labelId());
        result.setConfidence(toBigDecimal(response.confidence()));
        result.setProbabilitiesJson(toJson(response.probabilities()));
        result.setArtifactPath(response.artifactPath());
        result.setNeedManualReview(reviewDecision.needed());
        result.setManualReviewReason(reviewDecision.reason());
        PersistenceCallbackSupport.updateById(detectResultMapper, result);

        replaceExplanation(
                result.getId(),
                buildPositionToPostMap(listEventPosts(task.getEventId())),
                response.explanation()
        );

        return new PersistedResult(
                result.getId(),
                reviewDecision.needed(),
                reviewDecision.reason()
        );
    }

    @Transactional
    public void completeTaskFailure(Long taskId, String errorMessage) {
        DetectTaskEntity task = detectTaskMapper.selectById(taskId);
        if (task != null) {
            task.setTaskStatus("FAILED");
            task.setErrorMessage(truncate(errorMessage, 500));
            task.setFinishedAt(LocalDateTime.now());
            PersistenceCallbackSupport.updateById(detectTaskMapper, task);
        }
    }

    private DetectionContext startTask(PredictionRequest request, String requestMode, String batchNo) {
        Long currentUserId = CurrentUserHolder.getUserId();
        ModelVersionEntity currentModel = resolveCurrentModelVersion(request.modelLanguage());
        NewsEventEntity event = MapperQuerySupport.selectFirst(
                newsEventMapper,
                new QueryWrapper<NewsEventEntity>().eq("event_code", request.eventId())
        );
        if (event == null) {
            event = new NewsEventEntity();
        }
        event.setEventCode(request.eventId());
        event.setTitle(request.eventId());
        event.setSourceType("MANUAL");
        event.setEventStatus("DRAFT");
        event.setSourceSummary(truncate(request.sourcePost().text(), 500));
        if (event.getCreatorUserId() == null) {
            event.setCreatorUserId(currentUserId);
        }
        if (event.getId() == null) {
            PersistenceCallbackSupport.insert(newsEventMapper, event);
        } else {
            PersistenceCallbackSupport.updateById(newsEventMapper, event);
        }

        LinkedHashMap<Integer, EventPostEntity> positionToPostMap = upsertEventPosts(event.getId(), request);

        DetectTaskEntity task = new DetectTaskEntity();
        task.setTaskNo(generateBusinessNo("TASK"));
        task.setBatchNo(batchNo);
        task.setEventId(event.getId());
        task.setSubmitterUserId(currentUserId);
        task.setRequestMode(requestMode);
        task.setModelVersionId(currentModel == null ? null : currentModel.getId());
        task.setRequestedLanguage(request.modelLanguage());
        task.setTopK(request.topK());
        task.setRequestPayloadJson(toJson(request));
        task.setRequestFingerprint(buildRequestFingerprint(request));
        task.setTaskStatus("RUNNING");
        PersistenceCallbackSupport.insert(detectTaskMapper, task);

        return new DetectionContext(
                request,
                event.getId(),
                event.getEventCode(),
                task.getId(),
                task.getTaskNo(),
                Map.copyOf(positionToPostMap)
        );
    }

    private LinkedHashMap<Integer, EventPostEntity> upsertEventPosts(Long eventId, PredictionRequest request) {
        List<PostRequest> posts = request.posts();
        LinkedHashMap<Integer, EventPostEntity> positionToPostMap = new LinkedHashMap<>();
        LinkedHashMap<String, EventPostEntity> postIdToEntityMap = new LinkedHashMap<>();

        for (int index = 0; index < posts.size(); index++) {
            PostRequest post = posts.get(index);
            SocialAccountEntity account = upsertSocialAccount(post);
            EventPostEntity entity = MapperQuerySupport.selectFirst(
                    eventPostMapper,
                    new QueryWrapper<EventPostEntity>()
                            .eq("event_id", eventId)
                            .eq("platform_post_id", post.idStr())
            );
            if (entity == null) {
                entity = new EventPostEntity();
            }
            entity.setEventId(eventId);
            entity.setPostType(index == 0 ? "SOURCE" : "PROPAGATION");
            entity.setPlatformPostId(post.idStr());
            entity.setParentPostId(null);
            entity.setAccountId(account.getId());
            entity.setTextContent(post.text());
            entity.setPostTime(dateTimeParser.parse(post.createdAt()));
            entity.setSortNo(index + 1);
            entity.setRawJson(toJson(post));
            if (entity.getId() == null) {
                PersistenceCallbackSupport.insert(eventPostMapper, entity);
            } else {
                PersistenceCallbackSupport.updateById(eventPostMapper, entity);
            }
            upsertPostUserProfile(entity, account, post);

            positionToPostMap.put(index + 1, entity);
            postIdToEntityMap.put(post.idStr(), entity);
        }

        EventPostEntity sourcePost = positionToPostMap.get(1);
        for (int index = 1; index < posts.size(); index++) {
            PostRequest post = posts.get(index);
            EventPostEntity currentPost = postIdToEntityMap.get(post.idStr());
            EventPostEntity parentPost = postIdToEntityMap.get(post.inReplyToStatusIdStr());
            if (currentPost != null) {
                currentPost.setParentPostId(parentPost != null
                        ? parentPost.getId()
                        : sourcePost == null ? null : sourcePost.getId());
                PersistenceCallbackSupport.updateById(eventPostMapper, currentPost);
            }
        }

        return positionToPostMap;
    }

    private SocialAccountEntity upsertSocialAccount(PostRequest post) {
        String platformCode = "SOCIAL";
        String accountKey = buildAccountKey(post);
        SocialAccountEntity account = MapperQuerySupport.selectFirst(
                socialAccountMapper,
                new QueryWrapper<SocialAccountEntity>()
                        .eq("platform_code", platformCode)
                        .eq("platform_account_id", accountKey)
        );
        if (account == null) {
            account = new SocialAccountEntity();
            account.setPlatformCode(platformCode);
            account.setPlatformAccountId(accountKey);
        }

        account.setScreenName(truncate(normalizeOptional(post.user().screenName()), 100));
        account.setDisplayName(truncate(normalizeOptional(post.user().name()), 100));
        if (account.getId() == null) {
            PersistenceCallbackSupport.insert(socialAccountMapper, account);
        } else {
            PersistenceCallbackSupport.updateById(socialAccountMapper, account);
        }
        return account;
    }

    private void upsertPostUserProfile(EventPostEntity postEntity, SocialAccountEntity account, PostRequest post) {
        PostUserProfileEntity profile = MapperQuerySupport.selectFirst(
                postUserProfileMapper,
                new QueryWrapper<PostUserProfileEntity>().eq("post_id", postEntity.getId())
        );
        if (profile == null) {
            profile = new PostUserProfileEntity();
            profile.setPostId(postEntity.getId());
        }

        profile.setAccountId(account.getId());
        profile.setAccountDescription(truncate(normalizeOptional(post.user().description()), 500));
        profile.setFollowersCount(post.user().followersCount());
        profile.setFriendsCount(post.user().friendsCount());
        profile.setStatusesCount(post.user().statusesCount());
        profile.setVerified(post.user().verified());
        profile.setGeoEnabled(post.user().geoEnabled());
        profile.setAccountCreatedAt(dateTimeParser.parse(post.user().createdAt()));
        if (profile.getId() == null) {
            PersistenceCallbackSupport.insert(postUserProfileMapper, profile);
        } else {
            PersistenceCallbackSupport.updateById(postUserProfileMapper, profile);
        }

        applyAccountAndProfile(postEntity, account, profile);
    }

    private String buildAccountKey(PostRequest post) {
        return truncate(
                firstNonBlank(
                        post.user().screenName(),
                        post.user().name(),
                        post.idStr(),
                        post.id(),
                        "account_" + shortUuid()
                ),
                100
        );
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

        List<Long> accountIds = posts.stream()
                .map(EventPostEntity::getAccountId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new))
                .stream()
                .toList();
        List<Long> profileAccountIds = profilesByPostId.values().stream()
                .map(PostUserProfileEntity::getAccountId)
                .filter(Objects::nonNull)
                .toList();
        LinkedHashSet<Long> mergedAccountIds = new LinkedHashSet<>(accountIds);
        mergedAccountIds.addAll(profileAccountIds);

        Map<Long, SocialAccountEntity> accountsById = loadSocialAccounts(mergedAccountIds);
        for (EventPostEntity post : posts) {
            PostUserProfileEntity profile = profilesByPostId.get(post.getId());
            Long accountId = post.getAccountId() != null
                    ? post.getAccountId()
                    : profile == null ? null : profile.getAccountId();
            applyAccountAndProfile(post, accountsById.get(accountId), profile);
        }
        return posts;
    }

    private Map<Long, SocialAccountEntity> loadSocialAccounts(Collection<Long> accountIds) {
        if (accountIds == null || accountIds.isEmpty()) {
            return Map.of();
        }
        return PersistenceCallbackSupport.selectBatchIds(socialAccountMapper, accountIds).stream()
                .collect(Collectors.toMap(SocialAccountEntity::getId, Function.identity()));
    }

    private void applyAccountAndProfile(
            EventPostEntity postEntity,
            SocialAccountEntity account,
            PostUserProfileEntity profile
    ) {
        if (postEntity == null) {
            return;
        }
        if (account != null) {
            postEntity.setScreenName(account.getScreenName());
            postEntity.setDisplayName(account.getDisplayName());
        }
        if (profile != null) {
            postEntity.setAccountDescription(profile.getAccountDescription());
            postEntity.setFollowersCount(profile.getFollowersCount());
            postEntity.setFriendsCount(profile.getFriendsCount());
            postEntity.setStatusesCount(profile.getStatusesCount());
            postEntity.setVerified(profile.getVerified());
            postEntity.setGeoEnabled(profile.getGeoEnabled());
            postEntity.setAccountCreatedAt(profile.getAccountCreatedAt());
            return;
        }

        postEntity.setFollowersCount(0);
        postEntity.setFriendsCount(0);
        postEntity.setStatusesCount(0);
        postEntity.setVerified(Boolean.FALSE);
        postEntity.setGeoEnabled(Boolean.FALSE);
    }

    private LinkedHashMap<Integer, EventPostEntity> buildPositionToPostMap(List<EventPostEntity> posts) {
        LinkedHashMap<Integer, EventPostEntity> positionToPostMap = new LinkedHashMap<>();
        if (posts == null) {
            return positionToPostMap;
        }
        for (EventPostEntity post : posts) {
            if (post.getSortNo() != null) {
                positionToPostMap.put(post.getSortNo(), post);
            }
        }
        return positionToPostMap;
    }

    private void persistExplanation(Long resultId, Map<Integer, EventPostEntity> positionToPostMap, ExplanationResponse explanation) {
        if (explanation == null) {
            return;
        }

        persistTokens(resultId, explanation.sourceAttentionTokens(), "SOURCE_ATTENTION");
        persistTokens(resultId, explanation.topWords(), "TOP_WORD");
        persistNodes(resultId, positionToPostMap, explanation.topNodes(), explanation.projectionPoints());
        persistGraphEdges(resultId, positionToPostMap, explanation.propagationGraph());
    }

    private void replaceExplanation(Long resultId, Map<Integer, EventPostEntity> positionToPostMap, ExplanationResponse explanation) {
        deletePersistedExplanation(resultId);
        persistExplanation(resultId, positionToPostMap, explanation);
    }

    private void deletePersistedExplanation(Long resultId) {
        resultExplainTokenMapper.delete(new QueryWrapper<ResultExplainTokenEntity>().eq("result_id", resultId));
        resultExplainNodeMapper.delete(new QueryWrapper<ResultExplainNodeEntity>().eq("result_id", resultId));
        resultGraphEdgeMapper.delete(new QueryWrapper<ResultGraphEdgeEntity>().eq("result_id", resultId));
    }

    private boolean hasPersistedExplanation(Long resultId) {
        return MapperQuerySupport.exists(resultExplainTokenMapper, new QueryWrapper<ResultExplainTokenEntity>().eq("result_id", resultId))
                || MapperQuerySupport.exists(resultExplainNodeMapper, new QueryWrapper<ResultExplainNodeEntity>().eq("result_id", resultId))
                || MapperQuerySupport.exists(resultGraphEdgeMapper, new QueryWrapper<ResultGraphEdgeEntity>().eq("result_id", resultId));
    }

    private void persistTokens(Long resultId, List<TokenAttention> tokens, String tokenType) {
        if (tokens == null || tokens.isEmpty()) {
            return;
        }

        List<ResultExplainTokenEntity> entities = new ArrayList<>();
        for (TokenAttention token : tokens) {
            ResultExplainTokenEntity entity = new ResultExplainTokenEntity();
            entity.setResultId(resultId);
            entity.setTokenType(tokenType);
            entity.setToken(token.token());
            entity.setAttentionScore(toBigDecimal(token.attention()));
            entity.setPosition(token.position());
            entity.setRankNo(token.rank());
            entities.add(entity);
        }
        PersistenceCallbackSupport.insertBatch(resultExplainTokenMapper, entities);
    }

    private void persistNodes(
            Long resultId,
            Map<Integer, EventPostEntity> positionToPostMap,
            List<NodeAttention> topNodes,
            List<ProjectionPoint> projectionPoints
    ) {
        LinkedHashMap<Integer, ResultExplainNodeEntity> nodeMap = new LinkedHashMap<>();

        if (projectionPoints != null) {
            for (ProjectionPoint point : projectionPoints) {
                if (point.position() == null) {
                    continue;
                }
                ResultExplainNodeEntity entity = nodeMap.computeIfAbsent(
                        point.position(),
                        position -> newExplainNode(resultId, positionToPostMap.get(position))
                );
                applyIfPresent(point.screenName(), entity::setScreenName);
                applyIfPresent(point.postPreview(), entity::setPostPreview);
                applyIfPresent(point.attention(), value -> entity.setAttentionScore(toBigDecimal(value)));
                applyIfPresent(point.pathLength(), entity::setPathLength);
                applyIfPresent(point.x(), value -> entity.setProjectionX(toBigDecimal(value)));
                applyIfPresent(point.y(), value -> entity.setProjectionY(toBigDecimal(value)));
            }
        }

        if (topNodes != null) {
            for (NodeAttention node : topNodes) {
                if (node.position() == null) {
                    continue;
                }
                ResultExplainNodeEntity entity = nodeMap.computeIfAbsent(
                        node.position(),
                        position -> newExplainNode(resultId, positionToPostMap.get(position))
                );
                entity.setTopNode(Boolean.TRUE);
                applyIfPresent(node.rank(), entity::setRankNo);
                applyIfPresent(node.screenName(), entity::setScreenName);
                applyIfPresent(node.postPreview(), entity::setPostPreview);
                applyIfPresent(node.attention(), value -> entity.setAttentionScore(toBigDecimal(value)));
                applyIfPresent(node.pathLength(), entity::setPathLength);
            }
        }

        if (!nodeMap.isEmpty()) {
            PersistenceCallbackSupport.insertBatch(resultExplainNodeMapper, nodeMap.values());
        }
    }

    private ResultExplainNodeEntity newExplainNode(Long resultId, EventPostEntity postEntity) {
        ResultExplainNodeEntity entity = new ResultExplainNodeEntity();
        entity.setResultId(resultId);
        entity.setTopNode(Boolean.FALSE);
        if (postEntity != null) {
            entity.setPostId(postEntity.getId());
        }
        return entity;
    }

    private void persistGraphEdges(Long resultId, Map<Integer, EventPostEntity> positionToPostMap, PropagationGraph propagationGraph) {
        if (propagationGraph == null || propagationGraph.edges() == null || propagationGraph.edges().isEmpty()) {
            return;
        }

        Map<Integer, PropagationGraphNode> nodeByPosition = new LinkedHashMap<>();
        if (propagationGraph.nodes() != null) {
            for (PropagationGraphNode node : propagationGraph.nodes()) {
                if (node.position() != null) {
                    nodeByPosition.put(node.position(), node);
                }
            }
        }

        List<ResultGraphEdgeEntity> entities = new ArrayList<>();
        for (PropagationGraphEdge edge : propagationGraph.edges()) {
            ResultGraphEdgeEntity entity = new ResultGraphEdgeEntity();
            entity.setResultId(resultId);

            EventPostEntity sourcePost = positionToPostMap.get(edge.sourcePosition());
            EventPostEntity targetPost = positionToPostMap.get(edge.targetPosition());
            if (sourcePost != null) {
                entity.setFromPostId(sourcePost.getId());
                entity.setFromScreenName(sourcePost.getScreenName());
            }
            if (targetPost != null) {
                entity.setToPostId(targetPost.getId());
                entity.setToScreenName(targetPost.getScreenName());
            }

            PropagationGraphNode sourceNode = nodeByPosition.get(edge.sourcePosition());
            PropagationGraphNode targetNode = nodeByPosition.get(edge.targetPosition());
            if (sourceNode != null && sourceNode.screenName() != null && !sourceNode.screenName().isBlank()) {
                entity.setFromScreenName(sourceNode.screenName());
            }
            if (targetNode != null && targetNode.screenName() != null && !targetNode.screenName().isBlank()) {
                entity.setToScreenName(targetNode.screenName());
            }

            entities.add(entity);
        }

        PersistenceCallbackSupport.insertBatch(resultGraphEdgeMapper, entities);
    }

    private String generateBusinessNo(String prefix) {
        return prefix + "_" + LocalDateTime.now().format(NUMBER_FORMATTER) + "_" + shortUuid();
    }

    private List<DetectTaskEntity> findCandidateTasks(Long submitterUserId, PredictionRequest request) {
        Set<Long> seenTaskIds = new LinkedHashSet<>();
        List<DetectTaskEntity> candidates = new ArrayList<>();

        for (String fingerprint : List.of(buildRequestFingerprint(request), buildLegacyRequestFingerprint(request))) {
            if (!StringUtils.hasText(fingerprint)) {
                continue;
            }
            List<DetectTaskEntity> candidateTasks = detectTaskMapper.selectList(
                    new QueryWrapper<DetectTaskEntity>()
                            .eq("submitter_user_id", submitterUserId)
                            .eq("request_fingerprint", fingerprint)
                            .eq("task_status", "SUCCESS")
                            .orderByDesc("created_at")
                            .last("limit 1")
            );
            for (DetectTaskEntity task : candidateTasks) {
                if (task.getId() != null && !seenTaskIds.add(task.getId())) {
                    continue;
                }
                candidates.add(task);
            }
        }

        candidates.sort(Comparator.comparing(
                DetectTaskEntity::getCreatedAt,
                Comparator.nullsLast(Comparator.reverseOrder())
        ));
        return candidates;
    }

    private String buildRequestFingerprint(PredictionRequest request) {
        PredictionRequest fingerprintPayload = requestWithoutReferenceContext(request, null);
        return sha256Hex(currentModelScope(request == null ? null : request.modelLanguage()) + "::" + toJson(fingerprintPayload));
    }

    private String buildLegacyRequestFingerprint(PredictionRequest request) {
        return sha256Hex(
                currentModelScope(request == null ? null : request.modelLanguage())
                        + "::"
                        + toJson(requestWithoutReferenceContext(request, request == null ? null : request.eventId()))
        );
    }

    private PredictionRequest requestWithoutReferenceContext(PredictionRequest request, String eventIdOverride) {
        if (request == null) {
            return null;
        }
        return new PredictionRequest(
                eventIdOverride,
                request.modelLanguage(),
                null,
                request.sourcePost(),
                request.propagationPosts(),
                request.posts(),
                request.topK(),
                null
        );
    }

    private ManualReviewRequestEntity loadLatestReview(Long resultId) {
        if (resultId == null) {
            return null;
        }
        return manualReviewRequestMapper.selectList(
                        new QueryWrapper<ManualReviewRequestEntity>().eq("result_id", resultId)
                ).stream()
                .max(Comparator.comparing(
                        ManualReviewRequestEntity::getAppliedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .orElse(null);
    }

    private boolean hasFinalReviewedDecision(ManualReviewRequestEntity review) {
        return review != null
                && "FINISHED".equalsIgnoreCase(review.getStatus())
                && StringUtils.hasText(review.getFinalLabel());
    }

    private String currentModelScope(String language) {
        ModelVersionEntity model = resolveCurrentModelVersion(language);
        return model == null
                ? "ONLINE_MODEL_UNKNOWN:" + firstNonBlank(language, "en")
                : firstNonBlank(
                model.getVersionCode(),
                model.getArtifactPath(),
                model.getId() == null ? null : String.valueOf(model.getId())
        );
    }

    private ModelVersionEntity resolveCurrentModelVersion(String language) {
        String normalizedLanguage = firstNonBlank(language, "en");
        ModelVersionEntity model = MapperQuerySupport.selectFirst(
                modelVersionMapper,
                new QueryWrapper<ModelVersionEntity>()
                        .eq("is_current", true)
                        .eq("language_code", normalizedLanguage)
                        .orderByDesc("updated_at")
        );
        if (model != null) {
            return model;
        }
        return MapperQuerySupport.selectFirst(
                modelVersionMapper,
                new QueryWrapper<ModelVersionEntity>()
                        .eq("language_code", normalizedLanguage)
                        .eq("status", "AVAILABLE")
                        .orderByDesc("updated_at")
        );
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            byte[] digest = messageDigest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(digest.length * 2);
            for (byte current : digest) {
                builder.append(String.format("%02x", current));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available.", ex);
        }
    }

    private String shortUuid() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private BigDecimal toBigDecimal(Double value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize persistence payload.", ex);
        }
    }

    private <T> void applyIfPresent(T value, Consumer<T> consumer) {
        if (value != null) {
            consumer.accept(value);
        }
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private String normalizeOptional(String value) {
        String normalized = value == null ? null : value.trim();
        return StringUtils.hasText(normalized) ? normalized : null;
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
