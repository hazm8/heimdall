package main

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

// A daemon that stops leaves the reason on disk, where a reader can find it
// after the process, its log and its port are all gone.
func TestGaveUpIsRecordedSoSomeoneCanReadIt(t *testing.T) {
	dir := t.TempDir()
	w := newStatusWriter(dir)
	w.giveUp("cannot listen on 100.122.88.89:8790: bind: address already in use")

	s, err := readStatus(dir)
	if err != nil {
		t.Fatalf("read the record back: %v", err)
	}
	if s.State != statusExited {
		t.Fatalf("state = %q, want %q", s.State, statusExited)
	}
	if !strings.Contains(s.Reason, "address already in use") {
		t.Fatalf("reason = %q, does not say why it stopped", s.Reason)
	}
	if _, err := time.Parse(time.RFC3339, s.At); err != nil {
		t.Fatalf("at = %q, not a readable moment: %v", s.At, err)
	}
}

// Waiting is written down as it happens, with the attempt count and the
// deadline, so "still waiting" cannot be mistaken for "gave up".
func TestWaitingIsRecordedAndKeepsWhenItBegan(t *testing.T) {
	dir := t.TempDir()
	w := newStatusWriter(dir)

	w.waiting("100.122.88.89:8790", waiting{Attempts: 1, Err: notYetAvailable()})
	first, err := readStatus(dir)
	if err != nil {
		t.Fatalf("read the first record: %v", err)
	}
	if first.State != statusWaiting || first.Attempts != 1 || first.Address != "100.122.88.89:8790" {
		t.Fatalf("first record = %+v", first)
	}
	if first.Until != "" {
		t.Fatalf("until = %q, want empty: the wait has no deadline", first.Until)
	}
	if first.Since == "" {
		t.Fatal("the record does not say when the wait began")
	}

	time.Sleep(1100 * time.Millisecond) // a whole stamp apart, so a change is visible
	w.waiting("100.122.88.89:8790", waiting{Attempts: 61, Err: notYetAvailable()})
	later, err := readStatus(dir)
	if err != nil {
		t.Fatalf("read the second record: %v", err)
	}
	if later.Attempts != 61 {
		t.Fatalf("attempts = %d, want the latest count", later.Attempts)
	}
	if later.Since != first.Since {
		t.Fatalf("since moved from %q to %q; the wait began once", first.Since, later.Since)
	}
	if later.At == first.At {
		t.Fatal("at did not move; a reader cannot tell a fresh report from a stale one")
	}
}

// A record survives being read by a process that is not the daemon, and an
// empty data directory says so rather than inventing a state.
func TestReadingWithNoRecordIsAnError(t *testing.T) {
	if _, err := readStatus(t.TempDir()); !os.IsNotExist(err) {
		t.Fatalf("err = %v, want a missing-file error", err)
	}
}

// Failure to write the record must not stop the daemon: it still has a Thor to
// serve. The write is a warning.
func TestAStatusWriteFailureDoesNotPanic(t *testing.T) {
	dir := filepath.Join(t.TempDir(), "not-a-directory")
	if err := os.WriteFile(dir, []byte("in the way"), 0o600); err != nil {
		t.Fatal(err)
	}
	w := newStatusWriter(dir)
	w.giveUp("should not panic")
}

// The four questions an operator asks, answered from the record alone.
func TestAssess(t *testing.T) {
	now := time.Date(2026, 12, 4, 10, 30, 0, 0, time.UTC)
	stampAt := func(d time.Duration) string { return stamp(now.Add(d)) }

	for _, tc := range []struct {
		name        string
		record      status
		recorded    bool
		answers     bool
		wantOpen    bool
		wantIn      []string // substrings the headline and facts must contain
		wantHintHas string
	}{
		{
			name:     "listening and answering",
			record:   status{State: statusListening, Address: "100.122.88.89:8790", Since: stampAt(-time.Hour), At: stampAt(-time.Hour)},
			recorded: true,
			answers:  true,
			wantOpen: true,
			wantIn:   []string{"listening on 100.122.88.89:8790"},
		},
		{
			name:        "listening but nothing answers",
			record:      status{State: statusListening, Address: "100.122.88.89:8790", At: stampAt(-time.Minute)},
			recorded:    true,
			answers:     false,
			wantIn:      []string{"nothing answers", "stopped without saying why"},
			wantHintHas: "schtasks /run /tn Bifrost",
		},
		{
			name:     "waiting, freshly reported",
			record:   status{State: statusWaiting, Address: "100.122.88.89:8790", Reason: "bind: The requested address is not valid in its context.", Since: stampAt(-4 * time.Minute), At: stampAt(-10 * time.Second), Attempts: 240},
			recorded: true,
			wantIn:   []string{"waiting for 100.122.88.89:8790", "attempts at last report: 240", "requested address is not valid", "deadline: none"},
		},
		{
			name:        "waiting, but the daemon stopped reporting",
			record:      status{State: statusWaiting, Address: "100.122.88.89:8790", Reason: "bind: not available", Since: stampAt(-time.Hour), At: stampAt(-10 * time.Minute), Attempts: 7},
			recorded:    true,
			wantIn:      []string{"last report was 10m0s ago", "no longer running"},
			wantHintHas: "schtasks /run /tn Bifrost",
		},
		{
			name:        "gave up",
			record:      status{State: statusExited, Reason: "cannot listen on 100.122.88.89:8790: bind: address already in use", At: stampAt(-2 * time.Minute)},
			recorded:    true,
			wantIn:      []string{"gave up", "address already in use", "2m0s ago"},
			wantHintHas: "schtasks /run /tn Bifrost",
		},
		{
			name:        "stopped on request",
			record:      status{State: statusStopped, Reason: "stopped by hand", At: stampAt(-time.Minute)},
			recorded:    true,
			wantIn:      []string{"stopped on request", "stopped by hand"},
			wantHintHas: "schtasks /run /tn Bifrost",
		},
		{
			name:        "nothing recorded at all",
			recorded:    false,
			wantIn:      []string{"recorded nothing"},
			wantHintHas: "schtasks /run /tn Bifrost",
		},
	} {
		t.Run(tc.name, func(t *testing.T) {
			v := assess(tc.record, tc.recorded, tc.answers, now)
			if v.Open != tc.wantOpen {
				t.Fatalf("open = %v, want %v (%s)", v.Open, tc.wantOpen, v.Headline)
			}
			said := v.Headline + "\n" + strings.Join(v.Facts, "\n") + "\n" + v.Hint
			for _, want := range tc.wantIn {
				if !strings.Contains(said, want) {
					t.Errorf("verdict %q does not contain %q", said, want)
				}
			}
			if tc.wantHintHas != "" && !strings.Contains(v.Hint, tc.wantHintHas) {
				t.Errorf("hint %q does not say what to run (%q)", v.Hint, tc.wantHintHas)
			}
		})
	}
}
