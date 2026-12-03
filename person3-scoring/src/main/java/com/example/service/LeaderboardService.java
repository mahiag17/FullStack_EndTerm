package com.example.service;

import com.example.dto.LeaderboardDto;
import com.example.model.RaceResult;
import com.example.repository.RaceResultRepository;
import com.example.scoring.AntiCheatEngine;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class LeaderboardService {

    private static final List<RaceResult.ReviewStatus>
        ELIGIBLE_STATUSES = List.of(
            RaceResult.ReviewStatus.CLEAN,
            RaceResult.ReviewStatus.APPROVED
        );

    private final RaceResultRepository repository;

    public LeaderboardService(
        RaceResultRepository repository
    ) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public LeaderboardDto.Response getLeaderboard(
        String window,
        String mode,
        int page,
        int size
    ) {

        validatePagination(page, size);

        String normalizedWindow =
            normalizeWindow(window);

        String normalizedMode =
            normalizeMode(mode);

        Instant until = Instant.now();

        boolean allTime =
            normalizedWindow.equals("all-time");

        Instant from = switch (normalizedWindow) {

            case "daily" ->
                until.minus(1, ChronoUnit.DAYS);

            case "weekly" ->
                until.minus(7, ChronoUnit.DAYS);

            case "all-time" ->
                Instant.EPOCH;

            default ->
                throw new IllegalArgumentException(
                    "Invalid leaderboard window"
                );
        };

        var resultPage = repository.findLeaderboard(
            AntiCheatEngine.CompletionStatus.COMPLETED,
            ELIGIBLE_STATUSES,
            allTime,
            from,
            until,
            normalizedMode,
            PageRequest.of(page, size)
        );

        long rank = resultPage.getPageable()
            .getOffset() + 1;

        List<LeaderboardDto.Entry> entries =
            new ArrayList<>();

        for (RaceResult result : resultPage.getContent()) {

            entries.add(
                new LeaderboardDto.Entry(
                    rank++,
                    result.getId(),
                    result.getRacerId(),
                    result.getRaceId(),
                    result.getPassageMode(),
                    result.getWpm(),
                    result.getAccuracy(),
                    result.getElapsedSeconds(),
                    result.getFinishedAt()
                )
            );
        }

        return new LeaderboardDto.Response(
            normalizedWindow,
            normalizedMode,
            allTime ? null : from,
            until,
            resultPage.getNumber(),
            resultPage.getSize(),
            resultPage.getTotalElements(),
            resultPage.getTotalPages(),
            List.copyOf(entries)
        );
    }

    private static String normalizeWindow(
        String window
    ) {

        if (window == null || window.isBlank()) {

            throw new IllegalArgumentException(
                "Leaderboard window is required"
            );
        }

        String normalized = window
            .trim()
            .toLowerCase(Locale.ROOT);

        if (!List.of(
                "daily",
                "weekly",
                "all-time"
            ).contains(normalized)) {

            throw new IllegalArgumentException(
                "Window must be daily, weekly or all-time"
            );
        }

        return normalized;
    }

    private static String normalizeMode(
        String mode
    ) {

        if (mode == null || mode.isBlank()) {

            throw new IllegalArgumentException(
                "Passage mode is required"
            );
        }

        String normalized = mode
            .trim()
            .toUpperCase(Locale.ROOT);

        if (!normalized.matches("[A-Z0-9_-]{1,32}")) {

            throw new IllegalArgumentException(
                "Invalid passage mode"
            );
        }

        return normalized;
    }

    private static void validatePagination(
        int page,
        int size
    ) {

        if (page < 0 || size < 1 || size > 100) {

            throw new IllegalArgumentException(
                "Page must be non-negative and size must be 1-100"
            );
        }

        if ((long) page * size > Integer.MAX_VALUE) {

            throw new IllegalArgumentException(
                "Requested page is too large"
            );
        }
    }
}