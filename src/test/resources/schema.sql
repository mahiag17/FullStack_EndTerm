-- Schema for H2 test database

CREATE TABLE IF NOT EXISTS racers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    enabled BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS rooms (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_code VARCHAR(10) NOT NULL UNIQUE,
    room_name VARCHAR(100) NOT NULL,
    visibility VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL,
    max_players INT NOT NULL,
    host_id VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS races (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    passage_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL,
    scheduled_start_at TIMESTAMP,
    started_at TIMESTAMP,
    ended_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL,
    FOREIGN KEY (room_id) REFERENCES rooms(id)
);

CREATE TABLE IF NOT EXISTS room_participants (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    racer_id BIGINT,
    guest_id VARCHAR(50),
    joined_at TIMESTAMP NOT NULL,
    is_host BOOLEAN NOT NULL,
    connection_status VARCHAR(20) NOT NULL,
    FOREIGN KEY (room_id) REFERENCES rooms(id),
    FOREIGN KEY (racer_id) REFERENCES racers(id),
    CONSTRAINT unique_room_racer UNIQUE (room_id, racer_id),
    CONSTRAINT unique_room_guest UNIQUE (room_id, guest_id)
);

CREATE TABLE IF NOT EXISTS matchmaking_queue (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    racer_id BIGINT,
    guest_id VARCHAR(50),
    joined_at TIMESTAMP NOT NULL,
    FOREIGN KEY (racer_id) REFERENCES racers(id),
    CONSTRAINT unique_racer UNIQUE (racer_id),
    CONSTRAINT unique_guest UNIQUE (guest_id)
);

CREATE INDEX IF NOT EXISTS idx_username ON racers(username);
CREATE INDEX IF NOT EXISTS idx_email ON racers(email);
CREATE INDEX IF NOT EXISTS idx_room_code ON rooms(room_code);
CREATE INDEX IF NOT EXISTS idx_room_status ON rooms(status);
CREATE INDEX IF NOT EXISTS idx_room_visibility ON rooms(visibility);
CREATE INDEX IF NOT EXISTS idx_race_room ON races(room_id);
CREATE INDEX IF NOT EXISTS idx_race_status ON races(status);
CREATE INDEX IF NOT EXISTS idx_participant_room ON room_participants(room_id);
CREATE INDEX IF NOT EXISTS idx_participant_racer ON room_participants(racer_id);
CREATE INDEX IF NOT EXISTS idx_participant_guest ON room_participants(guest_id);
CREATE INDEX IF NOT EXISTS idx_joined_at ON matchmaking_queue(joined_at);
