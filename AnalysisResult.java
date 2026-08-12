package com.intelliquery.model;

import java.util.List;

public record AnalysisResult(
        boolean valid,
        String message,
        int score,
        String risk,
        String complexity,
        List<Issue> issues,
        List<String> recommendations,
        String optimizedQuery,
        QueryMetrics metrics
) {
    public static AnalysisResult error(String message) {
        return new AnalysisResult(false, message, 0, "N/A", "N/A",
                List.of(), List.of(), null, null);
    }
}
