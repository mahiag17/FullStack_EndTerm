package com.typerace.realtime.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "typerace.realtime")
public class RealtimeProperties {

    private int countdownSeconds = 5;
    private int raceTimeoutSeconds = 180;
    private int disconnectGraceSeconds = 15;
    private int maxBatchSize = 25;
    private int maxBatchesPerSecond = 15;
    private long standingsBroadcastIntervalMs = 250;
    private String allowedOrigins = "*";

    public int getCountdownSeconds() {
        return countdownSeconds;
    }

    public void setCountdownSeconds(int countdownSeconds) {
        this.countdownSeconds = countdownSeconds;
    }

    public int getRaceTimeoutSeconds() {
        return raceTimeoutSeconds;
    }

    public void setRaceTimeoutSeconds(int raceTimeoutSeconds) {
        this.raceTimeoutSeconds = raceTimeoutSeconds;
    }

    public int getDisconnectGraceSeconds() {
        return disconnectGraceSeconds;
    }

    public void setDisconnectGraceSeconds(int disconnectGraceSeconds) {
        this.disconnectGraceSeconds = disconnectGraceSeconds;
    }

    public int getMaxBatchSize() {
        return maxBatchSize;
    }

    public void setMaxBatchSize(int maxBatchSize) {
        this.maxBatchSize = maxBatchSize;
    }

    public int getMaxBatchesPerSecond() {
        return maxBatchesPerSecond;
    }

    public void setMaxBatchesPerSecond(int maxBatchesPerSecond) {
        this.maxBatchesPerSecond = maxBatchesPerSecond;
    }

    public long getStandingsBroadcastIntervalMs() {
        return standingsBroadcastIntervalMs;
    }

    public void setStandingsBroadcastIntervalMs(long standingsBroadcastIntervalMs) {
        this.standingsBroadcastIntervalMs = standingsBroadcastIntervalMs;
    }

    public String getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(String allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }
}
