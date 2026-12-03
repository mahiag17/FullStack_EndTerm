# TypeRace: Multiplayer Typing Arena

Race up to **eight people** on the same passage with **live standings** and **server-calculated typing scores**.
Built with Spring Boot, WebSocket/STOMP and Spring Data JPA.

> Challenge: **PS03 · Real-time · Intermediate to Advanced**
> Roles: **Racer**, **Guest**, **Admin**
>
> Built by **Yuvraj Jindal**, **Mahi Agarwal**, **Shreyash Shankar** and **Praveen Kumar Sharma**

---

## Table of contents
1. [Features](#features)
2. [Core design principle](#core-design-principle)
3. [Architecture](#architecture)
4. [Tech stack](#tech-stack)
5. [Project structure](#project-structure)
6. [Getting started](#getting-started)
7. [Configuration](#configuration)
8. [Real-time protocol](#real-time-protocol)
9. [REST API](#rest-api)
10. [Data model](#data-model)
11. [Scoring and anti-cheat](#scoring-and-anti-cheat)
12. [Race lifecycle](#race-lifecycle)
13. [Roles](#roles)
14. [Testing](#testing)
15. [Demo walkthrough](#demo-walkthrough)
16. [Team and contributions](#team-and-contributions)
17. [Contributing and workflow](#contributing-and-workflow)
18. [Known limitations](#known-limitations)

---

## Features
- **Public matchmaking** and **private invite-code rooms** (max 8 racers per room)
- **Synchronised countdown**: every client counts down to the same server timestamp
- **Passage revealed at start**: the text is only sent once the race begins, so nobody can read ahead
- **Live standings**: progress, live WPM, accuracy and position for every racer
- **Server-side reconstruction** of typed text from bounded input batches (clients never report their own score)
- **Server-calculated WPM and accuracy** from server session timing
- **Disconnect handling** with a grace period for reconnecting, then DNF
- **Unfinished race handling**: a race timeout marks remaining racers as TIMED_OUT
- **Anti-cheat**: impossible input patterns are flagged for admin review
- **Passage modes** (e.g. short / medium / long, code, quotes)
- **Profile trends** and **time-window leaderboards** (daily, weekly, all-time)
- **Admin review** of flagged races

## Core design principle
**The server is the source of truth.** Clients send only raw input batches (keystroke events). The server rebuilds the typed text, applies its own clock, and computes every score. A client can never submit a WPM, accuracy, or finish time directly.

## Architecture

```
  Browser (Praveen: UI)                 Spring Boot server
 ┌──────────────────────┐   STOMP    ┌───────────────────────────────────────────┐
 │ Lobby / Race /       │ ─────────► │ realtime (Yuvraj)                         │
 │ Results / Admin      │  /app/...  │  countdown, standings, input guards,      │
 │                      │ ◄───────── │  disconnects                              │
 │                      │  /topic/.. │        │ calls interfaces in `contract`   │
 └──────────┬───────────┘            │        ▼                                  │
            │ REST /api/**           │ rooms+auth (Mahi)  scoring (Shreyash)     │
            └──────────────────────► │ passages (Praveen)                        │
                                     └─────────────────┬─────────────────────────┘
                                                       ▼
                                            JPA / relational database
```

Modules talk to each other **only through the interfaces in `com.typerace.contract`**. This lets four people build in parallel without merge conflicts.

| Interface | Implemented by | Purpose |
|---|---|---|
| `RaceSetupPort` | Mahi Agarwal (rooms) | Participants and passage for a race |
| `IdentityPort` | Mahi Agarwal (auth) | Resolve the connecting user (racer, guest, admin) |
| `PassagePort` | Praveen Kumar Sharma (passages) | Return passage text |
| `ScoringPort` | Shreyash Shankar (scoring) | Reconstruct text, WPM/accuracy, anti-cheat, persist results |
| `RaceControl` | Yuvraj Jindal (realtime) | `startCountdown(raceId)`, called by rooms when a race should begin |

If a real implementation bean is absent, the realtime module falls back to an in-memory **stub** so each module can run alone.

## Tech stack
- Java 17, Spring Boot 3.3
- Spring WebSocket / STOMP (simple broker)
- `TaskScheduler` for countdowns, standings ticks, grace periods and timeouts
- Spring Data JPA (+ a relational DB such as H2 for dev, PostgreSQL for production)
- Bean Validation
- JUnit 5

## Project structure
```
typerace/
├── pom.xml
├── README.md
├── docs/
│   └── P1_REALTIME_ENGINE.md        # detailed notes for the realtime module
└── src/
    ├── main/
    │   ├── java/com/typerace/
    │   │   ├── TypeRaceApplication.java
    │   │   ├── contract/            # SHARED: DTOs + port interfaces (change by team agreement)
    │   │   ├── realtime/            # P1: WebSocket config, race lifecycle, input handling
    │   │   │   └── stub/            # dev-only stand-ins for P2/P3/P4 ports
    │   │   ├── rooms/               # P2: rooms, matchmaking, auth/roles   (planned)
    │   │   ├── scoring/             # P3: scoring, anti-cheat, leaderboards (planned)
    │   │   └── passages/            # P4: passage entity, CRUD, seed data  (planned)
    │   └── resources/
    │       └── static/              # P4 frontend; static/dev/p1-tester.html is a dev-only test page
    └── test/java/com/typerace/
```
Packages marked *planned* are created by their owners; the realtime module and shared contract are already in the repository.

## Getting started

### Prerequisites
- JDK 17+
- Maven 3.9+ (or use the Maven wrapper if added)

### Run
```bash
git clone <your-repo-url>
cd typerace
mvn spring-boot:run
```
The server starts on `http://localhost:8080`; the WebSocket endpoint is `ws://localhost:8080/ws`.

### Run in dev mode (stubs and test endpoint)
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```
Dev mode enables `POST /dev/races/{id}/start?racers=alice,bob`, which creates a race with fake participants so you can test the engine before rooms exist. Then open `http://localhost:8080/dev/p1-tester.html` in two tabs, connect as `alice` and `bob`, start the race, and type.

## Configuration
Set in `application.properties` (all optional; defaults shown):

| Property | Default | Meaning |
|---|---|---|
| `typerace.realtime.countdown-seconds` | `5` | Countdown before the race starts |
| `typerace.realtime.max-race-seconds` | `300` | Hard time limit per race |
| `typerace.realtime.standings-interval-ms` | `500` | How often standings are broadcast |
| `typerace.realtime.max-events-per-batch` | `100` | Max keystroke events in one batch |
| `typerace.realtime.min-batch-interval-ms` | `50` | Minimum gap between a racer's batches |
| `typerace.realtime.disconnect-grace-seconds` | `15` | Time to reconnect before DNF |

## Real-time protocol

**Connect:** `ws://host/ws` using STOMP. Optional headers: `Authorization: Bearer <token>`, `guest-name: <name>`.

| Direction | Destination | Payload |
|---|---|---|
| Client → server | `/app/races/{id}/input` | `InputBatch` |
| Server → all | `/topic/races/{id}/state` | `RaceStateMessage` |
| Server → all | `/topic/races/{id}/standings` | `StandingsMessage` |
| Server → one user | `/user/queue/errors` | `ErrorMessage` |
| Client subscribes once | `/app/races/{id}/snapshot` | current `RaceStateMessage` (late join / reconnect) |

**InputBatch** (client → server):
```json
{
  "seq": 0,
  "clientTs": 1767000000000,
  "events": [
    { "t": 1767000000010, "type": "INSERT", "ch": "T" },
    { "t": 1767000000120, "type": "DELETE" }
  ]
}
```
- `seq` starts at 0 and strictly increases per racer per race
- `INSERT` appends `ch`; `DELETE` is one backspace
- Send roughly every 100-200 ms; limits are in [Configuration](#configuration)

**RaceStateMessage:**
```json
{ "raceId": 1, "state": "RUNNING", "startAtMs": 1767000005000, "serverNowMs": 1767000005100, "passageText": "..." }
```
`passageText` is `null` until the state is `RUNNING`. Use `serverNowMs` to correct clock skew when rendering the countdown.

**StandingsMessage:** list of `{racerId, displayName, position, progressPct, wpm, accuracy, status, finishedAtMs}`.

**Error codes:** `RACE_NOT_FOUND`, `RACE_NOT_RUNNING`, `NOT_A_PARTICIPANT`, `ALREADY_DONE`, `EMPTY_BATCH`, `OVERSIZED_BATCH`, `OUT_OF_ORDER`, `RATE_LIMITED`.

## REST API
Planned routes (owners in brackets); final request/response shapes are defined by each owner and documented in their module.

| Method | Route | Description |
|---|---|---|
| `POST` | `/api/rooms` | Create a public or private room, returns invite code (P2) |
| `POST` | `/api/rooms/{code}/join` | Join a room by code (P2) |
| `GET` | `/api/leaderboards` | Leaderboards filtered by time window and passage mode (P3) |
| `GET` | `/api/profile/{id}/trends` | WPM and accuracy over recent races (P3) |
| `GET` | `/api/admin/flags` | List flagged races (P3, admin only) |
| `POST` | `/api/admin/flags/{id}/review` | Approve or reject a flag (P3, admin only) |
| `GET/POST/PUT/DELETE` | `/api/passages` | Passage CRUD (P4) |

## Data model
Core entities: **Racer**, **Passage**, **Room**, **Race**, **RaceResult**.

| Entity | Key fields (indicative) |
|---|---|
| `Racer` | id, username, role, createdAt |
| `Passage` | id, text, mode, length |
| `Room` | id, code, visibility (PUBLIC/PRIVATE), capacity (max 8), status |
| `Race` | id, room, passage, state, startedAt, finishedAt |
| `RaceResult` | race, racer, status (FINISHED/DNF/TIMED_OUT), wpm, accuracy, position, flagged |

The schema is agreed by the team before implementation; the in-memory race runtime state lives in the realtime module.

## Scoring and anti-cheat
- **Reconstruction:** typed text is rebuilt on the server by applying each batch's events in order.
- **WPM** = (correct characters ÷ 5) ÷ elapsed minutes, using **server session timing**.
- **Accuracy** = correct characters ÷ characters typed.
- **Flags for review** (examples): superhuman WPM, unnaturally uniform keystroke intervals, large pasted bursts, timestamps that disagree with server time, batches arriving faster than allowed.
- Flagged results are stored and surfaced to admins; the realtime module also forwards rejected batches (rate-limited, out-of-order, oversized) to scoring as evidence.

## Race lifecycle
```
WAITING ──startCountdown──► COUNTDOWN ──at startAt──► RUNNING ──all done / timeout──► FINISHED
```
- **Disconnect:** socket closes → racer `DISCONNECTED` → grace timer → `DNF` if they don't return
- **Reconnect:** subscribing again restores `ACTIVE`
- **Timeout:** any racer still running at the time limit becomes `TIMED_OUT`
- **Finish:** final statuses are passed to scoring to persist `RaceResult` rows, then the final state and standings are broadcast

## Roles
| Role | Can |
|---|---|
| **Guest** | Join races with a temporary identity; results not kept on a profile |
| **Racer** | Registered user: race, keep history, profile trends, leaderboard entries |
| **Admin** | Everything above plus review flagged races and manage passages |

## Testing
```bash
mvn test
```
Unit tests cover race session logic (rankings, rate limiting, ordering, disconnect/DNF). Scoring logic is designed as a pure class so it can be unit-tested without WebSockets.

## Demo walkthrough
1. Start the app and open the UI in **two browser windows**.
2. Create a room in one window and join with the invite code in the other.
3. Both see the same countdown; the passage appears at the start.
4. Type in both windows and watch live standings update.
5. From one client, **submit an invalid burst** (the test tool sends an oversized or impossibly fast batch) and show it is rejected and flagged.
6. Finish the race, show the **result screen** and the **leaderboard**.

## Team and contributions

| | Contributor | Role | Package / area |
|---|---|---|---|
| **P1** | **Yuvraj Jindal** | Real-time engine | `realtime`, `contract` |
| **P2** | **Mahi Agarwal** | Rooms, matchmaking, auth and roles | `rooms` |
| **P3** | **Shreyash Shankar** | Scoring, anti-cheat, leaderboards | `scoring` |
| **P4** | **Praveen Kumar Sharma** | Frontend, passages, admin UI, demo tooling | `passages`, `static/` |

### Person 1: Yuvraj Jindal (Real-time engine)
- Designed and wrote the **shared contract** (`com.typerace.contract`): DTOs and the five port interfaces that let all four modules plug together
- Built the **WebSocket/STOMP** configuration, endpoint `/ws`, and connect-time identity handling
- Implemented the **race lifecycle**: synchronised countdown, passage revealed only at start, `RUNNING` and `FINISHED` states, race timeout
- Built **live standings** broadcast (position, progress, WPM, accuracy, status)
- Implemented **input handling guards**: batch size, ordering (`seq`), rate limiting, participant checks, with per-user error delivery
- Implemented **disconnect and reconnect** handling with a grace period, then DNF
- Added **stub implementations** of the other modules, a dev start endpoint, and a browser tester page with an "invalid burst" button
- Wrote the realtime unit tests and the Person 1 documentation (`docs/P1_REALTIME_ENGINE.md`)

### Person 2: Mahi Agarwal (Rooms, matchmaking, auth)
- `POST /api/rooms` for public and private rooms with invite codes
- `POST /api/rooms/{code}/join` with capacity (max 8) and state checks
- Public matchmaking queue that groups players into rooms
- `Racer`, `Room` and `Race` entities and repositories (Spring Data JPA)
- Implements `RaceSetupPort` and `IdentityPort`, and calls `RaceControl.startCountdown`
- Roles and security for Racer, Guest and Admin, request validation, global exception handling

### Person 3: Shreyash Shankar (Scoring, anti-cheat, leaderboards)
- Reconstructs typed text from input batches on the server
- Calculates **WPM and accuracy** from server session timing (implements `ScoringPort`)
- Anti-cheat detection of impossible input patterns, plus flag storage
- Admin endpoints to list and review flagged races
- `RaceResult` persistence
- `GET /api/leaderboards` with time windows and passage-mode filters, and profile trend endpoints

### Person 4: Praveen Kumar Sharma (Frontend)
- Lobby (create room, join with code, quick match), race screen (countdown, passage, typing box, live progress bars), results screen
- STOMP client that batches keystrokes every 100-200 ms and handles errors and reconnects
- Leaderboard and profile trend views
- Admin page for flagged races
- `Passage` entity, CRUD and seed data (implements `PassagePort`), passage modes
- Demo script and the "send invalid burst" test tool

> Each person is credited for the module they own. Please keep this section updated as work is merged.

## Contributing and workflow
- Work on **feature branches** (`feature/<area>-<short-name>`) and open pull requests into `main`
- At least one reviewer per PR; the **contract package needs approval from all four**
- Stay inside your own package; talk through the contract interfaces
- Keep `pom.xml` edits append-only (one dependency per line) to avoid merge conflicts
- Do not edit `TypeRaceApplication.java`

## Known limitations
- Race runtime state is held in memory, so a single server instance is assumed
- The simple STOMP broker is used; scaling out would need a broker relay (e.g. RabbitMQ)
- Two tabs for the same racer share one presence state

## License
Add your preferred license (for example MIT) here.

## Credits
Created for challenge **PS03: TypeRace, Multiplayer Typing Arena** by Yuvraj Jindal, Mahi Agarwal, Shreyash Shankar and Praveen Kumar Sharma.
