package com.example.security;

import com.example.model.RacerRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * Utility class for JWT operations.
 */
@Component
public class JwtUtil {
    
    @Value("${jwt.secret}")
    private String secret;
    
    @Value("${jwt.expiration}")
    private Long expiration;
    
    @Value("${jwt.guest.expiration}")
    private Long guestExpiration;
    
    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }
    
    /**
     * Generate JWT token for registered user.
     */
    public String generateToken(Long userId, String email, RacerRole role) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("email", email);
        claims.put("role", role.name());
        claims.put("isGuest", false);
        
        return createToken(claims, email, expiration);
    }
    
    /**
     * Generate JWT token for guest user.
     */
    public String generateGuestToken(String guestId, String displayName) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("guestId", guestId);
        claims.put("displayName", displayName);
        claims.put("role", RacerRole.GUEST.name());
        claims.put("isGuest", true);
        
        return createToken(claims, guestId, guestExpiration);
    }
    
    private String createToken(Map<String, Object> claims, String subject, Long expirationTime) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expirationTime);
        
        return Jwts.builder()
                .claims(claims)
                .subject(subject)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSigningKey())
                .compact();
    }
    
    /**
     * Extract all claims from token.
     */
    public Claims extractClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
    
    /**
     * Extract subject (email or guestId) from token.
     */
    public String extractSubject(String token) {
        return extractClaims(token).getSubject();
    }
    
    /**
     * Extract user ID from token (for registered users).
     */
    public Long extractUserId(String token) {
        Object userIdObj = extractClaims(token).get("userId");
        if (userIdObj instanceof Integer) {
            return ((Integer) userIdObj).longValue();
        }
        return (Long) userIdObj;
    }
    
    /**
     * Extract guest ID from token (for guests).
     */
    public String extractGuestId(String token) {
        return (String) extractClaims(token).get("guestId");
    }
    
    /**
     * Check if token is for a guest user.
     */
    public Boolean isGuest(String token) {
        Object isGuestObj = extractClaims(token).get("isGuest");
        return isGuestObj != null && (Boolean) isGuestObj;
    }
    
    /**
     * Extract role from token.
     */
    public RacerRole extractRole(String token) {
        String role = (String) extractClaims(token).get("role");
        return RacerRole.valueOf(role);
    }
    
    /**
     * Check if token is expired.
     */
    public Boolean isTokenExpired(String token) {
        return extractClaims(token).getExpiration().before(new Date());
    }
    
    /**
     * Validate token.
     */
    public Boolean validateToken(String token) {
        try {
            return !isTokenExpired(token);
        } catch (Exception e) {
            return false;
        }
    }
}
