package com.example.controller;

import com.example.dto.MatchmakingStatusResponse;
import com.example.security.UserPrincipal;
import com.example.service.MatchmakingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller for matchmaking endpoints.
 */
@RestController
@RequestMapping("/api/matchmaking")
public class MatchmakingController {
    
    @Autowired
    private MatchmakingService matchmakingService;
    
    /**
     * Join matchmaking queue.
     */
    @PostMapping("/join")
    public ResponseEntity<MatchmakingStatusResponse> joinQueue(
            @AuthenticationPrincipal UserPrincipal principal) {
        
        MatchmakingStatusResponse response = matchmakingService.joinQueue(principal);
        return ResponseEntity.ok(response);
    }
    
    /**
     * Leave matchmaking queue.
     */
    @DeleteMapping("/leave")
    public ResponseEntity<Void> leaveQueue(
            @AuthenticationPrincipal UserPrincipal principal) {
        
        matchmakingService.leaveQueue(principal);
        return ResponseEntity.noContent().build();
    }
    
    /**
     * Get matchmaking status.
     */
    @GetMapping("/status")
    public ResponseEntity<MatchmakingStatusResponse> getStatus(
            @AuthenticationPrincipal UserPrincipal principal) {
        
        MatchmakingStatusResponse response = matchmakingService.getStatus(principal);
        return ResponseEntity.ok(response);
    }
}
