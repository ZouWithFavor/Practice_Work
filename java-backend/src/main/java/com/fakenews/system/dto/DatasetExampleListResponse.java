package com.fakenews.system.dto;

import java.util.List;

public record DatasetExampleListResponse(
        String dataset,
        String language,
        int count,
        List<DatasetExampleSummary> items
) {
    public DatasetExampleListResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
