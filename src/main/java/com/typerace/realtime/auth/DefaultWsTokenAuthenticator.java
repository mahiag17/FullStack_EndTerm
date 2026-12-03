package com.typerace.realtime.auth;

import com.typerace.domain.RacerRole;
import com.typerace.spi.RacerPrincipal;
import com.typerace.spi.WsTokenAuthenticator;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
/**
 * Fallback WebSocket authenticator supporting Racer, Guest, and Admin identities
 * via headers or bearer/guest tokens until Person 2's Auth service is merged.
 */
public class DefaultWsTokenAuthenticator implements WsTokenAuthenticator {

    @Override
    public Optional<RacerPrincipal> authenticate(String token, Map<String, String> headers) {
        String racerIdHeader = getIgnoreCase(headers, "X-Racer-Id");
        String displayNameHeader = getIgnoreCase(headers, "X-Display-Name");
        String roleHeader = getIgnoreCase(headers, "X-Role");

        if (racerIdHeader != null && !racerIdHeader.isBlank()) {
            UUID racerId = parseOrDeriveUuid(racerIdHeader.trim());
            RacerRole role = parseRole(roleHeader, RacerRole.RACER);
            String displayName = (displayNameHeader != null && !displayNameHeader.isBlank())
                    ? displayNameHeader.trim()
                    : role.name().toLowerCase() + "-" + racerId.toString().substring(0, 6);
            return Optional.of(new RacerPrincipal(racerId, displayName, role));
        }

        if (token != null && !token.isBlank()) {
            String raw = token.startsWith("Bearer ") ? token.substring(7).trim() : token.trim();
            if (raw.isEmpty()) {
                return Optional.empty();
            }
            // Support structured dev/demo tokens: "<ROLE>:<uuid-or-name>:<displayName>"
            String[] parts = raw.split(":", 3);
            if (parts.length >= 2) {
                RacerRole role = parseRole(parts[0], RacerRole.GUEST);
                UUID racerId = parseOrDeriveUuid(parts[1]);
                String displayName = parts.length == 3 && !parts[2].isBlank()
                        ? parts[2]
                        : role.name().toLowerCase() + "-" + racerId.toString().substring(0, 6);
                return Optional.of(new RacerPrincipal(racerId, displayName, role));
            }
            // Plain token -> Guest or Racer
            RacerRole role = parseRole(roleHeader, RacerRole.GUEST);
            UUID racerId = parseOrDeriveUuid(raw);
            String displayName = (displayNameHeader != null && !displayNameHeader.isBlank())
                    ? displayNameHeader.trim()
                    : "Guest-" + racerId.toString().substring(0, 6);
            return Optional.of(new RacerPrincipal(racerId, displayName, role));
        }

        return Optional.empty();
    }

    private static String getIgnoreCase(Map<String, String> headers, String key) {
        if (headers == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static UUID parseOrDeriveUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static RacerRole parseRole(String roleValue, RacerRole fallback) {
        if (roleValue == null || roleValue.isBlank()) {
            return fallback;
        }
        try {
            return RacerRole.valueOf(roleValue.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
