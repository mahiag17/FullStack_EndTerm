package com.example.scoring;

import org.junit.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.Assert.*;
import static com.example.scoring.AntiCheatEngine.FlagType.*;
import static com.example.scoring.AntiCheatEngine.CompletionStatus.*;
import static com.example.scoring.InputReconstructor.OperationType.*;

public class RaceFinalizationTest {

    private static final Instant START =
        Instant.parse("2026-01-01T10:00:00Z");

    private static final Instant DEADLINE =
        START.plusSeconds(120);

    private AntiCheatEngine engine(String passage) {

        return new AntiCheatEngine(
            passage,
            START,
            DEADLINE
        );
    }

    private AntiCheatEngine.TimedOperation insert(
        String value,
        long millis
    ) {

        return new AntiCheatEngine.TimedOperation(
            new InputReconstructor.Operation(
                INSERT,
                value
            ),
            millis
        );
    }

    @Test
    public void completedResultRetainsFlagEvidence() {

        var engine = engine("Hi");

        var invalid = engine.submit(
            1,
            List.of(insert("Hi", 100)),
            START.plusMillis(200)
        );

        assertFalse(invalid.accepted());

        var finished = engine.submit(
            1,
            List.of(
                insert("H", 300),
                insert("i", 500)
            ),
            START.plusSeconds(1)
        );

        assertTrue(finished.accepted());

        var result = engine.finalizeRace(
            START.plusSeconds(5)
        );

        assertEquals(COMPLETED, result.status());

        assertEquals(
            START.plusSeconds(1),
            result.finishedAt()
        );

        assertEquals(
            24.0,
            result.score().wpm(),
            0.0001
        );

        assertEquals(1, result.flags().size());

        assertEquals(
            MULTI_CHARACTER_INSERT,
            result.flags().get(0).type()
        );
    }

    @Test
    public void timeoutUsesOfficialDeadline() {

        var engine = engine("Hello");

        engine.submit(
            1,
            List.of(insert("H", 100)),
            START.plusSeconds(1)
        );

        var result = engine.finalizeRace(
            DEADLINE.plusSeconds(10)
        );

        assertEquals(TIMED_OUT, result.status());

        assertEquals(
            DEADLINE,
            result.finishedAt()
        );

        assertEquals(
            120.0,
            result.score().elapsedSeconds(),
            0.0001
        );

        assertEquals(
            0.1,
            result.score().wpm(),
            0.0001
        );

        assertEquals(
            20.0,
            result.score().progress(),
            0.0001
        );

        assertFalse(result.score().completed());

        // Repeated finalization must return the same result.
        assertEquals(
            result,
            engine.finalizeRace(
                DEADLINE.plusSeconds(20)
            )
        );

        var late = engine.submit(
            2,
            List.of(insert("e", 1000)),
            DEADLINE.plusSeconds(21)
        );

        assertFalse(late.accepted());

        assertEquals(
            result.score(),
            engine.scoreSnapshot()
        );
    }

    @Test(expected = IllegalStateException.class)
    public void rejectsPrematureFinalization() {

        var engine = engine("Hello");

        engine.finalizeRace(
            START.plusSeconds(10)
        );
    }

    @Test
    public void rejectsInputExactlyAtDeadline() {

        var engine = engine("Hello");

        var result = engine.submit(
            1,
            List.of(insert("H", 100)),
            DEADLINE
        );

        assertFalse(result.accepted());

        assertEquals(
            "",
            engine.inputSnapshot().typedText()
        );

        assertEquals(
            TIMED_OUT,
            engine.finalizeRace(DEADLINE).status()
        );
    }
}