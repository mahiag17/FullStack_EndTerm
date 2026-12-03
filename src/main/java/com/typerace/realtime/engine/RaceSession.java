package com.typerace.realtime.engine;

import com.typerace.domain.RaceState;
import com.typerace.dto.ws.PassageDto;
import com.typerace.dto.ws.RaceStateMessage;
import com.typerace.dto.ws.RacerStandingDto;
import com.typerace.dto.ws.StandingsMessage;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

public class RaceSession {

    private final UUID raceId;
    private final UUID roomId;
    private final PassageDto passage;
    private final ReentrantLock lock = new ReentrantLock();
    private final Map<UUID, RacerSessionState> participants = new ConcurrentHashMap<>();
    private final AtomicInteger finishOrderCounter = new AtomicInteger(0);

    private volatile RaceState state;
    private volatile Instant countdownStartAt;
    private volatile Instant raceStartAt;
    private volatile Instant raceEndAt;
    private volatile boolean standingsDirty = false;

    private ScheduledFuture<?> countdownTask;
    private ScheduledFuture<?> timeoutTask;
    private ScheduledFuture<?> standingsTickTask;

    public RaceSession(UUID raceId, UUID roomId, PassageDto passage, RaceState initialState) {
        this.raceId = raceId;
        this.roomId = roomId;
        this.passage = passage;
        this.state = initialState;
    }

    public UUID getRaceId() {
        return raceId;
    }

    public UUID getRoomId() {
        return roomId;
    }

    public PassageDto getPassage() {
        return passage;
    }

    public ReentrantLock getLock() {
        return lock;
    }

    public Map<UUID, RacerSessionState> getParticipants() {
        return participants;
    }

    public RaceState getState() {
        return state;
    }

    public void setState(RaceState state) {
        this.state = state;
    }

    public Instant getCountdownStartAt() {
        return countdownStartAt;
    }

    public void setCountdownStartAt(Instant countdownStartAt) {
        this.countdownStartAt = countdownStartAt;
    }

    public Instant getRaceStartAt() {
        return raceStartAt;
    }

    public void setRaceStartAt(Instant raceStartAt) {
        this.raceStartAt = raceStartAt;
    }

    public Instant getRaceEndAt() {
        return raceEndAt;
    }

    public void setRaceEndAt(Instant raceEndAt) {
        this.raceEndAt = raceEndAt;
    }

    public boolean isStandingsDirty() {
        return standingsDirty;
    }

    public void setStandingsDirty(boolean standingsDirty) {
        this.standingsDirty = standingsDirty;
    }

    public int nextFinishPosition() {
        return finishOrderCounter.incrementAndGet();
    }

    public ScheduledFuture<?> getCountdownTask() {
        return countdownTask;
    }

    public void setCountdownTask(ScheduledFuture<?> countdownTask) {
        this.countdownTask = countdownTask;
    }

    public ScheduledFuture<?> getTimeoutTask() {
        return timeoutTask;
    }

    public void setTimeoutTask(ScheduledFuture<?> timeoutTask) {
        this.timeoutTask = timeoutTask;
    }

    public ScheduledFuture<?> getStandingsTickTask() {
        return standingsTickTask;
    }

    public void setStandingsTickTask(ScheduledFuture<?> standingsTickTask) {
        this.standingsTickTask = standingsTickTask;
    }

    public void cancelScheduledTasks() {
        if (countdownTask != null) {
            countdownTask.cancel(false);
            countdownTask = null;
        }
        if (timeoutTask != null) {
            timeoutTask.cancel(false);
            timeoutTask = null;
        }
        if (standingsTickTask != null) {
            standingsTickTask.cancel(false);
            standingsTickTask = null;
        }
        participants.values().forEach(RacerSessionState::cancelDisconnectGraceTask);
    }

    /**
     * Builds the RaceStateMessage, revealing the passage ONLY when state is RUNNING or FINISHED.
     */
    public RaceStateMessage toStateMessage(Instant now) {
        PassageDto visiblePassage = (state == RaceState.RUNNING || state == RaceState.FINISHED) ? passage : null;
        return new RaceStateMessage(
                raceId,
                roomId,
                state,
                now,
                countdownStartAt,
                raceStartAt,
                raceEndAt,
                visiblePassage
        );
    }

    public StandingsMessage toStandingsMessage(Instant now) {
        List<RacerStandingDto> sorted = participants.values().stream()
                .map(RacerSessionState::toStandingDto)
                .sorted(Comparator
                        .comparing(RacerStandingDto::dnf)
                        .thenComparing(RacerStandingDto::finishPosition, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Comparator.comparingDouble(RacerStandingDto::progressPercent).reversed())
                        .thenComparing(Comparator.comparingDouble(RacerStandingDto::liveWpm).reversed()))
                .toList();
        return new StandingsMessage(raceId, state, now, sorted);
    }
}
