package com.example.service;

import com.example.model.RaceResult;
import com.example.repository.AntiCheatFlagRepository;
import com.example.repository.RaceResultRepository;
import com.example.scoring.AntiCheatEngine;
import com.example.scoring.InputReconstructor;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
        "spring.datasource.url=jdbc:h2:mem:typerace_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
    }
)
class RaceResultServiceTest {

    private static final Instant START =
        Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private RaceResultService service;

    @Autowired
    private RaceResultRepository results;

    @Autowired
    private AntiCheatFlagRepository flags;

    private AntiCheatEngine engine() {

        return new AntiCheatEngine(
            "Hi",
            START,
            START.plusSeconds(60)
        );
    }

    private AntiCheatEngine.TimedOperation insert(
        String value,
        long millis
    ) {

        return new AntiCheatEngine.TimedOperation(
            new InputReconstructor.Operation(
                InputReconstructor.OperationType.INSERT,
                value
            ),
            millis
        );
    }

    private AntiCheatEngine completedEngine() {

        var engine = engine();

        var decision = engine.submit(
            1,
            List.of(
                insert("H", 100),
                insert("i", 300)
            ),
            START.plusSeconds(1)
        );

        assertTrue(decision.accepted());
        assertTrue(decision.score().completed());

        return engine;
    }

    @Test
    void persistsCompletedRaceResult() {

        var saved = service.saveFinalResult(
            101L,
            1L,
            "easy",
            completedEngine(),
            START.plusSeconds(2)
        );

        assertNotNull(saved.getId());

        var stored = results.findById(
            saved.getId()
        ).orElseThrow();

        assertEquals(
            24.0,
            stored.getWpm(),
            0.0001
        );

        assertEquals(
            100.0,
            stored.getAccuracy(),
            0.0001
        );

        assertEquals("EASY", stored.getPassageMode());

        assertEquals(
            RaceResult.ReviewStatus.CLEAN,
            stored.getReviewStatus()
        );

        assertTrue(stored.isLeaderboardEligible());

        assertEquals(
            START.plusSeconds(1),
            stored.getFinishedAt()
        );

        assertTrue(
            flags.findByRaceResult_Id(
                stored.getId()
            ).isEmpty()
        );
    }

    @Test
    void persistsSuspiciousResultAndEvidence() {

        var engine = engine();

        var rejected = engine.submit(
            1,
            List.of(insert("Hi", 100)),
            START.plusMillis(200)
        );

        assertFalse(rejected.accepted());

        var completed = engine.submit(
            1,
            List.of(
                insert("H", 300),
                insert("i", 500)
            ),
            START.plusSeconds(1)
        );

        assertTrue(completed.accepted());

        var saved = service.saveFinalResult(
            102L,
            2L,
            "EASY",
            engine,
            START.plusSeconds(2)
        );

        var stored = results.findById(
            saved.getId()
        ).orElseThrow();

        assertEquals(
            RaceResult.ReviewStatus.PENDING_REVIEW,
            stored.getReviewStatus()
        );

        assertFalse(stored.isLeaderboardEligible());

        var evidence = flags.findByRaceResult_Id(
            saved.getId()
        );

        assertEquals(1, evidence.size());

        assertEquals(
            AntiCheatEngine.FlagType.MULTI_CHARACTER_INSERT,
            evidence.get(0).getFlagType()
        );

        assertEquals(
            1,
            evidence.get(0).getBatchSequence()
        );
    }

    @Test
    void persistsTimedOutResult() {

        var engine = engine();

        engine.submit(
            1,
            List.of(insert("H", 100)),
            START.plusSeconds(1)
        );

        var saved = service.saveFinalResult(
            103L,
            3L,
            "EASY",
            engine,
            START.plusSeconds(70)
        );

        var stored = results.findById(
            saved.getId()
        ).orElseThrow();

        assertEquals(
            AntiCheatEngine.CompletionStatus.TIMED_OUT,
            stored.getCompletionStatus()
        );

        assertEquals(
            START.plusSeconds(60),
            stored.getFinishedAt()
        );

        assertEquals(
            0.2,
            stored.getWpm(),
            0.0001
        );

        assertFalse(stored.isLeaderboardEligible());
    }

    @Test
    void preventsDuplicateRaceResults() {

        service.saveFinalResult(
            104L,
            4L,
            "EASY",
            completedEngine(),
            START.plusSeconds(2)
        );

        assertThrows(
            DataIntegrityViolationException.class,
            () -> service.saveFinalResult(
                104L,
                4L,
                "EASY",
                completedEngine(),
                START.plusSeconds(2)
            )
        );

        assertTrue(
            results.findByRaceIdAndRacerId(
                104L,
                4L
            ).isPresent()
        );
    }

    @Test
    void rejectsUnfinishedRaceBeforeDeadline() {

        assertThrows(
            IllegalStateException.class,
            () -> service.saveFinalResult(
                105L,
                5L,
                "EASY",
                engine(),
                START.plusSeconds(10)
            )
        );

        assertTrue(
            results.findByRaceIdAndRacerId(
                105L,
                5L
            ).isEmpty()
        );
    }
}