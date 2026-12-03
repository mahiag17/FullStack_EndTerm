package com.example.scoring;

import java.time.Duration;
import java.time.Instant;

public final class ScoringEngine {

    private ScoringEngine() {}

    public record ScoreSnapshot(
        double wpm,
        double accuracy,
        double progress,
        int correctCharacters,
        int correctPrefixLength,
        int typedCharacters,
        int passageLength,
        long totalInsertions,
        long correctInsertions,
        long incorrectInsertions,
        double elapsedSeconds,
        boolean completed
    ) {}

    public static ScoreSnapshot calculate(
        String passage,
        InputReconstructor.Snapshot input,
        Instant raceStartedAt,
        Instant observedAt
    ) {

        validate(
            passage,
            input,
            raceStartedAt,
            observedAt
        );

        int[] expected = passage.codePoints().toArray();

        int[] actual = input.typedText()
            .codePoints()
            .toArray();

        int correctCharacters = 0;
        int correctPrefixLength = 0;

        int comparisonLength = Math.min(
            expected.length,
            actual.length
        );

        // Count characters matching their expected positions.
        for (int i = 0; i < comparisonLength; i++) {

            if (expected[i] == actual[i]) {
                correctCharacters++;
            }
        }

        // Count uninterrupted correct characters.
        for (int i = 0; i < comparisonLength; i++) {

            if (expected[i] != actual[i]) {
                break;
            }

            correctPrefixLength++;
        }

        Duration duration = Duration.between(
            raceStartedAt,
            observedAt
        );

        double elapsedSeconds =
            duration.getSeconds()
            + duration.getNano() / 1_000_000_000.0;

        double wpm = elapsedSeconds > 0
            ? correctCharacters * 12.0 / elapsedSeconds
            : 0.0;

        double accuracy = input.totalInsertions() > 0
            ? input.correctInsertions() * 100.0
                / input.totalInsertions()
            : 0.0;

        double progress =
            correctPrefixLength * 100.0
            / expected.length;

        boolean completed =
            passage.equals(input.typedText());

        return new ScoreSnapshot(
            wpm,
            accuracy,
            progress,
            correctCharacters,
            correctPrefixLength,
            actual.length,
            expected.length,
            input.totalInsertions(),
            input.correctInsertions(),
            input.incorrectInsertions(),
            elapsedSeconds,
            completed
        );
    }

    private static void validate(
        String passage,
        InputReconstructor.Snapshot input,
        Instant raceStartedAt,
        Instant observedAt
    ) {

        if (passage == null || passage.isEmpty()) {
            throw new IllegalArgumentException(
                "Passage cannot be empty"
            );
        }

        if (input == null || input.typedText() == null) {
            throw new IllegalArgumentException(
                "Input snapshot is required"
            );
        }

        if (raceStartedAt == null || observedAt == null) {
            throw new IllegalArgumentException(
                "Server timestamps are required"
            );
        }

        if (observedAt.isBefore(raceStartedAt)) {
            throw new IllegalArgumentException(
                "Observation cannot precede race start"
            );
        }

        if (input.totalInsertions() < 0
                || input.correctInsertions() < 0
                || input.incorrectInsertions() < 0
                || input.correctInsertions()
                    > input.totalInsertions()
                || input.incorrectInsertions()
                    != input.totalInsertions()
                        - input.correctInsertions()) {

            throw new IllegalArgumentException(
                "Invalid insertion counters"
            );
        }
    }
}