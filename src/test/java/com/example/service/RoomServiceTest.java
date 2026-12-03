package com.example.service;

import com.example.dto.CreateRoomRequest;
import com.example.dto.JoinRoomRequest;
import com.example.dto.RoomResponse;
import com.example.model.*;
import com.example.repository.RacerRepository;
import com.example.repository.RoomParticipantRepository;
import com.example.repository.RoomRepository;
import com.example.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoomServiceTest {
    
    @Mock
    private RoomRepository roomRepository;
    
    @Mock
    private RoomParticipantRepository participantRepository;
    
    @Mock
    private RacerRepository racerRepository;
    
    @Mock
    private RoomCodeGenerator roomCodeGenerator;
    
    @InjectMocks
    private RoomService roomService;
    
    private UserPrincipal registeredUser;
    private UserPrincipal guestUser;
    private Racer testRacer;
    private Room testRoom;
    
    @BeforeEach
    void setUp() {
        testRacer = new Racer();
        testRacer.setId(1L);
        testRacer.setUsername("testuser");
        testRacer.setEmail("test@example.com");
        
        registeredUser = UserPrincipal.forUser(1L, "test@example.com", RacerRole.RACER);
        guestUser = UserPrincipal.forGuest("guest_123", "GuestPlayer");
        
        testRoom = new Room();
        testRoom.setId(1L);
        testRoom.setRoomCode("ABC123");
        testRoom.setRoomName("Test Room");
        testRoom.setVisibility(RoomVisibility.PUBLIC);
        testRoom.setStatus(RoomStatus.WAITING);
        testRoom.setMaxPlayers(8);
        testRoom.setHostId("racer:1");
    }
    
    @Test
    void createRoom_Success() {
        // Arrange
        CreateRoomRequest request = new CreateRoomRequest("Test Room", RoomVisibility.PUBLIC, 8);
        when(roomCodeGenerator.generate()).thenReturn("ABC123");
        when(roomRepository.existsByRoomCode(anyString())).thenReturn(false);
        when(roomRepository.save(any(Room.class))).thenReturn(testRoom);
        when(racerRepository.findById(any())).thenReturn(Optional.of(testRacer));
        when(participantRepository.save(any(RoomParticipant.class))).thenReturn(new RoomParticipant());
        when(participantRepository.findByRoomOrderByJoinedAtAsc(any())).thenReturn(new ArrayList<>());
        
        // Act
        RoomResponse response = roomService.createRoom(request, registeredUser);
        
        // Assert
        assertNotNull(response);
        assertEquals("ABC123", response.getRoomCode());
        assertEquals("Test Room", response.getRoomName());
        verify(roomRepository).save(any(Room.class));
        verify(participantRepository).save(any(RoomParticipant.class));
    }
    
    @Test
    void joinRoom_Public_Success() {
        // Arrange
        JoinRoomRequest request = new JoinRoomRequest();
        when(roomRepository.findByRoomCode(anyString())).thenReturn(Optional.of(testRoom));
        when(participantRepository.countByRoom(any())).thenReturn(2L);
        when(participantRepository.existsByRoomAndRacerId(any(), any())).thenReturn(false);
        when(racerRepository.findById(any())).thenReturn(Optional.of(testRacer));
        when(participantRepository.save(any(RoomParticipant.class))).thenReturn(new RoomParticipant());
        when(participantRepository.findByRoomOrderByJoinedAtAsc(any())).thenReturn(new ArrayList<>());
        
        // Act
        RoomResponse response = roomService.joinRoom("ABC123", request, registeredUser);
        
        // Assert
        assertNotNull(response);
        verify(participantRepository).save(any(RoomParticipant.class));
    }
    
    @Test
    void joinRoom_Private_ValidInviteCode_Success() {
        // Arrange
        testRoom.setVisibility(RoomVisibility.PRIVATE);
        JoinRoomRequest request = new JoinRoomRequest("ABC123");
        when(roomRepository.findByRoomCode(anyString())).thenReturn(Optional.of(testRoom));
        when(participantRepository.countByRoom(any())).thenReturn(2L);
        when(participantRepository.existsByRoomAndRacerId(any(), any())).thenReturn(false);
        when(racerRepository.findById(any())).thenReturn(Optional.of(testRacer));
        when(participantRepository.save(any(RoomParticipant.class))).thenReturn(new RoomParticipant());
        when(participantRepository.findByRoomOrderByJoinedAtAsc(any())).thenReturn(new ArrayList<>());
        
        // Act
        RoomResponse response = roomService.joinRoom("ABC123", request, registeredUser);
        
        // Assert
        assertNotNull(response);
    }
    
    @Test
    void joinRoom_Private_InvalidInviteCode_ThrowsException() {
        // Arrange
        testRoom.setVisibility(RoomVisibility.PRIVATE);
        JoinRoomRequest request = new JoinRoomRequest("WRONG");
        when(roomRepository.findByRoomCode(anyString())).thenReturn(Optional.of(testRoom));
        
        // Act & Assert
        assertThrows(IllegalArgumentException.class, 
                () -> roomService.joinRoom("ABC123", request, registeredUser));
    }
    
    @Test
    void joinRoom_RoomFull_ThrowsException() {
        // Arrange
        JoinRoomRequest request = new JoinRoomRequest();
        when(roomRepository.findByRoomCode(anyString())).thenReturn(Optional.of(testRoom));
        when(participantRepository.countByRoom(any())).thenReturn(8L); // Full
        
        // Act & Assert
        assertThrows(IllegalStateException.class, 
                () -> roomService.joinRoom("ABC123", request, registeredUser));
    }
    
    @Test
    void joinRoom_AlreadyJoined_ThrowsException() {
        // Arrange
        JoinRoomRequest request = new JoinRoomRequest();
        when(roomRepository.findByRoomCode(anyString())).thenReturn(Optional.of(testRoom));
        when(participantRepository.countByRoom(any())).thenReturn(2L);
        when(participantRepository.existsByRoomAndRacerId(any(), any())).thenReturn(true);
        
        // Act & Assert
        assertThrows(IllegalStateException.class, 
                () -> roomService.joinRoom("ABC123", request, registeredUser));
    }
    
    @Test
    void joinRoom_RoomInProgress_ThrowsException() {
        // Arrange
        testRoom.setStatus(RoomStatus.IN_PROGRESS);
        JoinRoomRequest request = new JoinRoomRequest();
        when(roomRepository.findByRoomCode(anyString())).thenReturn(Optional.of(testRoom));
        
        // Act & Assert
        assertThrows(IllegalStateException.class, 
                () -> roomService.joinRoom("ABC123", request, registeredUser));
    }
    
    @Test
    void leaveRoom_Success() {
        // Arrange
        RoomParticipant participant = new RoomParticipant();
        participant.setRoom(testRoom);
        participant.setRacer(testRacer);
        participant.setIsHost(false);
        
        when(roomRepository.findByRoomCode(anyString())).thenReturn(Optional.of(testRoom));
        when(participantRepository.findByRoomAndRacerId(any(), any())).thenReturn(Optional.of(participant));
        when(participantRepository.countByRoom(any())).thenReturn(2L);
        
        // Act
        roomService.leaveRoom("ABC123", registeredUser);
        
        // Assert
        verify(participantRepository).delete(participant);
    }
    
    @Test
    void leaveRoom_LastPerson_DeletesRoom() {
        // Arrange
        RoomParticipant participant = new RoomParticipant();
        participant.setRoom(testRoom);
        participant.setRacer(testRacer);
        participant.setIsHost(true);
        
        when(roomRepository.findByRoomCode(anyString())).thenReturn(Optional.of(testRoom));
        when(participantRepository.findByRoomAndRacerId(any(), any())).thenReturn(Optional.of(participant));
        when(participantRepository.countByRoom(any())).thenReturn(0L);
        
        // Act
        roomService.leaveRoom("ABC123", registeredUser);
        
        // Assert
        verify(participantRepository).delete(participant);
        verify(roomRepository).delete(testRoom);
    }
    
    @Test
    void leaveRoom_Host_TransfersHost() {
        // Arrange
        RoomParticipant hostParticipant = new RoomParticipant();
        hostParticipant.setRoom(testRoom);
        hostParticipant.setRacer(testRacer);
        hostParticipant.setIsHost(true);
        
        RoomParticipant newHostParticipant = new RoomParticipant();
        newHostParticipant.setRoom(testRoom);
        newHostParticipant.setRacer(testRacer);
        newHostParticipant.setIsHost(false);
        
        when(roomRepository.findByRoomCode(anyString())).thenReturn(Optional.of(testRoom));
        when(participantRepository.findByRoomAndRacerId(any(), any())).thenReturn(Optional.of(hostParticipant));
        when(participantRepository.countByRoom(any())).thenReturn(1L);
        when(participantRepository.findByRoomOrderByJoinedAtAsc(any()))
                .thenReturn(Arrays.asList(newHostParticipant));
        
        // Act
        roomService.leaveRoom("ABC123", registeredUser);
        
        // Assert
        verify(participantRepository).delete(hostParticipant);
        verify(participantRepository).save(newHostParticipant);
        assertTrue(newHostParticipant.getIsHost());
    }
    
    @Test
    void getPublicRooms_Success() {
        // Arrange
        List<Room> rooms = Arrays.asList(testRoom);
        when(roomRepository.findByVisibilityAndStatus(RoomVisibility.PUBLIC, RoomStatus.WAITING))
                .thenReturn(rooms);
        when(participantRepository.findByRoomOrderByJoinedAtAsc(any())).thenReturn(new ArrayList<>());
        
        // Act
        List<RoomResponse> response = roomService.getPublicRooms();
        
        // Assert
        assertNotNull(response);
        assertEquals(1, response.size());
    }
}
