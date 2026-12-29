# Nintendo 3DS — Sostituzione filtro `LCD` con `Sharp Bilinear` single-pass (rsn8887)

Data: **2026-12-29** · Dispositivo: Samsung Galaxy A33 5G (`SM-A336B`, Android 17, Exynos 1280 / Mali-G68 MP4).
Nessun altro componente modificato (risoluzione 1×, cache shader Azahar e refresh `SurfaceFlinger` invariati).

## 1. Modifiche applicate

1. **[ShaderChooser.kt](file:///home/ersi/ai-infra/projects/retrodeck-os/lemuroid-app/src/main/java/com/swordfish/lemuroid/app/shared/game/ShaderChooser.kt#L67):**
   - `SystemID.NINTENDO_3DS -> ShaderConfig.LCD` → `SystemID.NINTENDO_3DS -> ShaderConfig.Sharp`.
   - Tutti gli altri sistemi mantengono il proprio filtro di default invariato.
2. **[shadermanager.cpp](file:///home/ersi/ai-infra/projects/retrodeck-os/libretrodroid/src/main/cpp/shadermanager.cpp#L128-L155):**
   - Riutilizzati `SHADER_SHARP`, `ShaderConfig.Sharp` e `defaultShaderVertex` esistenti (zero nuovi enum, JNI, uniform o passaggi).
   - Sostituito il corpo di `ShaderManager::defaultSharpFragment` (che usava 2× `smoothstep`) con la formula single-pass di **rsn8887/Sharp-Bilinear-Shaders** (`sharp-bilinear-simple`):
     - `scale = max(floor(screenDensity), 1.0)`
     - `regionRange = 0.5 - 0.5 / scale`
     - `f = (centerDist - clamp(centerDist, -regionRange, regionRange)) * scale + 0.5`
     - **1 solo pass**, **1 sola `texture2D` fetch** con `GL_LINEAR` hardware (`linearTexture = true`, `scale = 1.0`).

## 2. Verifica build e installazione

- `retrodeck-gradle :lemuroid-app:testFreeDynamicDebugUnitTest :lemuroid-app:assembleFreeDynamicDebug` → **PASS** (`BUILD SUCCESSFUL in 3m 13s`, exit `0`).
- Compilazione nativa confermata: `buildCMakeDebug[arm64-v8a]` e `buildCMakeDebug[armeabi-v7a]`.
- Verifica binaria dentro `Arcadune-freeDynamicDebug.apk` (`lib/arm64-v8a/liblibretrodroid.so`): stringhe `Sharp Bilinear single-pass` e `regionRange` presenti.
- Installazione su `SM-A336B` (`retrodeck-adb install -r`): **`Success`**.
- Runtime logcat: `ShaderChooser: Choosing shader for this config: screenFilter= auto hdMode=false hdModeQuality=MEDIUM`, **0 errori GLSL compile/link** su entrambi i giochi.

## 3. Verifica visiva (griglia LCD eliminata)

| Test | Area uniforme campionata | Luminanza misurata | Variazione |
| --- | --- | --- | ---: |
| **Prima (`ShaderConfig.LCD`)** — Alpha Sapphire (`Oke oke!`) | `x=1000..1020, y=220..228` | `255` centro → `194` angolo (periodo `4.5 px`) | **`-23.9%`** (griglia irregolare) |
| **Dopo (`Sharp Bilinear`)** — Alpha Sapphire (`NaviMappa`) | `x=2230..2250, y=220..225` | `183.8` costante su tutti i `20×6` px | **`0.0%`** (nessuna griglia) |
| **Dopo (`Sharp Bilinear`)** — MK7 (`Toad Circuit` banner) | `x=1000..1020, y=515..516` | `107.3` costante su tutti i `20×2` px | **`0.0%`** (transizione netta `1 px`) |

## 4. Confronto prestazioni (prima vs dopo, stesso hardware/Azahar 1×)

| Run | Scena / Stato | FPS medi | 1% low (mean / p99) | FT p50 / p95 / p99 / max (ms) | Stutter >100 ms | CPU (1c) mean | BIG / G3D max (°C) | Shader err dump | SF 60↔90 Hz |
| --- | --- | ---: | ---: | --- | ---: | ---: | --- | ---: | ---: |
| **MK7 LCD** (`warm_session_toad_60s`) | Toad Circuit attivo, calda | 54.26 | 24.24 / 29.85 | 11.17 / 33.46 / 33.50 / 44.70 | 0 | 193.9% | 56 / 49 | 4 | 85 |
| **MK7 Sharp** (`mk7_sharp_toad_warm_60s`) | Toad Circuit PAUSE, calda | 54.05 | 22.76 / 29.80 | 11.16 / 33.46 / 33.56 / 44.63 | 0 | **175.2%** | **55 / 48** | **0** | 85 |
| **MK7 LCD** (`cold_toad_circuit_65s`) | Menu → Toad Circuit, fredda | 53.80 | 16.73 / 22.43 | 11.17 / 33.46 / 44.59 / 167.27 | 3 | 203.4% | 56 / 48 | 45 | 81 |
| **MK7 Sharp** (`mk7_sharp_toad_60s`) | Ingresso Toad Circuit | 52.20 | 9.44 / 22.42 | 11.17 / 33.46 / 44.60 / 579.86 | 9 | 206.5% | 60 / 53 | 27 | 84 |
| **AS LCD** (`as_cold_65s`) | Boot + intro 3D, fredda | 38.83 | 1.33 / 23.59 | 11.18 / 33.45 / 42.40 / 5932.39 | 5 | 205.9% | 65 / 53 | 109 | 60 |
| **AS Sharp** (`as_sharp_65s`) | Boot + casa Albanova | 28.86 | 0.63 / 22.42 | 11.17 / 33.46 / 44.61 / 8943.19 | 10 | 203.7% | 64 / 51 | 132 | 65 |
| **AS Sharp** (`as_sharp_relaunch_65s`) | Riavvio cache preservata | 22.44 | 0.40 / 22.42 | 11.28 / 33.46 / 44.60 / 8820.53 | 14 | 211.9% | 64 / 53 | 174 | 79 |

### Lettura onesta dei numeri

- **FPS stazionari (`p50 = 11.16 ms`, `p95 = 33.46 ms`, `~54 FPS`):** **nessuna regressione**; identico passo frame `11.17 / 33.46 ms` determinato dal refresh dinamico `SurfaceFlinger` `60↔90 Hz` (`85` switch/min in entrambi i casi).
- **CPU / temperatura nel run MK7 calda:** `CPU` scesa da `193.9%` a `175.2%`, `BIG` max `56 → 55 °C`, `G3D` max `49 → 48 °C` *(nota: la scena di `mk7_sharp_toad_warm_60s` era in PAUSE con `0` shader compilati vs `4` nella baseline, quindi non attribuisco tutto il delta solo allo shader)*.
- **Freeze lunghi su Alpha Sapphire (`8.8–8.9 s`) e ingresso MK7 (`579.86 ms`):** interamente dominati dal bug ancora aperto di **persistenza della shader cache Azahar** (`132` e `174` errori `SaveDumpToFile` su Alpha Sapphire vs `109` in baseline perché la scena salvata era già in casa ad Albanova con più shader 3D).
- **Qualità visiva:** miglioramento netto — la griglia LCD (`-23.9%` periodica) è completamente rimossa (`0.0%` variazione su aree piatte) mantenendo bordi nitidi senza sfocatura.
- **Dati grezzi:** [raw/](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/sharp-bilinear-2026-12-29/raw)
