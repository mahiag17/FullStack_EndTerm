package com.example.repository;

import com.example.model.MatchmakingQueue;
import com.example.model.Racer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

/**
 * Repository for MatchmakingQueue entity.
 */
@Repository
public interface MatchmakingQueueRepository extends JpaRepository<MatchmakingQueue, Long> {
    
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT mq FROM MatchmakingQueue mq ORDER BY mq.joinedAt ASC")
    List<MatchmakingQueue> findAllOrderByJoinedAtWithLock();
    
    Optional<MatchmakingQueue> findByRacer(Racer racer);
    
    Optional<MatchmakingQueue> findByGuestId(String guestId);
    
    boolean existsByRacer(Racer racer);
    
    boolean existsByGuestId(String guestId);
    
    @Query("SELECT COUNT(mq) FROM MatchmakingQueue mq")
    long countWaitingPlayers();
    
    void deleteByRacer(Racer racer);
    
    void deleteByGuestId(String guestId);
}
