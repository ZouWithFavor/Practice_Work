package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

public record PostRequest(
        @JsonProperty("id_str")
        @Size(max = 64, message = "帖子编号最多 64 个字符")
        String idStr,
        @Size(max = 64, message = "帖子编号最多 64 个字符")
        String id,
        @Size(max = 5000, message = "帖子正文最多 5000 个字符")
        String text,
        @JsonProperty("created_at")
        @Size(max = 40, message = "发布时间最多 40 个字符")
        String createdAt,
        @JsonProperty("in_reply_to_status_id_str")
        @Size(max = 64, message = "回复对象编号最多 64 个字符")
        String inReplyToStatusIdStr,
        @JsonProperty("in_reply_to_status_id")
        @Size(max = 64, message = "回复对象编号最多 64 个字符")
        String inReplyToStatusId,
        @Valid
        UserRequest user
) {
}
