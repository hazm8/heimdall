package main

import (
	"time"
)

// trayState is the one fact the notification-area tint carries: what Bifrost is
// doing for the Thor right now.
type trayState int

const (
	stateConnected trayState = iota
	stateListening
	stateWaiting
	stateExited
)

func (s trayState) String() string {
	switch s {
	case stateConnected:
		return "connected"
	case stateListening:
		return "listening"
	case stateWaiting:
		return "waiting"
	default:
		return "exited"
	}
}

// iconTint selects the generated ICO. The colours are the mockup's: ice for a
// live Thor, grey while listening, amber while waiting, red while the record
// says Bifrost has stopped. That last tint is momentary: the tray lives inside
// bifrostd and leaves with it, so in practice the mark disappears rather than
// staying red (#78, README "The tray").
type iconTint int

const (
	tintConnected iconTint = iota
	tintListening
	tintWaiting
	tintExited
)

func tintFor(state trayState) iconTint {
	switch state {
	case stateConnected:
		return tintConnected
	case stateListening:
		return tintListening
	case stateWaiting:
		return tintWaiting
	default:
		return tintExited
	}
}

// hermesReadiness is the last thing Bifrost learned about Hermes. Known is
// false until the first probe answers, so the pop-up can say "checking" rather
// than claiming a fact it does not have.
type hermesReadiness struct {
	Ready bool
	Known bool
	At    time.Time
}

// trayModel is everything the pop-up draws, without any Windows in it.
type trayModel struct {
	State    trayState
	Headline string
	Device   *Device
	Seen     seenAt
	Hermes   hermesReadiness
	Address  string
	Reason   string
}

// seenAt is when the Thor was last here, split where the mockup changes
// emphasis: state C lifts the time out of --dim, while "seen now" and
// "never seen" stay plain.
type seenAt struct {
	Lead string // the words, e.g. "last seen "
	Bold string // the part drawn in <b>, e.g. "21:45"
}

func (s seenAt) String() string { return s.Lead + s.Bold }

// describeTray turns Bifrost's own state into the tray's. The live socket list
// is the authority on "connected": status.json can lag a dial by a moment.
func describeTray(st status, recorded bool, listenAddr string, devices []Device, connected []string, hermes hermesReadiness, now time.Time) trayModel {
	m := trayModel{Device: currentDevice(devices, connected), Hermes: hermes, Address: listenAddr}
	if st.Address != "" {
		m.Address = st.Address
	}
	if !recorded || st.State == "" {
		m.State = stateWaiting
		m.Headline = "Starting"
		return m
	}
	if m.Device != nil && isConnected(connected, m.Device.Name) {
		m.State = stateConnected
		m.Headline = "Connected"
		m.Seen = seenAt{Lead: "seen ", Bold: "now"}
		return m
	}
	if st.State == statusListening {
		if m.Hermes.Known && !m.Hermes.Ready {
			m.State = stateWaiting
			m.Headline = "Waiting for Hermes"
			if m.Device != nil {
				m.Seen = lastSeen(m.Device.LastSeen, now)
			}
			return m
		}
		m.State = stateListening
		m.Headline = "Waiting for the Thor"
		if m.Device != nil {
			m.Seen = lastSeen(m.Device.LastSeen, now)
		} else {
			m.Seen = seenAt{Lead: "no Device paired yet"}
		}
		return m
	}
	if st.State == statusWaiting {
		m.State = stateWaiting
		m.Headline = "Waiting for the network"
		m.Reason = st.Reason
		if m.Device != nil {
			m.Seen = lastSeen(m.Device.LastSeen, now)
		}
		return m
	}
	m.State = stateExited
	m.Headline = "Bifrost is not running"
	m.Reason = st.Reason
	return m
}

// currentDevice is the Device the pop-up is about: one holding a live socket,
// or else the one seen most recently. With no Devices it is nil, and the
// pop-up says how to pair one.
func currentDevice(devices []Device, connected []string) *Device {
	var newest, live *Device
	for i := range devices {
		if newest == nil || devices[i].LastSeen > newest.LastSeen {
			newest = &devices[i]
		}
		if live == nil && isConnected(connected, devices[i].Name) {
			live = &devices[i]
		}
	}
	if live != nil {
		return live
	}
	return newest
}

func isConnected(names []string, want string) bool {
	for _, name := range names {
		if name == want {
			return true
		}
	}
	return false
}

// lastSeen is how the pop-up says when the Thor was last here. The time is the
// part the mockup lifts out of --dim; "never seen" has nothing to lift.
func lastSeen(ts int64, now time.Time) seenAt {
	if ts == 0 {
		return seenAt{Lead: "never seen"}
	}
	return seenAt{Lead: "last seen ", Bold: time.Unix(ts, 0).In(now.Location()).Format("15:04")}
}

// groupPairCode spaces a Pairing Code the way state B draws it: 4-3-3, so it
// can be read off the PC and typed on the Thor in one pass.
func groupPairCode(code string) string {
	if len(code) <= 4 {
		return code
	}
	if len(code) <= 7 {
		return code[:4] + " " + code[4:]
	}
	return code[:4] + " " + code[4:7] + " " + code[7:]
}
