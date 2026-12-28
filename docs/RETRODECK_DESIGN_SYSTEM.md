# RetroDeck OS — Design System (Fase 1)

RetroDeck OS è un fork di **Arcadune** (rilasciato sotto licenza **GNU GPLv3**) progettato per trasformare uno smartphone Android (target iniziale: **Samsung Galaxy A33 5G**, 1080×2400 @ 90 Hz) in una console portatile dedicata al retrogaming ispirata all'estetica degli anni 2000 (**Nintendo DS / DS Lite / DSi, PSP XMB, GameCube, Y2K**).

## Principi grafici

1. **Identità hardware originale**: superfici smussate con bisello tridimensionale (highlight superiore-sinistro, ombra inferiore-destra), texture a linee sottili a basso costo di rendering (Canvas statico, nessuna animazione continua).
2. **Nessun asset proprietario copiato**: il logo **RetroDeck OS** è un emblema vettoriale originale disegnato via `Canvas` (`RetroDeckLogo`).
3. **Priorità orizzontale, responsive in verticale**: layout ottimizzato per controller telescopici (GameSir G8/X2/X2s, Razer Kishi, Backbone One, BSP D8, HID generici) con adattamento automatico in verticale e rispetto di notch/cutout e safe area.
4. **Leggerezza**: liste virtualizzate (`LazyVerticalGrid`), lazy loading con Coil (`size(320, 320)`), stato di sistema event-driven (zero polling per orario, batteria, Wi-Fi e controller).

## Temi ufficiali (`RetroDeckTheme.kt`)

| ID | Nome | Anno | Caratteristiche |
|---|---|---|---|
| `ICE_BLUE_2004` | **Aero Rail** *(consigliato)* | 2006 | Ice blue, bianco perla, argento chiaro, onda satinata statica e rail stile PSP/DS. Tema predefinito. |
| `ATOMIC_PURPLE_1999` | **Pearl Deck** | 2005 | Bianco perla luminoso, cornice argento e mensola giochi nitida stile DS Lite / DSi. |
| `CLASSIC_POCKET_1989` | **Glacier Slate** | 2006 | Variante fredda in acciaio blu ardesia con accenti turchesi per gioco serale su AMOLED. |

## Token centralizzati (`RetroDeckTokens`)

- **Raggi**: `RadiusSmall = 8.dp`, `RadiusMedium = 12.dp`, `RadiusLarge = 16.dp`, `RadiusPill = 999.dp`
- **Bordi**: `BorderWidth = 1.dp`, `FocusBorderWidth = 2.5.dp`
- **Spaziature**: `XS = 4.dp`, `SM = 8.dp`, `MD = 12.dp`, `LG = 16.dp`, `XL = 20.dp`
- **Barre di sistema**: `TopBarHeight = 46.dp`, `NavBarHeight = 44.dp`, `HintBarHeight = 34.dp`

## Componenti riutilizzabili (`RetroDeckComponents.kt`)

- `RetroDeckBackground`: gradiente verticale del tema + linee sottili statiche.
- `RetroDeckBevelPanel`: pannello 3D con bisello e supporto al focus controller.
- `RetroDeckBevelButton`: pulsante tattile con depressione fisica e feedback sonoro opzionale.
- `RetroDeckLogo`: emblema geometrico originale RetroDeck.
- `RetroDeckPlatformBadge`: badge piattaforma compatto in monospace (`GBA`, `SNES`, `NDS`, `PSX`, ecc.).
- `RetroDeckButtonGlyph`: suggerimenti dinamici per tasti fisici (`A`, `B`, `X`, `Y`, `L1`, `R1`, `START`).
- `RetroDeckSectionHeader`: intestazione di sezione con barra verticale d'accento.
- `RetroDeckBootSplash`: animazione di avvio breve (~1.1s), saltabile con un tocco o qualsiasi tasto.

## Effetti sonori (`RetroDeckSoundEffects.kt`)

Effetti sonori PCM originali sintetizzati in memoria (zero file audio esterni), eseguiti su thread dedicato e completamente disattivabili in **Impostazioni → Audio**:
- `TICK` (movimento focus / filtri)
- `CONFIRM` (avvio / conferma)
- `BACK` (ritorno alla Home)
- `TAB` (cambio sezione)
- `BOOT` (avvio sistema)

## Mappatura controller

| Tasto | Azione |
|---|---|
| `D-pad / Analogico sinistro` | Navigazione tra giochi, tab e controlli |
| `A` | Avvia gioco selezionato / conferma |
| `B` | Torna alla Home |
| `X` | Menu contestuale / Info gioco |
| `Y` | Apri Sala dei Trofei |
| `L1 / R1` (e `L2 / R2`) | Cambia sezione principale (Home / Importa / Trofei / Browser / Impostazioni) |
| `START` | Menu contestuale del gioco |

Lo stile dei simboli supporta le modalità **Automatico**, **Nintendo** e **Xbox / HID**.
