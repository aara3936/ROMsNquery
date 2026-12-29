# ROMsNquery v5

![Release](https://img.shields.io/badge/Release-V5(SP10)-0284c7?style=flat-square)
![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-0284c7?style=flat-square)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20%26%20Material%203-4f46e5?style=flat-square)
![Integrity](https://img.shields.io/badge/Integrity-SHA--256%20Verified-10b981?style=flat-square)
![Safety](https://img.shields.io/badge/Safety-30%25%20Battery%20Gate-f59e0b?style=flat-square)
![Localization](https://img.shields.io/badge/Languages-EN%20%7C%20Urdu%20RTL%20%7C%20%E4%B8%AD%E6%96%87-6366f1?style=flat-square)
![Secrets](https://img.shields.io/badge/Secrets-Zero%20Hardcoded%20Keys-0f172a?style=flat-square)

**ROMsNquery v5** is a native Android software update and release portal app built with Kotlin, Jetpack Compose, and Material 3. It delivers a calm, accessible soft-glass experience with unified v5 schemas, English / Urdu (RTL) / Chinese localization, verified HTTPS downloads, offline release history, and strict privacy separation.

<p align="center">
  <img src="docs/assets/portal-overview.png" alt="ROMsNquery v5 soft-glass system update overview showing status cards and progress ring" width="100%" />
</p>

---

## What's New in v5

- **Unified V5(SP10) Versioning & Verified Signature** — External display version `V5(SP10)` (internal `versionCode 110`, schema `v5`), official SHA-256 signature `f6439402ab78d9613b3da41a7b98cf0218ec2b801afa84b530e381a77282e076`, redesigned 5-tab Developer Mode, smart AI Auto/Manual routing across 3 Gemini models, and built-in in-app Changelogs.
- **Instant Live Early Access & Two-Mode Closed Beta** — Toggling Early Access or Closed Beta opens live in `/user` immediately (decoupled from manual GitHub push). Supports Type A (Application-Gated with visual custom-field Form Builder, zero raw JSON) and Type B (Direct Release Gate).
- **PAT-Free Public Downloads** — Everyday update checks and downloads work with zero token configured; optional admin tokens apply strictly to write operations with a clear non-blocking Read-Only notice when unset.
- **True Remote Purge & Zero Residue** — Permanently removing a device, region, or manifest clears local drafts/cache/session residue, bumps `purgeEpoch`, syncs removal remotely when authorized, and keeps redacted Admin Purge Receipts.
- **Single-Flight Sync & Fail-Closed Security** — Consolidates overlapping background syncs with cancellation on tab switch/teardown, guards JSON against prototype-pollution keys and oversized payloads, enforces HTTPS + SHA-256 pre-publish gates, and exports a redacted v5 Diagnostic Bundle.
- **Multilingual, RTL & Calm Visuals** — Instant switching across **English**, **Urdu (RTL)**, and **Chinese**, optional battery-friendly ambient light adaptation (off by default), and a clear **Update Status → Device / Region Match → 30% Battery Gate → SHA-256 Integrity → Offline History** consumer flow.

---

## Feature Overview

### Release Channels

<p align="center">
  <img src="docs/assets/channels-flow.png" alt="ROMsNquery channel flow covering Stable, Early Access, and Closed Beta" width="100%" />
</p>

| Channel | Access Model | Description |
| :--- | :--- | :--- |
| **Stable** | Default | Automatically checked for verified public releases matched to your device and region. |
| **Early Access** | Open Opt-In | Available from the overflow menu whenever a verified Early Access build is open. |
| **Closed Beta** | 4-Stage Lifecycle | Supports **Open** access or **Application-Gated** rounds across `Draft / Open` → `Review & Select` → `Published` → `Paused / Archived`. |

### Safety, Integrity & Offline Support

<p align="center">
  <img src="docs/assets/release-history.png" alt="Offline release history timeline with SHA-256 verification shield and 30 percent battery gauge" width="100%" />
</p>

- **SHA-256 Checksum Verification** — Verifies download integrity automatically and blocks missing, non-HTTPS, zero-byte, or unverified packages.
- **30% Battery Safety Check** — Clearly flags battery readiness and prevents risky installs below 30%.
- **Offline Release History** — Keeps saved release notes, metadata, and download records accessible offline or when rate-limited.
- **Resumable Downloads & Mirror Failover** — Supports pause/resume downloads with storage checks and automatic fallback handling.
- **Release Portal Metrics** — Static release portal under `docs/` displays live GitHub Releases metadata, per-asset download counts, SHA-256 copy controls, and a clearly labeled estimated adoption indicator with safe cached fallback.

---

## User Portal vs. Developer Mode

ROMsNquery keeps everyday user controls strictly separated from protected maintainer workflows:

| Capability | User Portal | Developer Mode (Locked) |
| :--- | :--- | :--- |
| Check & download Stable updates | Yes | Yes |
| Optional Early Access & Closed Beta menu | Yes (when open) | Yes (full controls) |
| EN / Urdu (RTL) / Chinese language switch | Yes | Yes |
| Friendly status messages & 30% battery gate | Yes | Yes |
| Offline release history & SHA-256 checks | Yes | Yes |
| Devices & Files management + Deleted / Restore | Hidden | Yes |
| 4-stage Beta Lifecycle & configurable signup form | Hidden | Yes |
| Dry-Run Diff Preview & Leak Check before push | Hidden | Yes |
| Masked Live Logs & Root Cause diagnostics | **Never shown** | Yes |

---

## Setup & Local Build

### Prerequisites
- **Android Device / Emulator**: Android 7.0 (API 24) or higher
- **Toolchain**: Android Studio with JDK 17+

### Build & Test Commands

```bash
# Build debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew testDebugUnitTest
```

Open the project folder in Android Studio, let Gradle sync finish, and run on a device or emulator. Optional maintainer settings and any optional user-supplied API keys remain strictly local and encrypted on-device and are never stored in the repository.

---

## GitHub Pages Release Portal

A responsive, lightweight, soft-glass **v5** release portal lives under `docs/` with automatic deployment via `.github/workflows/pages.yml`.

- Fetches latest public release metadata (tag, date, asset size, SHA-256, release notes, and cumulative downloads) from the GitHub Releases API when hosted on GitHub Pages.
- Automatically clears legacy browser cache keys and falls back cleanly to static cached metadata (`docs/data/latest.json`) when offline, running locally, or rate-limited.
- Requires zero personal access tokens or hardcoded credentials.

To enable deployment, open repository **Settings → Pages**, set **Source** to **GitHub Actions**, and run the **Deploy GitHub Pages** workflow (or push changes under `docs/`).

---

## Screenshots

| Portal Overview | Release Channels | Offline History & Safety |
| :---: | :---: | :---: |
| <img src="docs/assets/portal-overview.png" alt="Portal overview screenshot" width="280" /> | <img src="docs/assets/channels-flow.png" alt="Release channels screenshot" width="280" /> | <img src="docs/assets/release-history.png" alt="Offline history and safety screenshot" width="280" /> |

---

## Privacy & Security

- No hardcoded API keys, personal access tokens, private repository URLs, internal backend paths, or personal contact details are committed in source or documentation.
- Consumer update views automatically sanitize error text and never display raw responses, headers, or internal paths.
- Diagnostics inside protected Developer Mode automatically redact tokens, credentials, emails, private repo URLs, and sensitive identifiers.
