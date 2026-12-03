package com.typerace.profile;

import com.typerace.common.dto.ProfileTrendsDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProfileController {

    private final ProfileService service;

    public ProfileController(ProfileService service) {
        this.service = service;
    }

    @GetMapping("/api/profile/{racerId}/trends")
    public ProfileTrendsDto trends(@PathVariable Long racerId) {
        return service.trends(racerId);
    }
}
