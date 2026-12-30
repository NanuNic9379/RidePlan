---
title: Live group navigation
---

# Live group navigation

This page documents the implementation of live rider positions while navigating a saved ride
associated with a ride group. Groups can also exist on their own, without a ride (You, Groups): see
[PRIVACY.md](../PRIVACY.md) and [sharing outside a ride](#sharing-outside-a-ride-room-sharing-617-722). The code is shared across Android and the common Kotlin module; Android
supplies GPS, sensors, lifecycle and the foreground notification. It describes the current code, not
the earlier BLE/WebRTC design proposals in [`social.md`](../social.md).

## Components and ownership

| Component | Responsibility |
|---|---|
| `RideGroup` / `RideGroupKey` | A ride's group id, nickname and random 32-byte secret. The secret is carried in the fragment of a ride link/QR and is not sent to a server. |
| `LiveShareSource` | App callbacks that resolve a saved ride to its group and provide current relay and private-zone settings. |
| `LiveShareHub` (`live/LiveShare.kt`) | App-session coordinator: opt-in status, scheduler, arrival/timeout, private-zone gate, and shared ownership of connections. |
| `NavigationSession` | Gives navigation fixes to the hub and exposes start/stop controls to the screen, voice commands and notification. |
| `ShareSchedule` / `SharePolicy` | Decide whether a fix is eligible and when another position may be published. |
| `LivePositions` / `PositionCodec` | Encrypt/decrypt, sign/verify, sequence and replay handling. |
| `LiveRelay` | Nostr websocket subscriptions, event deduplication, reconnect/backoff and publishing. |
| `FriendsFeed`, `LatestPositions`, `FriendsState` | Turn incoming events into latest friend positions, freshness, route-relative gaps and warnings for the UI. |
| `FriendsUi` | Draw map markers and the friend list/warnings. |

The hub is retained for the app session rather than owned by an Activity. A navigation screen can be
recreated without ending an active share. `LiveShareHub` reference-counts each group's `LivePositions`:
the outgoing share and map/feed may use the same connection. It closes the relay when the last user
releases it. Received friends are held in memory by collectors; there is no server-side position
history and no durable local position history.

## Starting and stopping

1. A saved ride must resolve to a group, and the rider must have at least one configured relay.
   Otherwise the sharing action is unavailable. Opening a group ride may subscribe to receive friends;
   that alone does not publish this rider's location.
2. Position sending starts only after the rider taps **Share my position with the group** (or uses the
   corresponding voice command). It starts off for every navigation; the exception is **Go there** on a
   member's card, which shares with that member's group while its switch is on. The hub acquires the group's
   relay session, resets the scheduler and starts an eight-hour maximum-duration timer.
3. Each navigation GPS fix reaches `LiveShareHub.onFix`. The hub checks the maximum duration, current
   connectivity, battery-saver setting and private zones, then asks `ShareSchedule` whether to send.
4. A due position is encrypted and published asynchronously to currently connected relays. Failed or
   offline sends are not queued. The rider's next eligible GPS fix can produce a later update.
5. Sending ends on rider action, arrival, navigation end, or eight hours. With **Keep sharing after
   navigation** on (the default), sharing with the group goes on as a timed share, with its notification
   and a Stop button. Ending the send lease does
   not itself remove received friends if a map/feed still owns the relay session.

The GPS subscription belongs to navigation and remains active through its foreground service while
the screen is off. Group sharing adds no independent background-location service. A private-zone fix
is never published; no delayed position is emitted after leaving the zone.

## Update cadence and payload

The scheduler consumes navigation fixes (normally up to one per second) and publishes at most once per
second. Its target interval adapts between 15 and 60 seconds:

| Condition | Target interval |
|---|---:|
| No relay connected, battery saver active, or speed at/below 10 km/h | 60 s |
| Speed at/above 90 km/h | 15 s |
| 10–90 km/h | Linear interpolation from 60 s to 15 s |
| Turn of at least 45 degrees from last published heading while above 10 km/h | 15 s |

Speed below 3 km/h sets the stopped flag. These are scheduling targets: a stale/missing GPS fix cannot
trigger a send, and network availability determines whether a relay accepts it.

The encrypted payload contains protocol version, throwaway sender public key, group nickname, strictly
increasing sequence number, send time, quantized latitude/longitude, speed bucket, heading sector and
stopped flag. Latitude/longitude are rounded to 1e-4 degree (about 11 m north/south); speed is a
10 km/h band; heading is one of 16 sectors. It contains neither route nor ride name.

## Protocol and trust boundaries

The group secret is 32 random bytes. `LiveGroupKeys` derives independent keys using HKDF-SHA256 with
salt `rideplan-live-v1`: a NIP-44 v2 conversation key and a topic key. Every sharing session creates
a throwaway Schnorr signing key, never the rider's Nostr identity key. Positions use ephemeral Nostr
kind 24711 events, with NIP-44 v2 encrypted content. NIP-59 gift wrapping is not used.

The relay topic is the first 16 bytes of HMAC(topic key, `topic` plus the 600-second time window).
The receiver subscribes to the current and previous windows, resubscribing at rollover; decryption
accepts the adjacent current/previous/next windows to tolerate clock-boundary delay. Relays see IP,
event time/size and topic, but not payload fields. Topic rotation limits cross-window correlation; it
does not hide network metadata.

Before a position is accepted, the codec checks event kind and signature, topic window, NIP-44 MAC,
payload version, event/payload sender-key match, timestamp (not older than five minutes or more than
two minutes in the future), coordinate/speed/heading bounds, and a strictly increasing sequence for
that sender. Echoes of this phone's throwaway key are ignored. Sequence replay state is per collector,
so positions received when nobody is listening are not later replayed from local storage.

The relay transport is not trusted with cleartext. The group secret is the trust boundary: anyone
holding the ride link fragment can decrypt that group's live messages. Leaving/removing the group
removes the local secret; it cannot revoke copies of the link already shared with others.

## Receiving, freshness and group interpretation

For a visible group ride, the feed subscribes to its topic and converts accepted events to
`FriendPosition`, stamped with local arrival time. `LatestPositions` keeps the newest position per
sender. `FriendsState` then applies UI policies: at most 64 friends; no older receive time replaces a
newer one; a friend becomes stale after two minutes and is hidden after fifteen minutes. A stopped
warning requires 150 seconds stopped and is suppressed when riders are within 250 m. A route-relative
gap over 2 km must persist for 30 seconds before a “fell behind” warning; it rearms below half that
gap, with repeat warnings throttled to ten minutes. Route snapping is limited to 500 m so a distant or
off-route point is not misleadingly projected onto the route. Markers refresh on a five-second UI
cadence.

These are presentation heuristics over sparse, quantized updates, not a safety service or proof of a
rider's exact current location. A missing relay, disconnected phone, sparse GPS or private zone can
make a marker stale.

## Sharing outside a ride (room sharing, #617, #722)

A rider can share their position with a ride's group without navigating, for a time they choose
(30 min, 1 hour, until tonight; 24 h at most), exactly or only the area. It needs the "Share my
position in groups" switch (the button is hidden when it is off), respects private zones and keeps no
history. Code: `live/RoomShare.kt`, `RoomShareUi.kt`, `androidApp/.../RoomShareService.kt`.

- **Entry point**: a button under the riders switch on the map of a ride with a group starts it (with
  the same explanation and start sheet as the ride page) or, while sharing with that group, stops it.
- **End reminder**: about 5 minutes before the end a notification offers **+1 hour**, which restarts
  from now and never goes past 23:59 or the 24 h cap. No reminder when less than 5 minutes are left;
  prolonging moves it, stopping or the end drops it.
- **Approximate members**: a member who shares only the area is drawn as a dashed circle of about
  5 km around the snapped point, labelled approximate, with no distance. There is no protocol change:
  an area position has no speed and both coordinates on a grid-cell centre.

## Failure and resource behavior

- No relay configured: no receive subscription and no sharing action.
- No relay connected: status shows offline; no publish queue is maintained.
- Relay disconnect: `LiveRelay` reconnects with exponential backoff and jitter, then resubscribes.
- Invalid, old, replayed or undecryptable event: discarded before reaching friend state.
- App navigation ends or hub scope is cancelled: timers and owned sockets are closed.
- Private zone: skip transmission, but keep the user's explicit share session active until stopped or
  automatically ended.

Relevant tests: `commonTest/.../live/SharePolicyTest.kt`, `FriendsStateTest.kt`, `RideGroupTest.kt`,
`androidHostTest/.../live/LivePositionsTest.kt` and `LiveShareHubTest.kt`.

## Code map

- `shared/src/commonMain/.../live/LiveShare.kt` — hub, group source and reference counting.
- `shared/src/commonMain/.../live/SharePolicy.kt` — cadence and send eligibility.
- `shared/src/commonMain/.../live/LivePositions.kt`, `PositionCodec.kt`, `LiveGroupKeys.kt` — wire and crypto.
- `shared/src/commonMain/.../live/FriendsState.kt`, `FriendsUi.kt` — freshness, warnings and map/list.
- `shared/src/commonMain/.../social/LiveRelay.kt` — relay sockets and event transport.
- `shared/src/commonMain/.../nav/NavigationSession.kt` — navigation fix and lifecycle integration.
- `docs/PRIVACY.md` — rider-facing privacy summary; `docs/social.md` — Nostr design history.

## Renewing the group link, and read-only follow links

- **Make new link** (`RideGroups.renew`, UI in `ride/RideGroupUi.kt`): only for the organiser, only with
  the Settings switch "Renew the group link" on. The confirmation sheet lists what happens; on
  confirm the old group is announced with `LiveShareHub.announceRenewal` (a `RenewedNoticeCodec`
  event on the old topic, best effort, same transport as every live message so the Tor/Nostr proxy
  rules of live sharing hold), then the key is replaced and the QR of the ride with the new key opens.
  A private-zone cut applies to that QR like to any share. Nothing renews by itself; "Ask me after
  each ride" only opens the same sheet after a ride the organiser rode.
- **Riders on the old link**: `LivePositions.renewed` becomes true when a genuine notice is heard and
  the group menu says to ask the organiser (`GroupEmptyNote.RENEWED`); with no notice and nobody heard
  for 10 minutes it says nobody has been seen for a while (`QUIET`).
- **Read-only follow links**: `LiveGroupKeys` derives a write key (HKDF info `member write key`) that
  members use to tag every position (`g`); the follow link keeps only the conversation and topic keys, so
  existing `f1` links still open and the web page needs no change. Members that no longer accept
  unsigned positions will drop what a follower makes. `PositionCodec.ACCEPT_UNSIGNED_POSITIONS` (true
  for one release, with a TODO) keeps positions from older apps. Bluetooth frames are not tagged (the
  frame is full, and a sender must be in radio range).
