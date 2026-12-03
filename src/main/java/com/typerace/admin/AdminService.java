package com.typerace.admin;

import com.typerace.common.dto.FlagDto;
import com.typerace.common.entity.RaceResult;
import com.typerace.common.exception.ApiException;
import com.typerace.common.repo.RaceResultRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

@Service
public class AdminService {

    private final RaceResultRepository results;

    public AdminService(RaceResultRepository results) {
        this.results = results;
    }

    public List<FlagDto> pendingFlags() {
        return results.findByFlaggedTrueAndReviewedFalse().stream()
                .sorted(Comparator.comparing(RaceResult::getCreatedAt).reversed())
                .map(AdminService::toDto)
                .toList();
    }

    public FlagDto review(Long resultId, String action) {
        RaceResult r = results.findById(resultId).orElseThrow(() -> new ApiException(404, "Result not found"));
        switch (action.toUpperCase()) {
            case "CONFIRM" -> r.setReviewed(true);
            case "CLEAR" -> {
                r.setFlagged(false);
                r.setReviewed(true);
            }
            default -> throw new ApiException(400, "action must be CONFIRM or CLEAR");
        }
        return toDto(results.save(r));
    }

    private static FlagDto toDto(RaceResult r) {
        return new FlagDto(r.getId(), r.getRace().getId(), r.getRacer().getId(), r.getRacer().getUsername(),
                r.getWpm(), r.getAccuracy(), r.getFlagReason(), r.getCreatedAt());
    }
}
