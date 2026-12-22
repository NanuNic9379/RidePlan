# NIP draft: ride event (provisional kind 30455)

Draft for issue #192. **Not submitted anywhere.** It lives in this repository until the owner decides
whether to open a pull request on `nostr-protocol/nips`. It is written from the RidePlan code
(`shared/.../social/RideEvent.kt`, `RideUpdates.kt`) and follows the layout of the NIPs repository
(title, `draft` `optional`, short rules, a tag table, examples). Where this text describes ratings,
comments and reports, those parts are implemented in RidePlan pull requests that may not be released
yet (#701 reports, #705 ratings and comments); they are marked below.

RidePlan is "source available" under the PolyForm Noncommercial licence, not open source. The event
format described here is free for anyone to implement.

---

NIP-XX
======

Motorcycle ride route
---------------------

`draft` `optional`

This NIP defines an addressable event, provisionally `kind:30455`, that publishes a planned ride
(a route with stops) so that clients can list it, search it by area and open it.

## Ride event

```jsonc
{
  "kind": 30455,
  "pubkey": "<author>",
  "created_at": 1766400000,
  "tags": [
    ["d", "<ride id>"],
    ["title", "Sunday loop"],
    ["summary", "Coffee at the pass"],
    ["distance", "182.4"],
    ["t", "motorcycle"],
    ["t", "rideplan"],
    ["g", "u0n"],
    ["g", "u0n2"]
  ],
  "content": "https://nanunic9379.github.io/RidePlan/r/#<payload>"
}
```

### Tags

| Tag | Required | Value |
| --- | --- | --- |
| `d` | yes | Ride id: 1 to 64 characters, stable for the ride (RidePlan uses 12 lowercase hex characters). |
| `title` | no | Name of the ride, control characters replaced by spaces, trimmed, at most 120 characters. Omitted when empty. |
| `summary` | no | Free text from the author, same cleaning, at most 2000 characters. Omitted when empty. |
| `distance` | yes | Length of the published line in kilometres, decimal point, one decimal (`"182.4"`). |
| `t` | yes | `motorcycle` and `rideplan`. |
| `g` | yes | Geohash cells the ride crosses, see below. Repeated. |

Clients MUST ignore tags they do not know.

### Content

`content` is a link that carries the route. The reference implementation uses its own link
(`https://nanunic9379.github.io/RidePlan/r/#<payload>`), because a link is already how RidePlan moves
rides through QR codes and messengers, and any Nostr client shows it as something that opens.

- `payload` is Base64 URL-safe without padding, of UTF-8 text made of fields separated by `\n`.
- Field 0 is the format version, `1`. Parsers MUST reject another version.
- Fields 1 to 5 are always present: name, route options, stops (Google encoded polyline, precision 5),
  stop names (separated by U+001F), recorded track (encoded polyline, precision 5; empty when the
  route is recalculated from the stops).
- Later fields are optional and older readers ignore them: stop kinds, stop plans, the ride version
  (see below), overnight stops, daily cap, planned date, areas to avoid, the author's computed length,
  alternative variants. The full field list is in `RideLink.kt`.
- A calculated route carries only the stops; the receiving app computes the road again with its own
  routing data. A track is simplified to at most 150 points.
- The field that holds a *ride group* secret (a key for live positions among friends) is never put
  in an event, and a reader MUST discard it if present.

The content is not the GPX: a long GPX is hundreds of KB, while relays commonly accept 16 to 128 KB
per message. A future revision may add a URL and SHA-256 of a full track with `imeta` (NIP-92).

Clients that do not understand the payload still show a working link.

### Size limit

An unsigned event (kind, tags, content, JSON-escaped) plus 300 bytes for `id`, `pubkey`, `created_at`
and `sig` MUST NOT exceed **12 KiB** (12288 bytes). This stays below the 16 KiB per-message example
in NIP-11. A publisher refuses to publish a bigger ride; a receiver rejects a bigger event.

### Geohash tags (`g`)

The line is walked at 5 km steps; each point is encoded as a standard geohash.

- **Precision 4** (about 40 x 20 km): one `g` per distinct cell crossed.
- **Precision 3** (about 150 km): one `g` per distinct cell, at most **24**.
- Precision 4 cells are published only when there are **at most 48**. A very long trip carries only
  precision 3.

Relays match tags exactly, so a client searches an area by asking for the cells of the visible map at
one precision: `{"kinds":[30455],"#g":["u0n2","u0n3"]}`. The start and the end are never tagged
separately.

### Versions and replacement

The kind is addressable (NIP-01): for the same `pubkey` and `d`, relays keep the newest event, so a
new version replaces the old one.

Inside the link (field 8) a ride has a version: `rideId`, `number` (1, 2, 3, …), `updatedAt` (seconds)
and an optional `note` of at most 140 characters ("landslide on the SP12, route changed"). `rideId`
MUST equal the `d` tag.

A client that follows a ride (by `naddr`, NIP-19) accepts an event only when:

1. `kind` is the ride kind and `pubkey` and `d` are those of the address (only the author can publish
   a new version of their ride);
2. `id` and `sig` are valid;
3. the link decodes and its `rideId` equals `d`.

Among several valid events the highest version `number` wins, then the newest `created_at`. A
version that is not newer than the stored one is ignored, which protects against relays that return
an old copy.

### Privacy

The event is built from what the author is ready to share: private zones and trimmed start and end
are already applied, in the same way as for a GPX file or a QR code. The event carries no time of the
ride, only the `created_at` every event has and, when the author planned one, the planned day inside
the link. Publishing is public, copied to several relays and cannot be really deleted; a NIP-09
deletion request is honoured by most relays but not all. A client SHOULD say so before publishing.

## Related events

These use existing NIPs and are not new kinds. All point at the ride by its address
`30455:<author pubkey>:<d>`.

### Rating: NIP-25 reaction, kind 7 (RidePlan PR #705)

```jsonc
{
  "kind": 7,
  "content": "+",
  "tags": [
    ["a", "30455:<author>:<d>"],
    ["p", "<author>"],
    ["k", "30455"],
    ["rating", "4"],
    ["rt", "nice_road"],
    ["rt", "views"],
    ["t", "rideplan"]
  ]
}
```

- `rating`: integer 1 to 5. `content` is `+` for 3 or more, `-` for 1 or 2, so a generic client shows
  a like or a dislike.
- `rt` (zero or more): labels from a closed list: `nice_road`, `views`, `good_surface`,
  `light_traffic`, `beginner`, `challenging`, `avoid_wet`. Unknown labels are ignored.
- Counting: one vote per pubkey, the newest `created_at` (ties go to the larger id). A rating by the
  ride's own author is ignored. Events above 2 KiB are ignored.
- The network cannot verify that the rater rode the route; clients show ratings from followed people first.
- Query: `{"kinds":[7],"#a":["30455:<author>:<d>"]}`.

### Comment: NIP-22, kind 1111 (RidePlan PR #705)

The ride is the root scope. The list is flat, so the parent tags repeat the root.

```jsonc
{
  "kind": 1111,
  "content": "Beautiful, but the last 5 km are gravel.",
  "tags": [
    ["A", "30455:<author>:<d>"],
    ["K", "30455"],
    ["P", "<author>"],
    ["a", "30455:<author>:<d>"],
    ["k", "30455"],
    ["p", "<author>"],
    ["t", "rideplan"]
  ]
}
```

Plain text, at most 500 characters and 4 KiB per event. A reader ignores events with an `e` or `E`
tag (replies to other comments are not shown). Query: `{"kinds":[1111],"#A":["30455:<author>:<d>"]}`.
Deleting your own comment is a NIP-09 request (kind 5).

### Report: NIP-56, kind 1984 (RidePlan PR #701)

```jsonc
{
  "kind": 1984,
  "content": "",
  "tags": [
    ["a", "30455:<author>:<d>", "other"],
    ["p", "<author>"]
  ]
}
```

A report of a single comment or rating uses an `e` tag with the report type as its third entry. The
report types used are `spam`, `profanity` and `other`; for the two "other" cases `content` holds
`false-or-dangerous` or `private-place-or-personal-data`. A client MAY hide content that a number of
people the user follows have reported; RidePlan hides it at 3 different reporters among the user's
follows (NIP-02), never counting the author, and shows a placeholder that can be opened. Muting a
person is local to the phone.

## Kind number

`30455` is **provisional**. It was chosen because it sits in the addressable range (30000 to 39999),
is not listed in the NIPs repository at the time of writing (December 2026) and is next to RidePlan's
other addressable kind, `30456` (photo spot, not part of this draft). It is not registered and could
collide with another application.

If a NIP is merged and assigned a different number:

1. **Readers accept both** kinds for one release at least. The kind is the only difference; tags and
   content do not change.
2. **Writers publish the new kind** and, for a transition period, republish the rides that have
   followers under the old kind too. The `d` tag stays the same, but the address changes
   (`<kind>:<pubkey>:<d>`), so `naddr` links to the old kind keep working only while readers accept it.
3. Ratings and comments point at the address with the old kind. Readers query both coordinates and
   merge; new ratings and comments use the new coordinate and the new `K`/`k`/`k` value.
4. After the transition the old kind is no longer written. Old events may stay on relays and are
   ignored when the app drops support.

If no NIP is accepted, `30455` stays as the application's own kind and this document stays here as
its specification.

## Open questions

- Whether `content` should instead be a neutral format (GPX 1.1 reduced to a polyline, or GeoJSON)
  with the RidePlan link as an additional `r` tag; a neutral format makes other clients able to draw
  the route, at the cost of bigger events.
- A standard tag for ride versions that does not require decoding `content`.
- Whether the rating labels belong in this NIP or in a separate one.
