# TypeRace — Team Contract & Merge-Safe Architecture

This repository is structured so **Person 1, Person 2, Person 3, and Person 4** can work in parallel on separate GitHub branches and merge into `main` with **zero merge conflicts**.

---

## 1. Package Ownership (Do Not Edit Other People's Packages)

| Owner | Package / Directory | Responsibility |
|-------|---------------------|----------------|
| **Shared (`main` base)** | `com.typerace.domain`, `com.typerace.repository`, `com.typerace.dto.ws`, `com.typerace.spi`, `pom.xml`, `application.yml` | Entities, JPA repos, STOMP DTOs, and SPI interfaces |
| **Person 1 (Real-time Engine)** | `com.typerace.realtime.*` | WebSocket/STOMP config, handshake/channel auth, `/app/races/{id}/input`, `TaskScheduler` countdown/timeout, live standings, disconnect/DNF grace period |
| **Person 2 (Rooms, Matchmaking & Auth)** | `com.typerace.rooms.*`, `com.typerace.auth.*` | `POST /api/rooms`, `POST /api/rooms/{code}/join`, matchmaking queue, REST security, `WsTokenAuthenticator` impl, Bean Validation + `@RestControllerAdvice` |
| **Person 3 (Scoring, Anti-cheat & Leaderboards)** | `com.typerace.scoring.*`, `com.typerace.leaderboard.*` | `ScoringEngine` `@Service` impl, anti-cheat flagging, admin flag review endpoints, `GET /api/leaderboards`, profile trends |
| **Person 4 (Frontend + Passages + Demo/QA)** | `com.typerace.passage.*`, `frontend/` (or `src/main/resources/static/`) | Passage CRUD + seed data, UI (lobby, race, results, leaderboard, admin), STOMP client batching, "send invalid burst" demo tool |

---

## 2. How Person 2 & Person 3 Plug Into Person 1 (Zero-Conflict SPIs)

### Person 2 → Person 1
1. **Triggering a race**: Inject `com.typerace.spi.RaceLifecycleService`:
   - `raceLifecycleService.registerParticipant(raceId, new RacerPrincipal(racer.getId(), racer.getDisplayName(), racer.getRole()))`
   - `raceLifecycleService.startCountdown(raceId)`
2. **WebSocket Auth**: Implement `com.typerace.spi.WsTokenAuthenticator` as a `@Service`.
   - Person 1's `DefaultWsTokenAuthenticator` is annotated with `@ConditionalOnMissingBean(WsTokenAuthenticator.class)`, so Spring automatically switches to Person 2's implementation as soon as it is merged—no edits to `com.typerace.realtime` required.

### Person 3 → Person 1
1. **Scoring & Anti-Cheat**: Implement `com.typerace.spi.ScoringEngine` as a `@Service`.
   - Person 1's `DefaultScoringEngine` is annotated with `@ConditionalOnMissingBean(ScoringEngine.class)`, so Spring automatically switches to Person 3's implementation on merge—no edits to `com.typerace.realtime` required.

---

## 3. STOMP / WebSocket Contract (Person 4 Frontend)

- **Endpoint**: `/ws` (SockJS and raw WebSocket supported)
- **Auth Headers (HTTP handshake or STOMP `CONNECT`)**:
  - `Authorization: Bearer <token>` (or dev/guest headers `X-Racer-Id`, `X-Display-Name`, `X-Role`: `RACER | GUEST | ADMIN`)
- **Client → Server**:
  - `/app/races/{raceId}/input` — Payload: `InputBatchMessage` `{ "seq": 0, "events": [{ "t": 120, "type": "INSERT"|"DELETE", "ch": "a", "index": 0 }], "clientTs": 1733220000000 }`
  - `/app/races/{raceId}/sync` — Request current `RaceStateMessage` + `StandingsMessage` on reconnect/late-join
- **Server → Client**:
  - `/topic/races/{raceId}/state` — `RaceStateMessage` (`passage` is `null` during `WAITING`/`COUNTDOWN`, revealed only when `state == RUNNING`)
  - `/topic/races/{raceId}/standings` — `StandingsMessage` (live `progressPercent`, `liveWpm`, `accuracy`, `connected`, `finished`, `dnf`, `finishPosition`)
  - `/user/queue/errors` — `WsErrorMessage` (`VALIDATION_ERROR`, `BATCH_TOO_LARGE`, `RATE_LIMIT_EXCEEDED`, `INVALID_SEQUENCE`, `RACE_NOT_RUNNING`, etc.)

---

## 4. GitHub Branching Workflow

1. Push this base (`main`) to GitHub first so everyone starts from the same shared contract.
2. Each person creates their own branch from `main`:
   - `feat/p1-realtime-engine`
   - `feat/p2-rooms-matchmaking-auth`
   - `feat/p3-scoring-anticheat-leaderboard`
   - `feat/p4-frontend-passages`
3. Never modify files outside your assigned package without agreeing in a PR.
