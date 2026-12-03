package com.example.service;

import com.example.dto.AuthResponse;
import com.example.dto.GuestLoginRequest;
import com.example.dto.LoginRequest;
import com.example.dto.RegisterRequest;
import com.example.model.Racer;
import com.example.model.RacerRole;
import com.example.repository.RacerRepository;
import com.example.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    
    @Mock
    private RacerRepository racerRepository;
    
    @Mock
    private PasswordEncoder passwordEncoder;
    
    @Mock
    private JwtUtil jwtUtil;
    
    @InjectMocks
    private AuthService authService;
    
    private RegisterRequest registerRequest;
    private LoginRequest loginRequest;
    private Racer testRacer;
    
    @BeforeEach
    void setUp() {
        registerRequest = new RegisterRequest();
        registerRequest.setUsername("testuser");
        registerRequest.setEmail("test@example.com");
        registerRequest.setPassword("password123");
        
        loginRequest = new LoginRequest();
        loginRequest.setEmail("test@example.com");
        loginRequest.setPassword("password123");
        
        testRacer = new Racer();
        testRacer.setId(1L);
        testRacer.setUsername("testuser");
        testRacer.setEmail("test@example.com");
        testRacer.setPassword("encodedPassword");
        testRacer.setRole(RacerRole.RACER);
        testRacer.setEnabled(true);
    }
    
    @Test
    void register_Success() {
        // Arrange
        when(racerRepository.existsByUsername(anyString())).thenReturn(false);
        when(racerRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encodedPassword");
        when(racerRepository.save(any(Racer.class))).thenReturn(testRacer);
        when(jwtUtil.generateToken(any(), anyString(), any())).thenReturn("test-token");
        
        // Act
        AuthResponse response = authService.register(registerRequest);
        
        // Assert
        assertNotNull(response);
        assertEquals("test-token", response.getToken());
        assertNotNull(response.getUser());
        assertEquals("testuser", response.getUser().getUsername());
        assertEquals("test@example.com", response.getUser().getEmail());
        
        verify(racerRepository).save(any(Racer.class));
    }
    
    @Test
    void register_DuplicateUsername_ThrowsException() {
        // Arrange
        when(racerRepository.existsByUsername(anyString())).thenReturn(true);
        
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> authService.register(registerRequest));
        verify(racerRepository, never()).save(any());
    }
    
    @Test
    void register_DuplicateEmail_ThrowsException() {
        // Arrange
        when(racerRepository.existsByUsername(anyString())).thenReturn(false);
        when(racerRepository.existsByEmail(anyString())).thenReturn(true);
        
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> authService.register(registerRequest));
        verify(racerRepository, never()).save(any());
    }
    
    @Test
    void login_Success() {
        // Arrange
        when(racerRepository.findByEmail(anyString())).thenReturn(Optional.of(testRacer));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);
        when(jwtUtil.generateToken(any(), anyString(), any())).thenReturn("test-token");
        
        // Act
        AuthResponse response = authService.login(loginRequest);
        
        // Assert
        assertNotNull(response);
        assertEquals("test-token", response.getToken());
        assertNotNull(response.getUser());
        assertEquals("testuser", response.getUser().getUsername());
    }
    
    @Test
    void login_InvalidEmail_ThrowsException() {
        // Arrange
        when(racerRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> authService.login(loginRequest));
    }
    
    @Test
    void login_InvalidPassword_ThrowsException() {
        // Arrange
        when(racerRepository.findByEmail(anyString())).thenReturn(Optional.of(testRacer));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);
        
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> authService.login(loginRequest));
    }
    
    @Test
    void login_DisabledAccount_ThrowsException() {
        // Arrange
        testRacer.setEnabled(false);
        when(racerRepository.findByEmail(anyString())).thenReturn(Optional.of(testRacer));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);
        
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> authService.login(loginRequest));
    }
    
    @Test
    void guestLogin_Success() {
        // Arrange
        GuestLoginRequest guestRequest = new GuestLoginRequest("GuestPlayer");
        when(jwtUtil.generateGuestToken(anyString(), anyString())).thenReturn("guest-token");
        
        // Act
        AuthResponse response = authService.guestLogin(guestRequest);
        
        // Assert
        assertNotNull(response);
        assertEquals("guest-token", response.getToken());
        assertNotNull(response.getUser());
        assertEquals("GuestPlayer", response.getUser().getUsername());
        assertEquals(RacerRole.GUEST, response.getUser().getRole());
        assertTrue(response.getUser().getIsGuest());
    }
}
