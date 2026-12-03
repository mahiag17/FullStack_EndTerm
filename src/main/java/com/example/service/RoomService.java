package com.example.service;

import com.example.dto.*;
import com.example.model.*;
import com.example.repository.RacerRepository;
import com.example.repository.RoomParticipantRepository;
import com.example.repository.RoomRepository;
import com.example.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Service for room management operations.
 */
@Service
public class RoomService {
    
    @Autowired
    private RoomRepository roomRepository;
    
    @Autowired
    private RoomParticipantRepository participantRepository;
    
    @Autowired
    private RacerRepository racerRepository;
    
    @Autowired
    private RoomCodeGenerator roomCodeGenerator;
    
    /**
     * Create a new room.
     */
    @Transactional
    public RoomResponse createRoom(CreateRoomRequest request, UserPrincipal principal) {
        // Generate unique room code
        String roomCode;
        do {
            roomCode = roomCodeGenerator.generate();
        } while (roomRepository.existsByRoomCode(roomCode));
        
        // Create room
        Room room = new Room();
        room.setRoomCode(roomCode);
        room.setRoomName(request.getRoomName());
        room.setVisibility(request.getVisibility());
        room.setStatus(RoomStatus.WAITING);
        room.setMaxPlayers(request.getMaxPlayers());
        room.setHostId(principal.getParticipantId());
        
        room = roomRepository.save(room);
        
        // Add creator as first participant and host
        RoomParticipant participant = new RoomParticipant();
        participant.setRoom(room);
        
        if (principal.getIsGuest()) {
            participant.setGuestId(principal.getGuestId());
        } else {
            Racer racer = racerRepository.findById(principal.getUserId())
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));
            participant.setRacer(racer);
        }
        
        participant.setIsHost(true);
        participant.setConnectionStatus(ConnectionStatus.CONNECTED);
        
        participantRepository.save(participant);
        
        return buildRoomResponse(room);
    }
    
    /**
     * Join a room.
     */
    @Transactional
    public RoomResponse joinRoom(String roomCode, JoinRoomRequest request, UserPrincipal principal) {
        // Find room
        Room room = roomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new IllegalArgumentException("Room not found"));
        
        // Check room status
        if (room.getStatus() != RoomStatus.WAITING) {
            throw new IllegalStateException("Room is not accepting players");
        }
        
        // Check if private room requires invite code
        if (room.getVisibility() == RoomVisibility.PRIVATE) {
            if (request.getInviteCode() == null || !request.getInviteCode().equals(roomCode)) {
                throw new IllegalArgumentException("Invalid invite code");
            }
        }
        
        // Check capacity
        long currentCount = participantRepository.countByRoom(room);
        if (currentCount >= room.getMaxPlayers()) {
            throw new IllegalStateException("Room is full");
        }
        
        // Check for duplicate membership
        if (principal.getIsGuest()) {
            if (participantRepository.existsByRoomAndGuestId(room, principal.getGuestId())) {
                throw new IllegalStateException("Already joined this room");
            }
        } else {
            if (participantRepository.existsByRoomAndRacerId(room, principal.getUserId())) {
                throw new IllegalStateException("Already joined this room");
            }
        }
        
        // Add participant
        RoomParticipant participant = new RoomParticipant();
        participant.setRoom(room);
        
        if (principal.getIsGuest()) {
            participant.setGuestId(principal.getGuestId());
        } else {
            Racer racer = racerRepository.findById(principal.getUserId())
                    .orElseThrow(() -> new IllegalArgumentException("User not found"));
            participant.setRacer(racer);
        }
        
        participant.setIsHost(false);
        participant.setConnectionStatus(ConnectionStatus.CONNECTED);
        
        participantRepository.save(participant);
        
        return buildRoomResponse(room);
    }
    
    /**
     * Leave a room.
     */
    @Transactional
    public void leaveRoom(String roomCode, UserPrincipal principal) {
        // Find room
        Room room = roomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new IllegalArgumentException("Room not found"));
        
        // Find participant
        RoomParticipant participant;
        if (principal.getIsGuest()) {
            participant = participantRepository.findByRoomAndGuestId(room, principal.getGuestId())
                    .orElseThrow(() -> new IllegalArgumentException("Not a member of this room"));
        } else {
            participant = participantRepository.findByRoomAndRacerId(room, principal.getUserId())
                    .orElseThrow(() -> new IllegalArgumentException("Not a member of this room"));
        }
        
        boolean wasHost = participant.getIsHost();
        
        // Remove participant
        participantRepository.delete(participant);
        
        // Check if room is now empty
        long remainingCount = participantRepository.countByRoom(room);
        
        if (remainingCount == 0) {
            // Delete empty room
            roomRepository.delete(room);
        } else if (wasHost) {
            // Transfer host to another participant
            List<RoomParticipant> remaining = participantRepository.findByRoomOrderByJoinedAtAsc(room);
            if (!remaining.isEmpty()) {
                RoomParticipant newHost = remaining.get(0);
                newHost.setIsHost(true);
                participantRepository.save(newHost);
                
                // Update room hostId
                room.setHostId(newHost.getParticipantId());
                roomRepository.save(room);
            }
        }
    }
    
    /**
     * Get room by code.
     */
    @Transactional(readOnly = true)
    public RoomResponse getRoom(String roomCode) {
        Room room = roomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new IllegalArgumentException("Room not found"));
        
        return buildRoomResponse(room);
    }
    
    /**
     * Get public rooms.
     */
    @Transactional(readOnly = true)
    public List<RoomResponse> getPublicRooms() {
        List<Room> rooms = roomRepository.findByVisibilityAndStatus(RoomVisibility.PUBLIC, RoomStatus.WAITING);
        return rooms.stream()
                .map(this::buildRoomResponse)
                .collect(Collectors.toList());
    }
    
    /**
     * Build room response DTO with participants.
     */
    private RoomResponse buildRoomResponse(Room room) {
        List<RoomParticipant> participants = participantRepository.findByRoomOrderByJoinedAtAsc(room);
        
        List<ParticipantInfo> participantInfos = participants.stream()
                .map(this::buildParticipantInfo)
                .collect(Collectors.toList());
        
        RoomResponse response = new RoomResponse();
        response.setId(room.getId());
        response.setRoomCode(room.getRoomCode());
        response.setRoomName(room.getRoomName());
        response.setVisibility(room.getVisibility());
        response.setStatus(room.getStatus());
        response.setMaxPlayers(room.getMaxPlayers());
        response.setCurrentPlayers(participants.size());
        response.setHostId(room.getHostId());
        response.setCreatedAt(room.getCreatedAt());
        response.setParticipants(participantInfos);
        
        return response;
    }
    
    /**
     * Build participant info DTO.
     */
    private ParticipantInfo buildParticipantInfo(RoomParticipant participant) {
        ParticipantInfo info = new ParticipantInfo();
        info.setId(participant.getId());
        info.setParticipantId(participant.getParticipantId());
        info.setDisplayName(participant.getDisplayName());
        info.setIsHost(participant.getIsHost());
        info.setConnectionStatus(participant.getConnectionStatus());
        info.setJoinedAt(participant.getJoinedAt());
        
        return info;
    }
}
