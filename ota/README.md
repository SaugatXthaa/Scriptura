# MetroPulse In-App OTA — Content Channel

This folder is the **live content channel** for the MetroPulse In-App OTA
system. It is served publicly through GitHub Raw and cache-busted on every
request, so pushing a change here updates every installed device **without an
app release** (no APK reinstall, no .ipa reinstall, LiveContainer guests
included).

- Manifest: `https://raw.githubusercontent.com/SaugatXthaa/Scriptura/main/ota/manifest.json`
- Bundle:   `https://raw.githubusercontent.com/SaugatXthaa/Scriptura/main/ota/bundle_v3.json`

## How to ship a content update

1. Create `bundle_vN.json` with the fields below (all optional except `version`).
2. Point `manifest.json` at it: bump `version` to N and set `bundleUrl`.
3. Commit + push to `main`. Devices pick it up on their next check
   (15 s after launch, or via Settings → Live Content Updates → Check for
   Updates).

## `manifest.json`

| Field | Meaning |
| --- | --- |
| `version` | Newest bundle version. Apps install it when it exceeds their installed version. |
| `minSupportedAppVersion` | Minimum app OTA schema; bundles requiring a newer binary are refused. |
| `releaseNotes` | Shown in the in-app banner / settings card. |
| `bundleUrl` | Absolute URL of the bundle JSON. |

## `bundle_vN.json` (`AppConfigBundle`)

| Field | Meaning | Identity value (exact v1.48.0 behavior) |
| --- | --- | --- |
| `version` | Bundle version; must be ≥ the manifest's `version`. | — |
| `strumDelayMs` | Global strum gap in ms. `0` = per-instrument gaps (guitar 40, bass 50, ukulele 35, piano 30). | `0` |
| `animationDurationMs` | Chord-change glide duration (Motion.GLIDE_MS). | `340` |
| `stringDecay` | Sustain/decay shape; mapped relative to the built-in curve. | `0.996` |
| `primaryAccentHex` | Chord library / diagram accent, `#RRGGBB`. | `#0FD88A` |
| `chordsJson` | Remote chord library: an object keyed by instrument (`guitar`, `bass`, `ukulele`, `piano`), each a JSON array in the **exact same format as the bundled `chords/chords_<instrument>.json` files**. Instruments missing from the payload keep their bundled chords. `""` = bundled library stays active. | `""` |

The checked-in `bundle_v3.json` ships the identity values on purpose — it
exercises the full download → validate → atomic-persist → hot-apply path on
every platform while changing nothing users can see or hear. Real content
updates only need new values in a new bundle.

## Update-surfacing rules (enforced in the app since v1.51.0)

1. **Content parity**: `AppConfigBundle.DEFAULT` (embedded) must carry the
   SAME version as this channel's `manifest.json`. Bump both together —
   otherwise every fresh install announces an update that changes nothing.
2. **Content-equality guard**: the app fetches the bundle BEFORE announcing
   "Update available" and compares its actual content (strum delay,
   animation, decay, accent, chord library) against the running bundle. A
   re-published identity bundle is reported as "up to date", never nagged.
3. **Features & fixes ship as APP BUILDS, not content**: new features and
   bug fixes always arrive through the app-build updater (GitHub releases →
   "App Updates" / the unified Settings card). The content channel is for
   data only. The Settings card's single "Check for Updates" button checks
   both channels in parallel and says exactly which one has something.

## Safety guarantees (enforced in `composeApp/src/.../ota/`)

- Payloads are decoded **and sanitized before** anything touches disk.
- Disk writes are atomic (Android `.tmp` + rename + fsync; iOS
  `atomically = true`), so an interrupted download never corrupts the
  active bundle.
- Any read error at startup falls back to the embedded defaults; a failed
  check never throws into the UI.
- All storage lives in the app sandbox: `filesDir` + SharedPreferences on
  Android, `NSDocumentDirectory` + `NSUserDefaults` on iOS — safe for
  sideloaded IPAs and LiveContainer guest sessions.
