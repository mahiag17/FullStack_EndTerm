package com.example.dto;

/**
 * DTO for authentication response.
 */
public class AuthResponse {
    private String token;
    private String type = "Bearer";
    private UserInfo user;
    
    public AuthResponse() {}
    
    public AuthResponse(String token, UserInfo user) {
        this.token = token;
        this.user = user;
        this.type = "Bearer";
    }
    
    public AuthResponse(String token, String type, UserInfo user) {
        this.token = token;
        this.type = type;
        this.user = user;
    }
    
    public String getToken() {
        return token;
    }
    
    public void setToken(String token) {
        this.token = token;
    }
    
    public String getType() {
        return type;
    }
    
    public void setType(String type) {
        this.type = type;
    }
    
    public UserInfo getUser() {
        return user;
    }
    
    public void setUser(UserInfo user) {
        this.user = user;
    }
}
