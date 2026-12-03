package com.example.repository;

import com.example.model.RaceResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.time.Instant;
import com.example.scoring.AntiCheatEngine;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RaceResultRepository
        extends JpaRepository<RaceResult, Long> {

    Page<RaceResult> findByReviewStatus(
        RaceResult.ReviewStatus reviewStatus,
        Pageable pageable
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RaceResult r where r.id = :id")
    Optional<RaceResult> findForReview(
        @Param("id") Long id
    );

    String LEADERBOARD_FILTER = """
        from RaceResult r
        where r.completionStatus = :completed
          and r.reviewStatus in :eligibleStatuses
          and (:allTime = true or r.finishedAt >= :from)
          and r.finishedAt <= :until
          and (:mode = 'ALL' or r.passageMode = :mode)
          and not exists (
              select better.id
              from RaceResult better
              where better.racerId = r.racerId
                and better.completionStatus = :completed
                and better.reviewStatus in :eligibleStatuses
                and (:allTime = true
                     or better.finishedAt >= :from)
                and better.finishedAt <= :until
                and (:mode = 'ALL'
                     or better.passageMode = :mode)
                and (
                    better.wpm > r.wpm
                    or (
                        better.wpm = r.wpm
                        and better.accuracy > r.accuracy
                    )
                    or (
                        better.wpm = r.wpm
                        and better.accuracy = r.accuracy
                        and better.finishedAt < r.finishedAt
                    )
                    or (
                        better.wpm = r.wpm
                        and better.accuracy = r.accuracy
                        and better.finishedAt = r.finishedAt
                        and better.id < r.id
                    )
                )
          )
        """;

    @Query(
        value = "select r " + LEADERBOARD_FILTER + """
            order by r.wpm desc,
                     r.accuracy desc,
                     r.finishedAt asc,
                     r.id asc
            """,
        countQuery = "select count(r) " + LEADERBOARD_FILTER
    )
    Page<RaceResult> findLeaderboard(
        @Param("completed")
        AntiCheatEngine.CompletionStatus completed,

        @Param("eligibleStatuses")
        List<RaceResult.ReviewStatus> eligibleStatuses,

        @Param("allTime") boolean allTime,
        @Param("from") Instant from,
        @Param("until") Instant until,
        @Param("mode") String mode,

        Pageable pageable
    );

    @Query("""
        select r from RaceResult r
        where r.racerId = :racerId
          and r.completionStatus = :completed
          and r.reviewStatus in :eligibleStatuses
          and (:mode = 'ALL' or r.passageMode = :mode)
          and r.finishedAt <= :until
        order by r.finishedAt desc, r.id desc
        """)
    List<RaceResult> findProfileTrends(
        @Param("racerId") Long racerId,

        @Param("completed")
        AntiCheatEngine.CompletionStatus completed,

        @Param("eligibleStatuses")
        List<RaceResult.ReviewStatus> eligibleStatuses,

        @Param("mode") String mode,
        @Param("until") Instant until,
        Pageable pageable
    );

    Optional<RaceResult> findByRaceIdAndRacerId(
        Long raceId,
        Long racerId
    );
}