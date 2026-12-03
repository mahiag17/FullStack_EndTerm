package com.typerace.dto.ws;

import com.typerace.domain.RaceState;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Broadcast on /topic/races/{id}/standings.
 */
public record StandingsMessage(
        UUID raceId,
        RaceState state,
        Instant serverTimestamp,
        List<RacerStandingDto> standings
) {
}
