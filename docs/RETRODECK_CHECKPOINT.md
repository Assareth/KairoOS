# RetroDeck OS — Checkpoint di Sviluppo (Fase 2 Completata — 2026-12-29)

- **Branch:** `retrodeck-os-redesign`
- **Tag rollback pre-Fase 2:** `checkpoint-pre-phase2-gameplay` (`fb84a616`)
- **Tag baseline upstream:** `baseline-arcadune-1.2.0` (`36bdd7bd`, Arcadune 1.2.0, GPLv3)
- **Percorso homeserver Ubuntu:** `/home/ersi/ai-infra/projects/retrodeck-os/`
- **Toolchain isolata homeserver:** `/home/ersi/.local/retrodeck-toolchain/` (`Temurin JDK 17.0.21.1`, `Android SDK 35`, `Build-Tools 34.0.0 / 35.0.0`, `NDK 26.3.11579264`, `CMake 3.22.1`, configurata via `local.properties` + wrapper obbligatorio `retrodeck-gradle`)
- **APK aggiornato (`freeDynamicDebug`, 100% FOSS senza GApps):**
  - Percorso: `lemuroid-app/build/outputs/apk/freeDynamic/debug/Arcadune-freeDynamicDebug.apk`
  - Dimensione: `40.978.560` byte (~39,1 MiB; `-885 KB` rispetto alla baseline Fase 1)
  - SHA-256: `7b538521fb85adec3d9bbe8be0db9312042d620daa7b2016ae483d950137fafb`

## Attività completate — Fase 2 (Gameplay Fullscreen, Dynamic Dual Screen & Controller Engine)

1. **Toolchain Android/NDK isolata sul homeserver:** installata senza modificare servizi di sistema o Docker/Tailscale; build native C++ `libretrodroid` (`arm64-v8a`, `armeabi-v7a`) verificate tramite `retrodeck-gradle`.
2. **Gameplay Fullscreen Edge-to-Edge & Pipeline Video GPU (`Original` / `Fill` / `Stretch`):**
   - Rimossi cornici decorative, `ConsoleShell`, sfondi superflui e precaricamento bitmap `SkinArtLoader` durante il gameplay.
   - Esteso `libretrodroid` (`videolayout.h/.cpp`, `video.h/.cpp`, `libretrodroid.cpp`) con modalità nativa `SCALE_MODE_FILL` (crop-to-fill GPU che preserva il rapporto d'aspetto senza deformazioni e senza passaggi extra).
   - Aggiornato `ImmersiveActivity.kt` a `WindowCompat` + `WindowInsetsControllerCompat` + `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES` (piena compatibilità Android 16 AOSP/LineageOS e Samsung One UI).
3. **Dynamic Dual Screen Nintendo DS & 3DS (`RetroDeckDualScreenEngine.kt`):**
   - 4 layout intercambiabili istantaneamente senza riavvio o reset del core (`Floating Right`, `Floating Left`, `Dual Split`, `Screen Swap`), composti in GPU in un unico pass via `GLRetroView.screenRegions`.
   - Occlusione Z-order in `Screen Swap` e proiezione touch sub-pixel su tutti i layout.
   - Editor dedicato del mini-schermo (`RetroDeckMiniScreenEditor.kt`): drag libero, pinch-to-resize (`15%–50%`), corner snap, proporzioni (`4:3`, `1:1`, `16:10`, `16:9`), opacità bordo, split ratio (`25%–75%`) e preset salvabili.
4. **Controller Detection Engine & Shortcut Multi-Click (`RetroDeckControllerEngine.kt`, `RetroDeckShortcutEngine.kt`):**
   - Riconoscimento nativo `InputManager` per GameSir X5 Lite, G8, X2/X2s, Razer Kishi, Backbone One, Xbox, PlayStation, Nintendo/8BitDo, Bluetooth e USB HID.
   - Auto-hide / auto-restore controlli virtuali su hot-plug senza riavviare l'emulatore, pulizia immediata di tutti gli input premuti su disconnessione (zero tasti bloccati) e opzione *Pausa su disconnessione*.
   - Shortcut rimappabile `1/2/3/4 click` + `Long Press`, filtro `key repeat`, combinazioni alternative (`Select+R1`, `L1+R1`, ecc.), cattura tasto live per GameSir X5 Lite e pulsante touch opzionale `LAYOUT`.
5. **Controlli Virtuali Fullscreen Semitrasparenti & Editor Completo (`RetroDeckTouchLayoutEngine.kt`, `RetroDeckTouchOverlay.kt`, `RetroDeckTouchEditor.kt`):**
   - Opacità iniziale `33%`, rendering in singolo `Canvas` vettoriale, multi-touch simultaneo reale e isolamento rigoroso tra controlli virtuali e schermo touch DS.
   - Editor per singolo pulsante: posizione, scala (`55%–180%`), opacità (`10%–95%`), nascondi/mostra, *Visibile anche con controller* e ripristino.
6. **Virtual Stylus (`RetroDeckVirtualStylus.kt`):**
   - Analogico destro con sensibilità, dead zone, accelerazione opzionale, pulsante tocco/pressione prolungata/trascinamento rimappabile, auto-hide e coesistenza col touch fisico.
7. **Quick Menu In-Game & Persistenza a 3 Livelli (`RetroDeckQuickMenu.kt`, `RetroDeckGameplayConfig.kt`):**
   - Stile DS/PSP glass moderno navigabile da controller (`L1/R1`, D-Pad, `A/B`), rispetto rigoroso di **RetroAchievements Hardcore** (carica stato bloccato in Hardcore), volume live e accesso completo a impostazioni emulatore.
   - Persistenza multi-processo (`Harmony SharedPreferences`) su 3 livelli: **Globale < Console < Singolo Gioco**.
8. **Test, Benchmark, Screenshot & Documentazione:**
   - Suite `:lemuroid-app:testFreeDynamicDebugUnitTest` e `:retrograde-app-shared:testDebugUnitTest`: **PASS** (`0` fallimenti).
   - 6 screenshot verificati a `2400×1080` in `docs/screenshots/phase2/`.
   - Documentazione: `docs/RETRODECK_SHORTCUTS_AND_STYLUS.md` e `docs/RETRODECK_PHASE2_GRAPHICS_AND_BENCHMARK_REPORT.md`.

## Prossimi passi (quando il dispositivo fisico sarà pronto)

1. Test su **Samsung Galaxy S26** tramite APK scaricabile da Tailscale Serve (modalità app normale, non launcher).
2. Al rientro del **Samsung Galaxy A33 5G** su **LineageOS (Android 16 AOSP senza GApps)**: riesecuzione validazione reale con **GameSir X5 Lite USB-C**, cattura tasti fisici, screenshot reali da dispositivo, telemetria FPS/frametime/RAM/temperature su sessioni prolungate con ROM homebrew (`melonDS`, `mGBA`, `PPSSPP`, `PCSX-ReARMed`, `Snes9x`).
