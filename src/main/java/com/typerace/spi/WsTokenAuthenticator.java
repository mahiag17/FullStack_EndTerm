package com.typerace.spi;

import java.util.Map;
import java.util.Optional;

/**
 * SPI for authenticating WebSocket/STOMP connections.
 * Person 2 (Auth) can provide a @Service/@Primary implementation backed by JWT/sessions;
 * Person 1 provides a fallback implementation when none is present.
 */
public interface WsTokenAuthenticator {
    Optional<RacerPrincipal> authenticate(String token, Map<String, String> headers);
}
