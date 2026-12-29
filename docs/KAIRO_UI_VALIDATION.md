# KAIRO OS · Validazione

## Riproduzione

- Checkpoint precedente alla migrazione: `refs/checkpoints/kairo-before-20261229-103942`
  (`285622945c94b7bfef448b0c3424fadbe94391f5`). Creato da indice separato: non è
  un commit del branch. Il riferimento [originale](design/KAIRO_REFERENCE.jpg)
  è esterno all'APK.
- `retrodeck-gradle :lemuroid-app:assembleFreeDynamicDebug :lemuroid-app:testFreeDynamicDebugUnitTest :retrograde-app-shared:testDebugUnitTest`
- Verificare i report XML delle due varianti e il package effettivo dell'APK.
  Il nome del file di build può ancora contenere `Arcadune`: il nome visualizzato
  è una risorsa, non un nuovo application ID.
- S26: selezionare il trasporto ADB verificando modello e blocco, acquisire
  `retrodeck-device-lock`, verificare che nessuna partita sia attiva, aggiornare
  con `install -r` senza cancellare dati. Sul Galaxy A33 usare solo `retrodeck-adb`.
  Controllare il foreground prima degli input e delle catture, ripristinare la
  rotazione e rilasciare il lock anche in caso di errore.

## Criteri

1. Confrontare barra, gerarchia, proporzioni, dock e pannello con il JPEG.
   Provare portrait, landscape, ritorno dalla scheda e da una destinazione.
2. Separare tap, D-pad simulato e pad fisico. Provare cambio rapido, diagonali,
   A/B, X/START, spalle, disconnessione, ritorno al titolo e ricerca con tastiera.
3. Verificare libreria vuota, dati mancanti, scansione, preferiti, schermate
   secondarie, stato della rete e foto mancanti. Non pubblicare schermate
   contenenti dati di accesso, elenco app o foto personali.
4. Su dati di prova autorizzati avviare esplicitamente con **Gioca**, esercitare
   pausa, salvataggi, editor e Dual Screen. I test JVM del motore non equivalgono
   a una sessione di emulazione su hardware.
5. Misurare Home → Impostazioni → Back: riscaldamento, cinque cicli, azzerare
   `gfxinfo` prima di ogni ciclo. Confrontare mediane e frame classificati janky.
   `dumpsys meminfo` fornisce istantanee PSS, non prova un picco o un leak.
   La variante debug non certifica 60, 90 o 120 FPS.

## Evidenze iniziali

- Prima dell'implementazione `*KairoSelectionTest` non compilava per l'assenza
  di `KairoSelection`. La prima integrazione ha segnalato un import mancante e
  uno scope Compose errato per `maxHeight`; nessun test eseguito in quei due tentativi.
- La revisione del percorso launcher ha confermato il controllo dell'ID in scheda.
  Interventi successivi: disabilitare i singoli comandi della barra e del dock
  in modalità pannello, rendere non focalizzabile lo scrim, isolare la foto in
  una finestra, serializzare gli aggiornamenti di rete sul main thread e usare
  un `CompositionLocal` dinamico per l'accento.
- Baseline Index installata su S26, SHA-256 `b79d75a5…3e972d44` coincidente con
  la copia conservata. [Home](screenshots/arcadune-index/home-aero.png) e
  [campioni](screenshots/arcadune-index/gfxinfo.txt) della serie **after2**:
  196 frame, 19 janky, mediana 10,26%, p95 mediano 65 ms. La rilevazione di memoria
  successiva non ha confermato il foreground: non usarla come baseline comparabile.
