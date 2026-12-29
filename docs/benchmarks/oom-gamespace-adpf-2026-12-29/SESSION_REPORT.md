# KAIRO OS — Analisi `OomAdjuster`/`cpuset`, `GameSpace`, Ottimizzazioni ADPF e Stability Test 10 min

Data: **2026-12-29** · Dispositivo: **Samsung Galaxy A33 5G (`SM-A336B`)**, Android 17 / SDK 37, ROM `infinity_a33x-user` (`CP2A.260605.016`), Exynos 1280 (`s5e8825`, 6× Cortex-A55 + 2× Cortex-A78), Mali-G68 MP4 (`r38p1`), kernel `5.10.272-android12-9-Floppy-V`, connessione **ADB wireless**.

Checkpoint precedente: **`checkpoint-pre-frame-pacing-fix`** (`2dc0114d`).  
Dati grezzi archiviati in: [raw/](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw).

---

## 1. Sintesi esecutiva

1. **Frame pacing 60↔90 Hz risolto** (dettagli completi in [FRAME_PACING_REPORT.md](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/frame-pacing-2026-12-29/FRAME_PACING_REPORT.md)): su `Floppy-V` il `60 Hz` riportato da `SurfaceFlinger` è fittizio (nessun frame a `16.67 ms`); ancorando `GameActivity` a **`90 Hz`** (`modeId=1`) con `GameDisplayModeController`, gli switch scendono da `43` (`86/min`) a **`0`**.
2. **Causa radice del crollo intermittente a ~14 FPS individuata e dimostrata dal vivo**: bug di `OomAdjuster` + layout `cpuset` invertito su `infinity_a33x` che confina `:game` in `/foreground` (`0-5`, soli Cortex-A55).
3. **Pulizia Azahar standalone completata** (`org.azahar_emu.azahar` disinstallato, `/sdcard/AzaharBenchUser`, `/data/local/tmp/ui.xml` e voce `GameSpace` rimossi) preservando ROM, salvataggi, save state, cache shader e core integrato Azahar `2127.1.1`.
4. **Ottimizzazioni non-root applicate** (`android:appCategory="game"`, `onWindowFocusChanged`, `tryEmit` zero-alloc, `GLThread` `nice=-8`, ADPF `PerformanceHintManager.Session`). **Nessuna modifica agli shader.**
5. **Risultati verificati**: **60.00 FPS**, CPU totale processo **`-14.8%`** (`85.2% → 72.6%`), `GLThread` wait **`-24.3%`**, UI thread `:game` CPU **`-76.8%`**, `0` underrun audio nel run A/B e **stability test continuo di 10 minuti (`600.0 s`) a `59.97 FPS` medi** con PSS stabile (`684.5 → 711.5 MiB`, zero leak) e launcher Android post-sessione a `90 Hz` (`533/533 MHz` idle).

---

## 2. Causa radice: `OomAdjuster` + layout `cpuset` anomalo su `infinity_a33x`

Sul kernel/ROM `infinity_a33x`, i `cpuset` sono configurati in modo estremo/invertito:

- `/dev/cpuset/system-background`: **`cpus=6-7` (solo BIG Cortex-A78)** — ospita `surfaceflinger`, `hwc3`, `lmkd`, `logd`, `storaged`, `sensors`.
- `/dev/cpuset/foreground`: **`cpus=0-5` (solo LITTLE Cortex-A55)** — ospita `system_server`, `systemui`, `audioserver`, `bluetooth`, `gamespace`.
- `/dev/cpuset/top-app`: **`cpus=0-7` (tutti i core)**.

### Meccanismo del bug
Quando all'avvio di `GameActivity` avviene una sovrapposizione transitoria di focus (es. `NotificationShade`, `Toast`, banner `GameSpace`), `ActivityManager`/`OomAdjuster` lascia il processo `:game` bloccato nello stato **`F/A/TOP (intermediate-top-activity)`** con:
- `mCurSchedGroup=2`
- `cpuset=/foreground` (`Cpus_allowed_list: 0-5`, solo Cortex-A55)
- `dune.debug:game` a `NI=0` anziché `-10`

Questo accade **anche** con `mCurrentFocus=GameActivity` e con `GameSpace` attivo (`A55=2002 MHz`, `A78=2400 MHz`). Il processo non viene ripromosso a `/top-app` finché un evento di finestra/focus non forza il ricalcolo dell'`OomAdjuster`.

### Prova controllata sullo stesso PID (`24599`, `GameSpace=1`)

| Condizione (`pid 24599`) | `cpuset` | SF FPS | 1% low (`mean` / `p99`) | FT `p50 / p95 / p99 / max` | CPU `1c` (`A55` / `A78`) | Audio UR |
| --- | --- | ---: | ---: | --- | ---: | ---: |
| `kairo_gamespace_mode1_standard` (`29.21 s`) | **`/foreground`** (`0-5`) | **`14.12`** | `3.55 / 5.28` | `44.60 / 178.42 / 189.57 / 379.14 ms` | `105.1%` (**`97.7%` A55 / `2.3%` A78**) | **`55`** |
| `kairo_mode1_standard_TOPAPP` (`37.79 s`, post evento focus `NotificationShade`) | **`/top-app`** (`0-7`) | **`59.99`** | **`43.76 / 44.72`** | **`11.21 / 22.32 / 22.36 / 33.45 ms`** | `85.2%` (**`5.5%` A55 / `94.5%` A78**) | **`1`** |

Nel file `kairo_gamespace_mode1_standard_summary.json` si osserva che `GLThread 93` era inchiodato allo **`0.0%` su A78** (`77.0%` CPU su A55) e `dune.debug:game` allo **`0.0%` su A78** (`NI=0`). Appena il processo torna in `/top-app`, `GLThread 93` e `dune.debug:game` passano immediatamente al **`100.0%` su A78**.

---

## 3. Modifiche implementate nel commit di questo checkpoint

Zero modifiche a shader, core C++ Azahar o pipeline Vulkan/Shader Forge.

### A. Frame pacing (`GameDisplayModeController`)
- [GameDisplayModeController.kt](file:///home/ersi/ai-infra/projects/retrodeck-os/lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/gameplay/GameDisplayModeController.kt) *(nuovo)*: `GameDisplayModePolicy.selectPreferredMode` seleziona multipli interi `≥ 2×` di `targetFps` o la modalità stabile più alta `≥ targetFps - 1.5 Hz` (`90 Hz` su A33). Applica `preferredDisplayModeId`, `preferredRefreshRate`, `Surface.setFrameRate(FIXED_SOURCE, CHANGE_FRAME_RATE_ALWAYS)` e su API 35+ disabilita `frameRateBoostOnTouchEnabled` / `frameRatePowerSavingsBalanced`. Scoped alla sola `GameActivity`.
- [MobileGameScreen.kt](file:///home/ersi/ai-infra/projects/retrodeck-os/lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/game/MobileGameScreen.kt): collega la `GLRetroView` a `GameActivity.attachGameSurfaceView`.
- [GameDisplayModePolicyTest.kt](file:///home/ersi/ai-infra/projects/retrodeck-os/lemuroid-app/src/test/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/gameplay/GameDisplayModePolicyTest.kt) *(nuovo)*: test unitari JVM per la policy di selezione modalità.

### B. Classificazione gioco, riasserzione focus e scheduling non-root
- [AndroidManifest.xml](file:///home/ersi/ai-infra/projects/retrodeck-os/lemuroid-app/src/main/AndroidManifest.xml#L42): aggiunto `android:appCategory="game"` accanto ad `android:isGame="true"`.
- [GameActivity.kt](file:///home/ersi/ai-infra/projects/retrodeck-os/lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/game/GameActivity.kt#L31-L63): hook ciclo di vita (`onCreate`, `onResume`, `onPause`, `onDestroy`, `attachGameSurfaceView`) e `onWindowFocusChanged(hasFocus)` che riapplica `displayModeController.onResume()` al recupero del focus.
- [GLRetroView.kt](file:///home/ersi/ai-infra/projects/retrodeck-os/libretrodroid/src/main/java/com/swordfish/libretrodroid/GLRetroView.kt):
  - `retroGLEventsSubject` configurato con `MutableSharedFlow<GLRetroEvents>(replay = 1, extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)`.
  - Sostituiti i `lifecycle?.coroutineScope?.launch { emit(...) }` in `onDrawFrame` / `onSurfaceCreated` con `tryEmit(...)` zero-allocation (elimina 60–90 coroutine launch/s sul `GLThread`).
  - `applyGLThreadPriority()`: imposta `Process.THREAD_PRIORITY_URGENT_DISPLAY` (`nice = -8`) con fallback sicuro a `Thread.priority`.
  - Sessione **ADPF `PerformanceHintManager`** (API 31+, `TARGET_FRAME_DURATION_NS = 16_666_667L`, durata lavoro clamped in `[100_000L, 100_000_000L]`), creata lazily su `GLThread` (`ensurePerfHintSession`), aggiornata ad ogni frame (`reportPerfHintDuration`) e chiusa pulitamente in `pause()` / `destroySynchronously()`.

---

## 4. Benchmark reali raccolti (Galaxy A33 5G)

### 4.1 Baseline Android puro (nessun KAIRO / Azahar attivo)
Da [17_pure_android_summary.json](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/17_pure_android_summary.json) e [18_launcher_swipe_pacing.json](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/18_launcher_swipe_pacing.json):
- **Idle 10 s** (`QuickstepLauncher`): CPU totale `24.9% / 800%` (`96.89%` idle), display stabile a `60.0 Hz`, `BIG 34–35 °C`, `G3D 33–34 °C`, `BAT 28.7 °C`.
- **Swipe `QuickstepLauncher`** (`373` frame, `365` dt validi): `refresh_ns=11111111` (`90 Hz`), `dt p50=11.15 ms`, `p95=11.16 ms`, `p99=11.20 ms`, `99.2%` dei frame nello slot `11 ms` (`dt_max=156.11 ms`).

### 4.2 Confronto `GameSpace` e Azahar standalone

Su `infinity_a33x`, i profili `gamespace_game_list` `=1` (Standard) e `=2` (Performance) attivano entrambi lo stesso blocco kernel: `ax_gaming_mode_active=1`, `top-app/cpu.shares=2048`, `A55` fissato a `2002 MHz`, `A78` fissato a `2288–2400 MHz`. All'uscita dal gioco il daemon ripristina `ax=0`, `shares=1024` e i clock tornano a `533 MHz`.

| Run | Condizione | Durata | SF FPS | 1% low (`mean`/`p99`) | A55 / A78 avg (MHz) | CPU `1c` | `BIG` max / `G3D` end | Audio UR | Note |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| `kairo_pre_gamespace_summary` | Senza `GameSpace` (`ax=0`) | *incompleto* (`0.0 s`*) | `67.84` | `41.99 / 44.72` | `1670.1 / 2060.4` | n/d | `63.0 / n/d °C` | `3` | *Interrotto prima del campo `duration_s`/`cpu_summary` finale |
| `kairo_pre_gamespace_v2_summary` | Senza `GameSpace` (`ax=0`) | `41.48 s` | `42.67` | `3.91 / 14.95` | `1833.4 / 1660.4` | `44.6%` | `62.0 / 45.0 °C` | `8` | Include Transizione/Menu (`dt_max 1795 ms`) |
| `kairo_post_gamespace_LIVE_summary` | `GameSpace=2` (Performance) | `36.60 s` | `58.73` | `18.75 / 29.91` | `2002.0 / 2396.8` | `78.9%` | `69.0 / 62.0 °C` | `1` | 1 spike `122.67 ms` |
| `kairo_mode1_standard_TOPAPP_summary` | `GameSpace=1` (Standard, `/top-app`) | `37.79 s` | **`59.99`** | **`43.76 / 44.72`** | `2002.0 / 2358.4` | `85.2%` | `70.0 / 62.0 °C` | `1` | Pre-ADPF/`nice=-8` |
| `azahar_standalone_LIVE_summary` | Azahar standalone (`GameSpace=2`, `60 Hz`) | `36.97 s` | `44.70` | `26.25 / 29.85` | `2002.0 / 2361.6` | `68.1%` | `70.0 / 65.0 °C` | `0` | Garage 3D *Start Race*; limitato da `modeId=2` (`16666667 ns`) |

### 4.3 A/B ottimizzazioni non-root (`GameSpace=1`, `/top-app`, MK7 Toad Circuit)

Confronto tra [kairo_mode1_standard_TOPAPP_summary.json](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/kairo_mode1_standard_TOPAPP_summary.json) (`pid 24599`, `37.79 s`) e [kairo_opt_adpf_prio_35s_summary.json](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/kairo_opt_adpf_prio_35s_summary.json) (`pid 30464`, `36.51 s`):

| Metrica | Prima (`pid 24599`) | Dopo (`pid 30464`) | Delta |
| --- | ---: | ---: | ---: |
| SF FPS | `59.99` | **`60.00`** | `= 60 FPS` |
| `dt p50 / p95 / p99 / max` (ms) | `11.21 / 22.32 / 22.36 / 33.45` | `11.20 / 22.32 / 22.37 / 44.61` | stabile |
| CPU totale processo (`1c = 100%`) | `85.2%` | **`72.6%`** | **`-14.8%`** |
| `GLThread` CPU / `NI` / `wait_ms` / `mig_k` | `62.5%` / `-2` / `229.3` / `1580` | **`56.4%`** / **`-8`** / **`173.6`** / **`1210`** | **`-9.8%` / `-24.3%` / `-23.4%`** |
| `dune.debug:game` CPU / `wait_ms` / `mig_k` | `8.2%` / `1180.9` / `2043` | **`1.9%`** / **`158.8`** / **`150`** | **`-76.8%` / `-86.6%` / `-92.7%`** |
| `RenderThread` `wait_ms` / `mig_k` | `221.4` / `2232` | **`20.2`** / **`215`** | **`-90.9%` / `-90.4%`** |
| `AudioTrack` `wait_ms` / `a78_pct` | `87.2` / `42.9%` | **`52.8`** / `14.3%` | **`-39.4%`** wait |
| Audio underrun | `1` | **`0`** | **`-100%`** |

### 4.4 Stability test continuo di 10 minuti (`600.0 s`, `pid 30464`)

Da [stability_10m_summary.json](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/stability_10m_summary.json) e [stability_10m.csv](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/oom-gamespace-adpf-2026-12-29/raw/stability_10m.csv):
- **Durata / finestre**: `600.0 s` (`60` finestre da `10 s`), `died_at_s: null`.
- **FPS**: media **`59.97`** (`min 59.35`, `p5 59.93`, `max 60.05`).
- **`dt_p99` max**: **`22.38 ms`** across tutte le 60 finestre (`dt_max` picco singolo `133.82 ms`, `sf_ring_overflows: 3` nel polling da 128 frame).
- **`cpuset` / `oom_tag`**: `60/60` finestre in `/top-app` (`top-activity`).
- **Refresh display**: `refresh_ns=11111111` su **`870/870`** letture (`90 Hz` stabile).
- **Memoria (PSS)**: `684.5 → 711.5 MiB` (min `680.8`, max `711.7 MiB`, plateau piatto dopo `t=130 s`, **zero leak**).
- **Termiche e batteria**: `BIG 69.0 → 73.0 °C` (min `68.0`, max `75.0 °C`), `G3D 63.0 → 68.0 °C` (max `69.0 °C`), `BAT 33.1 → 35.9 °C` (`47% → 43%`, `-225.0 mAh`).
- **Frequenze**: `p0_min` costante a `2002 MHz`; `p6_max` ridotto da `2288` a **`2112 MHz`** verso fine test (`cool_cpufreq0=0/15`, `cool_cpufreq1=0/19`, `cool_gpufreq0=0/11`, `thermal-dev-0=2/12`).
- **Nota metodologica onesta su `ur_cum` / `sw_cum`**: i contatori grezzi nel JSON/CSV (`audio_underruns_total: 51`, `sf_mode_switches_total: 42`) sono inflazionati di `+1` a ogni polling perché `adbd` scrive in `logcat` il comando shell letterale contenente le stringhe cercate; la verifica filtrata `grep -v adbd` sul logcat ha confermato `0` underrun audio reali e `0` switch SF reali durante i `600 s`.
- **Launcher post-10m (`QuickstepLauncher`)**: `ax=0`, `shares=1024`, **`p0=533000` / `p6=533000`** (minimi hardware reali), `370` frame, `dt p50=11.15 ms`, `p95=11.17 ms`, `p99=68.15 ms`, **`98.4%`** dei frame nello slot `11 ms` (`90 Hz`).

### 4.5 Build e test unitari dell'APK installato
- Comando: `retrodeck-gradle :lemuroid-app:testFreeDynamicDebugUnitTest :lemuroid-app:assembleFreeDynamicDebug` → **`BUILD SUCCESSFUL in 4m 38s`** (exit `0`).
- Test JVM: **`80/80` passati** (`0` fallimenti/errori/skip).
- Installazione: `retrodeck-adb install -r ...Arcadune-freeDynamicDebug.apk` → **`Success`**.

---

## 5. Verifica finale integrità su `SM-A336B` (2026-12-29)

Eseguita in sola lettura sotto `retrodeck-device-lock run antigravity ...`:

- **Pulizia Azahar standalone**: `pm path org.azahar_emu.azahar` → `GONE`; `/sdcard/AzaharBenchUser` e `/data/local/tmp/ui.xml` assenti.
- **Impostazioni sistema**:
  - `gamespace_game_list`: `io.github.shahrukhmaniyar.arcadune.debug=1`
  - `peak_refresh_rate` = `null`, `min_refresh_rate` = `null`, `global peak_refresh_rate` = `null`
- **ROM** (`/sdcard/Download/ROMs/3DS/`):
  - `Mario Kart 7 (Europe) (En,Fr,De,Es,It,Nl,Pt,Ru) (Rev 2).3ds` (`1.0G`)
  - `Pokemon Alpha Sapphire (Europe) (En,Ja,Fr,De,Es,It,Ko) (Rev 2).3ds` (`2.0G`)
- **Salvataggi e save state** (`/sdcard/Android/data/io.github.shahrukhmaniyar.arcadune.debug/files/`):
  - `24` file in `saves/`, `2` file in `states/` (`26` totali)
  - MK7 (`00040000/00030700`): `system4.dat` (`20K`), `system5.dat` (`20K`)
  - Alpha Sapphire (`00040000/0011c500`): `main` (`472K`), `slot1` + metadata
- **Cache shader OpenGL** (tutte presenti e integre):
  - `transferable/0004000000030700.bin` (MK7, `4.8M`) — SHA-256 `6e5bdbad721d73c9428ad00907b6857b4568721b6d57186e496955e23a176510`
  - `transferable/000400000011C500.bin` (AS, `5.3M`) — SHA-256 `4cbf7c1af7e85156fb3e52876cd54cf63ee8f74d0949b3a9f2672c5e3e6bd6ef`
  - `precompiled/conventional/0004000000030700.bin` (MK7, `9.1M`) — SHA-256 `1398f2ea87880bf400a72e91561d1e270ce1328d772e195b03bca2328998f1c4`
  - `precompiled/conventional/000400000011C500.bin` (AS, `41M`) — SHA-256 `bb2fb814e79e973b5fbbb7c79a8a89650cc3339462259c3c85e5e09634156f36`
- **Core Azahar integrato** (`files/cores/2/libazahar_libretro_android.so`):
  - SHA-256: `ead9294be3b6e59d07c4aaf1403f2bc62435c719b6d129dc58c79e42ac5f8784` (`2127.1.1`)
- **Preferenze app**:
  - `shared_prefs/io.github.shahrukhmaniyar.arcadune.debug_preferences.xml` (`240 B`, `external_folder = content://com.android.externalstorage.documents/tree/primary%3ADownload%2FROMs`)
  - `files/harmony_prefs/harmony_options/prefs.data` presente

---

## 6. Limiti e note oneste

- APK testato in build **debug** (`Arcadune-freeDynamicDebug.apk`), non `release` né `profileable`.
- Lo stability test da 10 minuti ha mantenuto il kart fermo sul tracciato con IA in gara e overlay FPS attivo (nessun cambio scena pesante / shader compile massivo).
- Per limiti **SELinux `Enforcing` / non-root** su `SM-A336B` non sono leggibili direttamente: `/sys/kernel/gpu/*`, `/sys/class/devfreq/*`, `/sys/kernel/ems/*`, `/sys/kernel/exynos_pm_qos/*`, `/sys/block/*`, `/proc/swaps`, `/proc/pressure/*`, `/sys/class/power_supply/battery/*`, `dmesg`, `/data/user/0/io.chaldeaprjkt.gamespace/*`.
- Le chiavi di `GameMenuCoreOptionsScreen.kt` usano ancora i vecchi prefissi `citra_use_acc_mul` / `citra_use_hw_shader_cache` (da verificare in un futuro test dedicato alle opzioni core).
