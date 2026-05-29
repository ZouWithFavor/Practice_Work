package com.fakenews.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ProjectionPoint(
        Integer position,
        @JsonProperty("screen_name")
        String screenName,
        @JsonProperty("display_name")
        String displayName,
        @JsonProperty("path_length")
        Integer pathLength,
        @JsonProperty("is_source_post")
        Boolean isSourcePost,
        @JsonProperty("post_preview")
        String postPreview,
        Double attention,
        Boolean verified,
        Double x,
        Double y
) {
}
