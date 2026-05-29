package com.fakenews.system.support;

import com.fakenews.system.dto.PostRequest;
import com.fakenews.system.dto.PredictionRequest;
import com.fakenews.system.dto.UserRequest;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class PredictionRequestNormalizer {

    private static final String DEFAULT_CREATED_AT = "Thu Jan 01 00:00:00 +0000 1970";
    private static final DateTimeFormatter EVENT_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    public PredictionRequest normalize(PredictionRequest request) {
        return normalize(request, request.topK());
    }

    public PredictionRequest normalize(PredictionRequest request, Integer topKOverride) {
        List<PostRequest> assembledPosts = assemblePosts(request);
        if (assembledPosts.isEmpty()) {
            throw new IllegalArgumentException("请至少提供一条原始内容。");
        }

        List<PostRequest> normalizedPosts = new ArrayList<>(assembledPosts.size());
        for (int index = 0; index < assembledPosts.size(); index++) {
            normalizedPosts.add(sanitizePost(assembledPosts.get(index), "post_" + (index + 1)));
        }

        PostRequest sourcePost = stripParentReference(normalizedPosts.get(0));
        normalizedPosts.set(0, sourcePost);

        String sourcePostId = sourcePost.idStr();
        for (int index = 1; index < normalizedPosts.size(); index++) {
            PostRequest post = normalizedPosts.get(index);
            String parentId = firstNonBlank(post.inReplyToStatusIdStr(), post.inReplyToStatusId(), sourcePostId);
            normalizedPosts.set(
                    index,
                    new PostRequest(
                            post.idStr(),
                            post.id(),
                            post.text(),
                            post.createdAt(),
                            parentId,
                            parentId,
                            post.user()
                    )
            );
        }

        boolean allowDatasetArtifacts = request.referenceContext() != null;
        int topK = topKOverride == null || topKOverride <= 0 ? 8 : topKOverride;
        if (topK > 20) {
            throw new IllegalArgumentException("重点展示数量请填写 1 到 20 之间的整数。");
        }
        if (allowDatasetArtifacts) {
            normalizeMissingParentReferences(normalizedPosts, sourcePostId);
        }
        validateNormalizedPosts(normalizedPosts, allowDatasetArtifacts);
        String eventCode = firstNonBlank(request.eventId(), sourcePostId, generateEventCode());

        return new PredictionRequest(
                eventCode,
                request.modelLanguage(),
                request.artifactPath(),
                sourcePost,
                List.copyOf(normalizedPosts.subList(1, normalizedPosts.size())),
                List.copyOf(normalizedPosts),
                topK,
                request.referenceContext()
        );
    }

    private List<PostRequest> assemblePosts(PredictionRequest request) {
        if (request.posts() != null && !request.posts().isEmpty()) {
            return request.posts();
        }

        if (request.sourcePost() == null) {
            return List.of();
        }

        List<PostRequest> posts = new ArrayList<>();
        posts.add(request.sourcePost());
        if (request.propagationPosts() != null && !request.propagationPosts().isEmpty()) {
            posts.addAll(request.propagationPosts());
        }
        return posts;
    }

    private void normalizeMissingParentReferences(List<PostRequest> posts, String sourcePostId) {
        Set<String> postIds = new LinkedHashSet<>();
        for (PostRequest post : posts) {
            if (!isBlank(post.idStr())) {
                postIds.add(post.idStr());
            }
        }
        for (int index = 1; index < posts.size(); index++) {
            PostRequest post = posts.get(index);
            String parentId = firstNonBlank(post.inReplyToStatusIdStr(), post.inReplyToStatusId(), sourcePostId);
            if (!postIds.contains(parentId)) {
                parentId = sourcePostId;
            }
            posts.set(
                    index,
                    new PostRequest(
                            post.idStr(),
                            post.id(),
                            post.text(),
                            post.createdAt(),
                            parentId,
                            parentId,
                            post.user()
                    )
            );
        }
    }

    private void validateNormalizedPosts(List<PostRequest> posts, boolean allowMissingParentReferences) {
        if (posts == null || posts.isEmpty()) {
            throw new IllegalArgumentException("请至少提供一条原始内容。");
        }
        if (isBlank(posts.get(0).text())) {
            throw new IllegalArgumentException("原始内容还没有填写，先补充新闻正文再检测。");
        }

        Set<String> postIds = new LinkedHashSet<>();
        for (int index = 0; index < posts.size(); index++) {
            PostRequest post = posts.get(index);
            if (!postIds.add(post.idStr())) {
                throw new IllegalArgumentException("帖子编号存在重复，请为原始内容和传播节点使用不同编号。");
            }
            if (index > 0 && isBlank(post.text())) {
                throw new IllegalArgumentException("第 " + index + " 个传播节点还没有填写传播内容，补充文字或删除该节点。");
            }
        }

        for (int index = 1; index < posts.size(); index++) {
            PostRequest post = posts.get(index);
            if (!allowMissingParentReferences && !postIds.contains(post.inReplyToStatusIdStr())) {
                throw new IllegalArgumentException("第 " + index + " 个传播节点的回复对象编号找不到。");
            }
        }
    }

    private PostRequest sanitizePost(PostRequest rawPost, String fallbackPostId) {
        if (rawPost == null) {
            return new PostRequest(
                    fallbackPostId,
                    fallbackPostId,
                    "",
                    DEFAULT_CREATED_AT,
                    null,
                    null,
                    sanitizeUser(null)
            );
        }

        String postId = firstNonBlank(rawPost.idStr(), rawPost.id(), fallbackPostId);
        String parentId = firstNonBlank(rawPost.inReplyToStatusIdStr(), rawPost.inReplyToStatusId(), null);
        return new PostRequest(
                postId,
                postId,
                rawPost.text() == null ? "" : rawPost.text().trim(),
                firstNonBlank(rawPost.createdAt(), DEFAULT_CREATED_AT),
                parentId,
                parentId,
                sanitizeUser(rawPost.user())
        );
    }

    private PostRequest stripParentReference(PostRequest sourcePost) {
        return new PostRequest(
                sourcePost.idStr(),
                sourcePost.id(),
                sourcePost.text(),
                sourcePost.createdAt(),
                null,
                null,
                sourcePost.user()
        );
    }

    private UserRequest sanitizeUser(UserRequest rawUser) {
        if (rawUser == null) {
            return new UserRequest("", "", "", 0, 0, 0, false, false, DEFAULT_CREATED_AT);
        }

        return new UserRequest(
                firstNonBlank(rawUser.screenName(), ""),
                firstNonBlank(rawUser.name(), ""),
                firstNonBlank(rawUser.description(), ""),
                rawUser.followersCount() == null ? 0 : rawUser.followersCount(),
                rawUser.friendsCount() == null ? 0 : rawUser.friendsCount(),
                rawUser.statusesCount() == null ? 0 : rawUser.statusesCount(),
                Boolean.TRUE.equals(rawUser.verified()),
                Boolean.TRUE.equals(rawUser.geoEnabled()),
                firstNonBlank(rawUser.createdAt(), DEFAULT_CREATED_AT)
        );
    }

    private String generateEventCode() {
        return "event_" + LocalDateTime.now().format(EVENT_TIME_FORMATTER) + "_" + shortUuid();
    }

    private String shortUuid() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private String firstNonBlank(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate.trim();
            }
        }
        return null;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
