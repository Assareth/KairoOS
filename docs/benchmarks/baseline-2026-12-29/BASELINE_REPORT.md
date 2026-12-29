# KAIRO OS — Baseline Hardware Reale (Samsung Galaxy A33 5G, `SM-A336B`)

Data: **2026-12-29** · Nessuna ottimizzazione applicata · Nessun fix applicato al bug shader cache.

## 1. Ambiente e configurazione testata

- **Dispositivo:** Samsung Galaxy A33 5G (`SM-A336B`), Exynos 1280 (`s5e8825`), Mali-G68 MP4
- **OS:** Android 17 (`CP2A.260605.016 release-keys`)
- **Display:** `1080×2400`, refresh dinamico `60 Hz` / `90 Hz`
- **Alimentazione:** `USB powered: true` (`status: 2`), batteria `88% → 86%`
- **App testata:** `io.github.shahrukhmaniyar.arcadune.debug` — `versionName=1.2.0-DEBUG`, `versionCode=272`, build debug (`lastUpdateTime=2026-12-29 11:34:42`)
  - *Nota metodologica:* la build è **debug** (può introdurre overhead rispetto a `release`/`profileable`); mantenuta invariata come baseline su richiesta.
- **Core 3DS:** `Azahar` (`libazahar_libretro_android.so`, 38.591.384 byte)
  - SHA-256: `6c6f843f29b2800171e94f6ea834d2a0ade43d8ba7296710f1b7e8137e09450e` (match esatto con `CoreFingerprints.kt`)
- **Opzioni effettive esposte dal core a runtime (da logcat `printRetroVariables`):**
  - `citra_graphics_api = OpenGL`
  - `citra_resolution_factor = 1` (nativa 1×)
  - `citra_use_hw_shader = enabled`
  - `citra_use_shader_jit = enabled`
  - `citra_use_cpu_jit = enabled`
  - `citra_use_fastinterp = enabled`
  - `citra_use_disk_shader_cache = enabled` *(fallisce la scrittura su disco — vedi §4)*
  - `citra_shaders_accurate_mul = enabled` *(nota: `GameSystem.kt` imposta la chiave `citra_use_acc_mul=disabled`, mentre Azahar legge `citra_shaders_accurate_mul`)*
  - `citra_use_hw_shader_cache = disabled` *(chiave legacy non usata da Azahar; quella reale è `citra_use_disk_shader_cache`)*
  - `citra_texture_filter = none`, `citra_render_3d = off`, `citra_is_new_3ds = New 3DS`, `citra_audio_emulation = hle`
  - `ShaderChooser.kt` applica inoltre `ShaderConfig.LCD` per `NINTENDO_3DS`.
- **Strumento di misura:** `collect_bench.py` basato su `dumpsys SurfaceFlinger --latency '<SurfaceView BLAST>'` (poll `0.35 s` in thread dedicato), `/proc/<pid>/stat`, `scaling_cur_freq` (`cpu0`/`cpu6`), `dumpsys meminfo`, `/sys/class/thermal/thermal_zone0..7`, `dumpsys battery`, `dumpsys thermalservice`, `logcat`.
  - **Dati grezzi:** [raw/](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/baseline-2026-12-29/raw)
  - **Non misurabili senza root (`Permission denied`):** utilizzo e clock GPU Mali (`/sys/class/misc/mali0/device/{clock,utilization}`, `/sys/kernel/gpu/{gpu_busy,gpu_clock,gpu_memory,gpu_tmu}`). La **temperatura GPU (`G3D`)** è misurabile ed è inclusa.
  - **Velocità di emulazione:** stimata come `mean_fps / 60 * 100` (corroborata dal contatore `Sound buffer empty` di `libretrodroid`). Non esistono log diretti della percentuale di velocità emulata dal core.

## 2. ROM verificate

| Titolo | Title ID | Dimensione (byte) | SHA-256 | Header / Stato |
| --- | --- | ---: | --- | --- |
| `Mario Kart 7 (Europe) (En,Fr,De,Es,It,Nl,Pt,Ru) (Rev 2).3ds` | `0004000000030700` | `1073741824` | `fdf4e4dd29f621871077166f8ac621e05422fa1bf1b242ac6ddde68a1816f1ca` | `NCSD` / `NCCH`, flag `0x04` (NoCrypto decrittata) |
| `Pokemon Alpha Sapphire (Europe) (En,Ja,Fr,De,Es,It,Ko) (Rev 2).3ds` | `000400000011C500` | `2147483648` | `537adb6291e8af6c9acd339c4983101072df56c4d510f72b5fc6014389ccf45b` | `NCSD` / `NCCH`, flag `0x04` (NoCrypto decrittata) |

*(Nota minore: in libreria KAIRO OS lo scraper etichetta Alpha Sapphire come `(USA)` anche se il file è `(Europe)`.)*

## 3. Confronto completo — Mario Kart 7 vs Pokémon Alpha Sapphire

| Run | Durata attiva / wall (s) | Frame | FPS medi | 1% low (mean / p99) | Vel. stima vs 60 FPS | FT p50 / p95 / p99 / max (ms) | Stutter >100 ms | CPU (1 core) mean/max | PSS mean/max (MiB) | BIG / G3D max (°C) | BAT (°C) | Shader err dump/raw/append/load | SF 60↔90 Hz | Audio underrun | Crash |
| --- | --- | ---: | ---: | ---: | ---: | --- | ---: | ---: | ---: | --- | --- | --- | ---: | ---: | ---: |
| **MK7 — Fredda** (`cold_toad_circuit_65s`) | 65.89 / 65.06 | 3545 | 53.80 | 16.73 / 22.43 | 89.67% | 11.17 / 33.46 / 44.59 / **167.27** | 3 | 203.4% / 226.6% | 673.8 / 704.7 | 56 / 48 | 28.9→29.1 | **45 / 54 / 53 / 0** | 81 (41/40) | 1 | 0 |
| **MK7 — Calda stessa sessione** (`warm_session_toad_60s`) | 60.79 / 62.11 | 3298 | **54.26** | **24.24 / 29.85** | **90.43%** | 11.17 / 33.46 / 33.50 / **44.70** | **0** | 193.9% / 220.1% | 714.6 / 716.8 | 56 / 49 | 29.3→29.5 | **4 / 5 / 5 / 0** | 85 (43/42) | 0 | 0 |
| **MK7 — Riavvio cache preservata** (`warm_relaunch_toad_65s`) | 67.46 / 65.34 | 3514 | 52.09 | 10.03 / 22.42 | 86.81% | 11.17 / 33.46 / 44.60 / **1293.50** | 6 | 198.3% / 210.8% | 666.8 / 695.7 | 56 / 49 | 29.6→29.9 | **68 / 80 / 80 / 0** | 112 (56/56) | 4 | 0 |
| **MK7 — Stress parziale** (`stress_toad_15m`)* | **120.30** / 330.29 | 5832 | 48.48 | 5.76 / 8.15 | 80.80% | 11.19 / 33.47 / 122.67 / **367.99** | 68 | 206.5% / 271.0% | 732.8 / 760.5 | **66 / 56** | 30.0→31.3 | **74 / 42 / 42 / 0** | **228** (114/114) | 31 | 0 |
| **Alpha Sapphire — Fredda** (`as_cold_65s`) | 49.47 / 65.07 | 1921 | 38.83 | 1.33 / 23.59 | 64.72% | 11.18 / 33.45 / 42.40 / **5932.39** | 5 | 205.9% / 267.5% | 601.1 / 620.7 | 65 / 53 | 31.9→31.9 | **109 / 76 / 75 / 0** | 60 (30/30) | 5 | 0 |
| **Alpha Sapphire — Calda stessa sessione** (`as_warm_session_60s`)** | 61.03 / 61.92 | 2248 | 36.83 | 1.11 / 22.42 | 61.39% | 11.17 / 33.46 / 44.61 / **4616.55** | 13 | 185.0% / 210.2% | 632.3 / 647.6 | **66 / 53** | 32.0→32.1 | **108 / 38 / 38 / 0** | 70 (35/35) | 10 | 0 |
| **Alpha Sapphire — Riavvio cache preservata** (`as_relaunch_65s`) | 65.64 / 65.15 | 2409 | 36.70 | 1.10 / 29.81 | 61.17% | 11.17 / 33.46 / 33.55 / **9556.48** | 6 | 184.9% / 241.6% | 583.3 / 613.5 | 65 / 49 | 32.1→32.3 | **81 / 47 / 48 / 0** | 66 (33/33) | 7 | 0 |

*\* `stress_toad_15m` interrotto prima dei 15 minuti: il SurfaceView ha smesso di emettere frame a `t=122.0 s` (durata attiva catturata **120.30 s** / 5832 frame); il processo è uscito a `t=330.29 s` (`5m 30s`).*
*\*\* Durante `as_warm_session_60s` il gioco è avanzato attraverso nuove scene 3D dell'intro (bosco con Aron, volo Wingull), compilando quindi 108 nuovi shader.*
*\*\*\* In tutti i run `Thermal Status` è rimasto `0` (nessun thermal throttling OS rilevato) e `ring_overflows = 1` (singolo overflow tipicamente al termine durante la chiusura del thread).*

## 4. Cause root dei blocchi e degli scatti improvvisi (evidenze reali)

1. **Bug critico — Persistenza shader cache su disco completamente rotta (confermato su entrambi i giochi)**
   - Al riavvio con file su disco preservati, Azahar invalida e cancella sempre la cache:
     - MK7 (`0004000000030700`): `gl_shader_disk_cache.cpp:LoadTransferable:131: Failed to get transferable cache version for title id=0004000000030700 - removing`
     - Alpha Sapphire (`000400000011C500`): `gl_shader_disk_cache.cpp:LoadTransferable:131: Failed to get transferable cache version for title id=000400000011C500 - removing`
   - Dimensione reale su disco in `/sdcard/Android/data/io.github.shahrukhmaniyar.arcadune.debug/files/saves/Azahar/shaders/opengl/`:
     - `transferable/0004000000030700.bin` = **4 byte**, `precompiled/conventional/0004000000030700.bin` = **64 byte** (0 B in-game, 64 B solo dopo chiusura)
     - `transferable/000400000011C500.bin` = **4 byte**, `precompiled/conventional/000400000011C500.bin` = **0 byte**
   - **Correlazione diretta con i blocchi improvvisi (`as_relaunch_65s`):**
     - `t=32.07 s`: freeze **`9556.48 ms`** durante raffica fino a **9 errori `SaveDumpToFile`/s** (`14:32:44–14:32:47`).
     - `t=37.70 s` / `t=41.51 s`: freeze **`5865.49 ms`** e **`512.95 ms`** durante raffica `14:32:49–14:32:53`.
     - `t=52.35 s` / `t=56.21 s`: freeze **`1862.24 ms`** e **`3869.44 ms`** durante raffica `14:33:06–14:33:11`.
   - **Conferma incrociata in MK7:** nella stessa sessione calda (`warm_session_toad_60s`) senza riavvio, il `max frame time` è sceso da `167.27 ms` a **`44.70 ms`** (`0` stutter `>50 ms`, `1% low` da `16.73` a **`24.24 FPS`**). Al riavvio è immediatamente tornato a **`1293.50 ms`** (`1% low` `10.03 FPS`, `6` stutter `>100 ms`).

2. **Micro-scatti costanti (judder `11.17 ms` / `33.46 ms`) — Oscillazione `SurfaceFlinger` 60↔90 Hz**
   - In **tutti** i run, `SurfaceFlinger` cambia modalità di refresh tra `60 Hz` e `90 Hz` **ogni ~0.5–1 s** (`60`–`114` switch/minuto, `228` in `stress_toad_15m`), mentre `libretrodroid` dichiara `Starting game with fps 60.000000 on a screen with refresh rate 90.000000. Using vsync: 0`.
   - Il risultato misurato è identico su entrambi i giochi: `p50 = 11.17 ms` alternato a `p95 = 33.46 ms` (~46–48% dei frame oltre `18 ms`), anche su schermate completamente statiche (popup Mii).

3. **Disallineamento chiavi opzioni Azahar in `GameSystem.kt`**
   - `GameSystem.kt` passa `citra_use_acc_mul=disabled` e `citra_use_hw_shader_cache=disabled`, ma Azahar espone `citra_shaders_accurate_mul` (rimasto **`enabled`**!) e `citra_use_disk_shader_cache` (rimasto `enabled`, poi fallito su disco).

4. **Note minori osservate (non modificate)**
   - Al primo avvio MK7 ha aperto brevemente `GameActivity` in portrait prima di ruotare in landscape; al secondo e terzo avvio si è aperto direttamente in landscape.
   - `retrodeck-adb` è stato corretto aggiungendo `< /dev/null` alla chiamata `adb shell` nel ciclo `while read`.
   - Il flag `ShaderConfig.LCD` è attivo di default per `NINTENDO_3DS`.

## 5. Osservazione passiva gameplay live utente (`as_live_play_obs_60s`)

Eseguita senza alcun input simulato e senza svuotare `logcat` mentre l'utente giocava ad Alpha Sapphire (`pid=19552`, `61.02 s` attivi, `3156` frame):

- **FPS medi:** `51.72` (stima vs 60 FPS: `86.20%`)
- **1% low:** `8.04 FPS` (p99: `29.83 FPS`)
- **Frame time:** p50 `11.20 ms` · p95 `33.46 ms` · p99 `33.52 ms` · p99.9 **`464.89 ms`** · max **`947.84 ms`** (`5` stutter `>100 ms`, `49.43%` oltre `18 ms`)
- **Delta errori su logcat rispetto al termine di `as_relaunch_65s`** *(logcat cumulativo non svuotato)*: `SaveDumpToFile` `81 → 282` (**`+201`**), `SaveRaw` `47 → 139` (**`+92`**), `AppendTransferableFile` `48 → 139` (**`+91`**), `SF 60↔90 Hz` `66 → 215` (**`+149`**), `Sound buffer empty` `7 → 22` (**`+15`**), `0` shader caricati da disco, `0` crash.
- **Risorse / termica:** CPU `135.8%–178.2%` (1 core), PSS `647.4–659.2 MiB`, `BIG 48–58 °C`, `G3D 46–50 °C`, `BAT 32.4 → 32.6 °C` (`85%`), `Thermal Status: 0`.
- **File grezzo:** `raw/as_live_play_obs_60s_{summary.json,frames.csv,telemetry.csv}`.

## 6. Run di controllo aggiuntivi archiviati

- `smoke_check` (15 s, MK7, vecchio collector single-thread): `40.02 FPS` (scartato per artifact da overflow `dumpsys meminfo`).
- `warm_sanity_20s` (20 s, MK7, collector threaded): `54.17 FPS`, `1% low 22.9 FPS`, `max 44.62 ms`, `31` switch SF.
- `cold_toad_60s` (60 s, MK7, fermo su popup Mii per tap portrait): `54.00 FPS`, `1% low 25.48 FPS`, `113` switch SF (utile come controllo statico del judder 60↔90 Hz).
