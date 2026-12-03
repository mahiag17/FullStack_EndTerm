# TypeRace - Person 3 Module

## Scoring, Anti-cheat and Leaderboards

Standalone implementation of the Person 3 responsibilities
for PS03 Multiplayer Typing Arena.

## Implemented Features

- Server-side reconstruction of typed text.
- Sequential and bounded input batches.
- INSERT and DELETE operations.
- Server-timed WPM calculation.
- Historical insertion-based accuracy calculation.
- Unicode-aware input processing.
- Race completion and timeout finalization.
- Superhuman typing speed detection.
- Uniform interval detection.
- Pasted burst detection.
- Client timestamp validation.
- Batch rate limiting.
- Extreme completion speed detection.
- Server-observed insertion burst detection.
- Race result persistence using Spring Data JPA.
- Anti-cheat evidence persistence.
- Role-protected admin review endpoints.
- Approval and rejection of suspicious results.
- Daily, weekly and all-time leaderboards.
- Passage mode filtering and pagination.
- Best eligible result per racer.
- Profile WPM and accuracy trends.

## Technology Stack

- Java 17 compatibility
- Spring Boot 4.2.0
- Spring Data JPA
- Hibernate
- Spring Security
- H2
- PostgreSQL JDBC driver
- Maven
- JUnit 4 and JUnit Jupiter
- MockMvc

## Run Tests

From this directory:

    mvn clean test

Verified original development checkpoint:

    Tests: 92
    Failures: 0
    Errors: 0
    Skipped: 0

## Run Application

    mvn spring-boot:run

Default port: 8080.

The application creates a local H2 database automatically.
Local database files are excluded from version control.

## REST API

### Leaderboards

    GET /api/leaderboards
    GET /api/leaderboards?window=daily
    GET /api/leaderboards?window=weekly&mode=HARD
    GET /api/leaderboards?page=0&size=20

Daily and weekly windows are rolling 24-hour and seven-day windows.

### Profile Trends

    GET /api/profile/{racerId}/trends
    GET /api/profile/{racerId}/trends?limit=10&mode=ALL

### Admin Review

    GET /api/admin/flags
    GET /api/admin/results/{id}
    GET /api/admin/csrf
    POST /api/admin/results/{id}/approve
    POST /api/admin/results/{id}/reject

Admin endpoints require administrator authorization.
Review POST requests also require a CSRF token.

## Integration Entry Points

- InputReconstructor
- ScoringEngine
- AntiCheatEngine
- RaceResultService

The scoring engine is independent of Spring and WebSockets.

The race engine must supply authoritative race start,
deadline and batch receipt timestamps.

## Leaderboard Eligibility

Only completed results with CLEAN or APPROVED review
status appear on official leaderboards and profile trends.

## Integration Status and Known Limitations

This is the independently tested Person 3 implementation,
not the final merged application.

Pending team integration:

- Adapt to the shared ScoringPort interface.
- Align package names and Spring Boot versions.
- Integrate the shared authentication mechanism.
- Connect race and racer identifiers to shared entities.
- Integrate WebSocket input batches.
- Disconnect and DNF finalization.
- Multiplayer finishing positions.

Further hardening:

- Idempotent result persistence retries.
- Concurrent transaction testing.
- PostgreSQL verification.
- Anti-cheat threshold calibration.
- Production database migrations.

The current anti-cheat mechanisms flag suspicious evidence
for review rather than conclusively identifying cheating.