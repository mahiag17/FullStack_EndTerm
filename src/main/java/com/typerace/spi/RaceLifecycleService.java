package com.typerace.spi;

import com.typerace.dto.ws.RaceStateMessage;
import java.util.UUID;

/**
 * Public API of Person 1's Real-time Engine exposed to Person 2 (Rooms & Matchmaking).
 */
public interface RaceLifecycleService {

    /**
     * Registers a racer as an active participant in the given race's real-time session.
     */
    void registerParticipant(UUID raceId, RacerPrincipal racer);

    /**
     * Transitions a race from WAITING to COUNTDOWN, broadcasts the start timestamp,
     * and schedules the passage reveal + RUNNING transition via TaskScheduler.
     */
    void startCountdown(UUID raceId);

    /**
     * Returns the current race state snapshot for a racer (passage is null unless RUNNING).
     */
    RaceStateMessage getSyncState(UUID raceId, UUID racerId);
}
