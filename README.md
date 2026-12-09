# OTA Forge — Dual-Portal Custom ROM OTA Manager

**OTA Forge** is a native Android application (Kotlin + Jetpack Compose + Material 3) designed for custom ROM maintainers and end users using **one GitHub repository** as the single source of truth, cleanly split into **two strictly separated portals**:

1. **User Portal (`/user`)** — Public, read-only System Update experience powered by `raw.githubusercontent.com`.
2. **Developer Portal (`/developer`)** — Release Engineering & GitHub Contents API (`GET`/`PUT`) console with encrypted local PAT storage.

---

## 1. Clean Project Folder Structure

All portal code is isolated into dedicated packages so the User Portal and Developer Portal never mix controls or responsibilities:

```text
app/src/main/java/com/example/
├── MainActivity.kt                          # Root Scaffold + PortalRoute switcher (ENTRY / USER / DEVELOPER)
├── domain/
│   └── OtaResolver.kt                       # Incremental-first + "*" Full ROM resolver, slab & schedule gating
├── data/
│   ├── model/OtaModels.kt                   # Release, RolloutSlab, Channel, Device & Region Registry models
│   ├── json/OtaJsonCodec.kt                 # Manifest & registry JSON serialization / parsing
│   ├── network/GitHubOtaClient.kt           # raw.githubusercontent.com reader + GitHub Contents API client
│   ├── download/IndependentDownloadManager.kt # Isolated Incremental & Full ROM HTTP Range download + SHA-256 verifier
│   └── security/SecureConfigStore.kt        # Android Keystore AES-GCM encrypted DataStore for repo config & PAT
├── ui/
│   ├── entry/
│   │   └── PortalEntryScreen.kt             # Clean entry switcher between User Portal (/user) & Developer Portal (/developer)
│   ├── user_portal/                         # USER PORTAL (Consumer / Read-Only)
│   │   ├── UserPortalScreen.kt              # Public device/region/channel/bucket settings + layout orchestration
│   │   ├── UserPortalUpdateCards.kt         # Hero status card, countdowns, rollout/halt states, categorized changelog
│   │   └── UserPortalDownloadCards.kt       # Two independent Incremental OTA & Full ROM download cards + SHA verification
│   ├── developer_portal/                    # DEVELOPER PORTAL (Release Engineering / GitHub Sync)
│   │   ├── DeveloperPortalShell.kt          # Responsive NavigationRail/NavigationBar shell + top GitHub sync bar
│   │   ├── DeveloperOverviewScreen.kt       # Telemetry KPIs, live release matrix, & GitHub Repo / PAT settings
│   │   ├── DeveloperBuildsAndChainsScreen.kt# Incremental/Full release editor, delta chain validator, mirrors & changelog
│   │   ├── DeveloperDevicesAndRegionsScreen.kt # Multi-device & 15+ region registry, registry.json sync & bulk cloning
│   │   ├── DeveloperSlabsAndControlsScreen.kt  # Channels, rollout slabs (0–100%), scheduler, promote/halt/rollback
│   │   └── DeveloperInspectorAndSyncScreen.kt  # Query & Slab Simulator, JSON diff preview, & GitHub Contents API commit
│   ├── components/OtaBadgesAndCards.kt      # Shared Material 3 badges, section cards, and diagnostic rows
│   ├── theme/{Color.kt,Type.kt,Theme.kt}    # Material 3 dark/light telemetry theme & local fonts
│   ├── OtaForgeUiState.kt                   # Typed immutable UI state for both portals
│   └── OtaForgeViewModel.kt                 # State management & repository/download orchestration
└── util/Formatters.kt                       # File sizes, speeds, HTTP URL & SHA-256 validators
```

---

## 2. Single GitHub Repository Backend Setup

Create one GitHub repository (public if the User Portal reads unauthenticated `raw.githubusercontent.com` URLs) to hold your manifests and registry:

```text
<your-ota-repo>/
└── releases/                        # Configurable data root ("releases" or "ota-data")
    ├── registry.json                # Optional synced device & region definitions
    ├── poco_c71/
    │   ├── in.json                  # Releases array for POCO C71 (India)
    │   ├── eu.json                  # Releases array for POCO C71 (Europe)
    │   └── global.json
    └── serenity/
        ├── in.json
        └── global.json
```

### Example `{data_root}/{device}/{region}.json` Manifest

```json
[
  {
    "release_id": "poco_c71-in-incremental-100-to-105",
    "build_id": "TQ3A.261205.001",
    "device": "poco_c71",
    "region": "in",
    "channel": "staged",
    "type": "incremental",
    "package_type": "incremental",
    "from_incremental": "100",
    "to_incremental": "105",
    "android_version": "15",
    "security_patch": "2026-12-05",
    "rom_version": "ForgeOS 3.2",
    "build_type": "user",
    "rollout_slab": { "start_percent": 0, "end_percent": 25 },
    "schedule_mode": "immediate",
    "status": "active",
    "url": "https://cdn.example.org/poco_c71/in/forge-100-to-105.zip",
    "size": 412876800,
    "sha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
  },
  {
    "release_id": "poco_c71-in-full-*-to-105",
    "device": "poco_c71",
    "region": "in",
    "channel": "stable",
    "type": "full",
    "package_type": "full",
    "from_incremental": "*",
    "to_incremental": "105",
    "rollout_slab": { "start_percent": 0, "end_percent": 100 },
    "schedule_mode": "immediate",
    "status": "active",
    "url": "https://cdn.example.org/poco_c71/in/forge-full-105.zip",
    "size": 3145728000,
    "sha256": "8f434346648f6b96df89dda901c5176b10a6d83961dd3c1ac88b59b2dc327aa4"
  }
]
```

> **Note**: Both root-level `url`/`size`/`sha256` and nested `download` objects are parsed automatically for compatibility.

---

## 3. GitHub Token Security (Developer Portal Only)

Zero secrets are hardcoded in source control. To publish manifests directly from the **Developer Portal**:

1. On GitHub, go to **Settings → Developer settings → Personal access tokens → Fine-grained tokens**.
2. Scope **Repository access** strictly to **Only select repositories** → pick your OTA manifest repository.
3. Under **Repository permissions**, set **Contents** to **Read and write** (all other permissions can stay `No access`).
4. Paste the token into **Developer Portal → Overview → GitHub Connection** and tap **Test Connection**.
5. The token is encrypted locally on-device using **Android Keystore AES-GCM** (`SecureConfigStore.kt`) and can be cleared anytime with one tap.

---

## 4. Build, Download APK on Phone & Sync to GitHub

### 1-Tap APK Download Directly on Your Phone (GitHub Releases)
This repository includes `.github/workflows/build-apk.yml`, which automatically builds **`OTA-Forge.apk`** on every push to `main` (or manual run from the **Actions** tab):
1. Push this project to GitHub (via **Push to GitHub** in Google AI Studio) and wait for **Build OTA Forge APK** in the **Actions** tab to finish green.
2. Open your repository's **Releases** page on your phone browser (`.../releases/tag/latest-apk`) and tap **`OTA-Forge.apk`** — it downloads the `.apk` directly with **no ZIP extraction or USB cable required**.
3. Tap the downloaded `OTA-Forge.apk` in your phone's **Files / Downloads** app and allow **Install unknown apps** if prompted.

### Build APK from CLI
```bash
./gradlew assembleDebug
```

### Run Unit Tests
```bash
./gradlew :app:testDebugUnitTest --tests "com.example.OtaResolverTest" --tests "com.example.ExampleUnitTest"
```

### Open in Android Studio (after ZIP Export or Git Clone)
1. Unzip the exported archive (or `git clone` your synced GitHub repo).
2. Open the root directory in **Android Studio**.
3. Let Gradle sync, select an emulator or physical Android device (Android 7.0+ / API 24+), and press **Run**.
4. Choose **User Portal** on the entry screen to verify OTA lookups/downloads against `raw.githubusercontent.com`, or **Developer Portal** to configure your repository, simulate rollouts, bulk-clone regions, and commit release JSON files directly to GitHub.
