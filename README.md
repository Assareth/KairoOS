<p align="center">
  <img src="assets/branding/kairo-logo.jpg" alt="KAIRO" width="420" />
</p>

<p align="center">
  <strong>Every frame matters.</strong><br />
  Landscape-first Android gaming handheld frontend and launcher.<br />
  Built on <a href="https://github.com/shahrukhmaniyar/Arcadune">Arcadune</a>, <a href="https://github.com/Swordfish90/Lemuroid">Lemuroid</a>, and <a href="https://www.libretro.com/">Libretro</a>.
</p>

<p align="center">
  <a href="#development-status">Status</a> &middot;
  <a href="#features">Features</a> &middot;
  <a href="#optimizations">Optimizations</a> &middot;
  <a href="#supported-systems">Systems</a> &middot;
  <a href="#roadmap">Roadmap</a> &middot;
  <a href="#building-from-source">Build</a> &middot;
  <a href="#credits-and-licenses">Credits</a>
</p>

---

KAIRO turns an Android phone paired with a telescopic controller (GameSir G8/X2, Razer Kishi, Backbone One, BSP D8, or generic HID gamepad) into a dedicated, landscape-first handheld console and optional Android Home launcher.

It pairs a lightweight Jetpack Compose interface tuned for mid-range hardware (Samsung Galaxy A33 5G reference target) with the 35-system, 52-core emulation stack, RetroAchievements integration, cheats engine, and save manager created by [Shahrukh Maniyar](https://github.com/shahrukhmaniyar) in [Arcadune](https://github.com/shahrukhmaniyar/Arcadune).

<p align="center">
  <img src="docs/screenshots/kairo-home.png" alt="KAIRO Home screen in landscape with cover carousel, dynamic backdrop, and info panel" width="49%" />
  <img src="docs/screenshots/kairo-settings.png" alt="KAIRO Settings screen showing built-in themes and launcher options" width="49%" />
</p>

<p align="center">
  <sub><b>Left:</b> Landscape Home with dynamic cover atmosphere, horizontal carousel, detail panel, and dock. &nbsp;<b>Right:</b> Settings with Kairo Ocean, Abyssal Indigo, and Glacier Slate (AMOLED).</sub>
</p>

---

## Development Status

KAIRO is under active development. The `main` branch intentionally stays separated from in-progress native engine and lifecycle fixes that have not yet been validated on physical hardware.

| Area | Status | Notes |
| --- | --- | --- |
| Landscape handheld launcher, dock, themes | Shipped on `main` | Home carousel, grid/list views, FTS search, App/Controller/Gallery dock, 3 themes + lightweight mode. |
| Emulation stack (35 systems, 52 cores) | Shipped on `main` | Inherited from Arcadune, Lemuroid, and LibretroDroid (`rcheevos 12.5`, saves, cheats, rewind). |
| Wave 1 audit remediation (`G01`–`G10`) | Development branch — pending device validation | Passes automated JVM tests (`290/290`) and NDK builds (`arm64-v8a` / `armeabi-v7a`); **not yet merged to `main`** pending physical `SM-A336B` verification. |
| `applicationId` migration (`io.github.assareth.kairo`) | Planned | Currently retains `io.github.shahrukhmaniyar.arcadune` until a zero-data-loss backup/import flow is shipped. |
| Self-updater | Disabled on dev branch | Upstream Arcadune `AppUpdater` is disabled on the development branch pending a dedicated KAIRO release channel with mandatory SHA-256 verification. |
| Wave 2 polish & CI reactivation | Planned | Display pacing quirks, Coil/launcher polish, dependency upgrades, and CI submodule fixes. |
| Replay-driven Shader Forge (Azahar 3DS) | Research / Planned | Pending `SM-A336B` baseline parity on Azahar `2127.1.1` OpenGL disk caches. |

---

## Features

### Handheld Launcher (`main`)

- **Landscape-first Home launcher:** Runs in `sensorLandscape` and can be selected as the default Android Home launcher.
- **Unified library:** Single Home carousel spanning every imported console, plus Grid/List views, platform filters, favorites, and instant search.
- **Live game detail panel:** Displays real metadata only (playtime, platform, last played date, launch count, save status, and RetroAchievements availability).
- **Controller-first navigation:** `D-pad / Left Stick` to browse, `L1 / R1` to switch sections (`Home`, `Import`, `Trophies`, `Browser`, `Settings`), `A` to confirm, `B` to go back, `X` to focus the detail panel, `START` for game options, and `Y` for RetroAchievements.
- **System dock utilities:** Installed Android apps launcher (`Apps`), live HID input inspector (`Controller`), and save-state screenshot viewer (`Gallery`).
- **Themes & Lightweight mode:** **Kairo Ocean**, **Abyssal Indigo**, and **Glacier Slate (AMOLED)**, plus a reduced-motion mode that disables dynamic backdrops and transitions.

### Emulation & Gameplay (via Arcadune, Lemuroid & LibretroDroid)

- **35 systems across 52 Libretro cores:** 29 bundled default cores (Full APK) and 23 optional on-demand cores downloaded via **Settings > Change Cores**.
- **Dynamic Dual Screen (NDS / 3DS) & Virtual Stylus:** Fullscreen GPU layout with Floating Right, Floating Left, Dual Split, and Screen Swap modes, plus translucent touch overlays.
- **RetroAchievements (`rcheevos 12.5`):** Android Keystore encrypted sign-in, Rich Presence, offline unlock queue, and in-game trophy browser.
- **Saves, states & backups:** Battery saves (`.srm`) and RTC export/import, manual save states with previews, auto-save support on compatible cores, and `.zip` backup archives.
- **Cheats & rewind:** Online Libretro cheat database, custom codes, and real-time rewind (up to 30 seconds) on supported classic systems.

---

## Optimizations

### Present on `main`

- **Zero-blur Compose surface pipeline:** `Modifier.kairoGlass` uses a single `DrawModifierNode` + `CompositionLocalConsumerModifierNode` with cached `Brush` and `Path` objects instead of `Modifier.composed` or runtime GPU blur shaders.
- **Off-main-thread artwork sampling:** Cover color extraction runs off the UI thread with downsampled, cached backdrops.
- **Draw-phase animations & virtualized collections:** Focus and transition animations defer state reads to `graphicsLayer`, and library views use `LazyRow` / `LazyColumn` / `LazyVerticalGrid`.

### In development branch (pending on-device verification, not on `main`)

- **Native safety & audio concurrency:** Eliminated `fdsan` double-close paths in `Utils`/`VFS`, propagated `unserializeSRAM` failures, fixed `Audio` rebuild UAF and stream lifecycle races with `streamLifecycleMutex_` + `rebuildCv_`, removed `const void*` framebuffer mutations, and replaced `Input`'s mutex-free `unordered_set` with atomic bitmasks.
- **Frame pacing & ADPF:** Capped `FPSSync` catch-up under sustained overload to avoid runaway spirals, reported sleep-free active `workNanos` to `PerformanceHintManager`, and separated GL `SurfaceCreated` state from `DROP_OLDEST` frame ticks.
- **Graphics & shader safety:** Added EGL context-loss recovery, `ownerContext_`-guarded GL/FBO cleanup, ES3-only state-reset guards, and `CUT2`/`CUT3` GLSL zero-division and initialization fixes.
- **Lifecycle, TV & core integrity:** Restored `TVGameActivity` menu/back routing, moved background save snapshots to the GL thread, avoided off-context `destroy()` on the UI thread, removed `GameMenuActivity` `FLAG_BLUR_BEHIND`, migrated UI SFX to a bounded `SoundPool`, scoped background receivers/listeners to `ON_START`/`ON_STOP`, aligned Azahar `2127.1.1` core options (`citra_shaders_accurate_mul` enabled by default and overridable per game), enforced cached SHA-256 checks across all downloaded cores, and replaced legacy skin settings with native KAIRO touch controls presets.

---

## Supported Systems

| System | Default Core | On-Demand Alternatives |
| --- | --- | --- |
| Atari 2600 / 5200 / 7800 / 8-bit / Lynx | `Stella`, `a5200`, `ProSystem`, `Atari800`, `Handy` | `Stella 2014`, `Gearlynx` |
| NES / FDS | `FCEUmm` | `Mesen`, `Nestopia UE`, `QuickNES` |
| Super Nintendo (SNES) | `Snes9x` | `Beetle Supafaust`, `bsnes` |
| Nintendo 64 (N64) | `Mupen64Plus-Next` | `ParaLLEl N64` |
| Game Boy / Game Boy Color | `Gambatte` | `armGBA`, `SameBoy`, `Gearboy`, `VBA-M` |
| Game Boy Advance (GBA) | `mGBA` | `armGBA`, `gpSP`, `VBA-M`, `Beetle GBA` |
| Nintendo DS (NDS) | `melonDS` | `DeSmuME` |
| Nintendo 3DS *(ARM64)* | `Citra` | `Azahar` |
| PlayStation (PSX) | `PCSX-ReARMed` | `SwanStation`, `Beetle PSX` |
| PlayStation Portable (PSP) | `PPSSPP` | &mdash; |
| Sega SMS / GG / SG-1000 / Genesis / CD / 32X | `Genesis Plus GX`, `PicoDrive` | `Gearsystem`, `BlastEm`, `PicoDrive` |
| Sega Saturn / Dreamcast | `YabaSanshiro`, `Flycast` | `Beetle Saturn` |
| PC Engine / 3DO / Neo Geo Pocket / WonderSwan | `Beetle PCE Fast`, `Opera`, `Beetle NeoPop`, `Beetle Cygne` | `Beetle PCE`, `RACE` |
| ColecoVision / C64 / Apple II / MSX / MS-DOS | `Gearcoleco`, `VICE x64`, `AppleWin`, `fMSX`, `DOSBox-Pure` | &mdash; |
| Arcade | `FBNeo`, `MAME 2003-Plus` | &mdash; |

---

## Roadmap

1. **Device validation (Wave 1):** Complete live verification on Samsung Galaxy A33 5G (`SM-A336B` on LineageOS): cold-launch `OomAdjuster`/cpuset stability, `fdsan` API 35, Oboe Bluetooth reconnect, ADPF `workNs` telemetry, EGL context recovery, Azahar `2127.1.1` `printRetroVariables`, background saves, `Activity.recreate()`, touch/mini-screen editors, and Android TV navigation.
2. **Release identity & migration:** Ship a verified full-backup/import flow (`.zip` with SHA-256 manifest), switch `applicationId` from `io.github.shahrukhmaniyar.arcadune` to `io.github.assareth.kairo` side-by-side with zero data loss, and configure a dedicated KAIRO release signing key and update channel.
3. **Wave 2 polish & CI:** Address remaining display-mode quirks, `CorePerfTracker` freeze reporting, Coil image decoding overhead, dependency updates, ProGuard optimization, and GitHub Actions CI.
4. **3DS Shader Forge (research):** Evaluate reproducible, parity-checked OpenGL shader cache workflows for Azahar `2127.1.1` once device baselines are stable.

---

## Building from Source

Requires **JDK 17**, **Android SDK**, and **NDK `26.3.11579264`**.

```bash
git clone --recurse-submodules https://github.com/Assareth/KairoOS.git
cd KairoOS

# Lite APK (downloads cores on demand)
./gradlew :lemuroid-app:assembleFreeDynamicDebug

# Full APK (29 default cores bundled, 23 optional on demand)
./gradlew :lemuroid-app:assembleFreeBundleRelease

# Unit tests
./gradlew :lemuroid-app:testFreeDynamicDebugUnitTest :retrograde-app-shared:testDebugUnitTest
```

Release signing credentials are never committed to Git. Provide an external `keystore.properties` file when signing release builds.

---

## Repository Hygiene & Privacy

- This repository contains **no ROMs, BIOS files, user saves, save states, personal logs, or release credentials**.
- `debug.keystore` at the repository root is the inherited public Android debug keystore from upstream Arcadune for local debug builds only.
- See [PRIVACY.md](PRIVACY.md) for local storage, optional network endpoints, and credential protection details.

---

## Credits and Licenses

KAIRO is free software released under the **[GNU General Public License v3.0](COPYING)**, preserving all upstream copyright notices and GPLv3 &sect;4&ndash;5 modification disclosures.

- **[Arcadune](https://github.com/shahrukhmaniyar/Arcadune) by [Shahrukh Maniyar](https://github.com/shahrukhmaniyar)** ([shahrukhmaniyar.com](https://shahrukhmaniyar.com)) &mdash; Upstream 35-system / 52-core Android emulator, RetroAchievements integration, saves and backups manager, cheats engine, controller skins, and [ArcaduneCores](https://github.com/shahrukhmaniyar/ArcaduneCores).
- **[Lemuroid](https://github.com/Swordfish90/Lemuroid) &amp; [LibretroDroid](https://github.com/Swordfish90/LibretroDroid) by Filippo Scognamiglio ([`Swordfish90`](https://github.com/Swordfish90))** &mdash; Original open-source multi-system Android emulator and JNI Libretro bridge, descended from [Retrograde](https://github.com/retrograde/retrograde-android).
- **[Libretro / RetroArch](https://www.libretro.com/) &amp; Core Authors** &mdash; All 52 emulation cores (including [Azahar](https://github.com/azahar-emu/azahar)) are loaded over the standard C Libretro API under their respective open-source or non-commercial licenses (listed in-app under **Settings &gt; Info / About &gt; Emulator Cores &amp; Licenses** and in [docs/HARDCORE_COMPLIANCE_REVIEW.md](docs/HARDCORE_COMPLIANCE_REVIEW.md)).
- **[RetroAchievements (`rcheevos`)](https://github.com/RetroAchievements/rcheevos)** &mdash; Native achievements engine (MIT License).
- **[libretro-database](https://github.com/libretro/libretro-database)** &mdash; Cheat codes database ([CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)).
