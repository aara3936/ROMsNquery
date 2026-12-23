# ROMsNquery

![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-0284c7?style=flat-square)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20%26%20Material%203-4f46e5?style=flat-square)
![Integrity](https://img.shields.io/badge/Integrity-SHA--256%20Verified-10b981?style=flat-square)
![Safety](https://img.shields.io/badge/Safety-30%25%20Battery%20Gate-f59e0b?style=flat-square)
![Secrets](https://img.shields.io/badge/Secrets-Zero%20Hardcoded%20Keys-0f172a?style=flat-square)

**ROMsNquery** is a native Android software update and release portal app crafted with Kotlin, Jetpack Compose, and Material 3. It pairs a calm, soft-glass, touch-reactive interface with strict privacy separation, verified package delivery, offline release history, and flexible channel management across Stable, Early Access, and Closed Beta.

<p align="center">
  <img src="docs/assets/portal-overview.png" alt="ROMsNquery soft-glass system update overview showing status cards and progress ring" width="100%" />
</p>

---

## Feature Overview

### Release Channels

<p align="center">
  <img src="docs/assets/channels-flow.png" alt="ROMsNquery channel flow covering Stable, Early Access, and Closed Beta" width="100%" />
</p>

| Channel | Access Model | Description |
| :--- | :--- | :--- |
| **Stable** | Default | Automatically checked for verified public releases matched to your device and region. |
| **Early Access** | Open Opt-In | Available from the overflow menu whenever a verified Early Access build is open—no application required. |
| **Closed Beta** | Open CB or Application-Gated | Supports direct **Open CB** access or **Application-Gated** approval with a configurable in-app signup form (*Pending*, *Approved*, *Rejected*, *Revoked*). |

### Safety, Integrity & Offline Support

<p align="center">
  <img src="docs/assets/release-history.png" alt="Offline release history timeline with SHA-256 verification shield and 30 percent battery gauge" width="100%" />
</p>

- **SHA-256 Checksum Verification** — Verifies download integrity automatically and blocks missing, non-HTTPS, zero-byte, or unverified packages.
- **30% Battery Safety Check** — Alerts users clearly and prevents risky installs whenever battery charge falls below 30%.
- **Offline Release History** — Keeps cached release notes, metadata, and download history accessible offline or when network requests are rate-limited.
- **Resumable Downloads & Mirror Failover** — Supports pause/resume downloads with storage checks and automatic fallback mirrors.
- **Live Light-Sensing UI** — Soft-glass rounded surfaces with pointer/touch-reactive lighting, dark/light theme support, and reduced-motion accessibility.
- **Release Portal Metrics** — Static release portal under `docs/` displays live GitHub Releases metadata, per-asset download counts, SHA-256 copy controls, and a clearly labeled estimated adoption indicator with safe cached fallback.

---

## User Portal vs. Developer Mode

ROMsNquery keeps everyday user controls strictly separated from protected maintainer workflows:

| Capability | User Portal | Developer Mode (Locked) |
| :--- | :--- | :--- |
| Check & download Stable updates | Yes | Yes |
| Optional Early Access & Closed Beta menu | Yes (when open) | Yes (full controls) |
| Friendly status messages & 30% battery warning | Yes | Yes |
| Offline release history & SHA-256 checks | Yes | Yes |
| Devices & Files management + Deleted / Restore | Hidden | Yes |
| Beta Access (Open CB / Closed CB, applications, form schema) | Hidden | Yes |
| Separate channel publish/unpublish controls | Hidden | Yes |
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

A responsive, soft-glass release portal lives under `docs/` with automatic deployment via `.github/workflows/pages.yml`.

- Fetches latest public release metadata (tag, date, asset size, SHA-256, release notes, and cumulative downloads) from the GitHub Releases API when hosted on GitHub Pages.
- Falls back cleanly to static cached metadata (`docs/data/latest.json`) when offline, running locally, or rate-limited.
- Requires zero personal access tokens or hardcoded credentials.

To enable deployment, open repository **Settings → Pages**, set **Source** to **GitHub Actions**, and run the **Deploy GitHub Pages** workflow (or push changes under `docs/`).

---

## Screenshots

| Portal Overview | Release Channels | Offline History & Safety |
| :---: | :---: | :---: |
| <img src="docs/assets/portal-overview.png" alt="Portal overview screenshot" width="280" /> | <img src="docs/assets/channels-flow.png" alt="Release channels screenshot" width="280" /> | <img src="docs/assets/release-history.png" alt="Offline history and safety screenshot" width="280" /> |

---

## Privacy & Security

- No hardcoded Gemini API keys, personal access tokens, private repository URLs, or personal contact details are committed in source or documentation.
- Consumer update views never display raw responses, headers, or internal backend paths.
- Diagnostics inside protected Developer Mode automatically redact tokens, credentials, and sensitive identifiers.
