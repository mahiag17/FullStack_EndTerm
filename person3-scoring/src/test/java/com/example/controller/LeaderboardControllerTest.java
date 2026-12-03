package com.example.controller;

import com.example.model.RaceResult;
import com.example.repository.RaceResultRepository;
import com.example.repository.AntiCheatFlagRepository;
import com.example.scoring.AntiCheatEngine;
import com.example.scoring.InputReconstructor;
import com.example.service.AdminReviewService;
import com.example.service.RaceResultService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:leaderboard_test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.security.user.name=test-admin",
    "spring.security.user.password=test-only-password",
    "spring.security.user.roles=ADMIN"
})
@AutoConfigureMockMvc
class LeaderboardControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RaceResultService persistence;

    @Autowired
    private AdminReviewService reviews;

    @Autowired
    private RaceResultRepository results;

    @Autowired
    private AntiCheatFlagRepository flags;

    private Instant now;
    private long raceId;

    @BeforeEach
    void setup() {

        flags.deleteAll();
        results.deleteAll();

        now = Instant.now()
            .truncatedTo(ChronoUnit.SECONDS);

        raceId = 1000L;
    }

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

    private AntiCheatEngine.TimedOperation delete(
        long millis
    ) {

        return new AntiCheatEngine.TimedOperation(
            new InputReconstructor.Operation(
                InputReconstructor.OperationType.DELETE,
                null
            ),
            millis
        );
    }

    private RaceResult createResult(
        long racerId,
        String mode,
        Instant finishedAt,
        int elapsedMillis,
        boolean suspicious,
        boolean mistake
    ) {

        Instant start = finishedAt.minusMillis(
            elapsedMillis
        );

        var engine = new AntiCheatEngine(
            "Hi",
            start,
            start.plusSeconds(120)
        );

        if (suspicious) {

            var rejected = engine.submit(
                1,
                List.of(insert("Hi", 10)),
                start.plusMillis(20)
            );

            assertFalse(rejected.accepted());
        }

        List<AntiCheatEngine.TimedOperation> operations;

        if (mistake) {

            operations = List.of(
                insert("H", 50),
                insert("x", 100),
                delete(150),
                insert("i", 200)
            );

        } else {

            operations = List.of(
                insert("H", 50),
                insert("i", 200)
            );
        }

        var decision = engine.submit(
            1,
            operations,
            finishedAt
        );

        assertTrue(decision.accepted());
        assertTrue(decision.score().completed());

        return persistence.saveFinalResult(
            raceId++,
            racerId,
            mode,
            engine,
            finishedAt
        );
    }

    private RaceResult clean(
        long racer,
        String mode,
        int elapsedMillis
    ) {

        return createResult(
            racer,
            mode,
            now.minusSeconds(60),
            elapsedMillis,
            false,
            false
        );
    }

    @Test
    void publicAccessReturnsEmptyLeaderboard()
            throws Exception {

        mvc.perform(get("/api/leaderboards"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(0))
            .andExpect(jsonPath("$.entries.length()").value(0))
            .andExpect(jsonPath("$.window").value("all-time"))
            .andExpect(jsonPath("$.mode").value("ALL"));
    }

    @Test
    void ranksByDescendingWpm()
            throws Exception {

        clean(1L, "EASY", 2000);
        clean(2L, "EASY", 500);
        clean(3L, "EASY", 1000);

        mvc.perform(get("/api/leaderboards"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.entries[0].racerId").value(2))
            .andExpect(jsonPath("$.entries[0].wpm").value(48.0))
            .andExpect(jsonPath("$.entries[1].racerId").value(3))
            .andExpect(jsonPath("$.entries[2].racerId").value(1));
    }

    @Test
    void returnsOnlyBestEligibleResultPerRacer()
            throws Exception {

        clean(1L, "EASY", 2000);
        var best = clean(1L, "HARD", 500);
        clean(2L, "EASY", 1000);

        mvc.perform(get("/api/leaderboards"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.entries.length()").value(2))
            .andExpect(jsonPath("$.entries[0].resultId")
                .value(best.getId().intValue()))
            .andExpect(jsonPath("$.entries[0].racerId").value(1))
            .andExpect(jsonPath("$.entries[1].racerId").value(2));
    }

    @Test
    void filtersDailyWindow()
            throws Exception {

        createResult(
            1L, "EASY",
            now.minus(2, ChronoUnit.HOURS),
            1000, false, false
        );

        createResult(
            2L, "EASY",
            now.minus(2, ChronoUnit.DAYS),
            500, false, false
        );

        mvc.perform(
            get("/api/leaderboards")
                .param("window", "daily")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.entries[0].racerId").value(1));
    }

    @Test
    void filtersWeeklyWindow()
            throws Exception {

        createResult(
            1L, "EASY",
            now.minus(3, ChronoUnit.DAYS),
            1000, false, false
        );

        createResult(
            2L, "EASY",
            now.minus(8, ChronoUnit.DAYS),
            500, false, false
        );

        mvc.perform(
            get("/api/leaderboards")
                .param("window", "weekly")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.entries[0].racerId").value(1));
    }

    @Test
    void includesHistoricalResultsInAllTime()
            throws Exception {

        createResult(
            1L, "EASY",
            now.minus(100, ChronoUnit.DAYS),
            1000, false, false
        );

        clean(2L, "EASY", 500);

        mvc.perform(
            get("/api/leaderboards")
                .param("window", "all-time")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void filtersModeBeforeSelectingBestResult()
            throws Exception {

        var easy = clean(1L, "EASY", 2000);

        clean(1L, "HARD", 500);
        clean(2L, "HARD", 1000);

        mvc.perform(
            get("/api/leaderboards")
                .param("mode", "easy")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mode").value("EASY"))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.entries[0].resultId")
            .value(easy.getId().intValue()));
    }

    @Test
    void excludesPendingAndRejectedResults()
            throws Exception {

        createResult(
            1L, "EASY",
            now.minusSeconds(60),
            500, true, false
        );

        var rejected = createResult(
            2L, "EASY",
            now.minusSeconds(60),
            500, true, false
        );

        reviews.reject(
            rejected.getId(),
            "test-admin"
        );

        clean(3L, "EASY", 2000);

        mvc.perform(get("/api/leaderboards"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.entries[0].racerId").value(3));
    }

    @Test
    void approvalMakesResultEligible()
            throws Exception {

        var pending = createResult(
            1L, "HARD",
            now.minusSeconds(60),
            500, true, false
        );

        mvc.perform(get("/api/leaderboards"))
            .andExpect(jsonPath("$.totalElements").value(0));

        reviews.approve(
            pending.getId(),
            "test-admin"
        );

        mvc.perform(get("/api/leaderboards"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.entries[0].racerId").value(1));
    }

    @Test
    void excludesTimedOutResults()
            throws Exception {

        Instant start = now.minusSeconds(180);

        var engine = new AntiCheatEngine(
            "Hi",
            start,
            start.plusSeconds(60)
        );

        engine.submit(
            1,
            List.of(insert("H", 100)),
            start.plusSeconds(1)
        );

        persistence.saveFinalResult(
            raceId++,
            1L,
            "EASY",
            engine,
            now
        );

        mvc.perform(get("/api/leaderboards"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void breaksWpmTiesUsingAccuracy()
            throws Exception {

        createResult(
            1L, "EASY",
            now.minusSeconds(60),
            1000, false, true
        );

        clean(2L, "EASY", 1000);

        mvc.perform(get("/api/leaderboards"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.entries[0].racerId").value(2))
            .andExpect(jsonPath("$.entries[0].accuracy").value(100.0))
            .andExpect(jsonPath("$.entries[1].racerId").value(1));
    }

    @Test
    void usesTimestampAndIdForDeterministicTies()
            throws Exception {

        clean(1L, "EASY", 1000);
        clean(2L, "EASY", 1000);

        createResult(
            3L, "EASY",
            now.minusSeconds(120),
            1000, false, false
        );

        mvc.perform(get("/api/leaderboards"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.entries[0].racerId").value(3))
            .andExpect(jsonPath("$.entries[1].racerId").value(1))
            .andExpect(jsonPath("$.entries[2].racerId").value(2));
    }

    @Test
    void maintainsGlobalRankAcrossPages()
            throws Exception {

        clean(1L, "EASY", 500);
        clean(2L, "EASY", 1000);
        clean(3L, "EASY", 1500);
        clean(4L, "EASY", 2000);

        mvc.perform(
            get("/api/leaderboards")
                .param("page", "1")
                .param("size", "2")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(4))
        .andExpect(jsonPath("$.totalPages").value(2))
        .andExpect(jsonPath("$.entries[0].rank").value(3))
        .andExpect(jsonPath("$.entries[0].racerId").value(3))
        .andExpect(jsonPath("$.entries[1].rank").value(4));
    }

    @Test
    void rejectsInvalidParameters()
            throws Exception {

        mvc.perform(
            get("/api/leaderboards")
                .param("window", "yearly")
        )
        .andExpect(status().isBadRequest());

        mvc.perform(
            get("/api/leaderboards")
                .param("size", "101")
        )
        .andExpect(status().isBadRequest());

        mvc.perform(
            get("/api/leaderboards")
                .param("page", "-1")
        )
        .andExpect(status().isBadRequest());

        mvc.perform(
            get("/api/leaderboards")
                .param("mode", "invalid mode!")
        )
        .andExpect(status().isBadRequest());
    }

    @Test
    void selectsBestResultWithinRequestedWindow()
            throws Exception {

        createResult(
            1L, "EASY",
            now.minus(3, ChronoUnit.DAYS),
            500, false, false
        );

        var recent = clean(1L, "EASY", 2000);

        mvc.perform(
            get("/api/leaderboards")
                .param("window", "daily")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.entries[0].resultId")
            .value(recent.getId().intValue()))
        .andExpect(jsonPath("$.entries[0].wpm").value(12.0));
    }
}