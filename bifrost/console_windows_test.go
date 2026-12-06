package main

import (
	"os/exec"
	"testing"
)

// A dial must not open a console window on the PC (issue #77).
func TestHideConsoleOpensNoWindow(t *testing.T) {
	cmd := exec.Command("hermes.exe")
	hideConsole(cmd)
	if cmd.SysProcAttr == nil || !cmd.SysProcAttr.HideWindow || cmd.SysProcAttr.CreationFlags&createNoWindow == 0 {
		t.Fatalf("hermes would open a console window: %+v", cmd.SysProcAttr)
	}
}
