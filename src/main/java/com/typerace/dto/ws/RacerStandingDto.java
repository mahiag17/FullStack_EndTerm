package com.typerace.dto.ws;

import com.typerace.domain.RacerRole;
import java.util.UUID;

public record RacerStandingDto(
        UUID racerId,
        String displayName,
        RacerRole role,
        double progressPercent,
        double liveWpm,
        double accuracy,
        boolean connected,
        boolean finished,
        boolean dnf,
        Integer finishPosition
) {
}
