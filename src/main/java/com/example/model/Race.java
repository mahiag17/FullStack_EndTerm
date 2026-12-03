package com.example.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Entity representing a race.
 * Person 2 is responsible for entity and repository only.
 * Lifecycle management is handled by Person 1.
 */
@Entity
@Table(name = "races", indexes = {
    @Index(name = "idx_room", columnList = "room_id"),
    @Index(name = "idx_status", columnList = "status")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Race {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;
    
    /**
     * Reference to passage - actual Passage entity managed by Person 4.
     * Using Long to avoid cross-module dependency at this stage.
     */
    @Column(name = "passage_id", nullable = false)
    private Long passageId;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RaceStatus status = RaceStatus.WAITING;
    
    @Column
    private Instant scheduledStartAt;
    
    @Column
    private Instant startedAt;
    
    @Column
    private Instant endedAt;
    
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    
    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }
}
