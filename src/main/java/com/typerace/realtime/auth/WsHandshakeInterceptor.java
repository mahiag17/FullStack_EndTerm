package com.typerace.realtime.auth;

import com.typerace.spi.RacerPrincipal;
import com.typerace.spi.WsTokenAuthenticator;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Extracts auth headers or query-param tokens during the HTTP WebSocket handshake
 * and caches any resolved RacerPrincipal in session attributes for STOMP CONNECT.
 */
@Component
public class WsHandshakeInterceptor implements HandshakeInterceptor {

    public static final String ATTR_RACER_PRINCIPAL = "RACER_PRINCIPAL";

    private final WsTokenAuthenticator authenticator;

    public WsHandshakeInterceptor(WsTokenAuthenticator authenticator) {
        this.authenticator = authenticator;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ) {
        Map<String, String> flatHeaders = new HashMap<>();
        request.getHeaders().forEach((k, v) -> {
            if (v != null && !v.isEmpty()) {
                flatHeaders.put(k, v.get(0));
            }
        });

        String token = flatHeaders.get("Authorization");
        URI uri = request.getURI();
        MultiValueMap<String, String> queryParams = UriComponentsBuilder.fromUri(uri).build().getQueryParams();
        if (token == null || token.isBlank()) {
            token = queryParams.getFirst("token");
        }
        if (!flatHeaders.containsKey("X-Racer-Id") && queryParams.containsKey("racerId")) {
            flatHeaders.put("X-Racer-Id", queryParams.getFirst("racerId"));
        }
        if (!flatHeaders.containsKey("X-Display-Name") && queryParams.containsKey("displayName")) {
            flatHeaders.put("X-Display-Name", queryParams.getFirst("displayName"));
        }
        if (!flatHeaders.containsKey("X-Role") && queryParams.containsKey("role")) {
            flatHeaders.put("X-Role", queryParams.getFirst("role"));
        }

        Optional<RacerPrincipal> principal = authenticator.authenticate(token, flatHeaders);
        principal.ifPresent(p -> attributes.put(ATTR_RACER_PRINCIPAL, p));
        // Allow handshake to proceed; StompAuthChannelInterceptor enforces auth on STOMP CONNECT
        // because SockJS/STOMP clients commonly pass Authorization in STOMP CONNECT headers.
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception
    ) {
        // No-op
    }
}
