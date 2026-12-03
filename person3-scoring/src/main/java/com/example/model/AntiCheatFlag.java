package com.example.model;

import com.example.scoring.AntiCheatEngine;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(
    name = "anti_cheat_flags",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_result_flag_type",
            columnNames = {"race_result_id", "flag_type"}
        )
    }
)
public class AntiCheatFlag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "race_result_id",
        nullable = false
    )
    private RaceResult raceResult;

    @Enumerated(EnumType.STRING)
    @Column(name = "flag_type", nullable = false)
    private AntiCheatEngine.FlagType flagType;

    @Column(name = "batch_sequence", nullable = false)
    private long batchSequence;

    @Column(name = "observed_at", nullable = false)
    private Instant observedAt;

    @Column(nullable = false, length = 1024)
    private String detail;

    protected AntiCheatFlag() {}

    AntiCheatFlag(
        RaceResult raceResult,
        AntiCheatEngine.Flag evidence
    ) {

        this.raceResult = raceResult;
        this.flagType = evidence.type();
        this.batchSequence = evidence.sequence();
        this.observedAt = evidence.observedAt();
        this.detail = evidence.detail();
    }

    public Long getId() {
        return id;
    }

    public RaceResult getRaceResult() {
        return raceResult;
    }

    public AntiCheatEngine.FlagType getFlagType() {
        return flagType;
    }

    public long getBatchSequence() {
        return batchSequence;
    }

    public Instant getObservedAt() {
        return observedAt;
    }

    public String getDetail() {
        return detail;
    }
}