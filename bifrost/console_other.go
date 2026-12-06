//go:build !windows

package main

import "os/exec"

// hideConsole is a no-op off Windows: there is no console window to open.
func hideConsole(*exec.Cmd) {}
