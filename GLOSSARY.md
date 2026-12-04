# Heimdall

Heimdall is a handheld companion that watches over and steers Hermes agent work
running on a PC. This glossary is the project's shared language: use these terms
exactly in code, tests, issues and conversation.

## The system

**Heimdall**:
The Android app this repository builds.
_Avoid_: Thor Console, Thor app, the client

**Thor**:
The AYN Thor, the dual-screen Android handheld Heimdall runs on. Only ever the device, never the app.
_Avoid_: console, handheld (when the specific device is meant)

**Hermes**:
The agent system on the PC that actually runs Sessions, tools and commands.
_Avoid_: the backend, the server

**Bifrost**:
The thin proxy on the PC that admits Heimdall to Hermes: it checks device identity, limits what each device may do and records an audit trail.
_Avoid_: gateway, Hermes Gateway (Hermes already has a different thing called the gateway), server

## Work

**Profile**:
The Hermes profile a Session runs under on the PC; each profile has its own skills, memory and configuration, and names the agent in the Transcript.
_Avoid_: account, user, persona

**Project**:
A workspace on the PC (such as Bambi or Daughters of Eden) that groups related Sessions.
_Avoid_: workspace, folder, repo

**Session**:
One Hermes conversation and the work it drives, living on the PC.
_Avoid_: agent, chat, job, task (for the Session itself)

**Subagent**:
A Session started by another Session, which is its parent.
_Avoid_: child agent, worker

**Session Status**:
What a Session is doing right now: Idle, Working, Waiting, Done or Error.

**Idle**:
The Session is alive with nothing to do until it receives a Prompt.

**Working**:
The Session is actively thinking or running tools.

**Waiting**:
The Session is blocked on the user, usually an Approval or a question.
_Avoid_: paused, blocked

**Done**:
The Session finished its current work successfully.

**Error**:
The Session stopped because something failed.

**Attention**:
A signal that a Session deserves the user's eyes: it is Waiting, in Error, or has newly become Done.
_Avoid_: alert, notification, badge

**Approval**:
A request from Hermes for the user to allow or deny a sensitive action, such as running a command.
_Avoid_: permission request, confirmation

**Prompt**:
A message the user sends to a Session.
_Avoid_: command, input

**Refusal**:
The PC declining one call — a Prompt or an Approval — with its own reason, leaving
the Session as it was. Shown beside the Session until that Session's next call succeeds.
_Avoid_: error (when a refusal is meant), failure

**Transcript**:
The ordered history of a Session: Prompts, agent messages, reasoning, tool activity and output.
A Transcript that could not be read is a failed read, never an empty one: the two must not be confused.
_Avoid_: log, history, terminal output

## Interface

**Dashboard**:
The top-screen list of Sessions, with Subagents nested under their parents by default.
_Avoid_: home, session list

**Session Panel**:
One Session's summary card on the Dashboard: name, current task, status, latest output and Attention.
_Avoid_: card, tile, row

**Selection**:
The one Session currently highlighted on the Dashboard, which the Action Deck acts on.
_Avoid_: focus (that is Focus Mode), active session

**Focus Mode**:
The full top-screen view of one Session, showing its Transcript and detailed controls.
_Avoid_: detail view, terminal view

**Action Deck**:
The bottom-screen set of actions for the current context, such as the Selection or Focus Mode.
_Avoid_: toolbar, quick actions, bottom bar

**Composing**:
The state where the Prompt field on the Action Deck holds focus and the Thor's keyboard is up; the top screen still scrolls to touch, but its D-pad does nothing.
_Avoid_: typing mode, edit mode, input mode

**Connection State**:
What the link to Bifrost is doing: Connecting, Connected, Reconnecting or NotConnected. The top screen shows it; a revoked Device is NotConnected for good and returns to Setup.
_Avoid_: status (for the link), online, offline

## Security

**Device**:
A paired Thor (or other client) that Bifrost admits, identified by its own device token.
_Avoid_: client, user

**Role**:
What a Device may do through Bifrost: Viewer or Operator.
_Avoid_: permission level, scope

**Viewer**:
A Role that can read Sessions, Transcripts and Approvals but change nothing.
_Avoid_: read-only user

**Operator**:
A Role that can also send Prompts, interrupt and answer Approvals. Creating a Session is on no Role's list: a Thor cannot start a Session on the PC.
_Avoid_: admin

**Allowlist**:
The one list of the `hermes-gateway-v1` methods Heimdall may send, each with the minimum Role it needs. Bifrost denies anything not on it, whatever Role is asking.
_Avoid_: method map, permission table

**Pairing Code**:
A short, single-use code shown on the PC and typed on the Thor to enrol a new Device.
_Avoid_: PIN, password

## Controls

**Binding**:
The link between a physical control (button, stick, trigger) and an action in a given context.
_Avoid_: mapping, keybind

**Control Profile**:
A named, user-chosen set of Bindings.
_Avoid_: layout, preset, scheme
