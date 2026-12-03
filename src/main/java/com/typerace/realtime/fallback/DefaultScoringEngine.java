package com.typerace.realtime.fallback;

import com.typerace.dto.ws.InputBatchMessage;
import com.typerace.dto.ws.KeystrokeEvent;
import com.typerace.dto.ws.KeystrokeEventType;
import com.typerace.spi.ScoringEngine;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
/**
 * Fallback ScoringEngine used until Person 3's full scoring + anti-cheat @Service is merged.
 */
public class DefaultScoringEngine implements ScoringEngine {

    @Override
    public LiveScoreUpdate evaluateLive(
            String passageContent,
            String currentText,
            List<KeystrokeEvent> newEvents,
            long elapsedMillis
    ) {
        StringBuilder sb = new StringBuilder(currentText == null ? "" : currentText);
        for (KeystrokeEvent event : newEvents) {
            if (event.type() == KeystrokeEventType.INSERT && event.ch() != null) {
                int idx = Math.clamp(event.index(), 0, sb.length());
                sb.insert(idx, event.ch());
            } else if (event.type() == KeystrokeEventType.DELETE && sb.length() > 0) {
                int idx = Math.clamp(event.index(), 0, sb.length() - 1);
                sb.deleteCharAt(idx);
            }
        }

        String reconstructed = sb.toString();
        int correctChars = 0;
        int minLen = Math.min(reconstructed.length(), passageContent.length());
        for (int i = 0; i < minLen; i++) {
            if (reconstructed.charAt(i) == passageContent.charAt(i)) {
                correctChars++;
            } else {
                break;
            }
        }

        double progressPercent = passageContent.isEmpty()
                ? 100.0
                : Math.min(100.0, (correctChars * 100.0) / passageContent.length());

        double minutes = Math.max(elapsedMillis, 500L) / 60_000.0;
        double liveWpm = (correctChars / 5.0) / minutes;
        double accuracy = reconstructed.isEmpty()
                ? 100.0
                : (correctChars * 100.0) / reconstructed.length();

        boolean completed = reconstructed.equals(passageContent);
        return new LiveScoreUpdate(
                reconstructed,
                correctChars,
                reconstructed.length(),
                round2(progressPercent),
                round2(liveWpm),
                round2(accuracy),
                completed
        );
    }

    @Override
    public FinalScoreResult finalizeScore(
            UUID raceId,
            UUID racerId,
            String passageContent,
            List<InputBatchMessage> allBatches,
            Instant raceStartAt,
            Instant racerFinishedAt,
            boolean dnf
    ) {
        String current = "";
        long elapsed = (raceStartAt != null && racerFinishedAt != null)
                ? Math.max(500L, racerFinishedAt.toEpochMilli() - raceStartAt.toEpochMilli())
                : 1000L;

        LiveScoreUpdate last = new LiveScoreUpdate("", 0, 0, 0.0, 0.0, 100.0, false);
        for (InputBatchMessage batch : allBatches) {
            last = evaluateLive(passageContent, current, batch.events(), elapsed);
            current = last.reconstructedText();
        }

        return new FinalScoreResult(
                last.liveWpm(),
                last.accuracy(),
                last.progressPercent(),
                false,
                null
        );
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
