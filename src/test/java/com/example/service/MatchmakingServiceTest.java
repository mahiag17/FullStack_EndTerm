package com.example.service;

import com.example.dto.MatchmakingStatusResponse;
import com.example.model.*;
import com.example.repository.MatchmakingQueueRepository;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MatchmakingServiceTest {
    
    @Mock
    private MatchmakingQueueRepository queueRepository;
    
    @Mock
    private RoomRepository roomRepository;
    
    @Mock
    private RoomParticipantRepository participantRepository;
    
    @Mock
    private RacerRepository racerRepository;
    
    @Mock
    private RoomCodeGenerator roomCodeGenerator;
    
    @InjectMocks
    private MatchmakingService matchmakingService;
    
    private UserPrincipal registeredUser;
    private Racer testRacer;
    
    @BeforeEach
    void setUp() {
        testRacer = new Racer();
        testRacer.setId(1L);
        testRacer.setUsername("testuser");
        testRacer.setEmail("test@example.com");
        
        registeredUser = UserPrincipal.forUser(1L, "test@example.com", RacerRole.RACER);
        
        // Set configuration values
        ReflectionTestUtils.setField(matchmakingService, "minPlayers", 2);
        ReflectionTestUtils.setField(matchmakingService, "maxPlayers", 4);
    }
    
    @Test
    void joinQueue_NewUser_Success() {
        // Arrange
        when(racerRepository.findById(any())).thenReturn(Optional.of(testRacer));
        when(queueRepository.existsByRacer(any())).thenReturn(false);
        when(queueRepository.save(any(MatchmakingQueue.class))).thenReturn(new MatchmakingQueue());
        when(queueRepository.findAllOrderByJoinedAtWithLock()).thenReturn(new ArrayList<>());
        when(queueRepository.findByRacer(any())).thenReturn(Optional.of(new MatchmakingQueue()));
        
        // Act
        MatchmakingStatusResponse response = matchmakingService.joinQueue(registeredUser);
        
        // Assert
        assertNotNull(response);
        assertTrue(response.getInQueue());
        verify(queueRepository).save(any(MatchmakingQueue.class));
    }
    
    @Test
    void joinQueue_AlreadyInQueue_ReturnsStatus() {
        // Arrange
        MatchmakingQueue existingEntry = new MatchmakingQueue();
        existingEntry.setId(1L);
        existingEntry.setRacer(testRacer);
        
        when(racerRepository.findById(any())).thenReturn(Optional.of(testRacer));
        when(queueRepository.existsByRacer(any())).thenReturn(true);
        when(queueRepository.findByRacer(any())).thenReturn(Optional.of(existingEntry));
        when(queueRepository.findAllOrderByJoinedAtWithLock()).thenReturn(Arrays.asList(existingEntry));
        
        // Act
        MatchmakingStatusResponse response = matchmakingService.joinQueue(registeredUser);
        
        // Assert
        assertNotNull(response);
        assertTrue(response.getInQueue());
        verify(queueRepository, never()).save(any(MatchmakingQueue.class));
    }
    
    @Test
    void leaveQueue_Success() {
        // Arrange
        when(racerRepository.findById(any())).thenReturn(Optional.of(testRacer));
        
        // Act
        matchmakingService.leaveQueue(registeredUser);
        
        // Assert
        verify(queueRepository).deleteByRacer(testRacer);
    }
    
    @Test
    void getStatus_InQueue_ReturnsPosition() {
        // Arrange
        MatchmakingQueue entry1 = new MatchmakingQueue();
        entry1.setId(1L);
        entry1.setRacer(testRacer);
        
        MatchmakingQueue entry2 = new MatchmakingQueue();
        entry2.setId(2L);
        
        when(racerRepository.findById(any())).thenReturn(Optional.of(testRacer));
        when(queueRepository.findByRacer(any())).thenReturn(Optional.of(entry1));
        when(queueRepository.findAllOrderByJoinedAtWithLock()).thenReturn(Arrays.asList(entry1, entry2));
        
        // Act
        MatchmakingStatusResponse response = matchmakingService.getStatus(registeredUser);
        
        // Assert
        assertNotNull(response);
        assertTrue(response.getInQueue());
        assertEquals(1L, response.getQueuePosition());
        assertEquals(2L, response.getTotalInQueue());
    }
    
    @Test
    void getStatus_NotInQueue_ReturnsNotInQueue() {
        // Arrange
        when(racerRepository.findById(any())).thenReturn(Optional.of(testRacer));
        when(queueRepository.findByRacer(any())).thenReturn(Optional.empty());
        
        // Act
        MatchmakingStatusResponse response = matchmakingService.getStatus(registeredUser);
        
        // Assert
        assertNotNull(response);
        assertFalse(response.getInQueue());
    }
    
    @Test
    void tryMatch_NotEnoughPlayers_DoesNotCreateRoom() {
        // Arrange
        MatchmakingQueue entry1 = new MatchmakingQueue();
        entry1.setRacer(testRacer);
        
        when(queueRepository.findAllOrderByJoinedAtWithLock()).thenReturn(Arrays.asList(entry1));
        
        // Act
        matchmakingService.tryMatch();
        
        // Assert
        verify(roomRepository, never()).save(any());
    }
    
    @Test
    void tryMatch_EnoughPlayers_CreatesRoom() {
        // Arrange
        List<MatchmakingQueue> entries = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            MatchmakingQueue entry = new MatchmakingQueue();
            Racer racer = new Racer();
            racer.setId((long) i);
            entry.setRacer(racer);
            entries.add(entry);
        }
        
        when(queueRepository.findAllOrderByJoinedAtWithLock()).thenReturn(entries);
        when(roomCodeGenerator.generate()).thenReturn("ABC123");
        when(roomRepository.existsByRoomCode(anyString())).thenReturn(false);
        when(roomRepository.save(any(Room.class))).thenReturn(new Room());
        when(participantRepository.save(any(RoomParticipant.class))).thenReturn(new RoomParticipant());
        
        // Act
        matchmakingService.tryMatch();
        
        // Assert
        verify(roomRepository).save(any(Room.class));
        verify(participantRepository, times(3)).save(any(RoomParticipant.class));
        verify(queueRepository).deleteAll(anyList());
    }
}
