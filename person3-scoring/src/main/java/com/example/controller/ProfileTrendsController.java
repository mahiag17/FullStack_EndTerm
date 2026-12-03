package com.example.controller;

import com.example.dto.ProfileTrendsDto;
import com.example.service.ProfileTrendsService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/profile")
public class ProfileTrendsController {

    private final ProfileTrendsService service;

    public ProfileTrendsController(
        ProfileTrendsService service
    ) {
        this.service = service;
    }

    @GetMapping("/{racerId}/trends")
    public ProfileTrendsDto.Response trends(

        @PathVariable Long racerId,

        @RequestParam(defaultValue = "10")
        int limit,

        @RequestParam(defaultValue = "ALL")
        String mode
    ) {

        return service.getTrends(
            racerId,
            mode,
            limit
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