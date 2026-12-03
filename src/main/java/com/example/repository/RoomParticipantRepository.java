package com.example.repository;

import com.example.model.Room;
import com.example.model.RoomParticipant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for RoomParticipant entity.
 */
@Repository
public interface RoomParticipantRepository extends JpaRepository<RoomParticipant, Long> {
    
    List<RoomParticipant> findByRoom(Room room);
    
    List<RoomParticipant> findByRoomOrderByJoinedAtAsc(Room room);
    
    long countByRoom(Room room);
    
    @Query("SELECT rp FROM RoomParticipant rp WHERE rp.room = :room AND rp.racer.id = :racerId")
    Optional<RoomParticipant> findByRoomAndRacerId(@Param("room") Room room, @Param("racerId") Long racerId);
    
    @Query("SELECT rp FROM RoomParticipant rp WHERE rp.room = :room AND rp.guestId = :guestId")
    Optional<RoomParticipant> findByRoomAndGuestId(@Param("room") Room room, @Param("guestId") String guestId);
    
    @Query("SELECT rp FROM RoomParticipant rp WHERE rp.room = :room AND rp.isHost = true")
    Optional<RoomParticipant> findHostByRoom(@Param("room") Room room);
    
    void deleteByRoom(Room room);
    
    @Query("SELECT CASE WHEN COUNT(rp) > 0 THEN true ELSE false END FROM RoomParticipant rp WHERE rp.room = :room AND rp.racer.id = :racerId")
    boolean existsByRoomAndRacerId(@Param("room") Room room, @Param("racerId") Long racerId);
    
    @Query("SELECT CASE WHEN COUNT(rp) > 0 THEN true ELSE false END FROM RoomParticipant rp WHERE rp.room = :room AND rp.guestId = :guestId")
    boolean existsByRoomAndGuestId(@Param("room") Room room, @Param("guestId") String guestId);
}
