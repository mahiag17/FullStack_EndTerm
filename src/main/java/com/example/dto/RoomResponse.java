package com.example.dto;

import com.example.model.RoomStatus;
import com.example.model.RoomVisibility;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * DTO for room response.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoomResponse {
    private Long id;
    private String roomCode;
    private String roomName;
    private RoomVisibility visibility;
    private RoomStatus status;
    private Integer maxPlayers;
    private Integer currentPlayers;
    private String hostId;
    private Instant createdAt;
    private List<ParticipantInfo> participants;
}
