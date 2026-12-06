# Gift Buying — Android app spec

Native Android port of the Gift Buying Space (artifact slug `gift-buying`).
The Space is canonical; this app is its mobile companion. Pipeline follows
the Fernie Cam app: Kotlin, GitHub Actions release build (manual dispatch),
signed APK published as a GitHub prerelease asset, CI as the verification
route (local Gradle is not viable in the build sandbox — no JDK on PATH
and the Gradle daemon's TCP channel is blocked there).

## v1 (versionCode 1, versionName 1.0)

- Package `ca.seansarrasin.giftbuying`, minSdk 26, targetSdk 35.
- Single activity, person chips across the top (Sean first), the person's
  taste note under the chips when present, a 2-column card grid: photo,
  name, CAD price (with "was" price when higher), retailer, status chip
  (Idea / Shortlisted / Bought).
- Tap a card → its product page in the browser. Long-press or ⋯ → action
  menu, matching the Space: Save/Shortlist, Mark bought, Back to idea,
  Snooze (3 days, auto-return), Already has it, Move to…, Similar, Delete.
- Cards whose photo cannot load show a clean initial-letter tile, never a
  broken-image icon.

### Data

- `scripts/export_data.py` reshapes the Space's `listgifts` output into
  `gift-data.json`, committed to the `data` branch and bundled in assets.
  Exported 2026-12-06: 8 people, 120 visible cards, 3 taste notes.
- Launch flow: fetch
  `https://raw.githubusercontent.com/Sean864367/gift-buying-app/data/gift-data.json`
  (cache-busted) → on failure use the last downloaded copy → else the
  bundled copy. A ↻ button re-fetches manually.
- **Export gaps (Space-side, not app bugs):** the Space's read actions do
  not expose the reserve pool or snoozed cards, so both export empty
  (already-has was also empty at export time). On-device promotion and
  the local Similar pool therefore start empty; cards moved into a full
  row still park in that person's local reserve and promote from there.
- **Images:** all 120 cards carry the Space's `image_key` (its stored or
  bundled photo) but `image_url` is null for every card — the Space's
  photos are not publicly fetchable URLs, so on the phone every card
  renders the initial-letter tile in v1. Promotion still treats an
  `image_key` as "has a photo", matching the Space's rule. If the Space
  later publishes fetchable image URLs, the app picks them up from the
  data file with no code change (the loader is fully wired and tested
  against the URL path in code review; it simply has no URLs to fetch
  in the current export).

### Local actions (the overlay)

- Every action appends a `GiftOp` (set_status / remove / snooze / move /
  swap) to a log persisted in SharedPreferences; the screen state is
  always `GiftStore.apply(dataset, ops, now)`. A data refresh swaps the
  dataset and re-applies the ops, so on-phone actions survive refreshes.
- Promotion (Space parity): when a card leaves a row, the first reserve
  candidate WITH a photo promotes. Move into a full 20-card row parks
  the card at the TOP of the target's reserve pool (next promoted).
  Snooze returns go into the row if it has room, else to reserve top.
  Similar (local) offers same-kind reserve candidates; a pick swaps into
  the exact slot with status reset to "idea".
- **Known v1 limitation:** actions are local to the phone only. They do
  NOT sync back into the Space; two-way sync would need a shared
  backend and is deliberately not built.

### Tests

JUnit4, written before the implementation, Fernie-style:
`GiftStoreTest` (promotion picks the first photo-bearing reserve;
promotion skipped when no reserve has a photo; move into a full row
parks at reserve top and is next promoted; move into a row with room
lands as idea with status reset; snooze hides then returns after 3 days
— to reserve top when the row refilled, into the row when there is room;
overlay re-application after a refresh preserves a bought status and a
move; swap takes the exact slot; already-has is recorded; similar
candidates are same-kind reserves; op-log JSON round-trip),
`GiftDataTest` (export shape parsing, photo rule, CAD price formatting),
`MiniJsonTest` (parser/writer correctness and malformed-input rejection).

### Verification

<!-- Filled in from the CI release run after dispatch. -->
