package com.example.dto;

import com.example.model.ConnectionStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * DTO for participant information.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ParticipantInfo {
    private Long id;
    private String participantId; // "racer:123" or "guest:xyz"
    private String displayName;
    private Boolean isHost;
    private ConnectionStatus connectionStatus;
    private Instant joinedAt;
}
