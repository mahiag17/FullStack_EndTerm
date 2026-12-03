package com.example.dto;

import java.time.Instant;
import java.util.List;

public final class LeaderboardDto {

    private LeaderboardDto() {}

    public record Entry(
        long rank,
        Long resultId,
        Long racerId,
        Long raceId,
        String passageMode,
        double wpm,
        double accuracy,
        double elapsedSeconds,
        Instant finishedAt
    ) {}

    public record Response(
        String window,
        String mode,
        Instant from,
        Instant until,
        int page,
        int size,
        long totalElements,
        int totalPages,
        List<Entry> entries
    ) {}
}