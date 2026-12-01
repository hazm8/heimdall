# Heimdall Design System

> **"Heimdall is the watchman of the gods, and sits there by heaven's end to guard the bridge from the Hill-Giants. He needs less sleep than a bird; he sees equally well night and day a hundred leagues about him, and hears grass grow on the earth and wool on sheep, and everything that makes a louder sound."**
> — *Grímnismál 13*

A mythologically-grounded UI design system for the **AYN Thor** dual-screen Android companion app that monitors **Hermes** agent sessions through the **Bifrost** security proxy.

---

## 📖 Philosophy

Every design decision traces back to Norse mythology:

| Concept | Mythological Root | UI Manifestation |
|---------|-------------------|------------------|
| **Heimdall** (Watchman) | White god, golden teeth, keen senses, Gjallarhorn | **Top Screen (Himinbjörg)**: Dashboard, vigilance, clarity, status oversight |
| **Bifrost** (Rainbow Bridge) | Three-colored burning bridge, trembles, connects realms | **Bottom Screen (Bifrost)**: Action deck, transitions, execution, crossing |
| **Gjallarhorn** | Horn heard in all worlds, signals Ragnarök | **Pulse animation**: Working/Waiting states, attention signals |
| **Hofund** (Sword) | "Head" — decisive, guardian's weapon | **Approve action**: Sword icon, fire color, decisive |
| **Shield** | Defense, guard at rest | **Done/Deny**: Harmony green / Ember red |
| **Gulltoppr** (Horse) | Golden-maned, rides the bridge | **Navigation**: Horse icon, aether color, transit |

---

## 🎨 Color System

### Core Palette (Semantic Tokens)

```kotlin
// Watchtower (Top Screen)
HEIMDALL_WHITE       #FFFFFF  // Pure vigilance
HEIMDALL_PEARL       #F5F0E8   // Elevated surfaces
HEIMDALL_GOLD        #F2D42E   // Golden teeth, brand, active
HEIMDALL_ICE         #A8CCE6   // Night vision, calm clarity

// Bridge (Bottom Screen)
BIFROST_FIRE         #F25C2E   // Burning fire — PRIMARY ACTION
BIFROST_AETHER       #2EB8E8   // Water/air — navigation, transit
BIFROST_VOID         #2D1B4D   // Mystery, depth, night mode base

// Threshold (Crossing)
THRESHOLD_PULSE      #F55A5A   // Gjallarhorn — Working/Waiting
THRESHOLD_HARMONY    #5FD8A8   // Done — All clear
THRESHOLD_GLINT      #E6C800   // Focus rings, active indicators
```

### Session Status → Color Mapping (Non-Negotiable)

| Status | Color | Icon | Meaning |
|--------|-------|------|---------|
| **Idle** | `HEIMDALL_ICE` | Eye open | Calm vigilance |
| **Working** | `THRESHOLD_PULSE` | Horn sounding | Gjallarhorn active |
| **Waiting** | `THRESHOLD_PULSE` | Horn raised | Awaiting approval |
| **Done** | `THRESHOLD_HARMONY` | Shield at rest | Harmony restored |
| **Error** | `BIFROST_EMBER` | Bridge broken | Catastrophic failure |

> **Rule**: Never convey status by color alone — always icon + label + color.

---

## 📐 Typography

| Role | Font | Use Case |
|------|------|----------|
| **Display** | IBM Plex Serif | Project names, Session titles (Rígr's named things) |
| **UI/Body** | IBM Plex Sans | All interface text, labels, reading |
| **Mono** | IBM Plex Mono | Session IDs, tokens, timestamps, code |

Scale: 4px baseline grid, 11sp–32sp, weights fixed per style.

---

## ⚡ Motion Language

| Principle | Duration | Easing | Mythological Basis |
|-----------|----------|--------|-------------------|
| **Vigilant Stillness** | 0ms default | — | Heimdall needs less sleep than a bird |
| **Instant Snap** | 80ms | `cubic(0.4, 0, 0.2, 1)` | Sees 100 leagues instantly |
| **Sustained Pulse** | 2000ms loop | Symmetric | Gjallarhorn heard in all worlds |
| **Deliberate Crossing** | 250-300ms | `cubic(0.25, 0.46, 0.45, 0.94)` | Gods ride Bifrost daily |
| **Shimmer, Don't Shake** | 8000ms loop | Linear | *Bifröst* = swaying path |
| **Fragile Beauty** | 150ms | `cubic(0.55, 0.06, 0.68, 0.19)` | Bridge breaks at Ragnarök |

---

## 📱 Dual-Screen Choreography

```
┌─────────────────────────────────────┐
│        TOP SCREEN (1920px)          │  ← HIMINBJORG
│  ┌─────────────────────────────┐    │     Watchtower
│  │  Project • Device • Time    │    │     Oversight
│  ├─────────────────────────────┤    │     Calm clarity
│  │  Session Cards (scroll)     │    │     Ice/Gold palette
│  │  ▸ Focus Mode expands       │    │
│  └─────────────────────────────┘    │
├─────────────────────────────────────┤  ← HINGE (12dp dead zone)
│       BOTTOM SCREEN (1920px)        │  ← BIFROST
│  ┌─────────────────────────────┐    │     Rainbow Bridge
│  │  BIFROST • 3 actions waiting│    │     Action & transit
│  ├─────────────────────────────┤    │     Fire/Aether/Void
│  │  Action Cards (expandable)  │    │     Three-band gradient
│  ├─────────────────────────────┤    │
│  │ ⚔ Approve  📝 Prompt 🧭 Nav │    │     Persistent nav
│  │ 🛡 Deny     ⋯ More          │    │
│  └─────────────────────────────┘    │
└─────────────────────────────────────┘
```

### Cross-Screen Flow

```mermaid
sequenceDiagram
    participant Top as Himinbjörg (Top)
    participant Bottom as Bifrost (Bottom)
    participant Hermes as Hermes via Bifrost

    Top->>Top: Session shows WAITING (pulsing horn)
    User->>Top: Tap "Focus" on session
    Top->>Bottom: Slide transition (300ms easeOutCubic)
    Bottom->>Bottom: Action card expands, approval prominent
    User->>Bottom: Tap ⚔ Approve (Sword Hofund)
    Bottom->>Hermes: POST /approval/grant
    Hermes->>Bottom: Session → WORKING
    Bottom->>Bottom: Pulse continues, icon morphs
    Bottom->>Top: Auto-return after 2s (slide down 250ms)
    Top->>Top: Session highlights → DONE (harmony)
```

---

## 🧩 Component Library

| Component | Screen | Purpose |
|-----------|--------|---------|
| `SessionCard` | Top | Compact session overview, status pulse |
| `FocusModePanel` | Top | Expanded conversation, tool output, actions |
| `ActionDeckCard` | Bottom | Expandable action (approval, prompt, tool output) |
| `BottomNavigationBar` | Bottom | Persistent: Approve, Prompt, Navigate, Deny |
| `StatusBadge` | Both | Reusable status pill |
| `ActionButton` | Both | Styled buttons: Primary, Approve, Deny, Prompt, Navigate |

---

## 🌙 Night Mode

Inverts the mythology: **The Long Watch**

- Base: `BIFROST_VOID` (deep void)
- Gold → Lantern gold (warmer)
- Fire burns brighter
- Ice → Harmony (success readable on dark)
- Shadows invert: void umbra, gold penumbra (moonlight on gold)

Triggers: System setting OR explicit toggle OR ambient light < 50 lux.

---

## ♿ Accessibility

| Requirement | Implementation |
|-------------|----------------|
| **Contrast** | AAA for all text (15:1 on light, 14:1 on dark) |
| **Focus Indicators** | 3:1 minimum, `THRESHOLD_GLINT` ring |
| **Reduce Motion** | Pulses stop, transitions instant, shimmer disabled |
| **Touch Targets** | ≥ 48×48dp, hinge gap respected |
| **Color Blindness** | Status never color-only; CVD-tested palette |
| **Screen Readers** | Session status announced: "Working", "Waiting for approval", "Done", "Error" |

---

## 📁 File Structure

```
docs/design-system/
├── HEIMDALL_DESIGN_SYSTEM.md    # Complete specification (this file's source)
├── ICON_SPEC.md                 # VectorDrawable specifications
└── TOKENS.json                  # Style Dictionary compatible tokens

app/src/main/java/com/hazm8/heimdall/ui/
├── theme/
│   ├── HeimdallTokens.kt        # All design tokens (colors, type, spacing, motion)
│   └── HeimdallTheme.kt         # Material3 theme entry point + previews
├── components/
│   └── SessionCard.kt           # SessionCard, FocusModePanel, ActionDeckCard, etc.
├── screens/
│   └── DualScreenLayout.kt      # HiminbjorgScreen, BifrostScreen, orchestrator
└── visuals/
    └── BifrostVisuals.kt        # Animated gradients, Gjallarhorn pulse, transitions
```

---

## 🚀 Implementation Checklist

### Colors & Tokens
- [ ] `HeimdallTokens.kt` — All semantic color tokens defined
- [ ] `HeimdallTheme.kt` — Material3 `ColorScheme` mapping complete
- [ ] Light & dark `ColorScheme` factories
- [ ] Night mode token overrides
- [ ] CompositionLocals for token access

### Components
- [ ] `SessionCard` — Compact + focus states
- [ ] `FocusModePanel` — Conversation view
- [ ] `ActionDeckCard` — Expandable with tool output preview
- [ ] `BottomNavigationBar` — 5 persistent actions
- [ ] `StatusBadge` — Reusable
- [ ] `ActionButton` — 8 style variants

### Screens
- [ ] `HiminbjorgScreen` — Dashboard + Focus Mode
- [ ] `BifrostScreen` — Action Deck + gradient background
- [ ] `HeimdallDualScreen` — Orchestrator with hinge awareness

### Visual Effects
- [ ] `BifrostBackground` — Three-band animated gradient
- [ ] `HiminbjorgBackground` — Cliff strata gradient
- [ ] `GjallarhornPulse` — 2s symmetric loop
- [ ] `BridgeCrossingTransition` — 300ms/250ms screen choreography

### Icons (VectorDrawable)
- [ ] Heimdall family: Eye, Ear, Horn (3 states), Sword, Shield (2), Horse, Tower, Runes
- [ ] Bifrost family: Bridge arc, Crossing, Broken, Three-bands, Flame ward, Nine worlds
- [ ] Session family: Circle, Subagent, Approval, Tool running/complete
- [ ] Device family: Thor, Proxy, Pairing states
- [ ] Pulse interpolator XML
- [ ] AnimatedVectorDrawable for pulsing icons

### Quality Gates
- [ ] `./gradlew check` passes (format, detekt, lint, tests, architecture)
- [ ] No pure `#000`/`#FFF` — all semantic tokens
- [ ] Gold only for brand/active/Gjallarhorn
- [ ] Fire only for primary actions/approval/error
- [ ] Three-band gradient only on bottom screen background
- [ ] Void only on bottom/night/overlays
- [ ] Session status colors map exactly to spec
- [ ] All icons from mythological set
- [ ] Motion respects `reduceMotion`
- [ ] Contrast ratios AAA/AA met
- [ ] Touch targets ≥ 48dp, hinge gap clear
- [ ] Night mode complete
- [ ] Dual-screen flow tested on Thor/emulator

---

## 🔮 Future Extensions (Mythologically Speculative)

| Feature | Mythological Basis | Design Implication |
|---------|-------------------|-------------------|
| **Nine Worlds Project Switcher** | Bifrost connects all nine realms | Radial menu, Yggdrasil center |
| **Gjallarhorn Audio** | Horn heard in all worlds | Spatial audio cue on Thor |
| **Rígr's Classes** | Heimdall fathered human classes | User personas → permission tiers |
| **Himinbjörg Mead Hall** | Watchman drinks mead in hall | "Break mode" — session replay |
| **Loki's Trickery** | Foe of Loki, mutual slaying | Error state personality |
| **Gulltoppr Transit** | Golden horse rides bridge | Screen transition: horse gallop |

---

## 📜 License & Attribution

Design System v0.1 — Forged at Himinbjörg, tested on Bifrost, approved by the Watchman.

**Mythological Sources:**
- *Grímnismál* (Poetic Edda)
- *Gylfaginning* (Prose Edda, Snorri Sturluson)
- *Heimdalargaldr* (lost poem, fragments in Snorri)

**Typefaces:** IBM Plex family (SIL Open Font License)

**Icons:** Custom VectorDrawable, mythologically derived

---

*Next: VectorDrawable production, Thor device validation, accessibility audit, performance profiling.*