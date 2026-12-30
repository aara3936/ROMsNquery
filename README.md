# NextOS (Rebrand the OTA forge) 

![Release](https://img.shields.io/badge/Release-1.1.0--canary.1%20(112)-18181b?style=flat-square)
![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-0284c7?style=flat-square)
![UI](https://img.shields.io/badge/UI-Clean%20OS%20%26%20Compose-2563eb?style=flat-square)
![Integrity](https://img.shields.io/badge/Integrity-SHA--256%20Verified-10b981?style=flat-square)
![Localization](https://img.shields.io/badge/Languages-EN%20%7C%20Urdu%20RTL%20%7C%20%E4%B8%AD%E6%96%87-38bdf8?style=flat-square)

**NextOS ** is a Clean OS Android system updater and developer release studio built with Kotlin, Jetpack Compose, and Material 3 — powered by a centralized `nextos.config.json` manifest, clean device/region registry, and hardened integrity checks.

<p align="center">
  <img src="docs/assets/portal-overview.png" alt="NextOS v5 system update overview showing status cards and progress ring" width="100%" />
</p>

---

## What's New in NextOS 1.1.0-canary.1

- **NextOS Build 112 Clean Launch** — Full platform migration to NextOS branding, `nextos://config` deep links, `nextos.*` schemas, and encrypted `nextos_prefs` storage.
- **Clean OS Rebrand & Theme Overhaul** — Custom geometric adaptive launcher icon, obsidian-cobalt dark & alabaster-cobalt light palettes, Space Grotesk display typography with Inter body and JetBrains Mono hashes, and refreshed Entry / System Update / Developer Studio views.
- **Clean Slate Registry** — Removed all legacy device and region JSON presets so `releases/registry.json` and `releases/applications.json` start clean with only your own targets.
- **Hardened Security Posture** — AES-GCM Keystore token protection (`nextos_pat_aes_key`), updated Android backup exclusions (`nextos_prefs`), HTTPS-only package downloads, strict SHA-256 digest enforcement, 30% battery floor, and fail-closed publish gates.
- **About NextOS Panel** — Built-in **About NextOS** dialog from the Entry Hub and User Portal menu displaying Build `112`, verified SHA-256 signature (`f6439402ab78d9613b3da41a7b98cf0218ec2b801afa84b530e381a77282e076`), security checklist, and one-tap summary copy.
- **5-Tab Developer Studio & Smart AI Mode** — Streamlined **Releases**, **Devices**, **Beta**, **Check**, and **Hub** workspace with the official Gemini endpoint by default and **Gemini 3.5 Flashlight** (default), **Gemini 4 Hydrogen**, and **Gemini 4 Helium** with Auto/Manual routing.

### NextOS vs. Legacy (OTA Forge)

| Area | NextOS (Build 112) | Legacy |
| :--- | :--- | :--- |
| **Identity & UI** | Clean OS cobalt palettes, Space Grotesk, adaptive N icon | Earlier soft-glass theme |
| **Security & Storage** | `nextos_prefs`, `nextos_pat_aes_key`, strict backup rules | Legacy preferences & rules |
| **Links & Schemas** | `nextos://config` & `nextos.*` schemas | Legacy schema naming |
| **Workspace** | 5 tabs, About panel & clean device slate | 7 top pills & preloaded devices |
| **AI Studio** | Official endpoint default, 3 models, Auto/Manual | Manual URL & forced fallback |

---

## Feature Overview

### Release Channels

<p align="center">
  <img src="docs/assets/channels-flow.png" alt="NextOS channel flow covering Stable, Early Access, and Closed Beta" width="100%" />
</p>

| Channel | Access Model | Description |
| :--- | :--- | :--- |
| **Stable** | Default | Automatically checked for verified public releases matched to your device and region. |
| **Early Access** | Open Opt-In | Available from the overflow menu whenever a verified Early Access build is open. |
| **Closed Beta** | 4-Stage Lifecycle | Supports **Type B (Direct)** or **Type A (Application-Gated)** rounds with visual custom-field Form Builder. |

### Safety, Integrity & Offline Support

<p align="center">
  <img src="docs/assets/release-history.png" alt="Offline release history timeline with SHA-256 verification shield and 30 percent battery gauge" width="100%" />
</p>

- **SHA-256 Checksum Verification** — Verifies download integrity automatically and blocks missing, non-HTTPS, zero-byte, or unverified packages.
- **30% Battery Safety & Wi-Fi-Only Guards** — Clearly flags battery readiness, free storage, and optional Wi-Fi-only download restrictions.
- **Battery-Aware Scheduling** — Optional 6h / 12h / 24h background update checks via lightweight `JobScheduler`.
- **Offline Release History** — Keeps saved release notes, metadata, and download records accessible offline or when rate-limited.

---

## System Update vs. Developer Studio

| Capability | System Update (`/user`) | Developer Studio (`/developer`, PIN) |
| :--- | :--- | :--- |
| Check & download Stable updates | Yes | Yes |
| Optional Early Access & Closed Beta | Yes (when open) | Yes (full controls) |
| EN / Urdu (RTL) / Chinese language switch | Yes | Yes |
| 30% battery gate, storage & SHA-256 checks | Yes | Yes |
| Devices, Regions & Beta approvals | Hidden | Yes |
| Direct GitHub rollouts & Dry-Run diff | Hidden | Yes |
| NextOS AI Studio (3 models, Auto/Manual) | Hidden | Yes |
| Masked Live Logs & Root Cause diagnostics | **Never shown** | Yes |

---

## Project Structure

```text
├── app/                     # NextOS Android app (Kotlin, Jetpack Compose, Material 3)
├── docs/                    # GitHub Pages release portal (NextOS v5)
├── releases/                # Clean device/region registry, beta schema & downloads folder
└── nextos.config.json       # Centralized NextOS product, theme, AI & security config
```

### Android Build & Test

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

---

## Privacy & Security

- Zero hardcoded API keys, personal access tokens, private repository URLs, or personal contact details in source or docs.
- Consumer update views sanitize error text and never expose raw responses, headers, or internal paths.
- Diagnostics inside protected Developer Studio automatically redact tokens, credentials, emails, and sensitive identifiers.
