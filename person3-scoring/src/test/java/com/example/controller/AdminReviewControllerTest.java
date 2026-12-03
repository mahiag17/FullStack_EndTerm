package com.example.controller;

import com.example.model.RaceResult;
import com.example.repository.RaceResultRepository;
import com.example.repository.AntiCheatFlagRepository;
import com.example.scoring.AntiCheatEngine;
import com.example.scoring.InputReconstructor;
import com.example.service.RaceResultService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:admin_review_test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.security.user.name=test-admin",
    "spring.security.user.password=test-only-password",
    "spring.security.user.roles=ADMIN"
})
@AutoConfigureMockMvc
class AdminReviewControllerTest {

    private static final Instant START =
        Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RaceResultService persistence;

    @Autowired
    private RaceResultRepository results;

    @Autowired
    private AntiCheatFlagRepository flags;

    private Long flaggedId;
    private Long cleanId;

    private AntiCheatEngine.TimedOperation insert(
        String value,
        long millis
    ) {
        return new AntiCheatEngine.TimedOperation(
            new InputReconstructor.Operation(
                InputReconstructor.OperationType.INSERT,
                value
            ),
            millis
        );
    }

    private Long createResult(
        Long raceId,
        Long racerId,
        boolean suspicious
    ) {

        var engine = new AntiCheatEngine(
            "Hi",
            START,
            START.plusSeconds(60)
        );

        if (suspicious) {

            var invalid = engine.submit(
                1,
                List.of(insert("Hi", 100)),
                START.plusMillis(200)
            );

            assertFalse(invalid.accepted());
        }

        var completed = engine.submit(
            1,
            List.of(
                insert("H", 300),
                insert("i", 500)
            ),
            START.plusSeconds(1)
        );

        assertTrue(completed.accepted());
        assertTrue(completed.score().completed());

        return persistence.saveFinalResult(
            raceId,
            racerId,
            "EASY",
            engine,
            START.plusSeconds(2)
        ).getId();
    }

    @BeforeEach
    void setup() {

        flags.deleteAll();
        results.deleteAll();

        flaggedId = createResult(
            1001L, 1L, true
        );

        cleanId = createResult(
            1002L, 2L, false
        );
    }

    @Test
    void rejectsUnauthenticatedRequest()
            throws Exception {

        mvc.perform(get("/api/admin/flags"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsNormalRacer()
            throws Exception {

        mvc.perform(
            get("/api/admin/flags")
                .with(user("racer").roles("RACER"))
        )
        .andExpect(status().isForbidden());
    }

    @Test
    void listsOnlyPendingResults()
            throws Exception {

        mvc.perform(
            get("/api/admin/flags")
                .with(httpBasic(
                    "test-admin",
                    "test-only-password"
                ))
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.results[0].id")
            .value(flaggedId.intValue()))
        .andExpect(jsonPath(
            "$.results[0].reviewStatus"
        ).value("PENDING_REVIEW"))
        .andExpect(jsonPath(
            "$.results[0].flags[0].type"
        ).value("MULTI_CHARACTER_INSERT"));
    }

    @Test
    void approvesFlaggedResult()
            throws Exception {

        mvc.perform(
            post(
                "/api/admin/results/{id}/approve",
                flaggedId
            )
            .with(user("reviewer").roles("ADMIN"))
            .with(csrf())
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.reviewStatus")
            .value("APPROVED"))
        .andExpect(jsonPath("$.leaderboardEligible")
            .value(true))
        .andExpect(jsonPath("$.reviewedBy")
            .value("reviewer"));

        var stored = results.findById(
            flaggedId
        ).orElseThrow();

        assertEquals(
            RaceResult.ReviewStatus.APPROVED,
            stored.getReviewStatus()
        );

        assertNotNull(stored.getReviewedAt());
        assertEquals("reviewer", stored.getReviewedBy());
        assertTrue(stored.isLeaderboardEligible());

        assertEquals(
            1,
            flags.findByRaceResult_Id(flaggedId).size()
        );
    }

    @Test
    void rejectsFlaggedResult()
            throws Exception {

        mvc.perform(
            post(
                "/api/admin/results/{id}/reject",
                flaggedId
            )
            .with(user("reviewer").roles("ADMIN"))
            .with(csrf())
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.reviewStatus")
            .value("REJECTED"))
        .andExpect(jsonPath("$.leaderboardEligible")
            .value(false));

        var stored = results.findById(
            flaggedId
        ).orElseThrow();

        assertEquals(
            RaceResult.ReviewStatus.REJECTED,
            stored.getReviewStatus()
        );

        assertFalse(stored.isLeaderboardEligible());
    }

    @Test
    void preventsConflictingReviewDecisions()
            throws Exception {

        mvc.perform(
            post(
                "/api/admin/results/{id}/approve",
                flaggedId
            )
            .with(user("admin-one").roles("ADMIN"))
            .with(csrf())
        )
        .andExpect(status().isOk());

        mvc.perform(
            post(
                "/api/admin/results/{id}/reject",
                flaggedId
            )
            .with(user("admin-two").roles("ADMIN"))
            .with(csrf())
        )
        .andExpect(status().isConflict());

        var stored = results.findById(
            flaggedId
        ).orElseThrow();

        assertEquals(
            RaceResult.ReviewStatus.APPROVED,
            stored.getReviewStatus()
        );

        assertEquals(
            "admin-one",
            stored.getReviewedBy()
        );
    }

    @Test
    void preventsReviewOfCleanResult()
            throws Exception {

        mvc.perform(
            post(
                "/api/admin/results/{id}/reject",
                cleanId
            )
            .with(user("reviewer").roles("ADMIN"))
            .with(csrf())
        )
        .andExpect(status().isConflict());

        var stored = results.findById(
            cleanId
        ).orElseThrow();

        assertEquals(
            RaceResult.ReviewStatus.CLEAN,
            stored.getReviewStatus()
        );
    }

    @Test
    void returnsNotFoundForUnknownResult()
            throws Exception {

        mvc.perform(
            get(
                "/api/admin/results/{id}",
                Long.MAX_VALUE
            )
            .with(user("reviewer").roles("ADMIN"))
        )
        .andExpect(status().isNotFound());
    }

    @Test
    void requiresCsrfForReview()
            throws Exception {

        mvc.perform(
            post(
                "/api/admin/results/{id}/approve",
                flaggedId
            )
            .with(user("reviewer").roles("ADMIN"))
        )
        .andExpect(status().isForbidden());

        var stored = results.findById(
            flaggedId
        ).orElseThrow();

        assertEquals(
            RaceResult.ReviewStatus.PENDING_REVIEW,
            stored.getReviewStatus()
        );
    }

    @Test
    void rejectsInvalidPagination()
            throws Exception {

        mvc.perform(
            get("/api/admin/flags")
                .param("size", "101")
                .with(user("reviewer").roles("ADMIN"))
        )
        .andExpect(status().isBadRequest());
    }

    @Test
    void preventsRacerFromApprovingResult()
            throws Exception {

        mvc.perform(
            post(
                "/api/admin/results/{id}/approve",
                flaggedId
            )
            .with(user("racer").roles("RACER"))
            .with(csrf())
        )
        .andExpect(status().isForbidden());

        assertEquals(
            RaceResult.ReviewStatus.PENDING_REVIEW,
            results.findById(flaggedId)
                .orElseThrow()
                .getReviewStatus()
        );
    }

    @Test
    void removesApprovedResultFromPendingQueue()
            throws Exception {

        mvc.perform(
            post(
                "/api/admin/results/{id}/approve",
                flaggedId
            )
            .with(user("reviewer").roles("ADMIN"))
            .with(csrf())
        )
        .andExpect(status().isOk());

        mvc.perform(
            get("/api/admin/flags")
                .with(user("reviewer").roles("ADMIN"))
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));
    }
}