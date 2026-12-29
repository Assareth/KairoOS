# KAIRO OS — Piano di Correzione Incrementale (Audit Remediation Plan)

**Basato integralmente su:** [FULL_REPOSITORY_AUDIT.md](FULL_REPOSITORY_AUDIT.md)  
**Baseline Git di partenza:** `188dde59` (`tag: checkpoint-kairo-pacing-adpf-stable`)  
**Stato attuale:** **Wave 1 completata (automatico, locale, nessun push)** — `G01`–`G10` + hardening post-review. Tutte le verifiche su `SM-A336B` restano `pending-device`. **Wave 2 non iniziata.**

### Registro Avanzamento Wave 1

| Gruppo | Stato | Commit / Tag locale | Evidenze automatiche | Validazione dispositivo / gameplay reale |
|---|---|---|---|---|
| **G01** | `Completato (automatico)` | `checkpoint-fix-g01-test-bench-harness` | JVM `276/276` (`lemuroid-app`: 81, `retrograde-app-shared`: 101, `retrograde-util`: 7, `lemuroid-touchinput`: 87); Python `3/3` (`test_kairo_bench.py`); `bash -n kairo-smoke-test.sh`; C++ test suite compilata+linkata NDK `arm64-v8a` e `armeabi-v7a` (no `libstdc++-dev` su host) | `pending-device` (`SM-A336B` offline) |
| **G02** | `Completato (automatico)` | `checkpoint-fix-g02-fdsan-vfs-sram` | NDK C++ `arm64-v8a` + `armeabi-v7a` compile+link OK (`utils.cpp`, `vfs.cpp`, `test_core_logic.cpp`); `retrodeck-gradle :libretrodroid:assembleDebug :lemuroid-app:testFreeDynamicDebugUnitTest` = `BUILD SUCCESSFUL` (`81/81` test) | `pending-device` (verifica `fdsan` API 35 su `SM-A336B`) |
| **G03** | `Completato (automatico)` | `checkpoint-fix-g03-audio-concurrency-core` | NDK C++ `arm64-v8a` + `armeabi-v7a` compile+link & syntax OK (`audio`, `input`, `environment`, `libretrodroid`, `imagerendereres2/3`, `test_core_logic.cpp`); `retrodeck-gradle :libretrodroid:assembleDebug :libretrodroid:testDebugUnitTest` = `BUILD SUCCESSFUL` | `pending-device` (BT/cuffie + stilo DS + multi-disco) |
| **G04** | `Completato (automatico)` | `checkpoint-fix-g04-fpssync-adpf-events` | NDK C++ `arm64-v8a` + `armeabi-v7a` compile+link OK (`fpssync` + 3 test deterministici overload); `retrodeck-gradle :libretrodroid:assembleDebug :libretrodroid:testDebugUnitTest :lemuroid-app:testFreeDynamicDebugUnitTest` = `BUILD SUCCESSFUL` (incl. `GLRetroViewAdpfAndEventsTest`) | `pending-device` (ADPF `workNs`, `createHintSession` log, 3DS/PSX `1% low`) |
| **G05** | `Completato (automatico)` | `checkpoint-fix-g05-egl-gl-leaks-shaders` | `retrodeck-gradle :libretrodroid:assembleDebug` (`arm64-v8a` + `armeabi-v7a`, 48s) e `:libretrodroid:testDebugUnitTest` (11s) = `BUILD SUCCESSFUL`; `glslangValidator` non installato su host | `pending-device` (context loss EGL su `SM-A336B`, 30 cambi filtro `Sharp/CUT2/CUT3`, verifica visiva `NaN`) |
| **G06** | `Completato (automatico)` | `checkpoint-fix-g06-oom-azahar-options` | `retrodeck-gradle :retrograde-app-shared:testDebugUnitTest :lemuroid-app:testFreeDynamicDebugUnitTest` = `BUILD SUCCESSFUL` (`101/101` + `89/89`, 0 fail/err/skip); `citra_shaders_accurate_mul=enabled` + `citra_use_disk_shader_cache=enabled` configurabili per-gioco; `GameService.startService()` differito a `onWindowFocusChanged(true)`/`onStop()` senza forzare `sensorLandscape` | `pending-device` (10 cold launch MK7 `/top-app` su `SM-A336B` + verifica `printRetroVariables` Azahar `2127.1.1`) |
| **G07** | `Completato (automatico)` | `checkpoint-fix-g07-lifecycle-saves-tv` | `retrodeck-gradle :libretrodroid:assembleDebug :libretrodroid:testDebugUnitTest :lemuroid-app:testFreeDynamicDebugUnitTest :retrograde-app-shared:testDebugUnitTest` = `BUILD SUCCESSFUL` (3m 49s; `1/1` + `89/89` + `101/101`, incl. `GameLifecycleContractsTest` `4/4`) | `pending-device` (TV Menu/Back Leanback, AutoSave background core HW 3D, uscita su stallo `>750 ms` senza ANR) |
| **G08** | `Completato (automatico)` | `checkpoint-fix-g08-core-integrity-updater` | `retrodeck-gradle :retrograde-app-shared:testDebugUnitTest :lemuroid-app-ext-free:compileDebugKotlin :lemuroid-app:testFreeDynamicDebugUnitTest` = `BUILD SUCCESSFUL` (`103/103` incl. `DownloadVerifierCacheTest` `2/2`, `90/90` incl. `AppUpdaterReleasePickTest` `4/4`, 0 fail/err/skip); piano migrazione `applicationId` in `MIGRATION_PLAN_APPLICATION_ID.md` | `pending-device` (verifica rifiuto offline core corrotto su `SM-A336B`) |
| **G09** | `Completato (automatico)` | `checkpoint-fix-g09-gameplay-editors-noblur` | `retrodeck-gradle` 5 moduli = `BUILD SUCCESSFUL` (`290/290` JVM: `lemuroid-app` 92 incl. `G09EditorsAndNoBlurTest` `2/2`, `retrograde-app-shared` 103, `libretrodroid` 1, `retrograde-util` 7, `lemuroid-touchinput` 87) | `pending-device` (drag touch/mini-screen e verifica visiva no-blur su `SM-A336B`) |
| **G10** | `Completato (automatico)` | `checkpoint-fix-g10-launcher-ux-bg-sfx` | Verificato insieme a G07 in `retrodeck-gradle :lemuroid-app:testFreeDynamicDebugUnitTest` (`89/89`, incl. `RetroDeckSoundEffectsAndUxTest` `4/4`, 0 fail/err/skip); commit e tag separati | `pending-device` (D-pad/A/B/tap Home → scheda → Gioca; wakeup background con `:game` attivo; `dumpsys media.audio_flinger`) |
| **Hardening Review W1** | `Completato (automatico)` | `checkpoint-fix-wave1-review-races` | Revisione indipendente `188dde59..b12c0ae8`: risolti UAF/data race `Audio` (`streamLifecycleMutex_` + `rebuildCv_`), `onTouchEvent`/`updateVariables` via `queueEvent`, `@Volatile` + `isDestroyed` + CAS `virtualFilesTransferred` + dedup `SurfaceCreated` + log `unserializeSRAM`, race `init`/`release` `SoundPool`, `dirtyVariables` atomico, lock `coreLock` in `getTargetFrameDurationNanos`, invalidazione cache su `deleteDownloadedCore`. `retrodeck-gradle` NDK (`arm64-v8a`+`armeabi-v7a`) + JVM (`290/290`: `1+103+92+7+87`) = `BUILD SUCCESSFUL`; Python `3/3`; GLSL static check `17/17` OK | `pending-device` (`requestBackgroundSave` su `onStop` con `GLThread` in pausa, `Activity.recreate()` su ROM OEM, `Audio` BT reconnect, `glslangValidator`/C++ runtime su device/host con `libstdc++-dev`) |

---

## 1. Principi Operativi & Regole di Esecuzione (Un Gruppo alla Volta)

1. **Un solo gruppo per sessione di lavoro:** ogni gruppo (`G01`–`G14`) ha perimetro file isolato, dipendenze esplicite, test di regressione dedicati e **checkpoint Git locale separato** (commit + tag annotato locale solo previa autorizzazione esplicita dell'utente; **nessun push** automatico).
2. **Priorità rigorosa:** completare integralmente **Wave 1 (`G01`–`G10`: tutti gli `11 Critical` e i `21 High`)** prima di aprire **Wave 2 (`G11`–`G14`: `19 Medium`, `10 Low`, `4 Informational`)**.
3. **Compilazione isolata obbligatoria (`AGENTS.md`):** eseguire sempre `retrodeck-gradle <task>` (mai `./gradlew` diretto) e non modificare `gradle.properties` / `gradlew` nei commit applicativi (`git add <file-espliciti>`, mai `git add -A`).
4. **Protocollo validazione (`docs/KAIRO_UI_VALIDATION.md`):** distinguere sempre in ogni chiusura di gruppo:
   - **Test JVM / C++ host** (eseguiti sul homeserver),
   - **Test UI / input simulato** (Robolectric / Compose `createComposeRule`),
   - **Verifica su `SM-A336B` (`retrodeck-adb` + `retrodeck-device-lock`)** e **pad fisico** (quando il dispositivo sarà online con LineageOS — gli step hardware non ancora eseguibili vengono marcati esplicitamente `pending-device` senza bloccare i gruppi puramente JVM/C++).
5. **Regola anti-regressione:** ogni gruppo parte scrivendo o attivando almeno un test di riproduzione che **fallisce prima della fix** e **passa dopo la fix**, seguito dalla riesecuzione della suite di regressione dei gruppi precedenti.

---

## 2. Grafo delle Dipendenze tra Gruppi

```mermaid
flowchart TD
    BASE["Baseline 188dde59<br/>(checkpoint-kairo-pacing-adpf-stable)"]

    G01["G01: Test Harness & Benchmark<br/>AUD-C11, AUD-H21"]
    G02["G02: fdsan, VFS & SRAM JNI<br/>AUD-C01, C02, C08, H18"]
    G03["G03: Oboe Audio & Threading C++<br/>AUD-C05, C07, H13, H19"]
    G04["G04: FPSSync, ADPF & tryEmit GL<br/>AUD-C03, C04, H16"]
    G05["G05: EGL Loss, GL Leaks & CUT2/3<br/>AUD-C06, H09, H10, H11"]
    G06["G06: OomAdjuster & Azahar Options<br/>AUD-C10, H08"]
    G07["G07: Lifecycle, Saves & Android TV<br/>AUD-C09, H12, H15, H17"]
    G08["G08: Core SHA-256 & AppUpdater<br/>AUD-H14, H20"]
    G09["G09: Editors, No-Blur & Skin UI<br/>AUD-H01, H02, H03, H07"]
    G10["G10: Launcher UX, BG & SFX<br/>AUD-H04, H05, H06"]

    G11["G11 (Wave 2): Display, PerfTracker, Shaders"]
    G12["G12 (Wave 2): Launcher/Touch Polish"]
    G13["G13 (Wave 2): JNI/CVE/Build/Repo Hygiene"]
    G14["G14 (Wave 2): Cache Azahar & Shader Forge"]

    BASE --> G01
    G01 --> G02
    G02 --> G03
    G03 --> G04
    G01 --> G04
    G03 --> G05
    G04 --> G05
    G01 --> G06
    G04 --> G06
    G02 --> G07
    G03 --> G07
    G05 --> G07
    G01 --> G08
    G07 --> G09
    G01 --> G10

    G04 --> G11
    G05 --> G11
    G06 --> G11
    G07 --> G12
    G09 --> G12
    G10 --> G12
    G01 --> G13
    G08 --> G13
    G12 --> G13
    G06 --> G14
    G11 --> G14
```

### Percorsi indipendenti (flessibilità per l'ordine giornaliero)
- **Catena critica nativa (`libretrodroid`):** `G01 → G02 → G03 → G04 → G05 → G07 → G09` (ordine vincolato per evitare conflitti sugli stessi file C++ e su `GLRetroView.kt`).
- **Rami paralleli/riordinabili dopo `G01`:** `G08` (sicurezza core/updater) e `G10` (launcher UX/background/SFX) non toccano `libretrodroid` né `GameActivity` e possono essere eseguiti in qualsiasi momento dopo `G01`.
- **Dipendenza hardware `SM-A336B`:** `G06` (verifica live `OomAdjuster`) e la parte on-device di `G01`/`G04`/`G05` richiedono il telefono disponibile; la parte codice + test JVM/C++ di tutti i gruppi `G01`–`G10` è completamente realizzabile già sull'homeserver.

---

## 3. Decisioni da Confermare Prima di Gruppi Specifici

Prima di avviare i rispettivi gruppi (non serve decidere oggi), chiarire questi 4 punti:
1. **Prima di `G06` (`AUD-H08`):** scegliere se `citra_shaders_accurate_mul` per Azahar deve restare `enabled` (massima fedeltà + continuità delle cache shader esistenti) oppure passare a `disabled` (più leggero su Mali-G68, ma richiede rigenerazione una tantum delle cache `transferable`/`precompiled`).
2. **Prima di `G08` (`AUD-H20`):** confermare se cambiare `applicationId` da `io.github.shahrukhmaniyar.arcadune` a un ID KAIRO dedicato (permette installazione affiancata ad Arcadune, ma crea una nuova directory dati Android — richiede backup/migrazione salvataggi prima dell'installazione) e se disabilitare `AppUpdater` finché non esiste un repository GitHub release KAIRO.
3. **Prima di `G09` (`AUD-H07`):** confermare se le vecchie skin Arcadune (`SkinGalleryScreen` / `ArcaduneSkinView`) vanno definitivamente sostituite nelle Impostazioni dai preset/editor `RetroDeckGameplayPrefsStore`, oppure mantenute come modalità opzionale.
4. **Prima di `G13` (`AUD-M19`):** confermare dove spostare la cartella non tracciata `optimizer/` (repository dedicato esterno) e se mantenere solo i report `.md` sintetici dei benchmark in Git rimuovendo i dump grezzi CSV/JSON.

---

## 4. Wave 1 — Schede Operative Dettagliate (`Critical` & `High`)

### G01 — Fondamenta Test Nativo/JVM & Benchmark Harness Affidabile
- **Problemi coperti:** `AUD-C11` (Critical), `AUD-H21` (High)
- **Dipendenze:** Nessuna (parte da `188dde59`). **Sblocca:** `G02`, `G03`, `G04`, `G06`, `G08`, `G10`.
- **Perimetro file:**
  - Nuovo target CMake host-test per `libretrodroid` (es. `libretrodroid/src/test/cpp/` separato dal build Android `.so`, compilabile con `g++`/`clang++` o CTest host) per testare pura logica C++ (`FPSSync`, `CorePerfTracker`, `VideoLayout`, `VFS`, `Utils`, `Environment`).
  - `lemuroid-app/src/test/.../RetroDeckGameplayEngineTest.kt` (rimozione `Thread.sleep` → `StandardTestDispatcher`, rimozione micro-benchmark x86 + output `build/retrodeck-benchmarks.txt`).
  - `lemuroid-app/src/test/.../RetroDeckScreenshotRenderTest.kt` (estensione copertura `N3DS` e chiarezza del nome/contratto).
  - `retrograde-app-shared/src/test/.../GameSystemsAndScannerTest.kt` (rimozione path Windows `C:/Users/shahr/...` → fixture sintetica in `src/test/resources`).
  - `lemuroid-app/build.gradle.kts` (`preview` con `versionNameSuffix = "-PREVIEW"` per distinguerlo univocamente da `debug` nei benchmark).
  - Nuovo script benchmark riproducibile + smoke test Linux basato su `retrodeck-adb` (es. `scripts/kairo-smoke-test.sh` e `scripts/kairo-bench.py` con dual capture `CorePerfTracker` + SurfaceFlinger, check `FLAG_DEBUGGABLE=false`, zero troncamento freeze `>10 s`, gate `ring_overflows == 0`).
- **Test di regressione obbligatori:**
  - **Host C++:** esecuzione suite host-test iniziale (almeno 1 smoke test verde su `VideoLayout` e `CorePerfTracker`).
  - **JVM (`retrodeck-gradle`):** `:lemuroid-app:testFreeDynamicDebugUnitTest :retrograde-app-shared:testDebugUnitTest :retrograde-util:testDebugUnitTest :lemuroid-touchinput:testDebugUnitTest` (tutti i 4 moduli verdi, zero `Thread.sleep` flaky).
  - **Python unit test sul collector:** test sintetico con freeze da `11.04 s` e `ring_overflows = 1` che dimostra FPS calcolato su `(t_last - t_first)` e segnalazione overflow.
- **Criteri di accettazione (DoD):** nessun test silenziosamente skippato per path locali; nessun benchmark JVM x86 spacciato per budget A33; `preview` distinguibile da `debug`; suite C++ host operativa per `G02`–`G05`.
- **Rischio di regressione:** Basso (nessuna logica runtime app alterata).
- **Checkpoint Git proposto (locale):**
  - Commit: `test(harness): add native host C++ test target, fix flaky/false-positive JVM tests, and add reproducible preview benchmark harness`
  - Tag locale: `checkpoint-fix-g01-test-bench-harness`

---

### G02 — Sicurezza File Descriptor, `fdsan`, VFS & Integrità SRAM JNI
- **Problemi coperti:** `AUD-C01` (Critical), `AUD-C02` (Critical), `AUD-C08` (Critical), `AUD-H18` (High)
- **Dipendenze:** `G01`. **Sblocca:** `G03`, `G07`.
- **Perimetro file:**
  - `libretrodroid/src/main/cpp/utils/utils.cpp` (`readFileAsBytes(int)`: `fstat64` + `pread64` + `close`, rimozione `fdopen`+`close` e `ftell` 32-bit).
  - `libretrodroid/src/main/cpp/vfs/vfs.cpp` (`virtualOpen`: `calloc`, check `dup`/`fdopen`, mai impostare insieme `fp` e `fd` sullo stesso descrittore, gestione offset indipendenti per handle con `pread64`).
  - `libretrodroid/src/main/cpp/libretrodroidjni.cpp` & `libretrodroid.cpp` (`LibretroDroid_unserializeSRAM` cattura e restituisce il `jboolean` reale; rimozione `JNIEXPORT`/`JNICALL` dal metodo C++).
  - `libretrodroid/src/main/java/com/swordfish/libretrodroid/GLRetroView.kt` (ownership RAII/chiusura sicura di `ParcelFileDescriptor` in `loadGameFromVirtualFiles()` e `destroySynchronously()`).
- **Test di regressione obbligatori:**
  - **Host C++:** (a) `readFileAsBytes(int)` legge file temporaneo chiudendo fd 1 sola volta (zero double-close, verifica su fd valido e invalido `-1`); (b) `VFS::virtualOpen` + `close` in modalità buffered e `RFILE_HINT_UNBUFFERED` senza double-close, + 2 handle concorrenti con seek indipendenti sullo stesso `VFSFile`; (c) `unserializeSRAM` ritorna `false` su size mismatch e `true` su match.
  - **JVM (`retrodeck-gradle`):** test unitario su chiusura `ParcelFileDescriptor` su errore `create()`/`detachFd()`, più `:lemuroid-app:assembleFreeDynamicDebug` (verifica compilazione NDK `arm64-v8a` e `armeabi-v7a`) e suite JVM completa.
  - **Dispositivo (`pending-device` su `SM-A336B` API 35):** lancio SAF `directLoad=true` su 1 core singolo-file (`need_fullpath=false`, es. GBA/SNES) + 1 core VFS multi-file (es. PSX/3DS) verificando zero `fdsan` in `logcat -b crash`.
- **Criteri di accettazione (DoD):** zero pattern `fdopen`+`close` o `fp`+`fd` simultanei; `unserializeSRAM` propaga `false`; compilazione NDK pulita su entrambe le ABI.
- **Rischio di regressione:** Medio (tocca tutti i core SAF/VFS — verificare accuratamente `read`/`seek`/`tell`/`size`/`close`).
- **Checkpoint Git proposto (locale):**
  - Commit: `fix(native): eliminate fdsan double-close in Utils/VFS, propagate unserializeSRAM failure, and close leaked PFDs`
  - Tag locale: `checkpoint-fix-g02-fdsan-vfs-sram`

---

### G03 — Stabilità Threading Nativo, Oboe Audio UAF & Puntatori Core
- **Problemi coperti:** `AUD-C05` (Critical), `AUD-C07` (Critical), `AUD-H13` (High), `AUD-H19` (High)
- **Dipendenze:** `G02`. **Sblocca:** `G04`, `G05`, `G07`.
- **Perimetro file:**
  - `libretrodroid/src/main/cpp/audio.h`, `audio.cpp` (ordine membri con `stream` ultimo + `~Audio()` esplicito `stop()`/`close()`; sincronizzazione `initializeStream()`/`onErrorAfterClose()` con `write()` senza bloccare `onAudioReady()`; guard `if (!fifoBuffer || !data || frames == 0) return;`).
  - `libretrodroid/src/main/cpp/input.h`, `input.cpp` (`std::atomic<uint64_t>` bitmask al posto di `std::unordered_set<int>`, bounds-check `port < 4`).
  - `libretrodroid/src/main/cpp/libretrodroid.cpp`, `environment.h`, `environment.cpp` (copia per valore di `retro_disk_control_callback`; mutex su `Environment::variables`; `coreLock` + null-check `fpsSync`/`audio` in `pause()`/`resume()`; instradamento thread-safe per `setShaderConfig`, `setViewportAlignment`, `onTouchEvent`).
  - `libretrodroid/src/main/java/com/swordfish/libretrodroid/GLRetroView.kt` (`shader` e `viewportAlignment` via `queueEvent`).
  - `libretrodroid/src/main/cpp/renderers/es2/imagerendereres2.cpp`, `renderers/es3/imagerendereres3.cpp` (conversione su scratch buffer membro senza mutare `const void* data`; fix bound `i + 3 < size`).
- **Test di regressione obbligatori:**
  - **Host C++ (con `-fsanitize=address,undefined` / `-fsanitize=thread` se disponibile su host):** (a) `Input::onKeyEvent`/`onMotionEvent` con `port = 0, 3, 4, 99` + stress concorrente lettura/scrittura; (b) `retro_disk_control_callback` da struct locale uscita dallo scope; (c) conversione `0RGB1555`/`XRGB8888` verificando invarianza bit-a-bit del buffer sorgente e ultimo pixel con `size = 0, 3, 4, 16`; (d) `Audio::write` con `fifoBuffer == nullptr`.
  - **JVM + NDK build (`retrodeck-gradle`):** `:lemuroid-app:assembleFreeDynamicDebug` + suite JVM completa.
  - **Dispositivo (`pending-device`):** toggle Bluetooth/cuffie durante gioco attivo + cambio filtro live + tocco stilo DS durante pausa/uscita senza crash in `logcat -b crash`.
- **Criteri di accettazione (DoD):** zero accessi OOB su `pads`, zero mutazioni di `const void* data`, zero UAF su distruzione/riconnessione audio, `setShaderConfig` e `Environment::variables` thread-safe.
- **Rischio di regressione:** Medio (verificare assenza di deadlock UI↔GLThread su `onTouchEvent` e `pause`/`resume`).
- **Checkpoint Git proposto (locale):**
  - Commit: `fix(native): resolve Oboe Audio UAF, UI-to-GL data races, Input OOB, disk callback dangling pointer, and framebuffer const mutation`
  - Tag locale: `checkpoint-fix-g03-audio-concurrency-core`

---

### G04 — Frame Pacing Reale (`FPSSync`), ADPF Corretto & Eventi GL `tryEmit`
- **Problemi coperti:** `AUD-C03` (Critical), `AUD-C04` (Critical), `AUD-H16` (High)
- **Dipendenze:** `G01`, `G03`. **Sblocca:** `G05`, `G06`, `G11`.
- **Perimetro file:**
  - `libretrodroid/src/main/cpp/fpssync.h`, `fpssync.cpp`, `libretrodroid.cpp` (eliminazione spirale `MAX_CATCH_UP_FRAMES = 4` sotto sovraccarico sostenuto: catch-up consentito max 2 frame solo su core leggeri non saturi, altrimenti `frames = 1` + riallineamento `lastFrame = now`; `LibretroDroid.step()` restituisce `workNanos` puro `workEnd - workStart` escluso `fpsSync->wait()`).
  - `libretrodroid/src/main/java/com/swordfish/libretrodroid/LibretroDroid.java`, `GLRetroView.kt` (ADPF riceve `workNanos` puro, target dinamico da `contentFps` tramite `updateTargetWorkDuration`, gestione sessione confinata su GLThread / protetta da lock, pausa su `emulationHeld`, log esito `createHintSession`; separazione `surfaceCreated`/`firstFrameRendered` `StateFlow<Boolean>` da `frameTicks` `SharedFlow(replay=0, DROP_OLDEST)`).
  - `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/game/viewmodel/GameViewModelSaves.kt` (aggiornamento `takeScreenshotPreview` per attendere effettivamente il *prossimo* frame nuovo).
- **Test di regressione obbligatori:**
  - **Host C++:** simulazione deterministica `FPSSync` (VSync 60 Hz e CLOCK 90 Hz) con `T_run = 18/22/35 ms` → asserire `frames == 1` (nessuna spirale 2→3→4); simulazione singolo stallo `40 ms` su core `4 ms` → recupero pulito; verifica che `step()` ritorni `workNanos` escluso lo sleep.
  - **JVM (`retrodeck-gradle`):** unit test su `GLRetroView`/event flow verificando che `SurfaceCreated` non venga perso dopo 10 `FrameRendered` e che `waitNextFrame()` non risolva su frame stantio; unit test calcolo target ADPF per 50 Hz PAL (`20_000_000 ns`), 59.73 Hz GBA, 60 Hz.
  - **Dispositivo (`pending-device`, APK `preview`):** verifica log ADPF `createHintSession` + `workNs` (`< 5 ms` su GBA/SNES in 90 Hz CLOCK mode) + test A/B su scena pesante 3DS/PSX confrontando `1% low` e `dt_max`.
- **Criteri di accettazione (DoD):** nessuna spirale di catch-up in sovraccarico; ADPF riporta solo lavoro attivo e adatta il target FPS; `SurfaceCreated` mai droppato; preview screenshot cattura frame post-menu.
- **Rischio di regressione:** Medio (verificare che su core 2D/60 Hz non aumentino audio underrun su micro-jitter).
- **Checkpoint Git proposto (locale):**
  - Commit: `fix(pacing): stop FPSSync catch-up overload spiral, report sleep-free dynamic ADPF work duration, and separate GL SurfaceCreated/FrameTicks flows`
  - Tag locale: `checkpoint-fix-g04-fpssync-adpf-events`

---

### G05 — Perdita Contesto EGL, Leak OpenGL ES & Shader `CUT2`/`CUT3`
- **Problemi coperti:** `AUD-C06` (Critical), `AUD-H09` (High), `AUD-H10` (High), `AUD-H11` (High)
- **Dipendenze:** `G03`, `G04`. **Sblocca:** `G07`, `G11`.
- **Perimetro file:**
  - `libretrodroid/src/main/java/com/swordfish/libretrodroid/GLRetroView.kt` (`onSurfaceCreated`: se `isGameLoaded == true`, invocare comunque `LibretroDroid.onSurfaceCreated()` segnalando perdita/ricreazione contesto).
  - `libretrodroid/src/main/cpp/video.h`, `video.cpp`, `renderers/es3/framebufferrenderer.cpp`, `es3utils.h`, `immersivemode.cpp` (`std::unique_ptr<Renderer>`, distruttori RAII condizionati a contesto EGL coerente, `glDeleteShader` post-link, `glDeleteProgram` su vecchia `shadersChain`, pulizia vecchi `framebuffers` in `FramebufferRenderer::initializeBuffers()`, pulizia `ImmersiveMode`; guard `if (openglESVersion >= 3)` in `resetStateLeftByCore()`).
  - `libretrodroid/src/main/cpp/shadermanager.cpp` (inizializzazione `edgesWeights[0..3] = vec4(0.0)` in `cut3UpscalePass1Fragment`; guard `max(coordsSum, EPSILON)` in `CUT2`/`CUT3`).
- **Test di regressione obbligatori:**
  - **Host C++ / GLSL:** validazione sintattica/semantica di tutti gli shader estratti da `shadermanager.cpp` (via `glslangValidator` se installato, o unit test C++ su `ShaderManager::getShader` verificando assenza di pattern non inizializzati/div-by-zero); verifica guard `openglESVersion == 2`.
  - **JVM + NDK build (`retrodeck-gradle`):** build `arm64-v8a` + `armeabi-v7a` + suite JVM.
  - **Dispositivo (`pending-device`):** (a) test con `preserveEGLContextOnPause = false` (o switch app pesante) su SNES + Azahar/PPSSPP verificando ripristino video senza schermo nero; (b) 30 cambi filtro `Sharp ↔ CUT2 ↔ CUT3` monitorando GL/PSS stabile; (c) verifica visiva `CUT3` su schermate uniformi (zero artefatti `NaN`).
- **Criteri di accettazione (DoD):** ripresa pulita dopo perdita contesto EGL; zero leak GL/FBO su cambio shader/risoluzione; `CUT2`/`CUT3` privi di UB; sicuro su ES 2.0.
- **Rischio di regressione:** Medio (prestare massima attenzione a non chiamare `glDelete*` su handle del vecchio contesto distrutto dopo un context loss!).
- **Checkpoint Git proposto (locale):**
  - Commit: `fix(graphics): recover from EGL context loss, fix Video/FBO GL leaks, guard ES3 state resets, and fix CUT2/CUT3 GLSL UB`
  - Tag locale: `checkpoint-fix-g05-egl-gl-leaks-shaders`

---

### G06 — Mitigazione `OomAdjuster`/`GameService` & Allineamento Opzioni Core Azahar
- **Problemi coperti:** `AUD-C10` (Critical), `AUD-H08` (High)
- **Dipendenze:** `G01`, `G04` (e decisione preliminare #1 su `citra_shaders_accurate_mul`). **Sblocca:** `G11`, `G14`.
- **Perimetro file:**
  - `retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/library/GameSystem.kt` (allineamento chiavi `CoreID.AZAHAR` a `citra_shaders_accurate_mul` e `citra_use_disk_shader_cache`, mantenendo `CoreID.CITRA` coerente con le proprie chiavi reali).
  - `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/gamemenu/coreoptions/GameMenuCoreOptionsScreen.kt` (icone/matching per le nuove chiavi).
  - `retrograde-app-shared/src/test/.../GameSystemsAndScannerTest.kt` (asserzioni sulle chiavi reali per `CoreID.AZAHAR` e `CoreID.CITRA`).
  - `lemuroid-app/src/main/AndroidManifest.xml`, `BaseGameActivity.kt`, `GameActivity.kt`, `GameService.kt` (`screenOrientation` coerente su `GameActivity` per evitare rotazione durante il lancio; avvio differito di `GameService` dopo focus/resume o rivalutazione FGS `dataSync` durante gameplay attivo).
- **Test di regressione obbligatori:**
  - **JVM (`retrodeck-gradle`):** `GameSystemsAndScannerTest` aggiornato su `CoreID.AZAHAR` e `CoreID.CITRA` + suite completa `:lemuroid-app` e `:retrograde-app-shared`.
  - **Dispositivo (`pending-device` su `SM-A336B` post-LineageOS):** (a) 10 avvii a freddo consecutivi di MK7 verificando `dumpsys activity oom`, `/proc/<pid>/cpuset == /top-app` e `59–60 FPS` senza aprire `NotificationShade`; (b) ispezione `printRetroVariables` di Azahar `2127.1.1` confermando che ogni opzione esposta nel menu matcha esattamente una variabile core; (c) benchmark A/B `preview` su `citra_shaders_accurate_mul` (`enabled` vs `disabled`).
- **Criteri di accettazione (DoD):** tutte le opzioni Azahar esposte sono effettivamente lette dal core e visibili in `GameMenuCoreOptionsScreen`; nessuna regressione su salvataggi in background di `GameService`; 10/10 cold launch in `/top-app` sul dispositivo target.
- **Rischio di regressione:** Medio-Alto (cambio `citra_shaders_accurate_mul` può invalidare cache esistenti; ritardo `GameService` va verificato su uscita rapida con AutoSave).
- **Checkpoint Git proposto (locale):**
  - Commit: `fix(3ds,lifecycle): align Azahar core option keys and harden GameActivity/GameService launch transition for OomAdjuster`
  - Tag locale: `checkpoint-fix-g06-oom-azahar-options`

---

### G07 — Ciclo di Vita `GameActivity`, Salvataggi Sicuri & Android TV (`TVGameActivity`)
- **Problemi coperti:** `AUD-C09` (Critical), `AUD-H12` (High), `AUD-H15` (High), `AUD-H17` (High)
- **Dipendenze:** `G02`, `G03`, `G05`. **Sblocca:** `G09`, `G12`.
- **Perimetro file:**
  - `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/game/BaseGameScreenViewModel.kt`, `BaseGameActivity.kt`, `GameActivity.kt`, `TVGameActivity.kt` (introduzione flag `useRetroDeckOverlays` = `true` solo su `GameActivity`, `false` su `TVGameActivity`; rimozione ramo `if/else` duplicato in `onSystemBackPressed()`).
  - `lemuroid-app/src/main/AndroidManifest.xml`, `GameViewModelRetroGameView.kt` (`grammaticalGender` in `configChanges`; gestione pulita di `Activity.recreate()` senza `IllegalStateException("Game is not loaded.")`).
  - `GameViewModelSaves.kt`, `BaseGameScreenViewModel.kt` (`requestBackgroundSave()` cattura snapshot SRAM/AutoSave sul GLThread con timeout limitato, delegando solo compressione/disco a `GameService`).
  - `GLRetroView.kt`, `libretrodroid.cpp` (flag atomico `abortRequested` per uscire subito da `step()` ed eseguire `LibretroDroid.destroy()` sempre su GLThread senza fallback off-context e senza ANR Main thread).
- **Test di regressione obbligatori:**
  - **JVM (`retrodeck-gradle`):** (a) unit test `BaseGameScreenViewModel` con `useRetroDeckOverlays = false` verificando emissione `UiEffect.ShowMenu` e `overlayMode == NONE`; (b) unit test `GameViewModelSaves` verificando cattura `useEmulationThread = true`; (c) test Robolectric `recreate()` su `GameActivity` senza eccezioni.
  - **Host C++:** test flag `abortRequested` che interrompe `step()` entro 1 iterazione.
  - **Dispositivo / Emulatore TV (`pending-device`):** verifica Pause/Menu/Back su `TVGameActivity` (apertura `TVGameMenuActivity`); test background/resume con AutoSave su core HW 3D (Azahar/PPSSPP) + uscita durante stallo `>750 ms` senza ANR.
- **Criteri di accettazione (DoD):** Android TV nuovamente utilizzabile; `recreate()` non crasha; `retro_serialize()` gira con contesto GL valido; `destroy()` non blocca il Main thread.
- **Rischio di regressione:** Medio (verificare tempi di `onStop` per evitare timeout ANR su Android 14/15).
- **Checkpoint Git proposto (locale):**
  - Commit: `fix(game-lifecycle): restore TVGameActivity menu, handle Activity recreation, serialize saves on GLThread, and avoid off-context destroy`
  - Tag locale: `checkpoint-fix-g07-lifecycle-saves-tv`

---

### G08 — Integrità Core (`GameLoader`) & Sicurezza/Disaccoppiamento `AppUpdater`
- **Problemi coperti:** `AUD-H14` (High), `AUD-H20` (High)
- **Dipendenze:** `G01` (e decisione preliminare #2 su `applicationId` / canale `AppUpdater`). **Sblocca:** `G13`.
- **Perimetro file:**
  - `retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/game/GameLoader.kt`, `CoreLibraryLocator.kt`, `lemuroid-app-ext-free/.../CoreUpdaterImpl.kt` (verifica SHA-256 per **tutti** i core scaricati con cache in memoria `(path, size, mtime)`; rimozione fallback silenzioso su binario non verificato offline; verifica coerenza fingerprint anche in `retrieveFile()` per `freeBundle`; unlink prima del fallback copy).
  - `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/update/AppUpdater.kt`, `lemuroid-app/build.gradle.kts`, `AndroidManifest.xml` (disaccoppiamento da `shahrukhmaniyar/Arcadune` — disabilitazione o redirect al repo KAIRO; SHA-256 obbligatorio se abilitato; rimozione fallback silenzioso `debug.keystore` su `release`; allineamento permesso `REQUEST_INSTALL_PACKAGES` solo sui flavor che supportano self-update).
  - `lemuroid-app/src/test/.../AlternativeCoresArchitectureTest.kt`, `CoreFingerprintsTest.kt`, `AppUpdaterReleasePickTest.kt` + nuovi test unitari in `:lemuroid-app-ext-free` (`CoreUpdaterImplTest`) e `:retrograde-app-shared` (`GameLoaderIntegrityTest`).
- **Test di regressione obbligatori:**
  - **JVM (`retrodeck-gradle`):** (a) test `GameLoader` su core non-Azahar corrotto → ri-download obbligatorio, e rifiuto caricamento se offline/non verificato; (b) test `CoreUpdaterImpl` su ZIP valido, ZIP con SHA-256 errato, `.so` interno con SHA-256 errato, entry mancante; (c) test `AlternativeCoresArchitectureTest` su `resolveDownloadSource`; (d) test `AppUpdater` che rifiuta `sha256 == null`.
- **Criteri di accettazione (DoD):** nessun `.so` scaricato non verificato può mai raggiungere `dlopen`; nessuna build `release` firmabile per errore con `debug.keystore`; KAIRO non propone mai di installare APK Arcadune upstream.
- **Rischio di regressione:** Medio (solo se si cambia `applicationId` nello stesso step — consigliato tenere eventuale cambio `applicationId` come sub-commit esplicitamente approvato).
- **Checkpoint Git proposto (locale):**
  - Commit: `fix(security): enforce SHA-256 verification for all downloaded cores and decouple AppUpdater/release signing from upstream defaults`
  - Tag locale: `checkpoint-fix-g08-core-integrity-updater`

---

### G09 — Gameplay Overlay KAIRO: Editor Touch/Mini-Screen, Rimozione Blur & Skin Impostazioni
- **Problemi coperti:** `AUD-H01` (High), `AUD-H02` (High), `AUD-H03` (High), `AUD-H07` (High)
- **Dipendenze:** `G07` (e decisione preliminare #3 sulle skin). **Sblocca:** `G12`.
- **Perimetro file:**
  - `lemuroid-app/.../retrodeck/gameplay/RetroDeckTouchEditor.kt` (`.pointerInput(Unit)` + `rememberUpdatedState` su `placed`/`surfaceSize`/`onUpdateLive`/`onPersist` + persistenza sicura su cancel).
  - `lemuroid-app/.../retrodeck/gameplay/RetroDeckMiniScreenEditor.kt` (`rememberUpdatedState(composition)` + `PathEffect.dashPathEffect` in `remember`).
  - `lemuroid-app/.../gamemenu/GameMenuActivity.kt` (rimozione `FLAG_BLUR_BEHIND` / `blurBehindRadius = 48`) + `GameViewModelRetroGameView.kt` (short-circuit `enableImmersiveMode = false` su mobile).
  - `lemuroid-app/.../main/MainActivity.kt` (rimozione `prewarmControllerGallery` dal boot), `RetroDeckSettingsScreen.kt` & `RetroDeckShell.kt` (collegamento della voce Impostazioni/Dock al gestore preset/editor `RetroDeckGameplayPrefsStore` effettivamente usato da `MobileGameScreen`).
- **Test di regressione obbligatori:**
  - **JVM / Compose UI (`retrodeck-gradle`):** (a) test gesto drag multi-step su `RetroDeckTouchEditor` verificando spostamento continuo e chiamata `onPersist()`; (b) test drag multi-step su `RetroDeckMiniScreenEditor` verificando avanzamento monotono senza rubber-banding; (c) test Robolectric su `GameMenuActivity` asserendo `(window.attributes.flags and FLAG_BLUR_BEHIND) == 0`; (d) test navigazione verificando coerenza store tra Impostazioni e `MobileGameScreen`.
  - **Dispositivo (`pending-device`):** drag reale pulsanti + mini-screen 3DS, persistenza al riavvio gioco, apertura Impostazioni emulatore senza blur su framebuffer.
- **Criteri di accettazione (DoD):** editor touch e mini-screen funzionanti e persistenti; zero blur sul framebuffer di gioco (`AGENTS.md`); nessuna impostazione "morta" in Impostazioni Controller.
- **Rischio di regressione:** Basso-Medio.
- **Checkpoint Git proposto (locale):**
  - Commit: `fix(gameplay-ui): fix touch/mini-screen editor drags, remove GameMenuActivity FLAG_BLUR_BEHIND, and wire Settings touch controls to active store`
  - Tag locale: `checkpoint-fix-g09-gameplay-editors-noblur`

---

### G10 — Contratto UX Launcher KAIRO, Listener Background & Audio SFX
- **Problemi coperti:** `AUD-H04` (High), `AUD-H05` (High), `AUD-H06` (High)
- **Dipendenze:** `G01` (indipendente da `G02`–`G09`). **Sblocca:** `G12`.
- **Perimetro file:**
  - `lemuroid-app/.../retrodeck/home/KairoGamePanel.kt` (rimozione `detectTapGestures(onDoubleTap = ...)`, rimozione parametro morto `onActivatePanel`).
  - `lemuroid-app/.../retrodeck/home/RetroDeckHomeScreen.kt` (rimozione auto-bypass `openDetails(game)` dentro `onPlay`, allineamento `handleCoverClick` al contratto scheda/Gioca).
  - `lemuroid-app/.../retrodeck/system/RetroDeckSystemStatus.kt`, `RetroDeckSettingsScreen.kt`, `KairoAppsPage.kt`, `KairoControllerPage.kt` (scoping di tutti i `BroadcastReceiver`, `NetworkCallback` e `InputDeviceListener` a `LifecycleEventObserver` `ON_START`/`ON_STOP` con refresh immediato su `ON_START`).
  - `lemuroid-app/.../retrodeck/ui/RetroDeckSoundEffects.kt` (migrazione da `AudioTrack` per-click a `SoundPool` `maxStreams = 4`, oppure pool limitato con `Handler(Looper.getMainLooper())` e `release()` garantito).
- **Test di regressione obbligatori:**
  - **JVM / Compose UI / Robolectric (`retrodeck-gradle`):** (a) test Compose su `RetroDeckHomeScreen`/`KairoGamePanel` verificando che double-tap su cover/pannello NON chiama mai `onGamePlay`, mentre il tap/A sul bottone **Gioca** della scheda aperta lo chiama solo per il titolo selezionato; (b) test Robolectric lifecycle `STARTED → STOPPED → STARTED` verificando deregistrazione receiver/callback in `STOPPED`; (c) stress test 100× `RetroDeckSoundEffects.play(Sfx.TICK)` senza eccezioni né crescita handle.
  - **Dispositivo (`pending-device`, input simulato + pad fisico):** test D-pad/A/B in Home → scheda → Gioca; verifica in gioco (`MainActivity` in `STOPPED`) zero wakeup del processo principale su battery/time tick e verifica `dumpsys media.audio_flinger` dopo scorrimento rapido.
- **Criteri di accettazione (DoD):** rispetto integrale del contratto UX KAIRO; zero listener attivi in background durante gameplay; zero leak `AudioTrack`.
- **Rischio di regressione:** Basso.
- **Checkpoint Git proposto (locale):**
  - Commit: `fix(launcher): enforce Play-button-only launch contract, scope background listeners to ON_START/ON_STOP, and replace AudioTrack SFX with SoundPool`
  - Tag locale: `checkpoint-fix-g10-launcher-ux-bg-sfx`

---

## 5. Wave 2 — Sommario Sintetico (`Medium`, `Low`, `Informational`)

Da avviare solo dopo il completamento e la verifica di **Wave 1 (`G01`–`G10`)**:

| Gruppo | ID Audit | Interventi chiave | Test chiave | Checkpoint Git proposto |
|---|---|---|---|---|
| **G11 — Display Pacing Multi-Device, `CorePerfTracker` & Qualità Shader** | `AUD-M01`..`M06`, `AUD-L06`, `L07`, `L09` | Quirk 90 Hz selettivo + PAL 50 Hz + invalidazione `activeMode` in `GameDisplayModeController`; rimozione wipe `>500 ms` in `CorePerfTracker` + isolamento recomposition `RetroDeckPerfOverlay`; Sharp Bilinear `vec2` density + `uvClampBounds`; ordering HW FBO/shader; `HIGHP` in `lcdShaderFragment`; blocco `citra_layout_option` in Dual Screen; guardie div-by-zero e `glInvalidateFramebuffer`. | Host C++ (`CorePerfTracker` >500 ms, `VideoLayout` 0×0) + `GameDisplayModePolicyTest` 50/60/90/120 Hz + test visivo seam 3DS 1×/2×/3×. | `checkpoint-fix-g11-display-perf-shaders` |
| **G12 — Rifinitura Launcher, Controller, Salvataggi & Overlay Touch** | `AUD-M08`..`M14`, `AUD-M18`, `AUD-L01`..`L05`, `L08` | `MainActivity` `CATEGORY_HOME` Back no-op; focus ritorno da Search con `B`; ottimizzazione Coil (`decodeSizePx` unico, 1 `AsyncImage`, `KairoAtmosphere` 64×64); `RetroDeckTouchOverlay` `releaseAll` su `editingActive` + `ACTION_CANCEL`; persistenza `RetroDeckScaleMode` post-`GameMenuActivity`; fix race `BaseGameActivity.destroySynchronously()` + `UncaughtExceptionHandler`; `GameInteractor` scope; focus ring `MainGameContextActions`; `saveSlot` error feedback + `StatesManager` `require`; `LoadingIndicatorOverGame`; `normalizeUrl` case-insensitive; `BaselineProfileGenerator` KAIRO; `AchievementsBridge` buffer. | Compose UI focus/back tests + Robolectric `CATEGORY_HOME` + `RetroDeckMultiTouchRouter` cancel test + `gfxinfo` sweep A33. | `checkpoint-fix-g12-launcher-touch-polish` |
| **G13 — Hardening JNI, Dipendenze CVE, Build/ProGuard & Igiene Repo** | `AUD-M15`, `M16`, `M17`, `M19`, `AUD-L10`, `AUD-I04` | Fix LocalRef/`safeJStringFromUtf8`/`JniString`/`std::out_of_range`/`Core::open()`/cache `ScreenRegion`; upgrade `OkHttp`/`Okio`/`Guava`; cap `backup-info.json` in `SavesArchive`; `PPSSPPAssetsManager` safe retry; rimozione `-dontoptimize` ProGuard + riabilitazione lint `TrustAllX509TrustManager` + `distributionSha256Sum`; pulizia `haze` e codice morto; rimozione `optimizer/` e dump raw da Git; fix symlink `lemuroid-cores` per riattivare CI. | CheckJNI + `SavesArchiveTest` zip-bomb + build & smoke test `freeDynamicPreview` (R8 attivo) + `ktlintCheck` + `lintFreeBundleRelease`. | `checkpoint-fix-g13-security-build-hygiene` |
| **G14 — Cache Azahar Avanzata, Ispezione Binaria & Shader Forge** | `AUD-M07`, `AUD-I01`, `I02`, `I03` | Filtro diagnostico `ShaderDiskCache` in debug/bench; ispettore Python su `.bin` reali (`4.8–5.3 MB`); UI dimensione/pulizia cache e progresso precompilazione; prototipo Replay-driven Shader Forge Windows → Android `2127.1.1` OpenGL; eventuale studio fattibilità Vulkan LibretroDroid. | 3-pass stesso save-state con log cache hit + verifica 1:1 hash `transferable` Windows ↔ Android. | `checkpoint-fix-g14-shader-cache-forge` |

---

## 6. Matrice di Copertura Integrale (65/65 Rilievi)

- **Critical (`11/11` in Wave 1):** `C01` (G02), `C02` (G02), `C03` (G04), `C04` (G04), `C05` (G03), `C06` (G05), `C07` (G03), `C08` (G02), `C09` (G07), `C10` (G06), `C11` (G01).
- **High (`21/21` in Wave 1):** `H01` (G09), `H02` (G09), `H03` (G09), `H04` (G10), `H05` (G10), `H06` (G10), `H07` (G09), `H08` (G06), `H09` (G05), `H10` (G05), `H11` (G05), `H12` (G07), `H13` (G03), `H14` (G08), `H15` (G07), `H16` (G04), `H17` (G07), `H18` (G02), `H19` (G03), `H20` (G08), `H21` (G01).
- **Medium (`19/19` in Wave 2):** `M01`–`M06` (G11), `M07` (G14), `M08`–`M14` (G12), `M15`–`M17` (G13), `M18` (G12), `M19` (G13).
- **Low (`10/10` in Wave 2):** `L01`–`L05` (G12), `L06`–`L07` (G11), `L08` (G12), `L09` (G11), `L10` (G13).
- **Informational (`4/4` in Wave 2):** `I01`–`I03` (G14), `I04` (G13).
