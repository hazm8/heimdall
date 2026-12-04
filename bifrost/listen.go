package main

import (
	"errors"
	"fmt"
	"log"
	"net"
	"syscall"
	"time"
)

const (
	bindRetryInterval = time.Second
	// A second is the right pace to notice Tailscale, but one log line a
	// second for an hour would bury the log it exists to make readable. The
	// wait says so every half minute, with the attempt count, so a reader can
	// still tell "still trying" from "stopped trying".
	bindReportInterval = 30 * time.Second
)

// wsaAddrNotAvailable is WSAEADDRNOTAVAIL. Windows reports it as a raw errno,
// while syscall.EADDRNOTAVAIL there is a synthetic constant Go never returns,
// so the raw value is what a bind failure actually carries.
const wsaAddrNotAvailable = syscall.Errno(10049)

// bindFunc is net.Listen, or a test's stand-in for it.
type bindFunc func(network, address string) (net.Listener, error)

// retry is how a bind waits: how often it tries, how often it says so, and
// when it gives up. A zero Deadline means it never does.
type retry struct {
	Interval    time.Duration
	ReportEvery time.Duration
	Deadline    time.Time
}

// waiting is one report from a bind that cannot succeed yet. It is what the
// daemon writes down, so "still waiting" is visible from outside the log.
type waiting struct {
	Attempts int
	Err      error
	Elapsed  time.Duration
	Until    time.Time // zero: no deadline
}

// addressNotAvailable says whether a bind failed because the address is not
// on this machine yet.
func addressNotAvailable(err error) bool {
	return errors.Is(err, syscall.EADDRNOTAVAIL) || errors.Is(err, wsaAddrNotAvailable)
}

// bindWhenReady binds addr, waiting for the machine to be ready for it.
//
// The scheduled task starts Bifrost at logon, before Tailscale has claimed the
// PC's address, and the bind fails with "the requested address is not valid
// in its context". That is readiness, not fault: wait for the address instead
// of exiting and leaving the Thor with no way in.
//
// It waits for as long as it takes. There is nothing to gain by giving up: the
// task has no execution time limit (ExecutionTimeLimit PT0S, see
// bifrost/README.md) so the scheduler will not kill the wait, the daemon is a
// background process that costs nothing to keep, and a cold boot whose
// Tailscale arrives late is exactly the case that locked the Thor out.
func bindWhenReady(addr string, report func(waiting)) (net.Listener, error) {
	return bindWithRetry(addr, net.Listen, retry{Interval: bindRetryInterval, ReportEvery: bindReportInterval}, report)
}

// bindWithRetry binds addr, trying again every Interval while the address is
// missing. Only an address that is not on the machine yet is waited for; any
// other failure is the caller's to report. report is called on the first
// failure and then at most every ReportEvery, so the daemon can record and say
// what is happening without writing a line a second.
func bindWithRetry(addr string, bind bindFunc, policy retry, report func(waiting)) (net.Listener, error) {
	start := time.Now()
	attempts := 0
	var lastReport time.Time
	for {
		attempts++
		ln, err := bind("tcp", addr)
		if err == nil {
			if attempts > 1 {
				log.Printf("bifrost: %s is ready now, after %s and %d attempts",
					addr, time.Since(start).Round(time.Second), attempts)
			}
			return ln, nil
		}
		if !addressNotAvailable(err) {
			return nil, err
		}
		now := time.Now()
		if !policy.Deadline.IsZero() && !now.Before(policy.Deadline) {
			return nil, fmt.Errorf("gave up after %s and %d attempts: %w",
				now.Sub(start).Round(time.Second), attempts, err)
		}
		if attempts == 1 || now.Sub(lastReport) >= policy.ReportEvery {
			lastReport = now
			w := waiting{Attempts: attempts, Err: err, Elapsed: now.Sub(start), Until: policy.Deadline}
			if report != nil {
				report(w)
			}
			say(addr, w)
		}
		time.Sleep(policy.Interval)
	}
}

// say puts one line in the log per report: what is missing, for how long, and
// whether that can go on forever.
func say(addr string, w waiting) {
	until := "it keeps trying until the address appears"
	if !w.Until.IsZero() {
		until = "it gives up at " + stamp(w.Until)
	}
	if w.Attempts == 1 {
		log.Printf("bifrost: %s is not on this machine yet (%v); waiting — %s", addr, w.Err, until)
		return
	}
	log.Printf("bifrost: still waiting for %s after %s (%v, %d attempts) — %s",
		addr, w.Elapsed.Round(time.Second), w.Err, w.Attempts, until)
}
