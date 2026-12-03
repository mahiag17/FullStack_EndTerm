package com.typerace.dto.ws;

import java.time.Instant;

/**
 * Sent to /user/queue/errors for validation, rate-limit, sequence, or state errors.
 */
public record WsErrorMessage(
        String code,
        String message,
        Long seq,
        Instant timestamp
) {
}
