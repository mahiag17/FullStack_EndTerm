package com.example.dto;

import java.time.Instant;
import java.util.List;

public final class ProfileTrendsDto {

    private ProfileTrendsDto() {}

    public record RacePoint(
        Long resultId,
        Long raceId,
        String passageMode,
        double wpm,
        double accuracy,
        double elapsedSeconds,
        Instant finishedAt
    ) {}

    public record Summary(
        int raceCount,
        double averageWpm,
        double bestWpm,
        double averageAccuracy,
        double bestAccuracy,
        double firstWpm,
        double latestWpm,
        double wpmChange,
        Double wpmChangePercent,
        double accuracyChange
    ) {}

    public record Response(
        Long racerId,
        String mode,
        int limit,
        Instant generatedAt,
        Summary summary,
        List<RacePoint> races
    ) {}
}