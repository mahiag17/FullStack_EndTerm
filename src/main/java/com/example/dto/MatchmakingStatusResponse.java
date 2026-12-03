package com.example.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for matchmaking status response.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MatchmakingStatusResponse {
    private Boolean inQueue;
    private Long queuePosition;
    private Long totalInQueue;
    private Boolean matched;
    private String roomCode; // Set when matched
    private String message;
}
