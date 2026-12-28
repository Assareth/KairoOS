# RetroDeck OS — Fase 1: Report di Consegna

**Branch:** `retrodeck-os-redesign`  
**Baseline upstream:** `baseline-arcadune-1.2.0` (`36bdd7bd`, Arcadune 1.2.0, licenza **GNU GPLv3**)  
**APK generato:** `lemuroid-app/build/outputs/apk/freeDynamic/debug/Arcadune-freeDynamicDebug.apk`

---

## 1. Metriche reali misurate

| Metrica | Baseline (Arcadune 1.2.0) | RetroDeck OS (Fase 1) | Delta |
|---|---:|---:|---:|
| Dimensione APK Debug (`freeDynamicDebug`) | 38,28 MB (`40.142.869` byte) | 39,92 MB (`41.863.730` byte) | +1,64 MB |
| Tempo di build Gradle | 6m 51s *(incluso download NDK/SDK)* | 1m 41s | Build incrementale pulita |
| File esistenti modificati | — | 5 file (`+124 / -59` righe) | Impatto minimo |
| Nuovi file frontend (`feature/retrodeck/`) | — | 12 file Kotlin Compose | Isolati e modulari |
| Unit test `:retrograde-app-shared:testDebugUnitTest` | — | **PASS** | Zero regressioni |
| Unit test `:lemuroid-app:testFreeDynamicDebugUnitTest` | — | **PASS** | Zero regressioni |
| Modifiche a core Libretro / JIT / GPU / schema DB | — | **Nessuna** | 100% compatibile |

---

## 2. Cosa è stato implementato

- **Design System centralizzato (`RetroDeckTheme.kt`, `RetroDeckComponents.kt`)**
  - Tre temi completi e switchabili a caldo:
    - **Ice Blue — 2004** (default, azzurro ghiaccio, argento, bianco perla, blu cobalto).
    - **Atomic Purple — 1999** (viola traslucido, lavanda, pannelli scuri).
    - **Classic Pocket — 1989** (display LCD verde oliva, cornice grigia calda).
  - `AppTheme` collegato al tema attivo di RetroDeck OS, così anche le schermate esistenti di Arcadune (Saves, BIOS, Cores, Controller, Cover Manager) seguono il tema scelto.
  - Componenti tattili 3D con bisello, texture di sfondo statica via `Canvas`, emblema originale `RetroDeckLogo`, badge piattaforma e `RetroDeckBootSplash` (~1.1s, saltabile).
- **Effetti sonori UI (`RetroDeckSoundEffects.kt`)**
  - Sintesi PCM originale in memoria (zero asset esterni), esecuzione off-main-thread, disattivabile in **Impostazioni → Audio**.
- **Barra di sistema event-driven (`RetroDeckSystemStatus.kt`, `RetroDeckChrome.kt`)**
  - Orario reale (`ACTION_TIME_TICK`), batteria e stato ricarica (`ACTION_BATTERY_CHANGED`), Wi-Fi (`NetworkCallback`), controller connessi (`InputDeviceListener`) — **zero polling**.
  - Navigazione principale a 5 sezioni (**Home**, **Importa**, **Trofei**, **Browser**, **Impostazioni**).
  - Barra inferiore dei suggerimenti pulsanti dinamica (`A`, `B`, `X`, `Y`, `L1/R1`, `START`) con supporto **Automatico / Nintendo / Xbox**.
- **Home universale (`RetroDeckHomeScreen.kt`, `RetroDeckHomeViewModel.kt`)**
  - Tutti i giochi importati insieme senza selezione obbligatoria della console (`GameListQuery.all` + `GameSortOrder.IMPORT_DATE`, senza alcuna migrazione DB).
  - Sezione **Continua a giocare**, ricerca FTS, filtro **Preferiti**, ordinamento ciclico (**Ultima partita**, **Nome**, **Importazione**, **Più giocati**).
  - Copertine con lazy loading e downscaling Coil (`320×320`), badge piattaforma, tempo di gioco, ultima partita, disponibilità salvataggio asincrona e indicatore compatibilità RetroAchievements.
  - Pannello dettagli laterale in orizzontale e barra compatta in verticale.
  - Menu contestuale completo di Arcadune (`MainGameContextActions`: Riprendi, Riavvia, Preferiti, Nome personalizzato, Copertina personalizzata, Ricerca copertine, Cheat, Shortcut).
- **Importazione intelligente (`RetroDeckImportScreen.kt`)**
  - Integra `StorageFrameworkPickerLauncher` (cartella principale + cartelle aggiuntive / microSD SAF), `LibraryIndexScheduler` (indicizzazione non bloccante in background), banner ripristino permessi revocati e lista dinamica dei 36 sistemi riconosciuti da `GameSystem.all()`.
- **Sala dei Trofei (`RetroDeckTrophiesScreen.kt`)**
  - Integra il backend reale di Arcadune (`RetroAchievementsPreferences`, `RetroAchievementsAuthClient`, `RetroAchievementsOfflineQueue`, `RetroAchievementsConsoleMap`).
  - Accesso cifrato con Android Keystore, punteggio totale/hardcore/softcore reale, stato coda offline, refresh/sync ed elenco dei giochi compatibili in libreria.
  - **Nessun achievement o dato inventato**: fuori dal gameplay mostra solo i dati reali forniti dalle API integrate.
- **Browser (`RetroDeckBrowserScreen.kt`)**
  - Portale "RetroNet" che apre il browser Android installato tramite `Intent.ACTION_VIEW` (nessun motore browser aggiuntivo).
- **Impostazioni console categorizzate (`RetroDeckSettingsScreen.kt`)**
  - Sezioni: **Aspetto**, **Sistema e Launcher Android**, **Audio**, **Controller**, **Archiviazione**, **Emulazione**, **Prestazioni** (solo opzioni reali Arcadune, nessuna ottimizzazione simulata), **RetroAchievements**, **Informazioni sul dispositivo** (modello, Android, ABI, risoluzione/Hz, RAM, crediti e licenze GPLv3).
- **Preparazione Android Launcher (`AndroidManifest.xml`, `MainActivity.kt`)**
  - `CATEGORY_HOME` + `CATEGORY_DEFAULT` + `launchMode="singleTask"` + modalità immersiva configurabile (non attivata automaticamente come launcher predefinito).
- **Navigazione controller**
  - `L1/R1` (e `L2/R2`) per cambiare sezione principale, `B` per tornare alla Home, `Y` per i Trofei, `X` / `START` per menu contestuale/info del gioco selezionato, focus visivo sui controlli e suoni alla navigazione.

---

## 3. Cosa è stato testato e verificato

- [x] Clone repository, verifica licenza **GNU GPLv3** e creazione tag `baseline-arcadune-1.2.0`.
- [x] Compilazione APK baseline Arcadune (`:lemuroid-app:assembleFreeDynamicDebug`).
- [x] Compilazione APK **RetroDeck OS** (`:lemuroid-app:assembleFreeDynamicDebug`) senza errori.
- [x] Esecuzione e superamento di tutti gli unit test in `:retrograde-app-shared:testDebugUnitTest` e `:lemuroid-app:testFreeDynamicDebugUnitTest`.
- [x] Verifica dimensioni APK e integrità delle modifiche (nessun file engine/Libretro/JIT/DB schema alterato).

---

## 4. Non verificato su dispositivo fisico in questa sessione

Durante questa sessione **non era collegato alcun dispositivo Android reale (Samsung Galaxy A33 5G) né un emulatore ARM64** tramite `adb devices`. Di conseguenza, restano da eseguire e validare sul dispositivo reale:

- [ ] Acquisizione di screenshot reali delle schermate principali nei 3 temi (orizzontale e verticale).
- [ ] Test pratico con controller telescopico fisico (GameSir G8 / X2 / Razer Kishi / Backbone / BSP D8) inclusa disconnessione a caldo e navigazione completa con analogici/D-pad.
- [ ] Misurazione frame-time reale (60/90 Hz), tempo di cold start e consumo RAM su Exynos 1280 / Mali-G68 MP4.
- [ ] Test end-to-end su dispositivo: importazione ROM da microSD, avvio gioco, ritorno alla Home dal gameplay, sospensione/riattivazione, rotazione schermo e selezione opzionale come Home Launcher.
- [ ] Verifica accessibilità e contrasto visivo reale su display Super AMOLED 1080×2400.

---

## 5. Piano delle prossime fasi

1. **Validazione su Samsung Galaxy A33 5G**: installazione APK, screenshot reali in tutti i temi, test con controller fisico e profiling GPU/RAM (`adb shell dumpsys gfxinfo`).
2. **Rifinitura navigazione D-pad/analogico**: gestione dedicata di `FOCUS_UP/DOWN/LEFT/RIGHT` tra griglia, filtri e barra superiore, più scorrimento automatico (`bringIntoView`).
3. **Importazione singolo file ROM**: aggiunta del picker rapido per file singolo (`ACTION_OPEN_DOCUMENT`) oltre alla selezione cartella SAF.
4. **Riepilogo trofei per gioco**: estensione opzionale con cache locale degli achievement letti da `rcheevos` durante le sessioni di gioco.
5. **Ottimizzazioni specifiche Exynos 1280** *(solo nelle fasi successive, come richiesto)*.
