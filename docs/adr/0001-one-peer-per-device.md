# One Peer per Device, and a Pairing is one mutual record

A **Device** belongs to at most one **Pairing**, and a **Pairing** joins exactly two **Devices** with equal rights: either can send the other any **Signal**. We chose this because the product is a pair of trusted phones, because it keeps the app to a single-Peer screen, and because it avoids the app and Worker disagreeing about who the Peer is.

## Considered Options

- **Many Peers per Device** (the original Worker schema: two directed trusted links per pairing, each with per-direction Find and SOS permission flags). Dropped: nothing in the MVP configures those permissions, and an SOS to several Peers needs fan-out and a Peer list in the app.

## Consequences

- Changing to a Device with several Peers later means a data-model change and a Peer list in the UI, so treat the limit as a deliberate product boundary.
- A replaced or reinstalled phone is a new **Device**, so recovery is **Unpairing** followed by a new **Pairing**. There is no identity transfer.
