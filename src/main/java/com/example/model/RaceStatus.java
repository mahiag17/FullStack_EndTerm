package com.example.model;

/**
 * Status of a race.
 */
public enum RaceStatus {
    WAITING,        // Waiting for start
    COUNTDOWN,      // Countdown in progress
    IN_PROGRESS,    // Race is active
    COMPLETED,      // Race finished normally
    CANCELLED       // Race was cancelled
}
