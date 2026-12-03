package main

import (
	"bytes"
	"errors"
	"log"
	"net"
	"os"
	"runtime"
	"strings"
	"syscall"
	"testing"
	"time"
)

// notYetAvailable is the error a socket layer gives when the address is not
// on this machine: WSAEADDRNOTAVAIL on Windows, EADDRNOTAVAIL elsewhere.
func notYetAvailable() error {
	errno := syscall.EADDRNOTAVAIL
	if runtime.GOOS == "windows" {
		errno = syscall.Errno(10049)
	}
	return &net.OpError{Op: "listen", Net: "tcp", Err: os.NewSyscallError("bind", errno)}
}

// ready is a policy for a test that should never have to give up, and that
// wants every failed attempt reported: a zero ReportEvery reports each one.
func ready() retry {
	return retry{Interval: time.Millisecond}
}

// A logon start binds before Tailscale has claimed the address. The daemon
// must wait for the address rather than exit and leave the Thor with no way
// in. The address never changes: the last attempt is a real socket on it.
func TestBindWithRetryWaitsForTheAddress(t *testing.T) {
	const addr = "127.0.0.1:0"
	attempts := 0
	bind := func(network, address string) (net.Listener, error) {
		attempts++
		if attempts < 3 {
			return nil, notYetAvailable()
		}
		return net.Listen(network, address)
	}

	ln, err := bindWithRetry(addr, bind, ready(), nil)
	if err != nil {
		t.Fatalf("bind: %v", err)
	}
	ln.Close()
	if attempts != 3 {
		t.Fatalf("attempts = %d, want 3", attempts)
	}
}

// A port already in use is a real conflict, not a machine that is not ready
// yet: report it at once instead of waiting for an address that will not help.
func TestBindWithRetryReportsAConflictAtOnce(t *testing.T) {
	attempts := 0
	bind := func(network, address string) (net.Listener, error) {
		attempts++
		return nil, &net.OpError{Op: "listen", Net: "tcp", Err: os.NewSyscallError("bind", syscall.EADDRINUSE)}
	}

	if _, err := bindWithRetry("127.0.0.1:0", bind, ready(), nil); err == nil {
		t.Fatal("a conflict was swallowed")
	}
	if attempts != 1 {
		t.Fatalf("attempts = %d, want 1", attempts)
	}
}

// A policy with a deadline still has an end, and the error says so: the
// daemon's record and log are built from it.
func TestBindWithRetryGivesUpAtTheDeadline(t *testing.T) {
	attempts := 0
	bind := func(network, address string) (net.Listener, error) {
		attempts++
		return nil, notYetAvailable()
	}

	policy := ready()
	policy.Deadline = time.Now().Add(20 * time.Millisecond)
	_, err := bindWithRetry("127.0.0.1:0", bind, policy, nil)
	if err == nil {
		t.Fatal("the wait had no end")
	}
	if !strings.Contains(err.Error(), "gave up") {
		t.Fatalf("err = %v, does not say it gave up", err)
	}
	if attempts < 2 {
		t.Fatalf("attempts = %d, want more than one try", attempts)
	}
}

// The daemon does not give up on an address that is merely late: with no
// deadline it keeps trying while the machine catches up.
func TestBindWithRetryKeepsWaitingWithoutADeadline(t *testing.T) {
	attempts := 0
	bind := func(network, address string) (net.Listener, error) {
		attempts++
		if attempts < 50 {
			return nil, notYetAvailable()
		}
		return net.Listen("tcp", "127.0.0.1:0")
	}

	ln, err := bindWithRetry("127.0.0.1:0", bind, ready(), nil)
	if err != nil {
		t.Fatalf("bind: %v", err)
	}
	ln.Close()
	if attempts != 50 {
		t.Fatalf("attempts = %d, want 50 — it stopped early", attempts)
	}
}

func TestBindWithRetryPassesOnOtherErrors(t *testing.T) {
	want := errors.New("no route to host")
	bind := func(network, address string) (net.Listener, error) { return nil, want }

	if _, err := bindWithRetry("127.0.0.1:0", bind, ready(), nil); !errors.Is(err, want) {
		t.Fatalf("err = %v, want %v", err, want)
	}
}

// The real thing, not a hand-built error: binding an address this machine
// does not own is what the logon race looks like, and the daemon has to
// recognise it as "not ready yet" rather than a fault.
func TestAddressNotAvailableIsRecognisedFromARealBind(t *testing.T) {
	ln, err := net.Listen("tcp", "192.0.2.1:0") // TEST-NET-1: never a local address
	if err == nil {
		ln.Close()
		t.Skip("this machine binds addresses it does not own")
	}
	if !addressNotAvailable(err) {
		t.Fatalf("err = %v, not recognised as an address that is not on this machine", err)
	}
}

// The wait is reported to the daemon, which records it: the record is how a
// silent wait becomes visible.
func TestBindWithRetryReportsEveryAttemptItWaits(t *testing.T) {
	var reports []waiting
	attempts := 0
	bind := func(network, address string) (net.Listener, error) {
		attempts++
		if attempts < 3 {
			return nil, notYetAvailable()
		}
		return net.Listen("tcp", "127.0.0.1:0")
	}

	ln, err := bindWithRetry("127.0.0.1:0", bind, ready(), func(w waiting) { reports = append(reports, w) })
	if err != nil {
		t.Fatalf("bind: %v", err)
	}
	ln.Close()

	if len(reports) != 2 {
		t.Fatalf("reports = %d, want 2 (one per failed attempt)", len(reports))
	}
	if reports[0].Attempts != 1 || reports[1].Attempts != 2 {
		t.Fatalf("attempt numbers = %d, %d; want 1, 2", reports[0].Attempts, reports[1].Attempts)
	}
	if reports[0].Err == nil || !addressNotAvailable(reports[0].Err) {
		t.Fatalf("report carries %v, want the bind error", reports[0].Err)
	}
	if !reports[0].Until.IsZero() {
		t.Fatalf("report claims a deadline %v, want none", reports[0].Until)
	}
}

// The log says the wait is still going rather than falling silent for the
// hour it takes Tailscale to arrive.
func TestBindWithRetrySaysItIsStillWaiting(t *testing.T) {
	var said bytes.Buffer
	log.SetOutput(&said)
	defer log.SetOutput(os.Stderr)

	attempts := 0
	bind := func(network, address string) (net.Listener, error) {
		attempts++
		if attempts < 6 {
			return nil, notYetAvailable()
		}
		return net.Listen("tcp", "127.0.0.1:0")
	}

	ln, err := bindWithRetry("127.0.0.1:0", bind, ready(), nil)
	if err != nil {
		t.Fatalf("bind: %v", err)
	}
	ln.Close()

	says := strings.Count(said.String(), "is not on this machine yet")
	still := strings.Count(said.String(), "still waiting for")
	if says != 1 {
		t.Fatalf("the daemon said it started waiting %d times, want 1:\n%s", says, said.String())
	}
	if still == 0 {
		t.Fatalf("the daemon never said it was still waiting:\n%s", said.String())
	}
	if !strings.Contains(said.String(), "it keeps trying until the address appears") {
		t.Fatalf("the log does not say the wait has no deadline:\n%s", said.String())
	}
}

// The repeat is on a cadence, not on every attempt: an attempt a second for an
// hour would bury the log it exists to make readable.
func TestBindWithRetrySaysNothingBetweenReports(t *testing.T) {
	var said bytes.Buffer
	log.SetOutput(&said)
	defer log.SetOutput(os.Stderr)

	attempts := 0
	bind := func(network, address string) (net.Listener, error) {
		attempts++
		if attempts < 5 {
			return nil, notYetAvailable()
		}
		return net.Listen("tcp", "127.0.0.1:0")
	}

	policy := ready()
	policy.ReportEvery = time.Hour // one report for the whole wait
	ln, err := bindWithRetry("127.0.0.1:0", bind, policy, nil)
	if err != nil {
		t.Fatalf("bind: %v", err)
	}
	ln.Close()

	if n := strings.Count(said.String(), "waiting"); n != 1 {
		t.Fatalf("the daemon wrote %d waiting lines for %d attempts, want 1:\n%s", n, attempts, said.String())
	}
}
