package com.typerace.repository;

import com.typerace.domain.FlagStatus;
import com.typerace.domain.RaceResult;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RaceResultRepository extends JpaRepository<RaceResult, UUID> {
    List<RaceResult> findByRaceId(UUID raceId);
    Optional<RaceResult> findByRaceIdAndRacerId(UUID raceId, UUID racerId);
    List<RaceResult> findByFlagStatus(FlagStatus flagStatus);
    List<RaceResult> findByRacerIdOrderByRecordedAtDesc(UUID racerId);
}
