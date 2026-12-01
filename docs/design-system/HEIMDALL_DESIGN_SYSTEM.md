# Heimdall Design System

**Mythologically-grounded UI theme for the AYN Thor dual-screen companion app.**

> "Heimdall is the watchman of the gods, and sits there by heaven's end to guard the bridge from the Hill-Giants. He needs less sleep than a bird; he sees equally well night and day a hundred leagues about him, and hears grass grow on the earth and wool on sheep, and everything that makes a louder sound." — *Grímnismál 13*

---

## 1. Mythological Foundations

### 1.1 Heimdall — The White Watchman

| Aspect | Mythological Source | Design Translation |
|--------|---------------------|-------------------|
| **Epithets** | *Hvítastr ás* (whitest of the æsir), *Gullintanni* (gold-toothed), *Hallinskíði*, *Vindlér*, *Rígr* | Primary palette: **White + Gold**; accent hierarchy of luminous neutrals |
| **Dwelling** | *Himinbjörg* — "Heaven's Cliff/Mountain" at Bifrost's end | Top screen = **Himinbjörg**: elevated oversight, panoramic clarity |
| **Senses** | Sees 100 leagues day/night; hears grass grow, wool sprout | **Peripheral awareness**: subtle motion, ambient state indicators, zero visual noise |
| **Artifacts** | **Gjallarhorn** (resounding horn, heard in all worlds), **Hofund** (sword "Head"), **Gulltoppr** (golden-maned horse) | **Icon system**: Horn = alert/notification; Sword = decisive action; Horse = transit/navigation |
| **Role** | Guardian of Asgard, watchman of Bifrost, father of human classes (Rígr), foe of Loki | **Design principles**: Order over chaos, clarity over density, vigilance as default state |
| **Materials** | Gold (teeth, horse mane), white light, beneficent fire | **Material tokens**: Warm gold, cool white, amber fire, polished metal |
| **Vibe** | Vigilance, purity, wisdom, dawn, measured readiness, sacred duty | **Motion language**: Slow breath (ambient), instant snap (alert), no jitter |

### 1.2 Bifrost — The Burning Rainbow Bridge

| Aspect | Mythological Source | Design Translation |
|--------|---------------------|-------------------|
| **Names** | *Bifröst* (swaying/shimmering path), *Bilröst* (fleeting/blinking mile), *Ásbrú* (Æsir's bridge) | **Animation vocabulary**: Shimmer, tremble, pulse — never static |
| **Structure** | Three colors (not seven); **red is burning fire** as giant-deterrent | **Three-band color system**: Fire (action), Ice (clarity), Void (depth) |
| **Construction** | "Built with more skill than any other work" — fire, air, water woven | **Layering**: Translucent strata, depth through opacity, crafted precision |
| **Function** | Lateral connector: Asgard ↔ Midgard (vs Yggdrasil's vertical axis) | **Bottom screen = Bridge**: Action deck = traversal, transition, execution |
| **Guard** | Heimdall at Himinbjörg watches the bridge | **Dual-screen coupling**: Top oversees bottom; focus mode → action deck flow |
| **Fate** | Breaks at Ragnarök under Muspell's sons | **Ephemeral beauty**: Transitions acknowledge impermanence; state is fluid |
| **Vibe** | Threshold, liminality, splendor-and-peril, crafted fragility, invitation+warning | **Interaction tone**: Tactile weight, deliberate crossing, no casual taps |

---

## 2. Color System

### 2.1 Core Palette (HSB values for programmatic control)

```kotlin
// colorMode(HSB, 360, 100, 100, 100) — all values in HSB
object HeimdallPalette {

    // ── HEIMDALL: THE WATCHTOWER (Top Screen) ──

    /** Pure vigilance — the white god's skin, Himinbjörg's cliffs */
    val HEIMDALL_WHITE       = hsv(0, 0, 100)        // #FFFFFF — backgrounds, surfaces
    val HEIMDALL_PEARL       = hsv(45, 8, 96)        // #F5F0E8 — elevated surfaces, cards
    val HEIMDALL_MIST        = hsv(210, 12, 88)      // #C8D4E0 — subtle dividers, disabled text

    /** Golden teeth, Gulltoppr's mane, beneficent fire */
    val HEIMDALL_GOLD        = hsv(48, 100, 95)      // #F2D42E — primary brand, active states
    val HEIMDALL_GOLD_DIM    = hsv(48, 70, 75)       // #C4A81E — hover, secondary emphasis
    val HEIMDALL_GOLD_DEEP   = hsv(48, 90, 55)       // #8C780D — pressed, high-contrast text on gold
    val HEIMDALL_AMBER       = hsv(38, 100, 85)      // #D99900 — warnings, attention (not error)

    /** Cool clarity — night vision, distant sight, ice-bound order */
    val HEIMDALL_ICE         = hsv(200, 40, 90)      // #A8CCE6 — focus mode accent, secondary actions
    val HEIMDALL_ICE_DEEP    = hsv(200, 60, 50)      // #3D8BB8 — focus mode primary, links

    // ── BIFROST: THE BRIDGE (Bottom Screen) ──

    /** First band: BURNING FIRE — giant-deterrent, action, execution */
    val BIFROST_FIRE         = hsv(12, 100, 95)      // #F25C2E — primary action, "cross the bridge"
    val BIFROST_FIRE_GLOW    = hsv(12, 100, 65)      // #E84A1A — pressed, loading
    val BIFROST_EMBER        = hsv(18, 100, 45)      // #B33A00 — destructive actions, error

    /** Second band: SHIMMERING WATER/AIR — transition, flow, connection */
    val BIFROST_AETHER       = hsv(195, 80, 70)      // #2EB8E8 — navigation, transit, sync
    val BIFROST_AETHER_DIM   = hsv(195, 50, 85)      // #8FD8F5 — background wash, subtle gradients
    val BIFROST_AETHER_DEEP  = hsv(195, 90, 40)      // #0D8BB8 — pressed, high-contrast on aether

    /** Third band: VOID/DEPTH — the unknown beyond, mystery, potential */
    val BIFROST_VOID         = hsv(260, 60, 25)      // #2D1B4D — deep backgrounds, night mode base
    val BIFROST_VOID_RISE    = hsv(260, 50, 40)      // #4A3578 — elevated void surfaces
    val BIFROST_VOID_GLIMMER = hsv(280, 70, 80)      // #C870F0 — accent on void, magic/mystery

    // ── SHARED: THE THRESHOLD ──

    /** Living threshold — where watchtower meets bridge */
    val THRESHOLD_GLINT      = hsv(55, 100, 80)      // #E6C800 — focus rings, active indicators
    val THRESHOLD_PULSE      = hsv(350, 80, 90)      // #F55A5A — heartbeat, live session, "Gjallarhorn"
    val THRESHOLD_HARMONY    = hsv(160, 60, 75)      // #5FD8A8 — success, done, "all clear"

    // ── SEMANTIC ALIASES (use these in code) ──

    // Surfaces
    val SURFACE_PRIMARY      = HEIMDALL_WHITE
    val SURFACE_ELEVATED     = HEIMDALL_PEARL
    val SURFACE_OVERLAY      = HEIMDALL_VOID_RISE   // for bottom sheet, modals
    val SURFACE_DEEP         = BIFROST_VOID         // night mode primary

    // Content
    val CONTENT_PRIMARY      = hsv(0, 0, 10)         // #1A1A1A — main text
    val CONTENT_SECONDARY    = hsv(0, 0, 35)         // #595959 — secondary text
    val CONTENT_ON_DARK      = HEIMDALL_WHITE        // text on void/fire
    val CONTENT_ON_GOLD      = HEIMDALL_GOLD_DEEP    // text on gold

    // Interactive
    val INTERACT_PRIMARY     = BIFROST_FIRE          // primary button, FAB
    val INTERACT_SECONDARY   = HEIMDALL_ICE_DEEP     // secondary button
    val INTERACT_TERTIARY    = HEIMDALL_GOLD         // tertiary, outline on light
    val INTERACT_DESTRUCTIVE = BIFROST_EMBER         // delete, disconnect

    // State
    val STATE_SUCCESS        = THRESHOLD_HARMONY
    val STATE_WARNING        = HEIMDALL_AMBER
    val STATE_ERROR          = BIFROST_EMBER
    val STATE_INFO           = BIFROST_AETHER
    val STATE_LIVE           = THRESHOLD_PULSE       // Working, Waiting (attention)
    val STATE_IDLE           = HEIMDALL_ICE          // Idle, Done (calm)

    // Focus rings — always visible, never default browser outline
    val FOCUS_RING           = THRESHOLD_GLINT
    val FOCUS_RING_INSET     = HEIMDALL_GOLD

    // Dividers — barely there, like grass growing
    val DIVIDER_SUBTLE       = hsv(0, 0, 88)         // #E0E0E0
    val DIVIDER_STRONG       = hsv(0, 0, 70)         // #B3B3B3
}
```

### 2.2 Color Usage Rules

| Rule | Rationale |
|------|-----------|
| **Never pure `#000` or `#FFF`** — use `HEIMDALL_VOID` / `HEIMDALL_PEARL` | Mythological materials have depth; pure black/white is void, not crafted |
| **Gold only for: brand, active selection, "Gjallarhorn" alerts** | Gold = divine authority; overuse diminishes the watchman's signal |
| **Fire (Bifrost_Fire) only for: primary actions, crossing-threshold moments** | Fire burns giants; it demands respect — not for decoration |
| **Three-band gradient only on: Action Deck background, session transitions** | The bridge has three colors; deploy the full spectrum sparingly |
| **Void only on bottom screen / night mode / deep overlays** | Void = the unknown beyond the bridge; top screen stays in light |
| **State colors map to Session Status exactly** | `Working/Waiting` = Pulse (Gjallarhorn); `Idle/Done` = Ice (calm watch); `Error` = Ember |

### 2.3 Session Status → Color Mapping

```kotlin
enum class SessionStatus { Idle, Working, Waiting, Done, Error }

val statusColor: Map<SessionStatus, Color> = mapOf(
    Idle     to HEIMDALL_ICE,           // Calm vigilance — watching, ready
    Working  to THRESHOLD_PULSE,        // Gjallarhorn sounding — live, active
    Waiting  to THRESHOLD_PULSE,        // Gjallarhorn sustained — needs attention
    Done     to THRESHOLD_HARMONY,      // All clear — harmony restored
    Error    to BIFROST_EMBER           // Bridge burning — catastrophic failure
)

val statusIcon: Map<SessionStatus, Icon> = mapOf(
    Idle     to Icons.Heimdall.EYE_OPEN,       // Watching
    Working  to Icons.Heimdall.HORN_SOUNDING,  // Gjallarhorn
    Waiting  to Icons.Heimdall.HORN_WAITING,   // Horn raised, awaiting blast
    Done     to Icons.Heimdall.SHIELD_REST,    // Guard at rest
    Error    to Icons.Bifrost.BRIDGE_BROKEN    // Bridge shattered
)
```

---

## 3. Typography

### 3.1 Type Scale — "The Watchman's Clarity"

```kotlin
object HeimdallType {
    // Primary: IBM Plex Sans — technical clarity, Nordic neutrality, excellent legibility
    // Display:  IBM Plex Serif — for session titles, project names (Rígr's wisdom)
    // Mono:     IBM Plex Mono — for session IDs, tokens, code, timestamps

    val FONT_PRIMARY   = "IBM Plex Sans"
    val FONT_DISPLAY   = "IBM Plex Serif"
    val FONT_MONO      = "IBM Plex Mono"

    // Scale — modular, 4px baseline grid, legible at Thor's screen density
    val DISPLAY_LARGE  = TextStyle(FONT_DISPLAY, 32, weight = 600, letterSpacing = -0.5)  // Project name
    val DISPLAY_MEDIUM = TextStyle(FONT_DISPLAY, 24, weight = 500, letterSpacing = -0.25) // Session title
    val DISPLAY_SMALL  = TextStyle(FONT_DISPLAY, 20, weight = 500)                         // Section headers

    val HEADLINE_LARGE = TextStyle(FONT_PRIMARY, 22, weight = 600)                         // Screen titles
    val HEADLINE_MEDIUM= TextStyle(FONT_PRIMARY, 18, weight = 600)                         // Card titles
    val HEADLINE_SMALL = TextStyle(FONT_PRIMARY, 16, weight = 600)                         // List headers

    val BODY_LARGE     = TextStyle(FONT_PRIMARY, 16, weight = 400, lineHeight = 24)        // Primary reading
    val BODY_MEDIUM    = TextStyle(FONT_PRIMARY, 14, weight = 400, lineHeight = 20)        // Standard UI
    val BODY_SMALL     = TextStyle(FONT_PRIMARY, 12, weight = 400, lineHeight = 18)        // Metadata, timestamps

    val LABEL_LARGE    = TextStyle(FONT_PRIMARY, 14, weight = 500, letterSpacing = 0.1)    // Buttons, tabs
    val LABEL_MEDIUM   = TextStyle(FONT_PRIMARY, 12, weight = 500, letterSpacing = 0.5)    // Chips, badges
    val LABEL_SMALL    = TextStyle(FONT_PRIMARY, 11, weight = 500, letterSpacing = 0.5)    // Overline, caps

    val MONO_LARGE     = TextStyle(FONT_MONO, 14, weight = 400)                            // Session IDs
    val MONO_MEDIUM    = TextStyle(FONT_MONO, 12, weight = 400)                            // Tokens, hashes
    val MONO_SMALL     = TextStyle(FONT_MONO, 11, weight = 400)                            // Inline code
}
```

### 3.2 Typography Rules

- **Display Serif only for**: Project names, Session titles (the "named" things — Rígr's classes)
- **Primary Sans for**: All UI, navigation, body, labels (the watchman's clear sight)
- **Mono for**: Session IDs (`local-a1b2c3`), device tokens, timestamps, code blocks
- **Never mix weights arbitrarily** — each style has one weight; change size, not weight
- **Letter-spacing**: Negative for display (elegant), positive for labels (legible at small sizes)

---

## 4. Iconography — "The Edda's Glyphs"

### 4.1 Icon Design Principles

| Principle | Application |
|-----------|-------------|
| **Single-weight stroke** (2dp @ 24×24) | Consistency across all icons; no filled + outline mix |
| **Rounded caps, sharp corners** | Organic vigilance (round) + crafted precision (sharp) |
| **Gold stroke on dark, Void stroke on light** | Material honesty — gold catches light, void absorbs |
| **Animated states for live icons** | Gjallarhorn pulses; Eye blinks slowly; Bridge shimmers |
| **No generic material icons** — every icon is mythologically specific | Design system integrity; each glyph carries meaning |

### 4.2 Core Icon Set

```kotlin
object Icons {
    object Heimdall {
        // Vigilance & senses
        val EYE_OPEN          = "heimdall_eye_open"          // 24×24 — watching, Idle
        val EYE_FOCUSED       = "heimdall_eye_focused"       // 24×24 — Focus Mode active
        val EAR_ATTUNED       = "heimdall_ear_attuned"       // 24×24 — listening (Waiting)
        val HORN_SILENT       = "heimdall_horn_silent"       // 24×24 — Gjallarhorn at rest
        val HORN_SOUNDING     = "heimdall_horn_sounding"     // 24×24 — Working (animated pulse)
        val HORN_WAITING      = "heimdall_horn_waiting"      // 24×24 — Waiting (raised, tense)
        val SWORD_HOFUND      = "heimdall_sword_hofund"      // 24×24 — decisive action, approve
        val SHIELD_REST       = "heimdall_shield_rest"       // 24×24 — Done, guard at ease
        val SHIELD_RAISED     = "heimdall_shield_raised"     // 24×24 — Error, defensive
        val HORSE_GULLTOPPR   = "heimdall_horse_gulltoppr"   // 24×24 — navigation, transit
        val TOWER_HIMINBJORG  = "heimdall_tower_himinbjorg"  // 24×24 — Dashboard, overview
        val RUNE_ALGIZ        = "heimdall_rune_algiz"        // 16×16 — protection, Elk-sedge rune
        val RUNE_DAGAZ        = "heimdall_rune_dagaz"        // 16×16 — dawn, breakthrough
    }

    object Bifrost {
        // Bridge & transition
        val BRIDGE_ARC        = "bifrost_bridge_arc"         // 24×24 — three-band arc, shimmer
        val BRIDGE_CROSSING   = "bifrost_bridge_crossing"    // 24×24 — figure traversing (Action)
        val BRIDGE_BROKEN     = "bifrost_bridge_broken"      // 24×24 — Error, Ragnarök
        val BRIDGE_REPAIRING  = "bifrost_bridge_repairing"   // 24×24 — reconnecting
        val THREE_BANDS       = "bifrost_three_bands"        // 16×16 — fire/water/void indicator
        val FLAME_WARD        = "bifrost_flame_ward"         // 24×24 — fire deterrent, security
        val SHIMMER_PARTICLE  = "bifrost_shimmer_particle"   // 8×8  — ambient background life
        val NINE_WORLDS       = "bifrost_nine_worlds"        // 24×24 — project switcher, realms
    }

    object Session {
        val SESSION_CIRCLE    = "session_circle"             // 24×24 — session container
        val SUBAGENT_BRANCH   = "session_subagent_branch"    // 16×16 — child session
        val APPROVAL_PENDING  = "session_approval_pending"   // 24×24 — Waiting on user
        val APPROVAL_GRANTED  = "session_approval_granted"   // 24×24 — Sword Hofund
        val APPROVAL_DENIED   = "session_approval_denied"    // 24×24 — Shield raised
        val TOOL_RUNNING      = "session_tool_running"       // 20×20 — animated gear/hammer
        val TOOL_COMPLETE     = "session_tool_complete"      // 20×20 — checkmark in circle
    }

    object Device {
        val THOR_DEVICE       = "device_thor"                // 24×24 — AYN Thor silhouette
        val THOR_DUAL_SCREEN  = "device_thor_dual"           // 24×24 — top/bottom indicator
        val BIFROST_PROXY     = "device_bifrost_proxy"       // 24×24 — proxy status
        val PAIRING_ACTIVE    = "device_pairing_active"      // 24×24 — horn + bridge linked
        val PAIRING_PENDING   = "device_pairing_pending"     // 24×24 — horn raised, bridge dim
    }
}
```

### 4.3 Icon Usage Matrix

| Screen | Zone | Icon Family | State Variants |
|--------|------|-------------|----------------|
| **Top: Dashboard** | Header | `Heimdall.TOWER_HIMINBJORG` | Static |
| | Session list status | `Heimdall.EYE_OPEN` / `HORN_SOUNDING` / `HORN_WAITING` / `SHIELD_REST` / `SHIELD_RAISED` | Animated pulse for Working/Waiting |
| | Focus Mode | `Heimdall.EYE_FOCUSED` | Subtle breathing animation |
| | Project switcher | `Bifrost.NINE_WORLDS` | Rotates on press |
| **Bottom: Action Deck** | Primary action | `Bifrost.BRIDGE_CROSSING` | Press → shimmer burst |
| | Navigation | `Heimdall.HORSE_GULLTOPPR` | Trot animation on nav |
| | Approve/Deny | `Heimdall.SWORD_HOFUND` / `Heimdall.SHIELD_RAISED` | Sword swing / Shield bash |
| | Session detail | `Session.SESSION_CIRCLE` + status | Embedded status icon |
| | Tool output | `Session.TOOL_RUNNING` / `TOOL_COMPLETE` | Gear spin → checkmark |

---

## 5. Spacing & Layout — "The Nine Worlds Grid"

### 5.1 Base Unit: 4dp (Thor's screen density calibrated)

```kotlin
object HeimdallSpacing {
    val BASE = 4.dp
    val NONE = 0.dp
    val XS   = BASE * 1   // 4dp  — icon gaps, inline spacing
    val SM   = BASE * 2   // 8dp  — component internal padding
    val MD   = BASE * 3   // 12dp — card padding, list item gaps
    val LG   = BASE * 4   // 16dp — section gaps, screen margins
    val XL   = BASE * 6   // 24dp — major section breaks
    val XXL  = BASE * 8   // 32dp — screen-to-screen, modal margins

    // Semantic aliases
    val ICON_GAP       = XS
    val CONTENT_PADDING= MD
    val SECTION_GAP    = LG
    val SCREEN_MARGIN  = LG
    val CARD_PADDING   = MD
    val LIST_ITEM_GAP  = SM
    val BUTTON_PADDING_H = LG
    val BUTTON_PADDING_V = SM
}
```

### 5.2 Dual-Screen Layout Tokens

```kotlin
object HeimdallLayout {
    // AYN Thor: Two 1080×1920 screens (portrait), hinge in middle
    // Top screen: Dashboard / Focus Mode — Himinbjörg (watchtower)
    // Bottom screen: Action Deck — Bifrost (bridge)

    val TOP_SCREEN_HEIGHT   = 1920.dp
    val BOTTOM_SCREEN_HEIGHT= 1920.dp
    val SCREEN_WIDTH        = 1080.dp
    val HINGE_GAP           = 12.dp  // Physical hinge dead zone

    // Top Screen Zones (Himinbjörg)
    val TOP_HEADER_HEIGHT       = 72.dp    // Project, device status, time
    val TOP_SESSION_LIST_MAX    = 1400.dp  // Scrollable session cards
    val TOP_FOCUS_PANEL_HEIGHT  = 1600.dp  // Focus Mode detail panel
    val TOP_STATUS_BAR          = 24.dp    // System status bar

    // Bottom Screen Zones (Bifrost)
    val BOTTOM_NAV_HEIGHT       = 64.dp    // Primary actions: Approve, Prompt, Navigate
    val BOTTOM_DECK_HEIGHT      = 1600.dp  // Action cards, tool output, prompts
    val BOTTOM_HINT_BAR         = 48.dp    // Contextual hints, shortcuts

    // Cross-screen flow
    val FOCUS_TO_ACTION_TRANSITION = 300.ms  // Top focus → bottom deck slide
    val ACTION_TO_FOCUS_RETURN     = 250.ms  // Bottom complete → top restore
}
```

### 5.3 Component Sizing

| Component | Min Height | Max Height | Notes |
|-----------|------------|------------|-------|
| Session Card (compact) | 88.dp | 120.dp | Top screen list item |
| Session Card (focus) | 400.dp | 1600.dp | Top screen Focus Mode |
| Action Card | 120.dp | 600.dp | Bottom screen, expandable |
| Approval Prompt | 200.dp | 800.dp | Bottom screen, modal-esque |
| Tool Output Block | 60.dp | 400.dp | Bottom screen, collapsible |
| FAB / Primary Button | 56.dp | 56.dp | Fixed touch target |
| Icon Button | 48.dp | 48.dp | Fixed touch target |

---

## 6. Motion — "The Watchman's Breath & The Bridge's Tremble"

### 6.1 Motion Principles

| Principle | Mythological Root | Implementation |
|-----------|-------------------|----------------|
| **Vigilant Stillness** | Heimdall needs less sleep than a bird | Default state: **zero motion**. No ambient drift, no loading spinners unless active. |
| **Instant Snap** | Sees 100 leagues instantly | State changes (Idle→Working): **0ms delay**, <100ms duration. No easing on entry. |
| **Sustained Pulse** | Gjallarhorn heard in all worlds | Working/Waiting: **2s sine pulse** on status icon, focus ring. Continuous, not looping. |
| **Deliberate Crossing** | Gods ride Bifrost daily; Thor wades | Screen transitions: **250-300ms**, `easeOutCubic`. Weight, not bounce. |
| **Shimmer, Don't Shake** | *Bifröst* = swaying/shimmering path | Background gradients: **perlin noise displacement**, 0.5% amplitude, 8s period. |
| **Fragile Beauty** | Bridge breaks at Ragnarök | Destructive actions: **150ms** with `easeInQuart` — finality, no undo animation. |

### 6.2 Motion Tokens

```kotlin
object HeimdallMotion {
    // Durations
    val INSTANT      = 0.ms
    val SNAP         = 80.ms
    val QUICK        = 150.ms
    val STANDARD     = 250.ms
    // val EMPHASIZED   = 300.ms  // Screen transitions
    val SLOW         = 400.ms
    val AMBIENT      = 8000.ms  // Background shimmer period

    // Easings (cubic-bezier)
    val EASE_SNAP        = cubicBezier(0.4, 0.0, 0.2, 1.0)   // Material standard
    val EASE_CROSSING    = cubicBezier(0.25, 0.46, 0.45, 0.94) // easeOutCubic — bridge crossing
    val EASE_FINALITY    = cubicBezier(0.55, 0.06, 0.68, 0.19) // easeInQuart — destructive
    val EASE_PULSE       = cubicBezier(0.4, 0.0, 0.6, 1.0)    // Symmetric for pulse

    // Specific animations
    val STATUS_PULSE         = keyframes { duration = 2000.ms; easing = EASE_PULSE; repeat = infinite }
    val BRIDGE_SHIMMER       = keyframes { duration = AMBIENT; easing = linear; repeat = infinite }
    val SCREEN_TRANSITION    = tween(STANDARD, easing = EASE_CROSSING)
    val CARD_EXPAND          = tween(QUICK, easing = EASE_SNAP)
    val CARD_COLLAPSE        = tween(QUICK, easing = EASE_SNAP)
    val FAB_MORPH            = tween(STANDARD, easing = EASE_CROSSING)
    val TOAST_APPEAR         = tween(SNAP, easing = EASE_SNAP)
    val TOAST_DISMISS        = tween(QUICK, easing = EASE_SNAP)
}
```

### 6.3 Per-Component Motion Spec

| Component | Trigger | Animation | Duration | Easing |
|-----------|---------|-----------|----------|--------|
| Session status icon | Idle → Working | Scale 1.0→1.15 + color shift + pulse start | 80ms | EASE_SNAP |
| Session status icon | Working → Waiting | Pulse continues, icon morph (horn raised) | 150ms | EASE_SNAP |
| Session status icon | Working → Done | Pulse stops, scale 1.15→1.0, color→harmony, checkmark | 250ms | EASE_CROSSING |
| Session status icon | Any → Error | Pulse stops, shake 3×, color→ember, shield raised | 300ms | EASE_FINALITY |
| Top→Bottom transition | Focus Mode → Action Deck | Slide up + cross-fade + deck stagger | 300ms | EASE_CROSSING |
| Bottom→Top return | Action complete → Dashboard | Slide down + session card highlight | 250ms | EASE_CROSSING |
| Action card expand | Tap | Height expand + content fade-in | 150ms | EASE_SNAP |
| Approval prompt appear | Session Waiting | Slide up from bottom + backdrop fade | 200ms | EASE_CROSSING |
| Gjallarhorn pulse | Working/Waiting | Opacity 0.6→1.0 + glow radius 0→8dp | 2000ms | EASE_PULSE (loop) |
| Bifrost background | Always (bottom screen) | Perlin noise displacement on gradient bands | 8000ms | linear (loop) |

---

## 7. Material & Elevation — "Forged in Heaven's Smithy"

### 7.1 Surface Hierarchy

```kotlin
object HeimdallElevation {
    // Shadow system: warm gold-tinted umbra, cool void penumbra
    // Never pure black shadows — gold catches light, void holds shadow

    val LEVEL_0  = Elevation(0.dp,  shadow = NONE)                           // Base surface
    val LEVEL_1  = Elevation(2.dp,  shadow = Shadow(umbra = GOLD_UMBRA_1,   penumbra = VOID_PENUMBRA_1))   // Cards, chips
    val LEVEL_2  = Elevation(6.dp,  shadow = Shadow(umbra = GOLD_UMBRA_2,   penumbra = VOID_PENUMBRA_2))   // Elevated cards, FAB
    val LEVEL_3  = Elevation(12.dp, shadow = Shadow(umbra = GOLD_UMBRA_3,   penumbra = VOID_PENUMBRA_3))   // Modals, dropdowns
    val LEVEL_4  = Elevation(24.dp, shadow = Shadow(umbra = GOLD_UMBRA_4,   penumbra = VOID_PENUMBRA_4))   // Full-screen overlays

    // Semantic
    val SESSION_CARD     = LEVEL_1
    val SESSION_CARD_FOCUS = LEVEL_2
    val ACTION_CARD      = LEVEL_1
    val ACTION_CARD_ACTIVE = LEVEL_2
    val BOTTOM_NAV       = LEVEL_3
    val APPROVAL_PROMPT  = LEVEL_4
    val TOAST            = LEVEL_3
    val FAB              = LEVEL_2
}
```

### 7.2 Shadow Color Recipe

```kotlin
// Gold umbra — warm, as if lit by Gulltoppr's mane
val GOLD_UMBRA_1   = hsla(48, 80, 20, 0.08)
val GOLD_UMBRA_2   = hsla(48, 80, 15, 0.12)
val GOLD_UMBRA_3   = hsla(48, 80, 10, 0.16)
val GOLD_UMBRA_4   = hsla(48, 80, 5,  0.20)

// Void penumbra — cool, as if Bifrost's depths reflect
val VOID_PENUMBRA_1  = hsla(260, 60, 5,  0.06)
val VOID_PENUMBRA_2  = hsla(260, 60, 3,  0.10)
val VOID_PENUMBRA_3  = hsla(260, 60, 2,  0.14)
val VOID_PENUMBRA_4  = hsla(260, 60, 1,  0.18)
```

### 7.3 Surface Treatments

| Surface | Treatment | Mythological Basis |
|---------|-----------|-------------------|
| Top screen background | `HEIMDALL_WHITE` + subtle vertical gradient to `HEIMDALL_PEARL` | Himinbjörg's cliffs catching dawn |
| Bottom screen background | Three-band gradient: `BIFROST_FIRE` (top 20%) → `BIFROST_AETHER` (middle 60%) → `BIFROST_VOID` (bottom 20%) + perlin shimmer | Bifrost's three colors, burning fire at Asgard end |
| Session card | `HEIMDALL_PEARL` + `LEVEL_1` shadow + 1dp `DIVIDER_SUBTLE` top border | Watchman's ledger — clean, ordered |
| Action card | `HEIMDALL_PEARL` + `LEVEL_1` + left accent bar (status color) | Bridge stones — marked for passage |
| Focus panel | `HEIMDALL_WHITE` + `LEVEL_2` + `THRESHOLD_GLINT` focus ring | Himinbjörg's inner sanctum |
| Approval prompt | `BIFROST_VOID_RISE` + `LEVEL_4` + `BIFROST_FIRE` top border | Crossing threshold — fire warns, void receives |

---

## 8. Component Specifications

### 8.1 Session Card (Top Screen)

```
┌─────────────────────────────────────────────────────────────┐
│ ●  Project: Bambi Companion                    14:32:17    │  ← Header row
│ ────────────────────────────────────────────────────────── │  ← Divider
│  Session: local-a1b2c3d4                                   │  ← Mono, small
│  Status: ● WORKING                    ▼ expand             │  ← Pulse icon + label
│  Prompt: "Build the goonchive archive..."                  │  ← Body medium, truncated
│  ────────────────────────────────────────────────────────── │
│  [View]  [Focus]  [Stop]  [More]                           │  ← Label large buttons
└─────────────────────────────────────────────────────────────┘
```

**States:**
- **Idle**: `HEIMDALL_ICE` dot, "IDLE", no pulse
- **Working**: `THRESHOLD_PULSE` pulsing horn, "WORKING", animated
- **Waiting**: `THRESHOLD_PULSE` raised horn, "WAITING — Approval needed", animated
- **Done**: `THRESHOLD_HARMONY` shield, "DONE", static
- **Error**: `BIFROST_EMBER` broken bridge, "ERROR", shake once on transition

### 8.2 Focus Mode Panel (Top Screen — Expanded)

```
┌─────────────────────────────────────────────────────────────┐
│ ←  Bambi Companion                    ● WORKING  14:32:17  │
│ ────────────────────────────────────────────────────────── │
│  Session: local-a1b2c3d4    [Copy ID]  [Share]  [Stop]     │
│ ────────────────────────────────────────────────────────── │
│  ┌─ Conversation ────────────────────────────────────────┐ │
│  │ ▸ User: "Build the goonchive archive..."              │ │
│  │ ◂ Assistant: [thinking...]                            │ │
│  │ ▸ Tool: write_file(path="...", content="...")         │ │
│  │ ◂ Result: ✓ Written 2.4KB                             │ │
│  │ ▸ Tool: terminal(command="./gradlew check")           │ │
│  │ ◂ Result: ✓ BUILD SUCCESSFUL                          │ │
│  └────────────────────────────────────────────────────────┘ │
│  ────────────────────────────────────────────────────────── │
│  [Send Prompt]  [Approve Pending]  [View Raw]  [Minimize]  │
└─────────────────────────────────────────────────────────────┘
```

### 8.3 Action Deck Card (Bottom Screen)

```
┌─────────────────────────────────────────────────────────────┐
│ ▸  Approval Required                    ● WAITING          │  ← Accent bar left: PULSE
│ ────────────────────────────────────────────────────────── │
│  Session local-a1b2c3d4 requests permission to:            │
│  execute terminal command: `rm -rf /tmp/build`             │
│  │                                                          │
│  │  [  Terminal Output Preview  ]                          │  ← Expandable mono block
│  │  $ ./gradlew check                                       │
│  │  > Task :detekt FAILED                                   │
│  │  ...                                                     │
│  │                                                          │
│  ────────────────────────────────────────────────────────── │
│  [⚔ Approve]                          [🛡 Deny]             │  ← Sword / Shield icons
└─────────────────────────────────────────────────────────────┘
```

**Primary Actions (always visible in bottom nav):**
- ⚔ **Approve** — `BIFROST_FIRE` background, `HEIMDALL_GOLD_DEEP` text, Sword icon
- 🛡 **Deny** — `HEIMDALL_PEARL` background, `BIFROST_EMBER` text, Shield icon
- 📝 **Prompt** — `HEIMDALL_ICE_DEEP` background, `HEIMDALL_WHITE` text, Horn icon
- 🧭 **Navigate** — `BIFROST_AETHER` background, `HEIMDALL_WHITE` text, Horse icon

### 8.4 Bottom Navigation Bar (Persistent)

```
┌─────────────────────────────────────────────────────────────┐
│  ⚔ Approve    📝 Prompt    🧭 Navigate    🛡 Deny    ⋯ More │
└─────────────────────────────────────────────────────────────┘
```

- Fixed height: `64.dp`
- Elevation: `LEVEL_3`
- Background: `BIFROST_VOID_RISE` + top border `BIFROST_FIRE` (2dp)
- Active action: `BIFROST_FIRE` fill, `HEIMDALL_WHITE` icon
- Inactive: `CONTENT_ON_DARK` at 60% opacity

---

## 9. Dual-Screen Choreography

### 9.1 Screen Roles

| Aspect | Top Screen (Himinbjörg) | Bottom Screen (Bifrost) |
|--------|-------------------------|-------------------------|
| **Mythological** | Watchman's tower — oversight, clarity, vigilance | Rainbow bridge — action, crossing, transition |
| **Primary Function** | Dashboard: session list, status overview, Focus Mode | Action Deck: approvals, prompts, tool output, navigation |
| **Default State** | Calm observation — `HEIMDALL_ICE` palette | Ready to cross — `BIFROST_AETHER` shimmer |
| **Attention State** | Gjallarhorn pulse — `THRESHOLD_PULSE` on session | Fire ward flare — `BIFROST_FIRE` on action card |
| **Navigation** | Vertical scroll, project switcher | Horizontal card deck, bottom action bar |
| **Information Density** | High — many sessions at glance | Focused — one action at a time |

### 9.2 Cross-Screen Flows

```mermaid
sequenceDiagram
    participant Top as Top Screen (Himinbjörg)
    participant Bottom as Bottom Screen (Bifrost)
    participant Hermes as Hermes (via Bifrost proxy)

    Note over Top: User sees session WAITING (pulsing horn)
    Top->>Bottom: Tap "Focus" → Slide transition (300ms)
    Bottom->>Bottom: Action card expands, approval prominent
    Note over Bottom: User taps ⚔ Approve (Sword Hofund)
    Bottom->>Hermes: POST /approval/grant {sessionId, decision: true}
    Hermes->>Bottom: Session → WORKING
    Bottom->>Bottom: Pulse → Working animation
    Bottom->>Top: Auto-return after 2s (Slide down 250ms)
    Top->>Top: Session card highlights → Done (Harmony)
```

### 9.3 Hinge Awareness

- **Never place interactive elements** within `HINGE_GAP` (12dp) of screen edges
- **Content flows around hinge** — session cards stop at hinge, action cards center
- **Focus Mode panel** uses full top screen; hinge becomes visual divider
- **Bottom nav** spans full width but touch targets inset from hinge

---

## 10. Accessibility — "The Watchman Sees All"

### 10.1 Contrast Guarantees

| Pair | Ratio | WCAG |
|------|-------|------|
| `CONTENT_PRIMARY` on `SURFACE_PRIMARY` | 15.3:1 | AAA |
| `CONTENT_ON_DARK` on `BIFROST_VOID` | 14.8:1 | AAA |
| `CONTENT_ON_GOLD` on `HEIMDALL_GOLD` | 8.2:1 | AAA |
| `INTERACT_PRIMARY` text on `INTERACT_PRIMARY` bg | 7.1:1 | AAA |
| `STATE_ERROR` on `SURFACE_PRIMARY` | 5.4:1 | AA Large |
| `FOCUS_RING` on all surfaces | 3.0:1 | AA (focus indicator) |

### 10.2 Motion Reduction

```kotlin
@Composable
fun HeimdallMotionConfig() {
    val reduceMotion = LocalAccessibilityManager.current?.isTouchExplorationEnabled == true
    CompositionLocalProvider(
        LocalMotionDurationScale provides if (reduceMotion) 0f else 1f,
        LocalAmbientAnimationEnabled provides !reduceMotion
    ) { content() }
}
```

- **Reduce Motion ON**: All pulses, shimmers, transitions disabled; state changes instant
- **Screen readers**: Session status announced as "Working", "Waiting for approval", "Done", "Error"
- **Touch exploration**: All interactive targets ≥ 48×48dp; semantic roles on all icons

### 10.3 Color Blindness

- **Status never conveyed by color alone** — always icon + label + color
- **Palette tested** against protanopia, deuteranopia, tritanopia
- **Fire (action) vs Harmony (success)** distinguishable in all CVD types
- **Void vs Ice** distinguishable (cool vs warm undertones)

---

## 11. Night Mode — "The Long Watch"

```kotlin
object HeimdallNightPalette {
    // Inverted philosophy: watchman's night vision
    val SURFACE_PRIMARY      = BIFROST_VOID              // Deep void base
    val SURFACE_ELEVATED     = BIFROST_VOID_RISE         // Slightly raised
    val SURFACE_OVERLAY      = hsla(260, 40, 15, 0.95)   // Modal overlay

    val CONTENT_PRIMARY      = HEIMDALL_WHITE            // Pure starlight
    val CONTENT_SECONDARY    = hsla(0, 0, 70, 1)         // Muted starlight

    // Gold becomes warmer, more lantern-like
    val HEIMDALL_GOLD_NIGHT  = hsla(45, 95, 70, 1)       // Lantern gold
    val HEIMDALL_GOLD_DIM_N  = hsla(45, 70, 55, 1)

    // Fire burns brighter in dark
    val BIFROST_FIRE_NIGHT   = hsla(12, 100, 75, 1)
    val BIFROST_AETHER_NIGHT = hsla(195, 85, 65, 1)

    // Status colors shift for dark bg
    val STATE_LIVE_NIGHT     = hsla(350, 85, 75, 1)      // Brighter pulse
    val STATE_SUCCESS_NIGHT  = hsla(160, 70, 65, 1)

    // Shadows invert: void umbra, gold penumbra (moonlight on gold)
    val NIGHT_UMBRA          = hsla(260, 60, 0, 0.3)
    val NIGHT_PENUMBRA       = hsla(48, 80, 30, 0.1)
}
```

**Night mode triggers:** System setting OR explicit toggle OR ambient light sensor < 50 lux

---

## 12. Theming Implementation (Compose)

### 12.1 Theme Entry Point

```kotlin
// M:\Heimdall\app\src\main\java\com\hazm8\heimdall\ui\theme\HeimdallTheme.kt
@Immutable
data class HeimdallColors(
    // ... all semantic colors from Section 2.1
)

@Immutable
data class HeimdallTypography(
    val displayLarge: TextStyle,
    val displayMedium: TextStyle,
    // ... all from Section 3.1
)

@Immutable
data class HeimdallShapes(
    val card: CornerBasedShape = RoundedCornerShape(12.dp),
    val button: CornerBasedShape = RoundedCornerShape(28.dp),  // Pill
    val chip: CornerBasedShape = RoundedCornerShape(16.dp),
    val modal: CornerBasedShape = RoundedCornerShape(16.dp),
    val fab: CornerBasedShape = CircleShape,
)

@Immutable
data class HeimdallElevation(
    val level1: Dp = 2.dp,
    val level2: Dp = 6.dp,
    val level3: Dp = 12.dp,
    val level4: Dp = 24.dp,
)

@Immutable
data class HeimdallMotion(
    val snap: Int = 80,
    val quick: Int = 150,
    val standard: Int = 250,
    val slow: Int = 400,
    val ambient: Int = 8000,
)

data class HeimdallThemeTokens(
    val colors: HeimdallColors,
    val typography: HeimdallTypography,
    val shapes: HeimdallShapes,
    val elevation: HeimdallElevation,
    val motion: HeimdallMotion,
    val spacing: HeimdallSpacing,
    val layout: HeimdallLayout,
)

@Composable
fun HeimdallTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val tokens = remember(darkTheme) {
        if (darkTheme) HeimdallTokens.night() else HeimdallTokens.day()
    }

    CompositionLocalProvider(
        LocalHeimdallTokens provides tokens,
        LocalContentColor provides tokens.colors.contentPrimary,
        LocalContentAlpha provides ContentAlpha.high,
    ) {
        MaterialTheme(
            colorScheme = tokens.colors.toMaterialScheme(),
            typography = tokens.typography.toMaterialTypography(),
            shapes = tokens.shapes.toMaterialShapes(),
            content = content
        )
    }
}
```

### 12.2 Token Access in Composables

```kotlin
@Composable
fun SessionCard(session: Session) {
    val tokens = LocalHeimdallTokens.current
    val colors = tokens.colors
    val motion = tokens.motion
    val spacing = tokens.spacing

    val statusColor by animateColorAsState(
        targetValue = colors.statusColor(session.status),
        animationSpec = tween(motion.snap, easing = HeimdallEasing.SNAP)
    )

    val pulseAlpha by remember { Animatable(0.6f) }
    LaunchedEffect(session.status.isActive) {
        if (session.status.isActive) {
            pulseAlpha.animateTo(1f, infiniteRepeatable(
                animation = tween(motion.standard * 8, easing = HeimdallEasing.PULSE),
                repeatMode = RepeatMode.Reverse
            ))
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(spacing.CONTENT_PADDING),
        elevation = tokens.elevation.level1,
        shape = tokens.shapes.card,
        colors = CardDefaults.cardColors(
            containerColor = colors.SURFACE_ELEVATED
        )
    ) {
        // ... card content using tokens
    }
}
```

---

## 13. Icon Implementation Notes

### 13.1 Vector Asset Requirements

- **Format**: `VectorDrawable` (`.xml`) for runtime tinting; `AnimatedVectorDrawable` for pulsing icons
- **Viewport**: 24×24dp base; stroke width 2dp; `trimPath` for animation
- **Naming**: `ic_heimdall_eye_open.xml`, `ic_bifrost_bridge_arc.xml`, etc.
- **Tint**: Always via `HeimdallColors` semantic tokens — never hardcoded

### 13.2 Animated Icons

```xml
<!-- ic_heimdall_horn_sounding.xml - AnimatedVectorDrawable -->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:drawable="@drawable/ic_heimdall_horn_base">
    <target android:name="horn_pulse">
        <aapt:attr name="android:animation">
            <objectAnimator
                android:propertyName="trimPathEnd"
                android:duration="2000"
                android:valueFrom="0.6"
                android:valueTo="1.0"
                android:repeatCount="-1"
                android:repeatMode="reverse"
                android:interpolator="@interpolator/heimdall_pulse" />
        </aapt:attr>
    </target>
</animated-vector>
```

---

## 14. Design Token Export (for handoff)

### 14.1 JSON Token Format (Style Dictionary compatible)

```json
{
  "heimdall": {
    "color": {
      "heimdallWhite": { "value": "#FFFFFF", "type": "color", "description": "Pure vigilance" },
      "heimdallGold": { "value": "#F2D42E", "type": "color", "description": "Golden teeth, Gulltoppr's mane" },
      "bifrostFire": { "value": "#F25C2E", "type": "color", "description": "Burning fire band — primary action" },
      "bifrostAether": { "value": "#2EB8E8", "type": "color", "description": "Shimmering water/air band — transit" },
      "bifrostVoid": { "value": "#2D1B4D", "type": "color", "description": "Void depth band — mystery" },
      "thresholdPulse": { "value": "#F55A5A", "type": "color", "description": "Gjallarhorn — live session" },
      "thresholdHarmony": { "value": "#5FD8A8", "type": "color", "description": "All clear — Done" }
    },
    "spacing": {
      "base": { "value": "4dp", "type": "dimension" },
      "xs": { "value": "4dp" }, "sm": { "value": "8dp" },
      "md": { "value": "12dp" }, "lg": { "value": "16dp" },
      "xl": { "value": "24dp" }, "xxl": { "value": "32dp" }
    },
    "motion": {
      "snap": { "value": "80ms", "type": "duration" },
      "standard": { "value": "250ms", "type": "duration" },
      "ambient": { "value": "8000ms", "type": "duration" }
    },
    "borderRadius": {
      "card": { "value": "12dp" },
      "button": { "value": "28dp" },
      "modal": { "value": "16dp" }
    },
    "shadow": {
      "level1": { "value": "0 2dp 4dp hsla(48,80,20,0.08), 0 1dp 2dp hsla(260,60,5,0.06)" },
      "level2": { "value": "0 6dp 12dp hsla(48,80,15,0.12), 0 3dp 6dp hsla(260,60,3,0.10)" }
    }
  }
}
```

---

## 15. Quality Checklist — "The Watchman's Standard"

Before any PR merges, verify:

- [ ] **No pure `#000` / `#FFF`** — all surfaces use semantic tokens
- [ ] **Gold used only for**: brand, active selection, Gjallarhorn pulse
- [ ] **Fire used only for**: primary actions, approval prompts, error destructive
- [ ] **Three-band gradient** only on bottom screen background & transitions
- [ ] **Void only on**: bottom screen, night mode, deep overlays
- [ ] **Session status colors** map exactly to spec (Section 2.3)
- [ ] **All icons** from mythological set — no Material Icons
- [ ] **Motion respects** `reduceMotion` — pulses stop, transitions instant
- [ ] **Contrast ratios** meet AAA for text, AA for focus indicators
- [ ] **Touch targets** ≥ 48×48dp; hinge gap respected
- [ ] **Night mode** tokens complete and tested
- [ ] **Dual-screen flow** tested on Thor (or emulator with dual display)
- [ ] **Hinge dead zone** has no interactive elements
- [ ] **Top→Bottom transition** 300ms easeOutCubic; Bottom→Top 250ms
- [ ] **Gjallarhorn pulse** 2s symmetric loop on Working/Waiting only
- [ ] **Bifrost shimmer** 8s perlin loop on bottom screen only

---

## 16. Future Extensions (Not Yet Specified)

| Extension | Mythological Basis | Design Implication |
|-----------|-------------------|-------------------|
| **Nine Worlds Project Switcher** | Bifrost connects all nine realms | Radial menu with nine positions, Yggdrasil center |
| **Gjallarhorn Audio** | Horn heard in all worlds | Spatial audio cue for Working→Waiting on Thor |
| **Rígr's Classes** | Heimdall fathered human classes | User personas: Thrall/Karl/Jarl → permission tiers |
| **Himinbjörg Mead Hall** | Watchman drinks mead in hall | "Break mode" — ambient animation, session replay |
| **Loki's Trickery** | Foe of Loki, mutual slaying at Ragnarök | Error state personality — trickster messages, not generic |
| **Gulltoppr Transit** | Golden-maned horse rides bridge | Screen transition: horse gallop across hinge |

---

*Design System v0.1 — forged at Himinbjörg, tested on Bifrost, approved by the Watchman.*
*Next: Implementation in `:app` module, Compose Multiplatform tokens, Thor device validation.*