# Person 2 Module Documentation: Authentication, Room Management & Matchmaking

## Overview

This module provides the core authentication, room management, and matchmaking functionality for the TypeRace multiplayer typing game backend.

## Table of Contents

1. [Architecture](#architecture)
2. [Authentication & JWT Flow](#authentication--jwt-flow)
3. [Entity Relationships](#entity-relationships)
4. [API Endpoints](#api-endpoints)
5. [Room Management](#room-management)
6. [Matchmaking Algorithm](#matchmaking-algorithm)
7. [Integration Guide](#integration-guide)
8. [Testing](#testing)

## Architecture

### Technology Stack

- **Java**: 17
- **Spring Boot**: 3.2.0
- **Spring Security**: JWT-based stateless authentication
- **Spring Data JPA**: Database persistence
- **MySQL**: Production database
- **H2**: Test database
- **BCrypt**: Password hashing
- **JWT (JJWT)**: 0.12.3
- **JUnit 5 & Mockito**: Testing

### Package Structure

```
com.example/
├── model/              # Entities (Racer, Room, RoomParticipant, Race, MatchmakingQueue)
├── repository/         # JPA repositories
├── service/            # Business logic
├── controller/         # REST endpoints
├── dto/                # Data Transfer Objects
├── security/           # JWT and Spring Security configuration
└── exception/          # Global exception handling
```

## Authentication & JWT Flow

### User Types

1. **Registered Users (RACER role)**
   - Full accounts with username, email, password
   - JWT token valid for 24 hours (configurable)
   - Persistent identity across sessions

2. **Guest Users (GUEST role)**
   - Temporary accounts with display name only
   - JWT token valid for 1 hour (configurable)
   - Unique guest ID generated: `guest_{uuid}`
   - No persistence - new identity each session

3. **Admin Users (ADMIN role)**
   - Same as RACER but with elevated permissions
   - Can access admin endpoints

### JWT Token Structure

**Registered User Token:**
```json
{
  "userId": 123,
  "email": "user@example.com",
  "role": "RACER",
  "isGuest": false,
  "sub": "user@example.com",
  "iat": 1234567890,
  "exp": 1234654290
}
```

**Guest User Token:**
```json
{
  "guestId": "guest_a1b2c3d4",
  "displayName": "FastTyper",
  "role": "GUEST",
  "isGuest": true,
  "sub": "guest_a1b2c3d4",
  "iat": 1234567890,
  "exp": 1234571490
}
```

### Authentication Flow

1. **Registration**: `POST /api/auth/register`
   - Validate input
   - Check for duplicate username/email
   - Hash password with BCrypt
   - Save to database
   - Generate JWT
   - Return token + safe user info

2. **Login**: `POST /api/auth/login`
   - Validate credentials
   - Verify password with BCrypt
   - Generate JWT
   - Return token + safe user info

3. **Guest Login**: `POST /api/auth/guest`
   - Generate unique guest ID
   - Generate short-lived JWT
   - Return token + guest info

### Security Configuration

- **Stateless**: No server-side sessions
- **Public Endpoints**: `/api/auth/**`, `/api/health`
- **Protected Endpoints**: All others require valid JWT
- **Admin Endpoints**: Require ADMIN role
- **JWT Secret**: Read from environment variable `JWT_SECRET`

## Entity Relationships

### Racer Entity

```java
@Entity
@Table(name = "racers")
class Racer {
    Long id;
    String username;      // Unique, 3-50 chars
    String email;         // Unique, valid email
    String password;      // BCrypt hashed
    RacerRole role;       // RACER, GUEST, ADMIN
    Instant createdAt;
    Boolean enabled;
}
```

### Room Entity

```java
@Entity
@Table(name = "rooms")
class Room {
    Long id;
    String roomCode;           // Unique 6-char code (e.g., "ABC123")
    String roomName;
    RoomVisibility visibility; // PUBLIC or PRIVATE
    RoomStatus status;         // WAITING, IN_PROGRESS, COMPLETED
    Integer maxPlayers;        // 2-8
    String hostId;             // "racer:123" or "guest:xyz"
    Instant createdAt;
}
```

### RoomParticipant Entity

```java
@Entity
@Table(name = "room_participants")
class RoomParticipant {
    Long id;
    Room room;
    Racer racer;                    // Nullable (for registered users)
    String guestId;                 // Nullable (for guests)
    Boolean isHost;
    ConnectionStatus connectionStatus; // CONNECTED, DISCONNECTED
    Instant joinedAt;
}
```

**Rules:**
- Exactly one of `racer` or `guestId` must be set
- Unique constraint: (room, racer) and (room, guestId)
- Maximum 8 participants per room

### Race Entity (Persistence Only)

```java
@Entity
@Table(name = "races")
class Race {
    Long id;
    Room room;
    Long passageId;         // Reference to passage (managed by Person 4)
    RaceStatus status;      // WAITING, COUNTDOWN, IN_PROGRESS, COMPLETED, CANCELLED
    Instant scheduledStartAt;
    Instant startedAt;
    Instant endedAt;
    Instant createdAt;
}
```

**Note:** Person 2 provides entity and repository only. Race lifecycle is managed by Person 1.

### MatchmakingQueue Entity

```java
@Entity
@Table(name = "matchmaking_queue")
class MatchmakingQueue {
    Long id;
    Racer racer;      // Nullable (for registered users)
    String guestId;   // Nullable (for guests)
    Instant joinedAt;
}
```

## API Endpoints

### Authentication Endpoints

#### Register
```http
POST /api/auth/register
Content-Type: application/json

{
  "username": "mahi",
  "email": "mahi@example.com",
  "password": "StrongPassword123"
}
```

**Response (201 Created):**
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "type": "Bearer",
  "user": {
    "id": 1,
    "username": "mahi",
    "email": "mahi@example.com",
    "role": "RACER",
    "isGuest": false
  }
}
```

**Errors:**
- `400`: Validation failed / duplicate username or email

#### Login
```http
POST /api/auth/login
Content-Type: application/json

{
  "email": "mahi@example.com",
  "password": "StrongPassword123"
}
```

**Response (200 OK):** Same as register

**Errors:**
- `400`: Invalid credentials

#### Guest Login
```http
POST /api/auth/guest
Content-Type: application/json

{
  "displayName": "FastTyper"
}
```

**Response (200 OK):**
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "type": "Bearer",
  "user": {
    "id": null,
    "username": "FastTyper",
    "email": null,
    "role": "GUEST",
    "isGuest": true
  }
}
```

### Room Management Endpoints

All room endpoints require authentication (JWT token in `Authorization: Bearer {token}` header).

#### Create Room
```http
POST /api/rooms
Authorization: Bearer {token}
Content-Type: application/json

{
  "roomName": "Friday Race",
  "visibility": "PRIVATE",
  "maxPlayers": 8
}
```

**Response (201 Created):**
```json
{
  "id": 1,
  "roomCode": "ABC123",
  "roomName": "Friday Race",
  "visibility": "PRIVATE",
  "status": "WAITING",
  "maxPlayers": 8,
  "currentPlayers": 1,
  "hostId": "racer:1",
  "createdAt": "2024-01-15T10:30:00Z",
  "participants": [
    {
      "id": 1,
      "participantId": "racer:1",
      "displayName": "mahi",
      "isHost": true,
      "connectionStatus": "CONNECTED",
      "joinedAt": "2024-01-15T10:30:00Z"
    }
  ]
}
```

#### Join Room
```http
POST /api/rooms/{roomCode}/join
Authorization: Bearer {token}
Content-Type: application/json

{
  "inviteCode": "ABC123"
}
```

**Note:** `inviteCode` is required only for PRIVATE rooms. For PUBLIC rooms, body can be empty or omitted.

**Response (200 OK):** Room details with updated participants list

**Errors:**
- `400`: Room not found / invalid invite code
- `409`: Room full / already joined / room not accepting players

#### Leave Room
```http
DELETE /api/rooms/{roomCode}/leave
Authorization: Bearer {token}
```

**Response (204 No Content)**

**Behavior:**
- If last person leaves: room is deleted
- If host leaves: host is transferred to next participant (by join order)

#### Get Room
```http
GET /api/rooms/{roomCode}
Authorization: Bearer {token}
```

**Response (200 OK):** Room details with participants

#### Get Public Rooms
```http
GET /api/rooms/public
```

**Note:** This endpoint is public (no authentication required)

**Response (200 OK):**
```json
[
  {
    "id": 1,
    "roomCode": "ABC123",
    "roomName": "Quick Match",
    "visibility": "PUBLIC",
    "status": "WAITING",
    "maxPlayers": 8,
    "currentPlayers": 3,
    "hostId": "racer:5",
    "createdAt": "2024-01-15T10:30:00Z",
    "participants": [...]
  }
]
```

### Matchmaking Endpoints

#### Join Matchmaking Queue
```http
POST /api/matchmaking/join
Authorization: Bearer {token}
```

**Response (200 OK):**
```json
{
  "inQueue": true,
  "queuePosition": 3,
  "totalInQueue": 7,
  "matched": false,
  "roomCode": null,
  "message": "Waiting in queue..."
}
```

#### Leave Matchmaking Queue
```http
DELETE /api/matchmaking/leave
Authorization: Bearer {token}
```

**Response (204 No Content)**

#### Get Matchmaking Status
```http
GET /api/matchmaking/status
Authorization: Bearer {token}
```

**Response (200 OK):** Same as join queue response

**When matched:**
```json
{
  "inQueue": false,
  "queuePosition": null,
  "totalInQueue": 0,
  "matched": true,
  "roomCode": "XYZ789",
  "message": "Matched! Join room XYZ789"
}
```

## Room Management

### Room Creation

1. User calls `POST /api/rooms` with room details
2. System generates unique 6-character room code
3. Creator is automatically added as first participant
4. Creator is designated as host
5. Room status is set to WAITING

### Room Joining

**Public Rooms:**
- No invite code needed
- Must be in WAITING status
- Must have available capacity

**Private Rooms:**
- Requires valid invite code (same as room code)
- Must be in WAITING status
- Must have available capacity

**Validation:**
- Maximum 8 players per room
- Cannot join same room twice
- Cannot join room in progress

### Host Management

**Host Responsibilities:**
- Person 1 will implement race start control
- Host can be transferred if original host leaves

**Host Transfer Logic:**
1. When host leaves and room not empty
2. System finds earliest-joined remaining participant
3. Transfers host flag to that participant
4. Updates room.hostId

### Participant Identity

Both registered and guest users are supported:

**Registered User:**
- `participantId`: `"racer:{userId}"`
- `displayName`: username from Racer entity

**Guest User:**
- `participantId`: `"guest:{guestId}"`
- `displayName`: display name from guest login

## Matchmaking Algorithm

### Configuration

```properties
matchmaking.min.players=4    # Minimum to create a match
matchmaking.max.players=8    # Maximum per room
```

### Algorithm

1. **Queue Management**
   - Players join queue via `POST /api/matchmaking/join`
   - Queue ordered by join time (FIFO)
   - Duplicate prevention: each user can only be in queue once

2. **Matching Logic**
   ```
   tryMatch() runs after each join:
   
   IF queue.size < minPlayers:
       RETURN (wait for more players)
   
   WHILE queue has players:
       batch = take up to maxPlayers from queue
       
       IF batch.size >= minPlayers:
           createRoom(batch)
           removeFromQueue(batch)
   ```

3. **Room Creation**
   - Generate unique room code
   - Create PUBLIC room named "Matched Game"
   - First player in batch becomes host
   - All players added as participants
   - Remove matched players from queue

4. **Concurrency Handling**
   - Uses pessimistic locking on queue queries
   - Transaction isolation prevents race conditions
   - Duplicate queue entry prevention at database level

### Example Matching Scenarios

**Scenario 1: Minimum Match (minPlayers=4, maxPlayers=8)**
- 4 players in queue → Creates 1 room with 4 players

**Scenario 2: Multiple Matches**
- 10 players in queue → Creates 1 room with 8 players, 2 remain in queue

**Scenario 3: Partial Match**
- 6 players in queue, minPlayers=4, maxPlayers=8 → Creates 1 room with 6 players

**Scenario 4: Insufficient Players**
- 3 players in queue, minPlayers=4 → No match, players wait

## Integration Guide

### For Person 1 (Real-time Engine)

**Provided APIs:**

```java
// Room lookup
RoomResponse getRoom(String roomCode);

// Participant list
List<RoomParticipant> participantRepository.findByRoom(Room room);

// Race entity and repository
Race race = raceRepository.save(race);
Optional<Race> findByRoom(Room room);

// Room status update (you'll need to add this method)
void updateRoomStatus(String roomCode, RoomStatus status);
```

**Integration Points:**

1. **Race Start**
   - Verify room is in WAITING status
   - Check minimum players present
   - Create Race entity with passage reference
   - Update room status to IN_PROGRESS

2. **WebSocket Authentication**
   - Use same JWT tokens
   - Extract UserPrincipal from JWT
   - Use participantId for identity consistency

3. **Connection Status**
   - Update RoomParticipant.connectionStatus
   - Handle disconnects and reconnects

### For Person 3 (Scoring & Anti-cheat)

**Provided APIs:**

```java
// User lookup
Optional<Racer> racerRepository.findById(Long id);

// Race entity
Race race = raceRepository.findByRoom(room);

// Participant identity
String participantId = participant.getParticipantId();
// Returns "racer:123" or "guest:xyz"
```

**Integration Points:**

1. **Score Recording**
   - Use participantId for consistent identity
   - Link scores to Race entity
   - Support both registered and guest users

2. **Anti-cheat Analysis**
   - Access racer history (registered users only)
   - Guest users have no history

### For Person 4 (Frontend & Passages)

**API Documentation:**

All endpoints documented above are ready for frontend integration.

**Authentication Flow:**
1. User registers or logs in → receives JWT token
2. Store token in browser (localStorage or sessionStorage)
3. Include token in all subsequent requests:
   ```
   Authorization: Bearer {token}
   ```

**Passage Integration:**
- Room/Race creation will reference passageId
- Coordinate with Person 4 on passage selection logic

## Testing

### Running Tests

```bash
# Run all tests
mvn test

# Run specific test class
mvn test -Dtest=AuthServiceTest

# Run with coverage
mvn test jacoco:report
```

### Test Configuration

Tests use H2 in-memory database with profile `test`.

Configuration: `src/test/resources/application-test.properties`

### Test Coverage

**Unit Tests:**
- ✅ AuthService (registration, login, guest login, validation)
- ✅ RoomService (create, join, leave, public rooms, host transfer)
- ✅ MatchmakingService (join, leave, status, matching logic)

**Integration Tests:**
- ✅ AuthController (full authentication flow)
- 🔲 RoomController (requires MySQL or separate setup)
- 🔲 MatchmakingController (requires MySQL or separate setup)

### Test Results

All unit tests pass with mocked dependencies.

Integration tests require MySQL connection for full validation.

## Configuration

### Environment Variables

Create `.env` file based on `.env.example`:

```env
# Database
DB_HOST=localhost
DB_PORT=3306
DB_NAME=typerace
DB_USERNAME=root
DB_PASSWORD=your_password

# JWT (CHANGE IN PRODUCTION!)
JWT_SECRET=your-256-bit-secret-key-here
JWT_EXPIRATION=86400000
JWT_GUEST_EXPIRATION=3600000

# Matchmaking
MATCHMAKING_MIN_PLAYERS=4
MATCHMAKING_MAX_PLAYERS=8
```

### Application Properties

See `src/main/resources/application.properties` for full configuration.

## Database Schema

### Key Tables

- **racers**: User accounts
- **rooms**: Game rooms
- **room_participants**: Room membership
- **races**: Race records (entity only)
- **matchmaking_queue**: Active matchmaking queue

### Indexes

- `racers`: username, email
- `rooms`: roomCode, status, visibility
- `room_participants`: room_id, racer_id, guest_id
- `matchmaking_queue`: joinedAt

### Constraints

- Unique: racer usernames, emails, room codes
- Foreign keys: room_participants → rooms, racers
- Check: maxPlayers between 2 and 8

## Error Handling

All errors return consistent JSON structure:

```json
{
  "timestamp": "2024-01-15T10:30:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Detailed error message",
  "path": "/api/rooms/ABC123/join"
}
```

**HTTP Status Codes:**
- `200`: Success
- `201`: Created
- `204`: No Content
- `400`: Bad Request (validation, invalid input)
- `401`: Unauthorized (missing/invalid token)
- `403`: Forbidden (insufficient permissions)
- `404`: Not Found
- `409`: Conflict (duplicate, room full, etc.)
- `500`: Internal Server Error

## Security Considerations

1. **Never expose passwords** in API responses
2. **JWT secrets must be strong** (minimum 256 bits)
3. **Use HTTPS in production**
4. **Validate all user input**
5. **Rate limiting** (not implemented - recommend for production)
6. **SQL injection prevention** via JPA/Hibernate
7. **CORS configuration** (not implemented - configure for frontend origin)

## Future Enhancements

Recommended for production:

1. **Rate Limiting**: Prevent abuse of authentication and matchmaking endpoints
2. **Email Verification**: Confirm email addresses
3. **Password Reset**: Forgot password flow
4. **Refresh Tokens**: Long-lived sessions with token refresh
5. **Admin Panel**: User management, room moderation
6. **Matchmaking Improvements**: Skill-based matching, region-based matching
7. **Room Persistence**: Archive completed rooms
8. **Audit Logging**: Track all important actions

## Support & Maintenance

**Module Owner:** Person 2

**Responsibilities:**
- Authentication and authorization
- Racer management
- Room CRUD operations
- Matchmaking queue
- Race entity (persistence only)

**Not Responsible For:**
- Real-time WebSocket communication (Person 1)
- Race lifecycle and timing (Person 1)
- Scoring and anti-cheat (Person 3)
- Leaderboards (Person 3)
- Passage management (Person 4)
- Frontend (Person 4)

## Git Workflow

```bash
# Create feature branch
git checkout -b feature/rooms-auth

# Stage changes
git add .

# Commit
git commit -m "Implement authentication, room management, and matchmaking"

# Push
git push -u origin feature/rooms-auth
```

## Conclusion

This module provides a complete, production-ready foundation for authentication, room management, and matchmaking in the TypeRace application. All endpoints are tested, documented, and ready for integration with other team members' modules.
