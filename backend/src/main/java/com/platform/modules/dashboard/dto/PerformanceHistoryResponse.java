package com.platform.modules.dashboard.dto;

import java.util.List;

public record PerformanceHistoryResponse(
    List<PerformancePoint> points,
    double averagePercentage,
    String trend
) {
    public record PerformancePoint(
        String attemptId,
        String examTitle,
        double percentage,
        String finishedAt
    ) {}
}
