package com.typerace.realtime.controller;

import com.typerace.realtime.engine.RealTimeRaceEngine;
import com.typerace.spi.RacerPrincipal;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

@Component
public class WebSocketSessionEventListener {

    private static final Pattern RACE_TOPIC_PATTERN = Pattern.compile("^/topic/races/([0-9a-fA-F\\-]+)/(state|standings)$");

    private final RealTimeRaceEngine raceEngine;

    public WebSocketSessionEventListener(RealTimeRaceEngine raceEngine) {
        this.raceEngine = raceEngine;
    }

    @EventListener
    public void onSessionSubscribe(SessionSubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String destination = accessor.getDestination();
        if (destination == null || !(accessor.getUser() instanceof RacerPrincipal principal)) {
            return;
        }
        Matcher matcher = RACE_TOPIC_PATTERN.matcher(destination);
        if (matcher.matches()) {
            UUID raceId = UUID.fromString(matcher.group(1));
            raceEngine.handleWsSubscribeOrSync(raceId, principal, accessor.getSessionId());
        }
    }

    @EventListener
    public void onSessionDisconnect(SessionDisconnectEvent event) {
        raceEngine.handleWsDisconnect(event.getSessionId());
    }
}
