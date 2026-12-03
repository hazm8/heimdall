package main

import (
	"errors"
	"log"
	"net"
	"syscall"
	"time"
)

const (
	bindRetryInterval = time.Second
	// Five minutes, not one: on a cold boot Tailscale can take longer than a
	// minute to claim the address, and a logon task that gives up leaves the
	// Thor with no way in until someone notices. Waiting costs nothing here —
	// the daemon is a background task — while giving up costs a device.
	bindRetryTimeout = 5 * time.Minute
)

// wsaAddrNotAvailable is WSAEADDRNOTAVAIL. Windows reports it as a raw errno,
// while syscall.EADDRNOTAVAIL there is a synthetic constant Go never returns,
// so the raw value is what a bind failure actually carries.
const wsaAddrNotAvailable = syscall.Errno(10049)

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
func bindWhenReady(addr string) (net.Listener, error) {
	return bindWithRetry(addr, net.Listen, bindRetryInterval, time.Now().Add(bindRetryTimeout))
}

// bindWithRetry binds addr, trying again every interval until it works or the
// deadline passes. Only an address that is not on the machine yet is waited
// for; any other failure is the caller's to report.
func bindWithRetry(addr string, bind func(network, address string) (net.Listener, error), interval time.Duration, deadline time.Time) (net.Listener, error) {
	waiting := false
	for {
		ln, err := bind("tcp", addr)
		if err == nil {
			if waiting {
				log.Printf("bifrost: %s is ready now", addr)
			}
			return ln, nil
		}
		if !addressNotAvailable(err) {
			return nil, err
		}
		if !time.Now().Before(deadline) {
			return nil, err
		}
		if !waiting {
			waiting = true
			log.Printf("bifrost: %s is not on this machine yet (%v); waiting up to %s", addr, err, time.Until(deadline).Round(time.Second))
		}
		time.Sleep(interval)
	}
}
