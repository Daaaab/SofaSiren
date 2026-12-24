# Sofa Siren

A personal safety app in which two trusted phones can make each other's phone loud: to find a lost phone, or to ask for help.

## Language

### Devices and pairing

**Device**:
One installation of the app. A **Device** is what gets paired and what receives **Signals**. A new phone, or a reinstall of the app, is a new **Device**.
_Avoid_: Phone, client, user, account

**Pairing**:
The mutual trust between exactly two **Devices**, letting either one send the other any **Signal**. A **Device** belongs to at most one **Pairing**.
_Avoid_: Link, Trusted Link, connection, bond

**Unpairing**:
Ending a **Pairing**. Either **Device** can do it alone, and both are then free to form a new **Pairing**.
_Avoid_: Unlink, disconnect, removing a Peer

**Device Name**:
The name a **Device** is given when it is first set up, shown to its **Peer**. It does not change afterwards.
_Avoid_: Nickname, username, label

**Device Reset**:
Starting over on a **Device**: it leaves its **Pairing** and is forgotten by the service, so setting the app up again creates a new **Device**.
_Avoid_: Delete account, log out, wipe

**Peer**:
The other **Device** in a **Pairing**, as seen from one **Device**.
_Avoid_: Contact, partner, buddy, Actor A, Actor B

**Pairing Code**:
A short-lived, single-use code that one **Device** creates and another enters to form a **Pairing**. Only a **Device** that is not already in a **Pairing** can create or enter one. A **Creator** has at most one valid **Pairing Code** at a time: making a new one replaces the previous one.
_Avoid_: Invite, token, PIN

**Creator**:
The **Device** that makes a **Pairing Code**.
_Avoid_: Host, Actor A

**Claimer**:
The **Device** that enters a **Pairing Code**.
_Avoid_: Joiner, Actor B

### Signals and alerts

**Signal**:
A message from a **Sender** to a **Target** that asks for a particular **Alert**. A **Signal** is either a **Find Signal** or an **SOS Signal**.
_Avoid_: Notification, push, message

**Sender**:
The **Device** that sends a **Signal**. It is always a **Peer** of the **Target**.

**Target**:
The **Device** that a **Signal** is sent to. It is always a **Peer** of the **Sender**.
_Avoid_: Recipient, receiver

**Find Signal**:
A **Signal** asking the **Target** to make itself easy to locate.
_Avoid_: Find My Phone request

**SOS Signal**:
A **Signal** asking the **Target**'s owner for help. It may include where the **Sender** is.
_Avoid_: Emergency message, panic

**Alert**:
The loud, attention-demanding behaviour a **Target** starts when it receives a **Signal**, which has no time limit and continues until someone stops it on that **Device**. Only the **Target** can stop it. A **Device** runs at most one **Alert** at a time; an **SOS Signal** replaces a running **Alert** from a **Find Signal**, and any other repeated **Signal** changes nothing.
_Avoid_: Alarm, siren, notification

**Alert Readiness**:
Whether a **Device**'s current settings and permissions allow it to start an **Alert**. Only that **Device**'s own user sees it; a **Peer** never does.
_Avoid_: Health, status, online
