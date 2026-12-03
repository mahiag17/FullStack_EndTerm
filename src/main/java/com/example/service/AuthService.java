package com.example.service;

import com.example.dto.*;
import com.example.model.Racer;
import com.example.model.RacerRole;
import com.example.repository.RacerRepository;
import com.example.security.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Service for authentication operations.
 */
@Service
public class AuthService {
    
    @Autowired
    private RacerRepository racerRepository;
    
    @Autowired
    private PasswordEncoder passwordEncoder;
    
    @Autowired
    private JwtUtil jwtUtil;
    
    /**
     * Register a new user.
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        // Check for duplicate username
        if (racerRepository.existsByUsername(request.getUsername())) {
            throw new IllegalArgumentException("Username already exists");
        }
        
        // Check for duplicate email
        if (racerRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email already exists");
        }
        
        // Create new racer
        Racer racer = new Racer();
        racer.setUsername(request.getUsername());
        racer.setEmail(request.getEmail());
        racer.setPassword(passwordEncoder.encode(request.getPassword()));
        racer.setRole(RacerRole.RACER);
        racer.setEnabled(true);
        
        racer = racerRepository.save(racer);
        
        // Generate JWT
        String token = jwtUtil.generateToken(racer.getId(), racer.getEmail(), racer.getRole());
        
        // Create user info (safe to expose)
        UserInfo userInfo = new UserInfo(
                racer.getId(),
                racer.getUsername(),
                racer.getEmail(),
                racer.getRole(),
                false
        );
        
        return new AuthResponse(token, userInfo);
    }
    
    /**
     * Login user.
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        // Find user by email
        Racer racer = racerRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));
        
        // Verify password
        if (!passwordEncoder.matches(request.getPassword(), racer.getPassword())) {
            throw new IllegalArgumentException("Invalid credentials");
        }
        
        // Check if account is enabled
        if (!racer.getEnabled()) {
            throw new IllegalArgumentException("Account is disabled");
        }
        
        // Generate JWT
        String token = jwtUtil.generateToken(racer.getId(), racer.getEmail(), racer.getRole());
        
        // Create user info (safe to expose)
        UserInfo userInfo = new UserInfo(
                racer.getId(),
                racer.getUsername(),
                racer.getEmail(),
                racer.getRole(),
                false
        );
        
        return new AuthResponse(token, userInfo);
    }
    
    /**
     * Guest login.
     */
    public AuthResponse guestLogin(GuestLoginRequest request) {
        // Generate unique guest ID
        String guestId = "guest_" + UUID.randomUUID().toString().substring(0, 8);
        
        // Generate short-lived JWT for guest
        String token = jwtUtil.generateGuestToken(guestId, request.getDisplayName());
        
        // Create guest user info
        UserInfo userInfo = new UserInfo();
        userInfo.setId(null);
        userInfo.setUsername(request.getDisplayName());
        userInfo.setEmail(null);
        userInfo.setRole(RacerRole.GUEST);
        userInfo.setIsGuest(true);
        
        return new AuthResponse(token, userInfo);
    }
}
