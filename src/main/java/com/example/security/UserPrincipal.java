package com.example.security;

import com.example.model.RacerRole;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;

/**
 * Custom UserDetails implementation for authenticated users.
 */
@Data
@AllArgsConstructor
public class UserPrincipal implements UserDetails {
    
    private Long userId;
    private String email;
    private String guestId;
    private String displayName;
    private RacerRole role;
    private Boolean isGuest;
    
    /**
     * Create UserPrincipal for registered user.
     */
    public static UserPrincipal forUser(Long userId, String email, RacerRole role) {
        return new UserPrincipal(userId, email, null, null, role, false);
    }
    
    /**
     * Create UserPrincipal for guest user.
     */
    public static UserPrincipal forGuest(String guestId, String displayName) {
        return new UserPrincipal(null, null, guestId, displayName, RacerRole.GUEST, true);
    }
    
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }
    
    @Override
    public String getPassword() {
        return null; // Not used for JWT
    }
    
    @Override
    public String getUsername() {
        if (isGuest) {
            return guestId;
        }
        return email;
    }
    
    @Override
    public boolean isAccountNonExpired() {
        return true;
    }
    
    @Override
    public boolean isAccountNonLocked() {
        return true;
    }
    
    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }
    
    @Override
    public boolean isEnabled() {
        return true;
    }
    
    /**
     * Get the participant identifier (used for room operations).
     */
    public String getParticipantId() {
        if (isGuest) {
            return "guest:" + guestId;
        }
        return "racer:" + userId;
    }
}
