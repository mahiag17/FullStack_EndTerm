package com.example.scoring;

import org.junit.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.Assert.*;
import static com.example.scoring.InputReconstructor.OperationType.*;

public class ScoringEngineTest {

    private static final double DELTA = 0.0001;

    private static final Instant START =
        Instant.parse("2026-01-01T10:00:00Z");

    private InputReconstructor.Operation insert(
        String value
    ) {
        return new InputReconstructor.Operation(
            INSERT,
            value
        );
    }

    private InputReconstructor.Operation delete() {
        return new InputReconstructor.Operation(
            DELETE,
            null
        );
    }

    @Test
    public void emptyInputReturnsZeroScores() {

        var input = new InputReconstructor("Hello");

        var score = ScoringEngine.calculate(
            "Hello",
            input.snapshot(),
            START,
            START.plusSeconds(10)
        );

        assertEquals(0.0, score.wpm(), DELTA);
        assertEquals(0.0, score.accuracy(), DELTA);
        assertEquals(0.0, score.progress(), DELTA);
        assertFalse(score.completed());
    }

    @Test
    public void calculatesCorrectWpm() {

        var input = new InputReconstructor("Hello");

        var snapshot = input.applyBatch(1, List.of(
            insert("H"),
            insert("e"),
            insert("l"),
            insert("l"),
            insert("o")
        ));

        var score = ScoringEngine.calculate(
            "Hello",
            snapshot,
            START,
            START.plusSeconds(2)
        );

        assertEquals(30.0, score.wpm(), DELTA);
        assertEquals(100.0, score.accuracy(), DELTA);
        assertEquals(100.0, score.progress(), DELTA);
        assertEquals(5, score.correctCharacters());
        assertEquals(2.0, score.elapsedSeconds(), DELTA);
        assertTrue(score.completed());
    }

    @Test
    public void correctedMistakesReduceAccuracy() {

        var input = new InputReconstructor("Hello");

        var snapshot = input.applyBatch(1, List.of(
            insert("H"),
            insert("e"),
            insert("x"),
            delete(),
            insert("l"),
            insert("l"),
            insert("o")
        ));

        var score = ScoringEngine.calculate(
            "Hello",
            snapshot,
            START,
            START.plusSeconds(2)
        );

        assertEquals(30.0, score.wpm(), DELTA);

        assertEquals(
            83.333333,
            score.accuracy(),
            DELTA
        );

        assertEquals(6, score.totalInsertions());
        assertEquals(5, score.correctInsertions());
        assertEquals(1, score.incorrectInsertions());
        assertTrue(score.completed());
    }

    @Test
    public void repeatedTypingDoesNotInflateWpm() {

        var input = new InputReconstructor("Hello");

        var snapshot = input.applyBatch(1, List.of(
            insert("H"),
            delete(),
            insert("H"),
            delete(),
            insert("H")
        ));

        var score = ScoringEngine.calculate(
            "Hello",
            snapshot,
            START,
            START.plusSeconds(2)
        );

        assertEquals(3, score.correctInsertions());
        assertEquals(1, score.correctCharacters());
        assertEquals(6.0, score.wpm(), DELTA);
        assertEquals(20.0, score.progress(), DELTA);
        assertFalse(score.completed());
    }

    @Test
    public void progressStopsAtFirstMistake() {

        var input = new InputReconstructor("Hello");

        var snapshot = input.applyBatch(1, List.of(
            insert("H"),
            insert("e"),
            insert("x"),
            insert("l"),
            insert("o")
        ));

        var score = ScoringEngine.calculate(
            "Hello",
            snapshot,
            START,
            START.plusSeconds(2)
        );

        assertEquals(4, score.correctCharacters());
        assertEquals(2, score.correctPrefixLength());
        assertEquals(40.0, score.progress(), DELTA);
        assertEquals(80.0, score.accuracy(), DELTA);
        assertEquals(24.0, score.wpm(), DELTA);
        assertFalse(score.completed());
    }

    @Test
    public void supportsUnicodeCharacters() {

        String passage = "A\uD83D\uDE00";

        var input = new InputReconstructor(passage);

        var snapshot = input.applyBatch(1, List.of(
            insert("A"),
            insert("\uD83D\uDE00")
        ));

        var score = ScoringEngine.calculate(
            passage,
            snapshot,
            START,
            START.plusSeconds(1)
        );

        assertEquals(2, score.passageLength());
        assertEquals(2, score.typedCharacters());
        assertEquals(2, score.correctCharacters());
        assertEquals(24.0, score.wpm(), DELTA);
        assertTrue(score.completed());
    }

    @Test
    public void zeroElapsedTimeDoesNotDivideByZero() {

        var input = new InputReconstructor("Hello");

        var snapshot = input.applyBatch(
            1,
            List.of(insert("H"))
        );

        var score = ScoringEngine.calculate(
            "Hello",
            snapshot,
            START,
            START
        );

        assertEquals(0.0, score.wpm(), DELTA);
        assertEquals(0.0, score.elapsedSeconds(), DELTA);
        assertTrue(Double.isFinite(score.wpm()));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsObservationBeforeRaceStart() {

        var input = new InputReconstructor("Hello");

        ScoringEngine.calculate(
            "Hello",
            input.snapshot(),
            START,
            START.minusSeconds(1)
        );
    }

    @Test
    public void supportsFractionalElapsedSeconds() {

        var input = new InputReconstructor("Hello");

        var snapshot = input.applyBatch(1, List.of(
            insert("H"),
            insert("e"),
            insert("l"),
            insert("l"),
            insert("o")
        ));

        var score = ScoringEngine.calculate(
            "Hello",
            snapshot,
            START,
            START.plusMillis(1500)
        );

        assertEquals(1.5, score.elapsedSeconds(), DELTA);
        assertEquals(40.0, score.wpm(), DELTA);
    }

    @Test
    public void completionIsCaseSensitive() {

        var input = new InputReconstructor("Hello");

        var snapshot = input.applyBatch(1, List.of(
            insert("h"),
            insert("e"),
            insert("l"),
            insert("l"),
            insert("o")
        ));

        var score = ScoringEngine.calculate(
            "Hello",
            snapshot,
            START,
            START.plusSeconds(2)
        );

        assertEquals(4, score.correctCharacters());
        assertEquals(80.0, score.accuracy(), DELTA);
        assertEquals(0.0, score.progress(), DELTA);
        assertFalse(score.completed());
    }
}