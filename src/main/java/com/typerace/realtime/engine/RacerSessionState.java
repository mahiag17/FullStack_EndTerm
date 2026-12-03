package com.typerace.realtime.engine;

import com.typerace.domain.RacerRole;
import com.typerace.dto.ws.InputBatchMessage;
import com.typerace.dto.ws.RacerStandingDto;
import com.typerace.spi.RacerPrincipal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;

public class RacerSessionState {

    private final UUID racerId;
    private final String displayName;
    private final RacerRole role;
    private final SlidingWindowRateLimiter rateLimiter;
    private final List<InputBatchMessage> acceptedBatches = new ArrayList<>();

    private long lastSeq = -1L;
    private String currentText = "";
    private double progressPercent = 0.0;
    private double liveWpm = 0.0;
    private double accuracy = 100.0;
    private boolean connected = true;
    private boolean finished = false;
    private boolean dnf = false;
    private Integer finishPosition;
    private Instant finishedAt;
    private ScheduledFuture<?> disconnectGraceTask;

    public RacerSessionState(RacerPrincipal principal, int maxBatchesPerSecond) {
        this.racerId = principal.racerId();
        this.displayName = principal.displayName();
        this.role = principal.role();
        this.rateLimiter = new SlidingWindowRateLimiter(maxBatchesPerSecond);
    }

    public UUID getRacerId() {
        return racerId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public RacerRole getRole() {
        return role;
    }

    public SlidingWindowRateLimiter getRateLimiter() {
        return rateLimiter;
    }

    public List<InputBatchMessage> getAcceptedBatches() {
        return Collections.unmodifiableList(acceptedBatches);
    }

    public void addAcceptedBatch(InputBatchMessage batch) {
        this.acceptedBatches.add(batch);
    }

    public long getLastSeq() {
        return lastSeq;
    }

    public void setLastSeq(long lastSeq) {
        this.lastSeq = lastSeq;
    }

    public String getCurrentText() {
        return currentText;
    }

    public void setCurrentText(String currentText) {
        this.currentText = currentText;
    }

    public double getProgressPercent() {
        return progressPercent;
    }

    public void setProgressPercent(double progressPercent) {
        this.progressPercent = progressPercent;
    }

    public double getLiveWpm() {
        return liveWpm;
    }

    public void setLiveWpm(double liveWpm) {
        this.liveWpm = liveWpm;
    }

    public double getAccuracy() {
        return accuracy;
    }

    public void setAccuracy(double accuracy) {
        this.accuracy = accuracy;
    }

    public boolean isConnected() {
        return connected;
    }

    public void setConnected(boolean connected) {
        this.connected = connected;
    }

    public boolean isFinished() {
        return finished;
    }

    public void setFinished(boolean finished) {
        this.finished = finished;
    }

    public boolean isDnf() {
        return dnf;
    }

    public void setDnf(boolean dnf) {
        this.dnf = dnf;
    }

    public Integer getFinishPosition() {
        return finishPosition;
    }

    public void setFinishPosition(Integer finishPosition) {
        this.finishPosition = finishPosition;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(Instant finishedAt) {
        this.finishedAt = finishedAt;
    }

    public ScheduledFuture<?> getDisconnectGraceTask() {
        return disconnectGraceTask;
    }

    public void setDisconnectGraceTask(ScheduledFuture<?> disconnectGraceTask) {
        this.disconnectGraceTask = disconnectGraceTask;
    }

    public void cancelDisconnectGraceTask() {
        if (disconnectGraceTask != null) {
            disconnectGraceTask.cancel(false);
            disconnectGraceTask = null;
        }
    }

    public RacerStandingDto toStandingDto() {
        return new RacerStandingDto(
                racerId,
                displayName,
                role,
                progressPercent,
                liveWpm,
                accuracy,
                connected,
                finished,
                dnf,
                finishPosition
        );
    }
}
