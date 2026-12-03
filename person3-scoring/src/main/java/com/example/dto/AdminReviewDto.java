package com.example.dto;

import java.time.Instant;
import java.util.List;

public final class AdminReviewDto {

    private AdminReviewDto() {}

    public record FlagEvidence(
        Long id,
        String type,
        long batchSequence,
        Instant observedAt,
        String detail
    ) {}

    public record Result(
        Long id,
        Long raceId,
        Long racerId,
        String passageMode,
        double wpm,
        double accuracy,
        double progress,
        String completionStatus,
        String reviewStatus,
        Instant finishedAt,
        String reviewedBy,
        Instant reviewedAt,
        boolean leaderboardEligible,
        List<FlagEvidence> flags
    ) {}

    public record ResultPage(
        List<Result> results,
        int page,
        int size,
        long totalElements,
        int totalPages
    ) {}
}