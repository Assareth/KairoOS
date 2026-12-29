# Azahar — Fix persistenza OpenGL Shader Disk Cache (`2127.0-alpha3 → 2127.1.1`)

Data: **2026-12-29** · Checkpoint Git pre-fix: **`checkpoint-pre-azahar-shader-cache-fix`** (`8dbf08ad`) · Dispositivo: Samsung Galaxy A33 5G (`SM-A336B`, Android 17).
Sharp Bilinear single-pass mantenuto invariato; nessun altro componente modificato.

## 1. Causa radice individuata (disassembly ARM64 + conferma upstream)

Il core `libazahar_libretro_android.so` distribuito in Arcadune `cores-2` (SHA-256 `6c6f843f29b2800171e94f6ea834d2a0ade43d8ba7296710f1b7e8137e09450e`) era **`Azahar 2127.0-alpha3`**.

Nel disassembly di `FileUtil::IOFile::WriteImpl(void const*, size_t, size_t)` (`0x1b37d3c`):

```asm
1b37d80: bl   0x121c4f8 <rfwrite>   ; rfwrite() restituisce già byte_scritti / size (item count)
1b37d84: udiv x21, x0, x21          ; BUG: seconda divisione per size! (1 / 4 = 0)
1b37d88: cmp  x21, x19              ; 0 != 1 -> fallisce sempre quando size > 1
```

Conseguenze osservate:
- `AppendTransferableFile`: scriveva i 4 byte (`01 00 00 00`) ma riportava `0 != 1` → errore e rimozione.
- `SaveRaw` e `SaveDumpToFile`: fallivano ad ogni scrittura con `size > 1`, impedendo qualsiasi crescita oltre `4 B` (`transferable`) e `0 B` (`precompiled`).
- `LoadTransferable`: al riavvio trovava solo i `4 B` senza entry valide → `Failed to get transferable cache version ... - removing`.

È il bug upstream `azahar-emu/azahar` **PR #2914** (*"common: Fix incorrect handling of WriteImpl on libretro"*), corretto in **`2127.1` / `2127.1.1`**.

Verifica nel disassembly del binario ufficiale **`Azahar 2127.1.1`** (`0x1b77cd4`):

```asm
1b77d18: bl   0x125b5b8 <rfwrite>
1b77d1c: cmp  x0, x19               ; FIX: confronta direttamente il valore di ritorno con count
```

## 2. Correzione applicata (4 file, Sharp Bilinear intatto)

- [CoreFingerprints.kt](file:///home/ersi/ai-infra/projects/retrodeck-os/retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/core/CoreFingerprints.kt#L23-L26): aggiornato il pin SHA-256 `arm64-v8a__libazahar_libretro_android.so` a `ead9294be3b6e59d07c4aaf1403f2bc62435c719b6d129dc58c79e42ac5f8784` (`2127.1.1`).
- [CoreLibraryLocator.kt](file:///home/ersi/ai-infra/projects/retrodeck-os/retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/core/CoreLibraryLocator.kt#L39-L73): aggiunto `resolveDownloadSource(...)` per `arm64-v8a` `AZAHAR` verso la release ufficiale `2127.1.1` con SHA-256 ZIP pinned (`15d2fbd0832268f5c5ddb978b4a72394825d938e547837e0b620154936a371f0`), senza alterare `buildDownloadUrlString(...)` né i test di architettura.
- [CoreUpdaterImpl.kt](file:///home/ersi/ai-infra/projects/retrodeck-os/lemuroid-app-ext-free/src/main/java/com/swordfish/lemuroid/ext/feature/core/CoreUpdaterImpl.kt#L89-L170): download ZIP + verifica SHA-256 dello ZIP + estrazione + verifica SHA-256 del `.so`; sostituzione automatica se il binario cached non corrisponde al fingerprint.
- [GameLoader.kt](file:///home/ersi/ai-infra/projects/retrodeck-os/retrograde-app-shared/src/main/java/com/swordfish/lemuroid/lib/game/GameLoader.kt#L87-L106): al lancio di `AZAHAR` su `arm64-v8a`, aggiorna automaticamente un core cached obsoleto (con fallback offline-safe se la rete manca).

## 3. Build, test e verifica persistenza su `SM-A336B`

- `retrodeck-gradle :retrograde-app-shared:testDebugUnitTest :lemuroid-app:testFreeDynamicDebugUnitTest :lemuroid-app:assembleFreeDynamicDebug` → **PASS** (`BUILD SUCCESSFUL in 4m 5s`, exit `0`).
- Auto-upgrade al primo lancio di Mario Kart 7: **completato in 2 s**, SHA-256 su disco confermato `ead9294be3b6e59d07c4aaf1403f2bc62435c719b6d129dc58c79e42ac5f8784`.
- **Dimensione reale dei file della shader cache su disco:**

| Gioco / Title ID | Prima (`2127.0-alpha3`) | Dopo 1° run (`2127.1.1`) | Dopo riavvio (`am force-stop`) | Errori cache (`dump/raw/append/load`) |
| --- | --- | --- | --- | --- |
| **Mario Kart 7** (`0004000000030700`) | `precompiled: 0 B` · `transferable: 4 B` | `1.072.459 B` (~1.02 MB) · `480.748 B` (~469 KB) | **`1.072.459 B` · `837.116 B` (~817 KB)** | **`0 / 0 / 0 / 0`** *(prima: 68 / 80 / 80 + LoadTransferable)* |
| **Alpha Sapphire** (`000400000011C500`) | `precompiled: 0 B` · `transferable: 4 B` | `7.912.590 B` (~7.55 MB) · `497.508 B` (~486 KB) | **`10.446.332 B` (~9.96 MB) · `1.173.836 B` (~1.12 MB)** | **`0 / 0 / 0 / 0`** *(prima: 81–174 / 47–92 / 48–92 + LoadTransferable)* |

## 4. Confronto benchmark prima vs dopo (riavvio con cache preservata, 65 s)

| Run | Scena | FPS medi | 1% low (mean / p99) | FT p99 / p99.9 / max (ms) | Stutter >100 ms | CPU (1c) mean | BIG / G3D max (°C) | Audio underrun | Errori shader | SF 60↔90 Hz |
| --- | --- | ---: | ---: | --- | ---: | ---: | --- | ---: | --- | ---: |
| **MK7 Baseline** (`warm_relaunch_toad_65s`) | Toad Circuit | 52.09 | 10.03 / 22.42 | 44.60 / 105.83 / **1293.50** | 6 | 198.3% | 56 / 49 | 4 | **68/80/80** | 112 |
| **MK7 Fix** (`mk7_fixed_toad_cold_65s`) | Menu GP demo 3D Luigi | **55.14** | **25.51 / 29.87** | **33.48 / 44.61 / 44.63** | **0** | 198.1% | **51 / 45** | **0** | **0/0/0** | 89 |
| **MK7 Fix Relaunch** (`mk7_fixed_toad_relaunch_65s`) | Menu GP demo 3D Luigi | **54.39** | **18.04 / 29.87** | **33.48 / 66.91 / 245.32** | **2** | **181.0%** | **55 / 48** | 4 | **0/0/0** | 93 |
| **AS Baseline** (`as_relaunch_65s`) | Boot + intro 3D | 36.70 | 1.10 / 29.81 | 33.55 / 3050.50 / **9556.48** | 6 | 184.9% | 65 / 49 | 7 | **81/47/48** | 66 |
| **AS Sharp pre-fix** (`as_sharp_relaunch_65s`) | Boot + Albanova | 22.44 | 0.40 / 22.42 | 44.60 / 5156.72 / **8820.53** | 14 | 211.9% | 64 / 53 | 10 | **174/92/92** | 79 |
| **AS Fix Cold** (`as_fixed_cold_65s`) | Boot + intro 3D | 28.20 | 0.58 / 22.42 | 44.60 / 4584.07 / 5921.24 | 11 | 209.4% | 66 / 53 | 8 | **0/0/0** | 56 |
| **AS Fix Relaunch** (`as_fixed_relaunch_verified_65s`) | Boot + intro 3D (Rocco) | **47.89** | **3.59 / 29.68** | **33.69 / 524.48 / 3033.10** | 10 | **171.9%** | **61 / 50** | **6** | **0/0/0** | 91 |

### Note oneste / residue
- **Primi 30 s di riavvio Alpha Sapphire** (shader già in cache): `1.583` frame in `30.1 s` = **`52.6 FPS`** stabili (`BIG 50–52 °C`, `G3D 46–47 °C`); gli stutter successivi (`t=32–42 s`, max `3033 ms`) corrispondono solo a **nuovi** shader mai visti prima (cache cresciuta da `7.55 → 9.96 MB` precompilata e `486 KB → 1.12 MB` trasferibile, ora salvati per sempre su disco).
- In `mk7_fixed_toad_*` il gioco si è fermato sul menu *Grand Prix* con demo 3D di Luigi anziché sulla griglia di partenza del Circuito di Toad: la verifica degli errori (`0/0/0`) e della crescita/persistenza su disco (`1.02 MB` / `817 KB`) è comunque inequivocabile.
- Un run intermedio (`as_fixed_relaunch_65s`) aveva rilanciato per errore MK7 ed è stato **escluso/rimosso** da `raw/`.
- Il **judder costante `11.2 / 33.5 ms`** (`SurfaceFlinger` `60↔90 Hz`, `56–110` switch/min) resta ancora intatto ed è il prossimo componente ideale da isolare e misurare.
- Dati grezzi: [raw/](file:///home/ersi/ai-infra/projects/retrodeck-os/docs/benchmarks/azahar-cache-fix-2026-12-29/raw)
