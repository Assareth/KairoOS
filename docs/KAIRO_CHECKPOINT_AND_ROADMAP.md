# KAIRO OS — Checkpoint Stabile e Roadmap (2026-12-29)

Documento operativo di chiusura sessione per riprendere lo sviluppo dal checkpoint Git stabile **senza ripetere le analisi già completate**.

---

## 1. Stato del checkpoint

- **Branch:** `retrodeck-os-redesign`
- **Storia dei checkpoint recenti:**
  - `8dbf08ad` (`checkpoint-pre-azahar-shader-cache-fix`) — Sharp Bilinear single-pass (`rsn8887`) + baseline A33
  - `cb10b71e` — Fix persistenza disk cache shader Azahar (`2127.0-alpha3 → 2127.1.1`)
  - `2dc0114d` (`checkpoint-pre-frame-pacing-fix`) — Overlay FPS core stile Steam Deck
  - **HEAD di questo checkpoint** *(tag: `checkpoint-kairo-pacing-adpf-stable`)* — Fix frame pacing `GameDisplayModeController`, `android:appCategory="game"`, `onWindowFocusChanged`, `tryEmit` zero-alloc, `GLThread` `nice=-8`, ADPF `PerformanceHintManager.Session`, report e raw data benchmark.
- **Dispositivo di riferimento:** Samsung Galaxy A33 5G (`SM-A336B`, Android 17 SDK 37, `infinity_a33x-user`, Exynos 1280, Mali-G68 MP4 `r38p1`, kernel `5.10.272-android12-9-Floppy-V`, `SELinux=Enforcing`, non-root).
- **Build installata sul telefono:** `Arcadune-freeDynamicDebug.apk` (`80/80` test JVM passati, `BUILD SUCCESSFUL`).
- **Stato dispositivo verificato:** `GameSpace` = `io.github.shahrukhmaniyar.arcadune.debug=1`, Azahar standalone rimosso, `peak/min_refresh_rate=null`, `retrodeck-device-lock` = `UNLOCKED`, ROM/salvataggi/save state/cache shader/core `2127.1.1` verificati (vedi [SESSION_REPORT.md](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/oom-gamespace-adpf-2026-12-29/SESSION_REPORT.md#5-verifica-finale-integrità-su-sm-a336b-2026-12-29)).
- **File preesistenti esclusi intenzionalmente dal commit:** `gradle.properties`, `gradlew`, `.opencode/`, `AGENTS.md`, `docs/ARCADUNE_INDEX.md`, `docs/DEVICE_TESTING_A33.md`, `docs/REMOTE_BUILD_WINDOWS_DESIGN.md`, `docs/design/`, `docs/screenshots/arcadune-index/`, `docs/superpowers/`, `optimizer/`.

---

## 2. Come riprendere il lavoro senza ripetere le analisi

### Fatti già dimostrati (NON ri-investigare)
1. **`60 Hz` fittizio su Galaxy A33 (`Floppy-V`):** `SurfaceFlinger` riporta `modeId=2` (`16.67 ms`) ma il pannello fisico scansiona solo a `11.15 ms` (`~89.68 Hz`). Tenere `GameActivity` ancorata a `90 Hz` (`modeId=1`) con `GameDisplayModeController`. Dettagli: [FRAME_PACING_REPORT.md](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/frame-pacing-2026-12-29/FRAME_PACING_REPORT.md).
2. **Causa del crollo a `14 FPS` (`OomAdjuster` / `cpuset`):** su `infinity_a33x`, `/dev/cpuset/foreground` è `0-5` (solo A55) e `/dev/cpuset/system-background` è `6-7` (solo A78). Sovrapposizioni di focus all'avvio possono lasciare `:game` in `F/A/TOP (intermediate-top-activity)` su `/foreground` finché un evento di focus/finestra non forza il ricalcolo. Prova sullo stesso PID `24599`: `14.12 FPS → 59.99 FPS`. Dettagli: [SESSION_REPORT.md](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/oom-gamespace-adpf-2026-12-29/SESSION_REPORT.md#2-causa-radice-oomadjuster--layout-cpuset-anomalo-su-infinity_a33x).
3. **`GameSpace` `=1` vs `=2`:** entrambi bloccano `A55=2002 MHz` e `A78=2288–2400 MHz` (`ax_gaming_mode_active=1`, `top-app/cpu.shares=2048`). Senza `GameSpace`, il governor `energy_aware` scala dinamicamente (`~1670/2060 MHz`, `BIG` max `63 °C` contro `75 °C` in `10 min` con `GameSpace=1`).
4. **Shader disk cache Azahar:** risolta al 100% con `2127.1.1` (fix `IOFile::WriteImpl` PR #2914, `0/0/0/0` errori). Cache presenti: MK7 (`4.8M` transferable, `9.1M` precompiled) e Alpha Sapphire (`5.3M` transferable, `41M` precompiled). Dettagli: [AZAHAR_CACHE_FIX_REPORT.md](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/azahar-cache-fix-2026-12-29/AZAHAR_CACHE_FIX_REPORT.md).
5. **Audit base Android:** `loadavg ≈ 14.8` è normale su questo kernel (14 thread Exynos/TrustZone in `D`-state); `/data` usa `f2fs` con `fsync_mode=strict`; ZRAM effettiva `3 GiB`; BT DualSense consuma ~`5.8% + 1.8%` CPU in background.

### Comandi rapidi di ripresa
```bash
# 1. Verifica stato repository e tag
git status --short && git log -n 5 --oneline

# 2. Compilazione e test (MAI usare ./gradlew direttamente!)
retrodeck-gradle :lemuroid-app:testFreeDynamicDebugUnitTest :lemuroid-app:assembleFreeDynamicDebug

# 3. Lock dispositivo e check rapido ADB wireless
retrodeck-device-lock status
retrodeck-device-lock run antigravity resume-check -- timeout 10 retrodeck-adb shell "getprop ro.product.model; settings get system gamespace_game_list"

# 4. Installazione preservando dati/cache/salvataggi (MAI pm clear)
retrodeck-device-lock run antigravity install -- timeout 60 retrodeck-adb install -r lemuroid-app/build/outputs/apk/freeDynamic/debug/Arcadune-freeDynamicDebug.apk
```

### Regole permanenti da rispettare
- Usare sempre `retrodeck-gradle` (mai `./gradlew` diretto, mai modificare `gradle.properties` o alzare `-Xmx` oltre `2048m`).
- Usare sempre `retrodeck-adb` con `timeout` esplicito e `retrodeck-device-lock`.
- Non cancellare ROM, salvataggi, save state, cache shader o core integrato Azahar.
- Una modifica isolata alla volta con benchmark prima/dopo.
- Nessun push su GitHub senza autorizzazione esplicita.

---

## 3. Roadmap — Attività ancora da completare

Le seguenti attività sono pianificate e **non ancora implementate** nel codice di produzione:

| # | Iniziativa | Obiettivo & note tecniche | Prerequisiti / Dipendenze |
| --- | --- | --- | --- |
| 1 | **Static Shader Extractor** | Estrarre offline gli shader PICA200 direttamente dalla ROM (senza gameplay), analizzando materiali/registri grafici (`nihstro`, `SPICA`, Shader Generator Azahar) per ricostruire entry `transferable` compatibili con Azahar `2127.1.1` (PoC già avviato su Pokémon Alpha Sapphire). | Validazione 1:1 delle entry statiche vs cache raccolte in gameplay. |
| 2 | **Shader Forge** | Pipeline distribuita: Android identifica i nuovi giochi (Title ID + versione core), il homeserver gestisce coda/cache/richieste e il PC Windows principale genera cache shader `transferable` tramite emulazione automatizzata (replay, save state, input scriptati). Compilazione finale sempre sulla GPU Android (`Mali-G68`). | Test di portabilità `transferable` PC→A33, formato manifest e versionamento per build core. |
| 3 | **Shader Library GitHub** | Repository/indice remoto versionato per distribuire e sincronizzare in modo incrementale le cache `transferable` validate per `Title ID` + versione Azahar, mantenendo funzionamento 100% offline-safe su Android e verifica integrità SHA-256. | Static Shader Extractor e/o Shader Forge funzionanti; policy di compatibilità core. |
| 4 | **Tailscale** | Integrazione/orchestrazione su rete privata Tailscale per collegare in sicurezza Galaxy A33, homeserver Ubuntu e PC Windows (distribuzione APK, sincronizzazione cache Shader Forge, telemetria/richieste senza esporre servizi pubblici). | Allineamento con `docs/REMOTE_BUILD_WINDOWS_DESIGN.md` e test end-to-end da rete mobile/LAN. |
| 5 | **Vulkan** | Valutazione e integrazione controllata del backend **Vulkan** (sincrono e asincrono) nel core Azahar integrato in KAIRO, confrontando compile stutter, tempi `p99`, glitch su Mali-G68 `r38p1`, persistenza pipeline cache, RAM e termiche rispetto a OpenGL. | Mantenere invariato/protetto OpenGL + cache esistenti; test A/B controllati a `1×` e `3×`. |
| 6 | **Adaptive Cache** | Gestione adattiva della cache shader su dispositivo: precompilazione progressiva in background/idle, limiti spazio disco con eviction intelligente, protezione da cache corrotte/obsolete tra aggiornamenti core/driver e sincronizzazione incrementale. | Compatibilità formati OpenGL/Vulkan e metriche tempi precompilazione su Mali-G68. |
| 7 | **Hybrid Ubershaders** | Adattamento concettuale/sperimentale del modello Dolphin (shader generico di fallback per evitare freeze durante compilazione asincrona di pipeline mancanti) valutando il costo reale ALU/registri su Mali-G68 MP4 e l'integrazione con compilazione asincrona OpenGL (shared EGL context) / Vulkan ed estrazione statica. | Studio di fattibilità già previsto prima di qualsiasi modifica al core C++; benchmark obbligatori. |

### Follow-up rapidi opzionali (basso sforzo, prima dei grandi blocchi sopra)
- **Termiche/consumi:** testare rimozione di KAIRO da `GameSpace` ora che ADPF `PerformanceHintManager` è attivo (per verificare se mantiene `60 FPS` riducendo `BIG 75 °C` / `-225 mAh / 10 min`).
- **Opzioni core isolate:** benchmark A/B `citra_texture_filter` (`none` vs `xBRZ`), `citra_shaders_accurate_mul` (`disabled`), `resolution_factor` (`1× / 2× / 3×`) e verifica delle chiavi in `GameMenuCoreOptionsScreen.kt`.
- **Verifica gameplay reale:** sessione con **DualSense fisico** e sterzo attivo + **Pokémon Alpha Sapphire** per validare cambi scena/compilazione shader e il comportamento di `OomAdjuster` nei lanci a freddo.
