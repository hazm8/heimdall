//go:build !windows

package main

// startTray is a no-op where there is no notification area to draw in. The
// daemon still serves, and `bifrost status` remains the way to read its state.
func startTray(*trayController, string) {}
