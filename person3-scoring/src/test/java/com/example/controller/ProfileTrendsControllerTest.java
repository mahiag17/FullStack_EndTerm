package com.example.controller;

import com.example.model.RaceResult;
import com.example.repository.RaceResultRepository;
import com.example.repository.AntiCheatFlagRepository;
import com.example.scoring.AntiCheatEngine;
import com.example.scoring.InputReconstructor;
import com.example.service.RaceResultService;
import com.example.service.AdminReviewService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:profile_test;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.security.user.name=test-admin",
    "spring.security.user.password=test-only-password",
    "spring.security.user.roles=ADMIN"
})
@AutoConfigureMockMvc
class ProfileTrendsControllerTest {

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
    private long nextRaceId;

    @BeforeEach
    void setup() {

        flags.deleteAll();
        results.deleteAll();

        now = Instant.now().minusSeconds(10);
        nextRaceId = 5000L;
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
        int secondsAgo,
        int elapsedMillis,
        boolean suspicious,
        boolean mistake
    ) {

        Instant finish =
            now.minusSeconds(secondsAgo);

        Instant start =
            finish.minusMillis(elapsedMillis);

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
            finish
        );

        assertTrue(decision.accepted());
        assertTrue(decision.score().completed());

        return persistence.saveFinalResult(
            nextRaceId++,
            racerId,
            mode,
            engine,
            finish
        );
    }

    private RaceResult clean(
        long racerId,
        int secondsAgo,
        int elapsedMillis
    ) {

        return createResult(
            racerId,
            "EASY",
            secondsAgo,
            elapsedMillis,
            false,
            false
        );
    }

    @Test
    void returnsEmptyProfile()
            throws Exception {

        mvc.perform(
            get("/api/profile/1/trends")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.racerId").value(1))
        .andExpect(jsonPath("$.limit").value(10))
        .andExpect(jsonPath("$.summary.raceCount").value(0))
        .andExpect(jsonPath("$.summary.averageWpm").value(0.0))
        .andExpect(jsonPath("$.races.length()").value(0));
    }

    @Test
    void isolatesResultsByRacer()
            throws Exception {

        clean(1L, 100, 1000);
        clean(2L, 90, 500);
        clean(1L, 80, 2000);

        mvc.perform(
            get("/api/profile/1/trends")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary.raceCount").value(2))
        .andExpect(jsonPath("$.races.length()").value(2))
        .andExpect(jsonPath("$.races[0].wpm").value(24.0))
        .andExpect(jsonPath("$.races[1].wpm").value(12.0));
    }

    @Test
    void returnsChronologicalRaceHistory()
            throws Exception {

        var latest = clean(1L, 10, 500);
        var earliest = clean(1L, 100, 2000);
        var middle = clean(1L, 50, 1000);

        mvc.perform(
            get("/api/profile/1/trends")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.races[0].resultId")
            .value(earliest.getId().intValue()))
        .andExpect(jsonPath("$.races[1].resultId")
            .value(middle.getId().intValue()))
        .andExpect(jsonPath("$.races[2].resultId")
            .value(latest.getId().intValue()));
    }

    @Test
    void limitsHistoryToMostRecentRaces()
            throws Exception {

        clean(1L, 100, 2000);

        var middle = clean(1L, 50, 1000);
        var latest = clean(1L, 10, 500);

        mvc.perform(
            get("/api/profile/1/trends")
                .param("limit", "2")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary.raceCount").value(2))
        .andExpect(jsonPath("$.races[0].resultId")
            .value(middle.getId().intValue()))
        .andExpect(jsonPath("$.races[1].resultId")
            .value(latest.getId().intValue()));
    }

    @Test
    void calculatesWpmStatistics()
            throws Exception {

        clean(1L, 100, 2000);
        clean(1L, 50, 1000);
        clean(1L, 10, 500);

        mvc.perform(
            get("/api/profile/1/trends")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary.averageWpm").value(28.0))
        .andExpect(jsonPath("$.summary.bestWpm").value(48.0))
        .andExpect(jsonPath("$.summary.firstWpm").value(12.0))
        .andExpect(jsonPath("$.summary.latestWpm").value(48.0));
    }

    @Test
    void calculatesAccuracyStatistics() {

        createResult(
            1L,
            "EASY",
            100,
            1000,
            false,
            true
        );

        clean(1L, 50, 1000);

        var stored = results.findAll();

        assertEquals(2, stored.size());

        var expected = stored.stream()
            .mapToDouble(RaceResult::getAccuracy)
            .average()
            .orElseThrow();

        assertEquals(
            83.3333333333,
            expected,
            0.0001
        );

        var response = mvcResult();

        assertEquals(
            expected,
            response.summary().averageAccuracy(),
            0.0001
        );

        assertEquals(
            100.0,
            response.summary().bestAccuracy(),
            0.0001
        );
    }

    @Autowired
    private com.example.service.ProfileTrendsService trends;

    private com.example.dto.ProfileTrendsDto.Response
        mvcResult() {

        return trends.getTrends(
            1L,
            "ALL",
            10
        );
    }

    @Test
    void calculatesPerformanceImprovement()
            throws Exception {

        clean(1L, 100, 2000);
        clean(1L, 50, 1000);

        mvc.perform(
            get("/api/profile/1/trends")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary.wpmChange").value(12.0))
        .andExpect(jsonPath("$.summary.wpmChangePercent")
            .value(100.0))
        .andExpect(jsonPath("$.summary.accuracyChange")
            .value(0.0));
    }

    @Test
    void filtersByPassageMode()
            throws Exception {

        clean(1L, 100, 1000);

        createResult(
            1L,
            "HARD",
            50,
            500,
            false,
            false
        );

        mvc.perform(
            get("/api/profile/1/trends")
                .param("mode", "hard")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mode").value("HARD"))
        .andExpect(jsonPath("$.summary.raceCount").value(1))
        .andExpect(jsonPath("$.races[0].passageMode")
            .value("HARD"));
    }

    @Test
    void includesApprovedButExcludesPendingAndRejected()
            throws Exception {

        clean(1L, 100, 1000);

        createResult(
            1L,
            "EASY",
            90,
            500,
            true,
            false
        );

        var rejected = createResult(
            1L,
            "EASY",
            80,
            500,
            true,
            false
        );

        reviews.reject(
            rejected.getId(),
            "test-admin"
        );

        var approved = createResult(
            1L,
            "EASY",
            70,
            1000,
            true,
            false
        );

        reviews.approve(
            approved.getId(),
            "test-admin"
        );

        mvc.perform(
            get("/api/profile/1/trends")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary.raceCount").value(2))
        .andExpect(jsonPath("$.races[1].resultId")
            .value(approved.getId().intValue()));
    }

    @Test
    void excludesTimedOutRaces()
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
            nextRaceId++,
            1L,
            "EASY",
            engine,
            now
        );

        mvc.perform(
            get("/api/profile/1/trends")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary.raceCount").value(0));
    }

    @Test
    void rejectsInvalidParameters()
            throws Exception {

        mvc.perform(
            get("/api/profile/0/trends")
        )
        .andExpect(status().isBadRequest());

        mvc.perform(
            get("/api/profile/-1/trends")
        )
        .andExpect(status().isBadRequest());

        mvc.perform(
            get("/api/profile/1/trends")
                .param("limit", "0")
        )
        .andExpect(status().isBadRequest());

        mvc.perform(
            get("/api/profile/1/trends")
                .param("limit", "101")
        )
        .andExpect(status().isBadRequest());

        mvc.perform(
            get("/api/profile/1/trends")
                .param("mode", "invalid mode!")
        )
        .andExpect(status().isBadRequest());
    }

    @Test
    void supportsDecliningPerformance()
            throws Exception {

        clean(1L, 100, 1000);
        clean(1L, 50, 2000);

        mvc.perform(
            get("/api/profile/1/trends")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary.wpmChange")
            .value(-12.0))
        .andExpect(jsonPath("$.summary.wpmChangePercent")
            .value(-50.0));
    }
}