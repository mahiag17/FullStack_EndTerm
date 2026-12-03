package com.example.dto;

import com.example.model.RoomVisibility;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for creating a room request.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateRoomRequest {
    
    @NotBlank(message = "Room name is required")
    @Size(min = 3, max = 100, message = "Room name must be between 3 and 100 characters")
    private String roomName;
    
    @NotNull(message = "Visibility is required")
    private RoomVisibility visibility;
    
    @Min(value = 2, message = "Room must allow at least 2 players")
    @Max(value = 8, message = "Room cannot exceed 8 players")
    private Integer maxPlayers = 8;
}
