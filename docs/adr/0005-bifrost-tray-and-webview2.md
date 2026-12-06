# Bifrost lives in the notification area, and draws its pop-up with WebView2

Bifrost runs as a windowless task at logon (#77). Nothing on the PC showed that it was
running, what state it was in, or let Harry pair a Thor without a console. Issue #78 adds
a notification-area mark and a small pop-up anchored bottom-right, matching the signed-off
mockup (`docs/mockup/bifrost-tray-v2.png`).

## Decision

- **The tray lives inside `bifrostd`.** It is not a second process. The daemon already
  owns the status record, the Device store and the live sockets, so the tray reads them
  directly; there is no IPC to build, authenticate or keep in step.
- **The icon is `fyne.io/systray`.** It is pure Go on Windows (no cgo), gives left-click,
  a right-click menu and icon replacement, and is the smallest library that does all
  three. Tint is set by replacing a generated 32×32 ICO.
- **The pop-up is a WebView2 window (`github.com/jchv/go-webview2`).** The mockup is
  HTML/CSS with embedded IBM Plex fonts; rendering the same markup in a native window
  would mean redrawing the design by hand and drifting from it. WebView2 is already
  installed on the PC (runtime 158), and `go-webview2` loads its own
  `WebView2Loader.dll`, so the build stays a single binary.
- **Pairing goes through the existing loopback admin route.** The pop-up's *New Pairing
  Code* calls `POST /codes` on `127.0.0.1` with the current Device's name and Role,
  exactly as `bifrost pair` does. It never starts pairing anywhere but the PC
  ([ADR-0003](0003-bifrost-device-security-model.md)), and the code is shown, never
  logged. "Regenerate" mints a new code for that Device; it does not revoke the Device
  first.
- **Windows-only code is in `_windows.go`.** The model, the HTML and the pairing client
  are ordinary Go and are tested on Linux CI; only the systray/WebView2/Win32 shell is
  behind the build tag. `tray_other.go` keeps the non-Windows build compiling and serving.

Pinned dependencies:

| Module | Version | Why |
|---|---|---|
| `fyne.io/systray` | `v1.12.2` | tray icon, click and menu on Windows without cgo |
| `github.com/jchv/go-webview2` | `v0.0.0-20260205173254-56598839c808` | WebView2 window with an embedded loader DLL |

## Considered options

- **A native Win32 window for the pop-up.** No web runtime, but the design would be
  redrawn in GDI and every future mockup change would be a second implementation.
  Rejected: the design is the product here, and HTML is its source.
- **`webview/webview` (the C library).** It needs cgo and a C toolchain on the build
  host. Rejected: `bifrost` is built with plain `go build`, and ADR-0003 made it one
  static binary with no runtime to install.
- **A tray in a separate helper process.** It would need an IPC channel and its own
  lifecycle, and could outlive or lag the daemon it describes. Rejected.
- **Only `bifrost status` in a console.** This is the status quo the issue exists to
  replace; a console window at logon is #77.

## Consequences

- The PC needs the WebView2 runtime. It ships with Windows 11 and is installed here.
  Without it there is no pop-up; the tray icon and `bifrost status` still carry the
  state, and the log names the WebView2 data directory and the likely cause.
- The tray cannot keep showing the mockup's red "exited" tint: the mark lives inside
  `bifrostd` and is removed when the process ends. A `stopped`/`exited` record maps to
  red for the instant before that happens; a person sees the icon disappear, and
  `bifrost status` reports the reason.
- A Windows build must use `-ldflags "-H windowsgui"` (#77), or the tray opens beside a
  console window.
- The pop-up is a second view of the same status record and Device store. It must not
  grow its own rules: state mapping, pairing and the record live in `bifrost/tray.go`
  and are tested there.
- "Hermes ready" is checked with `hermes gateway attach --json`, the same command a
  dial uses: at daemon start, and again when the pop-up opens if the answer is more
  than two minutes old. The minted ticket is discarded; the command is the readiness
  check, not a new route into Hermes.
- `go test ./...` on Linux does not exercise the Win32 shell. A change to
  `tray_windows.go` must be built for Windows and tried on the PC before it lands; the
  issue's screenshot verification is that check.
