package com.typerace.spi;

import com.typerace.dto.ws.InputBatchMessage;
import com.typerace.dto.ws.KeystrokeEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * SPI for typing reconstruction, live WPM/accuracy calculation, and anti-cheat evaluation.
 * Person 3 implements this as a @Service; Person 1 provides a @ConditionalOnMissingBean fallback.
 */
public interface ScoringEngine {

    record LiveScoreUpdate(
            String reconstructedText,
            int correctChars,
            int totalTypedChars,
            double progressPercent,
            double liveWpm,
            double accuracy,
            boolean completed
    ) {
    }

    record FinalScoreResult(
            double wpm,
            double accuracy,
            double progressPercent,
            boolean flagged,
            String flagReason
    ) {
    }

    LiveScoreUpdate evaluateLive(
            String passageContent,
            String currentText,
            List<KeystrokeEvent> newEvents,
            long elapsedMillis
    );

    FinalScoreResult finalizeScore(
            UUID raceId,
            UUID racerId,
            String passageContent,
            List<InputBatchMessage> allBatches,
            Instant raceStartAt,
            Instant racerFinishedAt,
            boolean dnf
    );
}
