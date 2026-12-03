package com.typerace.dto.ws;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record KeystrokeEvent(
        @Min(0) long t,
        @NotNull KeystrokeEventType type,
        String ch,
        @Min(0) int index
) {
}
