# OTA Forge — Enterprise OEM Software Upgrade & Release Suite

**OTA Forge** is a native Android application (Kotlin + Jetpack Compose + Material 3) built for ROM maintainers, OEM release engineers, and end users. It pairs a **Liquid Glass × Translucent Glow Ripple UI** with a strictly separated **Dual-Portal Architecture** backed by a single private or public Git repository:

1. **User Portal (`/user`)** — Privacy-isolated, read-only System Update experience with zero repository or developer-tool exposure.
2. **Developer Portal (`/developer`)** — PIN-gated Release Engineering Console for device/region registry management, multi-region ROM authoring, delta matrix validation, staged rollout slabs, kill-switches, and authenticated GitHub Contents API publishing.

---

## 1. Security, Privacy & Zero-Leak Architecture

OTA Forge is designed to keep credentials, source locations, and release controls strictly compartmentalized:

### Privacy & Repository Isolation (`/user`)
- **Zero-Exposure Consumer UI**: The User Portal and entry screen never display repository owners, repo names, branches, data root paths, or raw manifest URLs to end users.
- **Sanitized Network Diagnostics**: Manifest fetch errors show clean consumer status messages without leaking backend paths or internal URLs.
- **Consumer Mode (`Hide Developer Entry`)**: Optionally hides the Developer Portal card from the launch switcher. Authorized maintainers can still access the lock gate by long-pressing the **OTA Forge** brand mark on the entry screen.

### Developer Access Lock (`/developer`)
- **Constant-Time SHA-256 Verification**: Access codes are never stored or compared in plaintext. Input is hashed and compared in constant time (`MessageDigest.isEqual`) inside `DeveloperAccessConfig.kt`.
- **In-App PIN Rotation & Brute-Force Protection**: Supports rotating to a custom private PIN/passphrase directly inside **Setup → Security & Access Lock**, backed by failed-attempt cooldown lockouts.
- **Auto-Lock & Manual Lock**: Configurable inactivity timeout (`5 min`, `15 min`, `30 min`, or `Off`) plus one-tap **Lock Portal** buttons in the header and sidebar.
- **Pre-Build Custom Hash**: Set your own SHA-256 digest in `DEFAULT_DEV_CODE_HASH` inside `app/src/main/java/com/example/data/security/DeveloperAccessConfig.kt` before compiling:
  ```bash
  printf "YOUR_PRIVATE_ACCESS_CODE" | sha256sum
  ```

### Encrypted Secret Storage
- **Android Keystore AES-GCM (`SecureConfigStore.kt`)**: Repository settings, custom Developer PIN hashes, and **Fine-Grained Personal Access Tokens (PATs)** are encrypted locally using hardware-backed Android Keystore keys.
- **Least-Privilege Write Access**: GitHub commits (`PUT /contents/...`) require a Fine-Grained PAT scoped strictly to `Contents: Read and write` on your single OTA repository. Tokens are never logged, printed, or displayed in plaintext.
- **No Secrets in Version Control**: Keep `.env`, real PINs, and tokens out of Git commits.

---

## 2. Core Features

### Liquid Glass × Glow Ripple UI
- **Animated Aurora Backdrop (`LiquidGlassBackdrop`)**: Subtle drifting radial ambient glow canvas behind every portal in both Dark and Light themes.
- **Specular Frosted Glass Surfaces (`LiquidGlassSurface`)**: Translucent gradient cards with hairline specular top-rim sheens and contextual status glow accents.
- **Translucent Glow Ripples (`GlowingRippleOrb` & Theme Ripples)**: Concentric animated pulse halos on primary portal and update cards paired with glowing cyan interactive touch ripples.
- **Adaptive Layout**: Automatically scales from handheld portrait (`NavigationBar`) to tablets, foldables, and ChromeOS (`NavigationRail` / collapsible sidebar).

### Public User Portal (`/user`)
- **Live Device Telemetry (`DeviceTelemetryProvider`)**: Automatically reads device codename, Android OS version, incremental build ID, battery level, Wi-Fi/cellular state, and bootloader status—with optional manual override for QA testing.
- **OEM Compatibility & Eligibility Engine (`OtaResolver`)**: Evaluates incremental-first paths (`from_incremental` → `to_incremental`) with `"*"` Full ROM fallback, rollout slab bucketing (`0–100%`), schedule windows, OS min/max bounds, carrier SKU, hardware revision, NV ID, bootloader lock state, battery minimum %, Wi-Fi policy, and mandatory update flags—displaying exact `Pass / Blocked` diagnostics.
- **Dual-Slot Independent Downloader (`IndependentDownloadManager`)**:
  - Separate **Incremental OTA** and **Full ROM** download cards.
  - Resumable HTTP `Range` downloads with live speed & progress telemetry.
  - Automatic **Mirror URL Failover** if the primary CDN URL fails.
  - Pre-download **Storage Space Pre-Flight Check**.
  - Built-in **SHA-256 Checksum Verifier** (for both downloaded ZIPs and any local file via Android Photo/File Picker) and one-tap **MediaStore Export** to `Downloads/`.
- **Background OTA Alerts (`OtaCheckJobService` & `OtaNotificationHelper`)**: Periodic `JobScheduler` background checks with dedicated update notification channels and instant notification diagnostics.

### Protected Developer Portal (`/developer`)
Organized into a streamlined **4-Tab Engineering Workflow**:
1. **Setup**: Repository connection (`owner`, `repo`, `branch`, `data_root`), encrypted Fine-Grained PAT management & live connection test, custom PIN rotation, auto-lock timer, Consumer Mode toggle, and quick regional pull.
2. **Devices & Regions**: Multi-model Device Profile manager, Region/SKU Registry (`registry.json` pull/push), active channel toggles, and **1-Click Multi-Region Cloning** with per-region `build.prop` and download URL overrides.
3. **Authoring**: Clean top-to-bottom ROM metadata editor (Incremental OTA / Full ROM, build numbers, Android version, security patch, mirrors, MD5/GPG, changelog), **Clone Previous Build**, remote URL / local ZIP **Auto SHA-256 & Byte-Size Probe**, precision OEM targeting rules, and a visual **Upgrade Path & Delta Matrix** that highlights broken delta chains before committing.
4. **Rollout & Publish**: Staged rollout slab presets (`0–25%`, `25–50%`, `50–100%`), batch wave promotion, one-click **Global Kill-Switch (`halted: true` + `halt_reason`)**, live **OEM Query Simulator**, **JSON Schema Validation Gate**, side-by-side **Remote vs. Staged Diff Preview**, **GitHub Commit Audit Log & Snapshot Rollback**, and single or batch atomic commits.

---

## 3. Clean Project Architecture

```text
app/src/main/java/com/example/
├── MainActivity.kt                             # Root LiquidGlassBackdrop + PortalRoute switcher (ENTRY / USER / DEVELOPER)
├── domain/
│   └── OtaResolver.kt                          # Incremental-first + "*" Full ROM resolver, OEM rules, slab & schedule gating
├── data/
│   ├── background/
│   │   ├── OtaCheckJobService.kt               # Periodic background OTA check scheduler
│   │   └── OtaNotificationHelper.kt            # Android update notification channels & alert builder
│   ├── download/
│   │   └── IndependentDownloadManager.kt       # Dual-slot HTTP Range downloader, mirror failover & SHA-256 verifier
│   ├── json/
│   │   └── OtaJsonCodec.kt                     # Manifest, registry & audit JSON codecs + schema validation
│   ├── model/
│   │   └── OtaModels.kt                        # Release, RolloutSlab, Channel, Device, Region & Telemetry models
│   ├── network/
│   │   └── GitHubOtaClient.kt                  # Public raw feed reader + authenticated Contents & Commits API client
│   └── security/
│       ├── DeveloperAccessConfig.kt            # Constant-time SHA-256 PIN gate, lockout policy & auto-lock config
│       └── SecureConfigStore.kt                # Android Keystore AES-GCM encrypted DataStore for config, PAT & PIN hash
├── ui/
│   ├── components/
│   │   ├── LiquidGlass.kt                      # LiquidGlassBackdrop, LiquidGlassSurface & GlowingRippleOrb
│   │   └── OtaBadgesAndCards.kt                # Brand mark, translucent cards, collapsible panels & diagnostic rows
│   ├── entry/
│   │   └── PortalEntryScreen.kt                # Privacy-safe portal switcher + hidden Consumer Mode long-press entry
│   ├── user_portal/
│   │   ├── UserPortalScreen.kt                 # Consumer OTA dashboard, telemetry toggles & background alert settings
│   │   ├── UserPortalUpdateCards.kt            # Hero status card, OEM Pass/Blocked trace & changelog viewer
│   │   └── UserPortalDownloadCards.kt          # Isolated Incremental & Full ROM downloaders + kill-switch guard
│   ├── developer_portal/
│   │   ├── DeveloperLockScreen.kt              # Constant-time SHA-256 PIN unlock screen
│   │   ├── DeveloperPortalShell.kt             # Responsive nav rail/bar, quick push, auto-lock timer & manual lock
│   │   ├── DeveloperSetupScreen.kt             # Connection, encrypted PAT, PIN rotation & security settings
│   │   ├── DeveloperDevicesAndRegionsScreen.kt # Multi-device profiles, regional registry & multi-region cloning
│   │   ├── DeveloperAuthoringScreen.kt         # Top-to-bottom ROM builder, auto-digest probe & changelog editor
│   │   ├── DeveloperOemAndMatrixCards.kt       # Clone picker, OEM targeting controls & Upgrade Path Delta Matrix
│   │   ├── DeveloperRolloutAndPublishScreen.kt # Slab promotion, Global Kill-Switch, JSON diff & GitHub commit flow
│   │   ├── DeveloperSimulatorSection.kt        # Interactive OEM Query Simulator with Pass/Blocked diagnostics
│   │   └── DeveloperAuditAndHistoryCard.kt     # Remote commit audit trail & snapshot rollback staging
│   ├── theme/
│   │   ├── Color.kt                            # Dark cosmic glass & light frosted ice color tokens
│   │   ├── Theme.kt                            # Material 3 theme + glowing cyan RippleConfiguration
│   │   └── Type.kt                             # Typography & monospace technical tokens
│   ├── OtaForgeUiState.kt                      # Immutable state model for Entry, User & Developer portals
│   └── OtaForgeViewModel.kt                    # Unidirectional state orchestration, telemetry & sync coordinator
└── util/
    ├── DeviceTelemetryProvider.kt              # Live device hardware, OS, battery & network telemetry reader
    └── Formatters.kt                           # Byte size, speed, SHA-256 & HTTP URL validation helpers
```

---

## 4. OTA Repository Layout & Manifest Schema

Store manifests inside a dedicated Git repository (keep sensitive developer files/tokens strictly separate from public read feeds):

```text
<your-ota-repo>/
└── <data_root>/                       # Configurable in Developer Setup (e.g., "releases")
    ├── registry.json                  # Synced device profiles & active regional variants
    └── <device_codename>/
        ├── global.json                # Releases array for Global SKU
        ├── eu.json                    # Releases array for Europe SKU
        ├── in.json                    # Releases array for India SKU
        └── pk.json                    # Releases array for Pakistan SKU
```

### Example `<data_root>/<device>/<region>.json`

```json
[
  {
    "release_id": "device_alpha-global-incremental-100-to-105",
    "build_id": "OS3.0.105",
    "device": "device_alpha",
    "region": "global",
    "channel": "staged",
    "type": "incremental",
    "package_type": "incremental",
    "from_incremental": "100",
    "to_incremental": "105",
    "android_version": "15",
    "target_android_versions": ["15", "16"],
    "min_os_version": "15",
    "max_os_version": "16",
    "carrier_sku": "GLOBAL",
    "bootloader_status": "any",
    "battery_min_percent": 30,
    "network_policy": "wifi_or_mobile",
    "mandatory_update": false,
    "halted": false,
    "halt_reason": "",
    "security_patch": "2026-12-05",
    "rom_version": "ForgeOS 3.2",
    "build_type": "user",
    "rollout_slab": { "start_percent": 0, "end_percent": 25 },
    "schedule_mode": "immediate",
    "status": "active",
    "url": "https://cdn.example.invalid/device_alpha/global/ota-100-to-105.zip",
    "mirror_urls": [
      "https://mirror.example.invalid/device_alpha/global/ota-100-to-105.zip"
    ],
    "size": 412876800,
    "sha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
  },
  {
    "release_id": "device_alpha-global-full-star-to-105",
    "build_id": "OS3.0.105",
    "device": "device_alpha",
    "region": "global",
    "channel": "stable",
    "type": "full",
    "package_type": "full",
    "from_incremental": "*",
    "to_incremental": "105",
    "rollout_slab": { "start_percent": 0, "end_percent": 100 },
    "schedule_mode": "immediate",
    "status": "active",
    "url": "https://cdn.example.invalid/device_alpha/global/full-105.zip",
    "size": 3145728000,
    "sha256": "8f434346648f6b96df89dda901c5176b10a6d83961dd3c1ac88b59b2dc327aa4"
  }
]
```

> Both root-level `url`/`size`/`sha256` and nested `download` objects are supported automatically.

---

## 5. Build, CI/CD APK Releases & Testing

### Automated GitHub Actions APK Build
`.github/workflows/build-apk.yml` compiles **`OTA-Forge.apk`** on pushes to `main` (or manual workflow dispatch):
1. Push changes to GitHub and wait for **Build OTA Forge APK** in the **Actions** tab to complete.
2. Download `OTA-Forge.apk` from the workflow artifacts or release tag directly onto your Android device (Android 7.0+ / API 24+).
3. Enable **Install unknown apps** if prompted when installing.

### Local CLI Build & Verification
```bash
# Build Debug APK
./gradlew assembleDebug

# Run Unit & Robolectric Tests
./gradlew :app:testDebugUnitTest
```

### Android Studio Setup
1. Clone the repository or export the project ZIP and open the root folder in **Android Studio**.
2. Sync Gradle and run on an emulator or physical Android device (API 24+).
3. Open **User Portal** to verify OTA feeds and package integrity, or unlock **Developer Portal** with your private access PIN to configure your repository, PAT, device profiles, and staged releases.
