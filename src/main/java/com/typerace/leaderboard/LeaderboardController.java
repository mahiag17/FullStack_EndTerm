package com.typerace.leaderboard;

import com.typerace.common.dto.LeaderboardEntry;
import com.typerace.common.entity.PassageMode;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class LeaderboardController {

    private final LeaderboardService service;

    public LeaderboardController(LeaderboardService service) {
        this.service = service;
    }

    @GetMapping("/api/leaderboards")
    public List<LeaderboardEntry> leaderboard(@RequestParam(defaultValue = "ALL") String window,
                                              @RequestParam(required = false) PassageMode mode) {
        return service.leaderboard(window, mode);
    }
}
