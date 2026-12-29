# RetroDeck OS — Guida Shortcut Controller & Virtual Stylus

## 1. Cambio Rapido Layout Nintendo DS / 3DS (Multi-Click Engine)

Il motore `RetroDeckShortcutEngine` riconosce sequenze di click rapidi e pressione prolungata su un pulsante rimappabile del controller (o su una combinazione alternativa a 2 tasti), filtrando automaticamente gli eventi di `key repeat` e impedendo qualsiasi conflitto con i pulsanti del gioco.

| Input sul Trigger | Azione Immediata | Note Tecniche |
|---|---|---|
| **1 click** | **Layout 1 — Floating Right** | Schermo principale fullscreen + touch flottante in alto a destra (29% larghezza) |
| **2 click** | **Layout 2 — Floating Left** | Schermo principale fullscreen + touch flottante in alto a sinistra |
| **3 click** | **Layout 3 — Dual Split** | Due schermi affiancati orizzontalmente (50/50 di default, proporzioni 4:3) |
| **4 click** | **Layout 4 — Screen Swap** | Commit immediato al rilascio del 4° click (0 ms attesa extra): touch fullscreen + top flottante |
| **Pressione lunga** | **Editor Mini-Schermo / Menu Personalizzazione** | Scatta automaticamente al raggiungimento della soglia (`550 ms` default); il rilascio non genera falsi click |

### Finestra temporale configurabile

- **Finestra multi-click:** default `320 ms` (configurabile tra `180 ms` e `550 ms` nel Quick Menu → *Controller & Stylus*).
  - Valori più bassi (`200–260 ms`) riducono la latenza percepita sul singolo click.
  - Valori intorno a `300–360 ms` offrono il miglior compromesso su controller telescopici per distinguere affidabilmente 2, 3 e 4 click consecutivi.
- **Soglia pressione lunga:** default `550 ms` (configurabile `350–1000 ms`).

### Compatibilità GameSir X5 Lite e combinazioni alternative

Su Android, alcuni pulsanti hardware speciali dei controller USB-C (come il tasto `M`, Screenshot o Home del **GameSir X5 Lite**) possono essere intercettati dal firmware del controller o dal sistema operativo (Samsung One UI / Android 16 AOSP) prima di raggiungere l'app.

Per questo RetroDeck OS adotta una strategia sicura su 3 livelli:
1. **Trigger predefinito garantito:** `L2 / LT` (`KEYCODE_BUTTON_L2`) — non utilizzato dai giochi Nintendo DS nativi ed esposto in modo affidabile come evento HID/XInput su GameSir X5 Lite, G8, X2/X2s, Razer Kishi, Backbone One, Xbox e PlayStation.
2. **Cattura live dal Quick Menu:** in *Quick Menu → Controller & Stylus → Cattura pulsante* è possibile premere qualunque tasto fisico sul GameSir X5 Lite per verificare in tempo reale quale `KeyEvent` Android riceve effettivamente e assegnarlo come trigger.
3. **Combinazioni alternative a 2 pulsanti:** selezionabili con un tap (`Select + R1`, `Select + L1`, `L1 + R1`, `L3 + R1`) per console che utilizzano tutti i grilletti.
4. **Pulsante touch opzionale:** pillola `LAYOUT` discreta e opzionale sullo schermo, disattivabile in qualsiasi momento.

### Navigazione Quick Menu da Controller

- `Home / Mode` o combo `L3 + R3` / `Select + Start` (o Back): apre/chiude il **Quick Menu** leggero.
- `L1 / R1`: cambia scheda (*Partita* / *Video & DS* / *Controller & Stylus*).
- `D-Pad / Stick SX`: sposta il focus.
- `A`: conferma / attiva.
- `B`: chiude e riprende la partita senza ricreare il core.

---

## 2. Virtual Stylus (Nintendo DS & Nintendo 3DS)

Il **Virtual Stylus** (`RetroDeckVirtualStylus`) consente di interagire con lo schermo touch di DS e 3DS senza staccare le mani dal controller telescopico.

### Controlli e parametri configurabili

| Parametro | Valore Default | Intervallo | Funzione |
|---|---|---|---|
| **Abilitazione** | Disattivo | ON / OFF | Attivabile per Globale, Console o Singolo Gioco |
| **Movimento cursore** | Analogico Destro (`AXIS_Z`/`AXIS_RZ`) | Continuo | Sposta il cursore nello spazio normalizzato `[0..1, 0..1]` dello schermo touch |
| **Sensibilità** | `1.25x` | `0.30x – 3.00x` | Velocità di attraversamento dello schermo |
| **Dead Zone** | `15%` | `4% – 40%` | Rescaling radiale continuo dal bordo della dead zone per eliminare drift |
| **Accelerazione** | Attiva | ON / OFF | Curva ibrida (35% lineare per micro-precisione + 65% quadratica per attraversamenti rapidi) |
| **Pulsante Tocco / Drag** | `R3` (`KEYCODE_BUTTON_THUMBR`) | Rimappabile (`R3`, `R2`, `L3`, o Cattura live) | Tocco singolo, pressione prolungata e trascinamento continuo |
| **Auto-hide cursore** | `2500 ms` | `0 – 15000 ms` | Nasconde automaticamente il reticolo quando inattivo; riappare al minimo movimento |

### Precisione delle coordinate & coesistenza col touch fisico

- Il cursore lavora nello spazio normalizzato `(u, v) ∈ [0..1]²` dello **schermo touch attivo** e proietta direttamente nelle coordinate UV native del framebuffer core tramite `LibretroDroid.onMotionEvent(0, MOTION_SOURCE_POINTER, coreU, coreV)`.
- Questo garantisce precisione sub-pixel identica in **tutti e 4 i layout** (`Floating Right`, `Floating Left`, `Dual Split`, `Screen Swap`), con qualsiasi dimensione del mini-schermo (`15%–50%`), posizione trascinata, proporzione (`4:3`, `1:1`, `16:10`, `16:9`) e modalità video (`Original`, `Fill`, `Stretch`).
- **Coesistenza col touch fisico:** toccare direttamente lo schermo con il dito sospende immediatamente l'emissione del Virtual Stylus fino al rilascio del dito, evitando qualunque conflitto tra i due puntatori.
- **Overhead a riposo:** il ticker `withFrameNanos` si sospende automaticamente quando lo stick è centrato e il cursore è nascosto (**0% CPU e 0 ricomposizioni Compose** a riposo).
