package com.example.repository;

import com.example.model.Race;
import com.example.model.Room;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository for Race entity.
 * Person 2 provides basic persistence support.
 * Lifecycle management is handled by Person 1.
 */
@Repository
public interface RaceRepository extends JpaRepository<Race, Long> {
    
    Optional<Race> findByRoom(Room room);
    
    Optional<Race> findByRoomId(Long roomId);
}
