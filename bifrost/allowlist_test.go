package main

import (
	"encoding/json"
	"os"
	"path/filepath"
	"testing"
)

// The one allowlist: link/protocol/allowlist.json. Bifrost's table and the
// Thor's adapter are both generated from it, so neither can name a method the
// other does not. These tests are the check that fails when they drift.
const policyPath = "../link/protocol/allowlist.json"

func readPolicy(t *testing.T) map[string]Role {
	t.Helper()
	raw, err := os.ReadFile(filepath.FromSlash(policyPath))
	if err != nil {
		t.Fatalf("read the policy: %v", err)
	}
	var roles map[string]string
	if err := json.Unmarshal(raw, &roles); err != nil {
		t.Fatalf("parse the policy: %v", err)
	}
	out := make(map[string]Role, len(roles))
	for method, role := range roles {
		switch Role(role) {
		case Viewer, Operator:
			out[method] = Role(role)
		default:
			t.Fatalf("%s asks for an unknown role %q", method, role)
		}
	}
	return out
}

func TestAllowlistIsThePolicy(t *testing.T) {
	want := readPolicy(t)
	if len(methods) != len(want) {
		t.Fatalf("Bifrost admits %d methods, the policy names %d", len(methods), len(want))
	}
	for method, role := range want {
		if methods[method] != role {
			t.Errorf("%s needs %s, Bifrost gives it %s", method, role, methods[method])
		}
	}
}

func TestAllowlistIsExactlyTheMethodsTheAdapterSends(t *testing.T) {
	raw, err := os.ReadFile(filepath.FromSlash("../link/protocol/gateway-contract.openrpc.json"))
	if err != nil {
		t.Fatalf("read the contract: %v", err)
	}
	var contract struct {
		Methods []struct {
			Name string `json:"name"`
		} `json:"methods"`
	}
	if err := json.Unmarshal(raw, &contract); err != nil {
		t.Fatalf("parse the contract: %v", err)
	}
	pinned := make(map[string]bool, len(contract.Methods))
	for _, method := range contract.Methods {
		pinned[method.Name] = true
	}
	if len(pinned) != len(methods) {
		t.Fatalf("the adapter sends %d methods, Bifrost admits %d", len(pinned), len(methods))
	}
	for method := range methods {
		if !pinned[method] {
			t.Errorf("Bifrost admits %s, which the adapter never sends", method)
		}
	}
}

// The tripwire on ADR-0003: the nine methods, and the Role each one needs.
// Weakening a minimum here has to be a deliberate edit, not a side effect.
func TestAllowlistKeepsTheNineMethodsAndTheirMinimums(t *testing.T) {
	want := map[string]Role{
		"session.list":        Viewer,
		"session.active_list": Viewer,
		"session.history":     Viewer,
		"projects.tree":       Viewer,
		"session.resume":      Operator,
		"prompt.submit":       Operator,
		"session.interrupt":   Operator,
		"approval.respond":    Operator,
		"client.capabilities": Operator,
	}
	got := readPolicy(t)
	if len(got) != len(want) {
		t.Fatalf("the policy names %d methods, ADR-0003 names %d", len(got), len(want))
	}
	for method, role := range want {
		if got[method] != role {
			t.Errorf("%s needs %s, the policy says %s", method, role, got[method])
		}
	}
}

// session.create is not on the allowlist, so no Role may send it.
func TestAllowlistNeverAdmitsSessionCreate(t *testing.T) {
	if Operator.allows("session.create") {
		t.Error("Operator may send session.create")
	}
	if Viewer.allows("session.create") {
		t.Error("Viewer may send session.create")
	}
}

// ADR-0003's parameter bans hold on every admitted call, not only on the one
// method that would have created a Session: a call carrying yolo, api_key,
// base_url or the rest is refused whatever it asks for.
func TestAllowlistRefusesBannedParametersOnEveryMethod(t *testing.T) {
	banned := []string{
		"yolo",
		"api_key",
		"base_url",
		"safe_mode",
		"ignore_rules",
		"toolsets",
		"accept_hooks",
		"client_env",
	}
	for _, method := range []string{"prompt.submit", "session.resume", "approval.respond", "session.list", "projects.tree"} {
		for _, name := range banned {
			params := json.RawMessage(`{"` + name + `": true}`)
			if allowedParams(params) {
				t.Errorf("%s was allowed with %s", method, name)
			}
		}
	}
	if !allowedParams(json.RawMessage(`{"session_id":"s","text":"hello"}`)) {
		t.Error("a plain Prompt was refused")
	}
}

// The refusal names the method it refused, so the audit trail and the device
// can tell which call was turned away.
func TestAllowlistRefusalNamesTheMethod(t *testing.T) {
	raw := refusal(json.RawMessage("7"), "prompt.submit")
	var body struct {
		Error struct {
			Code int `json:"code"`
			Data struct {
				Reason string `json:"reason"`
				Method string `json:"method"`
			} `json:"data"`
		} `json:"error"`
	}
	if err := json.Unmarshal(raw, &body); err != nil {
		t.Fatalf("parse the refusal: %v", err)
	}
	if body.Error.Code != 403 {
		t.Errorf("code = %d, want 403", body.Error.Code)
	}
	if body.Error.Data.Method != "prompt.submit" {
		t.Errorf("data.method = %q, want prompt.submit", body.Error.Data.Method)
	}
}
