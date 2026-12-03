package com.typerace.repository;

import com.typerace.domain.Race;
import com.typerace.domain.RaceState;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RaceRepository extends JpaRepository<Race, UUID> {
    List<Race> findByRoomId(UUID roomId);
    List<Race> findByState(RaceState state);
}
