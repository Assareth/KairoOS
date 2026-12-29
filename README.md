<div align="center">

# KAIRO OS

**A Landscape-First Liquid-Glass Gaming Handheld Frontend & Android Launcher**

*Built on top of [Arcadune](https://github.com/shahrukhmaniyar/Arcadune) by [Shahrukh Maniyar](https://github.com/shahrukhmaniyar) · Powered by [Lemuroid](https://github.com/Swordfish90/Lemuroid) & [Libretro](https://www.libretro.com/)*

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-56CFF5.svg)](COPYING)
[![Android](https://img.shields.io/badge/Android-6.0%2B-4FE0A0.svg)](https://www.android.com/)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-7CB4FF.svg)](https://developer.android.com/jetpack/compose)
[![Systems](https://img.shields.io/badge/Systems-35%20Consoles%20%7C%2052%20Cores-F0C45A.svg)](#supported-systems)

</div>

---

<p align="center">
  <img src="docs/screenshots/kairo-home.png" alt="KAIRO OS Home with dynamic cover atmosphere, horizontal game carousel, live info panel, and bottom dock" width="49%">
  <img src="docs/screenshots/kairo-settings.png" alt="KAIRO OS Settings with Kairo Ocean, Abyssal Indigo, and Glacier Slate AMOLED themes" width="49%">
</p>

<p align="center">
  <sub><b>Left:</b> KAIRO OS Home in landscape with dynamic artwork atmosphere, cover carousel, live info card, and bottom dock.<br/>
  <b>Right:</b> KAIRO OS Settings with Liquid Glass surfaces and 3 built-in themes (Kairo Ocean, Abyssal Indigo, Glacier Slate AMOLED).</sub>
</p>

---

## What is KAIRO OS?

**KAIRO OS** transforms an Android smartphone with a telescopic controller (GameSir G8/X2, Razer Kishi, Backbone One, BSP D8, or generic HID gamepad) into a dedicated **landscape-first gaming handheld** and **Android Home launcher**.

It pairs a custom **Jetpack Compose Liquid Glass** frontend (zero GPU blur shaders, tuned for smooth 60/90 Hz rendering on mid-range hardware like the Samsung Galaxy A33 5G) with the full multi-system emulation engine, 52 Libretro cores, RetroAchievements integration, cheats, and save manager created by **[Shahrukh Maniyar](https://github.com/shahrukhmaniyar)** in **[Arcadune](https://github.com/shahrukhmaniyar/Arcadune)**.

---

## Key Features

### KAIRO OS Handheld Frontend
- **Landscape-First Android Home Launcher:** Opens directly in `sensorLandscape` and can be set as the default Android Home launcher.
- **Dynamic Artwork Atmosphere:** Samples the focused game's cover art off the main thread (`getPixels` hue histogram + cached downsampled backdrop) to adapt the ambient backdrop and `LocalKairoAccent` in real time.
- **Universal Library & Live Info Panel:** Browse all imported games across every console from one unified Home carousel (or switch to Grid/List view, platform filters, favorites, and instant FTS search). The right-side info panel displays real playtime, platform, developer, last played date, launch count, save status, and RetroAchievements support — **double-tap the info panel** or press **Gioca** to launch.
- **Full Controller & Touch Ergonomics:**
  - `D-pad / Left Stick`: browse covers, tabs, and menus
  - `L1 / R1`: switch between **Home**, **Importa**, **Trofei**, **Browser**, and **Impostazioni**
  - `A / Tap`: select & confirm · `B / Back`: go back cleanly · `X`: focus panel · `START`: game options · `Y`: RetroAchievements
  - Bottom **Kairo Dock** with **App** (installed Android apps), **Controller** (live input inspector & button tester), and **Gallery** (save-state screenshot viewer).
- **3 Liquid-Glass Themes + Lightweight Graphics Mode:**
  - **Kairo Ocean** — deep ocean translucent glass & glacial cyan accents
  - **Abyssal Indigo** — midnight indigo glass & sky-blue highlights
  - **Glacier Slate (AMOLED)** — pure black base with crisp glass surfaces
  - **Grafica leggera** — disables animations and dynamic backdrop for maximum battery/performance.
- **Custom Compose `Modifier.Node` Performance Pipeline:** `Modifier.kairoGlass` is implemented as a single `DrawModifierNode` + `CompositionLocalConsumerModifierNode` with cached `Brush`/`Path` objects, zero `Modifier.composed` overhead, Draw-phase deferred animations (`graphicsLayer`), and virtualized `LazyColumn`/`LazyRow`/`LazyVerticalGrid` layouts.

### Emulation & Gameplay Engine (Powered by Arcadune & Lemuroid)
- **35 Emulated Systems across 52 Libretro Cores:** 29 built-in default cores + 23 on-demand alternative cores (`Settings > Change Cores`).
- **Dynamic Dual Screen (DS / 3DS) & Virtual Stylus:** Fullscreen GPU pipeline with resizable/draggable floating second screen, touch overlay, and in-game Quick Menu.
- **Native RetroAchievements (`rcheevos 12.5`):** Hardware-backed Android Keystore encrypted sign-in, Rich Presence, offline unlock queue, and in-game trophy browser.
- **Portable Saves & Backups:** Raw `.srm` export/import, folder export, and full `.zip` backup/restore.
- **Built-in Cheats & 30-Second Rewind:** Online Libretro cheat database, custom codes, and real-time rewind on supported consoles.

---

## Supported Systems

| System | Built-In Default Core | On-Demand Alternative Cores |
|---|---|---|
| **Atari 2600 / 5200 / 7800 / 8-bit / Lynx** | `Stella`, `a5200`, `ProSystem`, `Atari800`, `Handy` | `Stella 2014`, `Gearlynx` |
| **NES / FDS** | `FCEUmm` | `Mesen`, `Nestopia UE`, `QuickNES` |
| **Super Nintendo (SNES)** | `Snes9x` | `Beetle Supafaust`, `bsnes` |
| **Nintendo 64 (N64)** | `Mupen64Plus-Next` | `ParaLLEl N64` |
| **Game Boy / Game Boy Color** | `Gambatte` | `armGBA`, `SameBoy`, `Gearboy`, `VBA-M` |
| **Game Boy Advance (GBA)** | `mGBA` | `armGBA`, `gpSP`, `VBA-M`, `Beetle GBA` |
| **Nintendo DS (NDS)** | `melonDS` | `DeSmuME` |
| **Nintendo 3DS (3DS)** *(ARM64)* | `Citra` | `Azahar` |
| **PlayStation (PSX)** | `PCSX-ReARMed` | `SwanStation`, `Beetle PSX` |
| **PlayStation Portable (PSP)** | `PPSSPP` | — |
| **Sega SMS / GG / SG-1000 / Genesis / CD / 32X** | `Genesis Plus GX`, `PicoDrive` | `Gearsystem`, `BlastEm`, `PicoDrive` |
| **Sega Saturn / Dreamcast** | `YabaSanshiro`, `Flycast` | `Beetle Saturn` |
| **PC Engine / 3DO / Neo Geo Pocket / WonderSwan** | `Beetle PCE Fast`, `Opera`, `Beetle NeoPop`, `Beetle Cygne` | `Beetle PCE`, `RACE` |
| **ColecoVision / C64 / Apple II / MSX / MS-DOS** | `Gearcoleco`, `VICE x64`, `AppleWin`, `fMSX`, `DOSBox-Pure` | — |
| **Arcade** | `FBNeo`, `MAME 2003-Plus` | — |

---

## Build from Source

Requires **JDK 17**, **Android SDK**, and **NDK 26.3.11579264**.

```bash
git clone --recurse-submodules https://github.com/Assareth/KairoOS.git
cd KairoOS

# Lite APK (downloads cores on demand)
./gradlew :lemuroid-app:assembleFreeDynamicDebug

# Full APK (29 default cores bundled + 23 optional on demand)
./gradlew :lemuroid-app:assembleFreeBundleRelease

# Run JVM unit tests
./gradlew :lemuroid-app:testFreeDynamicDebugUnitTest :retrograde-app-shared:testDebugUnitTest
```

---

## Credits & Upstream Attribution

**KAIRO OS** would not exist without the extraordinary open-source work of the emulator and frontend authors who built its foundation. Full credit for the emulation architecture, cores, and upstream platform goes to them:

- **[Arcadune](https://github.com/shahrukhmaniyar/Arcadune) by [Shahrukh Maniyar](https://github.com/shahrukhmaniyar)** ([shahrukhmaniyar.com](https://shahrukhmaniyar.com)) — Creator and maintainer of Arcadune, the 35-system / 52-core Android emulator, console controller skins, RetroAchievements integration, saves & backups manager, cheats engine, and [ArcaduneCores](https://github.com/shahrukhmaniyar/ArcaduneCores).
- **[Lemuroid](https://github.com/Swordfish90/Lemuroid) & [LibretroDroid](https://github.com/Swordfish90/LibretroDroid) by Filippo Scognamiglio ([`Swordfish90`](https://github.com/Swordfish90))** — Original open-source Android multi-system emulator and JNI Libretro bridge, descended from [Retrograde](https://github.com/retrograde/retrograde-android).
- **[Libretro / RetroArch](https://www.libretro.com/) & Core Authors** — All 52 emulation cores are built from upstream open-source projects and loaded over the standard C Libretro API under their respective licenses (listed inside the app under **Impostazioni > Info / About > Emulator Cores & Licenses** and in [docs/HARDCORE_COMPLIANCE_REVIEW.md](docs/HARDCORE_COMPLIANCE_REVIEW.md)).
- **[RetroAchievements (`rcheevos`)](https://github.com/RetroAchievements/rcheevos)** — Native achievements engine (MIT License).
- **[libretro-database](https://github.com/libretro/libretro-database)** — Cheat codes database (CC BY-SA 4.0).

---

## License

KAIRO OS is free software released under the **[GNU General Public License v3.0](COPYING)**, preserving all original upstream copyright notices and GPLv3 §4–5 modification disclosures.

See [PRIVACY.md](PRIVACY.md) for details on local storage, optional network endpoints, and credential protection.
