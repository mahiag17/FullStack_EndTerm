package com.typerace.realtime.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.typerace.domain.RacerRole;
import com.typerace.spi.RacerPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

class StompAuthChannelInterceptorTest {

    private final StompAuthChannelInterceptor interceptor =
            new StompAuthChannelInterceptor(new DefaultWsTokenAuthenticator());

    @Test
    void rejectsConnectWithoutCredentials() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(message, (msg, timeout) -> true))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void acceptsConnectWithGuestOrAdminHeaders() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("X-Racer-Id", "guest-42");
        accessor.setNativeHeader("X-Display-Name", "SpeedyGuest");
        accessor.setNativeHeader("X-Role", "GUEST");
        accessor.setLeaveMutable(true);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, (MessageChannel) (msg, timeout) -> true);
        assertThat(result).isNotNull();
        StompHeaderAccessor out = StompHeaderAccessor.wrap(result);
        assertThat(out.getUser()).isInstanceOf(RacerPrincipal.class);
        RacerPrincipal principal = (RacerPrincipal) out.getUser();
        assertThat(principal.displayName()).isEqualTo("SpeedyGuest");
        assertThat(principal.role()).isEqualTo(RacerRole.GUEST);
    }
}
