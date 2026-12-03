package com.example.service;

import com.example.dto.MatchmakingStatusResponse;
import com.example.dto.RoomResponse;
import com.example.model.*;
import com.example.repository.MatchmakingQueueRepository;
import com.example.repository.RacerRepository;
import com.example.repository.RoomParticipantRepository;
import com.example.repository.RoomRepository;
import com.example.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Service for matchmaking operations.
 */
@Service
public class MatchmakingService {
    
    @Autowired
    private MatchmakingQueueRepository queueRepository;
    
    @Autowired
    private RoomRepository roomRepository;
    
    @Autowired
    private RoomParticipantRepository participantRepository;
    
    @Autowired
    private RacerRepository racerRepository;
    
    @Autowired
    private RoomCodeGenerator roomCodeGenerator;
    
    @Value("${matchmaking.min.players:4}")
    private int minPlayers;
    
    @Value("${matchmaking.max.players:8}")
    private int maxPlayers;
    
    /**
     * Join matchmaking queue.
     */
    @Transactional
    public MatchmakingStatusResponse joinQueue(UserPrincipal principal) {
        // Check if already in queue
        if (principal.getIsGuest()) {
            if (queueRepository.existsByGuestId(principal.getGuestId())) {
                return getStatus(principal);
            }
        } else {
            Racer racer = racerRepository.findById(principal.getUserId())
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));
            if (queueRepository.existsByRacer(racer)) {
                return getStatus(principal);
            }
        }
        
        // Add to queue
        MatchmakingQueue queueEntry = new MatchmakingQueue();
        
        if (principal.getIsGuest()) {
            queueEntry.setGuestId(principal.getGuestId());
        } else {
            Racer racer = racerRepository.findById(principal.getUserId())
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));
            queueEntry.setRacer(racer);
        }
        
        queueRepository.save(queueEntry);
        
        // Try to match immediately
        tryMatch();
        
        return getStatus(principal);
    }
    
    /**
     * Leave matchmaking queue.
     */
    @Transactional
    public void leaveQueue(UserPrincipal principal) {
        if (principal.getIsGuest()) {
            queueRepository.deleteByGuestId(principal.getGuestId());
        } else {
            Racer racer = racerRepository.findById(principal.getUserId())
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));
            queueRepository.deleteByRacer(racer);
        }
    }
    
    /**
     * Get matchmaking status for user.
     */
    @Transactional(readOnly = true)
    public MatchmakingStatusResponse getStatus(UserPrincipal principal) {
        MatchmakingQueue queueEntry;
        
        if (principal.getIsGuest()) {
            queueEntry = queueRepository.findByGuestId(principal.getGuestId()).orElse(null);
        } else {
            Racer racer = racerRepository.findById(principal.getUserId())
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));
            queueEntry = queueRepository.findByRacer(racer).orElse(null);
        }
        
        if (queueEntry == null) {
            // Not in queue
            return new MatchmakingStatusResponse(
                    false,
                    null,
                    0L,
                    false,
                    null,
                    "Not in matchmaking queue"
            );
        }
        
        // Calculate position in queue
        List<MatchmakingQueue> allInQueue = queueRepository.findAllOrderByJoinedAtWithLock();
        long position = -1;
        for (int i = 0; i < allInQueue.size(); i++) {
            if (allInQueue.get(i).getId().equals(queueEntry.getId())) {
                position = i + 1;
                break;
            }
        }
        
        return new MatchmakingStatusResponse(
                true,
                position,
                (long) allInQueue.size(),
                false,
                null,
                "Waiting in queue..."
        );
    }
    
    /**
     * Try to match waiting players into rooms.
     * This is called after each join and can also be called periodically.
     */
    @Transactional
    public void tryMatch() {
        List<MatchmakingQueue> waiting = queueRepository.findAllOrderByJoinedAtWithLock();
        
        // Need at least minPlayers to match
        if (waiting.size() < minPlayers) {
            return;
        }
        
        // Create batches of up to maxPlayers
        List<MatchmakingQueue> batch = new ArrayList<>();
        
        for (MatchmakingQueue entry : waiting) {
            batch.add(entry);
            
            if (batch.size() >= maxPlayers) {
                // Create room for this batch
                createMatchedRoom(batch);
                batch.clear();
            }
        }
        
        // Create room for remaining batch if it meets minimum
        if (batch.size() >= minPlayers) {
            createMatchedRoom(batch);
        }
    }
    
    /**
     * Create a room for matched players and remove them from queue.
     */
    private void createMatchedRoom(List<MatchmakingQueue> players) {
        // Generate unique room code
        String roomCode;
        do {
            roomCode = roomCodeGenerator.generate();
        } while (roomRepository.existsByRoomCode(roomCode));
        
        // Create room
        Room room = new Room();
        room.setRoomCode(roomCode);
        room.setRoomName("Matched Game");
        room.setVisibility(RoomVisibility.PUBLIC);
        room.setStatus(RoomStatus.WAITING);
        room.setMaxPlayers(maxPlayers);
        
        // First player is host
        MatchmakingQueue hostEntry = players.get(0);
        room.setHostId(hostEntry.getParticipantId());
        
        room = roomRepository.save(room);
        
        // Add all players as participants
        for (int i = 0; i < players.size(); i++) {
            MatchmakingQueue entry = players.get(i);
            
            RoomParticipant participant = new RoomParticipant();
            participant.setRoom(room);
            participant.setIsHost(i == 0); // First is host
            participant.setConnectionStatus(ConnectionStatus.CONNECTED);
            
            if (entry.getGuestId() != null) {
                participant.setGuestId(entry.getGuestId());
            } else {
                participant.setRacer(entry.getRacer());
            }
            
            participantRepository.save(participant);
        }
        
        // Remove matched players from queue
        queueRepository.deleteAll(players);
    }
}
