package com.example.dto;

import com.example.model.RacerRole;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for user information (safe to expose).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserInfo {
    private Long id;
    private String username;
    private String email;
    private RacerRole role;
    private Boolean isGuest = false;
    
    public UserInfo(Long id, String username, String email, RacerRole role) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.role = role;
        this.isGuest = false;
    }
}
