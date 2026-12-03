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

	ln, err := bindWithRetry(addr, bind, time.Millisecond, time.Now().Add(time.Minute))
	if err != nil {
		t.Fatalf("bind: %v", err)
	}
	ln.Close()
	if attempts != 3 {
		t.Fatalf("attempts = %d, want 3", attempts)
	}
}

// A port already in use is a real conflict, not a machine that is not ready
// yet: report it at once instead of waiting a minute for nothing.
func TestBindWithRetryReportsAConflictAtOnce(t *testing.T) {
	attempts := 0
	bind := func(network, address string) (net.Listener, error) {
		attempts++
		return nil, &net.OpError{Op: "listen", Net: "tcp", Err: os.NewSyscallError("bind", syscall.EADDRINUSE)}
	}

	if _, err := bindWithRetry("127.0.0.1:0", bind, time.Millisecond, time.Now().Add(time.Minute)); err == nil {
		t.Fatal("a conflict was swallowed")
	}
	if attempts != 1 {
		t.Fatalf("attempts = %d, want 1", attempts)
	}
}

// The wait has an end: past the deadline the daemon gives up and says why.
func TestBindWithRetryGivesUpAtTheDeadline(t *testing.T) {
	attempts := 0
	bind := func(network, address string) (net.Listener, error) {
		attempts++
		return nil, notYetAvailable()
	}

	_, err := bindWithRetry("127.0.0.1:0", bind, time.Millisecond, time.Now().Add(20*time.Millisecond))
	if err == nil {
		t.Fatal("the wait had no end")
	}
	if attempts < 2 {
		t.Fatalf("attempts = %d, want more than one try", attempts)
	}
}

func TestBindWithRetryPassesOnOtherErrors(t *testing.T) {
	want := errors.New("no route to host")
	bind := func(network, address string) (net.Listener, error) { return nil, want }

	if _, err := bindWithRetry("127.0.0.1:0", bind, time.Millisecond, time.Now().Add(time.Minute)); !errors.Is(err, want) {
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

// The daemon must say it is waiting, once: not once per attempt, and not
// silently.
func TestBindWithRetrySaysOnceThatItIsWaiting(t *testing.T) {
	var said bytes.Buffer
	log.SetOutput(&said)
	defer log.SetOutput(os.Stderr)

	attempts := 0
	bind := func(network, address string) (net.Listener, error) {
		attempts++
		if attempts < 4 {
			return nil, notYetAvailable()
		}
		return net.Listen("tcp", "127.0.0.1:0")
	}

	ln, err := bindWithRetry("127.0.0.1:0", bind, time.Millisecond, time.Now().Add(time.Minute))
	if err != nil {
		t.Fatalf("bind: %v", err)
	}
	ln.Close()

	waits := strings.Count(said.String(), "is not on this machine yet")
	if waits != 1 {
		t.Fatalf("the daemon said it was waiting %d times, want 1:\n%s", waits, said.String())
	}
}
