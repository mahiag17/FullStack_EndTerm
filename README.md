# Person 1: Real-time Engine

**Owner:** P1 (name: ___)  
**Package:** `com.typerace.realtime` (plus the shared `com.typerace.contract`)  
**Responsibility:** everything WebSocket/STOMP and the race lifecycle: countdown, passage reveal, input handling, live standings, disconnects, timeouts.

> Status: implemented and unit-tested in code, **not yet compiled or run on a build machine**. Run `mvn test` and the dev tester first (see [How to run and test](#how-to-run-and-test)).

---

## Work completed

### 1. Project skeleton
- Maven `pom.xml` (Java 17, Spring Boot 3.3.5: web, websocket, validation, test)
- `TypeRaceApplication` with `@ConfigurationPropertiesScan` (shared file, not edited by others)

### 2. Shared contract (`com.typerace.contract`)
DTOs and interfaces agreed by the whole team, so the four modules can be built independently.

| Type | Purpose |
|---|---|
| `RaceState` | WAITING, COUNTDOWN, RUNNING, FINISHED |
| `RacerStatus` | ACTIVE, DISCONNECTED, FINISHED, DNF, TIMED_OUT |
| `InputBatch`, `InputEvent`, `InputEventType` | Keystroke batches sent by clients (`INSERT` with `ch`, `DELETE` = one backspace) |
| `ProgressSnapshot` | Result of scoring a batch (typed length, correct chars, accuracy, live WPM, finished) |
| `StandingEntry`, `StandingsMessage` | Live standings broadcast |
| `RaceStateMessage` | State broadcast; passage text only when RUNNING or FINISHED |
| `ErrorMessage` | Per-user error delivery |
| `Participant`, `RaceSetup`, `Identity` | Data exchanged with P2 |

Ports (interfaces other people implement):

| Interface | Implemented by | What P1 uses it for |
|---|---|---|
| `RaceSetupPort` | P2 | Load participants and passage id when a race starts |
| `IdentityPort` | P2 | Identify the user on STOMP connect (racer, guest, admin) |
| `PassagePort` | P4 | Get passage text |
| `ScoringPort` | P3 | Score each batch, receive rejected batches, finalize results |
| `RaceControl` | **P1** | `startCountdown(raceId)` and `snapshot(raceId)`, called by P2 |

### 3. WebSocket / STOMP setup
- Endpoint `ws://host/ws`; client sends to `/app/**`; server broadcasts on `/topic/**`; per-user messages on `/user/queue/**`
- `StompAuthInterceptor`: on CONNECT reads `Authorization: Bearer <token>` and `guest-name`, asks `IdentityPort`, attaches a `RacerPrincipal` whose name is the racerId
- `raceTaskScheduler`: a `ThreadPoolTaskScheduler` for all timers

### 4. Race lifecycle (`RaceLifecycleService`)
- **Countdown:** `startCountdown(raceId)` loads the setup (P2) and passage (P4), picks a server start time, broadcasts `COUNTDOWN` with `startAtMs` and `serverNowMs` (no passage text yet)
- **Reveal:** at the start time, the state becomes `RUNNING` and the passage text is broadcast for the first time
- **Standings:** broadcast every 500 ms while running (position, progress %, WPM, accuracy, status)
- **Finish:** the race ends when all racers are done, or on the timeout; remaining racers become `TIMED_OUT`; `ScoringPort.finalizeRace` is called; final state and standings are broadcast; the session is cleaned up after 60 s
- **Snapshot:** `/app/races/{id}/snapshot` returns the current state on subscribe, for late joiners and reconnects

### 5. Input handling (`RaceInputController`)
`/app/races/{id}/input` accepts an `InputBatch` and enforces:

| Rule | Error code | Also reported to P3? |
|---|---|---|
| Race exists | `RACE_NOT_FOUND` | no |
| Race is RUNNING | `RACE_NOT_RUNNING` | no |
| Sender is a participant | `NOT_A_PARTICIPANT` | no |
| Racer not already done | `ALREADY_DONE` | no |
| Batch not empty | `EMPTY_BATCH` | no |
| Max 100 events per batch | `OVERSIZED_BATCH` | yes |
| `seq` strictly increasing | `OUT_OF_ORDER` | yes |
| Min 50 ms between batches | `RATE_LIMITED` | yes |

Accepted batches are forwarded to `ScoringPort.onBatch` with **server** receive time and **server** race start time. P1 never calculates WPM or accuracy itself.

### 6. Disconnect and reconnect (`PresenceListener`)
- Subscribing to a race topic counts as being present; closing the socket marks the racer `DISCONNECTED`
- A 15 s grace timer starts; if the racer does not return, they become `DNF`
- Re-subscribing (or sending a valid batch) restores `ACTIVE` and cancels the timer
- If every racer is finished or DNF, the race ends early

### 7. Error delivery
`@MessageExceptionHandler` sends an `ErrorMessage {code, message}` to only the offending user on `/user/queue/errors`.

### 8. Stubs so P1 runs alone (`realtime/stub`)
`StubRaceSetup`, `StubPassages`, `StubIdentity`, `StubScoring` are used automatically when the real P2/P3/P4 beans don't exist, and replaced automatically as soon as they do (resolved in `RealtimePorts`). A warning is logged for each stub in use.

### 9. Dev tools
- `DevRaceController` (profile `dev` only): `POST /dev/races/{id}/start?racers=alice,bob`
- `static/dev/p1-tester.html`: connect, start a race, type, see state/standings/errors, and a **Send invalid burst** button for the demo checklist

### 10. Configuration (`RealtimeProperties`)
| Property | Default |
|---|---|
| `typerace.realtime.countdown-seconds` | 5 |
| `typerace.realtime.max-race-seconds` | 300 |
| `typerace.realtime.standings-interval-ms` | 500 |
| `typerace.realtime.max-events-per-batch` | 100 |
| `typerace.realtime.min-batch-interval-ms` | 50 |
| `typerace.realtime.disconnect-grace-seconds` | 15 |

### 11. Tests (`RaceSessionTest`)
- Ranking (finished racers first), `allDone`, timeout handling
- Rejection of out-of-order, rate-limited and non-participant batches
- Disconnect then DNF, and no reconnect after DNF

---

## File inventory

```
src/main/java/com/typerace/
├── TypeRaceApplication.java
├── contract/        RaceState, RacerStatus, InputBatch, InputEvent, InputEventType, ProgressSnapshot,
│                    StandingEntry, StandingsMessage, RaceStateMessage, ErrorMessage, Participant,
│                    RaceSetup, Identity, RaceSetupPort, PassagePort, IdentityPort, ScoringPort, RaceControl
└── realtime/
    ├── WebSocketConfig, StompAuthInterceptor, RacerPrincipal
    ├── RaceLifecycleService, RaceSession, RaceInputController, PresenceListener
    ├── RealtimePorts, RealtimeProperties, RealtimeException, DevRaceController
    └── stub/        StubRaceSetup, StubPassages, StubIdentity, StubScoring
src/main/resources/static/dev/p1-tester.html
src/test/java/com/typerace/realtime/RaceSessionTest.java
```

---

## How other team members plug in

- **P2:** implement `RaceSetupPort` and `IdentityPort` as `@Service` beans. When a room is ready, inject `RaceControl` and call `startCountdown(raceId)`. If you add Spring Security, permit `/ws/**` and keep the principal name equal to the racerId.
- **P3:** implement `ScoringPort` as a `@Service`. Use the passage text and **server** times passed in; persist results in `finalizeRace`; use `onRejectedBatch` as anti-cheat evidence.
- **P4:** implement `PassagePort`. Build the UI against the protocol below.

No changes to P1 code are needed; real beans replace the stubs automatically.

## Client protocol (for P4)

- Connect `ws://host/ws` with STOMP headers `Authorization: Bearer <token>` (optional) and `guest-name` (optional)
- Subscribe: `/topic/races/{id}/state`, `/topic/races/{id}/standings`, `/user/queue/errors`, `/app/races/{id}/snapshot`
- Send: `/app/races/{id}/input` with `{ "seq": 0, "clientTs": 0, "events": [ {"t": 0, "type": "INSERT", "ch": "a"}, {"t": 0, "type": "DELETE"} ] }`
- `seq` starts at 0 and increases by 1 per batch; send every ~100-200 ms
- Passage text appears only in the `RUNNING` state message; use `startAtMs` and `serverNowMs` for the countdown

## How to run and test

```bash
mvn test
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```
Then open `http://localhost:8080/dev/p1-tester.html` in two tabs:
1. Tab 1 connect as `alice`, tab 2 connect as `bob`
2. Press **Dev: start race** once
3. After the countdown, type the passage in both tabs and watch the standings
4. Press **Send invalid burst** to see `OVERSIZED_BATCH` in the error log

## Not done / limitations

- Not compiled or run end to end yet (first build may show small fixes)
- Race state is in memory, so one server instance only
- Two browser tabs for the same racer share one presence state
- Public matchmaking, rooms, real auth, scoring, anti-cheat, leaderboards and the real UI belong to P2, P3 and P4
- Integration tests with two simulated STOMP clients are still to be written
