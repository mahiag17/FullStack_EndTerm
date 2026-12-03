package com.example.model;

import com.example.scoring.AntiCheatEngine;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
    name = "race_results",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_race_racer",
            columnNames = {"race_id", "racer_id"}
        )
    },
    indexes = {
        @Index(
            name = "idx_result_leaderboard",
            columnList = "review_status, completion_status, finished_at"
        ),
        @Index(
            name = "idx_result_profile",
            columnList = "racer_id, finished_at"
        )
    }
)
public class RaceResult {

    public enum ReviewStatus {
        CLEAN,
        PENDING_REVIEW,
        APPROVED,
        REJECTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "race_id", nullable = false)
    private Long raceId;

    @Column(name = "racer_id", nullable = false)
    private Long racerId;

    @Column(name = "passage_mode", nullable = false, length = 32)
    private String passageMode;

    @Column(nullable = false)
    private double wpm;

    @Column(nullable = false)
    private double accuracy;

    @Column(nullable = false)
    private double progress;

    @Column(nullable = false)
    private int correctCharacters;

    @Column(nullable = false)
    private long totalInsertions;

    @Column(nullable = false)
    private long correctInsertions;

    @Column(nullable = false)
    private long incorrectInsertions;

    @Column(nullable = false)
    private double elapsedSeconds;

    @Column(name = "finished_at", nullable = false)
    private Instant finishedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "completion_status", nullable = false)
    private AntiCheatEngine.CompletionStatus completionStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false)
    private ReviewStatus reviewStatus;

    @Column(name = "reviewed_by", length = 128)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Version
    private Long version;

    @OneToMany(
        mappedBy = "raceResult",
        cascade = CascadeType.PERSIST
    )
    private List<AntiCheatFlag> flags = new ArrayList<>();

    protected RaceResult() {}

    public RaceResult(
        Long raceId,
        Long racerId,
        String passageMode,
        AntiCheatEngine.FinalResult result
    ) {

        this.raceId = raceId;
        this.racerId = racerId;
        this.passageMode = passageMode;

        var score = result.score();

        this.wpm = score.wpm();
        this.accuracy = score.accuracy();
        this.progress = score.progress();

        this.correctCharacters = score.correctCharacters();
        this.totalInsertions = score.totalInsertions();
        this.correctInsertions = score.correctInsertions();
        this.incorrectInsertions = score.incorrectInsertions();

        this.elapsedSeconds = score.elapsedSeconds();
        this.finishedAt = result.finishedAt();

        this.completionStatus = result.status();

        this.reviewStatus = result.flags().isEmpty()
            ? ReviewStatus.CLEAN
            : ReviewStatus.PENDING_REVIEW;

        for (var evidence : result.flags()) {

            flags.add(
                new AntiCheatFlag(this, evidence)
            );
        }
    }

    public Long getId() {
        return id;
    }

    public Long getRaceId() {
        return raceId;
    }

    public Long getRacerId() {
        return racerId;
    }

    public String getPassageMode() {
        return passageMode;
    }

    public double getWpm() {
        return wpm;
    }

    public double getAccuracy() {
        return accuracy;
    }

    public double getProgress() {
        return progress;
    }

    public int getCorrectCharacters() {
        return correctCharacters;
    }

    public long getTotalInsertions() {
        return totalInsertions;
    }

    public long getCorrectInsertions() {
        return correctInsertions;
    }

    public long getIncorrectInsertions() {
        return incorrectInsertions;
    }

    public double getElapsedSeconds() {
        return elapsedSeconds;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public AntiCheatEngine.CompletionStatus getCompletionStatus() {
        return completionStatus;
    }

    public ReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void approve(
        String reviewer,
        Instant timestamp
    ) {
        review(
            ReviewStatus.APPROVED,
            reviewer,
            timestamp
        );
    }

    public void reject(
        String reviewer,
        Instant timestamp
    ) {
        review(
            ReviewStatus.REJECTED,
            reviewer,
            timestamp
        );
    }

    private void review(
        ReviewStatus decision,
        String reviewer,
        Instant timestamp
    ) {

        if (reviewStatus != ReviewStatus.PENDING_REVIEW) {
            throw new IllegalStateException(
                "Result is not pending review"
            );
        }

        if (reviewer == null
                || reviewer.isBlank()
                || reviewer.length() > 128
                || timestamp == null) {

            throw new IllegalArgumentException(
                "Valid reviewer and timestamp required"
            );
        }

        reviewStatus = decision;
        reviewedBy = reviewer;
        reviewedAt = timestamp;
    }

    public boolean isLeaderboardEligible() {

        return completionStatus
                == AntiCheatEngine.CompletionStatus.COMPLETED

            && (reviewStatus == ReviewStatus.CLEAN
                || reviewStatus == ReviewStatus.APPROVED);
    }
}