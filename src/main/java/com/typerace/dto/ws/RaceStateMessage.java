package com.typerace.dto.ws;

import com.typerace.domain.RaceState;
import java.time.Instant;
import java.util.UUID;

/**
 * Broadcast on /topic/races/{id}/state.
 * Note: passage is intentionally null while state is WAITING or COUNTDOWN,
 * and is revealed only when state transitions to RUNNING.
 */
public record RaceStateMessage(
        UUID raceId,
        UUID roomId,
        RaceState state,
        Instant serverTimestamp,
        Instant countdownStartAt,
        Instant raceStartAt,
        Instant raceEndAt,
        PassageDto passage
) {
}
