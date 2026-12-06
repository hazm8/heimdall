package main

import (
	"encoding/json"
	"fmt"
	"log"
	"os"
	"path/filepath"
	"sync"
	"time"
)

// The states Bifrost records. "waiting" and "listening" are alive; "exited"
// means it stopped and said why; "stopped" means it was asked to.
const (
	statusWaiting   = "waiting"
	statusListening = "listening"
	statusExited    = "exited"
	statusStopped   = "stopped"
)

// staleAfter is how long a "waiting" record may go without a fresh report
// before the daemon that wrote it is presumed gone. The wait reports every
// 30 seconds (bindReportInterval), so this allows four missed reports.
const staleAfter = 2 * time.Minute

// status is what Bifrost is doing right now. It is written to the data
// directory so that the answer to "is the Thor's way in open?" outlives the
// daemon that gave it: a Bifrost that stops without saying why is how the Thor
// was locked out for two hours on 2026-12-03.
//
// Until is when the daemon will give up waiting. It is empty when it will not,
// which is the normal case — the wait has no deadline (see listen.go).
type status struct {
	State    string `json:"state"`
	Address  string `json:"address,omitempty"`
	Reason   string `json:"reason,omitempty"`
	Until    string `json:"until,omitempty"`
	Since    string `json:"since,omitempty"`
	At       string `json:"at"`
	Attempts int    `json:"attempts,omitempty"`
}

// statusWriter records Bifrost's state on disk. Every write replaces the file
// atomically, so a reader never sees half a record.
type statusWriter struct {
	mu       sync.Mutex
	path     string
	state    string    // the last state written, so Since resets when it changes
	since    time.Time // when the current state began
	last     status    // the last record, for the in-process tray
	recorded bool
}

func newStatusWriter(dir string) *statusWriter {
	return &statusWriter{path: filepath.Join(dir, "status.json")}
}

// write records s. Failing to write is a warning, never a reason to stop: the
// daemon's job is still to serve the Thor.
func (w *statusWriter) write(s status) {
	now := time.Now()
	w.mu.Lock()
	defer w.mu.Unlock()
	if w.state != s.State {
		w.state = s.State
		w.since = now
	}
	s.Since = stamp(w.since)
	s.At = stamp(now)
	w.last, w.recorded = s, true
	raw, err := json.MarshalIndent(s, "", "  ")
	if err != nil {
		log.Printf("bifrost: cannot record status: %v", err)
		return
	}
	tmp := w.path + ".tmp"
	if err := os.WriteFile(tmp, raw, 0o600); err != nil {
		log.Printf("bifrost: cannot record status: %v", err)
		return
	}
	if err := os.Rename(tmp, w.path); err != nil {
		log.Printf("bifrost: cannot record status: %v", err)
	}
}

// waiting records that the address is not on this machine yet, and what the
// last attempt said.
func (w *statusWriter) waiting(addr string, wait waiting) {
	w.write(status{State: statusWaiting, Address: addr, Reason: wait.Err.Error(),
		Until: stampUnlessZero(wait.Until), Attempts: wait.Attempts})
}

// listening records that the Thor can reach the daemon now.
func (w *statusWriter) listening(addr string) {
	w.write(status{State: statusListening, Address: addr})
}

// stopped records a clean end, so a restart does not look like a crash later.
func (w *statusWriter) stopped(reason string) {
	w.write(status{State: statusStopped, Reason: reason})
}

// giveUp records why Bifrost is about to exit without serving. The reason is
// the whole point: without it the port simply closes and nobody knows why.
func (w *statusWriter) giveUp(reason string) {
	w.write(status{State: statusExited, Reason: reason})
}

// fatal records why Bifrost stopped, then stops it.
func (w *statusWriter) fatal(format string, args ...any) {
	reason := fmt.Sprintf(format, args...)
	w.giveUp(reason)
	log.Fatalf("bifrost: %s", reason)
}

// snapshot is the record the in-process tray draws, without a disk read.
func (w *statusWriter) snapshot() (status, bool) {
	w.mu.Lock()
	defer w.mu.Unlock()
	return w.last, w.recorded
}

// readStatus reads the state Bifrost last recorded. It works when the daemon
// is not running, which is the whole point of writing it down.
func readStatus(dir string) (status, error) {
	raw, err := os.ReadFile(filepath.Join(dir, "status.json"))
	if err != nil {
		return status{}, err
	}
	var s status
	err = json.Unmarshal(raw, &s)
	return s, err
}

// stamp is how a moment is written down: UTC, to the second, so two machines
// reading the same record agree on when it happened.
func stamp(t time.Time) string {
	return t.UTC().Format(time.RFC3339)
}

// stampUnlessZero records a moment, or nothing when there is no deadline.
func stampUnlessZero(t time.Time) string {
	if t.IsZero() {
		return ""
	}
	return stamp(t)
}

// verdict is what Bifrost's record means for the Thor: whether the way in is
// open, the facts behind that, and the command to run when it is not.
type verdict struct {
	Open     bool
	Headline string
	Facts    []string
	Hint     string
}

// assess turns the last record, and whether the device address answers right
// now, into a verdict. A record that says "listening" while nothing answers is
// how the daemon dies silently, so it is called out as such.
func assess(s status, recorded bool, answers bool, now time.Time) verdict {
	startBifrost := "To start it: schtasks /run /tn Bifrost"
	if !recorded {
		return verdict{
			Headline: "Bifrost has recorded nothing in the data directory.",
			Hint:     startBifrost,
		}
	}

	switch s.State {
	case statusListening:
		if !answers {
			return verdict{
				Headline: fmt.Sprintf("status.json says listening on %s, but nothing answers there.", s.Address),
				Facts:    []string{"recorded at " + ago(s.At, now)},
				Hint:     "It stopped without saying why. " + startBifrost,
			}
		}
		return verdict{
			Open:     true,
			Headline: fmt.Sprintf("Bifrost is listening on %s.", s.Address),
			Facts:    []string{"since " + ago(s.Since, now)},
		}

	case statusWaiting:
		facts := []string{
			"since " + ago(s.Since, now),
			"last report: " + ago(s.At, now),
			fmt.Sprintf("attempts at last report: %d", s.Attempts),
			"last attempt: " + s.Reason,
			"deadline: " + untilText(s.Until),
		}
		if age, ok := ageOf(s.At, now); ok && age > staleAfter {
			return verdict{
				Headline: fmt.Sprintf("Bifrost was waiting for %s, but its last report was %s ago.", s.Address, round(age)),
				Facts:    facts,
				Hint:     "It is no longer running. " + startBifrost,
			}
		}
		return verdict{
			Headline: fmt.Sprintf("Bifrost is waiting for %s — the address is not on this machine yet.", s.Address),
			Facts:    facts,
			Hint:     "It will serve as soon as Tailscale claims the address; nothing to run.",
		}

	case statusStopped:
		return verdict{
			Headline: "Bifrost stopped on request.",
			Facts:    []string{"at " + ago(s.At, now), "reason: " + s.Reason},
			Hint:     startBifrost,
		}

	default: // statusExited, or a record from a build that knew fewer states
		facts := []string{"at " + ago(s.At, now)}
		if s.Reason != "" {
			facts = append(facts, "reason: "+s.Reason)
		}
		if s.Until != "" {
			facts = append(facts, "deadline reached: "+s.Until)
		}
		return verdict{
			Headline: "Bifrost is not running: it gave up.",
			Facts:    facts,
			Hint:     startBifrost,
		}
	}
}

// ago says when something happened in a form a person can read: the moment,
// and how long ago that was.
func ago(at string, now time.Time) string {
	age, ok := ageOf(at, now)
	if !ok {
		return "an unknown time"
	}
	return fmt.Sprintf("%s (%s ago)", at, round(age))
}

// ageOf reads a recorded moment and how long before now it was.
func ageOf(at string, now time.Time) (time.Duration, bool) {
	t, err := time.Parse(time.RFC3339, at)
	if err != nil {
		return 0, false
	}
	return now.Sub(t), true
}

// untilText says when the wait ends. An empty Until means it does not.
func untilText(until string) string {
	if until == "" {
		return "none — it keeps trying until the address appears"
	}
	return until
}

// round keeps durations to a readable precision.
func round(d time.Duration) time.Duration { return d.Round(time.Second) }
