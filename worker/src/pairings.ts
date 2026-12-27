/** Queries about Pairings, shared by the pairing, device and (later) signal routes. */

export interface Peer {
  id: string;
  name: string;
  platform: string;
}

/** A Device belongs to at most one Pairing. */
export async function isPaired(db: D1Database, deviceId: string): Promise<boolean> {
  const row = await db
    .prepare("SELECT 1 AS paired FROM pairing_members WHERE device_id = ?")
    .bind(deviceId)
    .first();
  return row !== null;
}

/** The other Device in this Device's Pairing, or null if it is not paired. */
export async function findPeer(db: D1Database, deviceId: string): Promise<Peer | null> {
  const row = await db
    .prepare(
      `SELECT d.device_id, d.display_name, d.platform
       FROM pairing_members me
       JOIN pairing_members other ON other.pairing_id = me.pairing_id AND other.device_id != me.device_id
       JOIN devices d ON d.device_id = other.device_id
       WHERE me.device_id = ?`,
    )
    .bind(deviceId)
    .first<{ device_id: string; display_name: string; platform: string }>();
  return row ? { id: row.device_id, name: row.display_name, platform: row.platform } : null;
}

/** The Peer and its push token, for sending a Signal. The token is null until the Peer registers one. */
export async function findPeerPushToken(
  db: D1Database,
  deviceId: string,
): Promise<{ id: string; fcmToken: string | null } | null> {
  const row = await db
    .prepare(
      `SELECT d.device_id, d.fcm_token
       FROM pairing_members me
       JOIN pairing_members other ON other.pairing_id = me.pairing_id AND other.device_id != me.device_id
       JOIN devices d ON d.device_id = other.device_id
       WHERE me.device_id = ?`,
    )
    .bind(deviceId)
    .first<{ device_id: string; fcm_token: string | null }>();
  return row ? { id: row.device_id, fcmToken: row.fcm_token } : null;
}

/**
 * Ends the Device's Pairing, if it has one, so both Devices are free to pair again.
 * Also drops both Devices' unused Pairing Codes. Safe to call when not paired.
 */
export async function endPairing(db: D1Database, deviceId: string): Promise<void> {
  const { results: members } = await db
    .prepare(
      `SELECT device_id, pairing_id FROM pairing_members
       WHERE pairing_id = (SELECT pairing_id FROM pairing_members WHERE device_id = ?)`,
    )
    .bind(deviceId)
    .all<{ device_id: string; pairing_id: string }>();
  if (members.length === 0) return;

  const pairingId = members[0].pairing_id;
  await db.batch([
    db.prepare("DELETE FROM pairing_members WHERE pairing_id = ?").bind(pairingId),
    db.prepare("DELETE FROM pairings WHERE pairing_id = ?").bind(pairingId),
    ...members.map((member) =>
      db
        .prepare("DELETE FROM pairing_codes WHERE creator_device_id = ? AND used_at IS NULL")
        .bind(member.device_id),
    ),
  ]);
}
