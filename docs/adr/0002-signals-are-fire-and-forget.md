# Signals are fire-and-forget: no delivery confirmation and no stored history

In the MVP the Worker relays a **Signal** to the push service and keeps nothing: no record of Signals sent, and no stored SOS location. The **Target** does not confirm that its **Alert** started. The Worker returns an error to the **Sender** only when it knows the hand-over failed, and a Signal that cannot be delivered promptly is dropped after a short lifetime. We chose this to keep the MVP small and so that a location sent in an **SOS Signal** is never stored.

## Consequences

- "Sent" means only "handed to the push service". The **Sender** cannot know that the **Target** rang, so an SOS gives no proof of arrival.
- Adding confirmation, history or an audit trail later is a new decision. It would mean a Worker table, an acknowledgement call from the **Target**, and a privacy decision about stored locations.
