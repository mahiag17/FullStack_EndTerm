package com.example.scoring;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

public final class AntiCheatEngine {

    public enum FlagType {
        SUPERHUMAN_WPM,
        EXTREME_COMPLETION_SPEED,
        SERVER_INSERTION_BURST,
        UNIFORM_INTERVALS,
        PASTED_BURST,
        MULTI_CHARACTER_INSERT,
        FUTURE_TIMESTAMP,
        BACKWARD_TIMESTAMP,
        BATCH_FLOOD,
        OVERSIZED_BATCH,
        PREMATURE_INPUT
    }

    public record Policy(
        double maxWpm,
        double minObservationSeconds,
        int minCorrectCharacters,
        int uniformIntervalCount,
        long uniformSpreadMillis,
        int burstCharacterCount,
        long burstWindowMillis,
        long timestampToleranceMillis,
        int maxBatchesPerSecond
    ) {

        public Policy {

            if (!Double.isFinite(maxWpm)
                    || maxWpm <= 0
                    || !Double.isFinite(minObservationSeconds)
                    || minObservationSeconds <= 0
                    || minCorrectCharacters <= 0
                    || uniformIntervalCount < 2
                    || uniformSpreadMillis < 0
                    || burstCharacterCount < 2
                    || burstWindowMillis < 0
                    || timestampToleranceMillis < 0
                    || maxBatchesPerSecond <= 0) {

                throw new IllegalArgumentException(
                    "Invalid anti-cheat policy"
                );
            }
        }

        public static Policy defaults() {

            return new Policy(
                250.0,
                5.0,
                100,
                20,
                2,
                20,
                50,
                1500,
                20
            );
        }
    }

    public record TimedOperation(
        InputReconstructor.Operation operation,
        long clientElapsedMillis
    ) {}

    public record Flag(
        FlagType type,
        long sequence,
        Instant observedAt,
        String detail
    ) {}

    public record Decision(
        boolean accepted,
        String reason,
        ScoringEngine.ScoreSnapshot score,
        Set<FlagType> flags,
        List<Flag> newFlags
    ) {

        public boolean flagged() {
            return !flags.isEmpty();
        }
    }

    public static final double EXTREME_COMPLETION_WPM = 350.0;

    public static final int MIN_EXTREME_COMPLETION_CHARACTERS = 20;

    public static final int SERVER_BURST_CHARACTERS = 64;

    public static final long SERVER_BURST_WINDOW_MILLIS = 1000;

    private final String passage;
    private final Instant startedAt;
    private final Instant deadline;
    private final Policy policy;

    private final InputReconstructor reconstructor;

    private final Set<FlagType> flags =
        EnumSet.noneOf(FlagType.class);

    private final Deque<Instant> recentBatches =
        new ArrayDeque<>();

    private final Deque<Long> recentInsertions =
        new ArrayDeque<>();

    private final Deque<Long> recentIntervals =
        new ArrayDeque<>();

    private final Deque<Instant> serverInsertions =
        new ArrayDeque<>();

    private long lastClientMillis = -1;
    private long lastInsertionMillis = -1;

    private Instant lastReceivedAt;

    public enum CompletionStatus {
        COMPLETED,
        TIMED_OUT
    }

    public record FinalResult(
        CompletionStatus status,
        Instant finishedAt,
        ScoringEngine.ScoreSnapshot score,
        List<Flag> flags
    ) {
        public FinalResult {
            flags = List.copyOf(flags);
        }
    }

    private final List<Flag> flagEvidence =
        new ArrayList<>();

    private FinalResult finalResult;

    private ScoringEngine.ScoreSnapshot score;

    public AntiCheatEngine(
        String passage,
        Instant startedAt,
        Instant deadline
    ) {
        this(
            passage,
            startedAt,
            deadline,
            Policy.defaults()
        );
    }

    public AntiCheatEngine(
        String passage,
        Instant startedAt,
        Instant deadline,
        Policy policy
    ) {

        if (startedAt == null
                || deadline == null
                || !deadline.isAfter(startedAt)
                || policy == null) {

            throw new IllegalArgumentException(
                "Invalid race configuration"
            );
        }

        this.passage = passage;
        this.startedAt = startedAt;
        this.deadline = deadline;
        this.policy = policy;

        this.reconstructor =
            new InputReconstructor(passage);

        this.score = ScoringEngine.calculate(
            passage,
            reconstructor.snapshot(),
            startedAt,
            startedAt
        );
    }

    public synchronized Decision submit(
        long sequence,
        List<TimedOperation> batch,
        Instant receivedAt
    ) {

        Objects.requireNonNull(
            receivedAt,
            "Server receipt time is required"
        );

        List<Flag> newFlags = new ArrayList<>();

        // Reject input after race completion.
        if (score.completed()) {
            return decision(
                false, "Race already completed", newFlags
            );
        }

        if (finalResult != null) {
            return decision(
                false, "Race already finalized", newFlags
            );
        }

        // Reject input before the official start.
        if (receivedAt.isBefore(startedAt)) {

            flag(
                FlagType.PREMATURE_INPUT,
                sequence,
                receivedAt,
                "Input received before race start",
                newFlags
            );

            return decision(
                false, "Race has not started", newFlags
            );
        }

        // Prevent zero-duration results.
        if (receivedAt.equals(startedAt)) {
            return decision(
                false, "No elapsed race time", newFlags
            );
        }

        if (!receivedAt.isBefore(deadline)) {
            return decision(
                false, "Race deadline exceeded", newFlags
            );
        }

        // Server receipt times must be processed in order.
        if (lastReceivedAt != null
                && receivedAt.isBefore(lastReceivedAt)) {

            return decision(
                false, "Server timestamp out of order", newFlags
            );
        }

        lastReceivedAt = receivedAt;

        // Rolling one-second rate limit.
        while (!recentBatches.isEmpty()
                && Duration.between(
                    recentBatches.peekFirst(),
                    receivedAt
                ).toMillis() >= 1000) {

            recentBatches.removeFirst();
        }

        if (recentBatches.size()
                >= policy.maxBatchesPerSecond()) {

            flag(
                FlagType.BATCH_FLOOD,
                sequence,
                receivedAt,
                "Batch rate exceeded configured limit",
                newFlags
            );

            return decision(
                false, "Batch rate exceeded", newFlags
            );
        }

        recentBatches.addLast(receivedAt);

        // Sequence numbers must be strictly consecutive.
        if (sequence
                != reconstructor.snapshot().lastSequence() + 1) {

            return decision(
                false, "Invalid batch sequence", newFlags
            );
        }

        if (batch == null || batch.isEmpty()) {
            return decision(
                false, "Empty input batch", newFlags
            );
        }

        if (batch.size()
                > InputReconstructor.MAX_BATCH_SIZE) {

            flag(
                FlagType.OVERSIZED_BATCH,
                sequence,
                receivedAt,
                "Batch contains " + batch.size() + " operations",
                newFlags
            );

            return decision(
                false, "Batch too large", newFlags
            );
        }

        long serverElapsedMillis = Duration.between(
            startedAt,
            receivedAt
        ).toMillis();

        long previousClientMillis = lastClientMillis;

        List<InputReconstructor.Operation> operations =
            new ArrayList<>();

        List<TimedOperation> validated =
            new ArrayList<>();

        // Validate the entire batch before reconstruction.
        for (TimedOperation timed : batch) {

            if (timed == null
                    || timed.operation() == null
                    || timed.operation().type() == null) {

                return decision(
                    false, "Invalid typing operation", newFlags
                );
            }

            long clientMillis =
                timed.clientElapsedMillis();

            if (clientMillis < 0
                    || clientMillis < previousClientMillis) {

                flag(
                    FlagType.BACKWARD_TIMESTAMP,
                    sequence,
                    receivedAt,
                    "Client elapsed timestamp moved backwards",
                    newFlags
                );

                return decision(
                    false, "Invalid client timestamp", newFlags
                );
            }

            if (clientMillis > serverElapsedMillis
                    && clientMillis - serverElapsedMillis
                        > policy.timestampToleranceMillis()) {

                flag(
                    FlagType.FUTURE_TIMESTAMP,
                    sequence,
                    receivedAt,
                    "Client elapsed time: " + clientMillis
                        + " ms; server elapsed time: "
                        + serverElapsedMillis + " ms",
                    newFlags
                );

                return decision(
                    false, "Future client timestamp", newFlags
                );
            }

            var operation = timed.operation();

            if (operation.type()
                    == InputReconstructor.OperationType.INSERT
                    && operation.value() != null
                    && operation.value().codePointCount(
                        0, operation.value().length()
                    ) > 1) {

                flag(
                    FlagType.MULTI_CHARACTER_INSERT,
                    sequence,
                    receivedAt,
                    "Multiple characters in one insertion",
                    newFlags
                );

                return decision(
                    false, "Multi-character insertion", newFlags
                );
            }

            operations.add(operation);
            validated.add(timed);

            previousClientMillis = clientMillis;
        }

        // InputReconstructor guarantees atomic processing.
        InputReconstructor.Snapshot snapshot;

        try {

            snapshot = reconstructor.applyBatch(
                sequence,
                operations
            );

        } catch (IllegalArgumentException exception) {

            return decision(
                false,
                exception.getMessage(),
                newFlags
            );
        }

        // Commit timing history only for accepted input.
        lastClientMillis = previousClientMillis;

        for (TimedOperation timed : validated) {

            if (timed.operation().type()
                    == InputReconstructor.OperationType.INSERT) {

                analyseServerInsertion(
                    sequence,
                    receivedAt,
                    newFlags
                );

                analyseInsertion(
                    timed.clientElapsedMillis(),
                    sequence,
                    receivedAt,
                    newFlags
                );
            }
        }

        score = ScoringEngine.calculate(
            passage,
            snapshot,
            startedAt,
            receivedAt
        );

        // Evaluate speed using server-controlled timing.
        if (score.elapsedSeconds()
                    >= policy.minObservationSeconds()
                && score.correctCharacters()
                    >= policy.minCorrectCharacters()
                && score.wpm() > policy.maxWpm()) {

            flag(
                FlagType.SUPERHUMAN_WPM,
                sequence,
                receivedAt,
                "Observed WPM: " + score.wpm(),
                newFlags
            );
        }

        if (score.completed()) {

            analyseCompletionSpeed(
                sequence,
                receivedAt,
                newFlags
            );

            finalResult = new FinalResult(
                CompletionStatus.COMPLETED,
                receivedAt,
                score,
                flagEvidence
            );
        }

        return decision(true, "Accepted", newFlags);
    }

    private void analyseServerInsertion(
        long sequence,
        Instant receivedAt,
        List<Flag> newFlags
    ) {

        while (!serverInsertions.isEmpty()
                && Duration.between(
                    serverInsertions.peekFirst(),
                    receivedAt
                ).toMillis() >= SERVER_BURST_WINDOW_MILLIS) {

            serverInsertions.removeFirst();
        }

        serverInsertions.addLast(receivedAt);

        while (serverInsertions.size()
                > SERVER_BURST_CHARACTERS) {

            serverInsertions.removeFirst();
        }

        if (serverInsertions.size()
                >= SERVER_BURST_CHARACTERS) {

            long observedSpan = Duration.between(
                serverInsertions.peekFirst(),
                receivedAt
            ).toMillis();

            flag(
                FlagType.SERVER_INSERTION_BURST,
                sequence,
                receivedAt,
                "Server observed at least "
                    + SERVER_BURST_CHARACTERS
                    + " insertions within "
                    + observedSpan
                    + " ms; possible buffered or automated input",
                newFlags
            );
        }
    }

    private void analyseCompletionSpeed(
        long sequence,
        Instant receivedAt,
        List<Flag> newFlags
    ) {

        if (score.correctCharacters()
                    >= MIN_EXTREME_COMPLETION_CHARACTERS
                && score.wpm()
                    > EXTREME_COMPLETION_WPM) {

            flag(
                FlagType.EXTREME_COMPLETION_SPEED,
                sequence,
                receivedAt,
                "Completed passage at "
                    + score.wpm()
                    + " WPM in "
                    + score.elapsedSeconds()
                    + " seconds with "
                    + score.correctCharacters()
                    + " correct characters",
                newFlags
            );
        }
    }

    private void analyseInsertion(
        long clientMillis,
        long sequence,
        Instant receivedAt,
        List<Flag> newFlags
    ) {

        // Detect unusually concentrated insertions.
        recentInsertions.addLast(clientMillis);

        while (recentInsertions.size()
                > policy.burstCharacterCount()) {

            recentInsertions.removeFirst();
        }

        if (recentInsertions.size()
                    == policy.burstCharacterCount()
                && clientMillis - recentInsertions.peekFirst()
                    <= policy.burstWindowMillis()) {

            flag(
                FlagType.PASTED_BURST,
                sequence,
                receivedAt,
                "Rapid insertion burst of "
                    + recentInsertions.size() + " characters",
                newFlags
            );
        }

        // Analyse consecutive insertion intervals.
        if (lastInsertionMillis >= 0) {

            long interval =
                clientMillis - lastInsertionMillis;

            if (interval <= 0) {

                recentIntervals.clear();

            } else {

                recentIntervals.addLast(interval);

                while (recentIntervals.size()
                        > policy.uniformIntervalCount()) {

                    recentIntervals.removeFirst();
                }

                if (recentIntervals.size()
                        == policy.uniformIntervalCount()) {

                    long minimum =
                        Collections.min(recentIntervals);

                    long maximum =
                        Collections.max(recentIntervals);

                    if (maximum - minimum
                            <= policy.uniformSpreadMillis()) {

                        flag(
                            FlagType.UNIFORM_INTERVALS,
                            sequence,
                            receivedAt,
                            "Insertion interval spread: "
                                + (maximum - minimum) + " ms",
                            newFlags
                        );
                    }
                }
            }
        }

        lastInsertionMillis = clientMillis;
    }

    private void flag(
        FlagType type,
        long sequence,
        Instant receivedAt,
        String detail,
        List<Flag> newFlags
    ) {

        // Record each flag type once per player per race.
        if (flags.add(type)) {

            Flag evidence = new Flag(
                type,
                sequence,
                receivedAt,
                detail
            );

            newFlags.add(evidence);
            flagEvidence.add(evidence);
        }
    }

    public synchronized FinalResult finalizeRace(
        Instant observedAt
    ) {

        Objects.requireNonNull(
            observedAt,
            "Server observation time is required"
        );

        if (finalResult != null) {
            return finalResult;
        }

        if (observedAt.isBefore(deadline)) {

            throw new IllegalStateException(
                "Race is still in progress"
            );
        }

        score = ScoringEngine.calculate(
            passage,
            reconstructor.snapshot(),
            startedAt,
            deadline
        );

        finalResult = new FinalResult(
            CompletionStatus.TIMED_OUT,
            deadline,
            score,
            flagEvidence
        );

        return finalResult;
    }

    public synchronized List<Flag> flagEvidence() {

        return List.copyOf(flagEvidence);
    }

    private Decision decision(
        boolean accepted,
        String reason,
        List<Flag> newFlags
    ) {

        return new Decision(
            accepted,
            reason,
            score,
            Set.copyOf(flags),
            List.copyOf(newFlags)
        );
    }

    public synchronized InputReconstructor.Snapshot
        inputSnapshot() {

        return reconstructor.snapshot();
    }

    public synchronized ScoringEngine.ScoreSnapshot
        scoreSnapshot() {

        return score;
    }

    public synchronized Set<FlagType> flags() {

        return Set.copyOf(flags);
    }
}