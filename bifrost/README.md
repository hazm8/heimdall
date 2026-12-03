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
the same Windows user, so a LocalSystem service cannot work. To (re)install:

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
once a second for up to a minute, says so once in the log, and serves as soon as the
address arrives. Any other bind failure (a port already in use, a bad address) is
reported at once — the task's restart-on-failure covers those.

## Pair a Thor

```bash
./bifrost.exe pair --name thor --role operator   # prints a 10-char code, valid 5 minutes, once
./bifrost.exe devices
./bifrost.exe revoke --name thor                 # closes its live sockets at once
```

Type the code and `100.122.88.89:8790` into Heimdall's Setup screen.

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
