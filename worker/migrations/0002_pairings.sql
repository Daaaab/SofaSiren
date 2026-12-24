-- A Pairing is the mutual trust between exactly two Devices (see GLOSSARY.md and docs/adr/0001).
-- Replaces the two directed trusted_links rows and their per-direction permission flags.
-- Pairings made with the old table are dropped: those Devices must pair again.

DROP TABLE IF EXISTS trusted_links;

CREATE TABLE IF NOT EXISTS pairings (
    pairing_id TEXT PRIMARY KEY,
    created_at INTEGER NOT NULL             -- epoch milliseconds
);

-- Two rows per pairing. The primary key on device_id is what guarantees a Device
-- belongs to at most one Pairing, even if two claims race.
-- Deleting a pairing removes both members. Deleting a device removes only its own member row,
-- so removing a Device must delete its pairing first.
CREATE TABLE IF NOT EXISTS pairing_members (
    device_id TEXT PRIMARY KEY,
    pairing_id TEXT NOT NULL,
    FOREIGN KEY (device_id) REFERENCES devices(device_id) ON DELETE CASCADE,
    FOREIGN KEY (pairing_id) REFERENCES pairings(pairing_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_pairing_members_pairing ON pairing_members(pairing_id);
