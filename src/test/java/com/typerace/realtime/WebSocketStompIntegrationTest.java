package com.typerace.realtime;

import static org.assertj.core.api.Assertions.assertThat;

import com.typerace.domain.Passage;
import com.typerace.domain.PassageMode;
import com.typerace.domain.Race;
import com.typerace.domain.RaceState;
import com.typerace.domain.Racer;
import com.typerace.domain.RacerRole;
import com.typerace.domain.Room;
import com.typerace.dto.ws.InputBatchMessage;
import com.typerace.dto.ws.KeystrokeEvent;
import com.typerace.dto.ws.KeystrokeEventType;
import com.typerace.dto.ws.RaceStateMessage;
import com.typerace.repository.PassageRepository;
import com.typerace.repository.RaceRepository;
import com.typerace.repository.RaceResultRepository;
import com.typerace.repository.RacerRepository;
import com.typerace.repository.RoomRepository;
import com.typerace.spi.RaceLifecycleService;
import com.typerace.spi.RacerPrincipal;
import java.lang.reflect.Type;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "typerace.realtime.countdown-seconds=1",
        "typerace.realtime.race-timeout-seconds=10"
})
class WebSocketStompIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private RacerRepository racerRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private PassageRepository passageRepository;

    @Autowired
    private RaceRepository raceRepository;

    @Autowired
    private RaceResultRepository raceResultRepository;

    @Autowired
    private RaceLifecycleService raceLifecycleService;

    @Test
    void fullRaceLifecycleOverStomp() throws Exception {
        Racer racer = racerRepository.save(new Racer("IntegrationRacer", RacerRole.RACER));
        Passage passage = passageRepository.save(new Passage("Short", PassageMode.SHORT, "go"));
        Room room = new Room();
        room.setInviteCode("INT123");
        room.setHost(racer);
        room = roomRepository.save(room);

        Race race = new Race();
        race.setRoom(room);
        race.setPassage(passage);
        race.setState(RaceState.WAITING);
        race = raceRepository.save(race);

        RacerPrincipal principal = new RacerPrincipal(racer.getId(), racer.getDisplayName(), racer.getRole());
        raceLifecycleService.registerParticipant(race.getId(), principal);

        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.getObjectMapper().findAndRegisterModules();
        stompClient.setMessageConverter(converter);

        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("X-Racer-Id", racer.getId().toString());
        connectHeaders.add("X-Display-Name", racer.getDisplayName());
        connectHeaders.add("X-Role", "RACER");

        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                new WebSocketHttpHeaders(),
                connectHeaders,
                new StompSessionHandlerAdapter() {}
        ).get(5, TimeUnit.SECONDS);

        BlockingQueue<RaceStateMessage> states = new LinkedBlockingQueue<>();
        session.subscribe("/topic/races/" + race.getId() + "/state", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return RaceStateMessage.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                states.add((RaceStateMessage) payload);
            }
        });

        // Give subscription a moment to register
        Thread.sleep(150);
        raceLifecycleService.startCountdown(race.getId());

        RaceStateMessage countdown = states.poll(3, TimeUnit.SECONDS);
        assertThat(countdown).isNotNull();
        assertThat(countdown.state()).isEqualTo(RaceState.COUNTDOWN);
        assertThat(countdown.passage()).isNull();

        RaceStateMessage running = states.poll(3, TimeUnit.SECONDS);
        assertThat(running).isNotNull();
        assertThat(running.state()).isEqualTo(RaceState.RUNNING);
        assertThat(running.passage()).isNotNull();
        assertThat(running.passage().content()).isEqualTo("go");

        // Send valid input batch completing "go"
        InputBatchMessage batch = new InputBatchMessage(0, List.of(
                new KeystrokeEvent(10, KeystrokeEventType.INSERT, "g", 0),
                new KeystrokeEvent(20, KeystrokeEventType.INSERT, "o", 1)
        ), System.currentTimeMillis());
        session.send("/app/races/" + race.getId() + "/input", batch);

        RaceStateMessage finished = states.poll(3, TimeUnit.SECONDS);
        assertThat(finished).isNotNull();
        assertThat(finished.state()).isEqualTo(RaceState.FINISHED);

        assertThat(raceResultRepository.findByRaceIdAndRacerId(race.getId(), racer.getId())).isPresent();
        session.disconnect();
    }
}
