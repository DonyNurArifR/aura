# AURA 2.1.1 (draft, not published)

Drawn from the merged pull requests and commits after `v2.1.0`. "check" marks a claim I could not verify here. Edit before use.

## Android

- Version 2.1.1 (versionCode 17): a Play Store preparation release. No new user feature in the app itself (check: `git diff v2.1.0 main -- app/src/main` touches 9 files; the listed code changes are a lint cleanup, a faster markdown parse that renders the same text, and a demo-only scripted-reply change that does not ship in the live app).
- **The default app icon changes** to the memory orb (icon 15). Installs made from GitHub before this release (version 16 or earlier) show the new icon after updating, unless you picked another icon in Settings > App icon. (check: this depends on pull request "icon-15-default" being merged; iOS keeps icon 01 as its default.)
- Privacy text: `PRIVACY.md` now says model downloads may be redirected by Hugging Face to its own file servers, and that AURA has no accounts.
- Tested on an arm64 emulator (Android 13) only. Not tested on a real phone (check).

## Desktop (macOS, Windows, Linux)

- New: an update check, **off until you turn it on** in Settings. When on, it asks GitHub once at most every 24 hours for the latest release and shows it. It sends only a User-Agent with the app version.
- Download and install of an update is built but **switched off**: it stays unavailable until a signing key is configured ("Install isn't available yet: no signing key is configured."). Updates are verified with an Ed25519 signature before anything is installed.
- The macOS install path is built; Windows and Linux install paths are compiled but off (check: not tested on those systems).
- A release that carries desktop installers must have the desktop version equal to its tag, or the app will keep offering that release (see `docs/RELEASE_CHECKLIST.md`).

## Testing and project

- Device tests: the demo suite passed 30 of 30 consecutive runs on an emulator. A test that downloads voice models now runs only on request.
- Docs: readiness script and reports for Play Store preparation.

## Known limits (keep in the notes)

- Web search and page reading (added in 2.1.0) has not been tried with a real search address, a real website, a real phone, or a real model (check).
- The Play Store listing art is a placeholder until the logo is chosen.
