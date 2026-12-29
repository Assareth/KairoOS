# KAIRO OS — Analisi e Fix del Frame Pacing (oscillazioni 60↔90 Hz)

Data: **2026-12-29** · Dispositivo: Samsung Galaxy A33 5G (`SM-A336B`, Android 17, Exynos 1280 / Mali-G68 MP4, kernel `5.10.272-android12-9-Floppy-V`) via **ADB wireless**.

Checkpoint Git pre-intervento: tag **`checkpoint-pre-frame-pacing-fix`** (`2dc0114d`, preceduto da `cb10b71e`).

---

## 1. Causa radice: confronto KAIRO OS vs Azahar standalone

Su Galaxy A33 5G, `SurfaceFlinger` opera con `ContentDetection=true`, `touchTimer=1000 ms`, `idleTimer=1000 ms` e due modalità `1080×2400`: `modeId=1` (`90.0 Hz`) e `modeId=2` (`60.0 Hz`).

| Proprietà | Azahar standalone (`EmulationActivity`) | KAIRO OS (`GameActivity` prima del fix) |
| --- | --- | --- |
| `window.attributes.preferredDisplayModeId` | `2` (`60 Hz`) *(MainActivity: `1` / `90 Hz`)* | Non impostato (`0`) |
| `Surface.setFrameRate` su `SurfaceView` | `60.00 Hz Exact SeamedAndSeamless` | Assente |
| `PRIORITY_APP_REQUEST_BASE_MODE_REFRESH_RATE` | `60.0 Hz` | Assente |
| `sf_mode_changes` | **`0`** | **`43` in 30 s (`86/min`)**, ciclo `0.69–0.80 s` |
| Cadenza `delta_ms` (MK7, OpenGL 3×) | `22.30 ms` (`99.8%`, `stddev 0.46 ms`) | `11.15 / 22.30 / 33.45 ms` (`16.6%` ≥33 ms, `stddev 8.53 ms`) |

In KAIRO OS, l'assenza di qualsiasi hint su finestra e `Surface` lasciava `SurfaceFlinger` oscillare continuamente tra `60` e `90 Hz` sul flusso `CLOCK`-paced a `~54–62 FPS` di `libretrodroid`. Inoltre `GLRetroView.getDefaultRefreshRate()` leggeva il `90 Hz` temporaneo del `touchTimer` subito dopo il tocco su *Gioca*, attivando `Using vsync: 0`.

---

## 2. Scoperta hardware critica sul Galaxy A33 (`Floppy-V` kernel)

In **nessun** run (inclusi Azahar standalone e test con `settings put system peak_refresh_rate 60.0; min_refresh_rate 60.0`) è stato registrato un solo frame presentato a **`16.67 ms`** (`pct_16ms_slot = 0.0%`). Anche quando `SurfaceFlinger` segnala `activeMode=60.00 Hz` (`refresh_ns=16666667`) e `Choreographer` riporta `p10=p50=p90=16.67 ms`, il pannello fisico `samsung lcd` scansiona comunque a **`11.151 ms` (`~89.68 Hz`)**:

- `modeId=2` (`60 Hz` fittizio): `33.45 / 11.15 ms` in KAIRO (`43.91 FPS`, **`46.4%` frame ≥33 ms**) e `22.30 ms` in Azahar (`44.84 FPS`, `75%` velocità).
- `modeId=1` (`90 Hz` stabile): `11.15 / 22.30 ms` (`59.24–59.60 FPS`, **`0.0%` frame ≥33 ms**, `3 × 11.15 = 33.45 ms` esatti per scene a `30 FPS`).

---

## 3. Soluzione applicata (solo frame pacing, zero modifiche C++ / Vulkan / Shader Forge)

- `GameDisplayModeController.kt` (nuovo):
  - `GameDisplayModePolicy.selectPreferredMode`: filtra per risoluzione fisica attiva, preferisce un multiplo intero esatto `≥ 2×` di `targetFps` (es. `120 Hz` per `60 FPS`), altrimenti la modalità stabile più alta `≥ targetFps - 1.5 Hz` (**`90 Hz`** su Galaxy A33, `60 Hz` su pannelli solo `60 Hz`).
  - Applica `preferredDisplayModeId`, `preferredRefreshRate`, `Surface.setFrameRate(rate, FRAME_RATE_COMPATIBILITY_FIXED_SOURCE, CHANGE_FRAME_RATE_ALWAYS)` sul `SurfaceHolder` della `GLRetroView`, e su API 35+ disabilita `frameRateBoostOnTouchEnabled` e `frameRatePowerSavingsBalanced`.
  - Scoped esclusivamente a `GameActivity` (`MainActivity` resta invariata a `90 Hz`).
- `GameActivity.kt`: hook `onCreate` / `onResume` / `onPause` / `onDestroy` e `attachGameSurfaceView`.
- `MobileGameScreen.kt`: collega `GLRetroView` a `GameActivity.attachGameSurfaceView`.
- `GameDisplayModePolicyTest.kt` (nuovo): **5/5** test JVM unitari passati (`0` errori).

Build e installazione: `retrodeck-gradle :lemuroid-app:testFreeDynamicDebugUnitTest :lemuroid-app:assembleFreeDynamicDebug` → **`BUILD SUCCESSFUL in 3m 56s`** (exit `0`). Installato via ADB wireless (`Success`, `16 s`).

---

## 4. Risultati benchmark ripetibili su Galaxy A33 (OpenGL 3×, 30 s)

### Mario Kart 7

| Run | Stato | Switch SF | FPS reali | 1% low (p99) | FT p50 / p95 / p99 | Frame ≥ 33 ms | `refresh_ns` |
| --- | --- | ---: | ---: | ---: | --- | ---: | --- |
| `kairo_mk7_baseline_idle_30s` | Baseline sbloccata | **`43`** (`86/min`) | `54.06` | `29.87` | `11.18 / 33.46 / 33.48 ms` | **`16.6%`** | `11.11ms` (39) / `16.67ms` (29) |
| `kairo_mk7_hwprobe_locked60_15s` | `peak=min=60` | `0` | `43.91` | `29.84` | `22.30 / 33.46 / 33.51 ms` | **`46.4%`** | `16.67ms` (32) |
| `azahar_mk7_compare_idle_25s` | Azahar standalone (`60 Hz`) | `0` | `44.84` | `44.77` | `22.30 / 22.31 / 22.34 ms` | `0.1%` | `16.67ms` (59) |
| `kairo_mk7_final_idle_30s` | **Fix finale (fermo)** | **`0`** | **`59.47`** | **`44.76`** | **`11.18 / 22.31 / 22.34 ms`** | **`0.0%`** | `11.11ms` (71) |
| `kairo_mk7_final_touch_30s` | **Fix finale (touch `0.8 s`)** | **`0`** | **`59.24`** | **`44.79`** | **`11.19 / 22.31 / 22.33 ms`** | **`0.0%`** | `11.11ms` (71) |

*(Nei run finali l'unico campione `> 30 ms` coincide con `ring_overflows: 1` del buffer circolare da 128 frame di `dumpsys SurfaceFlinger --latency` all'avvio del polling; i restanti `1.836` e `1.823` frame sono esclusivamente `11.15 ms` / `22.30 ms`.)*

### Pokémon Alpha Sapphire (stessa scena *leaf-drop*)

| Run | Stato | Switch SF | FPS reali | FT p50 / p95 / p99 | Frame ≥ 33 ms | >50 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: |
| `kairo_as_v2_fixed_idle_30s` | Bloccato `60 Hz` fittizio | `0` | `34.57` | `22.31 / 55.64 / 66.90 ms` | **`38.8%`** | `57` |
| `kairo_as_final_idle_30s` | **Fix finale (`90 Hz`)** | **`2`** *(1 solo calo `0.65 s` durante stall `1.66 s`)* | **`48.54`** (**+40.4%**) | **`22.21 / 33.46 / 66.91 ms`** | **`6.7%`** (**-82.7%**) | **`32`** |

---

## 5. Limiti e note oneste

- Build testata: **debug** (`Arcadune-freeDynamicDebug.apk`), non `release`/`profileable`.
- I run su MK7 sono sulla schermata titolo/popup Mii (stessa scena della baseline e del confronto Azahar); la verifica in gara con pad fisico non è stata rieseguita in questa fase.
- Su un ipotetico dispositivo `60/90 Hz` con **vero** `60 Hz` hardware, la policy attuale preferisce `90 Hz` (evitando a priori i bug tipo `Floppy-V` senza hardcoding per modello), scambiando `16.67 ms` fissi con `11.11 / 22.22 ms` e consumi display leggermente superiori. Un selettore manuale (`Auto / 60 / 90 Hz`) potrà essere aggiunto in una fase successiva se richiesto.
- Nessuna modifica applicata a Vulkan, Shader Forge, shader o cache esistenti; `peak_refresh_rate` e `min_refresh_rate` verificati a `null`.
- Dati grezzi: [raw/](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/frame-pacing-2026-12-29/raw)
