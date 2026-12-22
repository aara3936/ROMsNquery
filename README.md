# OTA Forge

**OTA Forge** is a native Android software update and release management app designed for calm, transparent, and safety-first system updates. Built with Kotlin, Jetpack Compose, and Material 3, it features a soft-glass, touch-reactive interface that keeps the everyday user experience clean, fast, and privacy-safe.

<p align="center">
  <img src="docs/assets/portal-overview.png" alt="OTA Forge soft-glass system update overview showing clean status cards and progress ring" width="100%" />
</p>

---

## Overview

OTA Forge separates the consumer update experience from protected release management controls so everyday users only see clear update status, verified downloads, and helpful safety checks—never backend paths, raw logs, or developer internals.

### At a Glance

- **Privacy-Safe Update Experience** — Friendly status messages with zero repository details, raw logs, or technical diagnostics exposed to end users.
- **Verified Delivery** — Every downloadable package undergoes integrity validation, HTTPS verification, non-zero size checks, and SHA-256 verification before and after download.
- **Soft-Glass Adaptive Design** — Fluid, rounded frosted-glass surfaces with live pointer-reactive lighting, dark and light themes, reduced-motion support, and responsive phone/tablet layouts.

---

## Key User Features

### Release Channel Access Flow

<p align="center">
  <img src="docs/assets/channels-flow.png" alt="Three release tracks: Stable, Early Access, and Closed Beta connected in a soft-glass flow" width="100%" />
</p>

| Track | Availability | Access Flow |
| :--- | :--- | :--- |
| **Stable** | Default track | Automatically checked for verified public builds tailored to your device and region. |
| **Early Access** | Optional opt-in | Unlocks from the overflow menu whenever a verified Early Access build is open—**no application required**. |
| **Closed Beta** | Application-gated | Opens only for approved testers. Submit a short in-app request, track review status (*Pending*, *Approved*, *Rejected*, or *Revoked*), and download once approved. |

### Safety, Integrity & Offline Support

<p align="center">
  <img src="docs/assets/release-history.png" alt="Offline release history timeline with emerald verification shield and battery safety gauge" width="100%" />
</p>

- **SHA-256 Integrity Verification** — Validates package checksums after download and supports checking local update files. Unverified, empty, zero-size, or non-HTTPS packages are automatically halted.
- **30% Battery Safety Check** — Alerts users clearly when battery level drops below 30% so updates are installed safely.
- **Offline Release History** — Keeps previously synced release details and download history viewable even when offline or on intermittent connections.
- **Resumable Downloads & Mirror Failover** — Supports paused/resumed downloads with storage space pre-checks and automatic fallback mirrors.
- **Background Update Alerts** — Optional periodic checks with clean system notifications.
- **Strict Secret Redaction** — Sensitive values, keys, credentials, and personal identifiers are masked inside protected admin tooling and excluded from user views.

---

## High-Level Architecture

OTA Forge follows a clean, modular Android architecture:

```text
Presentation Layer (Jetpack Compose & Material 3)
  ├── User Update Portal      — Default Stable check, optional track menu, history, and safety checks
  ├── Protected Admin Portal  — Gated release controls, channel publishing, tester review, and masked diagnostics
  └── Adaptive Design System  — Soft-glass surfaces, theme tokens, touch-reactive light, and reduced-motion support

Domain Layer
  ├── Update Resolution       — Device, region, build range, schedule, and rollout eligibility checks
  ├── Channel Access Control  — Live Early Access open/lock state and Closed Beta approval/allowlist rules
  └── Integrity Guard         — HTTPS, file size, halt status, and SHA-256 safety verification

Data & Platform Layer
  ├── Caching Network Client  — Conditional ETag caching and offline fallback for resilient checks
  ├── Download Manager        — Resumable downloads, mirror failover, and local checksum verification
  ├── Encrypted Local Storage — Device-local secure storage for user preferences and optional maintainer settings
  └── Background Scheduler    — Battery- and network-aware periodic update checks and alerts
```

---

## Quick Setup

### Requirements
- **Android Device / Emulator**: Android 7.0 (API 24) or higher
- **Development Environment**: Android Studio with JDK 17+

### Build & Run Locally

```bash
# Build a debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew testDebugUnitTest
```

Open the project folder in Android Studio, allow Gradle sync to complete, and launch on a device or emulator. Optional maintainer integrations and any optional local keys are configured privately inside the app on the user's device and are never stored in version control.

---

## Project Showcase Site

A lightweight, static landing page is available under `docs/` matching the app's soft-glass visual style. To publish it with **GitHub Pages**, open repository **Settings → Pages**, select the **`main`** branch and **`/docs`** folder, and save. No extra build step or authentication token is required.

---

## Privacy & Security

- Zero hardcoded API keys, credentials, or personal identifiers are bundled in source or documentation.
- Consumer views never display internal backend locations, raw responses, or sensitive headers.
- Any optional assistant or maintainer credentials remain strictly device-local and encrypted.
