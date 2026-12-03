package com.typerace.profile;

import com.typerace.common.dto.ProfileTrendsDto;
import com.typerace.common.dto.TrendPoint;
import com.typerace.common.entity.RaceResult;
import com.typerace.common.entity.Racer;
import com.typerace.common.entity.ResultStatus;
import com.typerace.common.exception.ApiException;
import com.typerace.common.repo.RaceResultRepository;
import com.typerace.common.repo.RacerRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class ProfileService {

    private final RaceResultRepository results;
    private final RacerRepository racers;

    public ProfileService(RaceResultRepository results, RacerRepository racers) {
        this.results = results;
        this.racers = racers;
    }

    public ProfileTrendsDto trends(Long racerId) {
        Racer racer = racers.findById(racerId).orElseThrow(() -> new ApiException(404, "Racer not found"));
        List<RaceResult> recent = new ArrayList<>(results.findTop30ByRacerIdOrderByCreatedAtDesc(racerId));
        Collections.reverse(recent);

        List<RaceResult> clean = recent.stream()
                .filter(r -> !r.isFlagged() && r.getStatus() == ResultStatus.FINISHED)
                .toList();
        List<TrendPoint> points = clean.stream()
                .map(r -> new TrendPoint(r.getCreatedAt(), r.getWpm(), r.getAccuracy()))
                .toList();
        double avgWpm = clean.stream().mapToDouble(RaceResult::getWpm).average().orElse(0);
        double best = clean.stream().mapToDouble(RaceResult::getWpm).max().orElse(0);
        double avgAcc = clean.stream().mapToDouble(RaceResult::getAccuracy).average().orElse(0);
        return new ProfileTrendsDto(racer.getId(), racer.getUsername(), round(avgWpm), round(best), round(avgAcc),
                recent.size(), points);
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
