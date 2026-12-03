package com.example.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Entity representing a game room.
 */
@Entity
@Table(name = "rooms", indexes = {
    @Index(name = "idx_room_code", columnList = "roomCode"),
    @Index(name = "idx_status", columnList = "status"),
    @Index(name = "idx_visibility", columnList = "visibility")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Room {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @NotBlank
    @Column(nullable = false, unique = true, length = 10)
    private String roomCode;
    
    @NotBlank(message = "Room name is required")
    @Size(min = 3, max = 100, message = "Room name must be between 3 and 100 characters")
    @Column(nullable = false, length = 100)
    private String roomName;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RoomVisibility visibility = RoomVisibility.PUBLIC;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoomStatus status = RoomStatus.WAITING;
    
    @Min(value = 2, message = "Room must allow at least 2 players")
    @Max(value = 8, message = "Room cannot exceed 8 players")
    @Column(nullable = false)
    private Integer maxPlayers = 8;
    
    /**
     * Host ID - can be either Racer ID (for registered users) or Guest ID (for guests).
     * The hostType field should be checked to determine which type.
     */
    @Column(nullable = false)
    private String hostId;
    
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    
    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }
}
