package com.example.scoring;

import org.junit.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;
import static com.example.scoring.AntiCheatEngine.FlagType.*;
import static com.example.scoring.InputReconstructor.OperationType.*;

public class AntiCheatHardeningTest {

    private static final Instant START =
        Instant.parse("2026-01-01T10:00:00Z");

    private AntiCheatEngine engine(int length) {

        return new AntiCheatEngine(
            "A".repeat(length),
            START,
            START.plusSeconds(120)
        );
    }

    private List<AntiCheatEngine.TimedOperation> batch(
        int count,
        long firstMillis,
        long intervalMillis
    ) {

        List<AntiCheatEngine.TimedOperation> items =
            new ArrayList<>();

        for (int i = 0; i < count; i++) {

            items.add(
                new AntiCheatEngine.TimedOperation(
                    new InputReconstructor.Operation(
                        INSERT,
                        "A"
                    ),
                    firstMillis + i * intervalMillis
                )
            );
        }

        return items;
    }

    @Test
    public void detectsExtremeShortRaceCompletion() {

        var engine = engine(30);

        var result = engine.submit(
            1,
            batch(30, 10, 20),
            START.plusMillis(800)
        );

        assertTrue(result.accepted());
        assertTrue(result.score().completed());

        assertEquals(
            450.0,
            result.score().wpm(),
            0.0001
        );

        assertTrue(
            result.flags().contains(
                EXTREME_COMPLETION_SPEED
            )
        );

        // Old sustained-WPM requirements are not reached.
        assertFalse(
            result.flags().contains(SUPERHUMAN_WPM)
        );
    }

    @Test
    public void retainsExtremeSpeedEvidenceInFinalResult() {

        var engine = engine(30);

        engine.submit(
            1,
            batch(30, 10, 20),
            START.plusMillis(800)
        );

        var result = engine.finalizeRace(
            START.plusSeconds(5)
        );

        assertEquals(
            START.plusMillis(800),
            result.finishedAt()
        );

        assertTrue(
            result.flags().stream()
                .anyMatch(flag ->
                    flag.type()
                        == EXTREME_COMPLETION_SPEED
                )
        );
    }

    @Test
    public void normalShortRaceDoesNotTriggerExtremeSpeed() {

        var engine = engine(30);

        var result = engine.submit(
            1,
            batch(30, 100, 150),
            START.plusSeconds(6)
        );

        assertTrue(result.accepted());
        assertTrue(result.score().completed());

        assertEquals(
            60.0,
            result.score().wpm(),
            0.0001
        );

        assertFalse(
            result.flags().contains(
                EXTREME_COMPLETION_SPEED
            )
        );
    }

    @Test
    public void verySmallPassageDoesNotTriggerExtremeSpeed() {

        var engine = engine(2);

        var result = engine.submit(
            1,
            batch(2, 1, 1),
            START.plusMillis(10)
        );

        assertTrue(result.accepted());
        assertTrue(result.score().completed());

        assertTrue(
            result.score().wpm() > 350.0
        );

        assertFalse(
            result.flags().contains(
                EXTREME_COMPLETION_SPEED
            )
        );
    }

    @Test
    public void detectsServerObservedInsertionBurst() {

        var engine = engine(150);

        var first = engine.submit(
            1,
            batch(32, 100, 60),
            START.plusMillis(4000)
        );

        assertTrue(first.accepted());

        assertFalse(
            first.flags().contains(
                SERVER_INSERTION_BURST
            )
        );

        var second = engine.submit(
            2,
            batch(32, 2020, 60),
            START.plusMillis(4100)
        );

        assertTrue(second.accepted());

        assertTrue(
            second.flags().contains(
                SERVER_INSERTION_BURST
            )
        );

        // Client timestamps do not indicate a pasted burst.
        assertFalse(
            second.flags().contains(PASTED_BURST)
        );
    }

    @Test
    public void doesNotFlagSpreadOutServerArrivals() {

        var engine = engine(150);

        var first = engine.submit(
            1,
            batch(32, 100, 60),
            START.plusMillis(4000)
        );

        var second = engine.submit(
            2,
            batch(32, 2020, 60),
            START.plusMillis(5100)
        );

        assertTrue(first.accepted());
        assertTrue(second.accepted());

        assertFalse(
            second.flags().contains(
                SERVER_INSERTION_BURST
            )
        );
    }

    @Test
    public void rejectedBatchDoesNotCountTowardsServerBurst() {

        var engine = engine(150);

        var accepted = engine.submit(
            1,
            batch(32, 100, 60),
            START.plusMillis(4000)
        );

        assertTrue(accepted.accepted());

        var invalidBatch =
            new ArrayList<>(batch(31, 2020, 30));

        invalidBatch.add(
            new AntiCheatEngine.TimedOperation(
                new InputReconstructor.Operation(
                    DELETE,
                    "invalid"
                ),
                3000
            )
        );

        var rejected = engine.submit(
            2,
            invalidBatch,
            START.plusMillis(4100)
        );

        assertFalse(rejected.accepted());

        var retry = engine.submit(
            2,
            batch(31, 2020, 30),
            START.plusMillis(4200)
        );

        assertTrue(retry.accepted());

        assertEquals(
            63,
            engine.inputSnapshot().totalInsertions()
        );

        assertFalse(
            retry.flags().contains(
                SERVER_INSERTION_BURST
            )
        );
    }

    @Test
    public void recordsServerBurstFlagOnlyOnce() {

        var engine = engine(150);

        engine.submit(
            1,
            batch(32, 100, 30),
            START.plusMillis(4000)
        );

        var second = engine.submit(
            2,
            batch(32, 1060, 30),
            START.plusMillis(4100)
        );

        var third = engine.submit(
            3,
            batch(32, 2020, 30),
            START.plusMillis(4200)
        );

        assertTrue(second.accepted());
        assertTrue(third.accepted());

        assertTrue(
            second.newFlags().stream()
                .anyMatch(flag ->
                    flag.type()
                        == SERVER_INSERTION_BURST
                )
        );

        assertFalse(
            third.newFlags().stream()
                .anyMatch(flag ->
                    flag.type()
                        == SERVER_INSERTION_BURST
                )
        );

        assertEquals(
            1L,
            engine.flagEvidence().stream()
                .filter(flag ->
                    flag.type()
                        == SERVER_INSERTION_BURST
                )
                .count()
        );
    }
}