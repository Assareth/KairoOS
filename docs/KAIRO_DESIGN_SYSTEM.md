# KAIRO OS · Liquid Glass

[Riferimento ufficiale, JPEG originale 1568 × 882](design/KAIRO_REFERENCE.jpg).
SHA-256 `55d7e3d60966091fef8e34db5c7a09a90d5ff359564fea3c888e2832216b6806`.
È un riferimento di composizione, non uno sfondo né una fonte di copertine per l'APK.

## Geometria

Nel riferimento la barra va da y≈52 a 105, la copertina attiva da x≈55 a 322,
il pannello da x≈1017 a 1524. Il separatore del dock è a y≈716 (81%).
La cover attiva è quasi quadrata, le adiacenti sono strette (rapporto ≈0,56).
Il ritmo visivo separa tre zone: sistema, giochi, strumenti.

In Compose le fasce riservate sono 56 e 64 dp, oltre agli inset. La scheda orizzontale
usa il 37% dello spazio utile, limitato a 260–420 dp: rispetto al 32% del JPEG
si lascia spazio per tre azioni leggibili sul telefono. In verticale è sovrapposta.
Non stirare la box art per inventare una panoramica. Ridurre prima le etichette della
barra, mai aggiungere titoli per riempire un catalogo corto.

## Sorgenti e token

Percorsi relativi a `lemuroid-app/src/main/java/com/swordfish/lemuroid/app/mobile/feature/retrodeck/`.

| Ruolo | Sorgente | Valori |
|---|---|---|
| Superfici, bordo, luce | `ui/KairoGlass.kt` | `Surface` #70091E30, `SurfaceElevated` #940F2F47, bordo 1 dp, rilievo di focus 2 dp senza ombra pesante |
| Inchiostro e azioni | `KairoGlass` | `Ink` #F5FAFF, `Secondary` #BCD4E4, accento base #56CFF5, `LocalKairoAccent` dinamico |
| Tipografia | `KairoGlass` | Caption 11,5 / Action 12 / Body 14 / Heading 16 / Title 19 sp; gerarchia per peso e contrasto |
| Spazio e forma | `ui/RetroDeckTheme.kt`, `RetroDeckTokens` | 4/8/12/16/20 dp; raggi 8/14/20 dp, capsula per controlli compatti |
| Movimento | `RetroDeckMotion` | focus 150 ms, scala 1,06; pannello 260 ms; atmosfera 420 ms; sezione 240 ms |
| Struttura | `ui/RetroDeckChrome.kt`, `ui/RetroDeckComponents.kt` | barra, dock, marchio, pulsanti, splash |

Usare `Modifier.kairoGlass` sul contenitore, non su ogni riga. Le superfici
semitrasparenti si appoggiano a uno sfondo già ammorbidito; il testo resta nitido.
Gli ID dei temi salvati non cambiano. Le varianti Ocean e Indigo sono scure;
Glacier Slate conserva la base nera. Effetti ridotti usa superfici opache e
salta il fondale illustrato, le transizioni di sezione e lo splash animato.

## Atmosfera

`home/KairoAtmosphere.kt` legge `displayCoverUrl()`, inclusa la cover personalizzata.
Una nuova sorgente annulla l'effetto precedente. L'attesa di 85 ms limita il lavoro
durante la ripetizione del pad. Coil carica un'immagine ridotta; su dispatcher Default
un istogramma di 24 fasce di tonalità scarta trasparenze, neri e grigi.
Si armonizzano saturazione e luminosità, non si interrogano i titoli.
Il ricampionamento filtrato a 160 px (64 sui dispositivi segnalati low-RAM)
ammorbidisce la sola illustrazione. Una cache locale di sei fondali evita di
ripetere l'analisi. Se manca la cover resta il colore del tema. Nessun filtro
sui pixel dell'emulatore.
