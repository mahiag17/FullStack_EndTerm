package com.example.service;

import com.example.dto.ProfileTrendsDto;
import com.example.model.RaceResult;
import com.example.repository.RaceResultRepository;
import com.example.scoring.AntiCheatEngine;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

@Service
public class ProfileTrendsService {

    private static final List<RaceResult.ReviewStatus>
        ELIGIBLE_STATUSES = List.of(
            RaceResult.ReviewStatus.CLEAN,
            RaceResult.ReviewStatus.APPROVED
        );

    private final RaceResultRepository repository;

    public ProfileTrendsService(
        RaceResultRepository repository
    ) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ProfileTrendsDto.Response getTrends(
        Long racerId,
        String mode,
        int limit
    ) {

        if (racerId == null || racerId <= 0) {
            throw new IllegalArgumentException(
                "Racer ID must be positive"
            );
        }

        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException(
                "Limit must be between 1 and 100"
            );
        }

        String normalizedMode = normalizeMode(mode);

        Instant now = Instant.now();

        var recent = repository.findProfileTrends(
            racerId,
            AntiCheatEngine.CompletionStatus.COMPLETED,
            ELIGIBLE_STATUSES,
            normalizedMode,
            now,
            PageRequest.of(0, limit)
        );

        List<RaceResult> chronological =
            new ArrayList<>(recent);

        Collections.reverse(chronological);

        List<ProfileTrendsDto.RacePoint> points =
            chronological.stream()
                .map(this::toPoint)
                .toList();

        return new ProfileTrendsDto.Response(
            racerId,
            normalizedMode,
            limit,
            now,
            summarize(points),
            points
        );
    }

    private ProfileTrendsDto.RacePoint toPoint(
        RaceResult result
    ) {

        return new ProfileTrendsDto.RacePoint(
            result.getId(),
            result.getRaceId(),
            result.getPassageMode(),
            result.getWpm(),
            result.getAccuracy(),
            result.getElapsedSeconds(),
            result.getFinishedAt()
        );
    }

    private ProfileTrendsDto.Summary summarize(
        List<ProfileTrendsDto.RacePoint> points
    ) {

        if (points.isEmpty()) {

            return new ProfileTrendsDto.Summary(
                0,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                null,
                0.0
            );
        }

        double averageWpm = points.stream()
            .mapToDouble(
                ProfileTrendsDto.RacePoint::wpm
            )
            .average()
            .orElse(0.0);

        double bestWpm = points.stream()
            .mapToDouble(
                ProfileTrendsDto.RacePoint::wpm
            )
            .max()
            .orElse(0.0);

        double averageAccuracy = points.stream()
            .mapToDouble(
                ProfileTrendsDto.RacePoint::accuracy
            )
            .average()
            .orElse(0.0);

        double bestAccuracy = points.stream()
            .mapToDouble(
                ProfileTrendsDto.RacePoint::accuracy
            )
            .max()
            .orElse(0.0);

        var first = points.get(0);

        var latest = points.get(
            points.size() - 1
        );

        double wpmChange =
            latest.wpm() - first.wpm();

        Double wpmChangePercent =
            first.wpm() > 0
                ? wpmChange * 100.0 / first.wpm()
                : null;

        double accuracyChange =
            latest.accuracy() - first.accuracy();

        return new ProfileTrendsDto.Summary(
            points.size(),
            averageWpm,
            bestWpm,
            averageAccuracy,
            bestAccuracy,
            first.wpm(),
            latest.wpm(),
            wpmChange,
            wpmChangePercent,
            accuracyChange
        );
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
}