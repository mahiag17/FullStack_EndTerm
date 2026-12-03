package com.typerace.realtime.auth;

import com.typerace.spi.RacerPrincipal;
import com.typerace.spi.WsTokenAuthenticator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/**
 * Authenticates STOMP CONNECT frames using either STOMP native headers
 * or the RacerPrincipal resolved during the HTTP handshake.
 */
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final WsTokenAuthenticator authenticator;

    public StompAuthChannelInterceptor(WsTokenAuthenticator authenticator) {
        this.authenticator = authenticator;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            RacerPrincipal principal = resolvePrincipal(accessor)
                    .orElseThrow(() -> new MessageDeliveryException(
                            message, "Unauthorized STOMP CONNECT: missing or invalid credentials"));
            accessor.setUser(principal);
        } else if (accessor.getCommand() != null && accessor.getUser() == null
                && !StompCommand.DISCONNECT.equals(accessor.getCommand())) {
            // Re-attach from session attributes if available
            Map<String, Object> sessionAttrs = accessor.getSessionAttributes();
            if (sessionAttrs != null && sessionAttrs.get(WsHandshakeInterceptor.ATTR_RACER_PRINCIPAL) instanceof RacerPrincipal p) {
                accessor.setUser(p);
            }
        }

        return message;
    }

    private Optional<RacerPrincipal> resolvePrincipal(StompHeaderAccessor accessor) {
        Map<String, String> headers = new HashMap<>();
        copyFirstNativeHeader(accessor, "Authorization", headers);
        copyFirstNativeHeader(accessor, "X-Racer-Id", headers);
        copyFirstNativeHeader(accessor, "X-Display-Name", headers);
        copyFirstNativeHeader(accessor, "X-Role", headers);

        String token = headers.get("Authorization");
        if (token == null || token.isBlank()) {
            List<String> tokenHeader = accessor.getNativeHeader("token");
            if (tokenHeader != null && !tokenHeader.isEmpty()) {
                token = tokenHeader.get(0);
            }
        }

        Optional<RacerPrincipal> fromHeaders = authenticator.authenticate(token, headers);
        if (fromHeaders.isPresent()) {
            return fromHeaders;
        }

        Map<String, Object> sessionAttrs = accessor.getSessionAttributes();
        if (sessionAttrs != null && sessionAttrs.get(WsHandshakeInterceptor.ATTR_RACER_PRINCIPAL) instanceof RacerPrincipal p) {
            return Optional.of(p);
        }
        return Optional.empty();
    }

    private static void copyFirstNativeHeader(
            StompHeaderAccessor accessor,
            String name,
            Map<String, String> target
    ) {
        List<String> values = accessor.getNativeHeader(name);
        if (values != null && !values.isEmpty()) {
            target.put(name, values.get(0));
        }
    }
}
