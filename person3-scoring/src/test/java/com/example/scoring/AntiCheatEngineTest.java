package com.example.scoring;

import org.junit.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;
import static com.example.scoring.AntiCheatEngine.FlagType.*;
import static com.example.scoring.InputReconstructor.OperationType.*;

public class AntiCheatEngineTest {

    private static final Instant START =
        Instant.parse("2026-01-01T10:00:00Z");

    private AntiCheatEngine engine(String passage) {

        return new AntiCheatEngine(
            passage,
            START,
            START.plusSeconds(120)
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
    public void acceptsNormalTyping() {

        var engine = engine("Hello");

        var result = engine.submit(
            1,
            List.of(
                insert("H", 100),
                insert("e", 240),
                insert("l", 410)
            ),
            START.plusMillis(500)
        );

        assertTrue(result.accepted());
        assertFalse(result.flagged());
        assertEquals(
            "Hel",
            engine.inputSnapshot().typedText()
        );
    }

    @Test
    public void rejectsMultiCharacterInsertion() {

        var engine = engine("Hello");

        var result = engine.submit(
            1,
            List.of(insert("Hello", 100)),
            START.plusMillis(200)
        );

        assertFalse(result.accepted());

        assertTrue(
            result.flags().contains(
                MULTI_CHARACTER_INSERT
            )
        );

        assertEquals(
            "",
            engine.inputSnapshot().typedText()
        );

        assertEquals(
            0,
            engine.inputSnapshot().lastSequence()
        );
    }

    @Test
    public void rejectsOversizedBatch() {

        var engine = engine("A".repeat(100));

        var result = engine.submit(
            1,
            Collections.nCopies(
                33,
                insert("A", 100)
            ),
            START.plusMillis(200)
        );

        assertFalse(result.accepted());

        assertTrue(
            result.flags().contains(OVERSIZED_BATCH)
        );
    }

    @Test
    public void rejectsFutureTimestamp() {

        var engine = engine("Hello");

        var result = engine.submit(
            1,
            List.of(insert("H", 10000)),
            START.plusMillis(200)
        );

        assertFalse(result.accepted());

        assertTrue(
            result.flags().contains(FUTURE_TIMESTAMP)
        );
    }

    @Test
    public void detectsBackwardTimestampAcrossBatches() {

        var engine = engine("Hello");

        assertTrue(
            engine.submit(
                1,
                List.of(insert("H", 500)),
                START.plusMillis(600)
            ).accepted()
        );

        var result = engine.submit(
            2,
            List.of(insert("e", 300)),
            START.plusMillis(800)
        );

        assertFalse(result.accepted());

        assertTrue(
            result.flags().contains(BACKWARD_TIMESTAMP)
        );

        assertEquals(
            "H",
            engine.inputSnapshot().typedText()
        );

        assertEquals(
            1,
            engine.inputSnapshot().lastSequence()
        );
    }

    @Test
    public void detectsUniformIntervalsAcrossBatches() {

        var engine = engine("A".repeat(100));

        List<AntiCheatEngine.TimedOperation> first =
            new ArrayList<>();

        List<AntiCheatEngine.TimedOperation> second =
            new ArrayList<>();

        for (int i = 0; i < 21; i++) {

            var operation = insert(
                "A",
                100L + i * 100L
            );

            if (i < 11) {
                first.add(operation);
            } else {
                second.add(operation);
            }
        }

        var initial = engine.submit(
            1,
            first,
            START.plusMillis(1200)
        );

        assertTrue(initial.accepted());
        assertFalse(initial.flagged());

        var result = engine.submit(
            2,
            second,
            START.plusMillis(2200)
        );

        assertTrue(result.accepted());

        assertTrue(
            result.flags().contains(UNIFORM_INTERVALS)
        );
    }

    @Test
    public void detectsPastedBurstAcrossBatches() {

        var engine = engine("A".repeat(100));

        List<AntiCheatEngine.TimedOperation> first =
            new ArrayList<>();

        List<AntiCheatEngine.TimedOperation> second =
            new ArrayList<>();

        for (int i = 0; i < 20; i++) {

            var operation = insert(
                "A",
                10L + i * 2L
            );

            if (i < 10) {
                first.add(operation);
            } else {
                second.add(operation);
            }
        }

        var initial = engine.submit(
            1,
            first,
            START.plusMillis(100)
        );

        assertTrue(initial.accepted());
        assertFalse(initial.flagged());

        var result = engine.submit(
            2,
            second,
            START.plusMillis(200)
        );

        assertTrue(result.accepted());

        assertTrue(
            result.flags().contains(PASTED_BURST)
        );
    }

    @Test
    public void detectsSuperhumanWpm() {

        var engine = engine("A".repeat(150));

        AntiCheatEngine.Decision result = null;

        for (int batch = 0; batch < 4; batch++) {

            List<AntiCheatEngine.TimedOperation>
                operations = new ArrayList<>();

            for (int i = 0; i < 30; i++) {

                int index = batch * 30 + i;

                operations.add(
                    insert(
                        "A",
                        100L + index * 40L
                            + (index % 3) * 3L
                    )
                );
            }

            result = engine.submit(
                batch + 1,
                operations,
                START.plusMillis(
                    5000L + batch * 100L
                )
            );

            assertTrue(result.accepted());
        }

        assertNotNull(result);

        assertTrue(result.score().wpm() > 250.0);

        assertTrue(
            result.flags().contains(SUPERHUMAN_WPM)
        );
    }

    @Test
    public void doesNotFlagNormalWpm() {

        var engine = engine("A".repeat(150));

        AntiCheatEngine.Decision result = null;

        for (int batch = 0; batch < 4; batch++) {

            List<AntiCheatEngine.TimedOperation>
                operations = new ArrayList<>();

            for (int i = 0; i < 25; i++) {

                int index = batch * 25 + i;

                operations.add(
                    insert(
                        "A",
                        100L + index * 180L
                            + (index % 3) * 7L
                    )
                );
            }

            result = engine.submit(
                batch + 1,
                operations,
                START.plusSeconds(
                    (batch + 1L) * 6
                )
            );

            assertTrue(result.accepted());
        }

        assertNotNull(result);

        assertEquals(
            50.0,
            result.score().wpm(),
            0.0001
        );

        assertFalse(result.flagged());
    }

    @Test
    public void detectsBatchFloodAndAllowsRetry() {

        var engine = engine("A".repeat(100));

        for (int i = 0; i < 20; i++) {

            var result = engine.submit(
                i + 1,
                List.of(
                    insert("A", i * 20L)
                ),
                START.plusMillis(100L + i * 20L)
            );

            assertTrue(result.accepted());
        }

        var rejected = engine.submit(
            21,
            List.of(insert("A", 400)),
            START.plusMillis(500)
        );

        assertFalse(rejected.accepted());

        assertTrue(
            rejected.flags().contains(BATCH_FLOOD)
        );

        assertEquals(
            20,
            engine.inputSnapshot().lastSequence()
        );

        var retry = engine.submit(
            21,
            List.of(insert("A", 400)),
            START.plusMillis(1600)
        );

        assertTrue(retry.accepted());

        // Previous flags must not disappear.
        assertTrue(
            retry.flags().contains(BATCH_FLOOD)
        );
    }

    @Test
    public void rejectsInvalidSequenceWithoutFalseFlag() {

        var engine = engine("Hello");

        assertTrue(
            engine.submit(
                1,
                List.of(insert("H", 100)),
                START.plusMillis(200)
            ).accepted()
        );

        var duplicate = engine.submit(
            1,
            List.of(insert("H", 100)),
            START.plusMillis(300)
        );

        assertFalse(duplicate.accepted());
        assertFalse(duplicate.flagged());

        var outOfOrder = engine.submit(
            3,
            List.of(insert("l", 300)),
            START.plusMillis(400)
        );

        assertFalse(outOfOrder.accepted());
        assertFalse(outOfOrder.flagged());

        assertTrue(
            engine.submit(
                2,
                List.of(insert("e", 200)),
                START.plusMillis(500)
            ).accepted()
        );

        assertEquals(
            "He",
            engine.inputSnapshot().typedText()
        );
    }

    @Test
    public void rejectsPrematureInput() {

        var engine = engine("Hello");

        var result = engine.submit(
            1,
            List.of(insert("H", 0)),
            START.minusMillis(100)
        );

        assertFalse(result.accepted());

        assertTrue(
            result.flags().contains(PREMATURE_INPUT)
        );
    }

    @Test
    public void rejectsInputAfterDeadline() {

        var engine = engine("Hello");

        var result = engine.submit(
            1,
            List.of(insert("H", 100)),
            START.plusSeconds(121)
        );

        assertFalse(result.accepted());

        assertEquals(
            "Race deadline exceeded",
            result.reason()
        );

        assertFalse(result.flagged());
    }

    @Test
    public void freezesScoreAfterCompletion() {

        var engine = engine("Hi");

        var finished = engine.submit(
            1,
            List.of(
                insert("H", 100),
                insert("i", 250)
            ),
            START.plusSeconds(1)
        );

        assertTrue(finished.accepted());
        assertTrue(finished.score().completed());

        var rejected = engine.submit(
            2,
            List.of(insert("x", 1500)),
            START.plusSeconds(2)
        );

        assertFalse(rejected.accepted());

        assertEquals(
            finished.score(),
            rejected.score()
        );

        assertEquals(
            finished.score(),
            engine.scoreSnapshot()
        );
    }

    @Test
    public void rejectedBatchDoesNotModifyTypingState() {

        var engine = engine("Hello");

        engine.submit(
            1,
            List.of(insert("H", 100)),
            START.plusMillis(200)
        );

        var before = engine.inputSnapshot();

        var invalidDelete =
            new AntiCheatEngine.TimedOperation(
                new InputReconstructor.Operation(
                    DELETE,
                    "invalid"
                ),
                300
            );

        var rejected = engine.submit(
            2,
            List.of(
                insert("e", 250),
                invalidDelete
            ),
            START.plusMillis(400)
        );

        assertFalse(rejected.accepted());

        assertEquals(
            before,
            engine.inputSnapshot()
        );

        // The rejected sequence and timing can be retried.
        var retry = engine.submit(
            2,
            List.of(insert("e", 220)),
            START.plusMillis(500)
        );

        assertTrue(retry.accepted());

        assertEquals(
            "He",
            engine.inputSnapshot().typedText()
        );
    }
}