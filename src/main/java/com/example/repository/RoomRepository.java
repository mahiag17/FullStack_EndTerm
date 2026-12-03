package com.example.repository;

import com.example.model.Room;
import com.example.model.RoomStatus;
import com.example.model.RoomVisibility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for Room entity.
 */
@Repository
public interface RoomRepository extends JpaRepository<Room, Long> {
    
    Optional<Room> findByRoomCode(String roomCode);
    
    boolean existsByRoomCode(String roomCode);
    
    List<Room> findByVisibilityAndStatus(RoomVisibility visibility, RoomStatus status);
    
    List<Room> findByStatusOrderByCreatedAtDesc(RoomStatus status);
}
