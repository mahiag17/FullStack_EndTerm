package com.example.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Entity representing a user in the matchmaking queue.
 */
@Entity
@Table(name = "matchmaking_queue", 
    uniqueConstraints = {
        @UniqueConstraint(columnNames = {"racer_id"}),
        @UniqueConstraint(columnNames = {"guest_id"})
    },
    indexes = {
        @Index(name = "idx_joined_at", columnList = "joinedAt")
    })
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MatchmakingQueue {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    /**
     * For registered users.
     * Either racerId or guestId must be set, but not both.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "racer_id")
    private Racer racer;
    
    /**
     * For guest users.
     * Either racerId or guestId must be set, but not both.
     */
    @Column(name = "guest_id", length = 50)
    private String guestId;
    
    @Column(nullable = false, updatable = false)
    private Instant joinedAt;
    
    @PrePersist
    protected void onCreate() {
        joinedAt = Instant.now();
    }
    
    /**
     * Get the identifier for this queue entry.
     */
    public String getParticipantId() {
        if (racer != null) {
            return "racer:" + racer.getId();
        } else if (guestId != null) {
            return "guest:" + guestId;
        }
        return null;
    }
}
