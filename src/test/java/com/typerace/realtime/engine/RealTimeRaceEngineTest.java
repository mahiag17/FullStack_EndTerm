package com.typerace.realtime.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.typerace.domain.Passage;
import com.typerace.domain.PassageMode;
import com.typerace.domain.Race;
import com.typerace.domain.RaceResult;
import com.typerace.domain.RaceState;
import com.typerace.domain.Racer;
import com.typerace.domain.RacerRole;
import com.typerace.domain.Room;
import com.typerace.dto.ws.InputBatchMessage;
import com.typerace.dto.ws.KeystrokeEvent;
import com.typerace.dto.ws.KeystrokeEventType;
import com.typerace.dto.ws.RaceStateMessage;
import com.typerace.dto.ws.StandingsMessage;
import com.typerace.dto.ws.WsErrorMessage;
import com.typerace.realtime.config.RealtimeProperties;
import com.typerace.realtime.fallback.DefaultScoringEngine;
import com.typerace.repository.RaceRepository;
import com.typerace.repository.RaceResultRepository;
import com.typerace.repository.RacerRepository;
import com.typerace.spi.RacerPrincipal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.TaskScheduler;

class RealTimeRaceEngineTest {

    private RaceRepository raceRepository;
    private RacerRepository racerRepository;
    private RaceResultRepository raceResultRepository;
    private SimpMessagingTemplate messagingTemplate;
    private TaskScheduler taskScheduler;
    private RealtimeProperties properties;
    private RealTimeRaceEngine engine;

    private UUID raceId;
    private UUID racer1Id;
    private RacerPrincipal racer1;
    private Race race;

    @BeforeEach
    void setUp() {
        raceRepository = mock(RaceRepository.class);
        racerRepository = mock(RacerRepository.class);
        raceResultRepository = mock(RaceResultRepository.class);
        messagingTemplate = mock(SimpMessagingTemplate.class);
        taskScheduler = mock(TaskScheduler.class);

        properties = new RealtimeProperties();
        properties.setCountdownSeconds(5);
        properties.setRaceTimeoutSeconds(60);
        properties.setDisconnectGraceSeconds(10);
        properties.setMaxBatchSize(3);
        properties.setMaxBatchesPerSecond(2);

        engine = new RealTimeRaceEngine(
                raceRepository,
                racerRepository,
                raceResultRepository,
                new DefaultScoringEngine(),
                messagingTemplate,
                taskScheduler,
                properties
        );

        raceId = UUID.randomUUID();
        racer1Id = UUID.randomUUID();
        racer1 = new RacerPrincipal(racer1Id, "Alice", RacerRole.RACER);

        Room room = new Room();
        room.setId(UUID.randomUUID());
        room.setInviteCode("ABCD12");

        Passage passage = new Passage("Test", PassageMode.SHORT, "hi");
        passage.setId(UUID.randomUUID());

        race = new Race();
        race.setId(raceId);
        race.setRoom(room);
        race.setPassage(passage);
        race.setState(RaceState.WAITING);

        Racer racerEntity = new Racer("Alice", RacerRole.RACER);
        racerEntity.setId(racer1Id);

        when(raceRepository.findById(raceId)).thenReturn(Optional.of(race));
        when(racerRepository.findById(racer1Id)).thenReturn(Optional.of(racerEntity));
        when(raceResultRepository.findByRaceIdAndRacerId(any(), any())).thenReturn(Optional.empty());
        when(taskScheduler.schedule(any(Runnable.class), any(Instant.class)))
                .thenReturn(mock(ScheduledFuture.class));
        when(taskScheduler.scheduleAtFixedRate(any(Runnable.class), any()))
                .thenReturn(mock(ScheduledFuture.class));
    }

    @Test
    void countdownHidesPassageAndBeginRaceRevealsPassage() {
        engine.registerParticipant(raceId, racer1);
        engine.startCountdown(raceId);

        ArgumentCaptor<Object> stateCaptor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate, atLeastOnce())
                .convertAndSend(eq("/topic/races/" + raceId + "/state"), stateCaptor.capture());

        RaceStateMessage countdownMsg = (RaceStateMessage) stateCaptor.getValue();
        assertThat(countdownMsg.state()).isEqualTo(RaceState.COUNTDOWN);
        assertThat(countdownMsg.passage()).isNull();
        assertThat(countdownMsg.raceStartAt()).isAfter(countdownMsg.countdownStartAt());

        engine.beginRace(raceId);

        verify(messagingTemplate, atLeastOnce())
                .convertAndSend(eq("/topic/races/" + raceId + "/state"), stateCaptor.capture());
        RaceStateMessage runningMsg = (RaceStateMessage) stateCaptor.getValue();
        assertThat(runningMsg.state()).isEqualTo(RaceState.RUNNING);
        assertThat(runningMsg.passage()).isNotNull();
        assertThat(runningMsg.passage().content()).isEqualTo("hi");
    }

    @Test
    void rejectsOversizedBatchRateLimitAndOutOfOrderSequence() {
        engine.registerParticipant(raceId, racer1);
        engine.startCountdown(raceId);
        engine.beginRace(raceId);

        // Oversized batch (size 4 > max 3)
        InputBatchMessage oversized = new InputBatchMessage(0, List.of(
                new KeystrokeEvent(10, KeystrokeEventType.INSERT, "a", 0),
                new KeystrokeEvent(20, KeystrokeEventType.INSERT, "b", 1),
                new KeystrokeEvent(30, KeystrokeEventType.INSERT, "c", 2),
                new KeystrokeEvent(40, KeystrokeEventType.INSERT, "d", 3)
        ), System.currentTimeMillis());
        engine.handleInputBatch(raceId, racer1, oversized, "ws-1");

        ArgumentCaptor<Object> errorCaptor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate).convertAndSendToUser(eq(racer1.getName()), eq("/queue/errors"), errorCaptor.capture());
        assertThat(((WsErrorMessage) errorCaptor.getValue()).code()).isEqualTo("BATCH_TOO_LARGE");

        // Valid seq 0
        InputBatchMessage seq0 = new InputBatchMessage(0, List.of(
                new KeystrokeEvent(10, KeystrokeEventType.INSERT, "h", 0)
        ), System.currentTimeMillis());
        engine.handleInputBatch(raceId, racer1, seq0, "ws-1");

        // Duplicate seq 0 -> INVALID_SEQUENCE
        engine.handleInputBatch(raceId, racer1, seq0, "ws-1");
        verify(messagingTemplate, atLeastOnce())
                .convertAndSendToUser(eq(racer1.getName()), eq("/queue/errors"), errorCaptor.capture());
        assertThat(((WsErrorMessage) errorCaptor.getValue()).code()).isEqualTo("INVALID_SEQUENCE");

        // Rate limit exceeded (maxBatchesPerSecond = 2, third batch in <1s fails)
        InputBatchMessage seq1 = new InputBatchMessage(1, List.of(
                new KeystrokeEvent(20, KeystrokeEventType.INSERT, "x", 1)
        ), System.currentTimeMillis());
        engine.handleInputBatch(raceId, racer1, seq1, "ws-1");
        verify(messagingTemplate, atLeastOnce())
                .convertAndSendToUser(eq(racer1.getName()), eq("/queue/errors"), errorCaptor.capture());
        assertThat(((WsErrorMessage) errorCaptor.getValue()).code()).isEqualTo("RATE_LIMIT_EXCEEDED");
    }

    @Test
    void completingPassageFinishesRaceAndPersistsResult() {
        engine.registerParticipant(raceId, racer1);
        engine.startCountdown(raceId);
        engine.beginRace(raceId);

        InputBatchMessage completeBatch = new InputBatchMessage(0, List.of(
                new KeystrokeEvent(10, KeystrokeEventType.INSERT, "h", 0),
                new KeystrokeEvent(20, KeystrokeEventType.INSERT, "i", 1)
        ), System.currentTimeMillis());
        engine.handleInputBatch(raceId, racer1, completeBatch, "ws-1");

        verify(raceResultRepository, atLeastOnce()).save(any(RaceResult.class));
        ArgumentCaptor<Object> stateCaptor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate, atLeastOnce())
                .convertAndSend(eq("/topic/races/" + raceId + "/state"), stateCaptor.capture());
        RaceStateMessage finalState = (RaceStateMessage) stateCaptor.getValue();
        assertThat(finalState.state()).isEqualTo(RaceState.FINISHED);
    }

    @Test
    void disconnectMarksDnfAfterGracePeriodAndTimeoutFinishesRace() {
        UUID racer2Id = UUID.randomUUID();
        RacerPrincipal racer2 = new RacerPrincipal(racer2Id, "Bob", RacerRole.GUEST);
        Racer racer2Entity = new Racer("Bob", RacerRole.GUEST);
        racer2Entity.setId(racer2Id);
        when(racerRepository.findById(racer2Id)).thenReturn(Optional.of(racer2Entity));

        engine.registerParticipant(raceId, racer1);
        engine.registerParticipant(raceId, racer2);
        engine.startCountdown(raceId);
        engine.beginRace(raceId);

        // Bind racer1 to ws-1 via sync
        engine.handleWsSubscribeOrSync(raceId, racer1, "ws-1");
        engine.handleWsDisconnect("ws-1");

        // Grace period expires -> racer1 marked DNF
        engine.markRacerDnf(raceId, racer1Id);

        ArgumentCaptor<Object> standingsCaptor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate, atLeastOnce())
                .convertAndSend(eq("/topic/races/" + raceId + "/standings"), standingsCaptor.capture());
        StandingsMessage standings = (StandingsMessage) standingsCaptor.getValue();
        assertThat(standings.standings().stream().filter(s -> s.racerId().equals(racer1Id)).findFirst())
                .isPresent()
                .get()
                .satisfies(s -> assertThat(s.dnf()).isTrue());

        // Race timeout -> racer2 marked DNF and race FINISHED
        engine.handleRaceTimeout(raceId);
        ArgumentCaptor<Object> stateCaptor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate, atLeastOnce())
                .convertAndSend(eq("/topic/races/" + raceId + "/state"), stateCaptor.capture());
        assertThat(((RaceStateMessage) stateCaptor.getValue()).state()).isEqualTo(RaceState.FINISHED);
    }
}
