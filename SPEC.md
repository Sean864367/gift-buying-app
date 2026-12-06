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

CI is the verification route (local Gradle is not viable in the build
sandbox: no JDK on PATH, Gradle daemon TCP blocked — same as Fernie Cam).

- Release run: https://github.com/Sean864367/gift-buying-app/actions/runs/47656506624
  — **conclusion: success**, `BUILD SUCCESSFUL in 43s`.
- Unit tests, verbatim from the run's report step:
  `UNIT TEST TOTALS: tests=17 failures=0 errors=0 skipped=0`
  (11 GiftStoreTest + 2 GiftDataTest + 4 MiniJsonTest.)
- APK inspected locally (downloaded from the release):
  `aapt dump badging` → `package: name='ca.seansarrasin.giftbuying'
  versionCode='1' versionName='1.0'`, `sdkVersion:'26'`,
  `targetSdkVersion:'35'`; `apksigner verify` → signature valid, signer
  SHA-256 `9e17e4e01a08835ab92a31347953305aae801a4dd411e371ffb9f866190e9e70`
  (dedicated Gift Buying keystore, JKS, repo secrets; local working copy
  in `build-logs/keystore/`, gitignored). APK 673,864 bytes.
- Published prerelease: tag `apk-v1-47656506624`, asset
  `gift-buying-v1.apk` —
  https://github.com/Sean864367/gift-buying-app/releases/download/apk-v1-47656506624/gift-buying-v1.apk
- Data branch raw URL verified live (HTTP 200):
  https://raw.githubusercontent.com/Sean864367/gift-buying-app/data/gift-data.json
  The repo is public, matching the Fernie Cam pipeline (anonymous raw
  fetches + release downloads from the phone require it).
- Build history: three failed runs preceded the green one — two compile
  errors (`GiftData` vs `GiftDataset`, `Locale.CA`), one contradictory
  price-format test expectation (Prices' doc examples disagreed with
  each other; the consistent zero-cents rule won, expectation and doc
  corrected, no logic change), and a signing failure from the JDK 25
  keytool's default PKCS12 store (its differing key password is not
  readable by AGP — keystore regenerated as JKS and verified locally
  before re-uploading the secrets).
- Unverified: on-device behaviour (install, rendering, actions) can only
  be confirmed once Sean installs the APK — no emulator is viable in the
  sandbox (same limitation as Fernie Cam vc1–vc4).

## v1.1 (versionCode 2, versionName 1.1) — back navigation rule, Dec 6, 2026

Sean's standing back-navigation rule (Dec 6, 2026): Android back inside
an app returns to the previous in-app screen; only at the root, where
back would leave the app, a confirmation prompt appears first.

- Person switching now records history in a pure-Kotlin `NavStack`
  (the person being left is pushed; re-tapping the current person
  records nothing). `MainActivity` extends `ComponentActivity`
  (androidx.activity 1.9.3) and registers an `OnBackPressedCallback`:
  back pops the most recently left person and shows them; with an empty
  stack (the root) back shows "Leave Gift Buying?" — Stay / Leave.
  Card menus are dialogs and still dismiss on back as before.
- Tests: 4 new `NavStackTest` cases (empty-stack root pop → null,
  push/pop returns the person left, same-person push is a no-op,
  reverse-visit-order pops), written before the implementation.
- Release run: https://github.com/Sean864367/gift-buying-app/actions/runs/47660849681
  — **conclusion: success**. Unit tests, verbatim from the run's report
  step: `UNIT TEST TOTALS: tests=21 failures=0 errors=0 skipped=0`
  (the v1 suite of 17 plus the 4 new NavStack tests).
- APK inspected locally (downloaded from the release):
  `aapt dump badging` → `package: name='ca.seansarrasin.giftbuying'
  versionCode='2' versionName='1.1'`; `apksigner verify` → signature
  valid, signer SHA-256
  `9e17e4e01a08835ab92a31347953305aae801a4dd411e371ffb9f866190e9e70`
  — identical to v1 (same keystore). APK 1,701,591 bytes.
- Published prerelease: tag `apk-v2-47660849681`, asset
  `gift-buying-v2.apk` —
  https://github.com/Sean864367/gift-buying-app/releases/download/apk-v2-47660849681/gift-buying-v2.apk
- Unverified: on-device back-gesture feel (person-to-person return and
  the root exit prompt) can only be confirmed once Sean installs the
  APK — no emulator is viable in the sandbox (same limitation as v1).
