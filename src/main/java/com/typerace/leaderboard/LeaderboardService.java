package com.typerace.leaderboard;

import com.typerace.common.dto.LeaderboardEntry;
import com.typerace.common.entity.PassageMode;
import com.typerace.common.entity.RaceResult;
import com.typerace.common.entity.ResultStatus;
import com.typerace.common.entity.Role;
import com.typerace.common.repo.RaceResultRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class LeaderboardService {

    private final RaceResultRepository results;

    public LeaderboardService(RaceResultRepository results) {
        this.results = results;
    }

    public List<LeaderboardEntry> leaderboard(String window, PassageMode mode) {
        Instant after = switch (window == null ? "ALL" : window.toUpperCase()) {
            case "DAY" -> Instant.now().minus(Duration.ofDays(1));
            case "WEEK" -> Instant.now().minus(Duration.ofDays(7));
            default -> Instant.EPOCH;
        };
        Map<Long, List<RaceResult>> byRacer = results
                .findByStatusAndFlaggedFalseAndCreatedAtAfter(ResultStatus.FINISHED, after).stream()
                .filter(r -> r.getRacer().getRole() != Role.GUEST)
                .filter(r -> mode == null || r.getRace().getPassage().getMode() == mode)
                .collect(Collectors.groupingBy(r -> r.getRacer().getId()));

        List<LeaderboardEntry> rows = new ArrayList<>();
        byRacer.forEach((racerId, list) -> {
            RaceResult best = list.stream().max(Comparator.comparingDouble(RaceResult::getWpm)).orElseThrow();
            double avgAcc = list.stream().mapToDouble(RaceResult::getAccuracy).average().orElse(0);
            rows.add(new LeaderboardEntry(0, racerId, best.getRacer().getUsername(), best.getWpm(),
                    Math.round(avgAcc * 10) / 10.0, list.size()));
        });
        rows.sort(Comparator.comparingDouble(LeaderboardEntry::bestWpm).reversed());

        List<LeaderboardEntry> ranked = new ArrayList<>();
        for (int i = 0; i < Math.min(50, rows.size()); i++) {
            LeaderboardEntry e = rows.get(i);
            ranked.add(new LeaderboardEntry(i + 1, e.racerId(), e.username(), e.bestWpm(), e.accuracy(), e.races()));
        }
        return ranked;
    }
}
