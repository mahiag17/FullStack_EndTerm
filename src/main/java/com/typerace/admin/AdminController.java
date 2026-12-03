package com.typerace.admin;

import com.typerace.common.dto.FlagDto;
import com.typerace.common.dto.ReviewRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** /api/admin/** is restricted to ADMIN by AuthFilter. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService service;

    public AdminController(AdminService service) {
        this.service = service;
    }

    @GetMapping("/flags")
    public List<FlagDto> flags() {
        return service.pendingFlags();
    }

    @PostMapping("/flags/{resultId}/review")
    public FlagDto review(@PathVariable Long resultId, @Valid @RequestBody ReviewRequest body) {
        return service.review(resultId, body.action());
    }
}
