package com.example.controller;

import com.example.dto.AdminReviewDto;
import com.example.service.AdminReviewService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminReviewController {

    private final AdminReviewService service;

    public AdminReviewController(
        AdminReviewService service
    ) {
        this.service = service;
    }

    @GetMapping("/flags")
    public AdminReviewDto.ResultPage listFlagged(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return service.listPending(page, size);
    }

    @GetMapping("/results/{id}")
    public AdminReviewDto.Result getResult(
        @PathVariable Long id
    ) {
        return service.getResult(id);
    }

    @PostMapping("/results/{id}/approve")
    public AdminReviewDto.Result approve(
        @PathVariable Long id,
        Principal principal
    ) {
        return service.approve(
            id,
            principal.getName()
        );
    }

    @PostMapping("/results/{id}/reject")
    public AdminReviewDto.Result reject(
        @PathVariable Long id,
        Principal principal
    ) {
        return service.reject(
            id,
            principal.getName()
        );
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(
        CsrfToken token
    ) {
        return Map.of(
            "headerName", token.getHeaderName(),
            "token", token.getToken()
        );
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(
        NoSuchElementException exception
    ) {
        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .body(Map.of(
                "error", exception.getMessage()
            ));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(
        IllegalStateException exception
    ) {
        return ResponseEntity
            .status(HttpStatus.CONFLICT)
            .body(Map.of(
                "error", exception.getMessage()
            ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(
        IllegalArgumentException exception
    ) {
        return ResponseEntity
            .badRequest()
            .body(Map.of(
                "error", exception.getMessage()
            ));
    }
}