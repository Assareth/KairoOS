---
name: retrodeck-ui-design
description: >-
  Permanent art direction, UX principles, controller-first architecture, and Galaxy A33 5G
  Jetpack Compose performance directives for RetroDeck OS (fork of Arcadune). Always activate
  this skill alongside supporting UI/UX skills before designing, modifying, or critiquing
  any RetroDeck OS screen, component, theme, icon, or animation.
---

# RetroDeck OS — UI/UX & Art Direction Skill

This skill encodes the permanent visual, ergonomic, and technical identity of **RetroDeck OS** (native Android fork of Arcadune). It takes precedence over generic web or Material defaults whenever they conflict.

> **Important:** Web-oriented skills (`ui-ux-pro-max`, `frontend-design`, `impeccable`, `taste-skill`, `design-system`) must be consulted strictly for their **design principles** (composition, contrast, hierarchy, originality, anti-slop critique). Never introduce web frameworks, HTML/CSS, or WebView into the native Android frontend.

---

## 1. Permanent Artistic Direction

- **Core inspiration:** Nintendo DS / DS Lite / DSi and Sony PSP (XMB) reinterpreted for a modern handheld display — clean early-2000s tech nostalgia (Y2K hardware elegance), never outdated clutter.
- **Material & surface language:**
  - Crisp beveled/chamfered hardware edges with subtle top-left specular highlights and soft bottom shadows.
  - **Light, elegant, non-invasive glass** where appropriate for floating system chrome or focus overlays — never muddy over-blurred neon glassmorphism.
  - Original, cohesive icon system and vector emblem (`RetroDeckLogo`) — zero copied Nintendo or Sony proprietary assets.
- **Strict Anti-Patterns (NEVER do these):**
  - Generic Material 3 default look.
  - Admin dashboard / SaaS / B2B table aesthetics.
  - Typical AI-generated neon gradients, purple-pink glow spam, or excessive rounded bloat.
  - Oversized cards or wasteful empty chrome that shrinks game artwork.
- **Themes:** Respect and keep coherent across the entire app:
  1. `Ice Blue — 2004` (default: ice blue, brushed silver, pearl white, crisp cobalt)
  2. `Atomic Purple — 1999` (translucent violet shell, soft lavender highlights)
  3. `Classic Pocket — 1989` (warm putty bezel, olive LCD greens, crisp dark ink)

---

## 2. Gamepad-First & Handheld UX Rules

- **Landscape priority:** Design primary layouts for horizontal telescopic controllers (GameSir G8, X2/X2s, Razer Kishi, Backbone One, BSP D8, generic Android HID). Keep portrait layouts clean and responsive.
- **Covers are the protagonists:** Game box art must dominate the visual hierarchy. Metadata (platform badge, playtime, last played, save indicator, trophy compatibility) stays compact, crisp, and scannable.
- **Universal library:** All imported games appear together directly on **Home**. Never force the user to pick a console before seeing or launching their games.
- **Full non-touch navigability:**
  - Every interactive element needs an unmistakable console focus ring and smooth scroll-into-view.
  - Consistent button mapping: `A` confirm/launch, `B` back/Home, `X` info, `Y` trophies, `L1/R1` main sections, `START` context menu.
  - Dynamic button glyph hints adapting to Nintendo vs. Xbox/HID layouts.
- **Immediate intuition:** Minimal steps from boot to launching a game.

---

## 3. Native Android & Galaxy A33 5G Performance Rules

Target hardware: **Samsung Galaxy A33 5G** — Exynos 1280, Mali-G68 MP4, 6.4" Super AMOLED 1080×2400 @ up to 90 Hz, ARM64.

- **Target:** 60 FPS minimum during navigation (90 Hz when sustainable), fast cold start, low RAM footprint.
- **Mandatory Compose practices:**
  - Virtualized `LazyVerticalGrid` / `LazyRow` with stable keys.
  - Coil image downscaling + async decode + disk/memory cache.
  - Event-driven system telemetry only (zero polling loops).
  - Lightweight, short, purposeful animations — zero idle continuous animations.
  - Proper stability, `remember`, and deferred state reads to prevent unnecessary recompositions.
  - Strict edge-to-edge handling for camera cutout, safe areas, and transient immersive bars.
  - All I/O outside the main thread.
- **Do NOT touch** emulation cores, Libretro, JIT compilers, GPU drivers, or existing save compatibility during UI/UX phases.

---

## 4. Skill Orchestration Workflow

Activate supporting skills according to the specific task:

| Task | Primary Skill(s) | Role |
|---|---|---|
| Layout, tokens, typography, color balance | `ui-ux-pro-max`, `design-system` | Design system & composition |
| Creative direction & original visual identity | `frontend-design` | Art direction & originality |
| Critiquing UI & removing generic AI patterns | `impeccable` | Visual critique & polish |
| Aesthetic refinement & personality | `taste-skill` | Taste, restraint, visual craft |
| Android touch/pad usability & navigation | `mobile-design`, `edge-to-edge` | Native mobile ergonomics & safe areas |
| 60/90 Hz smoothness & recomposition audit | `jetpack-compose-performance` | Android rendering performance |
| Final coherence gate | `retrodeck-ui-design` (this skill) | Brand & handheld identity check |

### Recommended Workflow Before Shipping a Screen
1. Align on layout & tokens (`ui-ux-pro-max` + `design-system` + `retrodeck-ui-design`).
2. Shape distinctive art direction (`frontend-design` + `taste-skill`).
3. Verify Android navigation, cutouts, and gamepad ergonomics (`mobile-design` + `edge-to-edge`).
4. Implement in native Jetpack Compose and audit recomposition/scroll (`jetpack-compose-performance`).
5. Run a visual critique pass to eliminate any generic/AI-looking details (`impeccable` + `retrodeck-ui-design`).
