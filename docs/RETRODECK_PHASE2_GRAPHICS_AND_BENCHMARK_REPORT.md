# RetroDeck OS Phase 2 — Report Tecnico Pipeline Grafica, Test & Benchmark

- **Target Hardware Principale:** Samsung Galaxy A33 5G (Exynos 1280, Mali-G68 MP4, 2400×1080 @ 90 Hz, futuro ambiente Android 16 AOSP / LineageOS senza GApps).
- **Target Secondario:** Samsung Galaxy S26 (One UI / Android standard).
- **Variante compilata:** `freeDynamicDebug` (100% FOSS, zero dipendenze Google Play Services / GApps).
- **Checkpoint di rollback:** tag Git `checkpoint-pre-phase2-gameplay` (commit `fb84a616`).

---

## 1. Architettura della Pipeline Grafica (Zero Copie CPU, Single-Pass GPU)

### Prima (Baseline Arcadune 1.2.0)
- `MobileGameScreen.kt` disegnava `ConsoleShell` (cornici plastiche, bitmap PNG `SkinArtLoader`, sfondi decorativi) riducendo l'area utile del gioco e precaricando bitmap in RAM all'avvio (`preloadSkinArt()`).
- `VideoLayout` (`libretrodroid/src/main/cpp/videolayout.cpp`) supportava solo `Original` (fit) e `Stretch`, senza `Fill` (crop-to-fill preservando le proporzioni).
- Lo swap degli schermi DS modificava variabili core (`melonds_screen_layout1` / `desmume_screens_layout`) e il 3DS cambiava `citra_layout_option` su rotazione.
- `ImmersiveActivity` usava flag `systemUiVisibility` deprecati senza `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES` né `WindowInsetsControllerCompat`.

### Dopo (RetroDeck OS Phase 2)
1. **Superficie OpenGL ES 3 Fullscreen Edge-to-Edge (`ImmersiveActivity` + `MobileGameScreen`):**
   - Rimossi completamente `ConsoleShell`, cornici decorative, sfondi e precaricamento `SkinArtLoader` in `BaseGameActivity`.
   - `GLRetroView` occupa permanentemente `Modifier.fillMaxSize()` con viewport `(0, 0, 1, 1)` e `preserveEGLContextOnPause = true`.
   - Modalità immersiva moderna: `WindowCompat.setDecorFitsSystemWindows(window, false)`, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`, `WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`.
2. **Tre Modalità Video Native in GPU (`Original` / `Fill` / `Stretch`):**
   - Esteso `libretrodroid/src/main/cpp/videolayout.cpp` con `SCALE_MODE_ORIGINAL (0)`, `SCALE_MODE_STRETCH (1)` e `SCALE_MODE_FILL (2)`.
   - In modalità `Fill`, la geometria dei vertici (single-screen) o le UV sorgente (dual-screen) applicano un ritaglio simmetrico che preserva al 100% il rapporto d'aspetto nativo riempiendo l'intero display **senza deformazioni** e **senza passaggi extra né copie framebuffer**.
3. **Composizione GPU Single-Pass per Nintendo DS & 3DS (`RetroDeckDualScreenEngine`):**
   - Il core resta costantemente in formato impilato canonico (`top-bottom` su melonDS / `top/bottom` su DeSmuME: texture singola `256×400`, Top `y ∈ [0, 0.48]`, Bottom Touch `y ∈ [0.52, 1.0]`; `Default Top-Bottom Screen` su Citra 3DS).
   - **Nessuna seconda istanza dell'emulatore** e **nessun riavvio/riconfigurazione del core** al cambio tra i 4 layout (`Floating Right`, `Floating Left`, `Dual Split`, `Screen Swap`).
   - Il cambio layout aggiorna un singolo array `FloatArray(16)` (2 quad: `[srcX, srcY, srcW, srcH, dstX, dstY, dstW, dstH]`) passato direttamente al GL thread tramite `GLRetroView.screenRegions`, disegnato in un unico pass OpenGL ES 3 sulla stessa texture GPU prodotta dal core.
   - **Proiezione touch e occlusione Z-order:** in `Screen Swap`, il quad flottante dello schermo superiore (indice 1) blocca i tocchi sottostanti, mentre il touch fisico sullo schermo inferiore fullscreen e il Virtual Stylus (via `MOTION_SOURCE_POINTER` diretto in coordinate UV core) mantengono precisione sub-pixel.
4. **Zero-Recomposition Overlay (`RetroDeckTouchOverlay`):**
   - Tutti i controlli virtuali semitrasparenti (opacità default `33%`), il bordo sottile del mini-schermo e il reticolo del Virtual Stylus vengono renderizzati in un singolo `Canvas` vettoriale senza nodi Compose per pulsante e senza blur dinamico costoso.
   - Il frame pacing del core (`FPSSync` / `soundPaced` in `libretrodroid.cpp`) non è stato alterato: viene preservata la frequenza nativa di ogni console senza forzare artificialmente 60 FPS.

---

## 2. Risultati dei Test Automatici (JVM / Gradle)

Eseguiti tramite il wrapper isolato `retrodeck-gradle :lemuroid-app:testFreeDynamicDebugUnitTest :retrograde-app-shared:testDebugUnitTest --no-configuration-cache` (exit code `0`, `BUILD SUCCESSFUL`).

| Suite / Area Verificata | Esito | Evidenza |
|---|---|---|
| Modalità video `Original / Fill / Stretch` (GBA, PSP, PS1, SNES, DS) | **PASS** | `scaleModesMapToNativeAspectOverridesCorrectly`, `singleScreenFitFillStretchMathIsExactOnGalaxyA33` |
| Tutti e 4 i layout Nintendo DS (`Float R`, `Float L`, `Split`, `Swap`) + Split personalizzato | **PASS** | `allFourNintendoDsLayoutsProduceValidSinglePassGpuQuadsAndExactTouchMapping` |
| Editor Mini-Schermo (clamping `15%–50%`, corner snap magnetico, occlusione `Screen Swap`) | **PASS** | `miniScreenResizeRangeAndCornerSnappingWorkAccurately` |
| Shortcut multi-click (`1/2/3/4` click, `Long Press`, filtro `key repeat`, combo `Select+R1`) | **PASS** | `multiClickShortcutRecognizes1_2_3_4ClicksLongPressAndIgnoresRepeat` |
| Controller Detection Engine (GameSir X5 Lite, G8, X2s, Kishi, Backbone, Xbox, PS5, USB HID) | **PASS** | `controllerDetectionClassifiesAllTargetHardwareFamilies` |
| Virtual Stylus (dead zone, sensibilità, accelerazione, drag, auto-hide, coesistenza touch fisico, UV su 4 layout) | **PASS** | `virtualStylusRespectsDeadZoneAccelerationDragAutoHideAndPhysicalTouch` |
| Controlli virtuali multi-touch simultanei + isolamento rigoroso touch DS | **PASS** | `multiTouchSupportsSimultaneousButtonsAndStrictDsTouchIsolation` |
| Persistenza a 3 livelli (`Global < Console < Singolo Gioco`) + sopravvivenza a reload | **PASS** | `threeTierPersistenceRespectsSpecificityHierarchyAndSurvivesReload` |
| Esportazione e validazione bounding-box per tutti i 6 screenshot (`2400×1080`) | **PASS** | `exportAndValidateAllPhase2SceneSnapshots` |
| Regressioni Arcadune esistenti (RetroAchievements Hardcore, Save/State, RTC, Core Fingerprints, DB) | **PASS** | Tutte le suite `:retrograde-app-shared` e `:lemuroid-app` verdi (`0` fallimenti) |

---

## 3. Benchmark Comparativi Misurati

### Micro-Benchmark Pipeline (Misurati su JVM, 25.000 iterazioni per percorso, risoluzione target `2400×1080 @ 90 Hz` = budget frame `11.111 µs`)

| Operazione | Media (µs) | Percentile 99 (µs) | Impatto su Frame 90 Hz (`11.111 µs`) |
|---|---|---|---|
| Cambio layout DS + calcolo quad GPU (`RetroDeckDualScreenEngine.computeComposition`) | **1,045 µs** | **2,845 µs** | **0,009%** (p99: 0,026%) |
| Step Virtual Stylus + proiezione UV core (`RetroDeckVirtualStylus.step`) | **0,960 µs** | **4,148 µs** | **0,008%** (p99: 0,037%) |
| Multi-touch hit-test + routing + isolamento DS (`RetroDeckMultiTouchRouter`) | **3,973 µs** | **20,569 µs** | **0,036%** (p99: 0,185%) |

### Confronto Architetturale Baseline vs RetroDeck OS Phase 2

| Metrica | Baseline Arcadune 1.2.0 | RetroDeck OS Phase 2 |
|---|---|---|
| Precaricamento PNG `SkinArtLoader` all'avvio gioco | Attivo su thread dedicato (decodifica bitmap console) | **Rimosso** (riduzione RAM e I/O all'avvio) |
| Numero nodi Compose controlli durante gameplay | Multi-box + `ConsoleShell` + `ConstraintLayout` | **1 singolo `Canvas` vettoriale** (zero ricomposizioni a riposo) |
| Cambio layout / Swap schermi DS | Aggiornamento variabili core Libretro | **Singolo `FloatArray(16)` GPU** (`1,045 µs` avg, zero core reset) |
| Modalità video GPU | `Original` + `Stretch` | `Original` + **`Fill` (crop-to-fill GPU)** + `Stretch` |

---

## 4. Test ancora da eseguire su Dispositivo Reale & Limitazioni Note

Nel rispetto della direttiva di distinguere con trasparenza ciò che è stato misurato automaticamente da ciò che richiede hardware reale (ADB sospeso durante passaggio Galaxy A33 5G a LineageOS / Android 16 AOSP):

1. **Telemetria hardware reale su Samsung Galaxy A33 5G (Exynos 1280 / Mali-G68 MP4) e Galaxy S26:**
   - FPS reali in sessione prolungata con core `melonDS`, `mGBA`, `PPSSPP`, `PCSX-ReARMed`, `Snes9x`.
   - Frametime medio/p99 via `adb shell dumpsys gfxinfo` (Android 16 AOSP/LineageOS e One UI).
   - Consumo RAM PSS (`dumpsys meminfo`), utilizzo CPU/GPU Mali, temperature SoC e stabilità termica su sessione prolungata (30+ minuti).
   - Latenza end-to-end input USB-C e Bluetooth.
2. **Verifica fisica GameSir X5 Lite USB-C:**
   - Verifica dei codici `KeyEvent` reali esposti da Android 16 AOSP/LineageOS e One UI per i tasti extra del GameSir X5 Lite tramite lo strumento integrato *Quick Menu → Controller & Stylus → Cattura pulsante*.
   - Verifica pratica del compromesso `multiClickWindowMs` (default `320 ms`) con 1/2/3/4 pressioni rapide reali su `L2` e su combo alternative.
3. **Test end-to-end su dispositivo con ROM homebrew e RetroAchievements:**
   - Verifica su dispositivo di save/load state, SRAM, sospensione/ripresa app (`onPause`/`onResume`), hot-plug fisico USB-C/Bluetooth e sessione RetroAchievements Hardcore reale.
4. **Screenshot allegati (`docs/screenshots/phase2/`):**
   - Generati programmaticamente a risoluzione esatta `2400×1080` direttamente dalle coordinate reali prodotte in produzione da `RetroDeckDualScreenEngine` e `RetroDeckTouchLayoutCatalog`. Andranno affiancati da catture reali dal Galaxy A33 5G una volta completata l'installazione di LineageOS.
