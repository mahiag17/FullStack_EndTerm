package com.example.scoring;

import org.junit.Test;
import java.util.List;

import static org.junit.Assert.*;
import static com.example.scoring.InputReconstructor.OperationType.*;

public class InputReconstructorTest {

    private InputReconstructor.Operation insert(String value) {
        return new InputReconstructor.Operation(INSERT, value);
    }

    private InputReconstructor.Operation delete() {
        return new InputReconstructor.Operation(DELETE, null);
    }

    @Test
    public void reconstructsCorrectText() {

        InputReconstructor engine =
            new InputReconstructor("Hello");

        var result = engine.applyBatch(1, List.of(
            insert("H"),
            insert("e"),
            insert("l"),
            insert("l"),
            insert("o")
        ));

        assertEquals("Hello", result.typedText());
        assertEquals(5, result.totalInsertions());
        assertEquals(5, result.correctInsertions());
        assertEquals(0, result.incorrectInsertions());
    }

    @Test
    public void remembersCorrectedMistakes() {

        InputReconstructor engine =
            new InputReconstructor("Hello");

        var result = engine.applyBatch(1, List.of(
            insert("H"),
            insert("e"),
            insert("x"),
            delete(),
            insert("l"),
            insert("l"),
            insert("o")
        ));

        assertEquals("Hello", result.typedText());
        assertEquals(6, result.totalInsertions());
        assertEquals(5, result.correctInsertions());
        assertEquals(1, result.incorrectInsertions());
    }

    @Test
    public void reconstructsAcrossMultipleBatches() {

        InputReconstructor engine =
            new InputReconstructor("Hello");

        engine.applyBatch(1, List.of(
            insert("H"),
            insert("e")
        ));

        var result = engine.applyBatch(2, List.of(
            insert("l"),
            insert("l"),
            insert("o")
        ));

        assertEquals("Hello", result.typedText());
        assertEquals(2, result.lastSequence());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDuplicateBatch() {

        InputReconstructor engine =
            new InputReconstructor("Hello");

        engine.applyBatch(1, List.of(insert("H")));
        engine.applyBatch(1, List.of(insert("e")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsOutOfOrderBatch() {

        InputReconstructor engine =
            new InputReconstructor("Hello");

        engine.applyBatch(2, List.of(insert("H")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsPastedText() {

        InputReconstructor engine =
            new InputReconstructor("Hello");

        engine.applyBatch(1, List.of(insert("Hello")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDeleteFromEmptyBuffer() {

        InputReconstructor engine =
            new InputReconstructor("Hello");

        engine.applyBatch(1, List.of(delete()));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsOversizedBatch() {

        InputReconstructor engine =
            new InputReconstructor("A".repeat(100));

        engine.applyBatch(
            1,
            java.util.Collections.nCopies(
                33,
                insert("A")
            )
        );
    }

    @Test
    public void invalidBatchDoesNotChangeState() {

        InputReconstructor engine =
            new InputReconstructor("Hello");

        engine.applyBatch(1, List.of(insert("H")));

        var before = engine.snapshot();

        try {

            engine.applyBatch(2, List.of(
                insert("e"),
                insert("invalid")
            ));

            fail("Expected invalid batch exception");

        } catch (IllegalArgumentException expected) {

            assertEquals(before, engine.snapshot());
        }
    }

    @Test
    public void supportsUnicodeCharacters() {

        InputReconstructor engine =
            new InputReconstructor("A\uD83D\uDE00");

        var result = engine.applyBatch(1, List.of(
            insert("A"),
            insert("\uD83D\uDE00")
        ));

        assertEquals("A\uD83D\uDE00", result.typedText());
        assertEquals(2, result.correctInsertions());
    }
}