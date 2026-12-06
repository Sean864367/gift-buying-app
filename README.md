# Gift Buying (Android)

Native Android companion to Sean's Gift Buying dashboard (the Space is
canonical). Browse all 8 people's gift rows — photo, price (CAD), retailer,
status — and act on cards from the phone: shortlist, mark bought, back to
idea, snooze 3 days, already has it, delete, move to another person, and
swap in a similar reserve idea.

- **Data:** the app downloads `gift-data.json` from this repo's `data`
  branch at launch (fallback: last download, then the bundled copy).
  Exported from the Space by `scripts/export_data.py`.
- **Actions are local to the phone** (v1): they persist as an op log
  re-applied over each refreshed dataset. Two-way sync back into the
  Space would need a shared backend — not built.
- **Builds:** GitHub Actions (`.github/workflows/android-release.yml`,
  manual dispatch) runs the unit tests and publishes a signed release
  APK as a GitHub prerelease asset. Signing uses a dedicated keystore
  held in repo secrets (local working copy in `build-logs/keystore/`,
  gitignored).

See SPEC.md for the full spec and verification record.
