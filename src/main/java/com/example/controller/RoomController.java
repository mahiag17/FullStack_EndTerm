package com.example.controller;

import com.example.dto.CreateRoomRequest;
import com.example.dto.JoinRoomRequest;
import com.example.dto.RoomResponse;
import com.example.security.UserPrincipal;
import com.example.service.RoomService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller for room management endpoints.
 */
@RestController
@RequestMapping("/api/rooms")
public class RoomController {
    
    @Autowired
    private RoomService roomService;
    
    /**
     * Create a new room.
     */
    @PostMapping
    public ResponseEntity<RoomResponse> createRoom(
            @Valid @RequestBody CreateRoomRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        
        RoomResponse response = roomService.createRoom(request, principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
    
    /**
     * Join a room.
     */
    @PostMapping("/{roomCode}/join")
    public ResponseEntity<RoomResponse> joinRoom(
            @PathVariable String roomCode,
            @RequestBody(required = false) JoinRoomRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        
        if (request == null) {
            request = new JoinRoomRequest();
        }
        
        RoomResponse response = roomService.joinRoom(roomCode, request, principal);
        return ResponseEntity.ok(response);
    }
    
    /**
     * Leave a room.
     */
    @DeleteMapping("/{roomCode}/leave")
    public ResponseEntity<Void> leaveRoom(
            @PathVariable String roomCode,
            @AuthenticationPrincipal UserPrincipal principal) {
        
        roomService.leaveRoom(roomCode, principal);
        return ResponseEntity.noContent().build();
    }
    
    /**
     * Get room details.
     */
    @GetMapping("/{roomCode}")
    public ResponseEntity<RoomResponse> getRoom(@PathVariable String roomCode) {
        RoomResponse response = roomService.getRoom(roomCode);
        return ResponseEntity.ok(response);
    }
    
    /**
     * Get public rooms.
     */
    @GetMapping("/public")
    public ResponseEntity<List<RoomResponse>> getPublicRooms() {
        List<RoomResponse> rooms = roomService.getPublicRooms();
        return ResponseEntity.ok(rooms);
    }
}
