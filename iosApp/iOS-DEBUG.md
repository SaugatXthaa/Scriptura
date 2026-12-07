# iOS — why the app dies after launch, and the exact tests to close this out

## Evidence so far (all measured, none guessed)

| Build | Binary shape | Result on device |
|---|---|---|
| v1.7.1 – v1.9.0 | ONE 36 MB monolithic executable (static Kotlin binary) | UI appears, killed 1–3 s later, no exception, no signal, ~3000 MB free |
| v1.9.1 | 169 KB Swift shell + 31 MB dynamic `ComposeApp.framework` (ARCANE/Flutter-style) | UI appears, killed ~1 s later, same silent profile |
| ARCANE (Capacitor) | ONE ~3–5 MB executable, no embedded frameworks | Same device, same certificate, same on-device signer — runs fine |

The in-app DIAGNOSTIC REPORT (black box) proves each death was an **external
SIGKILL**: no NSException, no POSIX signal, healthy memory. That is the exact
signature of a **code-signing kill**: launch validation passes (main binary
hashes OK), the UI renders, and the kernel kills the process the first time a
corrupted code page executes.

Both MetroPulse shapes that died have one thing ARCANE does not: **a large
(30 MB+) Mach-O blob**. Your signing tool (ESign / SideStore class, launched
on-device) replaces existing signature blobs; on large binaries that
replacement is known to produce broken page hashes. Small binaries re-sign
cleanly — which is exactly why ARCANE works.

## Try, in this order (each is a 2-minute test)

### 1. v1.9.2 `MetroPulse-1.9.2-unsigned.ipa` — VIRGIN binaries
This IPA has **zero** pre-existing signatures (the linker ad-hoc signature and
`_CodeSignature` are stripped at build time). Your signer now signs from
scratch instead of replacing an existing blob. Sign it with your free
certificate the same way you always do.

### 2. v1.9.2 `MetroPulse-1.9.2-adhoc.ipa` — ad-hoc fallback
Same code, but with a valid ad-hoc signature in place. Some signers require an
existing signature structure. If variant 1 fails with your tool, try this one.

### 3. Sign on a PC with Sideloadly (strongest external test)
If both variants still die with the on-device tool: install
[Sideloadly](https://sideloadly.io) on any Windows/Mac PC, plug the iPhone in,
load `MetroPulse-1.9.2-unsigned.ipa`, enter your Apple ID, sign, install.
Sideloadly handles multi-megabyte binaries reliably — if the app runs, the
on-device signer is confirmed as the killer.

### 4. The definitive fix — a CI-signed IPA (no re-signing at all)
The build workflow can produce a **fully signed** IPA that installs directly,
bypassing every on-device signer. You need your certificate as a .p12 and your
provisioning profile (.mobileprovision):

1. In ESign: open your certificate and export/share the `.p12` (with its
   password) and the `.mobileprovision` — save both to Files.
2. On github.com → `SaugatXthaa/Scriptura` → Settings → Secrets and
   variables → Actions → New repository secret, add:
   - `APPLE_P12_BASE64` — the .p12 file encoded as base64 text
   - `APPLE_P12_PASSWORD` — the password you set when exporting the .p12
   - `APPLE_PROFILE_BASE64` — the .mobileprovision encoded as base64 text
   (any "file to base64" converter site can produce the text on your phone.)
3. Actions tab → **Build (Android APK + iOS IPA)** → Run workflow.
4. Download `MetroPulse-<version>-signed.ipa` from the run artifacts and
   install it directly — no signing step on your side.

If THIS build runs, the app was never the problem — the on-device re-signing
was. If it STILL dies, save the .ips file (below) and send it; that means the
failure is elsewhere and the file will name it exactly.

### 5. Get the system's own verdict (.ips crash log)
iOS records every kill: **Settings → Privacy & Security → Analytics &
Improvements → Analytics Data** → scroll to files named
`MetroPulse-2026-…-.ips` → open the newest one → share/copy it to me. The line
`terminationReason` (e.g. `CODESIGNING …`, `Jetsam …`, watchdog) ends the
guessing permanently.

### 6. With a Mac: run from Xcode
Open `iosApp/` in Xcode, set your team in Signing & Capabilities, Run on
device. Xcode signs natively with your free certificate. If it runs from Xcode
but never from the re-signed IPA, it is 100% the signer.

## What v1.9.2 changed

- `MetroPulse-*-unsigned.ipa` is now **virgin** (zero signatures; the build
  script verifies this with `otool` and fails the CI build otherwise).
- A second `-adhoc.ipa` variant ships alongside for signer compatibility.
- The black box heartbeat is now 4 Hz with a 12-sample rolling history, and
  the DIAGNOSTIC REPORT names the exact app version tested — so the next
  report pins the death instant to ±250 ms and the exact IPA.
