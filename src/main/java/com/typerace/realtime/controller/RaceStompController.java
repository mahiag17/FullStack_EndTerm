package com.typerace.realtime.controller;

import com.typerace.dto.ws.InputBatchMessage;
import com.typerace.dto.ws.WsErrorMessage;
import com.typerace.realtime.engine.RealTimeRaceEngine;
import com.typerace.spi.RacerPrincipal;
import jakarta.validation.Valid;
import java.security.Principal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

@Controller
@Validated
public class RaceStompController {

    private final RealTimeRaceEngine raceEngine;

    public RaceStompController(RealTimeRaceEngine raceEngine) {
        this.raceEngine = raceEngine;
    }

    @MessageMapping("/races/{raceId}/input")
    public void handleInput(
            @DestinationVariable UUID raceId,
            @Valid @Payload InputBatchMessage batch,
            Principal principal,
            @Header(name = StompHeaderAccessor.SESSION_ID_HEADER, required = false) String wsSessionId
    ) {
        RacerPrincipal racerPrincipal = requireRacerPrincipal(principal);
        raceEngine.handleInputBatch(raceId, racerPrincipal, batch, wsSessionId);
    }

    @MessageMapping("/races/{raceId}/sync")
    public void handleSync(
            @DestinationVariable UUID raceId,
            Principal principal,
            @Header(name = StompHeaderAccessor.SESSION_ID_HEADER, required = false) String wsSessionId
    ) {
        RacerPrincipal racerPrincipal = requireRacerPrincipal(principal);
        raceEngine.handleWsSubscribeOrSync(raceId, racerPrincipal, wsSessionId);
    }

    @MessageExceptionHandler
    @SendToUser("/queue/errors")
    public WsErrorMessage handleException(Throwable ex) {
        return new WsErrorMessage(
                "VALIDATION_ERROR",
                ex.getMessage() != null ? ex.getMessage() : "Invalid STOMP message",
                null,
                Instant.now()
        );
    }

    private static RacerPrincipal requireRacerPrincipal(Principal principal) {
        if (principal instanceof RacerPrincipal rp) {
            return rp;
        }
        throw new IllegalStateException("Unauthenticated STOMP session");
    }
}
