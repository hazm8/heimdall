# Heimdall Icon Specification

**VectorDrawable assets for the mythological icon system.**

> "Heimdall possesses the resounding horn Gjallarhorn and the golden-maned horse Gulltoppr, along with a store of mead at his dwelling." — *Gylfaginning 27*

---

## 1. Technical Requirements

| Property | Value |
|----------|-------|
| **Format** | `VectorDrawable` (`.xml`) for static; `AnimatedVectorDrawable` for animated |
| **Viewport** | 24×24dp (standard Material) |
| **Stroke Width** | 2dp (consistent single-weight) |
| **Stroke Cap** | Round |
| **Stroke Join** | Round |
| **Fill** | None (stroke-only) — tinted via `HeimdallColors` at runtime |
| **Trim Path** | Used for animation (dash/dash-offset) |
| **Naming** | `ic_heimdall_*.xml`, `ic_bifrost_*.xml`, `ic_session_*.xml`, `ic_device_*.xml` |
| **Location** | `app/src/main/res/drawable/` |

---

## 2. Icon Grid & Construction

### 2.1 24×24dp Optical Grid

```
┌────────────────────────────────────────┐
│  0,0                                   │
│  +----------------------------------+  │
│  |  2dp optical margin (safe zone)  |  │
│  |  +----------------------------+  |  │
│  |  |  20×20dp drawing area      |  |  │
│  |  |                            |  |  │
│  |  |    Center: 12,12           |  |  │
│  |  |                            |  |  │
│  |  +----------------------------+  |  │
│  +----------------------------------+  │
│                                        │
└────────────────────────────────────────┘
24dp
```

### 2.2 Stroke Geometry

- **Primary stroke**: 2dp width, round cap/join
- **Detail stroke**: 1.5dp width (for internal details only)
- **No fills** — all icons are stroke outlines for dynamic tinting
- **Optical centering**: Visual weight centered at 12,12

---

## 3. Heimdall Icon Family — The Watchman's Glyphs

### 3.1 `ic_heimdall_eye_open.xml` — Vigilance, Idle State

```xml
<!-- 24×24, stroke 2dp -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Eye outline: almond shape, 16×10 centered -->
    <path android:name="eye_outline"
        android:pathData="M12 4 C12 4 8 4 8 12 C8 20 12 20 12 20 C12 20 16 20 16 12 C16 4 12 4 12 4 Z"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Iris: circle 6dp at center -->
    <path android:name="iris"
        android:pathData="M12 12 m-3,0 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Pupil: dot 2dp (animated for Focus) -->
    <path android:name="pupil"
        android:pathData="M12 12 m-1,0 a1,1 0 1,0 2,0 a1,1 0 1,0 -2,0"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
</vector>
```

**Animated variant** (`ic_heimdall_eye_focused.xml`): Iris scales 1.0→1.2→1.0 over 4s ease-in-out (breathing). Pupil dilates on focus entry.

### 3.2 `ic_heimdall_ear_attuned.xml` — Listening, Waiting State

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Ear silhouette: C-shape opening right -->
    <path android:name="ear"
        android:pathData="M16 12 C16 12 14 8 10 8 C6 8 4 12 4 12 C4 12 6 16 10 16 C14 16 16 12 16 12 Z"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Inner ridge -->
    <path android:name="inner"
        android:pathData="M12 10 Q14 12 12 14"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
    <!-- Sound waves: three arcs expanding right (animated for Waiting) -->
    <path android:name="wave1"
        android:pathData="M18 12 Q20 10 22 12 Q20 14 18 12"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="wave2"
        android:pathData="M20 12 Q23 8 26 12 Q23 16 20 12"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="wave3"
        android:pathData="M22 12 Q26 6 30 12 Q26 18 22 12"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
</vector>
```

**Animated variant**: Waves animate sequentially (stagger 200ms) with trim-path 0→1, opacity 1→0, loop 2s.

### 3.3 `ic_heimdall_horn_silent.xml` — Gjallarhorn at Rest

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Horn body: curved tube widening right -->
    <path android:name="horn_body"
        android:pathData="M6 18 Q6 14 9 12 Q12 10 16 10 Q20 10 21 14 Q22 18 18 18 Z"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Mouthpiece -->
    <path android:name="mouthpiece"
        android:pathData="M6 16 L4 16"
        android:strokeWidth="2" android:strokeLineCap="round" />
    <!-- Metal bands (3) -->
    <path android:name="band1" android:pathData="M8 17 L8 11" android:strokeWidth="1.5" />
    <path android:name="band2" android:pathData="M12 16 L12 10" android:strokeWidth="1.5" />
    <path android:name="band3" android:pathData="M17 14 L17 10" android:strokeWidth="1.5" />
</vector>
```

### 3.4 `ic_heimdall_horn_sounding.xml` — Gjallarhorn Active (Working)

```xml
<!-- AnimatedVectorDrawable -->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:drawable="@drawable/ic_heimdall_horn_silent">
    <target android:name="horn_body">
        <aapt:attr name="android:animation">
            <objectAnimator
                android:propertyName="trimPathEnd"
                android:duration="2000"
                android:valueFrom="0.7"
                android:valueTo="1.0"
                android:repeatCount="-1"
                android:repeatMode="reverse"
                android:interpolator="@interpolator/heimdall_pulse" />
        </aapt:attr>
    </target>
    <!-- Sound blast: expanding cone from bell -->
    <target android:name="blast">
        <aapt:attr name="android:animation">
            <set android:ordering="together">
                <objectAnimator
                    android:propertyName="trimPathEnd"
                    android:duration="1500"
                    android:valueFrom="0"
                    android:valueTo="1"
                    android:repeatCount="-1" />
                <objectAnimator
                    android:propertyName="opacity"
                    android:duration="1500"
                    android:valueFrom="1"
                    android:valueTo="0"
                    android:repeatCount="-1" />
            </set>
        </aapt:attr>
    </target>
</animated-vector>
```

**Pulse interpolator** (`res/interpolator/heimdall_pulse.xml`):
```xml
<pathInterpolator xmlns:android="http://schemas.android.com/apk/res/android"
    android:controlX1="0.4" android:controlY1="0.0"
    android:controlX2="0.6" android:controlY2="1.0" />
```

### 3.5 `ic_heimdall_horn_waiting.xml` — Horn Raised (Waiting)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Horn angled up, tension in pose -->
    <path android:name="horn_body"
        android:pathData="M8 16 Q8 10 12 8 Q16 6 20 8 Q22 12 18 16 Z"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Mouthpiece at bottom -->
    <path android:name="mouthpiece" android:pathData="M8 14 L6 14" android:strokeWidth="2" />
    <!-- Bands -->
    <path android:name="band1" android:pathData="M10 15 L10 9" android:strokeWidth="1.5" />
    <path android:name="band2" android:pathData="M14 14 L14 8" android:strokeWidth="1.5" />
    <path android:name="band3" android:pathData="M18 12 L18 8" android:strokeWidth="1.5" />
    <!-- Tension lines: subtle vibration marks -->
    <path android:name="tension1" android:pathData="M11 13 L13 11" android:strokeWidth="1" android:strokeDasharray="2,2" />
    <path android:name="tension2" android:pathData="M15 11 L17 9" android:strokeWidth="1" android:strokeDasharray="2,2" />
</vector>
```

### 3.6 `ic_heimdall_sword_hofund.xml` — Sword Hofund (Approve, Decisive Action)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Blade: straight, double-edged, 16dp long -->
    <path android:name="blade"
        android:pathData="M12 4 L12 20"
        android:strokeWidth="2.5" android:strokeLineCap="round" />
    <!-- Fuller (center groove) -->
    <path android:name="fuller"
        android:pathData="M12 6 L12 18"
        android:strokeWidth="1" android:strokeLineCap="round" />
    <!-- Crossguard: Hofund means "Head" — distinctive T-shape -->
    <path android:name="crossguard"
        android:pathData="M4 12 L20 12"
        android:strokeWidth="3" android:strokeLineCap="round" />
    <!-- Guard terminals: flared -->
    <path android:name="guard_left" android:pathData="M4 10 L4 14" android:strokeWidth="2.5" />
    <path android:name="guard_right" android:pathData="M20 10 L20 14" android:strokeWidth="2.5" />
    <!-- Grip -->
    <path android:name="grip"
        android:pathData="M11 20 L11 22 L13 22 L13 20 Z"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Pommel: weighted -->
    <path android:name="pommel"
        android:pathData="M10 22 L14 22"
        android:strokeWidth="3" android:strokeLineCap="round" />
</vector>
```

**Animated variant** (on approve press): Blade extends 20→24dp (overshoot) + flash gold, 150ms ease-out.

### 3.7 `ic_heimdall_shield_rest.xml` — Shield at Rest (Done)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Shield shape: kite/heater, 16×18 centered -->
    <path android:name="shield"
        android:pathData="M12 4 L20 10 L20 20 L12 24 L4 20 L4 10 Z"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Central boss -->
    <path android:name="boss"
        android:pathData="M12 14 m-3,0 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
    <!-- Vertical ridge -->
    <path android:name="ridge"
        android:pathData="M12 8 L12 10"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
</vector>
```

### 3.8 `ic_heimdall_shield_raised.xml` — Shield Raised (Error, Defensive)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Shield angled back, defensive posture -->
    <path android:name="shield"
        android:pathData="M8 6 L18 10 L18 22 L12 26 L6 22 L6 10 Z"
        android:strokeWidth="2.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Boss -->
    <path android:name="boss" android:pathData="M12 15 m-3,0 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0" android:strokeWidth="1.5" />
    <!-- Impact marks: three diagonal slashes (animated on Error entry) -->
    <path android:name="slash1" android:pathData="M8 16 L12 12" android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="slash2" android:pathData="M12 16 L16 12" android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="slash3" android:pathData="M10 20 L14 16" android:strokeWidth="1.5" android:strokeLineCap="round" />
</vector>
```

### 3.9 `ic_heimdall_horse_gulltoppr.xml` — Golden-Maned Horse (Navigation)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Horse profile: elegant, trotting right -->
    <path android:name="body"
        android:pathData="M6 16 Q6 10 10 8 Q16 6 20 10 Q22 14 18 18 L6 18 Z"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Mane: flowing gold (separate path for gold tint) -->
    <path android:name="mane"
        android:pathData="M8 10 Q10 8 12 10 Q14 8 16 10 Q18 12 16 14"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Legs: two visible, staggered for trot -->
    <path android:name="leg_front" android:pathData="M10 18 L10 22" android:strokeWidth="2" />
    <path android:name="leg_back" android:pathData="M15 18 L15 22" android:strokeWidth="2" />
    <!-- Eye -->
    <path android:name="eye" android:pathData="M8 12 m-1,0 a1,1 0 1,0 2,0 a1,1 0 1,0 -2,0" android:strokeWidth="1.5" />
</vector>
```

**Animated variant** (on navigation): Legs alternate (trot cycle 400ms), mane flows.

### 3.10 `ic_heimdall_tower_himinbjorg.xml` — Watchtower (Dashboard)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Tower base -->
    <path android:name="base"
        android:pathData="M6 20 L18 20"
        android:strokeWidth="2" android:strokeLineCap="round" />
    <!-- Tower shaft: tapering -->
    <path android:name="shaft"
        android:pathData="M8 20 L9 6 L15 6 L16 20"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Crenellations (watchtower top) -->
    <path android:name="crenel1" android:pathData="M9 6 L9 4" android:strokeWidth="2" />
    <path android:name="crenel2" android:pathData="M12 6 L12 3" android:strokeWidth="2" />
    <path android:name="crenel3" android:pathData="M15 6 L15 4" android:strokeWidth="2" />
    <!-- Window: observation slit -->
    <path android:name="window"
        android:pathData="M11 10 L13 10 L13 14 L11 14 Z"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Bridge connection: line to right edge -->
    <path android:name="bridge_link"
        android:pathData="M18 10 L22 10"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeDasharray="4,2" />
</vector>
```

### 3.11 `ic_heimdall_rune_algiz.xml` — Elk-Sedge Rune ᛉ (Protection)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="16dp" android:height="16dp"
    android:viewportWidth="16" android:viewportHeight="16">
    <!-- Algiz: vertical stave with upward branches -->
    <path android:name="stave"
        android:pathData="M8 14 L8 2"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="branch_left"
        android:pathData="M8 5 L4 2"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="branch_right"
        android:pathData="M8 5 L12 2"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
</vector>
```

### 3.12 `ic_heimdall_rune_dagaz.xml` — Dawn Rune ᛞ (Breakthrough)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="16dp" android:height="16dp"
    android:viewportWidth="16" android:viewportHeight="16">
    <!-- Dagaz: two triangles hourglass -->
    <path android:name="upper"
        android:pathData="M2 6 L14 6 L8 14 Z"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <path android:name="lower"
        android:pathData="M2 10 L14 10 L8 2 Z"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
</vector>
```

---

## 4. Bifrost Icon Family — The Bridge's Glyphs

### 4.1 `ic_bifrost_bridge_arc.xml` — Three-Band Rainbow Bridge

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Upper band: FIRE (red) — burning, deterrent -->
    <path android:name="band_fire"
        android:pathData="M4 16 Q12 6 20 16"
        android:strokeWidth="3" android:strokeLineCap="round" />
    <!-- Middle band: AETHER (blue/cyan) — water/air, transit -->
    <path android:name="band_aether"
        android:pathData="M4 12 Q12 2 20 12"
        android:strokeWidth="3" android:strokeLineCap="round" />
    <!-- Lower band: VOID (purple/deep) — mystery, depth -->
    <path android:name="band_void"
        android:pathData="M4 8 Q12 -2 20 8"
        android:strokeWidth="3" android:strokeLineCap="round" />
    <!-- Support pillars: Himinbjörg (left) and Midgard (right) -->
    <path android:name="pillar_left"
        android:pathData="M4 16 L4 22"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="pillar_right"
        android:pathData="M20 16 L20 22"
        android:strokeWidth="1.5" android:strokeLineCap="round" />
</vector>
```

**Animated variant** (bottom screen ambient): Perlin-noise displacement on each band's control point, 8s loop. Fire band has subtle flicker (opacity 0.8→1.0).

### 4.2 `ic_bifrost_bridge_crossing.xml` — Figure Traversing (Action)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Bridge arcs (simplified, background) -->
    <path android:name="bridge_fire"
        android:pathData="M2 18 Q12 8 22 18"
        android:strokeWidth="2.5" android:strokeLineCap="round" android:opacity="0.4" />
    <path android:name="bridge_aether"
        android:pathData="M2 14 Q12 4 22 14"
        android:strokeWidth="2.5" android:strokeLineCap="round" android:opacity="0.4" />
    <path android:name="bridge_void"
        android:pathData="M2 10 Q12 0 22 10"
        android:strokeWidth="2.5" android:strokeLineCap="round" android:opacity="0.4" />
    <!-- Figure: stylized walker, centered on aether band -->
    <path android:name="figure"
        android:pathData="M12 10 L12 6 M10 8 L14 8 M10 10 L8 14 M14 10 L16 14"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Footfall sparks (animated on press) -->
    <path android:name="spark1" android:pathData="M10 14 L8 16" android:strokeWidth="1.5" />
    <path android:name="spark2" android:pathData="M14 14 L16 16" android:strokeWidth="1.5" />
</vector>
```

**Press animation**: Figure moves 12→14 X (step), sparks burst, bridge bands flash gold sequentially.

### 4.3 `ic_bifrost_bridge_broken.xml` — Bridge Shattered (Error)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Fire band: snapped in middle, ends curling -->
    <path android:name="fire_left"
        android:pathData="M2 18 Q8 10 10 14"
        android:strokeWidth="3" android:strokeLineCap="round" />
    <path android:name="fire_right"
        android:pathData="M14 14 Q16 10 22 18"
        android:strokeWidth="3" android:strokeLineCap="round" />
    <!-- Aether band: fragmented -->
    <path android:name="aether_frag1" android:pathData="M2 14 Q8 6 10 10" android:strokeWidth="2.5" android:opacity="0.6" />
    <path android:name="aether_frag2" android:pathData="M14 10 Q16 6 22 14" android:strokeWidth="2.5" android:opacity="0.6" />
    <!-- Void band: mostly gone -->
    <path android:name="void_frag" android:pathData="M8 10 Q12 4 16 10" android:strokeWidth="2" android:opacity="0.3" android:strokeDasharray="4,4" />
    <!-- Debris particles -->
    <path android:name="debris1" android:pathData="M11 16 L13 18" android:strokeWidth="1.5" />
    <path android:name="debris2" android:pathData="M13 16 L11 18" android:strokeWidth="1.5" />
    <path android:name="debris3" android:pathData="M10 12 L12 14" android:strokeWidth="1" />
    <path android:name="debris4" android:pathData="M14 12 L12 14" android:strokeWidth="1" />
</vector>
```

### 4.4 `ic_bifrost_three_bands.xml` — Mini Indicator (16×16)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="16dp" android:height="16dp"
    android:viewportWidth="16" android:viewportHeight="16">
    <path android:name="fire" android:pathData="M2 12 Q8 6 14 12" android:strokeWidth="2" android:strokeLineCap="round" />
    <path android:name="aether" android:pathData="M2 8 Q8 2 14 8" android:strokeWidth="2" android:strokeLineCap="round" />
    <path android:name="void" android:pathData="M2 4 Q8 -2 14 4" android:strokeWidth="2" android:strokeLineCap="round" />
</vector>
```

### 4.5 `ic_bifrost_flame_ward.xml` — Fire Ward (Security, Proxy Status)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Shield with flame motif -->
    <path android:name="shield"
        android:pathData="M12 2 L20 8 L20 18 L12 22 L4 18 L4 8 Z"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Flame in center -->
    <path android:name="flame"
        android:pathData="M12 16 Q12 10 8 8 Q12 6 16 8 Q12 10 12 16 Z"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Flame inner -->
    <path android:name="flame_inner"
        android:pathData="M12 14 Q12 10 10 8 Q12 7 14 8 Q12 10 12 14 Z"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
</vector>
```

### 4.6 `ic_bifrost_nine_worlds.xml` — Nine Realms (Project Switcher)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Yggdrasil trunk -->
    <path android:name="trunk"
        android:pathData="M12 20 L12 8"
        android:strokeWidth="2" android:strokeLineCap="round" />
    <!-- Branches: three main -->
    <path android:name="branch1" android:pathData="M12 10 L6 6" android:strokeWidth="1.5" />
    <path android:name="branch2" android:pathData="M12 10 L18 6" android:strokeWidth="1.5" />
    <path android:name="branch3" android:pathData="M12 14 L12 4" android:strokeWidth="1.5" />
    <!-- Nine worlds: small circles at branch ends and along trunk -->
    <path android:name="world1" android:pathData="M6 6 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0" android:strokeWidth="1" />
    <path android:name="world2" android:pathData="M18 6 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0" android:strokeWidth="1" />
    <path android:name="world3" android:pathData="M12 4 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0" android:strokeWidth="1" />
    <path android:name="world4" android:pathData="M12 8 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0" android:strokeWidth="1" />
    <path android:name="world5" android:pathData="M8 12 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0" android:strokeWidth="1" />
    <path android:name="world6" android:pathData="M16 12 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0" android:strokeWidth="1" />
    <path android:name="world7" android:pathData="M12 16 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0" android:strokeWidth="1" />
    <path android:name="world8" android:pathData="M8 18 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0" android:strokeWidth="1" />
    <path android:name="world9" android:pathData="M16 18 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0" android:strokeWidth="1" />
</vector>
```

**Animated variant** (on press): Worlds pulse sequentially clockwise from Asgard (top), 300ms stagger.

---

## 5. Session Icon Family

### 5.1 `ic_session_circle.xml` — Session Container

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <path android:name="circle"
        android:pathData="M12 12 m-10,0 a10,10 0 1,0 20,0 a10,10 0 1,0 -20,0"
        android:strokeWidth="2" android:strokeLineCap="round" />
    <!-- Status indicator: small dot at 10 o'clock (tinted by status) -->
    <path android:name="status_dot"
        android:pathData="M5 5 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0"
        android:strokeWidth="2" android:strokeLineCap="round" />
</vector>
```

### 5.2 `ic_session_subagent_branch.xml` — Child Session

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="16dp" android:height="16dp"
    android:viewportWidth="16" android:viewportHeight="16">
    <!-- Parent circle -->
    <path android:name="parent"
        android:pathData="M8 4 m-3,0 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0"
        android:strokeWidth="1.5" />
    <!-- Connecting line -->
    <path android:name="connect" android:pathData="M8 7 L8 12" android:strokeWidth="1.5" />
    <!-- Child circle -->
    <path android:name="child"
        android:pathData="M8 14 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0"
        android:strokeWidth="1.5" />
</vector>
```

### 5.3 `ic_session_approval_pending.xml` — Waiting on User

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Question mark in circle -->
    <path android:name="circle"
        android:pathData="M12 12 m-10,0 a10,10 0 1,0 20,0 a10,10 0 1,0 -20,0"
        android:strokeWidth="2" />
    <path android:name="question"
        android:pathData="M12 7 Q12 5 10 5 Q8 5 8 7 Q8 9 10 9 Q11 9 11 10 L11 13 M11 15 m-1,0 a1,1 0 1,0 2,0 a1,1 0 1,0 -2,0"
        android:strokeWidth="2" android:strokeLineCap="round" />
</vector>
```

### 5.4 `ic_session_tool_running.xml` — Tool Execution

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="20dp" android:height="20dp"
    android:viewportWidth="20" android:viewportHeight="20">
    <!-- Gear: 6 teeth -->
    <path android:name="gear"
        android:pathData="M10 10 m-6,0 a6,6 0 1,0 12,0 a6,6 0 1,0 -12,0"
        android:strokeWidth="1.5" />
    <path android:name="tooth1" android:pathData="M10 4 L10 2" android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="tooth2" android:pathData="M16 6 L18 4" android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="tooth3" android:pathData="M16 14 L18 16" android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="tooth4" android:pathData="M10 16 L10 18" android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="tooth5" android:pathData="M4 14 L2 16" android:strokeWidth="1.5" android:strokeLineCap="round" />
    <path android:name="tooth6" android:pathData="M4 6 L2 4" android:strokeWidth="1.5" android:strokeLineCap="round" />
    <!-- Inner hole -->
    <path android:name="hole"
        android:pathData="M10 10 m-2,0 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0"
        android:strokeWidth="1.5" />
</vector>
```

**Animated variant**: Gear rotates 360° over 1s linear, infinite.

### 5.5 `ic_session_tool_complete.xml` — Tool Done

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="20dp" android:height="20dp"
    android:viewportWidth="20" android:viewportHeight="20">
    <path android:name="circle"
        android:pathData="M10 10 m-8,0 a8,8 0 1,0 16,0 a8,8 0 1,0 -16,0"
        android:strokeWidth="1.5" />
    <path android:name="check"
        android:pathData="M6 10 L9 13 L14 7"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />
</vector>
```

---

## 6. Device Icon Family

### 6.1 `ic_device_thor.xml` — AYN Thor Silhouette

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Device body: dual-screen portrait -->
    <path android:name="body_top"
        android:pathData="M4 2 L20 2 L20 11 L4 11 Z"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <path android:name="hinge"
        android:pathData="M4 11 L20 11"
        android:strokeWidth="1" android:strokeDasharray="2,2" />
    <path android:name="body_bottom"
        android:pathData="M4 13 L20 13 L20 22 L4 22 Z"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Thor branding: lightning bolt on top screen -->
    <path android:name="bolt"
        android:pathData="M12 4 L10 8 L11 8 L9 12 L14 8 L13 8 L12 4 Z"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
</vector>
```

### 6.2 `ic_device_bifrost_proxy.xml` — Proxy Status

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Server box -->
    <path android:name="server"
        android:pathData="M4 6 L20 6 L20 18 L4 18 Z"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Rack lines -->
    <path android:name="rack1" android:pathData="M6 8 L18 8" android:strokeWidth="1" android:opacity="0.4" />
    <path android:name="rack2" android:pathData="M6 12 L18 12" android:strokeWidth="1" android:opacity="0.4" />
    <path android:name="rack3" android:pathData="M6 16 L18 16" android:strokeWidth="1" android:opacity="0.4" />
    <!-- Bridge arc from server to top-right (Thor) -->
    <path android:name="bridge"
        android:pathData="M20 12 Q26 6 26 2"
        android:strokeWidth="2" android:strokeLineCap="round" android:strokeDasharray="4,2" />
    <!-- Thor device at end -->
    <path android:name="thor_mini"
        android:pathData="M24 0 L28 0 L28 6 L24 6 Z" android:strokeWidth="1" />
</vector>
```

### 6.3 `ic_device_pairing_active.xml` — Horn + Bridge Linked

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <!-- Horn (left) -->
    <path android:name="horn"
        android:pathData="M3 18 Q3 12 6 10 Q9 8 13 8"
        android:strokeWidth="2" android:strokeLineCap="round" />
    <!-- Bridge arc connecting -->
    <path android:name="bridge"
        android:pathData="M13 8 Q16 4 21 8"
        android:strokeWidth="2" android:strokeLineCap="round" />
    <!-- Thor device (right) -->
    <path android:name="thor"
        android:pathData="M19 6 L23 6 L23 10 L19 10 Z"
        android:strokeWidth="1.5" android:strokeLineCap="round" android:strokeLineJoin="round" />
    <!-- Connection sparkles (animated) -->
    <path android:name="spark1" android:pathData="M15 6 L16 4" android:strokeWidth="1.5" />
    <path android:name="spark2" android:pathData="M17 6 L18 4" android:strokeWidth="1.5" />
</vector>
```

---

## 7. Implementation Checklist

- [ ] All static icons created as `VectorDrawable` in `res/drawable/`
- [ ] Animated icons created as `AnimatedVectorDrawable` in `res/drawable/`
- [ ] Pulse interpolator added to `res/interpolator/heimdall_pulse.xml`
- [ ] All icons use `android:strokeWidth="2"` (primary) or `1.5` (detail)
- [ ] No `android:fillColor` — all stroke-only for runtime tinting
- [ ] Icon names follow `ic_<family>_<name>.xml` convention
- [ ] Viewport 24×24 for standard, 16×16 for mini, 20×20 for inline
- [ ] Tint applied via `ImageVector.painter().apply { setTint(heimdallColors().stateWorking) }`
- [ ] Preview composable created for each icon family
- [ ] Accessibility: `contentDescription` set appropriately in Compose usage

---

## 8. Compose Usage Example

```kotlin
@Composable
fun SessionStatusIcon(status: SessionStatus, modifier: Modifier = Modifier) {
    val colors = heimdallColors()
    val painter = when (status) {
        SessionStatus.Idle -> painterResource("ic_heimdall_eye_open.xml")
        SessionStatus.Working -> AnimatedImageVector.animatedVectorResource("ic_heimdall_horn_sounding.xml")
        SessionStatus.Waiting -> painterResource("ic_heimdall_horn_waiting.xml")
        SessionStatus.Done -> painterResource("ic_heimdall_shield_rest.xml")
        SessionStatus.Error -> painterResource("ic_heimdall_shield_raised.xml")
    }
    val tint = statusColor(status)
    Icon(painter = painter, contentDescription = status.name, modifier = modifier.size(24.dp), tint = tint)
}
```

---

*Icon Spec v0.1 — Glyphs forged at Himinbjörg, tested on Bifrost.*
*Next: VectorDrawable production, AnimatedVectorDrawable implementation, Thor device validation.*