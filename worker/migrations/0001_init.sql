-- Initial D1 schema for Sofa Siren

CREATE TABLE IF NOT EXISTS devices (
    device_id TEXT PRIMARY KEY,
    auth_secret_hash TEXT NOT NULL,
    display_name TEXT NOT NULL,
    platform TEXT NOT NULL CHECK (platform IN ('ANDROID', 'IOS')),
    fcm_token TEXT,                        -- NULL until the app registers its FCM token
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS pairing_codes (
    code TEXT PRIMARY KEY,
    creator_device_id TEXT NOT NULL,
    expires_at INTEGER NOT NULL,            -- epoch milliseconds
    used_at INTEGER,                        -- epoch milliseconds; NULL = not yet redeemed
    used_by_device_id TEXT,                 -- device that redeemed the code; NULL = not yet redeemed
    FOREIGN KEY (creator_device_id) REFERENCES devices(device_id) ON DELETE CASCADE,
    FOREIGN KEY (used_by_device_id) REFERENCES devices(device_id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_pairing_codes_expires ON pairing_codes(expires_at);

CREATE TABLE IF NOT EXISTS trusted_links (
    id TEXT PRIMARY KEY,
    from_device_id TEXT NOT NULL,
    to_device_id TEXT NOT NULL,
    allow_find_phone INTEGER NOT NULL DEFAULT 1,
    allow_sos INTEGER NOT NULL DEFAULT 1,
    created_at INTEGER NOT NULL,
    UNIQUE (from_device_id, to_device_id),
    FOREIGN KEY (from_device_id) REFERENCES devices(device_id) ON DELETE CASCADE,
    FOREIGN KEY (to_device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_trusted_links_from ON trusted_links(from_device_id);
CREATE INDEX IF NOT EXISTS idx_trusted_links_to ON trusted_links(to_device_id);

CREATE TABLE IF NOT EXISTS signal_events (
    event_id TEXT PRIMARY KEY,
    sender_device_id TEXT NOT NULL,
    target_device_id TEXT NOT NULL,
    signal_type TEXT NOT NULL CHECK (signal_type IN ('FIND_PHONE', 'EMERGENCY_SOS')),
    lat REAL,
    lng REAL,
    created_at INTEGER NOT NULL,
    acknowledged_at INTEGER,
    FOREIGN KEY (sender_device_id) REFERENCES devices(device_id) ON DELETE CASCADE,
    FOREIGN KEY (target_device_id) REFERENCES devices(device_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_signal_events_target ON signal_events(target_device_id, created_at);
