package com.example.controller;

import com.example.dto.LeaderboardDto;
import com.example.service.LeaderboardService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/leaderboards")
public class LeaderboardController {

    private final LeaderboardService service;

    public LeaderboardController(
        LeaderboardService service
    ) {
        this.service = service;
    }

    @GetMapping
    public LeaderboardDto.Response leaderboard(

        @RequestParam(defaultValue = "all-time")
        String window,

        @RequestParam(defaultValue = "ALL")
        String mode,

        @RequestParam(defaultValue = "0")
        int page,

        @RequestParam(defaultValue = "20")
        int size
    ) {

        return service.getLeaderboard(
            window,
            mode,
            page,
            size
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(
        IllegalArgumentException exception
    ) {

        return ResponseEntity.badRequest()
            .body(Map.of(
                "error",
                exception.getMessage()
            ));
    }
}