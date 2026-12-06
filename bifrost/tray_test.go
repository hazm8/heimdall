package main

import (
	"bytes"
	"strings"
	"testing"
	"time"
)

// The tray tint is the one thing Harry reads without opening anything: the mark
// must say connected, listening, waiting or exited at a glance (#78).
func TestTrayStateIsConnectedWhenADeviceSocketIsLive(t *testing.T) {
	now := time.Date(2026, 12, 6, 21, 52, 0, 0, time.UTC)
	devices := []Device{{Name: "thor", Role: Operator, LastSeen: now.Unix()}}

	got := describeTray(
		status{State: statusListening, Address: "100.122.88.89:8790"},
		true, "100.122.88.89:8790", devices, []string{"thor"},
		hermesReadiness{Ready: true, Known: true, At: now}, now,
	)

	if got.State != stateConnected {
		t.Fatalf("state = %v, want connected", got.State)
	}
	if got.Headline != "Connected" {
		t.Fatalf("headline = %q, want Connected", got.Headline)
	}
	if got.Device == nil || got.Device.Name != "thor" {
		t.Fatalf("device = %+v, want thor", got.Device)
	}
	if got.Seen.String() != "seen now" {
		t.Fatalf("seen = %q, want seen now", got.Seen.String())
	}
	if tint := tintFor(got.State); tint != tintConnected {
		t.Fatalf("tint = %v, want connected", tint)
	}
}

// Listening with no socket is not an error: it is the normal resting state,
// and the pop-up names when the Thor was last here (#78).
func TestTrayStateIsListeningWhenNoThorIsConnected(t *testing.T) {
	now := time.Date(2026, 12, 6, 21, 52, 0, 0, time.UTC)
	devices := []Device{{Name: "thor", Role: Operator, LastSeen: now.Add(-7 * time.Minute).Unix()}}

	got := describeTray(
		status{State: statusListening, Address: "100.122.88.89:8790"},
		true, "100.122.88.89:8790", devices, nil,
		hermesReadiness{Ready: true, Known: true, At: now}, now,
	)

	if got.State != stateListening {
		t.Fatalf("state = %v, want listening", got.State)
	}
	if got.Headline != "Waiting for the Thor" {
		t.Fatalf("headline = %q, want Waiting for the Thor", got.Headline)
	}
	if got.Seen.String() != "last seen 21:45" {
		t.Fatalf("seen = %q, want last seen 21:45", got.Seen.String())
	}
	if tint := tintFor(got.State); tint != tintListening {
		t.Fatalf("tint = %v, want listening", tint)
	}
}

// Before Tailscale claims the address Bifrost waits, and the tray says so
// rather than looking broken (#78).
func TestTrayStateIsWaitingForTheAddress(t *testing.T) {
	now := time.Date(2026, 12, 6, 21, 52, 0, 0, time.UTC)

	got := describeTray(
		status{State: statusWaiting, Address: "100.122.88.89:8790", Reason: "the requested address is not valid in its context"},
		true, "100.122.88.89:8790", nil, nil,
		hermesReadiness{Ready: true, Known: true, At: now}, now,
	)

	if got.State != stateWaiting {
		t.Fatalf("state = %v, want waiting", got.State)
	}
	if got.Headline != "Waiting for the network" {
		t.Fatalf("headline = %q, want Waiting for the network", got.Headline)
	}
	if got.Reason == "" {
		t.Fatal("want the bind reason in the model")
	}
	if tint := tintFor(got.State); tint != tintWaiting {
		t.Fatalf("tint = %v, want waiting", tint)
	}
}

// A Bifrost that gave up must look different from one that is listening, or
// the tray would hide the exact failure status.json exists to surface (#78).
func TestTrayStateIsExitedWhenBifrostGaveUp(t *testing.T) {
	now := time.Date(2026, 12, 6, 21, 52, 0, 0, time.UTC)

	got := describeTray(
		status{State: statusExited, Reason: "cannot listen on 100.122.88.89:8790: address in use"},
		true, "100.122.88.89:8790", nil, nil,
		hermesReadiness{Ready: true, Known: true, At: now}, now,
	)

	if got.State != stateExited {
		t.Fatalf("state = %v, want exited", got.State)
	}
	if got.Headline != "Bifrost is not running" {
		t.Fatalf("headline = %q, want Bifrost is not running", got.Headline)
	}
	if got.Reason == "" {
		t.Fatal("want the exit reason in the model")
	}
	if tint := tintFor(got.State); tint != tintExited {
		t.Fatalf("tint = %v, want exited", tint)
	}
}

// Listening is not enough if Hermes itself is not ready: the way in is still
// shut, and the tray's waiting tint is what says so (#78).
func TestTrayStateIsWaitingWhenHermesIsNotReady(t *testing.T) {
	now := time.Date(2026, 12, 6, 21, 52, 0, 0, time.UTC)

	got := describeTray(
		status{State: statusListening, Address: "100.122.88.89:8790"},
		true, "100.122.88.89:8790", nil, nil,
		hermesReadiness{Ready: false, Known: true, At: now}, now,
	)

	if got.State != stateWaiting {
		t.Fatalf("state = %v, want waiting", got.State)
	}
	if got.Headline != "Waiting for Hermes" {
		t.Fatalf("headline = %q, want Waiting for Hermes", got.Headline)
	}
	if tint := tintFor(got.State); tint != tintWaiting {
		t.Fatalf("tint = %v, want waiting", tint)
	}
}

// The Thor is typed from a gamepad keyboard, so a Pairing Code is shown in the
// mockup's 4-3-3 groups (#78, state B).
func TestPairCodeIsGroupedFourThreeThree(t *testing.T) {
	if got := groupPairCode("K7QM4R2XVP"); got != "K7QM 4R2 XVP" {
		t.Fatalf("groupPairCode = %q, want %q", got, "K7QM 4R2 XVP")
	}
}

// The pop-up must be the signed-off design, not an approximation: the shipped
// tokens, embedded IBM Plex, and tone-only depth (#78, acceptance 6).
func TestPopupUsesTheShippedTokensAndTypography(t *testing.T) {
	html := renderPopup(trayPage{Now: time.Now(), Model: trayModel{
		State: stateConnected, Headline: "Connected",
		Device: &Device{Name: "thor", Role: Operator},
		Seen:   seenAt{Lead: "seen ", Bold: "now"}, Address: "100.122.88.89:8790",
		Hermes: hermesReadiness{Ready: true, Known: true},
	}})

	for _, want := range []string{
		"#0E1013", "#F2D42E", "#3D8BB8", "#A8CCE6", "#12171D",
		"IBM Plex Sans", "IBM Plex Mono", "data:font/woff2;base64,",
		"width:340px", "bifrostHide", "Escape",
	} {
		if !strings.Contains(html, want) {
			t.Fatalf("pop-up is missing %q", want)
		}
	}
	if strings.Contains(html, "box-shadow") {
		t.Fatal("pop-up uses a drop shadow; depth comes from tone only")
	}
}

// State A: the facts Harry needs without opening a console (#78).
func TestPopupShowsTheConnectedDevicesFacts(t *testing.T) {
	now := time.Date(2026, 12, 6, 21, 52, 0, 0, time.UTC)
	html := popupHTML(trayModel{
		State: stateConnected, Headline: "Connected",
		Device:  &Device{Name: "thor", Role: Operator},
		Seen:    seenAt{Lead: "seen ", Bold: "now"},
		Address: "100.122.88.89:8790",
		Hermes:  hermesReadiness{Ready: true, Known: true, At: now},
	}, now)

	for _, want := range []string{"Connected", "<b>thor</b> · Operator · seen now", "Hermes", "ready", "100.122.88.89:8790", "New Pairing Code"} {
		if !strings.Contains(html, want) {
			t.Fatalf("state A is missing %q", want)
		}
	}
}

// State C: running, no Thor. The last-seen time is the whole message (#78).
func TestPopupShowsWaitingForTheThor(t *testing.T) {
	now := time.Date(2026, 12, 6, 21, 52, 0, 0, time.UTC)
	html := popupHTML(trayModel{
		State: stateListening, Headline: "Waiting for the Thor",
		Device:  &Device{Name: "thor", Role: Operator},
		Seen:    seenAt{Lead: "last seen ", Bold: "21:45"},
		Address: "100.122.88.89:8790",
		Hermes:  hermesReadiness{Ready: true, Known: true, At: now},
	}, now)

	for _, want := range []string{"Waiting for the Thor", "last seen <b>21:45</b> · thor", "New Pairing Code"} {
		if !strings.Contains(html, want) {
			t.Fatalf("state C is missing %q", want)
		}
	}
}

// State B: the code, its groups, its expiry and the way out (#78).
func TestPopupShowsThePairingCodeAndCountdown(t *testing.T) {
	now := time.Date(2026, 12, 6, 21, 53, 0, 0, time.UTC)
	html := renderPopup(trayPage{
		Model: trayModel{State: stateListening, Headline: "Waiting for the Thor",
			Device: &Device{Name: "thor", Role: Operator}, Hermes: hermesReadiness{Ready: true, Known: true}},
		Now:     now,
		Pairing: true, Code: "K7QM4R2XVP", Expires: now.Add(pairCodeTTL),
	})

	for _, want := range []string{"K7QM 4R2 XVP", "single use", "Cancel", "expires 21:58", `data-expires="2026-12-06T21:58:00Z"`} {
		if !strings.Contains(html, want) {
			t.Fatalf("state B is missing %q", want)
		}
	}
}

// A Device name is user input from `bifrost pair --name`; it must never become
// markup (#78).
func TestPopupEscapesTheDeviceName(t *testing.T) {
	html := popupHTML(trayModel{
		State: stateConnected, Headline: "Connected",
		Device: &Device{Name: `<script>alert("x")</script>`, Role: Operator},
		Seen:   seenAt{Lead: "seen ", Bold: "now"},
	}, time.Now())

	if strings.Contains(html, `<script>alert("x")</script>`) {
		t.Fatal("Device name was not escaped")
	}
	if !strings.Contains(html, "&lt;script&gt;") {
		t.Fatal("escaped Device name is missing")
	}
}

// With no Device there is nothing to mint a code for, so the button says why
// instead of offering a dead action (#78).
func TestPopupDisablesPairingWithNoDevice(t *testing.T) {
	html := popupHTML(trayModel{State: stateListening, Headline: "Waiting for the Thor", Seen: seenAt{Lead: "no Device paired yet"}}, time.Now())

	if strings.Contains(html, `data-action="pair">`) {
		t.Fatal("pair button is enabled with no Device")
	}
	if !strings.Contains(html, "disabled") || !strings.Contains(html, "bifrost pair") {
		t.Fatal("pop-up does not explain how to pair a Device")
	}
}

// The mark is generated, not shipped: a 32×32 ICO whose dot carries the state
// colour the mockup names (#78, acceptance 2).
func TestTrayIconIsAValidICOWithTheStateColour(t *testing.T) {
	ico := trayIcon(tintExited)
	if len(ico) < 22+40 {
		t.Fatalf("icon is %d bytes, too short for an ICO", len(ico))
	}
	if got := int(ico[0]) | int(ico[1])<<8 | int(ico[2])<<16 | int(ico[3])<<24; got != 0x00010000 {
		t.Fatalf("ICONDIR = %#x, want type 1 count 1", got)
	}
	if ico[6] != 32 || ico[7] != 32 {
		t.Fatalf("icon is %dx%d, want 32x32", ico[6], ico[7])
	}
	if !bytes.Contains(ico, []byte{0x3A, 0x54, 0xE8, 0xFF}) {
		t.Fatal("exited icon does not contain the red dot #E8543A")
	}
	if bytes.Contains(trayIcon(tintConnected), []byte{0x3A, 0x54, 0xE8, 0xFF}) {
		t.Fatal("connected icon carries the exited dot")
	}
}

// A Device holding a live socket is the one the pop-up is about, even if
// another Device was seen more recently before it disconnected. Otherwise the
// most recently seen Device wins; with none it is nil (#78).
func TestCurrentDevicePrefersTheConnectedOne(t *testing.T) {
	devices := []Device{
		{Name: "thor", Role: Operator, LastSeen: 100},
		{Name: "spare", Role: Viewer, LastSeen: 200},
	}

	got := currentDevice(devices, []string{"thor"})
	if got == nil || got.Name != "thor" {
		t.Fatalf("currentDevice = %+v, want the connected thor", got)
	}
	if fallback := currentDevice(devices, nil); fallback == nil || fallback.Name != "spare" {
		t.Fatalf("fallback = %+v, want the most recently seen spare", fallback)
	}
}

// At logon the tray appears before the first status record exists; that is
// "starting", not "Bifrost is not running" (#78).
func TestTraySaysStartingBeforeTheFirstStatusWrite(t *testing.T) {
	model := describeTray(status{}, false, "100.122.88.89:8790", nil, nil, hermesReadiness{}, time.Now())

	if model.State != stateWaiting {
		t.Fatalf("state = %v, want waiting", model.State)
	}
	if model.Headline != "Starting" {
		t.Fatalf("headline = %q, want Starting", model.Headline)
	}
	if model.Address != "100.122.88.89:8790" {
		t.Fatalf("address = %q, want the listen address", model.Address)
	}
}
