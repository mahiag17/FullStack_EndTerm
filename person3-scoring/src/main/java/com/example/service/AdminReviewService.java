package com.example.service;

import com.example.dto.AdminReviewDto;
import com.example.model.RaceResult;
import com.example.repository.RaceResultRepository;
import com.example.repository.AntiCheatFlagRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.NoSuchElementException;

@Service
public class AdminReviewService {

    private final RaceResultRepository results;
    private final AntiCheatFlagRepository flags;

    public AdminReviewService(
        RaceResultRepository results,
        AntiCheatFlagRepository flags
    ) {
        this.results = results;
        this.flags = flags;
    }

    @Transactional(readOnly = true)
    public AdminReviewDto.ResultPage listPending(
        int page,
        int size
    ) {

        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException(
                "Invalid pagination parameters"
            );
        }

        var pageable = PageRequest.of(
            page,
            size,
            Sort.by(
                Sort.Order.desc("finishedAt"),
                Sort.Order.desc("id")
            )
        );

        var resultPage = results.findByReviewStatus(
            RaceResult.ReviewStatus.PENDING_REVIEW,
            pageable
        );

        var items = resultPage.getContent()
            .stream()
            .map(this::toDto)
            .toList();

        return new AdminReviewDto.ResultPage(
            items,
            resultPage.getNumber(),
            resultPage.getSize(),
            resultPage.getTotalElements(),
            resultPage.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public AdminReviewDto.Result getResult(Long id) {

        var result = results.findById(id)
            .orElseThrow(() ->
                new NoSuchElementException(
                    "Race result not found"
                )
            );

        return toDto(result);
    }

    @Transactional
    public AdminReviewDto.Result approve(
        Long id,
        String reviewer
    ) {

        var result = findLocked(id);

        result.approve(
            reviewer,
            Instant.now()
        );

        results.saveAndFlush(result);

        return toDto(result);
    }

    @Transactional
    public AdminReviewDto.Result reject(
        Long id,
        String reviewer
    ) {

        var result = findLocked(id);

        result.reject(
            reviewer,
            Instant.now()
        );

        results.saveAndFlush(result);

        return toDto(result);
    }

    private RaceResult findLocked(Long id) {

        return results.findForReview(id)
            .orElseThrow(() ->
                new NoSuchElementException(
                    "Race result not found"
                )
            );
    }

    private AdminReviewDto.Result toDto(
        RaceResult result
    ) {

        var evidence = flags
            .findByRaceResult_Id(result.getId())
            .stream()
            .map(flag ->
                new AdminReviewDto.FlagEvidence(
                    flag.getId(),
                    flag.getFlagType().name(),
                    flag.getBatchSequence(),
                    flag.getObservedAt(),
                    flag.getDetail()
                )
            )
            .toList();

        return new AdminReviewDto.Result(
            result.getId(),
            result.getRaceId(),
            result.getRacerId(),
            result.getPassageMode(),
            result.getWpm(),
            result.getAccuracy(),
            result.getProgress(),
            result.getCompletionStatus().name(),
            result.getReviewStatus().name(),
            result.getFinishedAt(),
            result.getReviewedBy(),
            result.getReviewedAt(),
            result.isLeaderboardEligible(),
            evidence
        );
    }
}