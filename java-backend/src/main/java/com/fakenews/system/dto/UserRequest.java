package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UserRequest(
        @JsonProperty("screen_name")
        @Size(max = 100, message = "账号名称最多 100 个字符")
        String screenName,
        @Size(max = 100, message = "显示名称最多 100 个字符")
        String name,
        @Size(max = 500, message = "账号简介最多 500 个字符")
        String description,
        @JsonProperty("followers_count")
        @Min(value = 0, message = "粉丝数不能为负数")
        Integer followersCount,
        @JsonProperty("friends_count")
        @Min(value = 0, message = "关注数不能为负数")
        Integer friendsCount,
        @JsonProperty("statuses_count")
        @Min(value = 0, message = "发帖数不能为负数")
        Integer statusesCount,
        Boolean verified,
        @JsonProperty("geo_enabled")
        Boolean geoEnabled,
        @JsonProperty("created_at")
        @Size(max = 40, message = "账号创建时间最多 40 个字符")
        String createdAt
) {
    public UserRequest {
        followersCount = followersCount == null ? 0 : followersCount;
        friendsCount = friendsCount == null ? 0 : friendsCount;
        statusesCount = statusesCount == null ? 0 : statusesCount;
        verified = verified == null ? false : verified;
        geoEnabled = geoEnabled == null ? false : geoEnabled;
    }
}
