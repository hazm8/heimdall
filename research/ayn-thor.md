# AYN Thor: research notes for Heimdall (Kotlin/Compose, dual-screen)

Researched 2026-11-29. Raw source captures are in `./raw/`.
**Labels:** [C] = confirmed by vendor/retailer spec or by source code/dumpsys-level docs from working projects. [D] = from developer docs that look reliable but are a single source. [S] = community speculation/inference.
Search note: `web_extract` was unavailable (search-only backend). Pages were fetched with curl (GitHub raw/API) or the browser (Retro Game Corps). Several search hits (shattered.io, heldgames, etc.) look like SEO/AI content, so I didn't rely on them.

---

## 1. Specs

| Item | Value | Label / source |
|---|---|---|
| SoC | Snapdragon 8 Gen 2 (SM8550-AB, Adreno 740) on Base/Pro/Max; **Snapdragon 865 (Adreno 650) on Thor Lite** | [C] ayntec.com product page; retrohandhelds.gg review; BDSA AYN_THOR.md |
| RAM / storage | Lite 8+128 (LPDDR4x); Base 8+128; Pro 12+256; Max 16+512 / 16+1TB (LPDDR5x, UFS 3.1 per AYN listing) | [C] https://www.ayntec.com/products/ayn-thor |
| Android | **Android 13 (SDK 33)** stock, arm64-v8a only. LineageOS builds exist (codename `odin2thor`), so treat newer API levels as an option, not the baseline. | [C] ayntec.com; BDSA doc (`ro.build.version.sdk=33`); https://wiki.lineageos.org/devices/odin2thor/ |
| Board codename | `kalama` (platform); Build.MODEL `"AYN Thor"` | [D] BDSA AYN_THOR.md |
| Top screen | 6.0" AMOLED **touch**, 1920×1080 (16:9), 120 Hz (60/120 modes), displayId **0** = `Display.DEFAULT_DISPLAY`, 369 dpi → ~833×444 dp (app bounds 1920×1025 because of a 55 px nav bar) | [C] vendor spec; [D] BDSA dumpsys table |
| Bottom screen | 3.92" AMOLED **touch**, 1240×1080 (~8:7, 1.148:1), displayId **4**, 369 dpi → ~538×444 dp. **Refresh rate conflict:** marketing and reviews say **60 Hz**; BDSA's dumpsys table lists 60/120 Hz modes. Plan for 60. | [C] hothardware/DROIX (60 Hz, 1080×1240); [D] BDSA (displayId 4, 120 Hz mode) |
| Both touch? | **Yes.** Both panels are touch, and each has its own touchscreen evdev bound to its display viewport. The bottom touch can be disabled by the vendor property `sys.temp.disabled.touch` (`"0,1"`). | [C] ayntec.com ("AMOLED Touch Display (Bottom Screen)"); [D] BDSA §6.1 |
| Other | 6000 mAh, Hall sticks with RGB rings, Hall triggers, fan, lid Hall sensor (SW_LID), dedicated **AYN** key | [C] vendor |

Sources:
- https://www.ayntec.com/products/ayn-thor
- https://hothardware.com/news/ayn-thor-dual-screen-handheld-oled-and-snapdragon
- https://retrohandhelds.gg/ayn-thor-review
- https://github.com/stormpanda/better-dual-screen-assistant/blob/main/docs/devices/AYN_THOR.md

---

## 2. How the two screens reach apps (the key risk)

### Confirmed facts
1. **The bottom screen is a standard secondary Android `Display`** (displayId 4, flagged as presentation-capable), and DisplayManager enumerates it. The top screen is the default display (0). On the Thor the top screen is primary; on the AYANEO Pocket DS / Retroid dual-screen attachment the roles are reversed, so never hard-code which screen is which. [C] Retro Game Corps guide (https://retrogamecorps.com/2025/10/27/dual-screen-android-handheld-guide/); BDSA doc.
2. **One app can drive both screens at once with the stock `android.app.Presentation` API.** Several open-source apps ship this way:
   - **Azahar** (3DS emulator), `SecondaryDisplay.kt`: picks the display with `FLAG_PRESENTATION`, not `FLAG_PRIVATE`, and `displayId != current`, and prefers displays whose name differs from the default (the Odin 2 has a phantom virtual display). It then shows a `Presentation` that holds a `SurfaceView`, listens to `DisplayManager.DisplayListener` for add/remove/change, catches `BadTokenException`/`InvalidDisplayException`, and keeps a hidden VirtualDisplay as a fallback. The window flags are `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL | FLAG_KEEP_SCREEN_ON`, and touch on the bottom screen is handled through `setOnTouchListener`. [C] https://raw.githubusercontent.com/azahar-emu/azahar/master/src/android/app/src/main/java/org/citra/citra_emu/display/SecondaryDisplay.kt
   - **ChronoDuo** (Chrono Trigger dual-screen host, developed on the Thor Lite): "drives the second screen through Android's standard `Presentation` API". [C] https://github.com/kalenjohnson/chrono-duo
   - **AynThorSecondScreen** (Minecraft HUD companion): needs "any Android device that reports a second presentation-category display". [C] https://github.com/exojosh/AynThorSecondScreen
   - **balatro-dualscreen** uses the Presentation API. [D] https://deepwiki.com/rosbean/balatro-dualscreen
   - Dusklight dev comment: "the only way to get a Surface tied to a specific second Display on android is DisplayManager + Presentation". [D] https://github.com/TwilitRealm/dusklight/issues/2562
3. **Multi-display activity launching also works.** Display 4 has its own `DefaultTaskDisplayArea` that hosts ordinary fullscreen activities. `ActivityOptions.setLaunchDisplayId(4)` puts an Activity there, so you get one app task per screen, and the same app can own an Activity on each. The OS (stock Dual Screen Assistant, Mjolnir, Jarngreipr) moves or swaps tasks between displays. [D] Megingiard ARCHITECTURE.md: `MainActivity` runs on display 4 through `LaunchTrampolineActivity` + `setLaunchDisplayId`, and settings overlays launch on display 0. BDSA `moveRootTaskToDisplay`.
4. **Focus is global, not per display (Android 13 default).** Key and gamepad events go to the focused window on the *top-focused display*. Touching a focusable window on the bottom screen moves focus there, and the controller follows. Megingiard works around this by setting `FLAG_NOT_FOCUSABLE` on its bottom Activity and adding a `PrimaryFocusAnchorActivity` that bounces focus back to display 0. BDSA uses `FLAG_LOCAL_FOCUS_MODE` for its bottom overlay windows. There is also a vendor "Screen Focus Lock" (`Settings.System screen_focus_lock` / `enable_system_key_focus_lock`) that pins input to display 0 or 4. [D] Megingiard and BDSA AYN_THOR.md.
5. **Pitfalls on display 4** [D, BDSA]: never set `FLAG_LAYOUT_NO_LIMITS` on display-4 windows (Android 13 lays them out at display 0's 1920 px width and clips them). Build window contexts with `createDisplayContext(display4)`. The IME may open on the wrong screen; the Minecraft companion draws its own keyboard for this reason.

### Community and unknowns
- [S] Closed-source frontends (Cocoon, iiSU, Beacon in dual mode, Daijisho) don't publish their mechanism. Users report launches landing "on top & bottom" or on the wrong screen, which suggests a mix of Presentation and `setLaunchDisplayId` behind vendor task routing. Unverified.
- [S] Compose in a `Presentation`: you need a `ComposeView` plus a `LifecycleOwner`/`SavedStateRegistryOwner` (and a ViewModelStoreOwner if needed) wired to the presentation's decor view, because a Dialog isn't a ComponentActivity. The pattern is well documented (https://medium.com/@ibrahimethemsen/using-android-presentation-api-with-jetpack-compose-998adeae1130, https://stackoverflow.com/questions/67299604). Megingiard ("rendering Jetpack Compose over ... Presentations") is a Thor-specific example.
- [S] The bottom display could turn off (`dual_screen_display_mode=1`, or the AYN key long-press blanks it) or be invalidated. Blanking is done by setting brightness to -1 plus an overlay, so the Display may still report as present. Handle `onDisplayRemoved` and `onDisplayChanged` anyway.

---

## 3. Controller input

- [C/D] The built-in pad is an ordinary Android input device, so you get standard `KeyEvent` (`KEYCODE_BUTTON_A/B/X/Y/L1/R1/...`, DPAD) and `MotionEvent` (`AXIS_X/Y/Z/RZ`, `AXIS_HAT_X/Y`, triggers). From dumpsys on a Thor: name **"Odin Controller"**, vendor `0x2020`, product `0x0111`, key layout `Vendor_2020_Product_0111.kl`. https://git.eden-emu.dev/P1R4N351/hwaoi-android/src/branch/main/android/app/src/main/java/dev/nxnative/android/OdinPad.java
- **Quirk: ABXY style switch.** In the default "Odin" style, buttons report by their *printed Nintendo-layout label* (BUTTON_A is the right-hand button). In "Xbox" style they report by position. The property name differs between sources: `Settings.System temp_abxy_layout_mode` (0 = Xbox, 1 = Odin, 2 = Disconnect, per BDSA/Megingiard) vs `persist.sys.gamepad.type` (per the OdinPad.java author, who notes the Xbox value is inferred, not observed). Resolve this on device with `adb shell settings get system temp_abxy_layout_mode` and `getprop persist.sys.gamepad.type`. **Heimdall should offer a "swap confirm/back" setting rather than trust keycodes.**
- **Quirk: "Disconnect" mode** detaches the gamepad, and users report "controls don't work in Android games" when it's set. The vendor key mapper (`com.odin.mapping`) can also remap.
- **Trigger mode** (`trigger_input_mode`): analog only / digital only / both. The two docs give conflicting enum values. Handle both `AXIS_LTRIGGER/RTRIGGER` (or `AXIS_BRAKE/GAS`) *and* `KEYCODE_BUTTON_L2/R2`. A Warframe forum report describes an L2/R2 bug on the Thor.
- The **AYN key** isn't a KeyEvent. The stock assistant receives it as the broadcast `action.tcc.button.key.event` (extras `key_action_down`, `key_isLongPress`). Treat it as reserved.
- **Compose quirk confirmed on the Thor:** a touch puts the window into touch mode and Compose drops focus, after which the D-pad does nothing until you tap something focusable. `requestInputMode(Keyboard)` + `requestFocus()` didn't reliably recover it. https://github.com/mattias800/spela/issues/1194. Megingiard's GAMEPAD_NAVIGATION.md describes a working design: intercept in `dispatchKeyEvent`, track input modality, convert stick/hat axes into repeated DPAD events, hoist focus keys per depth, and restore focus explicitly.

---

## 4. Community and dev resources
- r/AynThor dual-screen project compilations: https://www.reddit.com/r/AynThor/comments/1v5v2qd/ and https://www.reddit.com/r/AynThor/comments/1vkvnek/
- Curated list: https://github.com/codm2000/Dual-Screen-Games · https://andreyvelsk.github.io/GAFT/ · GitHub topic https://github.com/topics/ayn-thor (~116 repos)
- **Megingiard** (Compose, bottom-screen companion; architecture and gamepad-nav docs are the best Thor-specific dev reference): https://github.com/stormpanda/megingiard
- **Better Dual Screen Assistant** (source-available; best hardware/settings reference): https://github.com/stormpanda/better-dual-screen-assistant
- Retro Game Corps dual-screen guide (emulator settings, e.g. Azahar/melonDS/DraStic "External Display Screen > Bottom Screen"): https://retrogamecorps.com/2025/10/27/dual-screen-android-handheld-guide/
- Tools that assign apps to screens: Mjolnir (home-button automation) and Jarngreipr (launcher with multiple screen modes).
- Emulators: Azahar (Presentation + SurfaceView, open source, the reference implementation), melonDS Android and DraStic (an "External display" setting picks the screen; a DraStic fork added Thor bottom-touch support), Cemu, Eden. Frontends: Cocoon (3DS-style dual-screen, closed), iiSU, Beacon, ES-DE (+ companion), Daijisho.
- Other: WEMU socket companions (JoeCorrell/AYN-Thor-Dualscreen-Mods). Game and companion pairs talk over loopback sockets: Minecraft uses `127.0.0.1:48291`, Stardew uses `ws://127.0.0.1:7786`.

---

## 5. Recommendation for Heimdall

**Primary architecture: one process, one `ComponentActivity` on display 0 (top dashboard), plus a `Presentation` on display 4 (bottom quick actions) hosting a `ComposeView`. Both share one ViewModel/state holder.**
- The Presentation window gets `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL` (the Azahar pattern). Bottom-screen *touch* still works, and the gamepad stays bound to the top Activity's focus.
- Gamepad control of the bottom actions: don't rely on Compose focus crossing windows. Route all keys through `Activity.dispatchKeyEvent` into your own input state machine, e.g. a shoulder or Select button toggles "bottom-panel mode", then the D-pad moves a *virtual* selection (state-driven highlight, not Compose focus) in the bottom UI.
- Use the Azahar selection logic for the display: presentation flag, not private, not the current display, prefer a distinct name. React to DisplayListener events, and fall back to a single-screen layout when no secondary display exists. This also covers Pocket DS / Retroid, where the roles are reversed.
- Wire `LifecycleOwner`, `SavedStateRegistryOwner` and `ViewModelStoreOwner` into the Presentation's decor view so the ComposeView works.

**Alternative:** two Activities, the second launched with `setLaunchDisplayId(4)`. Each window is fully independent (own IME, own back stack), but focus jumps on every bottom touch unless you use the `FLAG_NOT_FOCUSABLE` + focus-anchor workaround. The OS and launchers can also move or swap the task. Use this only if the bottom screen must work as a standalone app.

**Confidence:** high (~85%) that one Compose app can drive both screens at once through Presentation. Multiple shipping open-source Thor apps do it, and the displayId/flags are documented. Medium (~65%) on the input details (ABXY property names, trigger enums, how focus behaves with the vendor focus lock). Verify these on device first with `adb shell dumpsys display`, `dumpsys input`, and `settings list system | grep -i -E "abxy|trigger|focus|dual"`.
