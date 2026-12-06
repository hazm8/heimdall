# Bifrost

The PC-side proxy the Thor reaches Hermes through. Design and threat model live in
[ADR-0003](../docs/adr/0003-bifrost-device-security-model.md); this file is only how
to build, install and drive it.

One Go binary, outside Gradle (`AGENTS.md`). It admits a device by token, refuses any
`hermes-gateway-v1` method outside that device's Role, writes one audit line per event,
and passes the frames through to Hermes's own `/api/ws` unchanged.

## Build

```bash
cd bifrost
go build -o bifrost.exe .                                   # console build: pair, revoke, devices
go build -ldflags "-H windowsgui" -o bifrostd.exe .         # no console window, for the task
go test ./...
go generate ./...                                            # the method table from link/protocol/allowlist.json
```

## The method allowlist

Bifrost admits only the methods in `link/protocol/allowlist.json`, each with the
minimum Role it needs (ADR-0003). That file is the only place the list is written
down: `allowlist_gen.go` is generated from it (`go generate ./...`), and the Thor's
adapter is generated from the same file, so the two cannot drift. A Go test fails
when the committed table no longer matches the policy.

A method that is not on the list is denied to every Role, `session.create` included:
a Thor cannot start a Session on the PC.

## Run

```bash
./bifrost.exe serve \
  -listen 100.122.88.89:8790 \        # the PC's Tailscale address, never 0.0.0.0
  -admin 127.0.0.1:8791 \             # loopback only: the pair/revoke/devices commands
  -data "%LOCALAPPDATA%\Bifrost" \    # devices.json, audit-*.jsonl, bifrost.log
  -hermes "M:\Hermes\hermes-agent\.hermes\bin\hermes.exe" \
  -log "%LOCALAPPDATA%\Bifrost\bifrost.log"
```

It runs as a **Task Scheduler task at logon**, as Harry — Hermes only mints tickets for
the same Windows user, so a LocalSystem service cannot work. The task must run the
`-H windowsgui` build (`bifrostd.exe`): a plain `go build` there opens a blank console
window at every logon (#77). To (re)install:

```powershell
$action = New-ScheduledTaskAction -Execute 'M:\Heimdall\bifrost\bifrostd.exe' -Argument 'serve -listen 100.122.88.89:8790 -admin 127.0.0.1:8791 -data "C:\Users\Harry\AppData\Local\Bifrost" -hermes "M:\Hermes\hermes-agent\.hermes\bin\hermes.exe" -log "C:\Users\Harry\AppData\Local\Bifrost\bifrost.log"'
$trigger = New-ScheduledTaskTrigger -AtLogOn -User "$env:USERNAME"
$settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -RestartCount 999 -RestartInterval (New-TimeSpan -Minutes 1) -ExecutionTimeLimit (New-TimeSpan -Seconds 0)
Register-ScheduledTask -TaskName 'Bifrost' -Action $action -Trigger $trigger -Settings $settings -Force
```

`schtasks /Create` is refused on this machine (access denied); `Register-ScheduledTask`
is not.

### Starting before Tailscale is up

At logon the task starts before Tailscale has claimed `100.122.88.89`, and the bind
fails with *"the requested address is not valid in its context"*. That is readiness,
not fault, so Bifrost waits for the address rather than exiting: it retries the bind
once a second for as long as it takes, says so in the log every half minute with the
attempt count, and serves as soon as the address arrives. Any other bind failure (a
port already in use, a bad address) is reported at once, in the log and in
`status.json`.

The wait has **no deadline**, on purpose. Widening a timeout only moves the cliff: on
2026-12-03 a cold boot outran the five minutes, and the daemon then closed the port,
wrote one line nobody reads and told nobody at all — the Thor was locked out for two
hours. Nothing is gained by giving up: the task has no execution time limit
(`ExecutionTimeLimit PT0S` below), so the scheduler cannot cut the wait short, and the
daemon costs nothing while it waits.

## Status: is the Thor's way in open?

The daemon records what it is doing in `status.json` in the data directory (next to
`devices.json`), and replaces the file atomically on every write. That answer outlives
the process: a Bifrost that is waiting, has stopped, or gave up leaves a reason on
disk instead of a closed port and a log nobody reads.

```bash
./bifrost.exe status          # what Bifrost is doing, and what to run if it is not serving
./bifrost.exe status -json    # the same record, for a machine
```

`bifrost status` prints one headline, the facts behind it (`since`, `attempts`, the
last bind error, the deadline) and, when the way in is closed, the command that opens
it again. It exits `0` only when the address is being served right now, so a scheduled
check is one line:

```powershell
bifrost.exe status; if ($LASTEXITCODE) { schtasks /run /tn Bifrost }
```

| Record | Meaning | What `bifrost status` says |
|---|---|---|
| `waiting` | the address is not on this machine yet; retrying every second | how long, how many attempts, the last bind error, and that there is no deadline |
| `listening` | serving the Thor | confirms the address answers |
| `exited` | stopped, with the reason | the reason, then `To start it: schtasks /run /tn Bifrost` |
| `stopped` | stopped on request (Ctrl-C in a console build) | says so, and how to start it |
| no file | never run here, or the wrong data directory | says so, and names the directory it looked in |

A killed daemon cannot write its own obituary, so `status` does not trust the file on
its own: it also dials the address. A record that says `listening` while nothing
answers is reported as *"it stopped without saying why"*, never as healthy.

## Pair a Thor

```bash
./bifrost.exe pair --name thor --role operator   # prints a 10-char code, valid 5 minutes, once
./bifrost.exe devices
./bifrost.exe revoke --name thor                 # closes its live sockets at once
```

Type the code and `100.122.88.89:8790` into Heimdall's Setup screen.

## The tray

On Windows, `bifrostd.exe` puts the Bifrost mark in the notification area. It is part
of the daemon, not a second process, so it reads the same Device store, live sockets
and `status.json`.

- The tint says what Bifrost is doing: ice when a Thor is connected, grey while
  listening, and amber while waiting for the address or for Hermes. The mockup's
  fourth, red tint is what a `stopped` or `exited` record maps to, but only for
  the instant between that record being written and the daemon ending: the mark
  belongs to `bifrostd`, so you see it disappear, not turn red. A Bifrost that
  stopped says why in `bifrost status`.
- Left-click opens a 340 px pop-up anchored bottom-right above the taskbar. It shows
  the connected Device and its Role, when it was last seen, whether Hermes is ready,
  the listen address, and **New Pairing Code**.
- **New Pairing Code** calls the loopback `POST /codes` route for the current Device,
  exactly as `bifrost pair` does, and shows the code in 4-3-3 groups with a five-minute
  countdown. Cancel returns to the previous state. The code is never written to a log.
  Re-pairing the same name replaces that Device's token when the code is redeemed.
- Esc or losing focus closes the pop-up. Right-click shows the tray menu; **Quit** stops
  Bifrost (the scheduled task's restart policy decides whether it comes back).
- "Hermes ready" is the last answer from `hermes gateway attach --json`: checked at
  start and again when the pop-up opens if the answer is stale. A failed check shows
  *not ready* and the tray turns amber.

The pop-up is drawn with WebView2 (`github.com/jchv/go-webview2`), so it renders the
signed-off mockup's own HTML/CSS and embedded IBM Plex fonts
([OFL](assets/IBM-Plex-OFL.txt)). The tray icon is `fyne.io/systray`. Both are pure Go,
so the build stays one binary with no cgo. The window's WebView2 data lives under
`webview2/` in the data directory. The PC needs the WebView2 runtime; Windows 11 has it.

Off Windows, this section does not apply: the daemon still serves and `bifrost status`
is the way to read it.

## Routes

| Route | Who | What |
|---|---|---|
| `GET /ws` | Thor, `Authorization: Bearer <token>` | the `hermes-gateway-v1` socket |
| `POST /pair` | Thor, on the Setup screen | `{code}` → `{token, name, role}` |
| `POST /codes`, `POST /revoke`, `GET /devices` | loopback admin | what the three commands call |

## Known costs

- A dial shells out to `hermes gateway attach --json`, which costs about 6 seconds (a
  Python CLI start). It is paid once per device socket, not per call. `mint()` is the
  single place to replace with a cheaper minting route.
- `allowlist_gen.go` holds the method table, generated from `link/protocol/allowlist.json`.
  A new Hermes method needs an entry there before a device can send it.
