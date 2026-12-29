# KAIRO OS — Audit Indipendente Completo del Repository & Ingegneria di Sistema

**Data audit:** 2026-12-29  
**Repository:** `/home/ersi/ai-infra/projects/retrodeck-os` (`branch: retrodeck-os-redesign`)  
**Commit di riferimento:** `188dde59` — tag annotato `checkpoint-kairo-pacing-adpf-stable` (`4ccbde33` → `188dde59`)  
**Baseline upstream confrontata:** `baseline-arcadune-1.2.0` (`36bdd7bd`, 10 commit / 498 file modificati / `+236.882` / `-1.412` righe)  
**Modalità:** Revisione indipendente **read-only** (nessuna modifica al codice sorgente, nessuna installazione APK, nessun commit/push, nessuna alterazione di cache o salvataggi).

---

## Indice

1. [Sintesi Esecutiva & Separazione delle Responsabilità](#1-sintesi-esecutiva--separazione-delle-responsabilità)
2. [Analisi del Commit `188dde59` (26.100 righe), File Modificati e File Non Tracciati](#2-analisi-del-commit-188dde59-26100-righe-file-modificati-e-file-non-tracciati)
3. [Revisione per Area Tecnica (Sezioni 1–8)](#3-revisione-per-area-tecnica-sezioni-18)
   - [3.1 Architettura Generale, Dipendenze, Codice Morto e Regressioni Upstream](#31-architettura-generale-dipendenze-codice-morto-e-regressioni-upstream)
   - [3.2 Motore di Emulazione Nativo (C++/JNI/Libretro/Audio/GL)](#32-motore-di-emulazione-nativo-cjniliretroaudiogl)
   - [3.3 Revisione Critica delle 13 Ottimizzazioni Recenti](#33-revisione-critica-delle-13-ottimizzazioni-recenti)
   - [3.4 Anomalie Osservate: KAIRO OS vs ROM `infinity_a33x` / `Floppy-V` / `GameSpace` vs Errori ADB](#34-anomalie-osservate-kairo-os-vs-rom-infinity_a33x--floppy-v--gamespace-vs-errori-adb)
   - [3.5 Shader, Pipeline Grafica, Cache Azahar e Fattibilità Shader Forge](#35-shader-pipeline-grafica-cache-azahar-e-fattibilità-shader-forge)
   - [3.6 Launcher Compose, UI Gameplay, Controller e Ciclo di Vita](#36-launcher-compose-ui-gameplay-controller-e-ciclo-di-vita)
   - [3.7 Sicurezza, Infrastruttura, Build, Dipendenze e Licenze](#37-sicurezza-infrastruttura-build-dipendenze-e-licenze)
   - [3.8 Revisione Critica di Test e Benchmark](#38-revisione-critica-di-test-e-benchmark)
4. [Catalogo Completo dei Problemi Individuati](#4-catalogo-completo-dei-problemi-individuati)
   - [Critical (11)](#critical)
   - [High (21)](#high)
   - [Medium (19)](#medium)
   - [Low (10)](#low)
   - [Informational & Sospetti Tecnici (4)](#informational--sospetti-tecnici)
5. [Roadmap degli Interventi (Ordinata per Impatto, Rischio e Priorità)](#5-roadmap-degli-interventi-ordinata-per-impatto-rischio-e-priorità)
6. [Perimetro Effettivamente Analizzato e Limiti della Verifica](#6-perimetro-effettivamente-analizzato-e-limiti-della-verifica)

---

## 1. Sintesi Esecutiva & Separazione delle Responsabilità

La verifica indipendente su codice sorgente, cronologia Git, manifest, build Gradle/CMake, suite di test e tutti i file CSV/JSON/snapshot grezzi dei benchmark ha evidenziato **65 rilievi tecnici verificati** (`11 Critical`, `21 High`, `19 Medium`, `10 Low`, `4 Informational/Sospetti`).

### Quattro conclusioni chiave che ribaltano assunzioni dei report precedenti

1. **Il bug `OomAdjuster` (`intermediate-top-activity` → `/foreground` sui soli Cortex-A55) NON è risolto in `188dde59`.**  
   Il commit aggiunge solo `android:appCategory="game"` e la riapplicazione di `GameDisplayModeController` in `onWindowFocusChanged`, che non forzano alcun ricalcolo di `OomAdjuster`. Inoltre, esistono probabili fattori scatenanti lato KAIRO (architettura multi-processo `:game` + avvio immediato di `GameService` con `startForeground(FOREGROUND_SERVICE_TYPE_DATA_SYNC)` dentro `BaseGameActivity.onCreate()` durante la transizione da `MainActivity` `singleTask`/`CATEGORY_HOME` senza `screenOrientation` dichiarata su `GameActivity`).
2. **L'ottimizzazione ADPF (`PerformanceHintManager`) introdotta in `188dde59` è strutturalmente errata e non dimostrata sul dispositivo.**  
   `GLRetroView.kt:621-624` cronometra `LibretroDroid.step()`, che in modalità `CLOCK` (tutti i display 90/120 Hz, incluso Galaxy A33 5G, e tutte le console 59.73 Hz GB/GBC/GBA) include `fpsSync->wait()` (`std::this_thread::sleep_until`). ADPF riceve quindi ~`16.67 ms` di "lavoro" anche su frame da `2 ms`, spingendo i governor verso l'over-boost perenne. Sui dati grezzi A33 (`kairo_opt_adpf_prio_35s_summary.json:123`), `GLThread` ha comunque `uclamp_min: 0` (nessuna prova che `createHintSession()` abbia restituito una sessione non-nulla) e il guadagno CPU misurato (`dune.debug:game` `8.2% → 1.9%`, `vol_sw 5395 → 291`) è dovuto alla sostituzione delle coroutine con `tryEmit`, non ad ADPF — mentre `low1_mean_fps` è in realtà regredito (`43.76 → 40.33 FPS`).
3. **I benchmark precedenti contengono errori metodologici gravi e gonfiamento degli FPS fino a `+32.9%`.**  
   - In `baseline-2026-12-29/raw/as_cold_65s_frames.csv:415-416`, un freeze reale di **`11.039,6 ms`** è stato registrato come `delta_ms = 11.156 ms`, gonfiando gli FPS dichiarati da `29.22` a `38.83 FPS` (`+32.9%`) e dimezzando `ft_max_ms` (`5932 ms` invece di `11040 ms`). Lo stesso errore compare in `as_fixed_cold_65s_frames.csv` (`10.025 ms` → `11.2 ms`, `+17.8%`).
   - Il picco `278.778 ms` di `kairo_mk7_final_idle_30s` **non** avviene "all'avvio del polling" come sostenuto in `FRAME_PACING_REPORT.md:55`, bensì a **riga 853 (`t = 13.598 s`, metà run)** durante uno stallo del collector.
   - Tutti i benchmark hanno eseguito APK `FreeDynamicDebug` (`android:debuggable=true`, no R8, no Baseline Profile) e hanno misurato esclusivamente **Presentation FPS** di SurfaceFlinger, confondendolo con Core FPS e New Video Frame FPS.
4. **Esistono crash/UAF/corruzioni critiche nel motore nativo `libretrodroid` e nella UI KAIRO mai intercettate dai test:**  
   - `fdsan` `SIGABRT` garantito su Android 11+ (`targetSdk=35`) in `Utils::readFileAsBytes(int)` e double-close in `VFS::virtualOpen`/`retro_vfs_file_close_impl`.
   - Spirale di sovraccarico `MAX_CATCH_UP_FRAMES = 4` in `FPSSync` (da 22 ms a blocchi da 88 ms / 11 FPS).
   - UAF in `Oboe` (`~Audio()` distrugge `latencyTuner` prima di `stream->close()`; `onErrorAfterClose` rialloca `fifoBuffer` senza lock).
   - Schermo nero permanente su perdita contesto EGL (`GLRetroView.kt:651`).
   - `LibretroDroid_unserializeSRAM` in JNI scarta il valore di ritorno `false` e ritorna sempre `JNI_TRUE`.
   - `TVGameActivity` completamente bloccata su Pause/Menu/Back (menu invisibile + emulazione congelata).
   - `RetroDeckTouchEditor` annulla il drag al frame 1; `RetroDeckMiniScreenEditor` cattura `composition` stantia; `GameMenuActivity` applica `FLAG_BLUR_BEHIND` sul framebuffer di gioco violando le direttive KAIRO.

### Matrice di Attribuzione: KAIRO OS vs ROM/Kernel vs Misurazione

| Categoria | Problemi Confermati |
|---|---|
| **Difetti propri di KAIRO OS / Fork** | ADPF include `sleep_until` + race + target fisso 60 Hz; `OomAdjuster` non risolto + trigger multi-processo/`:game` + `GameService` FGS in `onCreate`; `GameDisplayModeController` forza 90 Hz (judder 3:2) su pannelli 60/90 Hz sani + `activeMode` stantia; opzioni Azahar `citra_use_acc_mul` / `citra_use_hw_shader_cache` disallineate; `CorePerfTracker` azzera freeze `>500 ms`; `RetroDeckPerfOverlay` ricompone `MobileGameScreen` a 2 Hz; `TVGameActivity` rotta; drag `RetroDeckTouchEditor` & `RetroDeckMiniScreenEditor` rotti; `FLAG_BLUR_BEHIND` in `GameMenuActivity`; violazione contratto UX (double-tap su pannello avvia gioco); listener/receiver attivi in background; leak `AudioTrack` in `RetroDeckSoundEffects`; `AppUpdater` punta a upstream Arcadune + `REQUEST_INSTALL_PACKAGES` rimosso; `GameLoader` non verifica SHA-256 dei core non-Azahar e fa fallback offline ad Azahar non verificato; `-dontoptimize` in ProGuard; `GameDisplayModeController` e `MobileGameScreen` ignorano le skin modificate in Impostazioni. |
| **Difetti ereditati da upstream (LibretroDroid / Arcadune / Lemuroid)** | `fdsan` SIGABRT (`utils.cpp`, `vfs.cpp`); spirale `MAX_CATCH_UP_FRAMES = 4` (`fpssync.cpp`); UAF Oboe `Audio` (`audio.h`, `audio.cpp`); EGL context-loss black screen (`GLRetroView.kt`); data race UI↔GLThread (`Input`, `setShaderConfig`, `onTouchEvent`, `pause`/`resume`, `Environment::variables`) + OOB `pads[port]`; `unserializeSRAM` JNI ignora `false`; `edgesWeights[4]` non inizializzato in `CUT3` + div-by-zero in `CUT2`/`CUT3`; leak GPU/FBO/shader in `Video`/`FramebufferRenderer`/`ImmersiveMode`; chiamate GLES 3.0 su contesto ES 2.0; `retro_disk_control_callback` dangling stack pointer; mutazione in-place del framebuffer `const void*` del core; `SavesArchive` zip-bomb su `backup-info.json`; dipendenze con CVE (`OkHttp 4.9.1`, `Okio 2.10.0`, `Guava 30.1.1`). |
| **Difetti specifici di ROM `infinity_a33x` / Kernel `Floppy-V` / `GameSpace`** | Scanout hardware 60 Hz fittizio su pannello A33 (`actual_present_ns` sempre multipli di `11.151 ms` / `89.68 Hz` anche in `modeId=2` 60 Hz); partizionamento `cpuset` anomalo (`/foreground`=`0-5` solo A55, `/system-background`=`6-7` solo A78); mancata promozione `OomAdjuster` da `intermediate-top-activity` fino ad apertura `NotificationShade`; `GameSpace` Mode 1 ("Standard") che fissa A55 a `2002 MHz` e A78 a `2288–2400 MHz` (`100%` TIS, `BIG 75 °C`, `-225 mAh/10 min` ≈ `5.0 W`); capping silenzioso Floppy-V (`p6_cur=2112 < p6_min=2288` con `cool_cpufreq1=0` e `tstat=0`). |
| **Errori di Misurazione / Test / Benchmark** | Cancellazione silenziosa di freeze `>10 s` nei CSV (`+32.9%` FPS fittizi); ring overflow BLAST (`~62` frame) iniettati in `delta_ms` e attribuiti erroneamente all'avvio polling; confusione tra Presentation FPS, Core FPS e New Video Frame FPS; quantizzazione fuel-gauge `5–10 mAh` usata per stimare Watt su 35 s; contaminazione self-match `adbd` su `ur_cum`/`sw_cum`; benchmark eseguiti su APK `debug`; micro-benchmark JVM x86 presentato come budget 90 Hz A33; test falsi positivi (`AlternativeCoresArchitectureTest`, `GameSystemsAndScannerTest`, `GameDisplayModePolicyTest`, `RetroDeckPerfOverlayTest`). |

---

## 2. Analisi del Commit `188dde59` (26.100 righe), File Modificati e File Non Tracciati

### 2.1 Composizione delle 26.100 righe aggiunte in `188dde59`

Il commit `188dde59` modifica **59 file (`+26.100` / `-9` righe)**, di cui:
- **Codice sorgente e test effettivi (6 file, `+436` / `-9` righe — 1.67% del diff):**
  - `lemuroid-app/src/main/AndroidManifest.xml` (`+1`)
  - `lemuroid-app/.../GameActivity.kt` (`+40`)
  - `lemuroid-app/.../MobileGameScreen.kt` (`+2`)
  - `lemuroid-app/.../GameDisplayModeController.kt` (`+254`)
  - `lemuroid-app/.../GameDisplayModePolicyTest.kt` (`+59`)
  - `libretrodroid/.../GLRetroView.kt` (`+80` / `-9`)
- **Report e dump grezzi benchmark (53 file, `+25.664` righe — 98.33% del diff):**
  - `docs/KAIRO_CHECKPOINT_AND_ROADMAP.md` (`+73`), `FRAME_PACING_REPORT.md` (`+77`), `SESSION_REPORT.md` (`+155`)
  - **50 file grezzi** CSV/JSON/txt (`+25.359` righe) committati direttamente in Git (che si sommano ad altri `~200.000+` righe di dump grezzi dei commit `8dbf08ad` e `cb10b71e`, portando `docs/` a `12 MB` e `.git` a `83 MB`).

### 2.2 File modificati ma non committati (`git status`)

1. **`M gradle.properties`** (`+10` / `-6`): forza `org.gradle.parallel=false`, `org.gradle.workers.max=2`, `-Xmx2048m`, `kotlin.compiler.execution.strategy=in-process`, `kotlin.daemon.jvmargs=-Xmx1280m`. Necessario sull'homeserver (Ryzen 3 4300U / 14 GiB RAM) per `AGENTS.md`, ma tenerlo come modifica unstaged su file tracciato espone al rischio di commit accidentale (`git add -A`) che penalizzerebbe workstation/CI più potenti.
2. **`M gradlew`** (`+16`): inietta `RETRODECK INFRA GUARD` per ri-eseguire via `retrodeck-gradle` / `retrodeck-build.slice`. Portabile su sistemi senza `retrodeck-gradle`, ma anch'esso sporca permanentemente il working tree.

### 2.3 File non tracciati esclusi dal commit (`??`)

| Percorso non tracciato | Contenuto & Valutazione |
|---|---|
| `optimizer/` (~35 file, 228 KB) | Progetto Python autonomo **RAOP 0.2.0** ("RetroDeck Android Optimizer", licenza **MIT** dentro un repo **GPLv3**). Presenta 3 rischi concreti se eseguito su `SM-A336B`: (1) `optimizer/raop/transport.py:6` invoca `adb` direttamente bypassando `retrodeck-adb` e `retrodeck-device-lock`; (2) `optimizer/raop/performance.py:18` misura `dumpsys gfxinfo framestats` (processo main HWUI, completamente cieco ai frame `GLSurfaceView` BLAST di `:game`); (3) `manifests/policy.json` e `profiles/scope.json` puntano a pacchetti stock One UI (`gos`, `gametools`, `bixby`), non `infinity_a33x`. Attualmente bloccato in scrittura perché `profiles/firmware.json` è `[]`. Non appartiene a questo repository. |
| `docs/screenshots/arcadune-index/` (4.0 MB, incl. `nav-before.mp4`, `gfxinfo.txt`, PNG) | Artefatti temporanei di una iterazione precedente (Arcadune Index su S26), obsoleti rispetto alla direzione KAIRO. |
| `.opencode/skills/*` (9 skill symlink/copy) | Configurazione locale di agente IA che duplica `.agents/skills/*` (già tracciata per 8.0 MB nel repo!). |
| `AGENTS.md`, `docs/DEVICE_TESTING_A33.md`, `docs/REMOTE_BUILD_WINDOWS_DESIGN.md`, `docs/design/KAIRO_REFERENCE.jpg` | Documentazione operativa/infrastrutturale di progetto attualmente non versionata (a rischio perdita su `git clean`). |
| `docs/ARCADUNE_INDEX.md`, `docs/superpowers/plans/2026-12-29-*.md` | Documenti di pianificazione temporanei/obsoleti. |

---

## 3. Revisione per Area Tecnica (Sezioni 1–8)

### 3.1 Architettura Generale, Dipendenze, Codice Morto e Regressioni Upstream

- **Architettura modulare**: 10 moduli Gradle (`:libretrodroid`, `:retrograde-util`, `:retrograde-app-shared`, `:lemuroid-touchinput`, `:lemuroid-app`, `:lemuroid-metadata-libretro-db`, `:lemuroid-app-ext-free`, `:lemuroid-app-ext-play`, `:bundled-cores`, `:baselineprofile`). Il submodule `lemuroid-cores` (`ArcaduneCores.git`) è vuoto/non inizializzato localmente e ha 4 symlink rotti che tengono spenta la CI GitHub (`.github/workflows/checks.yml:5-9`).
- **Identità applicativa ancora bloccata su Arcadune**: `applicationId = "io.github.shahrukhmaniyar.arcadune"` (`lemuroid-app/build.gradle.kts:39`), `rootProject.name = "Arcadune"`, output `Arcadune.apk` / `Arcadune-full.apk`, deep link `arcadune://`, `AppUpdater` collegato a `shahrukhmaniyar/Arcadune` — impedisce l'installazione affiancata con Arcadune e causa conflitti di aggiornamento.
- **Codice morto / duplicato su larga scala**:
  - `dev.chrisbanes.haze:haze:1.6.10` (`lemuroid-app/build.gradle.kts:201`) è usato **solo** dal file morto `LibraryScreen.kt` (~1.280 righe).
  - `LibraryScreen.kt`, `LibraryViewModel.kt`, `GameScreenLayout.kt` (182 righe), `SkinEditorOverlay` (`SkinEditor.kt`), `ArcaduneSkinView`, `BaseGameActivity.preloadSkinArt()`, `BaseGameScreen.LoadingIndicatorOverGame` hanno zero chiamanti in produzione.
  - `MainActivity.onCreate` esegue comunque `prewarmControllerGallery` (2.5 s dopo l'avvio) per 34 skin Arcadune mai renderizzate da `MobileGameScreen`.
  - `GameViewModelTouchControls` resta attaccato al lifecycle di `BaseGameActivity` (`BaseGameScreenViewModel.kt:780`) avviando coroutine per flussi mai raccolti da `MobileGameScreen`.
- **Regressioni rispetto agli upstream (Arcadune 1.2.0 / Lemuroid / LibretroDroid / Azahar)**:
  1. `TVGameActivity` (Leanback) rotta su Pause/Menu/Back (blocco emulazione con menu invisibile).
  2. `AppUpdater` rotto perché `REQUEST_INSTALL_PACKAGES` è stato rimosso dal manifest (`AndroidManifest.xml:26`).
  3. Microfono Nintendo DS disabilitato (`RECORD_AUDIO` rimosso in `AndroidManifest.xml:24`).
  4. ADPF introdotto con bug di misurazione (`sleep_until` incluso nel tempo lavoro).
  5. Impostazioni "Skin e layout comandi touch" scollegate dal nuovo motore overlay `MobileGameScreen`.
  6. `GameDisplayModeController` introduce judder 3:2 su pannelli 60/90 Hz funzionanti.
  7. Opzioni 3DS Azahar `citra_use_acc_mul` / `citra_use_hw_shader_cache` inefficaci (legacy Citra).
  8. Schermo di caricamento rimosso su `GameActivity` (`showsScreenWhileLoading = true` senza skin né spinner).

### 3.2 Motore di Emulazione Nativo (C++/JNI/Libretro/Audio/GL)

- **Ciclo `retro_run()` & `FPSSync` (`MAX_CATCH_UP_FRAMES = 4`)**:  
  Dimostrato matematicamente in `fpssync.cpp:25-83` + `libretrodroid.cpp:748-820` che il catch-up multi-frame **amplifica** le situazioni di sovraccarico invece di risolverle. Quando `T_run = 22 ms` supera il budget `16.67 ms` (in `CLOCK` mode su A33 90 Hz o in VSync con overshoot anche di soli `1.3 ms`), il ritardo accumulato forza `frames = 2 → 3 → 4` esecuzioni consecutive di `retro_run()` (fino a `88 ms` di blocco, `11.3 FPS` di presentazione, `coreLock` trattenuto per `88 ms`), perché `skipVideoFrame = true` salta solo il blit finale (`libretrodroid.cpp:898`) dopo che il core ha già eseguito l'intera simulazione CPU+GPU!
- **Audio/Video sync & Oboe (`audio.h`, `audio.cpp`)**:  
  - **UAF distruttore**: `audio.h:194-195` distrugge `latencyTuner` prima di `stream->close()` mentre il callback real-time `onAudioReady()` può ancora eseguire `latencyTuner->tune()`.
  - **UAF cambio rotta audio**: `onErrorAfterClose()` (`audio.cpp:652-662`) e `Audio::start()` riallocano `fifoBuffer` e scratch buffer senza lock mentre `GLThread` chiama `Audio::write()`.
  - **Null deref**: `Audio::write()` (`audio.cpp:135`) dereferenzia `fifoBuffer` senza controllo se `openManagedStream` fallisce.
  - Il catch-up a 4 frame scarica burst di 4 frame audio scatenando `OVERFILL_TRIM_RATIO` fade-out/glitches.
- **Crash `fdsan` e gestione FD (`utils.cpp`, `vfs.cpp`, `GLRetroView.kt`)**:  
  - `Utils::readFileAsBytes(int)` (`utils.cpp:36-44`): apre `fdopen(fd, "r")` (tag `FDSAN_OWNER_TYPE_FILE`) e poi chiama raw `close(fd)` → `SIGABRT` fatale su Android 11+ (`targetSdk=35`), più leak di `FILE*` e `ftell()` 32-bit.
  - `VFS::virtualOpen` (`vfs.cpp:173-194`) vs `retro_vfs_file_close_impl` (`vfs_implementation.c:563-590`): imposta sia `stream->fp` che `stream->fd` sullo stesso `duplicateFD` → `fclose` + `close` (double-close → `fdsan` SIGABRT su fd riutilizzato da altri thread), più `free()` su oggetto allocato con `new`, più corruzione dell'offset file condiviso tra `dup()` multipli.
  - Leak di `ParcelFileDescriptor` in `GLRetroView.kt:673-678` se `detachFd()` o `LibretroDroid.create()` falliscono.
- **EGL/GLES & Ricreazione Activity**:  
  - Perdita contesto EGL → schermo nero permanente (`GLRetroView.kt:651` ritorna subito se `isGameLoaded == true`, saltando `LibretroDroid.onSurfaceCreated()` e `hw_context_reset()`).
  - `Activity.recreate()` (o config change non gestita come `grammaticalGender` API 34+) → `IllegalStateException("Game is not loaded.")` in `GameViewModelRetroGameView.kt:198-199` + `ParcelFileDescriptor` già staccati.
  - `GLRetroView.destroySynchronously()` dopo `750 ms` esegue `LibretroDroid.destroy()` fuori dal GLThread (senza EGL context, saltando `hw_context_destroy()`, con rischio ANR su Main thread).
  - `BaseGameActivity.finishAndExitProcess()` fa gareggiare `GlobalScope(IO)` e Main `onDestroy()` dentro `destroySynchronously()`.
  - `requestBackgroundSave()` (`BaseGameScreenViewModel.kt:599-609`) invoca `retro_serialize()` su `Dispatchers.IO` (`useEmulationThread = false`) senza contesto EGL (rischioso su core HW 3D).
- **JNI, concorrenza e allocazioni in gameplay**:  
  - `LibretroDroid_unserializeSRAM` (`libretrodroidjni.cpp:328`) scarta il risultato `false` e ritorna sempre `JNI_TRUE`.
  - Data race UI↔GLThread su `Input::pads[port]` (senza bounds check su `port >= 4` → OOB write!), `onTouchEvent`, `setShaderConfig`, `pause`/`resume`, `Environment::variables`.
  - Leak JNI LocalRef (`getVariables`, `getControllers`, `step` rumble, `forEachOnJavaIterable`) + `NewStringUTF` crash hazard con CheckJNI.
  - `Video::renderFrame()` alloca un `std::vector<ScreenRegion>` sullo heap 60 volte/sec su DS/3DS (`video.cpp:213`).
  - `retro_disk_control_callback` memorizza un puntatore raw allo stack del core (`environment.cpp:620`).
  - `ImageRendererES2/ES3` muta in-place il buffer `const void* data` del core (`imagerendereres3.cpp:113`, `imagerendereres2.cpp:63`).

### 3.3 Revisione Critica delle 13 Ottimizzazioni Recenti

| # | Ottimizzazione | Verdetto | Evidenza & Criticità |
|---|---|---|---|
| 1 | **Aggiornamento Azahar `2127.1.1`** (`cb10b71e`) | **Valida ma incompleta** | Corregge `IOFile::WriteImpl` PR #2914 (`0` errori scrittura) con doppio pin SHA-256 ZIP+`.so`. Criticità: (a) solo `AZAHAR` `arm64-v8a` ha auto-upgrade/check in `GameLoader.kt:94-105`; (b) fallback offline carica silenziosamente `2127.0-alpha3` non verificato rischiando di corrompere la cache; (c) in build `freeBundle`, `findBundledLibrary` bloccherebbe l'upgrade se un core fosse bundled; (d) non testata in `AlternativeCoresArchitectureTest` / `CoreFingerprintsTest`. |
| 2 | **Persistenza shader cache** | **Formalmente valida, efficacia runtime non dimostrata al 100%** | I file su disco persistono senza errori, ma `logcat_counts.shader_load_msgs == 0` in tutte le 22 run (`VERBOSE_LOGGING = false` scarta `RETRO_LOG_INFO`). Alpha Sapphire relaunch riduce i freeze nei primi 30 s ma conserva 4 spike `>100 ms` nei primi 5.5 s e 6 freeze fino a `3033 ms` dopo 30 s; MK7 relaunch è peggiorato rispetto a cold (`low1 25.51 → 18.04`, `10` spike `>50 ms`) con crescita anomala `transferable` `+74%` mentre `precompiled` è rimasta identica al byte. |
| 3 | **Sharp Bilinear `rsn8887`** (`8dbf08ad`) | **Buona a 1×, degradata a 2×/3× e con seam bleed dual-screen** | Single-pass pulito (1 fetch `texture2D`). Tuttavia degrada silenziosamente a puro bilineare appena `screenDensity < 2.0` (3DS 2× Dual Split = `1.775×`, 3DS 3× Top = `1.5×`, mini-screen = `0.70×` downscale senza mipmap → shimmering), usa `screenDensity` scalare isotropico e non clampa le UV dei sub-quad dual-screen (bleed tra schermo superiore e inferiore con `GL_LINEAR`). |
| 4 | **`CorePerfTracker` & contatore FPS** (`2dc0114d`) | **Fast-path buono, 3 bug funzionali/UI** | Costo spento = 1 atomic load rilassata. Bug: (a) `GAP_RESET_MS = 500 ms` (`perftracker.h:53,112`) **cancella tutti i freeze reali >500 ms** da `1% LOW`, `max` e sparkline; (b) `onePercentLowFps` è `1000/p99`, non media del peggior 1%, e si distorce con `frames > 1`/fast-forward; (c) `perfMetrics` in `MobileGameScreen.kt:112` ricompone l'intero `BoxWithConstraints` (incluso `AndroidView.update` + `OnTouchListener`) a 2 Hz. |
| 5 | **`GameDisplayModeController`** (`188dde59`) | **Workaround A33 valido, regressione multi-device** | Elimina i 43 mode-switch su A33 `Floppy-V`, ma: (a) forza 90 Hz (judder 3:2, `98.7%` salti `>8 ms`) su telefoni 60/90 Hz con 60 Hz sano; (b) `activeMode` è cachato per sempre (`:120`) e non si aggiorna su cambio display/risoluzione; (c) `targetFps` hardcoded `60.0f` (ignora PAL 50 Hz / 30 FPS); (d) race all'avvio con `GLRetroView.getDefaultRefreshRate()`; (e) assente su `TVGameActivity`. |
| 6 | **Gestione refresh 60/90/120 Hz** | **Parzialmente corretta** | 120 Hz (divisore esatto 2× di 60 Hz) ha priorità corretta; 90 Hz > 60 Hz è invece specifico per il bug hardware A33 `Floppy-V` e andrebbe ristretto tramite quirk/configurazione o selezione adattiva, non imposto globalmente. |
| 7 | **`Surface.setFrameRate` & `FIXED_SOURCE`** | **Uso semanticamente improprio** | Guardie API 30/31/35 sintatticamente corrette, ma passa `activeMode.refreshRate` (`90`/`120 Hz`, non `60 Hz`) con `FRAME_RATE_COMPATIBILITY_FIXED_SOURCE` + `CHANGE_FRAME_RATE_ALWAYS`, dichiarando contenuto fisso a 90/120 FPS e bloccando pannelli LTPO/VRR alla frequenza massima. |
| 8 | **`preferredDisplayModeId` & `preferredRefreshRate`** | **Ridondante ma sicuro** | Imposta entrambi (`GameDisplayModeController.kt:178-185`); `preferredDisplayModeId` prevale da API 23+. Nessun bug critico oltre alla cache `activeMode` stantia. |
| 9 | **Focus & riapplicazione display** | **Funziona per display, NON risolve OomAdjuster** | `GameActivity.onWindowFocusChanged(true)` azzera `lastAppliedSurfaceRef` e riapplica `Surface.setFrameRate`, ma `applyWindowMode()` salta `window.attributes = attrs` se `changed == false` e non influisce sullo scheduling `OomAdjuster`. |
| 10 | **`android:appCategory="game"`** | **Corretto ma non risolutivo** | Dichiarazione manifest valida (`AndroidManifest.xml:42`, insieme a `android:isGame="true"`). Aiuta OEM Game Mode / GameSpace discovery, ma non risolve `OomAdjuster` né sostituisce il profilo `GameSpace`. |
| 11 | **GLThread `nice = -8`** | **Efficace (verificato)** | Confermato su A33: `nice -2 → -8`, `wait_ms 229.3 → 173.6 ms` (`-24.3%`). Gestione fallback `runCatching` corretta. Rischio minore: mai abbassato durante `emulationHeld=true`; se `:game` resta in `/foreground` A55, può affamare il main thread UI/input (`nice=0`). |
| 12 | **ADPF `PerformanceHintManager`** | **DIFETTOSO (Regressione Critical)** | Misura `sleep_until` come lavoro attivo; target fisso `16_666_667 ns` (mai aggiornato via `updateTargetWorkDuration`); solo TID `GLThread`; data race non-volatile tra UI `close()` e GLThread `report()`; leak sessione su cambio TID; mai pausato su `emulationHeld`; su A33 `uclamp_min = 0` (nessuna prova di attivazione). |
| 13 | **Coroutine → `tryEmit` + `DROP_OLDEST`** | **Ottimo per CPU, 2 edge-case su eventi** | Vero responsabile del `-76.8%` CPU sul main thread `:game` (`8.2% → 1.9%`, `vol_sw 5395 → 291`). Difetti: (a) `SurfaceCreated` condivide il flusso `DROP_OLDEST` con `FrameRendered` 60 Hz e viene sovrascritto entro 16 ms; (b) `replay = 1` fa risolvere subito `takeScreenshotPreview` sul frame stantio pre-pausa (`GameViewModelSaves.kt:179`). Nota: `retroGLIssuesErrors` e `keyEventsFlow`/`motionEventsFlow` non perdono eventi; invece il pre-esistente `AchievementsBridge.eventsFlow` (`tryEmit` senza replay/drop policy) può perdere eventi achievement all'avvio. |

### 3.4 Anomalie Osservate: KAIRO OS vs ROM `infinity_a33x` / `Floppy-V` / `GameSpace` vs Errori ADB

1. **Crollo MK7 a 5–14 FPS, `OomAdjuster` `intermediate-top-activity`, `/foreground` A55 e ripristino via `NotificationShade`:**
   - **Confermato nei dati grezzi (stesso PID `24599`, `GameSpace=1`):** in `kairo_gamespace_mode1_standard_summary.json`, `:game` ha `cpuset=/foreground` (`cpus_allowed: "0-5"`, `97.7%` A55, `GLThread a78_pct=0.0%`), producendo **`14.12 FPS`**, `low1 = 3.55 FPS`, `dt_max = 379.14 ms`, `55` audio underrun. Dopo apertura/chiusura della `NotificationShade` (`kairo_mode1_standard_TOPAPP_summary.json`), lo **stesso PID `24599`** passa a `cpuset=/top-app` (`0-7`, `94.5%` A78, `GLThread a78_pct=100.0%`, `main nice=-10`), salendo istantaneamente a **`59.99 FPS`**, `low1 = 43.76 FPS`, `1` underrun.
   - **Quota ROM `infinity_a33x` (`confermato`):** partizionamento `cpuset` invertito (`/foreground`=`0-5` solo A55, `/system-background`=`6-7` solo A78) + mancata promozione `OomAdjuster` da `F/A/TOP (intermediate-top-activity)` a `top-activity` fino a evento UI SystemUI (`updateOomAdjLocked(OOM_ADJ_REASON_UI_VISIBILITY)`).
   - **Quota KAIRO OS (`confermato` non risolto / `probabile` trigger):** `188dde59` **non risolve** il bug. Inoltre `Azahar` standalone (mono-processo) atterra in `/top-app`, mentre KAIRO lancia `GameActivity` (`android:process=":game"`, nessuna `screenOrientation`, transizione `overridePendingTransition`) da `MainActivity` (`singleTask`, `CATEGORY_HOME`, `sensorLandscape`) e chiama immediatamente `GameService.startService()` → `startForeground(DATA_SYNC)` in `BaseGameActivity.onCreate()` (`BaseGameActivity.kt:125`), asserendo `FOREGROUND_SERVICE` (`/foreground`) sul processo `:game` nel mezzo della transizione Activity.
2. **`GameSpace` Mode 1 ("Standard") & consumo `-225 mAh / 10 min`:**
   - **Confermato nei dati grezzi (100% ROM/GameSpace):** sia `GameSpace=1` (Standard) che `GameSpace=2` (Performance) attivano `ax_gaming=1` e fissano `A55 scaling_min=scaling_max=2002 MHz` (`100%` TIS) e `A78 scaling_min=scaling_max=2288–2400 MHz` (`100%` TIS), contro `1660 MHz` medi senza GameSpace (`BIG 62 °C` vs `75 °C`). In `stability_10m_summary.json`: `2.405.000 → 2.180.000 µAh` = **`-225 mAh` in `600 s`** (`1350 mA` @ `3.70 V` ≈ **`5.0 W` continui**, `BAT 33.1 → 35.9 °C`, `BIG 69 → 75 °C`, `G3D 63 → 69 °C`).
3. **Anomalie frequenze `Floppy-V`:**
   - In `stability_10m.csv`: a `t=470 s` risulta `p6_cur=2112 < p6_min=2288` (`p6_max=2288`); a `t=520/590/600 s` `p6_min=p6_max=p6_cur=2112` con `cool_cpu1=0/19`, `cool_gpu=0/11`, `tstat=0` (`thermal-dev-0=2/12`) — throttling/PM-QoS kernel non esposto nei cooling device Linux standard né in `ThermalStatus` Android.
4. **Refresh dichiarato vs Choreographer vs presentazione effettiva:**
   - **Confermato bug hardware/HWC `Floppy-V`:** in `kairo_mk7_hwprobe_locked60_15s_sf_snapshot.txt:36-51` e `azahar_mk7_compare_idle_25s_sf_snapshot.txt:41-55`, SurfaceFlinger dichiara `activeMode=60 Hz` (`refresh_ns=16666667`, `intercept=0`), ma nei CSV `actual_present_ns` lo **0.0%** dei frame cade a `16.67 ms` — tutti cadono su multipli di `11.151 ms` (`89.68 Hz`).
5. **Falsi positivi SurfaceFlinger & picchi attribuiti a ring buffer overflow:**
   - Nei `frame-pacing` finali, il ring BLAST su Android 17 restituisce al massimo ~**62 frame** (`~1.03 s` @ 60 FPS), non 128. Quando il collector stalla a metà run (`t=13.598 s`, riga 853 di `kairo_mk7_final_idle_30s_frames.csv`, `278.778 ms`), il gap viene iniettato in `delta_ms` corrompendo `ft_max_ms`, `stddev`, `low1_mean_fps` e `stutters_gt_250ms` — e il report lo attribuisce erroneamente all'avvio polling.
   - In `stability_10m.csv` (`sf_ring_overflows: 3`), il picco `t=100 s` (`55.69 ms`, `59.69 FPS`) coincide anche con un salto `+27.0 MiB` di PSS (`682.4 → 709.4 MiB`): senza CSV per-frame non è dimostrabile che fosse solo ring overflow.
6. **Disallineamento opzioni Citra/Azahar:**
   - **Confermato (`KAIRO OS`):** `GameSystem.kt:1841,1845,1914,1930,1952,1956,2024,2040`, `GameMenuCoreOptionsScreen.kt:911,915`, `strings.xml:70,79` e `GameSystemsAndScannerTest.kt:69-72` usano `citra_use_acc_mul` e `citra_use_hw_shader_cache`, ignorate da Azahar `2127.1.1` (che usa `citra_shaders_accurate_mul` — rimasto **`enabled`** — e `citra_use_disk_shader_cache`). Entrambe le opzioni spariscono silenziosamente dal menu avanzato di Azahar (`BaseGameActivity.kt:279-285`).

### 3.5 Shader, Pipeline Grafica, Cache Azahar e Fattibilità Shader Forge

- **Bug critici/alti nei post-processing shader e renderer LibretroDroid:**
  - `GLRetroView.shader` (`GLRetroView.kt:79-81`) muta `requestedShaderConfig` (`std::unordered_map`) dal thread UI senza lock mentre `GLThread` legge in `Video::updateProgram()` → **data race / UB**.
  - `cut3UpscalePass1Fragment` (`shadermanager.cpp:1280-1305`): `lowp vec4 edgesWeights[4]` **non inizializzato**, letto su tutti i pixel piatti (`pattern <= 0`) → colori indefiniti / NaN in HD Mode = High! Inoltre divisione per `0.0` in `CUT2`/`CUT3` (`shadermanager.cpp:796, 1495`).
  - **Leak GPU/GL**: `glDeleteShader` mai chiamato; `shadersChain` mai liberata in `updateProgram()`; `Video` privo di distruttore (`Renderer*` raw leaked); `FramebufferRenderer::initializeBuffers()` sovrascrive `framebuffers` senza distruggere FBO/texture precedenti; `ImmersiveMode` non libera 4 FBO e 3 programmi.
  - Chiamate GLES 3.0 incondizionate (`glBindVertexArray`, `GL_PIXEL_UNPACK_BUFFER`, `glBindSampler`) in `resetStateLeftByCore()` (`video.cpp:143-163`) anche su contesti GLES 2.0.
  - `lcdShaderFragment:114` usa `mediump vec2 sharpCoords` (fp16 su Mali-G68 perde precisione sopra `1024 px`, es. 3DS 3× `1200×1440`).
  - Ordering bug su HW core (`libretrodroid.cpp:925-933`): rialloca FBO vuoto prima di `renderFrame()` (1 frame nero) e applica nuova `shadersChain` su vecchi `framebuffers` al cambio 1-pass ↔ multi-pass.
  - **Filtri xBRZ & Anime4K**: `Anime4K` ha **0 riferimenti** nel repository; `xBRZ` esiste solo come opzione texture filter interna dei core (`citra_texture_filter`, `ppsspp_texture_scaling_type`).
  - **Blur sul framebuffer di gioco**: `MobileGameScreen` forza `immersiveBackgroundVisible = false` (salvo 1 frame iniziale nella `factory` e su `TVGameScreen` dove non viene disabilitato), ma **`GameMenuActivity.kt:120-124` viola la regola applicando `FLAG_BLUR_BEHIND` (`blurBehindRadius = 48`) sul framebuffer di gioco!**
  - **Conflitto Dual-Screen**: `GameSystem.kt:1959-1988` espone ancora `citra_layout_option` e `citra_swap_screen` che rompono il crop UV hardcoded di `RetroDeckDualScreenEngine.N3DS`.
- **Cache Azahar (`transferable` vs `precompiled`) — validità formale vs cache hit reali:**
  - `precompiled` (`glProgramBinary`) è **0% portabile** tra GPU/driver/ROM: l'imminente passaggio a LineageOS la invaliderà costringendo Azahar a ricompilare sincronicamente l'intera `transferable` sul GLThread senza UI di progresso (rischio ANR/schermo nero su `5+ MB` transferable).
  - La crescita a `4.8 MB` (MK7) e `5.3 MB` (AS) `transferable` (`41 MB` precompiled AS, senza limiti/LRU né pulsante di pulizia) con `precompiled` immutata al byte su MK7 relaunch è **sospetto tecnico** di append duplicati o mancata deduplicazione (`da verificare` sui file `.bin` del dispositivo).
- **Estrazione statica da ROM & Shader Forge (Windows → Android):**
  - **Nel repository esistono 0 righe di codice/prototipi** per Static Shader Extractor o Shader Forge (solo 7 righe di roadmap in `docs/KAIRO_CHECKPOINT_AND_ROADMAP.md:62-68`).
  - **Limiti strutturali dell'estrazione statica ROM**: mentre i vertex shader PICA200 (`.shbin`/DVLB) sono estraibili staticamente, il PICA200 **non ha bytecode per i fragment shader** — Azahar li genera da uno snapshot runtime di registri GPU (`PicaFSConfig`: 6 stadi TEV, LUT luci, nebbia, blend, proctex) calcolati dal codice ARM11 (`code.bin`). Un singolo bit diverso cambia l'hash (miss totale); generare permutazioni speculative causa esplosione combinatoria e tempi enormi di precompilazione su Mali-G68.
  - **Compatibilità reale Windows (RTX 5060) → Android (Mali-G68)**: `transferable` OpenGL è **condizionalmente portabile** solo a parità stretta di: (1) versione Azahar `2127.1.1`, (2) opzioni core identiche (critico fissare prima `citra_shaders_accurate_mul`!), (3) stessa famiglia API (OpenGL ≠ Vulkan — e **`libretrodroid/src/main/cpp/environment.cpp:449-460` oggi rifiuta `RETRO_HW_CONTEXT_VULKAN`**!), (4) parità di feature/estensioni tra OpenGL desktop e GLES 3.2 Mali (`r38p1`). Replay-driven Shader Forge su Windows è tecnicamente fattibile, molto più realistico dell'estrazione statica ROM.

### 3.6 Launcher Compose, UI Gameplay, Controller e Ciclo di Vita

- **Android TV rotto (`Critical`)**: `BaseGameScreenViewModel` intercetta Menu/Back per `RetroDeckQuickMenu` bloccando l'emulazione, ma `TVGameScreen` non renderizza il Quick Menu → gioco congelato senza menu.
- **Editor Touch & Mini-Screen rotti (`High`)**: `RetroDeckTouchEditor` usa `placed` come chiave `pointerInput`, cancellando il drag al frame 1 e impedendo `onPersist()`; `RetroDeckMiniScreenEditor` non usa `rememberUpdatedState(composition)`, causando rubber-banding.
- **Contratto UX KAIRO violato (`High`)**: `KairoGamePanel.kt:173-177` lancia il gioco su `onDoubleTap` dell'intero pannello e `RetroDeckHomeScreen.kt:445-447` auto-apre `details` bypassando `KairoSelection.canPlay(id)`.
- **Risorse in background (`High`)**: `RetroDeckSystemStatus`, `RetroDeckSettingsScreen`, `KairoAppsPage`, `KairoControllerPage` registrano `BroadcastReceiver`/`NetworkCallback`/`InputDeviceListener` in `DisposableEffect(context)` anziché `ON_START`/`ON_STOP`, risvegliando `MainActivity` mentre `:game` è in primo piano.
- **Audio UI (`High`)**: `RetroDeckSoundEffects` crea un nuovo `AudioTrack` per ogni click con `setPlaybackPositionUpdateListener` su executor thread senza `Looper`/`Handler`, rischiando leak fino al limite HAL (~32 track).
- **Prestazioni Compose & Coil (`Medium`)**: `KairoCarouselCard` anima `.width`/`.height` in `LazyRow` (relayout per frame) e cambia `decodeSizePx` (`380↔640`) ad ogni cambio focus; 2 `AsyncImage` per card + 3° decode software `320×320` in `KairoAtmosphere` + broadcast `LocalKairoAccent`; `RetroDeckPerfOverlay` ricompone l'intera `MobileGameScreen` a 2 Hz.
- **Comportamento Home Launcher & Controller (`Medium`)**: `MainActivity` (`CATEGORY_HOME`) chiama `finish()` su Back alla root Home; gamepad `B` che chiude Search in `RetroDeckShell` lascia il focus orfano; `MainGameContextActions` (menu START) non disegna bordi di focus; `RetroDeckTouchOverlay` lascia pulsanti premuti quando `editingActive` diventa `true` e attiva `MENU`/`LAYOUT` su `ACTION_CANCEL`; `RetroDeckScaleMode` Globale/Console viene resettato tornando da `GameMenuActivity`.
- **Salvataggi & Leak (`Medium`/`Low`)**: `GameViewModelSaves.saveSlot` ignora il `Boolean` di ritorno di `StatesManager.setSlotSave`; `StatesManager` usa `assert` (disabilitato su ART) invece di `require`; `GameInteractor` ha un `CoroutineScope(SupervisorJob())` `@PerActivity` mai cancellato; `BaseGameActivity` non ripristina `UncaughtExceptionHandler`.

### 3.7 Sicurezza, Infrastruttura, Build, Dipendenze e Licenze

- **Permessi & Componenti esportati (`AndroidManifest.xml`)**:
  - `ExternalGameLauncherActivity` (`exported=true`) espone un filtro `ACTION_VIEW` per `content://` e `file://` **senza `mimeType`** (compare in "Apri con" per qualunque file senza MIME; verificato comunque che `ExternalRomMatcher` non legge byte arbitrari, fa solo matching nome/percorso sul DB).
  - `android:allowBackup="true"` senza `fullBackupContent`/`dataExtractionRules` copia le preferenze cifrate RA (non decifrabili su nuovo device) mentre esclude i salvataggi.
  - `REQUEST_INSTALL_PACKAGES` rimosso rompe `AppUpdater`; `RECORD_AUDIO` rimosso disabilita microfono DS.
  - `GameService` usa `foregroundServiceType="dataSync"` (gestisce `onTimeout` 6h di Android 15, ma improprio per gameplay e potenziale trigger OomAdjuster).
- **Download core, APK e integrità SHA-256**:
  - `CoreUpdaterImpl` verifica SHA-256 su download, ma `GameLoader` **salta la verifica SHA-256** sui core già scaricati tranne Azahar `arm64-v8a` — e anche per Azahar fa fallback offline su binario non verificato!
  - `CoreUpdaterImpl.kt:136` fa fallback `copyTo(..., overwrite=true)` che può causare `SIGBUS` se il `.so` è `mmap`-ato; `CoreLibraryLocator.kt:163` imposta permessi `0444` (world-readable) invece di `0400`.
  - `AppUpdater` punta al repo upstream `shahrukhmaniyar/Arcadune` e salta silenziosamente il check SHA-256 se `release.sha256 == null`.
  - `SavesArchive.kt:61` esegue `zip.readBytes()` senza limite su `backup-info.json` (vulnerabile a zip-bomb OOM prima del controllo `MAX_TOTAL_BYTES`).
  - `PPSSPPAssetsManager.kt:42` cancella gli asset esistenti anche in caso di errore di rete temporaneo.
  - `network_security_config.xml` consente HTTP cleartext per `thumbnails.libretro.com` (e sottodomini).
- **Segreti, credenziali e PII (senza divulgazione)**:
  - **Nessuna API key, token privato o chiave release segreta** trovata nel working tree o nella cronologia Git ispezionata.
  - `debug.keystore` è committato alla root (chiave pubblica condivisa del 2017) e `lemuroid-app/build.gradle.kts:149` lo usa come fallback silenzioso per build `release` in assenza di `keystore.properties`!
  - **PII / percorsi macchina locali committati**: decine di file in `docs/` e `docs/benchmarks/*/raw/*.json` espongono percorsi filesystem locali dell'utente sviluppatore (Linux e Windows), più un percorso Windows locale in `GameSystemsAndScannerTest.kt:342`. (Nessun seriale hardware/IP/MAC privato rilevato nei file ispezionati.)
  - `RetroAchievementsTokenStore` cifra correttamente il token con AES-256-GCM su Android Keystore e non ha più il fallback a chiave effimera; `RetroAchievementsAuthClient` redige i segreti dagli errori.
- **Dipendenze vulnerabili, build Gradle/NDK/CMake e ProGuard**:
  - Dipendenze obsolete con CVE note: `OkHttp 4.9.1`, `Okio 2.10.0` (CVE-2023-3635), `Guava 30.1.1-android` (CVE-2023-2976 / CVE-2020-8908), `Dagger 2.19` (2018), `android.arch.lifecycle:reactivestreams:1.1.1` (pre-AndroidX), `android.enableJetifier=true` ancora attivo.
  - **`lemuroid-app/proguard-rules.pro:2` imposta `-dontoptimize`**, disabilitando l'ottimizzazione R8 sulle build `release` e `preview`!
  - `build.gradle.kts:69` disabilita globalmente il check lint **`TrustAllX509TrustManager`** (nessun TrustManager insicuro trovato oggi, ma la soppressione maschererebbe future regressioni TLS).
  - Incoerenze plugin Gradle: `kotlin.plugin.serialization` `1.4.0` vs Kotlin `2.0.21`; `com.android.test` `8.7.1` vs AGP `8.4.0`; `kotlinCompilerExtensionVersion = 1.4.6` obsoleto con `kotlin.plugin.compose`; `gradle-wrapper.properties` privo di `distributionSha256Sum`.
  - `useLegacyPackaging = true` in `lemuroid-app/build.gradle.kts:124` (estrae `.so` su disco; da verificare compatibilità pagine 16 KB Android 15 sui core).
- **Licenze**: `COPYING` = **GPLv3**; `oboe` = Apache 2.0 (compatibile GPLv3); `rcheevos` = MIT (compatibile); `Azahar` = GPLv2+ (compatibile GPLv3, scaricato dinamicamente); `optimizer/` = MIT non tracciato da rimuovere dal repo.

### 3.8 Revisione Critica di Test e Benchmark

- **Copertura reale**: `:lemuroid-app` (80 test) e `:retrograde-app-shared` (101 test) girano nei comandi KAIRO; `:lemuroid-touchinput` (87 test legacy) e `:retrograde-util` (7 test) non vengono eseguiti; **`:libretrodroid` ha 0 test JVM e 0 test C++/JNI**; **`:lemuroid-app-ext-free` ha 0 test**; **0 `androidTest` in tutto il repository**; `:baselineprofile` contiene solo stub TODO.
- **Test falsi positivi / fragili**: `GameSystemsAndScannerTest` testa la chiave morta `citra_use_hw_shader_cache` e salta silenziosamente un test CHD legato a un path Windows locale; `AlternativeCoresArchitectureTest` testa `buildDownloadUrlString` aggirato da `cb10b71e`; `GameDisplayModePolicyTest` testa solo 60 Hz puri; `RetroDeckPerfOverlayTest` testa solo `FloatArray`; `RetroDeckGameplayEngineTest` usa `Thread.sleep` (~1.4 s) e un micro-benchmark JVM x86 senza blackhole; `RetroDeckScreenshotRenderTest` non renderizza pixel e ignora `N3DS`; `NoNestedScrollInDialogsTest` controlla solo `ArcaduneDialog`; `HardcoreComplianceRegressionTest` testa un mock locale di 140 righe; `scripts/smoke-test.ps1` è completamente obsoleto (Windows, `adb.exe`, stringhe Arcadune, portrait-first).
- **Validità benchmark precedenti**:
  - **Confermati solidi**: bug scanout hardware 60 Hz A33 `Floppy-V`, causa `OomAdjuster`/`cpuset` su PID `24599` (`14.12 → 59.99 FPS`), pinning `GameSpace` + consumo `-225 mAh / 10 min`, riduzione CPU main thread via `tryEmit` (`8.2% → 1.9%`), eliminazione errori di scrittura disk cache in Azahar `2127.1.1`.
  - **Invalidati o fortemente distorti**: FPS assoluti e `ft_max_ms` di `as_cold_65s` (`+32.9%`) e `as_fixed_cold_65s` (`+17.8%`); attribuzione "avvio polling" dei picchi `frame-pacing`; efficacia attribuita ad ADPF (mai provata con `uclamp_min=0` e `GameSpace=1` attivo, con `low1_mean_fps` regredito); stime Watt su 35 s (`7.08 W` vs `3.66 W` su step da `5–10 mAh`); `ur_cum`/`sw_cum` di `stability_10m`; file `as_sharp_relaunch_65s_summary.json` corrotto (punta a `mk7_sharp_65s`); confronti cross-run tra scene, risoluzioni (`1×` vs `3×`), alimentazione (USB vs batteria) e temperature non omogenee; APK `debug` invece di `preview`/release.

---

## 4. Catalogo Completo dei Problemi Individuati

### Critical

#### [AUD-C01] `fdsan` SIGABRT garantito e leak `FILE*` in `Utils::readFileAsBytes(int)`
- **Gravità:** `Critical` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/utils/utils.cpp:36-49`, `libretrodroid/src/main/cpp/libretrodroid.cpp:544,645`, `buildSrc/src/main/java/deps.kt:4`
- **Evidenza tecnica:** `FILE* file = fdopen(fileDescriptor, "r"); ... close(fileDescriptor);` senza `fclose(file)`, senza controllo `file == nullptr`, e con `ftell()` 32-bit.
- **Causa e conseguenze:** Su Android 11+ con `targetSdkVersion = 35`, Bionic `fdsan` è **FATALE**: `fdopen` assegna il tag `FDSAN_OWNER_TYPE_FILE` al descrittore e `close()` diretto provoca `SIGABRT` immediato, oltre a leak `FILE*` e troncamento `>2 GiB` su `armeabi-v7a`.
- **Condizioni di riproduzione:** Avvio da SAF (`directLoad = true`) di qualsiasi ROM singolo-file per core `need_fullpath == false` (NES, SNES, GBA, GBC, Genesis) su Android 11+.
- **Soluzione proposta:** Usare `fstat64(fd, &st)` + loop `pread64()` + `close(fd)` (oppure `fclose(file)` verificando `file != nullptr`, e `close(fd)` solo se `fdopen` fallisce).
- **Rischio di regressione:** Basso.
- **Test necessari:** Test strumentato Android API 31+ con `ANDROID_FDSAN_ERROR_LEVEL_FATAL` su caricamento ROM SAF singolo-file e reload Hardcore.

#### [AUD-C02] Double-close `fdsan` SIGABRT, mismatch `new`/`free` e corruzione offset condiviso in `VFS::virtualOpen`
- **Gravità:** `Critical` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/vfs/vfs.cpp:173-194`, `libretrodroid/src/main/cpp/libretro/libretro-common/vfs/vfs_implementation.c:427-504,550-592`
- **Evidenza tecnica:** `VFS::virtualOpen` alloca `new retro_vfs_file_handle` e imposta sia `stream->fd = duplicateFD` sia `stream->fp = fdopen(duplicateFD, "rb")`. In `retro_vfs_file_close_impl`, `fclose(stream->fp)` chiude `duplicateFD` e subito dopo `if (stream->fd > 0) close(stream->fd)` chiude nuovamente lo stesso numero di fd (e poi `free(stream)` su memoria `new`). Se `RFILE_HINT_UNBUFFERED` è attivo, salta `fclose` e chiama `close()` su fd posseduto da `FILE*`.
- **Causa e conseguenze:** Double-close può chiudere un fd appena riallocato da AAudio/Binder/EGL provocando `fdsan` `SIGABRT` o corruzione I/O; UB da `free(new)`; `dup()` condivide l'offset kernel tra più handle aperti sullo stesso file virtuale corrompendo letture concorrenti; nessun controllo su `dup() < 0` o `fdopen() == nullptr`.
- **Condizioni di riproduzione:** Core `need_fullpath` / multi-file (PSX, PSP, Dreamcast, Saturn, DS, 3DS, N64) su file SAF tramite VFS.
- **Soluzione proposta:** Allocare con `calloc(1, sizeof(retro_vfs_file_handle))`, validare `dup`/`fdopen`, impostare solo `fp` (lasciando `fd = -1/0`) in modalità buffered oppure solo `fd` (senza `fdopen`, usando `fstat64`) in modalità unbuffered; per indipendenza offset usare offset per-handle + `pread64()`.
- **Rischio di regressione:** Medio (tocca tutti i core VFS).
- **Test necessari:** Test nativo con aperture/seek/letture/chiusure concorrenti sullo stesso `VFSFile` + test `fdsan` API 34/35 con `.cue`/`.bin` e `.chd`.

#### [AUD-C03] Spirale di sovraccarico `FPSSync` (`MAX_CATCH_UP_FRAMES = 4`)
- **Gravità:** `Critical` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/fpssync.h:44`, `libretrodroid/src/main/cpp/fpssync.cpp:25-83`, `libretrodroid/src/main/cpp/libretrodroid.cpp:748-820,898`
- **Evidenza tecnica:** Sia in `CLOCK` mode (`clamp((now - lastFrame)/sampleInterval, 1, 4)`) che in `VSync` mode (`1 + (now - nextVSync)/screenInterval`, cap 4), `LibretroDroid::step()` esegue fino a 4 `retro_run()` consecutivi saltando solo il blit finale (`skipVideoFrame`).
- **Causa e conseguenze:** Con `T_run = 22 ms` (> `16.67 ms`) su A33 90 Hz (CLOCK) o `18 ms` su 60 Hz (VSync), l'accumulo porta a batch `2 → 3 → 4` `retro_run()` (`44 → 66 → 88 ms` di freeze = `11.3 FPS`), trattenendo `coreLock` per ~`88 ms`, sprecando 75% del rendering GPU e causando burst audio che attivano `OVERFILL_TRIM_RATIO` fade-out.
- **Condizioni di riproduzione:** Qualsiasi scena pesante su Azahar, SwanStation 2×, Flycast o PPSSPP con `coreWorkMs > 16.7 ms`.
- **Soluzione proposta:** Non eseguire catch-up multi-frame quando il core stesso è saturo (`emaCoreWorkMs >= 0.45 * sampleInterval` o deadline mancate consecutive); limitare a `1` frame e riallineare `lastFrame = now` (rallentamento fluido a 45 FPS invece di stutter a 11 FPS), riservando catch-up a max 2 frame solo per brevi preemption OS su core leggeri.
- **Rischio di regressione:** Basso-Medio (verificare che micro-jitter su core 2D non provochi underrun audio).
- **Test necessari:** Test unitario C++ deterministico su `FPSSync` con `T_run = 18/22/35 ms` in VSync e CLOCK + test di singolo stallo OS da `40 ms` su core da `4 ms`.

#### [AUD-C04] Regressione ADPF (`188dde59`): `reportActualWorkDuration` include `fpsSync->wait()`, target fisso 60 Hz, race e leak
- **Gravità:** `Critical` | **Ambito:** KAIRO OS (`188dde59`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/java/com/swordfish/libretrodroid/GLRetroView.kt:179-181,267,568,582-625,915`, `libretrodroid/src/main/cpp/libretrodroid.cpp:778-820`, `libretrodroid/src/main/cpp/fpssync.cpp:91-96,125-128`, `docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/kairo_opt_adpf_prio_35s_summary.json:118-137`
- **Evidenza tecnica:** `stepWorkNs = System.nanoTime() - stepStart` abbraccia `LibretroDroid.step()`, che chiama `fpsSync->wait()` (`sleep_until`) in modalità `CLOCK`. `TARGET_FRAME_DURATION_NS` è fisso a `16_666_667L`. `perfHintAttempted`/`perfHintThreadId` sono non-volatile e mutati da UI thread in `closePerfHintSession()` mentre `GLThread` chiama `ensurePerfHintSession()`/`reportPerfHintDuration()`. Su A33 `uclamp_min` resta `0`.
- **Causa e conseguenze:** Su dispositivi con PowerHAL ADPF attivo, anche un core da `2 ms` riporta `~16.7 ms` (≥100% budget), forzando boost CPU/consumo batteria/calore perenni; su PAL 50 Hz (`20 ms`) o 30 FPS il target è sbagliato; `close()` concorrente con `reportActualWorkDuration()` rischia eccezioni/leak binder; cambio TID `GLThread` sovrascrive `perfHintSession` senza chiudere la precedente.
- **Condizioni di riproduzione:** Eseguire qualsiasi core 2D/3D su display 90/120 Hz (CLOCK mode) su Android 12+ con ADPF attivo, o mettere in pausa ripetutamente.
- **Soluzione proposta:** Restituire `workEnd - workStart` puro (già calcolato in `libretrodroid.cpp:778-804` prima di `fpsSync->wait()`) da `LibretroDroid.step()`, aggiornare `updateTargetWorkDuration(round(1e9 / contentFps))` dinamicamente, gestire `create`/`report`/`close` solo su `GLThread` (o con lock dedicato), pausare su `emulationHeld`, loggare l'esito di `createHintSession`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test verifica valore `workNs` in CLOCK mode (`< 5 ms` su core leggero), test cambio FPS 50↔60 Hz, test concorrenza pausa/ripresa.

#### [AUD-C05] Oboe `Audio` Use-After-Free (`~Audio()` ordine membri + `onErrorAfterClose` senza lock) e Null Dereference
- **Gravità:** `Critical` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/audio.h:63,184-195`, `libretrodroid/src/main/cpp/audio.cpp:70,89-93,118-136,284,298,581,652-662`, `libretrodroid/src/main/cpp/libretrodroid.cpp:695-703,1003`
- **Evidenza tecnica:** `~Audio() = default` distrugge `latencyTuner` (riga 195) prima di `stream` (riga 194, il cui deleter chiude lo stream). `onErrorAfterClose()` e `Audio::start()` chiamano `initializeStream()` distruggendo/riallocando `fifoBuffer` senza sincronizzazione mentre `GLThread` chiama `Audio::write()` (`fifoBuffer->write(...)`, senza controllo `if (!fifoBuffer)`).
- **Causa e conseguenze:** Crash UAF (`SIGSEGV`) all'uscita gioco, al cambio frequenza A/V, o alla connessione/disconnessione di cuffie Bluetooth/cavo; crash immediato se `openManagedStream` fallisce.
- **Condizioni di riproduzione:** Connettere/disconnettere cuffie Bluetooth durante il gioco, uscire dal gioco durante playback audio, o fallimento apertura stream Oboe.
- **Soluzione proposta:** Dichiarare `stream` come ultimo membro + distruttore esplicito `~Audio()` che esegue `stream->stop(); stream->close(); stream.reset();` prima della distruzione degli altri campi; sincronizzare rebuild `initializeStream()` con `write()` (senza prendere mutex bloccanti dentro `onAudioReady`); aggiungere guard `if (!fifoBuffer || !data || frames == 0) return;`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Stress test concorrente `onErrorAfterClose` + `Audio::write()` e loop create/destroy sotto ASan/TSan.

#### [AUD-C06] Schermo nero permanente o crash GPU su perdita del contesto EGL
- **Gravità:** `Critical` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/java/com/swordfish/libretrodroid/GLRetroView.kt:638-671`
- **Evidenza tecnica:** `Renderer.onSurfaceCreated()` chiama `initializeCore()`, che esce subito se `if (isGameLoaded) return@catchExceptions` (riga 651), saltando `LibretroDroid.onSurfaceCreated()` (riga 665).
- **Causa e conseguenze:** `preserveEGLContextOnPause = true` è solo best-effort. Quando Android/GPU revoca il contesto EGL (pressione RAM, camera, blocco schermo, multi-window, cambio display), il nuovo contesto nasce vuoto ma né `Video` né `hw_context_reset()` dei core HW (Azahar, PPSSPP, Flycast, SwanStation, Mupen64Plus) vengono ricreati → schermo nero permanente o crash driver.
- **Condizioni di riproduzione:** Avviare un gioco, forzare l'eviction del contesto EGL in background (o disabilitare `preserveEGLContextOnPause`), tornare al gioco.
- **Soluzione proposta:** In `onSurfaceCreated()`, se `isGameLoaded == true` chiamare comunque `LibretroDroid.onSurfaceCreated()` (assicurando che `Video` non chiami `glDelete*` su handle appartenenti al vecchio contesto distrutto).
- **Rischio di regressione:** Basso-Medio (verificare `hw_context_reset` sui core HW).
- **Test necessari:** Test strumentato con `preserveEGLContextOnPause = false` su core SW (SNES) e HW (Mupen64Plus/PPSSPP/Azahar).

#### [AUD-C07] Data race UI↔GLThread e scrittura Out-of-Bounds in `Input` e `LibretroDroid`
- **Gravità:** `Critical` | **Ambito:** Upstream LibretroDroid + KAIRO (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/input.h:30,81`, `libretrodroid/src/main/cpp/input.cpp:225-282`, `libretrodroid/src/main/cpp/libretrodroid.cpp:354-380,708-727,868-891`, `libretrodroid/src/main/cpp/environment.cpp:240,260,396`, `GLRetroView.kt:79-97,321,412-432,546-565`, `MobileGameScreen.kt:319-321`
- **Evidenza tecnica:** `Input::onKeyEvent`/`onMotionEvent` indicizzano `pads[port]` (`pads[4]`) senza controllo `port >= 4`; `pressedKeys` è `std::unordered_set<int>` non sincronizzato; `onTouchEvent`, `setShaderConfig` (`std::unordered_map`), `pause`/`resume` (senza null-check su `fpsSync`/`audio`!), `setViewportAlignment`, `Environment::variables` vengono chiamati direttamente dal thread UI senza `coreLock` né `queueEvent`.
- **Causa e conseguenze:** Heap corruption OOB con 5° controller/port invalido; UAF/SIGSEGV su `input`/`video`/`requestedShaderConfig`/`Environment::variables` durante tocco stilo, pausa/ripresa o cambio shader/opzioni.
- **Condizioni di riproduzione:** Trascinare stilo DS mentre si mette in pausa/esce; cambiare filtro shader in gioco; collegare un controller con `port >= 4`; cambiare core option durante `retro_run`.
- **Soluzione proposta:** Sostituire `pressedKeys` con bitmask atomico `std::atomic<uint64_t>` + bounds-check `if (port >= 4) return;`; instradare `shader`, `viewportAlignment`, `onTouchEvent` su `queueEvent` o proteggere con mutex/snapshot lock-free; aggiungere null-check e `coreLock` in `pause()`/`resume()` e mutex in `Environment::variables`.
- **Rischio di regressione:** Basso (evitare di bloccare il thread UI su `coreLock` in `onTouchEvent`).
- **Test necessari:** Stress test TSan concorrente su `onTouchEvent`, `onKeyEvent(port=5)`, `setShaderConfig`, `updateVariable`, `pause`/`resume` durante `step()`.

#### [AUD-C08] `LibretroDroid_unserializeSRAM` in JNI scarta `false` e ritorna sempre `JNI_TRUE`
- **Gravità:** `Critical` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/libretrodroidjni.cpp:320-341`, `libretrodroid/src/main/cpp/libretrodroid.cpp:232-265`
- **Evidenza tecnica:** `LibretroDroid::getInstance().unserializeSRAM(data, size);` ignora il valore booleano restituito e conclude con `return JNI_TRUE;` fisso (inoltre la definizione C++ ha erroneamente `JNIEXPORT jboolean JNICALL`).
- **Causa e conseguenze:** Qualsiasi fallimento di caricamento SRAM (size mismatch, core nullo) viene mascherato come successo ai chiamanti Kotlin, impedendo avvisi o protezioni lato app.
- **Condizioni di riproduzione:** Caricare un file `.srm` incompatibile (dimensione diversa da `RETRO_MEMORY_SAVE_RAM`).
- **Soluzione proposta:** Salvare `const jboolean result = LibretroDroid::getInstance().unserializeSRAM(data, size);` e restituire `result`; rimuovere `JNIEXPORT`/`JNICALL` dal metodo membro.
- **Rischio di regressione:** Trascurabile.
- **Test necessari:** Test JNI che verifichi ritorno `false` su size mismatch e core nullo.

#### [AUD-C09] Android TV (`TVGameActivity`) congelata con menu invisibile su Pause/Menu/Back
- **Gravità:** `Critical` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/game/BaseGameScreenViewModel.kt:230-245,671-680`, `GameViewModelInput.kt:349-364`, `TVGameScreen.kt:16-43`, `TVGameActivity.kt:14-41`
- **Evidenza tecnica:** `BaseGameScreenViewModel` assegna incondizionatamente `inputs.onOpenRetroDeckQuickMenu = { openQuickMenu() }` e `onSystemBackPressed()` apre sempre `RetroDeckQuickMenu` (con due rami `if/else` identici), impostando `emulationHeld = true` e bloccando gli input al core. `TVGameScreen` non osserva `overlayMode` e non renderizza `RetroDeckQuickMenu`.
- **Causa e conseguenze:** Su Android TV / Leanback, premere Menu (L3+R3 / Guide) o Back congela perennemente il gioco senza mostrare alcun menu; `TVGameMenuActivity` è irraggiungibile.
- **Condizioni di riproduzione:** Avviare qualsiasi gioco in `TVGameActivity` e premere Back o shortcut Menu.
- **Soluzione proposta:** Introdurre `useRetroDeckOverlays: Boolean` (true solo per `GameActivity`, false per `TVGameActivity`) che instradi Menu/Back su `sideEffects.showMenu` / `askToExit()`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Unit test su `BaseGameScreenViewModel` con `useRetroDeckOverlays = false` + smoke test Leanback.

#### [AUD-C10] `OomAdjuster` `intermediate-top-activity` → `/foreground` A55 NON risolto in KAIRO (+ difetto ROM `infinity_a33x`)
- **Gravità:** `Critical` | **Ambito:** Congiunto (`infinity_a33x` ROM + KAIRO OS) | **Stato:** `confermato` (non risolto / bug ROM) / `probabile` (trigger KAIRO)
- **File e righe:** `lemuroid-app/src/main/AndroidManifest.xml:42,55-61,115-123`, `GameActivity.kt:44-49`, `BaseGameActivity.kt:125,671-683`, `GameService.kt:54-71`, `docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/kairo_gamespace_mode1_standard_summary.json`, `kairo_mode1_standard_TOPAPP_summary.json`
- **Evidenza tecnica:** Stesso PID `24599`: in `/foreground` (`0-5` A55) `14.12 FPS` (`55` underrun) → dopo `NotificationShade` passa a `/top-app` (`0-7` A78) `59.99 FPS` (`1` underrun). `188dde59` modifica solo `appCategory` e `GameDisplayModeController`, senza toccare OomAdjuster. In più `BaseGameActivity.onCreate()` avvia `GameService` (`FOREGROUND_SERVICE_TYPE_DATA_SYNC`) nello stesso processo `:game` durante la transizione da `MainActivity` (`singleTask`, `CATEGORY_HOME`, `sensorLandscape`), mentre `GameActivity` non ha `screenOrientation`.
- **Causa e conseguenze:** Su `infinity_a33x` (dove `/foreground` esclude gli A78), qualsiasi avvio a freddo in cui `:game` resta in `intermediate-top-activity` fa crollare MK7 a `5–14 FPS` fino a intervento manuale dell'utente.
- **Condizioni di riproduzione:** Avvio a freddo di `GameActivity` da KAIRO Home su `SM-A336B` (`infinity_a33x`).
- **Soluzione proposta:** (1) Lato dispositivo: migrare a ROM con `cpuset` corretto (LineageOS); (2) Lato KAIRO: impostare `android:screenOrientation="sensorLandscape"` (o coerente) su `GameActivity` per evitare rotazione durante il lancio, ritardare l'avvio di `GameService.startForeground()` a dopo `onResume`/primo focus (o valutare se il FGS `dataSync` sia realmente necessario mentre `GameActivity` è in foreground), e verificare con test A/B `dumpsys activity oom` su avvii a freddo (anche rispetto ad architettura mono-processo vs `:game`).
- **Rischio di regressione:** Medio (verificare che i salvataggi in background in `GameService` non perdano priorità su `onStop`).
- **Test necessari:** 10 avvii a freddo consecutivi con controllo automatico `dumpsys activity oom` e `/proc/<pid>/cpuset` su dispositivo reale.

#### [AUD-C11] Distorsione severa dei benchmark: cancellazione freeze `>10 s` (`+32.9%` FPS), confusione Presentation/Core FPS e solo APK `debug`
- **Gravità:** `Critical` | **Ambito:** Metodologia Test/Benchmark | **Stato:** `confermato`
- **File e righe:** `docs/benchmarks/baseline-2026-12-29/raw/as_cold_65s_frames.csv:415-417`, `docs/benchmarks/azahar-cache-fix-2026-12-29/raw/as_fixed_cold_65s_frames.csv:294-296`, `docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/kairo_pre_gamespace_summary.json`, `docs/KAIRO_UI_VALIDATION.md:34`, `lemuroid-app/build.gradle.kts:152-166`
- **Evidenza tecnica:**
  - `as_cold_65s_frames.csv`: riga `415 → 416` salto reale `11.039,6 ms` salvato come `11.156 ms`; durata reale `65.75 s` vs `sum(delta_ms)=49.47 s` → `38.83 FPS` dichiarati contro **`29.22 FPS` reali (`+32.9%`)**.
  - `as_fixed_cold_65s_frames.csv`: salto `10.024,9 ms` salvato come `11.2 ms` → `28.20 FPS` contro **`23.94 FPS` reali (`+17.8%`)**.
  - `kairo_pre_gamespace_summary.json`: `67.84 FPS` su titolo 60 FPS (artefatto swap 90 Hz).
  - 0 run su `CorePerfTracker` (solo SurfaceFlinger); 0 run su APK `preview`/`release` (tutte su `debuggable=true`).
- **Causa e conseguenze:** Le decisioni di ottimizzazione e i numeri riportati nei documenti di progetto sono non comparabili e in diversi casi significativamente sovrastimati.
- **Condizioni di riproduzione:** Ricalcolo diretto da `actual_present_ns` sui CSV committati in `docs/benchmarks/`.
- **Soluzione proposta:** Versionare un unico script benchmark riproducibile (in `scripts/` o repo dedicato) che: usi APK `preview`/`profileable` (registrando `FLAG_DEBUGGABLE` e SHA-256 APK), catturi insieme `CorePerfTracker` e SurfaceFlinger, calcoli FPS su `(t_last - t_first)`, scarti/segnali run con `ring_overflows > 0`, non tronchi mai i freeze in `delta_ms`, e richieda `n >= 3` run a scena/batteria/temperatura controllate.
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Test unitario sul parser CSV/JSON del collector con freeze sintetici da `11 s` e ring overflow.

---

### High

#### [AUD-H01] `RetroDeckTouchEditor`: il drag dei pulsanti si auto-cancella al frame 1
- **Gravità:** `High` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/gameplay/RetroDeckTouchEditor.kt:78-88,108-151`
- **Evidenza tecnica:** `.pointerInput(placed, surfaceSize)` usa `placed` (derivato da `config`) come chiave; `onDrag` muta `config` → `placed` cambia → Compose annulla la coroutine `detectDragGestures` al primo delta, chiamando `onDragCancel` (`draggingId = null`) e impedendo `onDragEnd`/`onPersist()`.
- **Causa e conseguenze:** Impossibile trascinare e salvare la posizione dei pulsanti virtuali nell'editor controlli.
- **Condizioni di riproduzione:** Quick Menu → "Editor controlli" → trascinare un pulsante touch.
- **Soluzione proposta:** Chiave stabile `.pointerInput(Unit)` con `rememberUpdatedState` su `placed`, `surfaceSize`, `onUpdateLive`, `onPersist`, e persistenza sicura anche su `onDragCancel` se c'è stato movimento.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test UI Compose con `down`/`moveBy`/`up` multi-step verificando offset cumulativo e chiamata a `onPersist`.

#### [AUD-H02] `RetroDeckMiniScreenEditor`: `composition` stantia durante il drag (rubber-banding)
- **Gravità:** `High` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/gameplay/RetroDeckMiniScreenEditor.kt:94-142`
- **Evidenza tecnica:** `.pointerInput(config.dsLayoutMode, surfaceSize)` cattura `composition.floatingQuad?.dst` al primo frame senza `rememberUpdatedState`; ogni delta `pan` viene sommato alla posizione iniziale invece che a quella corrente. Inoltre `PathEffect.dashPathEffect` viene allocato dentro `Canvas`.
- **Causa e conseguenze:** Il mini-schermo NDS/3DS rimbalza verso la posizione di partenza ad ogni passo del trascinamento.
- **Condizioni di riproduzione:** NDS/3DS in modalità Floating → Editor Mini-Schermo → trascinare la finestra.
- **Soluzione proposta:** Usare `rememberUpdatedState(composition)` (o aggiornare relativamente a `cur.customCenterX/Y` dentro `onUpdateMiniLive`) e spostare `dashPathEffect` in `remember`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test UI Compose di drag multi-step verificando avanzamento monotono di `customCenterX/Y`.

#### [AUD-H03] `GameMenuActivity` applica `FLAG_BLUR_BEHIND` (`blurBehindRadius=48`) sul framebuffer di gioco
- **Gravità:** `High` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/gamemenu/GameMenuActivity.kt:120-124`, `lemuroid-app/src/main/res/values/material-themes.xml:53-61`
- **Evidenza tecnica:** `window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND); window.attributes.blurBehindRadius = 48` su finestra traslucida sopra `GameActivity` su API 31+.
- **Causa e conseguenze:** Viola esplicitamente `AGENTS.md` e `KAIRO_UI_GUIDELINES.md` ("nessun blur in tempo reale sul framebuffer di gioco"), aggiungendo carico GPU SurfaceFlinger su Mali-G68.
- **Condizioni di riproduzione:** Aprire Quick Menu → "Impostazioni emulatore" su Android 12+.
- **Soluzione proposta:** Rimuovere `FLAG_BLUR_BEHIND` / `blurBehindRadius` e usare scrim traslucido pulito (`backgroundDimAmount` / token `KairoGlass`). Disabilitare anche `enableImmersiveMode` in `GameViewModelRetroGameView.kt:150-151` su mobile.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test Robolectric sui flag `Window` di `GameMenuActivity`.

#### [AUD-H04] Violazione contratto UX KAIRO: double-tap ovunque nel pannello avvia il gioco bypassando `KairoSelection`
- **Gravità:** `High` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/home/KairoGamePanel.kt:123,173-177`, `RetroDeckHomeScreen.kt:287-294,412,444-450,459`
- **Evidenza tecnica:** `KairoGamePanel` applica `detectTapGestures(onDoubleTap = { currentOnPlay(game) })` al container radice; `RetroDeckHomeScreen.kt:445-447` auto-invoca `viewModel.openDetails(game)` subito prima di `onGamePlay(game)`, aggirando `KairoSelection.canPlay(id)`. Il parametro `onActivatePanel` è morto.
- **Causa e conseguenze:** Viola la regola centrale KAIRO ("solo Gioca nella scheda avvia il titolo"): un doppio tocco accidentale su copertina/metadati/spazio vuoto in landscape lancia immediatamente l'emulatore.
- **Condizioni di riproduzione:** In Home landscape, doppio tap su qualsiasi punto del pannello laterale destro.
- **Soluzione proposta:** Rimuovere `onDoubleTap` da `KairoGamePanel.kt:173-177`, eliminare l'auto-apertura `openDetails` in `onPlay`, e allineare `handleCoverClick` al contratto scheda/Gioca.
- **Rischio di regressione:** Medio (mantenere ergonomia touch a 1 tap sul bottone "Gioca" della scheda aperta).
- **Test necessari:** Test UI Compose che verifichi che il double-tap su cover/pannello non chiama mai `onGamePlay` e solo il bottone "Gioca" lo fa.

#### [AUD-H05] Listener di sistema, `NetworkCallback` e `InputDeviceListener` restano attivi in background mentre `:game` è in esecuzione
- **Gravità:** `High` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `RetroDeckSystemStatus.kt:50-156`, `RetroDeckSettingsScreen.kt:131-150`, `KairoAppsPage.kt:111-145`, `KairoControllerPage.kt:107-124`
- **Evidenza tecnica:** Tutti registrano broadcast receiver (`ACTION_BATTERY_CHANGED`, `ACTION_TIME_TICK`, pacchetti), `NetworkCallback` e `InputDeviceListener` in `DisposableEffect(context)` anziché al ciclo `ON_START`/`ON_STOP`.
- **Causa e conseguenze:** `MainActivity` (`singleTask`/`CATEGORY_HOME`) rimane viva in background mentre `:game` gira, svegliando il processo principale e schedulando ricomposizioni ad ogni tick batteria/minuto/rete/input durante il gameplay.
- **Condizioni di riproduzione:** Avviare un gioco da KAIRO Home e monitorare i wakeup del processo principale su `ACTION_BATTERY_CHANGED`/`TIME_TICK`.
- **Soluzione proposta:** Legare tutte le registrazioni a `LifecycleEventObserver` (`ON_START` registra + aggiorna snapshot; `ON_STOP` deregistra).
- **Rischio di regressione:** Basso.
- **Test necessari:** Test Robolectric con transizione `STARTED → STOPPED → STARTED` verificando deregistrazione.

#### [AUD-H06] `RetroDeckSoundEffects` perde `AudioTrack` nativi e usa listener senza `Looper`/`Handler`
- **Gravità:** `High` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/ui/RetroDeckSoundEffects.kt:19-68`
- **Evidenza tecnica:** Ogni `play()` alloca un nuovo `AudioTrack` (`MODE_STATIC`) su `SingleThreadExecutor` privo di `Looper` e invoca `setPlaybackPositionUpdateListener(listener)` a 1 argomento; errori di `write`/`play` o mancato callback `onMarkerReached` non chiamano `track.release()`.
- **Causa e conseguenze:** Lo scorrimento rapido con D-pad/stick (110 ms) può esaurire il limite Android di `AudioTrack` (~32) causando silenzio o interferenze audio con i core.
- **Condizioni di riproduzione:** Tenere premuto D-pad/stick su una libreria grande con SFX abilitati e controllare `dumpsys media.audio_flinger`.
- **Soluzione proposta:** Sostituire con `SoundPool` (`maxStreams = 4`, `USAGE_ASSISTANCE_SONIFICATION`) o un pool limitato con `Handler(Looper.getMainLooper())` e `release()` garantito in `try/finally`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Stress test con 100 `play(Sfx.TICK)` verificando rilascio e limite massimo di track aperti.

#### [AUD-H07] Impostazioni "Skin e layout comandi touch" & `prewarmControllerGallery` operano su skin Arcadune morte
- **Gravità:** `High` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `MainActivity.kt:142-151`, `RetroDeckSettingsScreen.kt:305-310`, `RetroDeckShell.kt:307`, `SkinGalleryScreen.kt:1-120`, `MobileGameScreen.kt:1-438`
- **Evidenza tecnica:** Impostazioni e Dock aprono `MainRoute.SETTINGS_SKINS` (che scrive su `SkinCustomizationStore`) e `MainActivity` fa prewarm di 34 skin Arcadune all'avvio, ma `MobileGameScreen` renderizza solo `RetroDeckGameplayCanvasOverlay` (`RetroDeckGameplayPrefsStore`).
- **Causa e conseguenze:** Le modifiche dell'utente alle skin/layout dalle Impostazioni non hanno alcun effetto in gioco; lavoro CPU/RAM sprecato ad ogni boot.
- **Condizioni di riproduzione:** Cambiare skin o layout in Impostazioni → Controller → Skin e layout comandi touch, poi avviare un gioco.
- **Soluzione proposta:** Collegare le voci Impostazioni/Dock al gestore preset/editor `RetroDeckGameplayPrefsStore` e rimuovere `prewarmControllerGallery` dal boot (oppure re-integrare le skin se volute).
- **Rischio di regressione:** Medio (verificare tutte le rotte di navigazione).
- **Test necessari:** Test navigazione che verifichi coerenza dello store tra Impostazioni e `MobileGameScreen`.

#### [AUD-H08] Chiavi opzioni core Azahar/Citra disallineate (`citra_use_acc_mul`, `citra_use_hw_shader_cache`)
- **Gravità:** `High` | **Ambito:** KAIRO OS (`retrograde-app-shared`, `lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `GameSystem.kt:1841,1845,1914-1915,1930-1931,1952,1956,2024-2025,2040-2041`, `GameMenuCoreOptionsScreen.kt:911,915`, `retrograde-app-shared/src/main/res/values/strings.xml:70,79`, `GameSystemsAndScannerTest.kt:69-72`, `docs/benchmarks/baseline-2026-12-29/BASELINE_REPORT.md:22-24`
- **Evidenza tecnica:** `GameSystem.kt` imposta e espone `citra_use_acc_mul=disabled` e `citra_use_hw_shader_cache=disabled`, ma Azahar `2127.1.1` usa `citra_shaders_accurate_mul` (rimasto `enabled`) e `citra_use_disk_shader_cache` (rimasto `enabled` per default del core). Entrambi sono invisibili in `GameMenuCoreOptionsScreen` (`BaseGameActivity.kt:279-285` richiede match esatto della chiave). `GameSystemsAndScannerTest` asserisce la chiave morta!
- **Causa e conseguenze:** Moltiplicazione shader accurata sempre attiva (maggior carico ALU Mali-G68 e tempi di compilazione più lunghi); nessuna UI per controllare la disk cache shader; un cambio futuro di `citra_shaders_accurate_mul` invaliderà le cache shader esistenti.
- **Condizioni di riproduzione:** Avviare un gioco 3DS con Azahar, aprire Impostazioni emulatore → Opzioni avanzate e ispezionare logcat `printRetroVariables`.
- **Soluzione proposta:** Allineare le chiavi di `CoreID.AZAHAR` a `citra_shaders_accurate_mul` e `citra_use_disk_shader_cache` (verificando su dispositivo tutte le variabili esposte da Azahar `2127.1.1`, es. `citra_use_acc_geo_shaders`), aggiornare `GameMenuCoreOptionsScreen.kt` e `GameSystemsAndScannerTest.kt`, e decidere esplicitamente il default di `accurate_mul` prima di raccogliere cache Shader Forge.
- **Rischio di regressione:** Alto per le cache shader già salvate se cambia il valore di `citra_shaders_accurate_mul`.
- **Test necessari:** Unit test su `CoreID.AZAHAR` + verifica `printRetroVariables` su dispositivo.

#### [AUD-H09] `edgesWeights[4]` non inizializzato in `CUT3` Pass 1 e divisione per zero in `CUT2`/`CUT3`
- **Gravità:** `High` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/shadermanager.cpp:796,1280-1305,1495`
- **Evidenza tecnica:** In `cut3UpscalePass1Fragment:1280`, `lowp vec4 edgesWeights[4];` non è mai inizializzato; su `pattern <= 0` (la maggioranza dei pixel piatti) tutti e 4 gli elementi sono letti non inizializzati e passati a `blendWeights()`. In `cut2UpscalePass1Fragment:796` e `cut3UpscalePass2Fragment:1495`, `pxCoords.y / coordsSum` divide per `0.0` quando `pxCoords == (0, 0)`.
- **Causa e conseguenze:** Pixel `NaN`, colori casuali o artefatti scintillanti quando HD Mode = High (`CUT3`) o Medium (`CUT2`).
- **Condizioni di riproduzione:** Selezionare filtro HD `CUT2` o `CUT3` su GPU Mali/Adreno.
- **Soluzione proposta:** Inizializzare `edgesWeights[0..3] = vec4(0.0);` prima dell'`if/else` e proteggere `max(coordsSum, EPSILON)`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test rendering GLES con readback su frame piatto verificando assenza di `NaN` e determinismo.

#### [AUD-H10] Leak di oggetti OpenGL ES e memoria C++ in `Video`, `FramebufferRenderer` e `ImmersiveMode`
- **Gravità:** `High` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/video.h:122`, `video.cpp:62-97,104-137,366-385`, `framebufferrenderer.cpp:74`, `es3utils.h:33-39`, `immersivemode.cpp:25-115`
- **Evidenza tecnica:** `glDeleteShader` mai chiamato dopo `glLinkProgram`; `updateProgram()` svuota `shadersChain` senza `glDeleteProgram`; `Video` non ha distruttore (`Renderer*` raw leaked); `FramebufferRenderer::initializeBuffers()` sovrascrive `framebuffers` senza liberare FBO/texture precedenti; `ImmersiveMode` non libera 4 FBO e 3 programmi.
- **Causa e conseguenze:** Crescita progressiva della memoria GPU/EGL ad ogni cambio shader, cambio risoluzione interna o ricreazione surface (fino a OOM/eviction).
- **Condizioni di riproduzione:** Alternare filtri shader o risoluzioni 1×/2×/3× ripetutamente in gioco e osservare `dumpsys meminfo` / `gfxinfo`.
- **Soluzione proposta:** Chiamare `glDeleteShader` dopo il link, convertire `Renderer*` in `std::unique_ptr<Renderer>`, aggiungere distruttori RAII condizionati a contesto EGL valido e liberare i vecchi programmi/FBO prima della sostituzione.
- **Rischio di regressione:** Medio (evitare `glDelete*` su nomi di un contesto EGL già perso).
- **Test necessari:** Stress test di 50 cambi shader/risoluzione verificando PSS/GL stabile.

#### [AUD-H11] Chiamate GLES 3.0 incondizionate su possibili contesti GLES 2.0
- **Gravità:** `High` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/video.cpp:19,143-163`, `renderers/es2/imagerendereres2.cpp:125-128`
- **Evidenza tecnica:** `resetStateLeftByCore()` chiama `glBindVertexArray(0)`, `glBindBuffer(GL_PIXEL_UNPACK_BUFFER/PACK_BUFFER, 0)`, `glDisable(GL_RASTERIZER_DISCARD)`, `glBindSampler` ad ogni frame senza verificare `openglESVersion >= 3`.
- **Causa e conseguenze:** Errori GL persistenti o crash su dispositivi/emulatori OpenGL ES 2.0.
- **Condizioni di riproduzione:** Esecuzione su contesto `openGLESVersion == 2`.
- **Soluzione proposta:** Salvare `openglESVersion` in `Video` e proteggere tutte le chiamate ES 3.0 con `if (openglESVersion >= 3)`.
- **Rischio di regressione:** Minimo.
- **Test necessari:** Smoke test su AVD/contesto GLES 2.0 con check `glGetError() == GL_NO_ERROR`.

#### [AUD-H12] Crash (`IllegalStateException`) e riuso FD staccati alla ricreazione di `GameActivity`
- **Gravità:** `High` | **Ambito:** Upstream Arcadune/Lemuroid (`lemuroid-app`, `libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `BaseGameActivity.kt:479-490`, `GameViewModelRetroGameView.kt:195-225`, `MobileGameScreen.kt:249-256`, `GLRetroView.kt:673-678`, `AndroidManifest.xml:115-118`
- **Evidenza tecnica:** Su `Activity.recreate()` (o config change non in `configChanges`, es. `grammaticalGender` API 34+), `BaseGameScreenViewModel` rimane in `GameState.Ready`, `MobileGameScreen` invoca `viewModel.createRetroView()`, che lancia `IllegalStateException("Game is not loaded.")`. Inoltre i `ParcelFileDescriptor` sono già stati consumati con `detachFd()`.
- **Causa e conseguenze:** Crash immediato della sessione di gioco con potenziale perdita dei progressi non salvati.
- **Condizioni di riproduzione:** Invocare `Activity.recreate()` o triggerare cambio `grammaticalGender` su Android 14/15 durante il gioco.
- **Soluzione proposta:** Aggiungere `grammaticalGender` a `configChanges` e gestire la ricreazione ricaricando pulitamente la sessione (nuovi PFD dopo teardown ordinato) se `savedInstanceState != null`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test Robolectric/strumentato con `activityScenario.recreate()` su `GameActivity`.

#### [AUD-H13] `retro_disk_control_callback`: puntatore pendente allo stack del core
- **Gravità:** `High` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/environment.cpp:618-621` (confronto con `624-635`)
- **Evidenza tecnica:** `RETRO_ENVIRONMENT_SET_DISK_CONTROL_INTERFACE` memorizza il puntatore raw `data` invece di copiare la struct per valore come fa `SET_DISK_CONTROL_EXT_INTERFACE`.
- **Causa e conseguenze:** Se un core passa una struct allocata sullo stack in `retro_load_game()`, l'accesso successivo (`getAvailableDisks`/`changeDisk`) dereferenzia memoria stack invalida (SIGSEGV / corruzione puntatori funzione).
- **Condizioni di riproduzione:** Core multi-disco con disk control v0 su struct locale + apertura menu cambio disco.
- **Soluzione proposta:** Copiare la struct per valore in un membro `diskControlCallback_` con flag `hasDiskControl_` e null-check.
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Test nativo con struct `retro_disk_control_callback` locale uscita dallo scope.

#### [AUD-H14] `GameLoader` non verifica SHA-256 dei core scaricati non-Azahar e carica offline Azahar non verificato
- **Gravità:** `High` | **Ambito:** KAIRO OS / Arcadune (`retrograde-app-shared`, `lemuroid-app-ext-free`) | **Stato:** `confermato`
- **File e righe:** `retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/game/GameLoader.kt:85-118`, `CoreLibraryLocator.kt:138-154`, `CoreUpdaterImpl.kt:69-74,136`
- **Evidenza tecnica:** `needsCoreUpdate` verifica SHA-256 **solo** per `CoreID.AZAHAR` (`arm64-v8a`); per gli altri ~48 core `findDownloadedLibrary` controlla solo `length() > 1024L`. Inoltre, se l'aggiornamento di Azahar fallisce offline, `onFailure` sopprime l'errore e carica il `.so` obsoleto (`2127.0-alpha3`) o corrotto! In build `freeBundle`, `CoreUpdaterImpl.retrieveFile()` restituisce subito il core bundled ignorando il mismatch.
- **Causa e conseguenze:** Core corrotti o obsoleti vengono caricati con `dlopen`; offline `2127.0-alpha3` corrompe le cache shader `2127.1.1`; aggiornamenti fingerprint senza bump di `CORES_VERSION` restano inefficaci.
- **Condizioni di riproduzione:** Modificare un byte in un `.so` scaricato in `filesDir/cores/2/` o avviare offline con `2127.0-alpha3` in cache.
- **Soluzione proposta:** Verificare `DownloadVerifier.verifyCore()` per tutti i core scaricati (con cache in memoria su `(path, size, mtime)`), rifiutare il caricamento se la verifica fallisce dopo il tentativo di download, e controllare il fingerprint anche sui core bundled prima di saltare il download.
- **Rischio di regressione:** Basso (`~15-60 ms` di hashing SHA-256 all'avvio).
- **Test necessari:** Unit test `GameLoader` su core non-Azahar corrotto, mismatch fingerprint e fallback offline.

#### [AUD-H15] `requestBackgroundSave()` chiama `retro_serialize()` fuori dal GLThread (`useEmulationThread = false`)
- **Gravità:** `High` | **Ambito:** Upstream Arcadune/Lemuroid (`lemuroid-app`) | **Stato:** `probabile`
- **File e righe:** `BaseGameScreenViewModel.kt:599-609`, `GameViewModelSaves.kt:104-110`
- **Evidenza tecnica:** `onStop()` avvia `captureSaveSnapshot(false)` sul runner `Dispatchers.IO` di `GameService`, invocando `retro_serialize()` su un thread privo di contesto EGL.
- **Causa e conseguenze:** Core HW 3D (Azahar, PPSSPP, Flycast, Mupen64Plus, SwanStation) che accedono a stato GL durante la serializzazione possono crashare o produrre autosave corrotti; inoltre può gareggiare con `destroySynchronously()`.
- **Condizioni di riproduzione:** Premere Home (`onStop`) su core 3D HW con AutoSave attivo.
- **Soluzione proposta:** Catturare lo snapshot in memoria sul GLThread (con timeout breve) durante `onPause`/`onStop` prima dello stop del thread GL, delegando a `GameService` solo compressione e scrittura disco.
- **Rischio di regressione:** Basso-Medio (bounded timeout per evitare ANR).
- **Test necessari:** Test strumentato di background/resume con AutoSave su PPSSPP/Azahar/Mupen64Plus.

#### [AUD-H16] `retroGLEventsSubject` (`tryEmit` + `DROP_OLDEST`, `188dde59`) può droppare `SurfaceCreated` e rompe `takeScreenshotPreview`
- **Gravità:** `High` | **Ambito:** KAIRO OS (`188dde59`) + pre-esistente | **Stato:** `confermato`
- **File e righe:** `GLRetroView.kt:171-176,625,644`, `GameViewModelSaves.kt:178-180`
- **Evidenza tecnica:** `SurfaceCreated` e `FrameRendered` (60 Hz) condividono un `MutableSharedFlow(replay = 1, extraBufferCapacity = 1, DROP_OLDEST)`. `FrameRendered` sovrascrive `SurfaceCreated` entro `16 ms`. Inoltre `GameViewModelSaves.takeScreenshotPreview` chiama `waitGLEvent<FrameRendered>()` che si risolve immediatamente sul frame stantio in `replay = 1` precedente alla pausa.
- **Causa e conseguenze:** Qualunque subscriber lento su `SurfaceCreated` resta bloccato per sempre; la preview screenshot può catturare il frame sbagliato/stantio.
- **Condizioni di riproduzione:** Sottoscriversi a `SurfaceCreated` dopo il primo frame, o salvare slot dopo uscita dal menu pausa.
- **Soluzione proposta:** Separare `surfaceCreated: StateFlow<Boolean>` / `firstFrameRendered: StateFlow<Boolean>` da `frameTicks: SharedFlow<Unit>(replay = 0, extraBufferCapacity = 1, DROP_OLDEST)` per attendere un frame effettivamente nuovo.
- **Rischio di regressione:** Basso.
- **Test necessari:** Unit test che verifichi ricezione `SurfaceCreated` dopo 10 `FrameRendered` e reale attesa di nuovo frame in `waitNextFrame()`.

#### [AUD-H17] `GLRetroView.destroySynchronously()` fa fallback off-GLThread dopo `750 ms`
- **Gravità:** `High` | **Ambito:** Upstream Arcadune/LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `GLRetroView.kt:262-289`, `libretrodroid.cpp:678-705`
- **Evidenza tecnica:** Se `latch.await(750L, MILLISECONDS)` scade (es. compilazione shader Azahar >750 ms), invoca `LibretroDroid.destroy()` direttamente dal thread chiamante (UI o IO) senza EGL context.
- **Causa e conseguenze:** Blocca `coreLock` sul Main thread (ANR) e salta `hw_context_destroy()`, lasciando stato GPU sporco nei core HW.
- **Condizioni di riproduzione:** Uscire da un gioco 3DS/PSP durante uno stallo `>750 ms`.
- **Soluzione proposta:** Aggiungere flag atomico `abortRequested` controllato nel loop `step()` per uscire subito da eventuali catch-up ed eseguire sempre `destroy()` su GLThread (mai sul Main thread).
- **Rischio di regressione:** Basso.
- **Test necessari:** Test lifecycle con `step()` simulato da `1 s` verificando chiusura su GLThread senza ANR.

#### [AUD-H18] Leak `ParcelFileDescriptor` su errori di creazione/caricamento `GLRetroView`
- **Gravità:** `High` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `GLRetroView.kt:673-678`, `libretrodroidjni.cpp:570-605`, `libretrodroid.cpp:637-654`
- **Evidenza tecnica:** `detachFd()` viene eseguito in una `.map {}` prima di JNI; se fallisce a metà lista o JNI lancia eccezione prima di `VFS::initialize`, gli FD staccati sono persi. Se `create()` fallisce o l'Activity muore prima di `onSurfaceCreated`, i `ParcelFileDescriptor` non sono mai chiusi.
- **Causa e conseguenze:** Exhaustion descrittori file su giochi multi-disco e violazioni StrictMode.
- **Condizioni di riproduzione:** Fallire `LibretroDroid.create()` o chiudere `GameActivity` durante il caricamento SAF.
- **Soluzione proposta:** Chiudere i PFD non trasferiti in `destroySynchronously()` e proteggere `detachFd()` + passaggio JNI con `try/catch` RAII.
- **Rischio di regressione:** Basso.
- **Test necessari:** Unit test che simuli eccezione in `create()` e verifichi chiusura di tutti i PFD.

#### [AUD-H19] Mutazione in-place del framebuffer `const void*` del core e off-by-one/underflow in `ImageRendererES2/ES3`
- **Gravità:** `High` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `renderers/es3/imagerendereres3.cpp:113-120`, `renderers/es2/imagerendereres2.cpp:63-71,102-110`
- **Evidenza tecnica:** Cast da `const void*` a puntatore mutabile sovrascrivendo i pixel del core in-place; in ES2 `for (int i = 0; i < size - 4; i += 4)` salta l'ultimo pixel e va in underflow se `size < 4`.
- **Causa e conseguenze:** Corruzione grafica su core che riutilizzano il framebuffer (delta/duplicate frame) o SIGSEGV su buffer read-only.
- **Condizioni di riproduzione:** Core `0RGB1555` o `XRGB8888` ES2 che mantiene il framebuffer tra frame.
- **Soluzione proposta:** Convertire in un `std::vector<uint8_t>` scratch riutilizzabile nel renderer e correggere il bound in `i + 3 < size`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test nativo verificando invarianza bit-a-bit del buffer `const void* data` dopo `onNewFrame`.

#### [AUD-H20] `AppUpdater` punta a upstream Arcadune, è rotto dalla rimozione di `REQUEST_INSTALL_PACKAGES` e salta SHA-256 se `null`
- **Gravità:** `High` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/update/AppUpdater.kt:61,69,175-184,344`, `lemuroid-app/src/main/AndroidManifest.xml:26`, `lemuroid-app/build.gradle.kts:39,149`
- **Evidenza tecnica:** `RELEASES_URL` punta a `shahrukhmaniyar/Arcadune`, `applicationId` è ancora `io.github.shahrukhmaniyar.arcadune`, `REQUEST_INSTALL_PACKAGES` è rimosso via `tools:node="remove"` (rendendo `canRequestPackageInstalls()` sempre `false`), e `if (release.sha256 != null && ...)` bypassa l'integrità se il digest manca; in più `release` senza `keystore.properties` firma con `debug.keystore` pubblico.
- **Causa e conseguenze:** Le build `free` di KAIRO propongono di scaricare APK di Arcadune upstream, falliscono l'installazione in-app per permesso mancante, o rischierebbero sovrascrittura se firmate con debug key.
- **Condizioni di riproduzione:** Controllare aggiornamenti da Impostazioni quando esce Arcadune `>1.2.0`.
- **Soluzione proposta:** Cambiare `applicationId`/URI/updater verso il repository KAIRO (oppure disabilitare `AppUpdater` finché non esiste un canale release KAIRO), rendere obbligatorio `release.sha256`, rimuovere il fallback a `debug.keystore` per `release` (fallire la build se `keystore.properties` manca), e riallineare `REQUEST_INSTALL_PACKAGES` solo sui flavor `free` se si vuole il self-update.
- **Rischio di regressione:** Medio (cambio `applicationId` separa i dati rispetto a installazioni esistenti).
- **Test necessari:** Unit test che rifiuti `release.sha256 == null`; test manifest sui permessi dei flavor `free` vs `play`.

#### [AUD-H21] Copertura test gravemente incompleta, falsi positivi e `smoke-test.ps1` rotto
- **Gravità:** `High` | **Ambito:** Metodologia Test/Benchmark | **Stato:** `confermato`
- **File e righe:** `libretrodroid/build.gradle.kts:51`, `libretrodroid/src/main/cpp/CMakeLists.txt:1-147`, `AlternativeCoresArchitectureTest.kt:64-76`, `GameSystemsAndScannerTest.kt:69-72,342-348`, `RetroDeckGameplayEngineTest.kt:200-292,541-645`, `RetroDeckPerfOverlayTest.kt:1-142`, `GameDisplayModePolicyTest.kt:1-59`, `scripts/smoke-test.ps1:1-179`, `.github/workflows/checks.yml:12-13`
- **Evidenza tecnica:** `0` test in `:libretrodroid` (Kotlin e C++), `0` in `:lemuroid-app-ext-free`, `0` `androidTest`/Compose UI; CI disabilitata su push/PR; `GameSystemsAndScannerTest` testa chiave morta + skippa test legato a `C:/Users/shahr/...`; `AlternativeCoresArchitectureTest` testa metodo bypassato da `cb10b71e`; `RetroDeckGameplayEngineTest` usa `Thread.sleep` e micro-benchmark x86 senza blackhole presentato come budget 90 Hz A33; `smoke-test.ps1` cerca vecchie stringhe Arcadune in portrait usando `adb.exe`.
- **Causa e conseguenze:** Tutti i bug critici trovati in questo audit sono passati con suite "100% verde".
- **Condizioni di riproduzione:** Ispezione diretta dei test e di `scripts/smoke-test.ps1`.
- **Soluzione proposta:** Introdurre test C++ host (`perftracker`, `fpssync`, `videolayout`), test `:lemuroid-app-ext-free` su ZIP/SHA-256, test Compose UI (`createComposeRule`), sostituire `Thread.sleep` con `StandardTestDispatcher`, rimuovere benchmark JUnit x86, sostituire `smoke-test.ps1` con script Linux `retrodeck-adb` KAIRO landscape-only, e sistemare i 4 symlink di `lemuroid-cores` per riattivare la CI.
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Nuova suite C++ + Compose + `ext-free` + smoke test dispositivo.

---

### Medium

#### [AUD-M01] `GameDisplayModeController`: judder 3:2 su pannelli 60/90 Hz sani, `activeMode` stantia, `targetFps` fisso 60 Hz e race con `FPSSync`
- **Gravità:** `Medium` | **Ambito:** KAIRO OS (`188dde59`) | **Stato:** `confermato`
- **File e righe:** `GameDisplayModeController.kt:46-73,108-137,174-237`, `GameActivity.kt:21-22`, `TVGameActivity.kt:15-42`, `GLRetroView.kt:238,285-287`
- **Evidenza tecnica:** Preferisce sempre 90 Hz a 60 Hz; passa `activeMode.refreshRate` (`90`/`120 Hz`) con `FIXED_SOURCE`+`CHANGE_FRAME_RATE_ALWAYS`; cacha `activeMode` una sola volta; `targetFps` hardcoded `60.0f`; `GLRetroView.getDefaultRefreshRate()` legge il refresh prima del completamento del cambio modo.
- **Causa e conseguenze:** Su telefoni con 60 Hz funzionante introduce judder 3:2 (`98.7%` salti `>8 ms`) e consumo extra; su LTPO blocca a 120 Hz; su cambi display/risoluzione usa `modeId` invalido; su PAL 50 Hz forza target sbagliato; all'avvio può partire in VSync a 90 Hz (`1.5×` velocità per `~1.33 s`).
- **Condizioni di riproduzione:** Eseguire su qualsiasi dispositivo 60/90 Hz non-A33, su gioco PAL 50 Hz, o collegare display esterno.
- **Soluzione proposta:** Gating della preferenza `90 > 60 Hz` tramite quirk dispositivo/preferenza utente (default 60 Hz se multiplo esatto su pannelli sani); passare `contentFps` reale; invalidare `activeMode` su `DisplayListener` / `onResume` se i modi cambiano; sincronizzare `refreshRate` verso `LibretroDroid` dopo `setFrameRate`.
- **Rischio di regressione:** Medio (mantenere attivo il quirk 90 Hz su A33 `Floppy-V`).
- **Test necessari:** Unit test PAL 50 Hz, test cambio modi display e test su dispositivo 60/90 Hz sano + A33.

#### [AUD-M02] `CorePerfTracker` azzera freeze reali `>500 ms`, falsa commento lock-order e distorce metriche in catch-up/FF; `RetroDeckPerfOverlay` ricompone `MobileGameScreen` a 2 Hz
- **Gravità:** `Medium` | **Ambito:** KAIRO OS (`2dc0114d`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/perftracker.h:47-53,112-120,153-163,221-229,256`, `libretrodroid.cpp:735-818,898`, `MobileGameScreen.kt:109-133,218-269,411-428`, `RetroDeckPerfOverlay.kt:139,173-179,482-496`
- **Evidenza tecnica:** `stepIntervalMs > 500.0` invoca `resetGlState()` cancellando 1% low, max e sparkline; `snapshotMutex_` viene preso sotto `coreLock` contraddicendo il commento a riga 256; `perfMetrics` in `MobileGameScreen` fa ricomporre l'intero `BoxWithConstraints` (inclusi 2 `SideEffect` e `AndroidView.update` che alloca `OnTouchListener`) ogni 500 ms passando un `FloatArray` instabile.
- **Causa e conseguenze:** Freeze reali di shader compile >500 ms spariscono dal contatore FPS; falso `showSeparateVideoFps` durante fast-forward/catch-up; lavoro UI inutile ogni 500 ms.
- **Condizioni di riproduzione:** Attivare overlay FPS durante compilazione shader 3DS o fast-forward.
- **Soluzione proposta:** Rimuovere il reset automatico a 500 ms (usare solo `pause`/`resume`), esporre media 1% low + p99, documentare l'ordine `coreLock → snapshotMutex_`, e isolare lo stato polling `perfMetrics` dentro un composable figlio autonomo con wrapper `@Immutable`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test C++ su `CorePerfTracker` con freeze da `2 s` e fast-forward 2×; test recomposition count su `MobileGameScreen`.

#### [AUD-M03] Sharp Bilinear (`rsn8887`): degradazione a bilineare sotto 2×, `screenDensity` scalare e seam bleed dual-screen
- **Gravità:** `Medium` | **Ambito:** KAIRO OS (`8dbf08ad`) + LibretroDroid | **Stato:** `confermato`
- **File e righe:** `shadermanager.cpp:128-155`, `video.cpp:211-233,261-263`, `videolayout.cpp:226-260`, `RetroDeckDualScreenEngine.kt:64-82`
- **Evidenza tecnica:** `floor(screenDensity)` scende a `1.0` appena `density < 2.0` (3DS 2× Dual Split = `1.775×`, 3DS 3× Top = `1.5×`, mini-screen = `0.70×` senza mipmap); `screenDensity` è uno scalare `min(x, y)` e nel percorso single-screen ignora `viewportRect`; i sub-quad 3DS non clampano le UV, campionando con `GL_LINEAR` 50% dello schermo adiacente sui bordi.
- **Causa e conseguenze:** Nitidezza annullata a 2×/3×, aliasing in downscale sul mini-screen, linee di bleed lungo la giunzione tra schermo superiore e inferiore 3DS.
- **Condizioni di riproduzione:** 3DS a risoluzione 2×/3× in Dual Split o Floating su A33 (`2400×1080`).
- **Soluzione proposta:** Passare `uniform vec2 screenDensityXY` calcolato dal quad effettivo + `uniform vec4 uvClampBounds` per regione (clamp `sharpCoords` a `[uMin+0.5/w, uMax-0.5/w]`), e usare un filtro AA-pixel-art frazionario (es. pixellate/sharp-bilinear frazionario) quando `density < 2.0`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test visuale/readback su giunzione 3DS top/bottom a 1×, 2× e 3×.

#### [AUD-M04] Ordering bug cambio shader / resize su HW core (1 frame nero e mismatch FBO)
- **Gravità:** `Medium` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid.cpp:925-933`, `framebufferrenderer.cpp:36-50,125-130`, `video.cpp:191-208`
- **Evidenza tecnica:** `onNewFrame()` rialloca un FBO vuoto prima che `renderFrame()` disegni il frame appena prodotto, e `updateProgram()` gira dentro `renderFrame()` dopo `onNewFrame()`, creando un frame di disallineamento tra `shadersChain` e `framebuffers` al cambio 1-pass ↔ multi-pass.
- **Causa e conseguenze:** Flash nero di 1 frame o frame corrotto al cambio filtro/risoluzione su core HW.
- **Condizioni di riproduzione:** Cambiare filtro tra Sharp e CUT2/CUT3 o risoluzione su Azahar/SwanStation.
- **Soluzione proposta:** Eseguire `updateProgram()` prima di `onNewFrame()` e differire la riallocazione FBO a dopo `renderFrame()` (usando `glTexParameteri` in-place se cambia solo `linearTexture`).
- **Rischio di regressione:** Medio (preservare `keptName` per YabaSanshiro).
- **Test necessari:** Test cambio live Sharp ↔ CUT2 ↔ CUT3 su core HW.

#### [AUD-M05] Precisione GLSL (`lcdShaderFragment` `mediump` UV, `CUT2`/`CUT3` `precision lowp`, dead varying)
- **Gravità:** `Medium` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `shadermanager.cpp:114,190,379,402,628,667,676,877,900,1116,1134,1326,1379,1388`
- **Evidenza tecnica:** `lcdShaderFragment:114` calcola `mediump vec2 sharpCoords` (fp16 = passo `1/1024`, troppo grossolano per texture `>1024 px` come 3DS 3×); `CUT2`/`CUT3` usano `precision lowp float` con valori fino a `50.0` (fuori dal range garantito `(-2, 2)` GLSL ES 1.00); `varying coords` morto in 2 pass.
- **Causa e conseguenze:** Texel snapping/shimmering con LCD ad alte risoluzioni interne e portabilità fragile su GPU con vero `lowp` 8/10-bit.
- **Condizioni di riproduzione:** Filtro LCD su 3DS 3× (`1200×1440`) o GPU non-Mali con `lowp` stretto.
- **Soluzione proposta:** Promuovere `sharpCoords` a `HIGHP`, alzare `CUT2`/`CUT3` a `precision mediump float`, rimuovere i varying inutilizzati.
- **Rischio di regressione:** Trascurabile.
- **Test necessari:** Validazione `glslangValidator` + test visuale LCD a 3×.

#### [AUD-M06] Conflitto tra opzioni core `citra_layout_option`/`citra_swap_screen` e crop UV di `RetroDeckDualScreenEngine`
- **Gravità:** `Medium` | **Ambito:** KAIRO OS (`retrograde-app-shared`, `lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `GameSystem.kt:1959-1988`, `GameViewModelRetroGameView.kt:678-683`, `RetroDeckDualScreenEngine.kt:77-82`
- **Evidenza tecnica:** Le opzioni core permettono all'utente di cambiare il layout interno Azahar in `Side by Side` o invertire gli schermi, mentre `RetroDeckDualScreenEngine.N3DS` ritaglia rigidamente `top=[0,0,1,0.5]` e `bottom=[0.1,0.5,0.9,1.0]`.
- **Causa e conseguenze:** Immagine tagliata e distorta se l'utente modifica quelle opzioni in "Impostazioni emulatore".
- **Condizioni di riproduzione:** Cambiare `citra_layout_option` in `Side by Side` su Azahar.
- **Soluzione proposta:** Bloccare `citra_layout_option = "Default Top-Bottom Screen"` e `citra_swap_screen = "Top"` quando `RetroDeckDualScreenEngine` è attivo e nascondere le due opzioni conflittuali dal menu.
- **Rischio di regressione:** Basso.
- **Test necessari:** Unit test che verifichi l'override del layout canonico quando `screenRegions` è attivo.

#### [AUD-M07] Gestione ciclo di vita cache Azahar: crescita illimitata (`41 MB`), invalidazione ANR su LineageOS e zero osservabilità cache-hit
- **Gravità:** `Medium` | **Ambito:** KAIRO OS (`libretrodroid`, `lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/environment.cpp:524-542`, `libretrodroid/src/main/cpp/log.h:23`, `docs/benchmarks/oom-gamespace-adpf-2026-12-29/SESSION_REPORT.md:138-141`, `docs/benchmarks/azahar-cache-fix-2026-12-29/AZAHAR_CACHE_FIX_REPORT.md:47`
- **Evidenza tecnica:** `VERBOSE_LOGGING = false` sopprime tutti i `RETRO_LOG_INFO` (inclusi `LoadTransferable`/`LoadPrecompiled`: `0` messaggi in tutte le 22 run); `precompiled` già a `41 MB` per un solo gioco senza quota/pulizia; dopo cambio driver (LineageOS) Azahar ricompilerà l'intera `transferable` sincronicamente su GLThread senza UI di progresso.
- **Causa e conseguenze:** Impossibile misurare i cache hit reali; rischio ANR/schermo nero al primo avvio dopo upgrade driver/ROM o importazione Shader Forge; occupazione disco crescente senza controllo.
- **Condizioni di riproduzione:** Aggiornare driver GPU/ROM Android (es. installazione LineageOS) mantenendo una `transferable` da `5+ MB`.
- **Soluzione proposta:** Aggiungere filtro log diagnostico mirato per `ShaderDiskCache` in build debug/bench, UI di gestione/pulizia cache shader per gioco, e schermata di progresso durante precompilazione.
- **Rischio di regressione:** Basso.
- **Test necessari:** Verifica log `LoadTransferable`/`LoadPrecompiled` su 3 run consecutive sulla stessa scena + test pulizia cache.

#### [AUD-M08] `MainActivity` (`CATEGORY_HOME`) chiama `finish()` su Back alla root Home
- **Gravità:** `Medium` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `AndroidManifest.xml:47-63`, `RetroDeckShell.kt:177,260-269`
- **Evidenza tecnica:** Alla tab `HOME` senza overlay, `BackHandler` è disabilitato e `KEYCODE_BUTTON_B` ritorna `false` → Android invoca `finish()` sull'Activity Home.
- **Causa e conseguenze:** Usato come launcher Home predefinito, premere Back o `B` causa flash nero / ricreazione del task Home.
- **Condizioni di riproduzione:** Impostare KAIRO come app Home predefinita e premere Back/B in Home.
- **Soluzione proposta:** Rilevare `CATEGORY_HOME` / task root come launcher predefinito e consumare Back/`B` come no-op alla root Home.
- **Rischio di regressione:** Basso (mantenere uscita normale quando lanciato come app standard).
- **Test necessari:** Test Robolectric con intent `CATEGORY_HOME` verificando `!activity.isFinishing` su Back.

#### [AUD-M09] Chiusura Search con gamepad `B` lascia il focus orfano
- **Gravità:** `Medium` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `RetroDeckShell.kt:243-247`, `RetroDeckHomeScreen.kt:219-223`
- **Evidenza tecnica:** `RetroDeckShell` intercetta `KEYCODE_BUTTON_B` mutando `searchOpen.value = false` direttamente, saltando `closeSearch()`, `Sfx.BACK` e `restoreFocus = true`.
- **Causa e conseguenze:** L'utente con controller fisico perde il focus sul carosello dopo aver chiuso la ricerca con `B`.
- **Condizioni di riproduzione:** Aprire ricerca con controller, poi premere `B`.
- **Soluzione proposta:** Osservare la transizione `searching: true → false` in `RetroDeckHomeScreen` per ripristinare `entryRequester` e riprodurre `Sfx.BACK`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test UI Compose verificando ritorno del focus su `entryRequester` dopo `KEYCODE_BUTTON_B`.

#### [AUD-M10] Animazioni `width`/`height` in `LazyRow` e tripla decodifica Coil delle copertine
- **Gravità:** `Medium` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `KairoCarousel.kt:252-262,308,837-875`, `KairoGamePanel.kt:552-586`, `KairoAtmosphere.kt:70-123`
- **Evidenza tecnica:** `KairoCarouselCard` anima `.width`/`.height` con `animateDpAsState` (relayout `LazyRow` ad ogni frame); `decodeSizePx` cambia `380 ↔ 640` al cambio selezione (cache miss Coil ad ogni step); ogni card con `fitWithAmbient` avvia 2 `AsyncImage` + 3° decode software `320×320` + `createScaledBitmap` + `IntArray` in `KairoAtmosphere`, che aggiorna `LocalKairoAccent` ricomponendo tutta la shell.
- **Causa e conseguenze:** Frame drop e churn GC/bitmap durante scorrimento veloce della libreria su Exynos 1280 (A33 5G).
- **Condizioni di riproduzione:** Scorrimento rapido con stick/D-pad in Home o `KairoLibraryGrid` (modalità grafica normale).
- **Soluzione proposta:** Unificare `decodeSizePx` fisso (`512` carosello / `360` griglia), rimuovere il secondo `AsyncImage` ambient usando gradiente `LocalKairoAccent` o il painter già decodificato, richiedere direttamente `64×64` in `KairoAtmosphere`, e valutare scale via `graphicsLayer`.
- **Rischio di regressione:** Basso-Medio (verifica visiva spaziatura carosello).
- **Test necessari:** Profiling `dumpsys gfxinfo` durante sweep di 20 titoli su A33 5G.

#### [AUD-M11] `RetroDeckTouchOverlay` lascia pulsanti bloccati su apertura overlay e attiva `MENU`/`LAYOUT` su `ACTION_CANCEL`
- **Gravità:** `Medium` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `RetroDeckTouchOverlay.kt:85-128`, `RetroDeckTouchLayoutEngine.kt:552-575`, `MobileGameScreen.kt:265`
- **Evidenza tecnica:** `DisposableEffect(router)` non chiama `router.releaseAll()` quando `editingActive` diventa `true`; `PointerEventType.Cancel` passa da `onPointerUp` attivando `OpenQuickMenu`/`CycleDsLayout`; i tocchi sui pulsanti virtuali non vengono consumati (`change.consume()`) potendo filtrare a `GLRetroView.onTouchEvent`.
- **Causa e conseguenze:** Pulsanti incastrati in stato premuto al ritorno dal Quick Menu; apertura involontaria del menu quando arriva una notifica o si tira giù la tendina Android.
- **Condizioni di riproduzione:** Tenere premuto un pulsante touch mentre si apre Quick Menu via controller, oppure toccare il pill `MENU` e tirare giù la status bar.
- **Soluzione proposta:** `LaunchedEffect(editingActive) { if (editingActive) router.releaseAll() }`, gestire `ACTION_CANCEL` chiamando `router.releaseAll()`, e consumare gli eventi catturati dal router touch.
- **Rischio di regressione:** Basso.
- **Test necessari:** Unit test su `RetroDeckMultiTouchRouter` per `ACTION_CANCEL` + test Compose su flip `editingActive`.

#### [AUD-M12] `RetroDeckScaleMode` Globale/Console viene resettato tornando da `GameMenuActivity`
- **Gravità:** `Medium` | **Ambito:** KAIRO OS (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `RetroDeckGameplayConfig.kt:540-546`, `GameViewModelRetroGameView.kt:405-408,464-465,480-488`, `MobileGameScreen.kt:232-243`
- **Evidenza tecnica:** Al resume `initializeCoreVariablesFlow()` chiama `updateScreenFilter()` sovrascrivendo `retroGameView.aspectRatioOverride` con la vecchia preferenza per-gioco `screenSize(game)`, che `RetroDeckGameplayPrefsStore` aggiorna solo quando `tier == GAME`.
- **Causa e conseguenze:** Impostando `Fill` o `Stretch` a livello `Globale` o `Console`, aprire e chiudere "Impostazioni emulatore" riporta silenziosamente il video a `Original`.
- **Condizioni di riproduzione:** Quick Menu → tier Globale/Console → `Fill` → aprire e chiudere Impostazioni emulatore.
- **Soluzione proposta:** Riapplicare `retroDeckGameplay.config.value.scaleMode` su `onResume` o disabilitare l'override legacy in `updateScreenFilter()` quando `RetroDeckGameplayController` è attivo.
- **Rischio di regressione:** Basso.
- **Test necessari:** Unit test sul ciclo `updateScreenFilter` + `RetroDeckGameplayController`.

#### [AUD-M13] Race concorrente su `destroySynchronously()` e leak `UncaughtExceptionHandler` in `BaseGameActivity`
- **Gravità:** `Medium` | **Ambito:** Upstream Arcadune/Lemuroid (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `BaseGameActivity.kt:279-292,469-478,530-541`
- **Evidenza tecnica:** `finishAndExitProcess()` lancia `GlobalScope.launch(IO)` che chiama `destroySynchronously()` + `requestTermination()` mentre `finish()` fa invocare `onDestroy()` sul Main thread che richiama gli stessi metodi. `setUpExceptionsHandler()` cattura `this@BaseGameActivity` nel default handler statico senza ripristinarlo in `onDestroy()`.
- **Causa e conseguenze:** Race tra IO e Main thread durante il teardown del core (rischio ANR) e leak dell'Activity.
- **Condizioni di riproduzione:** Uscita normale o per errore da qualsiasi gioco.
- **Soluzione proposta:** Proteggere `destroySynchronously()` con `AtomicBoolean` eseguendolo una sola volta nella coda `GameService` dopo il completamento del salvataggio, e ripristinare `previousHandler` in `onDestroy()`.
- **Rischio di regressione:** Medio (garantire ordine salvataggio → teardown → `exitProcess`).
- **Test necessari:** Test d'integrazione che verifichi ordine `writeSnapshot → destroySynchronously (1×) → termination`.

#### [AUD-M14] `GameInteractor` perde `CoroutineScope` `@PerActivity` mai cancellato & `MainGameContextActions` privo di focus ring
- **Gravità:** `Medium` | **Ambito:** KAIRO OS / Arcadune (`lemuroid-app`) | **Stato:** `confermato` (leak) / `probabile` (key timing)
- **File e righe:** `GameInteractor.kt:22-30`, `MainActivity.kt:515-549,621-624,677-691`, `MainGameContextActions.kt:120-160,494-662`
- **Evidenza tecnica:** `GameInteractor` (`@PerActivity`) crea `CoroutineScope(SupervisorJob() + Dispatchers.IO)` mai cancellato trattenendo `MainActivity`; `MainGameContextActions` usa `collectIsPressedAsState` ma mai `collectIsFocusedAsState` (nessun bordo di focus visibile).
- **Causa e conseguenze:** Leak di `MainActivity` su import copertine/shortcut; navigazione controller alla cieca nel menu contestuale `START`.
- **Condizioni di riproduzione:** Aprire menu `START` con controller fisico (nessun focus visibile); ruotare/ricreare `MainActivity` durante import cover.
- **Soluzione proposta:** Usare `activity.lifecycleScope` o scope applicativo senza riferimento Activity in `GameInteractor`; aggiungere `collectIsFocusedAsState` + bordo focus in `MainGameContextActions`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test UI Compose di navigazione focus su `MainGameContextActions`.

#### [AUD-M15] JNI LocalRef leak, `NewStringUTF` hazard, `std::out_of_range` non gestito in `Environment`, leak `dlopen` e allocazione per-frame DS/3DS
- **Gravità:** `Medium` | **Ambito:** Upstream LibretroDroid (`libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `libretrodroidjni.cpp:147-219,480-485,577-599,646-652`, `javautils.cpp:59-61`, `jnistring.cpp:20-26`, `environment.cpp:259-278`, `core.cpp:36-65`, `video.cpp:213`, `videolayout.cpp:240-243`, `utils.cpp:25-34`, `microphone.cpp:36-74`, `vfs.cpp:94-112`
- **Evidenza tecnica:** (1) `getVariables()`/`getControllers()`/`forEachOnJavaIterable()`/`step()` rumble non chiamano `DeleteLocalRef` e usano `NewStringUTF` invece di `safeJStringFromUtf8`; `JniString` non controlla `nullptr`. (2) `environment_handle_set_variables` può lanciare `std::out_of_range` attraverso `extern "C"` (`std::terminate`). (3) `Core::open()` perde `libHandle` su eccezione `get_symbol()` e non logga `dlerror()`. (4) `Video::renderFrame()` copia un `std::vector<ScreenRegion>` sullo heap 60 volte/sec su DS/3DS. (5) `Utils::readFileAsBytes(string)` fa `new char[SIZE_MAX]` se `tellg() == -1`. (6) `Microphone::open()` / `VFS::getInterface()` hanno null-deref e piccoli leak `new`.
- **Causa e conseguenze:** Rischi crash CheckJNI/ART su core con 200+ opzioni (Azahar/PPSSPP), terminazione improvvisa su variabili malformate, jitter GC/allocator C++ su DS/3DS, diagnostica `dlopen` opaca.
- **Condizioni di riproduzione:** Avvio core complesso con CheckJNI attivo; gioco DS/3DS attivo; `.so` corrotto o path ROM non leggibile.
- **Soluzione proposta:** `PushLocalFrame`/`DeleteLocalRef` + `safeJStringFromUtf8` + guard `JniString`; controllo `npos` in `environment.cpp:260`; `try/catch` + `dlerror()` in `Core::open()`; `cachedRegions_` membro in `Video`; `std::ios::binary` + check apertura in `Utils::readFileAsBytes`; interfacce `static` in `VFS`/`Microphone`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test nativi unitari sui casi malformati + esecuzione con CheckJNI.

#### [AUD-M16] `proguard-rules.pro` ha `-dontoptimize` e `build.gradle.kts` disabilita lint `TrustAllX509TrustManager`
- **Gravità:** `Medium` | **Ambito:** Infrastruttura / Build (`lemuroid-app`, root) | **Stato:** `confermato`
- **File e righe:** `lemuroid-app/proguard-rules.pro:2`, `build.gradle.kts:15,17,20,69`, `gradle/wrapper/gradle-wrapper.properties`, `lemuroid-app/build.gradle.kts:21,158-165`
- **Evidenza tecnica:** `-dontoptimize` disabilita le ottimizzazioni R8 in `release` e `preview`; `TrustAllX509TrustManager` è soppresso globalmente; `gradle-wrapper.properties` non ha `distributionSha256Sum`; versioni plugin Gradle disallineate (`serialization 1.4.0` vs Kotlin `2.0.21`, `com.android.test 8.7.1` vs AGP `8.4.0`); `preview` usa stesso `applicationIdSuffix=".debug"` e `versionNameSuffix="-DEBUG"` di `debug`.
- **Causa e conseguenze:** Le build `release`/`preview` perdono inlining/ottimizzazioni Compose & Kotlin di R8; future regressioni TLS passerebbero il lint; impossibile distinguere `debug` da `preview` nei benchmark solo da package/versionName.
- **Condizioni di riproduzione:** Ispezione `proguard-rules.pro`, `build.gradle.kts` e build `freeDynamicRelease`/`freeDynamicPreview`.
- **Soluzione proposta:** Rimuovere `-dontoptimize` (verificando regole keep su serializzazione/JNI/Dagger), riabilitare `TrustAllX509TrustManager`, aggiungere `distributionSha256Sum`, allineare plugin Gradle, e distinguere `versionNameSuffix = "-PREVIEW"` su `preview`.
- **Rischio di regressione:** Medio per rimozione `-dontoptimize` (richiede smoke test completo su build `preview`/`release`).
- **Test necessari:** Build `freeDynamicPreview` + smoke test completo su dispositivo + test serializzazione/RA/saves.

#### [AUD-M17] Dipendenze obsolete con CVE note (`OkHttp 4.9.1`, `Okio 2.10.0`, `Guava 30.1.1`) & `SavesArchive` zip-bomb su `backup-info.json`
- **Gravità:** `Medium` | **Ambito:** Sicurezza / Supply Chain (`buildSrc`, `retrograde-app-shared`) | **Stato:** `confermato`
- **File e righe:** `buildSrc/src/main/java/deps.kt:13-16,158-166`, `retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/saves/backup/SavesArchive.kt:61`, `PPSSPPAssetsManager.kt:42`, `lemuroid-app/src/main/AndroidManifest.xml:39,95-101`, `lemuroid-app/src/main/res/xml/network_security_config.xml:1-6`
- **Evidenza tecnica:** `Okio 2.10.0` (CVE-2023-3635 GzipSource DoS), `Guava 30.1.1-android` (CVE-2023-2976 / CVE-2020-8908), `OkHttp 4.9.1` (2021), `Dagger 2.19`, `android.arch.lifecycle 1.1.1` (Jetifier); `SavesArchive.read()` legge `backup-info.json` con `zip.readBytes()` illimitato prima del check `MAX_TOTAL_BYTES`; `PPSSPPAssetsManager` cancella asset validi su errore di rete; `allowBackup="true"` senza regole backup; `ExternalGameLauncherActivity` accetta `content`/`file` senza MIME; HTTP cleartext permesso per `thumbnails.libretro.com`.
- **Causa e conseguenze:** Esposizione a DoS/OOM su backup malevoli o risposte gzip, superficie CVE nelle dipendenze di rete, perdita asset PPSSPP offline, app offerta in "Apri con" per file generici.
- **Condizioni di riproduzione:** Importare un backup `.zip` con `backup-info.json` decompresso >200 MB; aggiornare asset PPSSPP senza rete.
- **Soluzione proposta:** Aggiornare `OkHttp 4.12.0`, `Okio 3.9+`, `Guava 33+`; limitare la lettura di `backup-info.json` (es. max 64 KB); in `PPSSPPAssetsManager` non cancellare asset esistenti finché download+SHA-256 non sono riusciti; aggiungere `dataExtractionRules`/`fullBackupContent` che escludano le preferenze RA; migrare cover Libretro a HTTPS.
- **Rischio di regressione:** Basso-Medio (verificare compatibilità Retrofit/Coil dopo upgrade OkHttp/Okio).
- **Test necessari:** Test `SavesArchiveTest` con `backup-info.json` sovradimensionato; test `PPSSPPAssetsManager` su errore HTTP che verifica conservazione asset esistenti.

#### [AUD-M18] `baselineprofile/` non manutenuto e `AchievementsBridge.eventsFlow` può perdere eventi achievement
- **Gravità:** `Medium` | **Ambito:** KAIRO OS / Upstream (`baselineprofile`, `libretrodroid`) | **Stato:** `confermato`
- **File e righe:** `baselineprofile/src/main/java/.../BaselineProfileGenerator.kt:40-62`, `StartupBenchmarks.kt:45-69`, `libretrodroid/src/main/java/com/swordfish/libretrodroid/AchievementsBridge.kt:85,207`
- **Evidenza tecnica:** `BaselineProfileGenerator` e `StartupBenchmarks` contengono solo template `TODO` e non esercitano KAIRO; `AchievementsBridge.eventsFlow` (`replay=0, extraBufferCapacity=128, SUSPEND`) usa `tryEmit()` non controllato, perdendo silenziosamente eventi emessi prima che la UI raccolga o durante burst.
- **Causa e conseguenze:** Nessuna compilazione AOT ottimizzata per il launcher Compose KAIRO in release; possibili popup/eventi RetroAchievements persi all'avvio del gioco.
- **Condizioni di riproduzione:** Emissione evento RA prima della sottoscrizione UI; build release senza profilo aggiornato.
- **Soluzione proposta:** Implementare i percorsi reali KAIRO in `BaselineProfileGenerator`; usare buffer adeguato o `Channel`/queue con replay dello stato iniziale per `AchievementsBridge`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Unit test `AchievementsBridge` verificando consegna eventi emessi prima del collector.

#### [AUD-M19] Igiene repository, bloat Git (`+236k` righe, `83 MB`), percorsi PII e cartella non tracciata `optimizer/` (MIT)
- **Gravità:** `Medium` | **Ambito:** Infrastruttura / Igiene Repo | **Stato:** `confermato`
- **File e righe:** `docs/benchmarks/*` (~50+ CSV/JSON raw committati), `.agents/skills/*` (`8.0 MB`), `.opencode/skills/*` (non tracciato), `optimizer/*` (non tracciato, licenza MIT), `docs/screenshots/arcadune-index/*` (`4.0 MB` non tracciato), `docs/RETRODECK_CHECKPOINT.md:6-7`, `docs/RETRODECK_SKILLS_GUIDE.md:26-30`, `docs/benchmarks/*/raw/*_summary.json`, `gradle.properties`, `gradlew`
- **Evidenza tecnica:** Il 98.3% di `188dde59` sono dump CSV/JSON grezzi; percorsi macchina personali (`/home/ersi/...`, `C:\Users\ersi\...`, `C:/Users/shahr/...`) sono committati in decine di file; `optimizer/` è un tool Python MIT separato che bypassa `retrodeck-adb` e misura `gfxinfo` sbagliato; `gradle.properties`/`gradlew` restano sporchi nel working tree.
- **Causa e conseguenze:** Rallentamento operazioni Git/audit, rischio leak percorsi locali e mescolanza licenze, rischio commit accidentale dei limiti homeserver o di `optimizer/`.
- **Condizioni di riproduzione:** `git status` e `git show --stat 188dde59`.
- **Soluzione proposta:** Spostare i dump grezzi di benchmark fuori da Git (archivio esterno o Git LFS/release artifact, mantenendo in Git solo report sintetici sanitizzati senza path assoluti); spostare `optimizer/` in un repository separato; spostare i limiti homeserver in `~/.gradle/gradle.properties` (solo previa approvazione infrastrutturale esplicita secondo `AGENTS.md`).
- **Rischio di regressione:** Nessuno sul runtime app.
- **Test necessari:** Controllo `git status` pulito e verifica assenza path assoluti locali nei nuovi report.

---

### Low

#### [AUD-L01] `GameViewModelSaves.saveSlot` ignora il fallimento scrittura e `StatesManager` usa `assert`
- **Gravità:** `Low` | **Ambito:** Upstream Arcadune/Lemuroid | **Stato:** `confermato`
- **File e righe:** `GameViewModelSaves.kt:49-56`, `StatesManager.kt:23,33,42`
- **Evidenza tecnica:** `statesManager.setSlotSave(...)` ritorna `Boolean` ignorato dal chiamante; `getSlotSave`/`setSlotSave` usano `assert(...)` (disabilitato su ART) mentre `deleteSlotSave` usa `require(...)`.
- **Causa e conseguenze:** Fallimento silenzioso su disco pieno al salvataggio slot; nessun guard su indici invalidi in runtime Android.
- **Condizioni di riproduzione:** Salvataggio slot con storage esaurito.
- **Soluzione proposta:** Gestire il `Boolean` con toast d'errore + log failure in `takeScreenshotPreview`; sostituire `assert` con `require`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Unit test `GameViewModelSaves.saveSlot` con `setSlotSave = false`.

#### [AUD-L02] `RetroDeckSystemStatus`: letture ridondanti su Main thread e `registerReceiver` senza flag `RECEIVER_NOT_EXPORTED`
- **Gravità:** `Low` | **Ambito:** KAIRO OS | **Stato:** `confermato`
- **File e righe:** `RetroDeckSystemStatus.kt:51-62,95`
- **Evidenza tecnica:** Chiama `readBattery` 2× e `connectedControllers` 3× sincronicamente in composizione iniziale; usa `context.registerReceiver` invece di `ContextCompat.registerReceiver(..., RECEIVER_NOT_EXPORTED)`.
- **Causa e conseguenze:** Lavoro IPC ridondante al cold start e mancata esplicitazione flag export su Android 14+.
- **Condizioni di riproduzione:** Ogni avvio di `MainActivity`.
- **Soluzione proposta:** Calcolare una volta per `remember` e usare `ContextCompat.registerReceiver(..., RECEIVER_NOT_EXPORTED)`.
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Unit/Robolectric test sul numero di chiamate iniziali.

#### [AUD-L03] `RetroDeckHomeScreen` ricompone l'intera schermata su `saveAvailability` e scansiona `itemSnapshotList`
- **Gravità:** `Low` | **Ambito:** KAIRO OS | **Stato:** `confermato`
- **File e righe:** `RetroDeckHomeViewModel.kt:132-151`, `RetroDeckHomeScreen.kt:132-155`
- **Evidenza tecnica:** `checkSaveForGame` copia l'intera `ConcurrentHashMap` in un nuovo `HashMap` ad ogni cambio focus, ricomponendo tutto `RetroDeckHomeScreen`; `paging.itemSnapshotList.items` viene mappato in liste ID ad ogni snapshot.
- **Causa e conseguenze:** Overhead CPU/allocazioni crescente su librerie da centinaia di giochi.
- **Condizioni di riproduzione:** Navigazione rapida su libreria grande.
- **Soluzione proposta:** Passare lookup stabile `(Int) -> Boolean` o `derivedStateOf` per item ed evitare allocazione di `loadedIds` quando `useRecentsCarousel == true`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Verifica conteggio ricomposizioni in Compose.

#### [AUD-L04] `KairoAppsPage` (`@Immutable` su `ResolveInfo` mutabile), `KairoGalleryPage` e `RetroDeckTrophiesScreen` (avatar non ridimensionato)
- **Gravità:** `Low` | **Ambito:** KAIRO OS | **Stato:** `confermato`
- **File e righe:** `KairoAppsPage.kt:79-87,240-243,300-325`, `KairoGalleryPage.kt:238-241`, `RetroDeckTrophiesScreen.kt:357-361`
- **Evidenza tecnica:** `@Immutable` applicato a classe con campo `ResolveInfo` mutabile; `labelCache` `mutableStateMapOf` invalida tutti i tile; assenza di `contentType` nelle griglie; avatar RA senza `ImageRequest.size(160, 160)`.
- **Causa e conseguenze:** Ricomposizioni inutili e bitmap sovradimensionate nelle pagine secondarie.
- **Condizioni di riproduzione:** Apertura Dock App/Galleria o pagina Trofei.
- **Soluzione proposta:** Aggiungere `contentType`, sostituire `labelCache` con `ConcurrentHashMap`, rimuovere `ResolveInfo` dal modello UI `@Immutable`, ridimensionare l'avatar Coil.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test rendering Compose su App/Galleria/Trofei.

#### [AUD-L05] Schermo nero privo di feedback durante il caricamento gioco (`GameActivity`)
- **Gravità:** `Low` | **Ambito:** KAIRO OS | **Stato:** `confermato`
- **File e righe:** `GameActivity.kt:15`, `BaseGameScreen.kt:59-63,166-188`, `MobileGameScreen.kt:247`
- **Evidenza tecnica:** `showsScreenWhileLoading = true` sopprime `LoadingIndicator`, mentre `LoadingIndicatorOverGame` non viene mai invocato e `MobileGameScreen` non mostra spinner.
- **Causa e conseguenze:** Su ROM compresse grandi (PSP/PSX/NDS) lo schermo resta nero per secondi dando l'impressione di freeze.
- **Condizioni di riproduzione:** Avviare una ROM `.zip`/`.7z` grande.
- **Soluzione proposta:** Impostare `showsScreenWhileLoading = false` o renderizzare `LoadingIndicatorOverGame` quando `!isGameReady`.
- **Rischio di regressione:** Basso.
- **Test necessari:** Test UI Compose su `GameState.Loading`.

#### [AUD-L06] `VideoLayout` e `Video::getScreenDensity()` divisione per zero prima del primo layout/frame
- **Gravità:** `Low` | **Ambito:** Upstream LibretroDroid | **Stato:** `confermato`
- **File e righe:** `libretrodroid/src/main/cpp/videolayout.cpp:47`, `libretrodroid/src/main/cpp/video.cpp:259`
- **Evidenza tecnica:** `screenWidth/screenHeight == 0` nel costruttore produce `NaN`; `lastFrameSize == 0` prima del primo frame produce `Inf`.
- **Causa e conseguenze:** Uniformi `NaN`/`Inf` in caso di redraw anticipato.
- **Condizioni di riproduzione:** Disegno forzato prima del primo `onNewFrame` o `onSurfaceChanged`.
- **Soluzione proposta:** Aggiungere guard `if (screenWidth == 0 || screenHeight == 0) return;` e `if (tw <= 0 || th <= 0) return 1.0f;`.
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Test unitario C++ `VideoLayout` con dimensioni `(0, 0)`.

#### [AUD-L07] Spreco banda TBDR Mali su FBO multi-pass, bug minore `ImmersiveMode` e `CoreLibraryLocator` permessi `0444`
- **Gravità:** `Low` | **Ambito:** Upstream LibretroDroid / Arcadune | **Stato:** `confermato`
- **File e righe:** `video.cpp:196-204`, `immersivemode.cpp:89-91`, `CoreLibraryLocator.kt:160-166`, `CoreUpdaterImpl.kt:136`
- **Evidenza tecnica:** FBO intermedi `CUT2`/`CUT3` non chiamano `glClear`/`glInvalidateFramebuffer` (caricamento tile inutile su Mali TBDR); `immersivemode.cpp` interroga attributi sul programma `blurShaderProgram` invece di `displayShaderProgram`; `ensureReadOnlyForDynamicLoad` usa `setReadable(true, false)` (`0444`) invece di `0400`; `CoreUpdaterImpl` ha fallback `copyTo(..., overwrite=true)` che può causare `SIGBUS` su `.so` mappato.
- **Causa e conseguenze:** Consumo banda GPU extra su CUT2/CUT3; permessi inutilmente world-readable; rischio teorico `SIGBUS` su aggiornamento core in-place.
- **Condizioni di riproduzione:** Uso CUT2/CUT3 su Mali-G68; aggiornamento core fallito su `renameTo`.
- **Soluzione proposta:** `glInvalidateFramebuffer`/`glClear` prima del pass su FBO; correggere handle in `immersivemode.cpp`; usare `setReadable(true, true)` (`0400`); evitare `copyTo` overwrite in-place su `.so` (unlink prima di copy).
- **Rischio di regressione:** Basso.
- **Test necessari:** Test unitario permessi `CoreLibraryLocator` + test render `CUT2`/`CUT3`.

#### [AUD-L08] `RetroDeckBrowserScreen.normalizeUrl` rifiuta schemi maiuscoli (`HTTPS://`)
- **Gravità:** `Low` | **Ambito:** KAIRO OS | **Stato:** `confermato`
- **File e righe:** `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/browser/RetroDeckBrowserScreen.kt:324-343`
- **Evidenza tecnica:** `startsWith("https://", ignoreCase = true)` accetta `HTTPS://`, ma `uri.scheme == "https"` è case-sensitive e lo rigetta.
- **Causa e conseguenze:** Falso messaggio "Inserisci un indirizzo HTTP/HTTPS valido" su tastiere con auto-maiuscola.
- **Condizioni di riproduzione:** Digitare `HTTPS://retroachievements.org` nel Portale Web.
- **Soluzione proposta:** Confrontare `uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)` (o normalizzare lo schema in minuscolo).
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Unit test `normalizeUrl` con `HTTPS://` e `HTTP://`.

#### [AUD-L09] `MobileGameScreen` / `TVGameScreen` finestra 1-frame di `immersiveBackgroundVisible`
- **Gravità:** `Low` | **Ambito:** KAIRO OS | **Stato:** `confermato`
- **File e righe:** `MobileGameScreen.kt:234`, `TVGameScreen.kt:19-25`, `SettingsScreen.kt:440`
- **Evidenza tecnica:** `MobileGameScreen` non imposta `immersiveBackgroundVisible = false` nella `factory` di `AndroidView` (solo in `update`); `TVGameScreen` non lo disabilita mai.
- **Causa e conseguenze:** Se l'utente attiva `pref_key_blur_fill`, TV esegue 4 pass blur FBO dietro il gioco e mobile ha una finestra di 1 frame.
- **Condizioni di riproduzione:** Attivare `pref_key_blur_fill` e avviare un gioco.
- **Soluzione proposta:** Impostare `immersiveBackgroundVisible = false` in `factory` e valutare rimozione/gating coerente di `pref_key_blur_fill`.
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Verifica visiva/unitaria stato `enableImmersiveMode`.

#### [AUD-L10] `docs/KAIRO_UI_VALIDATION.md` obsoleto (portrait) e artefatti benchmark corrotti (`as_sharp_relaunch_65s`, `kairo_mk7_baseline_idle_30s`)
- **Gravità:** `Low` | **Ambito:** Documentazione / Benchmark | **Stato:** `confermato`
- **File e righe:** `docs/KAIRO_UI_VALIDATION.md:18`, `docs/benchmarks/sharp-bilinear-2026-12-29/raw/as_sharp_relaunch_65s_summary.json:202-203`, `docs/benchmarks/frame-pacing-2026-12-29/raw/kairo_mk7_baseline_idle_30s_summary.json`, `docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/azahar_standalone_LIVE_summary.json`
- **Evidenza tecnica:** `KAIRO_UI_VALIDATION.md` richiede ancora test portrait nonostante `MainActivity` sia bloccata a `sensorLandscape`; `as_sharp_relaunch_65s_summary.json` punta ai CSV di `mk7_sharp_65s`; `kairo_mk7_baseline_idle_30s` misura CPU `0.9%` (PID launcher sbagliato); `g3d_end_c > g3d_max_c` in 2 JSON LIVE.
- **Causa e conseguenze:** Confusione operativa e dati storici corrotti nei benchmark di riferimento.
- **Condizioni di riproduzione:** Ispezione diretta dei file citati.
- **Soluzione proposta:** Aggiornare `docs/KAIRO_UI_VALIDATION.md` a landscape-only + comandi test completi, e marcare/rimuovere i JSON benchmark corrotti.
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Nessuno.

---

### Informational & Sospetti Tecnici

#### [AUD-I01] Sospetto tecnico: crescita anomala `transferable` Azahar (`4.8–5.3 MB`) e mancato aggiornamento `precompiled` su MK7 relaunch
- **Gravità:** `Informational` (potenziale `Medium` se confermato) | **Ambito:** Azahar Core / Cache | **Stato:** `da verificare`
- **File e righe:** `docs/benchmarks/azahar-cache-fix-2026-12-29/AZAHAR_CACHE_FIX_REPORT.md:47`, `docs/benchmarks/oom-gamespace-adpf-2026-12-29/SESSION_REPORT.md:138-141`
- **Evidenza tecnica:** Su `mk7_fixed_toad_relaunch_65s`, `transferable` è cresciuta `+74%` (`480.748 B → 837.116 B`) mentre `precompiled` è rimasta identica al byte (`1.072.459 B`), e i micro-stutter sono aumentati (`low1 25.51 → 18.04`, `10` spike `>50 ms`). Successivamente le `transferable` hanno raggiunto `4.8 MB` (MK7) e `5.3 MB` (AS).
- **Causa e conseguenze (ipotesi):** Possibile append di entry duplicate, mancata deduplicazione o flush incompleto su terminazione via `am force-stop` durante i test.
- **Condizioni di riproduzione:** Ispezione binaria dei file `transferable/*.bin` su `SM-A336B` (conteggio entry totali vs hash univoci).
- **Soluzione proposta:** Scrivere un ispettore Python del formato binario `ShaderDiskCache` di Azahar `2127.1.1` ed eseguirlo sui file reali del dispositivo.
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Analisi binaria sui `.bin` del dispositivo + 3 run consecutive con log `ShaderDiskCache` attivi.

#### [AUD-I02] Sospetto tecnico: picco `t=100 s` in `stability_10m` (`55.69 ms` + `+27 MiB` PSS)
- **Gravità:** `Informational` | **Ambito:** Emulazione / Misurazione | **Stato:** `da verificare`
- **File e righe:** `docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/stability_10m.csv`, `stability_10m_summary.json`
- **Evidenza tecnica:** Il picco `dt_max = 55.69 ms` a `t=100 s` coincide sia con `sf_ring_overflows` sia con un salto istantaneo `+27.0 MiB` di PSS (`682.4 → 709.4 MiB`); mancano i timestamp per-frame e i logcat filtrati esterni (`ur_cum`/`sw_cum` contaminati da `adbd`).
- **Causa e conseguenze:** Non è dimostrabile dagli artefatti salvati se fosse solo overflow ADB o una reale allocazione/compilazione shader.
- **Condizioni di riproduzione:** Ripetizione test 10 minuti salvando CSV per-frame e logcat filtrato con PID/tag esatti.
- **Soluzione proposta:** Ripetere su APK `preview` con nuovo collector privo di self-match.
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Run 10 minuti con `ring_overflows == 0`.

#### [AUD-I03] Fattibilità reale Shader Forge vs Estrazione Statica ROM e prerequisito Vulkan in LibretroDroid
- **Gravità:** `Informational` | **Ambito:** Architettura Roadmap | **Stato:** `confermato`
- **File e righe:** `docs/KAIRO_CHECKPOINT_AND_ROADMAP.md:62-68`, `libretrodroid/src/main/cpp/environment.cpp:449-460,622-626`
- **Evidenza tecnica:** Zero codice Shader Forge/estrattore nel repository; `environment.cpp` rifiuta `RETRO_HW_CONTEXT_VULKAN` (supporta solo OpenGL ES 3).
- **Causa e conseguenze:** (1) L'estrazione statica da ROM non può coprire in modo affidabile i fragment shader PICA200 (sintetizzati da stato registri runtime ARM11); (2) il backend Vulkan Azahar richiede prima l'implementazione completa di un renderer/swapchain Vulkan in LibretroDroid; (3) la via concreta a breve termine è **Replay-driven Shader Forge** su Azahar `2127.1.1` OpenGL con parità rigorosa di opzioni core (`citra_shaders_accurate_mul`) e verifica compatibilità GL desktop vs GLES 3.2 Mali.
- **Condizioni di riproduzione:** Analisi architetturale del codice e del formato `ShaderDiskCache`.
- **Soluzione proposta:** Risolvere prima `[AUD-H08]` (opzioni core), `[AUD-I01]` (dedup binaria) e `[AUD-M07]` (UI precompilazione), poi validare 1:1 l'import di una piccola `transferable` generata su Windows verso Mali-G68.
- **Rischio di regressione:** Nessuno.
- **Test necessari:** Validazione 1:1 hash `transferable` Windows vs Android su una scena breve di MK7 e Alpha Sapphire.

#### [AUD-I04] Codice morto e dipendenza `haze` inutilizzata
- **Gravità:** `Informational` | **Ambito:** Manutenibilità (`lemuroid-app`) | **Stato:** `confermato`
- **File e righe:** `lemuroid-app/build.gradle.kts:201` (`dev.chrisbanes.haze:haze:1.6.10`), `LibraryScreen.kt`, `LibraryViewModel.kt`, `GameScreenLayout.kt`, `SkinEditor.kt`, `ArcaduneSkinView.kt`, `BaseGameActivity.kt:485-505`, `BaseGameScreen.kt:166-188`, `BaseGameScreenViewModel.kt:675-679,780`
- **Evidenza tecnica:** Componenti e dipendenze senza chiamanti attivi in produzione.
- **Causa e conseguenze:** Aumento dimensione APK/DEX, tempi build e confusione manutentiva.
- **Condizioni di riproduzione:** Grep dei simboli sull'intero repository.
- **Soluzione proposta:** Pianificare una PR dedicata di pulizia del codice morto dopo i fix P0/P1.
- **Rischio di regressione:** Basso se verificato con build di tutti i flavor (`freeDynamic`, `freeBundle`, `playDynamic`) e `ktlintCheck`.
- **Test necessari:** Compilazione completa di tutti i flavor e test unitari.

---

## 5. Roadmap degli Interventi (Priorità Stretta: Critical → High → Wave 2)

> **Piano operativo dettagliato:** la sequenza completa per eseguire **un singolo gruppo alla volta** (con grafo delle dipendenze, test di regressione JVM/C++/UI/dispositivo, criteri di accettazione e checkpoint Git separati) è definita in [REMEDIATION_PLAN.md](REMEDIATION_PLAN.md).

### Wave 1 — Priorità Assoluta: tutti i `Critical` (11/11) e `High` (21/21)

| Ordine | Gruppo | Severità coperte | ID Audit | Dipendenze | Impatto | Rischio | Checkpoint Git proposto (locale) |
|---|---|---|---|---|---|---|---|
| **1** | **G01 — Test Harness Nativo/JVM & Benchmark Affidabile** | `1 Critical`, `1 High` | `AUD-C11`, `AUD-H21` | Nessuna (baseline `188dde59`) | Altissimo (elimina falsi positivi e `+32.9%` FPS fittizi) | Basso | `checkpoint-fix-g01-test-bench-harness` |
| **2** | **G02 — Sicurezza FD, `fdsan`, VFS & Integrità SRAM JNI** | `3 Critical`, `1 High` | `AUD-C01`, `AUD-C02`, `AUD-C08`, `AUD-H18` | `G01` | Altissimo (elimina `SIGABRT` su Android 11+ e silent SRAM failure) | Medio | `checkpoint-fix-g02-fdsan-vfs-sram` |
| **3** | **G03 — Concorrenza Nativa, Oboe Audio UAF & Puntatori Core** | `2 Critical`, `2 High` | `AUD-C05`, `AUD-C07`, `AUD-H13`, `AUD-H19` | `G02` | Altissimo (elimina UAF audio, OOB `Input`, race UI↔GLThread) | Medio | `checkpoint-fix-g03-audio-concurrency-core` |
| **4** | **G04 — Frame Pacing (`FPSSync`), ADPF Corretto & `tryEmit` GL** | `2 Critical`, `1 High` | `AUD-C03`, `AUD-C04`, `AUD-H16` | `G01`, `G03` | Altissimo (elimina spirale 4× `retro_run` e ADPF che misura `sleep_until`) | Medio | `checkpoint-fix-g04-fpssync-adpf-events` |
| **5** | **G05 — EGL Context Loss, Leak GPU & Shader `CUT2`/`CUT3`** | `1 Critical`, `3 High` | `AUD-C06`, `AUD-H09`, `AUD-H10`, `AUD-H11` | `G03`, `G04` | Alto (elimina black screen EGL, `NaN` in `CUT3`, leak FBO/GL, crash ES 2.0) | Medio | `checkpoint-fix-g05-egl-gl-leaks-shaders` |
| **6** | **G06 — `OomAdjuster`/`GameService` & Opzioni Core Azahar** | `1 Critical`, `1 High` | `AUD-C10`, `AUD-H08` | `G01`, `G04` (+ A33 per verifica live) | Altissimo (stabilità 60 FPS MK7 e parità opzioni Azahar `2127.1.1`) | Medio-Alto (cache shader) | `checkpoint-fix-g06-oom-azahar-options` |
| **7** | **G07 — Lifecycle `GameActivity`, Salvataggi Sicuri & Android TV** | `1 Critical`, `3 High` | `AUD-C09`, `AUD-H12`, `AUD-H15`, `AUD-H17` | `G02`, `G03`, `G05` | Altissimo (sblocca `TVGameActivity`, `recreate()`, autosave GLThread, stop senza ANR) | Medio | `checkpoint-fix-g07-lifecycle-saves-tv` |
| **8** | **G08 — Integrità Core (`GameLoader`) & Disaccoppiamento `AppUpdater`** | `2 High` | `AUD-H14`, `AUD-H20` | `G01` (indipendente da `G02`–`G07`) | Alto (SHA-256 su tutti i core, stop fallback offline non verificato e conflitto Arcadune) | Medio (se cambio `applicationId`) | `checkpoint-fix-g08-core-integrity-updater` |
| **9** | **G09 — Editor Gameplay Touch/Mini-Screen, No-Blur & Skin Impostazioni** | `4 High` | `AUD-H01`, `AUD-H02`, `AUD-H03`, `AUD-H07` | `G07` | Alto (ripara editor touch/mini-screen, rimuove `FLAG_BLUR_BEHIND` e skin morte) | Basso-Medio | `checkpoint-fix-g09-gameplay-editors-noblur` |
| **10** | **G10 — Contratto UX Launcher KAIRO, Listener Background & Audio SFX** | `3 High` | `AUD-H04`, `AUD-H05`, `AUD-H06` | `G01` (indipendente da `G02`–`G09`) | Alto (rispetta "solo Gioca avvia", zero wakeup background in gioco, zero leak `AudioTrack`) | Basso | `checkpoint-fix-g10-launcher-ux-bg-sfx` |

### Wave 2 — Differiti a valle di Wave 1 (`Medium` 19/19, `Low` 10/10, `Informational` 4/4)

| Ordine | Gruppo | Severità coperte | ID Audit | Dipendenze | Impatto | Rischio | Checkpoint Git proposto (locale) |
|---|---|---|---|---|---|---|---|
| **11** | **G11 — Display Pacing Multi-Device, `CorePerfTracker` & Qualità Shader** | `6 Medium`, `3 Low` | `AUD-M01`..`AUD-M06`, `AUD-L06`, `AUD-L07`, `AUD-L09` | `G04`, `G05`, `G06` | Medio-Alto | Basso-Medio | `checkpoint-fix-g11-display-perf-shaders` |
| **12** | **G12 — Rifinitura Launcher, Controller, Salvataggi & Overlay Touch** | `8 Medium`, `6 Low` | `AUD-M08`..`AUD-M14`, `AUD-M18`, `AUD-L01`..`AUD-L05`, `AUD-L08` | `G07`, `G09`, `G10` | Medio-Alto | Basso | `checkpoint-fix-g12-launcher-touch-polish` |
| **13** | **G13 — Hardening JNI, Dipendenze CVE, Build/ProGuard & Igiene Repo** | `4 Medium`, `1 Low`, `1 Info` | `AUD-M15`, `AUD-M16`, `AUD-M17`, `AUD-M19`, `AUD-L10`, `AUD-I04` | `G01`, `G08`, `G12` | Medio-Alto | Medio (`-dontoptimize`) | `checkpoint-fix-g13-security-build-hygiene` |
| **14** | **G14 — Cache Azahar Avanzata, Ispezione Binaria & Shader Forge** | `1 Medium`, `3 Info` | `AUD-M07`, `AUD-I01`, `AUD-I02`, `AUD-I03` | `G01`, `G06`, `G11` (+ A33 online) | Medio-Alto | Alto (ricerca/Vulkan) | `checkpoint-fix-g14-shader-cache-forge` |

---

## 6. Perimetro Effettivamente Analizzato e Limiti della Verifica

### Parti effettivamente analizzate nel dettaglio
- **Cronologia Git & stato working tree:** `git status`, `git diff`, `git tag`, `git log`, diff completo `baseline-arcadune-1.2.0 (36bdd7bd)..188dde59`, ispezione dei commit `8dbf08ad`, `cb10b71e`, `2dc0114d`, `188dde59`, scansione blob più grandi e ricerca segreti/PII (redatti).
- **Motore nativo (`libretrodroid`):** `CMakeLists.txt`, `libretrodroid.{h,cpp}`, `libretrodroidjni.cpp`, `fpssync.{h,cpp}`, `perftracker.h`, `audio.{h,cpp}`, `resamplers/*`, `video.{h,cpp}`, `videolayout.{h,cpp}`, `shadermanager.{h,cpp}`, `immersivemode.{h,cpp}`, `renderers/es2/*`, `renderers/es3/*`, `vfs/*`, `vfs_implementation.c`, `core.cpp`, `environment.{h,cpp}`, `input.{h,cpp}`, `rumble.cpp`, `achievements.{h,cpp}`, `microphone/*`, `utils/*`, `GLRetroView.kt`, `LibretroDroid.java`, `ShaderConfig.kt`, `GLRetroShader.kt`, `AchievementsBridge.kt`.
- **App, Launcher, Gameplay & Core management (`lemuroid-app`, `retrograde-app-shared`, `lemuroid-app-ext-free`):** `AndroidManifest.xml` (tutti i moduli), `build.gradle.kts`, `deps.kt`, `proguard-rules.pro`, `network_security_config.xml`, `MainActivity.kt`, `RetroDeckShell.kt`, `RetroDeckHomeScreen.kt`, `RetroDeckHomeViewModel.kt`, `KairoGamePanel.kt`, `KairoAtmosphere.kt`, `KairoCarousel.kt`, `KairoSelection.kt`, `RetroDeckSystemStatus.kt`, `RetroDeckSoundEffects.kt`, `RetroDeckSettingsScreen.kt`, `RetroDeckTrophiesScreen.kt`, `RetroDeckImportScreen.kt`, `RetroDeckBrowserScreen.kt`, `KairoAppsPage.kt`, `KairoControllerPage.kt`, `KairoGalleryPage.kt`, `MainGameContextActions.kt`, `GameActivity.kt`, `MobileGameScreen.kt`, `GameService.kt`, `BaseGameActivity.kt`, `BaseGameScreen.kt`, `BaseGameScreenViewModel.kt`, `TVGameActivity.kt`, `TVGameScreen.kt`, `GameMenuActivity.kt`, `GameMenuCoreOptionsScreen.kt`, `ExternalGameLauncherActivity.kt`, `ExternalRomMatcher.kt`, `GameDisplayModeController.kt`, `RetroDeckPerfOverlay.kt`, `RetroDeckGameplayController.kt`, `RetroDeckGameplayConfig.kt`, `RetroDeckQuickMenu.kt`, `RetroDeckDualScreenEngine.kt`, `RetroDeckVirtualStylus.kt`, `RetroDeckTouchLayoutEngine.kt`, `RetroDeckTouchOverlay.kt`, `RetroDeckTouchEditor.kt`, `RetroDeckMiniScreenEditor.kt`, `GameViewModelRetroGameView.kt`, `GameViewModelSaves.kt`, `GameViewModelInput.kt`, `GameViewModelTouchControls.kt`, `GameInteractor.kt`, `AppUpdater.kt`, `UpdateInstallReceiver.kt`, `CoreUpdaterImpl.kt`, `CoreFingerprints.kt`, `CoreLibraryLocator.kt`, `DownloadVerifier.kt`, `GameLoader.kt`, `GameSystem.kt`, `SavesManager.kt`, `StatesManager.kt`, `SavesArchive.kt`, `PPSSPPAssetsManager.kt`, `RetroAchievementsTokenStore.kt`, `RetroAchievementsAuthClient.kt`, `CheatsDownloader.kt`.
- **Test, Benchmark & Untracked:** tutti i 23+ file test principali di `:lemuroid-app`, `:retrograde-app-shared`, `:baselineprofile`, report XML test presenti su disco, tutti i 5 report benchmark + 37 JSON + 29 CSV frame + snapshot SurfaceFlinger sotto `docs/benchmarks/*`, `docs/AUDIT_2026-11-21.md`, `docs/KAIRO_CHECKPOINT_AND_ROADMAP.md`, `docs/KAIRO_UI_VALIDATION.md`, `scripts/smoke-test.ps1`, `.github/workflows/checks.yml`, cartella non tracciata `optimizer/` (RAOP).

### Parti NON verificate (limiti espliciti)
1. **Esecuzione su dispositivo fisico `SM-A336B`:** audit puramente statico; dispositivo offline (in attesa di installazione LineageOS). Non è stato quindi possibile verificare live: (a) se `PerformanceHintManager.createHintSession()` restituisca non-null su `infinity_a33x`/`Floppy-V`, (b) la traccia `system_server` `OomAdjuster` durante cold launch con/senza `GameService` FGS, (c) il comportamento di `GameDisplayModeController` su altri dispositivi Android, (d) il comportamento reale dei controller fisici HID e del limite HAL `AudioTrack`.
2. **Binari esterni non presenti nel repository:** il submodule `lemuroid-cores` è vuoto, il binario `libazahar_libretro_android.so` `2127.1.1` e le cache `transferable`/`precompiled` `.bin` sul telefono non sono nel repo (quindi le opzioni core complete di Azahar e la deduplicazione interna dei `.bin` restano `da verificare` sul dispositivo).
3. **Esecuzione Gradle / pytest:** non sono stati eseguiti build o test (`retrodeck-gradle` / `pytest`) per mantenere la sessione strettamente non intrusiva; lo stato dei test `:lemuroid-app` e `:retrograde-app-shared` è stato letto dai report XML generati dall'ultima esecuzione su disco, mentre `:retrograde-util`, `:lemuroid-touchinput` e `optimizer/tests` non avevano report XML recenti (`da verificare`).
4. **Sorgenti secondari non ispezionati riga per riga:** `lemuroid-app-ext-play/` (Google Drive / Play dynamic delivery), `LocalStorageProvider.kt`, sotto-schermate legacy Settings (`BiosScreen`, `CoverManagerScreen`, `SaveSyncSettingsScreen`, `InputDevicesSettingsScreen`), implementazione interna di `oboe/src/` e `rcheevos/src/*.c`, e lo script collector esterno (`collect_bench.py`) non committato nel repository.
