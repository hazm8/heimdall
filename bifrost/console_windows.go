package main

import (
	"os/exec"
	"syscall"
)

// createNoWindow is CREATE_NO_WINDOW from the Win32 process-creation flags.
const createNoWindow = 0x08000000

// hideConsole stops a console child (hermes.exe) from opening its own window
// when Bifrost runs as the windowless task build: without it every dial
// flashes a console for the ~6 s the CLI takes to start.
func hideConsole(cmd *exec.Cmd) {
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: createNoWindow}
}
