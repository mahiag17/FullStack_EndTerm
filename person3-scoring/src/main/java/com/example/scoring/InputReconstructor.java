package com.example.scoring;

import java.util.ArrayList;
import java.util.List;

public final class InputReconstructor {

    public static final int MAX_BATCH_SIZE = 32;

    public enum OperationType {
        INSERT,
        DELETE
    }

    public record Operation(
        OperationType type,
        String value
    ) {}

    public record Snapshot(
        String typedText,
        long totalInsertions,
        long correctInsertions,
        long incorrectInsertions,
        long lastSequence
    ) {}

    private final int[] passage;
    private List<Integer> typed = new ArrayList<>();

    private long totalInsertions = 0;
    private long correctInsertions = 0;
    private long lastSequence = 0;

    public InputReconstructor(String passage) {

        if (passage == null || passage.isEmpty()) {
            throw new IllegalArgumentException(
                "Passage cannot be empty"
            );
        }

        this.passage = passage.codePoints().toArray();
    }

    public synchronized Snapshot applyBatch(
        long sequence,
        List<Operation> operations
    ) {

        if (sequence != lastSequence + 1) {
            throw new IllegalArgumentException(
                "Invalid batch sequence"
            );
        }

        if (operations == null
                || operations.isEmpty()
                || operations.size() > MAX_BATCH_SIZE) {

            throw new IllegalArgumentException(
                "Invalid batch size"
            );
        }

        // Temporary state ensures atomic batch processing.
        List<Integer> working = new ArrayList<>(typed);

        long newTotal = totalInsertions;
        long newCorrect = correctInsertions;

        for (Operation operation : operations) {

            if (operation == null || operation.type() == null) {
                throw new IllegalArgumentException(
                    "Invalid operation"
                );
            }

            switch (operation.type()) {

                case INSERT -> {

                    String value = operation.value();

                    if (value == null
                            || value.codePointCount(
                                0, value.length()
                            ) != 1) {

                        throw new IllegalArgumentException(
                            "INSERT must contain one character"
                        );
                    }

                    int character = value.codePointAt(0);

                    if (character >= 0xD800
                            && character <= 0xDFFF) {

                        throw new IllegalArgumentException(
                            "Invalid Unicode character"
                        );
                    }

                    if (working.size() >= passage.length) {
                        throw new IllegalArgumentException(
                            "Passage length exceeded"
                        );
                    }

                    int position = working.size();

                    newTotal++;

                    if (character == passage[position]) {
                        newCorrect++;
                    }

                    working.add(character);
                }

                case DELETE -> {

                    if (operation.value() != null) {
                        throw new IllegalArgumentException(
                            "DELETE must not contain text"
                        );
                    }

                    if (working.isEmpty()) {
                        throw new IllegalArgumentException(
                            "Cannot delete from empty buffer"
                        );
                    }

                    working.remove(working.size() - 1);
                }
            }
        }

        // Commit only after the entire batch is valid.
        typed = working;
        totalInsertions = newTotal;
        correctInsertions = newCorrect;
        lastSequence = sequence;

        return snapshot();
    }

    public synchronized Snapshot snapshot() {

        StringBuilder text = new StringBuilder();

        for (int character : typed) {
            text.appendCodePoint(character);
        }

        return new Snapshot(
            text.toString(),
            totalInsertions,
            correctInsertions,
            totalInsertions - correctInsertions,
            lastSequence
        );
    }
}