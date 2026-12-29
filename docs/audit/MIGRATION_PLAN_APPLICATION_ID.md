# Piano di Migrazione `applicationId` — Zero Data Loss

**Da:** `io.github.shahrukhmaniyar.arcadune` (suffisso debug/preview: `.debug`)  
**A:** `io.github.assareth.kairo` (suffisso debug/preview: `.debug`)  
**Stato:** Pianificato (non ancora eseguito in Wave 1 per decisione esplicita; `AppUpdater` upstream già disabilitato in **G08**).

---

## 1. Perché questa migrazione è delicata
Su Android il cambio di `applicationId` crea un **pacchetto distinto** con:
- nuova directory privata (`/data/data/io.github.assareth.kairo/`),
- nuovo database Room (`retrograde`),
- nuove `SharedPreferences` (Harmony prefs, `retrodeck_gp_v1_*`, `CoreVariablesManager`, `RetroDeckPreferences`),
- nuovi permessi SAF (`takePersistableUriPermission`) per le cartelle ROM/microSD,
- nuove directory interne `filesDir/saves`, `filesDir/states`, `filesDir/system`, `filesDir/cores`, shader cache Azahar (`user/cache/shader/`),
- `provider` authorities e deep-link (`arcadune://` → `kairo://`).

Installando il nuovo APK **non** vengono sovrascritti i dati della vecchia app: le due app coesistono side-by-side fino a migrazione verificata.

---

## 2. Dati da preservare al 100%
| Categoria | Percorso sorgente (`arcadune`) | Destinazione (`kairo`) | Note |
|---|---|---|---|
| Battery saves (SRAM) | `filesDir/saves/` | `filesDir/saves/` | Critico; copia con verifica SHA-256 |
| Real-time clock (RTC) | `filesDir/saves/*.rtc` | `filesDir/saves/*.rtc` | Mantenere abbinato allo SRAM corrispondente |
| Save state / AutoSave / Preview | `filesDir/states/`, `filesDir/state-previews/` | stessi relativi | Compatibili finché `statesVersion` e core coincidono |
| BIOS / Firmware / PPSSPP assets | `filesDir/system/` | `filesDir/system/` | Escludere eventuali file temporanei `.tmp` |
| Shader cache Azahar/Citra | `filesDir/system/azahar/cache/` (e `citra`) | stessi relativi | Dipendono da versione Azahar (`2127.1.1`) e `citra_shaders_accurate_mul` |
| Preferenze KAIRO / per-gioco | `shared_prefs/*.xml` (`retrodeck_gp_v1_*`, `cv_*`, `gs_*`) | stessi file / import selettivo | Rimuovere chiavi `arcadune_update_*` |
| Libreria Room & metadati | `databases/retrograde*` (`customName`, `customCoverUri`, `playTimeMs`, preferiti) | export JSON portabile o copia DB | Preferire export/import JSON + re-grant SAF |
| Cartelle ROM SAF | `content://...` persisted URI | **nuovo prompt utente** | I grant SAF **non** sono trasferibili tra `applicationId` diversi |

---

## 3. Strategia in 5 Fasi (Zero Perdita Dati)

### Fase A — Pre-requisiti nella build `arcadune` (prima del cutover)
1. Completare/verificare una funzione di **Backup completo portabile** (`.kairo-backup.zip` con manifest JSON + SHA-256 per ogni file):
   - include `saves/`, `states/`, `state-previews/`, `system/` (opzionale se molto grande), shader cache Azahar (opzionale con flag), `shared_prefs` serializzate e metadati libreria (`customName`, preferiti, `playTimeMs`, hash/filename ROM).
2. Generare una **chiave di firma release KAIRO dedicata** fuori dal repository (`keystore.properties`), salvando backup offline sicuro. Non riutilizzare `debug.keystore`.
3. Mantenere `AppUpdater` disabilitato finché non esiste un repository release KAIRO con manifest firmato/SHA-256 obbligatorio.

### Fase B — Introduzione del nuovo `applicationId` (side-by-side)
1. In un branch dedicato (dopo test del backup completo), aggiornare:
   - `lemuroid-app/build.gradle.kts`: `applicationId = "io.github.assareth.kairo"`
   - `lemuroid-app/src/main/AndroidManifest.xml`: aggiungere scheme `kairo://` (mantenendo eventualmente un alias `arcadune://` solo se voluto per frontend esterni come Daijisho/ES-DE)
   - `androidx.startup` / `FileProvider` / `BuildConfig.APPLICATION_ID` references (verificare tutte le occorrenze hardcoded di `io.github.shahrukhmaniyar.arcadune`)
   - `baselineprofile/` target package name (`io.github.assareth.kairo`)
2. Aggiornare eventuali riferimenti script (`scripts/kairo-smoke-test.sh`, `scripts/kairo-bench.py`, `docs/DEVICE_TESTING_A33.md`).

### Fase C — Installazione side-by-side e Importazione
1. Installare `io.github.assareth.kairo` **senza** disinstallare la vecchia app.
2. Esportare il backup `.kairo-backup.zip` dalla vecchia app (o via `retrodeck-adb` in cartella condivisa).
3. Aprire `io.github.assareth.kairo` → **Importa backup KAIRO**:
   - verifica integrità SHA-256 di ogni entry dal manifest,
   - estrae con protezione Zip-Slip e limite byte massimi (anti zip-bomb),
   - ripristina `saves/`, `states/`, `system/`, shader cache e preferenze compatibili,
   - chiede nuovamente all'utente l'accesso SAF alla cartella ROM/microSD e rilancia la scansione,
   - riallinea metadati (`customName`, preferiti, `playTimeMs`) ai giochi scansionati tramite `fileName`/`systemId` (o hash ROM).

### Fase D — Verifica prima del cutover
1. Controllare conteggio ROM, salvataggi SRAM e save state per almeno 1 titolo per sistema critico (GBA, SNES, PSX, PSP, NDS, 3DS).
2. Su Azahar `2127.1.1`: verificare che le cache shader importate vengano effettivamente riutilizzate (`transferable`/`precompiled` presenti e invariate in `ShaderDiskCache`).
3. Verificare `playTimeMs`, preferiti, layout touch/mini-screen e opzioni per-gioco (`citra_shaders_accurate_mul`).
4. Verificare `AppUpdater` e `CoreUpdater` (solo core con SHA-256 verificato).

### Fase E — Pulizia e Rollback
- **Rollback:** finché la vecchia app (`io.github.shahrukhmaniyar.arcadune`) non viene disinstallata, basta riaprirla per tornare istantaneamente allo stato pre-migrazione.
- **Pulizia:** disinstallare la vecchia app solo dopo almeno alcuni giorni di utilizzo stabile e verifica esterna del file `.kairo-backup.zip`.
- **Nota `android:allowBackup="true"`:** valutare regole `fullBackupContent` / `dataExtractionRules` per escludere cache volatili (`cores/`, `updates/`, `kairo-sfx/`) mantenendo `saves/` e `states/`.

---

## 4. Checklist tecnica pre-cutover (grep obbligatori)
- [ ] `grep -rn "shahrukhmaniyar.arcadune" .` → zero occorrenze residue non documentali
- [ ] `grep -rn "scheme=\"arcadune\"" .` → deciso se sostituire o affiancare `kairo://`
- [ ] Backup `.kairo-backup.zip` testato round-trip (JVM + dispositivo reale `SM-A336B`)
- [ ] Keystore release KAIRO configurato fuori dal repo (build `release` rifiuta firma `debug.keystore`)
- [ ] `baselineprofile` aggiornato al nuovo `applicationId`
