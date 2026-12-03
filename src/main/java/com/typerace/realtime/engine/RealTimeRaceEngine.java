package com.typerace.realtime.engine;

import com.typerace.domain.FlagStatus;
import com.typerace.domain.Race;
import com.typerace.domain.RaceResult;
import com.typerace.domain.RaceState;
import com.typerace.domain.Racer;
import com.typerace.dto.ws.InputBatchMessage;
import com.typerace.dto.ws.PassageDto;
import com.typerace.dto.ws.RaceStateMessage;
import com.typerace.dto.ws.StandingsMessage;
import com.typerace.dto.ws.WsErrorMessage;
import com.typerace.realtime.config.RealtimeProperties;
import com.typerace.repository.RaceRepository;
import com.typerace.repository.RaceResultRepository;
import com.typerace.repository.RacerRepository;
import com.typerace.spi.RaceLifecycleService;
import com.typerace.spi.RacerPrincipal;
import com.typerace.spi.ScoringEngine;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;

@Service
public class RealTimeRaceEngine implements RaceLifecycleService {

    private static final Logger log = LoggerFactory.getLogger(RealTimeRaceEngine.class);

    private final RaceRepository raceRepository;
    private final RacerRepository racerRepository;
    private final RaceResultRepository raceResultRepository;
    private final ScoringEngine scoringEngine;
    private final SimpMessagingTemplate messagingTemplate;
    private final TaskScheduler taskScheduler;
    private final RealtimeProperties properties;

    private final Map<UUID, RaceSession> activeSessions = new ConcurrentHashMap<>();
    private final Map<String, Set<RaceBinding>> wsSessionBindings = new ConcurrentHashMap<>();

    public record RaceBinding(UUID raceId, UUID racerId) {
    }

    public RealTimeRaceEngine(
            RaceRepository raceRepository,
            RacerRepository racerRepository,
            RaceResultRepository raceResultRepository,
            ScoringEngine scoringEngine,
            SimpMessagingTemplate messagingTemplate,
            @Qualifier("raceTaskScheduler") TaskScheduler taskScheduler,
            RealtimeProperties properties
    ) {
        this.raceRepository = raceRepository;
        this.racerRepository = racerRepository;
        this.raceResultRepository = raceResultRepository;
        this.scoringEngine = scoringEngine;
        this.messagingTemplate = messagingTemplate;
        this.taskScheduler = taskScheduler;
        this.properties = properties;
    }

    @Override
    public void registerParticipant(UUID raceId, RacerPrincipal racer) {
        RaceSession session = getOrLoadSession(raceId);
        session.getLock().lock();
        try {
            if (session.getState() == RaceState.FINISHED) {
                throw new IllegalStateException("Cannot join a finished race: " + raceId);
            }
            session.getParticipants().computeIfAbsent(
                    racer.racerId(),
                    id -> new RacerSessionState(racer, properties.getMaxBatchesPerSecond())
            );
            broadcastStandings(session);
        } finally {
            session.getLock().unlock();
        }
    }

    @Override
    public void startCountdown(UUID raceId) {
        RaceSession session = getOrLoadSession(raceId);
        session.getLock().lock();
        try {
            if (session.getState() != RaceState.WAITING) {
                log.debug("Ignoring startCountdown for race {} in state {}", raceId, session.getState());
                return;
            }
            Instant now = Instant.now();
            Instant raceStartAt = now.plusSeconds(properties.getCountdownSeconds());

            session.setState(RaceState.COUNTDOWN);
            session.setCountdownStartAt(now);
            session.setRaceStartAt(raceStartAt);

            persistRaceState(raceId, RaceState.COUNTDOWN, now, null, null);
            broadcastState(session, now);

            ScheduledFuture<?> countdownTask = taskScheduler.schedule(
                    () -> beginRace(raceId),
                    raceStartAt
            );
            session.setCountdownTask(countdownTask);
            log.info("Race {} entered COUNTDOWN, scheduled start at {}", raceId, raceStartAt);
        } finally {
            session.getLock().unlock();
        }
    }

    @Override
    public RaceStateMessage getSyncState(UUID raceId, UUID racerId) {
        RaceSession session = getOrLoadSession(raceId);
        session.getLock().lock();
        try {
            return session.toStateMessage(Instant.now());
        } finally {
            session.getLock().unlock();
        }
    }

    public void handleWsSubscribeOrSync(UUID raceId, RacerPrincipal principal, String wsSessionId) {
        if (wsSessionId != null) {
            wsSessionBindings
                    .computeIfAbsent(wsSessionId, k -> ConcurrentHashMap.newKeySet())
                    .add(new RaceBinding(raceId, principal.racerId()));
        }

        RaceSession session = activeSessions.get(raceId);
        if (session == null) {
            session = getOrLoadSession(raceId);
        }

        session.getLock().lock();
        try {
            RacerSessionState racerState = session.getParticipants().get(principal.racerId());
            if (racerState != null && !racerState.isConnected()) {
                racerState.cancelDisconnectGraceTask();
                racerState.setConnected(true);
                broadcastStandings(session);
                log.info("Racer {} reconnected to race {}", principal.racerId(), raceId);
            }
            Instant now = Instant.now();
            messagingTemplate.convertAndSendToUser(
                    principal.getName(),
                    "/queue/state",
                    session.toStateMessage(now)
            );
            messagingTemplate.convertAndSendToUser(
                    principal.getName(),
                    "/queue/standings",
                    session.toStandingsMessage(now)
            );
        } finally {
            session.getLock().unlock();
        }
    }

    public void handleInputBatch(
            UUID raceId,
            RacerPrincipal principal,
            InputBatchMessage batch,
            String wsSessionId
    ) {
        if (wsSessionId != null) {
            wsSessionBindings
                    .computeIfAbsent(wsSessionId, k -> ConcurrentHashMap.newKeySet())
                    .add(new RaceBinding(raceId, principal.racerId()));
        }

        RaceSession session = activeSessions.get(raceId);
        if (session == null) {
            sendError(principal, "RACE_NOT_FOUND", "Active race session not found", batch.seq());
            return;
        }

        session.getLock().lock();
        try {
            if (session.getState() != RaceState.RUNNING) {
                sendError(principal, "RACE_NOT_RUNNING",
                        "Input rejected because race is in state " + session.getState(), batch.seq());
                return;
            }

            RacerSessionState racerState = session.getParticipants().get(principal.racerId());
            if (racerState == null) {
                sendError(principal, "NOT_A_PARTICIPANT",
                        "Racer is not registered in this race", batch.seq());
                return;
            }

            if (racerState.isDnf()) {
                sendError(principal, "RACER_DNF",
                        "Input rejected because racer is marked DNF", batch.seq());
                return;
            }

            if (racerState.isFinished()) {
                sendError(principal, "ALREADY_FINISHED",
                        "Input rejected because racer has already finished", batch.seq());
                return;
            }

            if (batch.events().size() > properties.getMaxBatchSize()) {
                sendError(principal, "BATCH_TOO_LARGE",
                        "Batch size " + batch.events().size() + " exceeds max " + properties.getMaxBatchSize(),
                        batch.seq());
                return;
            }

            long nowMs = System.currentTimeMillis();
            if (!racerState.getRateLimiter().tryAcquire(nowMs)) {
                sendError(principal, "RATE_LIMIT_EXCEEDED",
                        "Input batch rate exceeds " + properties.getMaxBatchesPerSecond() + " batches/sec",
                        batch.seq());
                return;
            }

            if (batch.seq() <= racerState.getLastSeq()) {
                sendError(principal, "INVALID_SEQUENCE",
                        "Out-of-order or duplicate batch seq " + batch.seq()
                                + " (expected > " + racerState.getLastSeq() + ")",
                        batch.seq());
                return;
            }

            racerState.setLastSeq(batch.seq());
            racerState.addAcceptedBatch(batch);

            Instant now = Instant.now();
            long elapsedMillis = Math.max(1L, Duration.between(session.getRaceStartAt(), now).toMillis());
            ScoringEngine.LiveScoreUpdate update = scoringEngine.evaluateLive(
                    session.getPassage().content(),
                    racerState.getCurrentText(),
                    batch.events(),
                    elapsedMillis
            );

            racerState.setCurrentText(update.reconstructedText());
            racerState.setProgressPercent(update.progressPercent());
            racerState.setLiveWpm(update.liveWpm());
            racerState.setAccuracy(update.accuracy());

            if (update.completed()) {
                racerState.setFinished(true);
                racerState.setFinishedAt(now);
                racerState.setFinishPosition(session.nextFinishPosition());
                racerState.setProgressPercent(100.0);
                persistRacerResult(session, racerState);
                broadcastStandings(session);
                checkAllDoneAndFinish(session);
            } else {
                session.setStandingsDirty(true);
            }
        } finally {
            session.getLock().unlock();
        }
    }

    public void handleWsDisconnect(String wsSessionId) {
        if (wsSessionId == null) {
            return;
        }
        Set<RaceBinding> bindings = wsSessionBindings.remove(wsSessionId);
        if (bindings == null || bindings.isEmpty()) {
            return;
        }

        for (RaceBinding binding : bindings) {
            RaceSession session = activeSessions.get(binding.raceId());
            if (session == null) {
                continue;
            }
            session.getLock().lock();
            try {
                if (session.getState() != RaceState.COUNTDOWN && session.getState() != RaceState.RUNNING) {
                    continue;
                }
                RacerSessionState racerState = session.getParticipants().get(binding.racerId());
                if (racerState == null || racerState.isFinished() || racerState.isDnf()) {
                    continue;
                }
                racerState.setConnected(false);
                broadcastStandings(session);

                Instant dnfAt = Instant.now().plusSeconds(properties.getDisconnectGraceSeconds());
                racerState.cancelDisconnectGraceTask();
                ScheduledFuture<?> graceTask = taskScheduler.schedule(
                        () -> markRacerDnf(binding.raceId(), binding.racerId()),
                        dnfAt
                );
                racerState.setDisconnectGraceTask(graceTask);
                log.info("Racer {} disconnected from race {}; DNF scheduled at {}",
                        binding.racerId(), binding.raceId(), dnfAt);
            } finally {
                session.getLock().unlock();
            }
        }
    }

    void beginRace(UUID raceId) {
        RaceSession session = activeSessions.get(raceId);
        if (session == null) {
            return;
        }
        session.getLock().lock();
        try {
            if (session.getState() != RaceState.COUNTDOWN) {
                return;
            }
            Instant now = Instant.now();
            session.setState(RaceState.RUNNING);
            session.setRaceStartAt(now);

            persistRaceState(raceId, RaceState.RUNNING, session.getCountdownStartAt(), now, null);
            // Reveal passage ONLY at race start
            broadcastState(session, now);
            broadcastStandings(session);

            Instant timeoutAt = now.plusSeconds(properties.getRaceTimeoutSeconds());
            ScheduledFuture<?> timeoutTask = taskScheduler.schedule(
                    () -> handleRaceTimeout(raceId),
                    timeoutAt
            );
            session.setTimeoutTask(timeoutTask);

            ScheduledFuture<?> tickTask = taskScheduler.scheduleAtFixedRate(
                    () -> flushDirtyStandings(raceId),
                    Duration.ofMillis(properties.getStandingsBroadcastIntervalMs())
            );
            session.setStandingsTickTask(tickTask);

            log.info("Race {} started (RUNNING); passage revealed; timeout scheduled at {}", raceId, timeoutAt);
        } finally {
            session.getLock().unlock();
        }
    }

    void markRacerDnf(UUID raceId, UUID racerId) {
        RaceSession session = activeSessions.get(raceId);
        if (session == null) {
            return;
        }
        session.getLock().lock();
        try {
            if (session.getState() != RaceState.COUNTDOWN && session.getState() != RaceState.RUNNING) {
                return;
            }
            RacerSessionState racerState = session.getParticipants().get(racerId);
            if (racerState == null || racerState.isConnected() || racerState.isFinished() || racerState.isDnf()) {
                return;
            }
            racerState.setDnf(true);
            persistRacerResult(session, racerState);
            broadcastStandings(session);
            log.info("Racer {} marked DNF in race {} after grace period", racerId, raceId);
            checkAllDoneAndFinish(session);
        } finally {
            session.getLock().unlock();
        }
    }

    void handleRaceTimeout(UUID raceId) {
        RaceSession session = activeSessions.get(raceId);
        if (session == null) {
            return;
        }
        session.getLock().lock();
        try {
            if (session.getState() != RaceState.RUNNING) {
                return;
            }
            log.info("Race {} timed out; marking remaining racers DNF", raceId);
            for (RacerSessionState racerState : session.getParticipants().values()) {
                if (!racerState.isFinished() && !racerState.isDnf()) {
                    racerState.setDnf(true);
                    persistRacerResult(session, racerState);
                }
            }
            finishRace(session);
        } finally {
            session.getLock().unlock();
        }
    }

    private void flushDirtyStandings(UUID raceId) {
        RaceSession session = activeSessions.get(raceId);
        if (session == null || !session.isStandingsDirty()) {
            return;
        }
        session.getLock().lock();
        try {
            if (session.getState() == RaceState.RUNNING && session.isStandingsDirty()) {
                session.setStandingsDirty(false);
                broadcastStandings(session);
            }
        } finally {
            session.getLock().unlock();
        }
    }

    private void checkAllDoneAndFinish(RaceSession session) {
        boolean allDone = !session.getParticipants().isEmpty()
                && session.getParticipants().values().stream()
                .allMatch(p -> p.isFinished() || p.isDnf());
        if (allDone) {
            finishRace(session);
        }
    }

    private void finishRace(RaceSession session) {
        Instant now = Instant.now();
        session.setState(RaceState.FINISHED);
        session.setRaceEndAt(now);
        session.setStandingsDirty(false);
        session.cancelScheduledTasks();

        persistRaceState(
                session.getRaceId(),
                RaceState.FINISHED,
                session.getCountdownStartAt(),
                session.getRaceStartAt(),
                now
        );
        broadcastState(session, now);
        broadcastStandings(session);
        activeSessions.remove(session.getRaceId());
        log.info("Race {} finished at {}", session.getRaceId(), now);
    }

    private RaceSession getOrLoadSession(UUID raceId) {
        return activeSessions.computeIfAbsent(raceId, id -> {
            Race race = raceRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Race not found: " + id));
            RaceSession session = new RaceSession(
                    race.getId(),
                    race.getRoom().getId(),
                    PassageDto.from(race.getPassage()),
                    race.getState()
            );
            session.setCountdownStartAt(race.getCountdownStartedAt());
            session.setRaceStartAt(race.getStartedAt());
            session.setRaceEndAt(race.getEndedAt());
            return session;
        });
    }

    private void persistRaceState(
            UUID raceId,
            RaceState state,
            Instant countdownStartedAt,
            Instant startedAt,
            Instant endedAt
    ) {
        raceRepository.findById(raceId).ifPresent(race -> {
            race.setState(state);
            race.setCountdownStartedAt(countdownStartedAt);
            race.setStartedAt(startedAt);
            race.setEndedAt(endedAt);
            raceRepository.save(race);
        });
    }

    private void persistRacerResult(RaceSession session, RacerSessionState racerState) {
        Race race = raceRepository.findById(session.getRaceId()).orElse(null);
        Racer racer = racerRepository.findById(racerState.getRacerId()).orElse(null);
        if (race == null || racer == null) {
            log.warn("Skipping RaceResult persistence for race {} racer {} (entity missing)",
                    session.getRaceId(), racerState.getRacerId());
            return;
        }

        ScoringEngine.FinalScoreResult finalScore = scoringEngine.finalizeScore(
                session.getRaceId(),
                racerState.getRacerId(),
                session.getPassage().content(),
                racerState.getAcceptedBatches(),
                session.getRaceStartAt(),
                racerState.getFinishedAt(),
                racerState.isDnf()
        );

        RaceResult result = raceResultRepository
                .findByRaceIdAndRacerId(session.getRaceId(), racerState.getRacerId())
                .orElseGet(RaceResult::new);
        result.setRace(race);
        result.setRacer(racer);
        result.setWpm(finalScore.wpm());
        result.setAccuracy(finalScore.accuracy());
        result.setProgressPercent(racerState.isDnf() ? finalScore.progressPercent() : 100.0);
        result.setDnf(racerState.isDnf());
        result.setFinishPosition(racerState.getFinishPosition());
        result.setFinishedAt(racerState.getFinishedAt());
        result.setFlagStatus(finalScore.flagged() ? FlagStatus.FLAGGED : FlagStatus.NONE);
        result.setFlagReason(finalScore.flagReason());
        raceResultRepository.save(result);
    }

    private void broadcastState(RaceSession session, Instant now) {
        RaceStateMessage msg = session.toStateMessage(now);
        messagingTemplate.convertAndSend("/topic/races/" + session.getRaceId() + "/state", msg);
    }

    private void broadcastStandings(RaceSession session) {
        StandingsMessage msg = session.toStandingsMessage(Instant.now());
        messagingTemplate.convertAndSend("/topic/races/" + session.getRaceId() + "/standings", msg);
    }

    private void sendError(RacerPrincipal principal, String code, String message, Long seq) {
        WsErrorMessage error = new WsErrorMessage(code, message, seq, Instant.now());
        messagingTemplate.convertAndSendToUser(principal.getName(), "/queue/errors", error);
    }
}
