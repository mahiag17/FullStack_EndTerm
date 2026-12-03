package com.example.service;

import com.example.model.RaceResult;
import com.example.repository.RaceResultRepository;
import com.example.scoring.AntiCheatEngine;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

@Service
public class RaceResultService {

    private final RaceResultRepository repository;

    public RaceResultService(
        RaceResultRepository repository
    ) {

        this.repository = repository;
    }

    @Transactional
    public RaceResult saveFinalResult(
        Long raceId,
        Long racerId,
        String passageMode,
        AntiCheatEngine engine,
        Instant serverObservedAt
    ) {

        if (raceId == null || raceId <= 0
                || racerId == null || racerId <= 0) {

            throw new IllegalArgumentException(
                "Valid race and racer IDs are required"
            );
        }

        if (passageMode == null
                || passageMode.isBlank()) {

            throw new IllegalArgumentException(
                "Passage mode is required"
            );
        }

        String mode = passageMode
            .trim()
            .toUpperCase(Locale.ROOT);

        if (!mode.matches("[A-Z0-9_-]{1,32}")) {

            throw new IllegalArgumentException(
                "Invalid passage mode"
            );
        }

        Objects.requireNonNull(
            engine,
            "Anti-cheat engine is required"
        );

        Objects.requireNonNull(
            serverObservedAt,
            "Server observation time is required"
        );

        var finalResult = engine.finalizeRace(
            serverObservedAt
        );

        RaceResult entity = new RaceResult(
            raceId,
            racerId,
            mode,
            finalResult
        );

        return repository.saveAndFlush(entity);
    }
}