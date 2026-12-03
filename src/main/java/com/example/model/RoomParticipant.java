package com.example.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Entity representing a participant in a room.
 * Supports both registered racers and guest users.
 */
@Entity
@Table(name = "room_participants", 
    uniqueConstraints = {
        @UniqueConstraint(columnNames = {"room_id", "racer_id"}),
        @UniqueConstraint(columnNames = {"room_id", "guest_id"})
    },
    indexes = {
        @Index(name = "idx_room", columnList = "room_id"),
        @Index(name = "idx_racer", columnList = "racer_id"),
        @Index(name = "idx_guest", columnList = "guest_id")
    })
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoomParticipant {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;
    
    /**
     * For registered users - reference to Racer entity.
     * Either racerId or guestId must be set, but not both.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "racer_id")
    private Racer racer;
    
    /**
     * For guest users - unique guest identifier.
     * Either racerId or guestId must be set, but not both.
     */
    @Column(name = "guest_id", length = 50)
    private String guestId;
    
    @Column(nullable = false, updatable = false)
    private Instant joinedAt;
    
    @Column(nullable = false)
    private Boolean isHost = false;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ConnectionStatus connectionStatus = ConnectionStatus.CONNECTED;
    
    @PrePersist
    protected void onCreate() {
        joinedAt = Instant.now();
    }
    
    /**
     * Get the identifier for this participant (either racer ID or guest ID).
     */
    public String getParticipantId() {
        if (racer != null) {
            return "racer:" + racer.getId();
        } else if (guestId != null) {
            return "guest:" + guestId;
        }
        return null;
    }
    
    /**
     * Get the display name for this participant.
     */
    public String getDisplayName() {
        if (racer != null) {
            return racer.getUsername();
        } else if (guestId != null) {
            return guestId; // Guest display name is stored as guestId
        }
        return "Unknown";
    }
}
