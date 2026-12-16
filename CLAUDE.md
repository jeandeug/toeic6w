# toeic6w

A personal 6-week TOEIC study app (Galaxy phone). Plan: 2026-12-16 to 2027-01-29 around fixed commitments (work 12/29–1/8 = 1h days), exam 2027-01-31.

## How updates reach the phone
- The installed app loads `index.html` and `plan.json` from this repo's `main` branch
  (raw.githubusercontent.com) on every open, and `plan.json` every ~3 hours in the background.
- So: edit `src/page.html` (or `src/extra.json`), run `bash scripts/publish.sh`, commit, push. No reinstall.
- Check records live only on the phone; never ship anything that clears them.
- `src/extra.json`: `banner` (one line shown at the top of the notification), `limitMin` (screen-time goal).

## When a reinstall is needed
Only changes under `android/` (notification behaviour, permissions). Build with `scripts/build_apk.sh`.
The signing key must be the same as the installed app's; it is stored base64 in the private
artifact database of https://claude.ai/artifact/H1TW2TXAQdun96UKfpivPi (collection `build`, doc `keystore`).
Raise `VERSION_CODE` each time.

## Keep out of this public repo
The owner's name or any personal details, and the keystore.

## Writing for the owner
Korean UI, 14px base type, everything visible at a glance; the owner dislikes extra steps.
