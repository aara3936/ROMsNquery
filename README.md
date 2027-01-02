<div align="center">
  <img src="docs/assets/readme-hero.svg" alt="NextOS Prism Glass Banner — 1.2.0-canary.3 Build 122" width="100%" />

  <br />

  ![Release](https://img.shields.io/badge/Release-1.2.0--canary.3%20(Build%20122)-0f172a?style=flat-square&labelColor=0ea5e9&color=0f172a)
  ![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-0f172a?style=flat-square&labelColor=2563eb&color=0f172a)
  ![Design](https://img.shields.io/badge/Design-Prism%20Glass%20%26%20Compose-0f172a?style=flat-square&labelColor=7c3aed&color=0f172a)
  ![Integrity](https://img.shields.io/badge/Integrity-SHA--256%20%26%20HTTPS-0f172a?style=flat-square&labelColor=10b981&color=0f172a)
  ![Languages](https://img.shields.io/badge/Pages-EN%20%7C%20%D8%A7%D8%B1%D8%AF%D9%88%20RTL%20%7C%20%E4%B8%AD%E6%96%87-0f172a?style=flat-square&labelColor=06b6d4&color=0f172a)

  <p>
    <strong>NextOS</strong> is a modern Android system updater and release portal built with Kotlin, Jetpack Compose, and Material 3 — pairing a calm <strong>Prism Glass</strong> interface with verified HTTPS delivery, SHA-256 integrity checks, and live staged rollout awareness.
  </p>
</div>

---

## Meet the Voxel Guardian

<table>
  <tr>
    <td width="210" align="center">
      <img src="docs/assets/voxel-mascot.svg" alt="Animated NextOS Voxel Guardian holding an emerald SHA-256 shield" width="180" />
    </td>
    <td>
      <h3>Block-by-Block Verified Releases</h3>
      <p>
        Inspired by crisp voxel geometry, the <strong>NextOS Voxel Guardian</strong> stands for how every release is built and delivered: clean blocks checked one by one before reaching a device.
      </p>
      <ul>
        <li><strong>Read-Only Public Portal:</strong> Public users only see verified, signed release metadata — never internal diagnostics or credentials.</li>
        <li><strong>HTTPS &amp; SHA-256 Guard:</strong> Blocks insecure redirects, malformed links, and checksum mismatches before installation.</li>
        <li><strong>Multilingual Web Portal:</strong> Full-page switching between <strong>English</strong>, <strong>اردو (RTL)</strong>, and <strong>中文</strong> on GitHub Pages.</li>
      </ul>
    </td>
  </tr>
</table>

---

## What's New in 1.2.0-canary.3 (Build 122)

- **Setup-First 4-Tab Developer Studio** — Streamlined navigation into **Setup**, **Devices**, **Releases**, and **Tools**, opening directly to GitHub configuration with clean underline sub-tabs and zero stacked banners.
- **Live Staged Rollout Visibility** — Shows which rollout wave is active, percentage reached, and next-wave ETA directly in the update flow when a release rolls out in stages.
- **Hardened Download & Install Safety** — Blocks HTTPS-to-HTTP redirect downgrades, improves download cleanup via MediaStore, and rejects broken or halted manifests before caching.
- **Strict Build-Time Access Gate** — Developer Mode unlocks exclusively with a build-time salted PBKDF2-SHA256 hash — no first-time setup bypass, no biometric bypass, and automatic cooldown after repeated failed attempts.
- **Upgraded Prism Glass Web Portal** — Redesigned GitHub Pages site featuring the animated Voxel Guardian mascot, cleaner layout structure, full-page **EN / اردو (RTL) / 中文** translation, and saved language preference.
- **Manifest Sync & JSON Reorganization** — Positioned directly beneath GitHub connection controls inside **Setup** for a clear, linear workflow.

---

## Portal Showcase

<p align="center">
  <img src="docs/assets/portal-overview.png" alt="NextOS system update overview showing status cards and progress ring" width="100%" />
</p>

### Release Channels

<p align="center">
  <img src="docs/assets/channels-flow.png" alt="NextOS channel flow covering Stable, Early Access, and Closed Beta" width="100%" />
</p>

| Channel | Access Model | Purpose |
| :--- | :--- | :--- |
| **Stable** | Public Default | Verified releases matched automatically to device model and region, including staged rollout progress. |
| **Early Access** | Opt-In | Early builds available when an active Early Access window is open. |
| **Closed Beta** | Application / Direct | Supports direct enrollment or application-gated testing rounds with structured validation. |

### Safety, Integrity & Offline Timeline

<p align="center">
  <img src="docs/assets/release-history.png" alt="Offline release history timeline with SHA-256 verification shield and 30 percent battery gauge" width="100%" />
</p>

- **SHA-256 Verification** — Confirms every package matches its published checksum prior to install.
- **Battery & Network Guards** — Enforces a 30% battery floor, storage checks, and optional Wi-Fi-only downloads.
- **Background Checks** — Lightweight scheduled update checks with battery-aware intervals (6h / 12h / 24h).
- **Offline History** — Keeps previously fetched release notes and verification records readable offline.

---

## System Update vs. Developer Studio

| Capability | Public System Update | Developer Studio (Protected) |
| :--- | :---: | :---: |
| Check & download verified Stable releases | Yes | Yes |
| Staged rollout wave & ETA display | Yes | Yes |
| Early Access & Closed Beta (when open) | Yes | Yes |
| Battery, storage & SHA-256 safety checks | Yes | Yes |
| Offline release notes & changelog | Yes | Yes |
| Setup-first GitHub connection & Manifest Sync | Hidden | Yes |
| Device, region & rollout wave controls | Hidden | Yes |
| Redacted diagnostics & developer tools | **Never shown** | Yes |

---

## Architecture & Project Structure

```text
├── app/                     # NextOS Android app (Kotlin, Jetpack Compose, Material 3)
├── docs/                    # GitHub Pages portal (Prism Glass theme, full i18n, voxel art)
│   ├── assets/              # Animated SVGs (hero, footer, voxel guardian) & screenshots
│   ├── data/                # Public read-only release summary JSON
│   ├── index.html           # Accessible multilingual portal layout
│   ├── script.js            # Safe textContent renderer & full EN / اردو / 中文 switcher
│   └── workspace.css        # Prism Glass styling, RTL support & reduced-motion rules
├── releases/                # Public read-only release metadata & registry
└── nextos.config.json       # Centralized NextOS product & version configuration
```

### Build & Test Locally

```bash
# Assemble debug APK
./gradlew assembleDebug

# Run unit & Robolectric verification suite
./gradlew testDebugUnitTest
```

---

## Privacy & Security Commitment

- **Zero Client Secrets:** No API keys, personal access tokens, admin passwords, emails, or personal identifiers are stored in the repository, APK, or web portal.
- **Strict Read-Only Separation:** The public app and GitHub Pages portal consume read-only release metadata only; write and publish operations require protected server-side or workflow authorization.
- **Safe Web Rendering:** All dynamic text on GitHub Pages is rendered via safe DOM text APIs with strict input validation and zero raw HTML injection.
- **Fail-Closed Verification:** Developer Mode remains locked whenever a build-time verification hash is missing, and all diagnostic logs automatically redact sensitive fields.

<br />

<img src="docs/assets/readme-footer.svg" alt="NextOS animated Prism Glass wave footer" width="100%" />
