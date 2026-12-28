# RetroDeck OS — Guida alle Skill UI/UX Installate

Tutte le skill di progetto sono installate a livello di workspace in:
`.agents/skills/<nome-skill>/SKILL.md`

Antigravity rileva automaticamente queste skill tramite *progressive disclosure* (carica solo `name` e `description` nel contesto finché non servono, mantenendo basso il consumo di token).

## Inventario delle Skill

| Skill | Provenienza | Versione / Commit | Percorso | Scopo nel progetto |
|---|---|---|---|---|
| `retrodeck-ui-design` | Custom (locale) | `1.0.0` | `.agents/skills/retrodeck-ui-design/` | Direttive artistiche permanenti, estetica DS/PSP Y2K, gamepad-first e target Galaxy A33 5G |
| `ui-ux-pro-max` | [nextlevelbuilder/ui-ux-pro-max-skill](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill) | `336a501` | `.agents/skills/ui-ux-pro-max/` | Design system, composizione, tipografia, accessibilità |
| `design-system` | [nextlevelbuilder/ui-ux-pro-max-skill](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill) | `1.0.0` (`336a501`) | `.agents/skills/design-system/` | Architettura token 3 livelli (primitive → semantic → component) |
| `impeccable` | [pbakaus/impeccable](https://github.com/pbakaus/impeccable) | `4.13.22` (`5b8a57f`) | `.agents/skills/impeccable/` | Revisione critica, polish e rimozione estetica AI |
| `mobile-design` | [vudovn/ag-kit](https://github.com/vudovn/ag-kit) | `549ba3d` | `.agents/skills/mobile-design/` | Usabilità mobile Android, navigazione, ergonomics |
| `frontend-design` | [anthropics/skills](https://github.com/anthropics/skills) | `719bc4d` | `.agents/skills/frontend-design/` | Direzione artistica e originalità |
| `taste-skill` | [Leonxlnx/taste-skill](https://github.com/Leonxlnx/taste-skill) | `033b4aa` *(adattata)* | `.agents/skills/taste-skill/` | Qualità estetica, gusto e personalità |
| `jetpack-compose-performance` | [android/skills](https://github.com/android/skills) *(Google LLC)* | `2026-12-02` | `.agents/skills/jetpack-compose-performance/` | Riduzione ricomposizioni, frame stability 60/90 Hz, lazy lists |
| `edge-to-edge` | [android/skills](https://github.com/android/skills) *(Google LLC)* | `2026-08-24` | `.agents/skills/edge-to-edge/` | Cutout/notch, safe area e barre di sistema Android |

## Adattamenti e compatibilità

- **`taste-skill`**: il file originale conteneva un blocco `hooks: Stop` specifico per Claude Code (bash script `gate.mjs`) e centinaia di demo web Three.js/canvas non rilevanti per Android. Sono stati installati solo `SKILL.md` (ripulito dal blocco `hooks:` e con `name: taste-skill`) e le relative reference markdown.
- **Skill web (`ui-ux-pro-max`, `frontend-design`, `impeccable`, `taste-skill`, `design-system`)**: vanno usate esclusivamente per i **principi di progettazione**, mai per introdurre tecnologie web nel frontend Android Compose.
- **Nessuna duplicazione / conflitto**: nessuna skill pre-esistente in `C:\Users\ersi\.agents\skills` è stata sovrascritta.

## Come richiamarle nelle sessioni successive

Quando apri il workspace `C:\Users\ersi\.gemini\antigravity\scratch\RetroDeck-OS` in Antigravity, basta chiedere esplicitamente oppure descrivere il compito:

- *"Usa `retrodeck-ui-design` e `impeccable` per fare una critique della schermata Home di RetroDeck OS."*
- *"Usa `ui-ux-pro-max` e `design-system` per rifinire i token del tema Ice Blue 2004."*
- *"Usa `jetpack-compose-performance` per auditare le ricomposizioni di `RetroDeckHomeScreen.kt`."*
- *"Usa `frontend-design` e `taste-skill` per riprogettare lo splash di avvio in chiave PSP/DS moderna."*
- *"Usa `mobile-design` e `edge-to-edge` per migliorare la gestione del notch in orizzontale su Galaxy A33 5G."*
