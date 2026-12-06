package main

import (
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"
)

// New Pairing Code posts to the same loopback admin route `bifrost pair` uses,
// for the current Device, and shows state B (#78, acceptance 4).
func TestTrayMintsACodeThroughTheLoopbackAdmin(t *testing.T) {
	dir := t.TempDir()
	store, err := openStore(dir)
	if err != nil {
		t.Fatal(err)
	}
	seed, err := store.newCode(Operator, "thor")
	if err != nil {
		t.Fatal(err)
	}
	if _, _, err := store.redeem(seed); err != nil {
		t.Fatal(err)
	}
	ac, err := newAudit(dir)
	if err != nil {
		t.Fatal(err)
	}
	defer ac.close()
	admin := httptest.NewServer(adminHandler(store, ac, &sockets{}, "100.122.88.89:8790"))
	defer admin.Close()

	now := time.Date(2026, 12, 6, 21, 53, 0, 0, time.UTC)
	ctrl := newTrayController(store, &sockets{}, newStatusWriter(dir), admin.URL, "100.122.88.89:8790", func() error { return nil })
	ctrl.now = func() time.Time { return now }

	if err := ctrl.newCode(); err != nil {
		t.Fatalf("newCode: %v", err)
	}
	if !ctrl.pairing {
		t.Fatal("pop-up did not enter state B")
	}
	if len(ctrl.code) != pairCodeLength {
		t.Fatalf("code = %q, want %d characters", ctrl.code, pairCodeLength)
	}
	if !ctrl.expires.Equal(now.Add(pairCodeTTL)) {
		t.Fatalf("expires = %v, want %v", ctrl.expires, now.Add(pairCodeTTL))
	}
	if !strings.Contains(ctrl.html(), groupPairCode(ctrl.code)) {
		t.Fatal("state B does not show the new code in 4-3-3 groups")
	}
	store.mu.Lock()
	pending, live := store.pending[ctrl.code]
	store.mu.Unlock()
	if !live {
		t.Fatal("the code was not registered in the Device store")
	}
	if pending.name != "thor" || pending.role != Operator {
		t.Fatalf("code is for %q/%q, want thor/operator", pending.name, pending.role)
	}
}

// With no Device there is nothing to re-pair, and the tray must say so rather
// than minting a code for a name nobody has (#78).
func TestTrayRefusesToMintWithoutADevice(t *testing.T) {
	dir := t.TempDir()
	store, err := openStore(dir)
	if err != nil {
		t.Fatal(err)
	}
	var calls atomic.Int32
	admin := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		calls.Add(1)
	}))
	defer admin.Close()

	ctrl := newTrayController(store, &sockets{}, newStatusWriter(dir), admin.URL, "100.122.88.89:8790", func() error { return nil })
	if err := ctrl.newCode(); err == nil {
		t.Fatal("newCode succeeded with no Device")
	}
	if calls.Load() != 0 {
		t.Fatalf("admin was called %d times with no Device", calls.Load())
	}
	if strings.Contains(ctrl.html(), `data-action="pair">`) {
		t.Fatal("pair button should stay disabled with no Device")
	}
}

// The readiness line is a fact Bifrost checks, not a hopeful label (#78).
func TestTrayWaitingForHermesWhenTheProbeFails(t *testing.T) {
	dir := t.TempDir()
	store, err := openStore(dir)
	if err != nil {
		t.Fatal(err)
	}
	st := newStatusWriter(dir)
	st.listening("100.122.88.89:8790")
	ctrl := newTrayController(store, &sockets{}, st, "http://127.0.0.1:1", "100.122.88.89:8790", func() error {
		return errors.New("Hermes is not ready (starting)")
	})
	ctrl.probeHermes()

	model := ctrl.model()
	if model.State != stateWaiting || model.Headline != "Waiting for Hermes" {
		t.Fatalf("model = %v/%q, want waiting for Hermes", model.State, model.Headline)
	}
	if !model.Hermes.Known || model.Hermes.Ready {
		t.Fatalf("hermes readiness = %+v, want known and not ready", model.Hermes)
	}
}

// Cancel returns to the state the pop-up was showing, and forgets the code (#78,
// acceptance 4).
func TestTrayCancelLeavesThePairingState(t *testing.T) {
	dir := t.TempDir()
	store, err := openStore(dir)
	if err != nil {
		t.Fatal(err)
	}
	ctrl := newTrayController(store, &sockets{}, newStatusWriter(dir), "http://127.0.0.1:1", "100.122.88.89:8790", nil)
	ctrl.mu.Lock()
	ctrl.pairing = true
	ctrl.code = "K7QM4R2XVP"
	ctrl.mu.Unlock()

	ctrl.cancel()

	if ctrl.page().Pairing {
		t.Fatal("cancel left the pop-up in state B")
	}
	if strings.Contains(ctrl.html(), "K7QM 4R2 XVP") {
		t.Fatal("cancel left the Pairing Code on screen")
	}
}
