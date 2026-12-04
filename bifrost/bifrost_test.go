package main

import (
	"encoding/json"
	"strings"
	"testing"
)

func TestRoleAllows(t *testing.T) {
	for _, tc := range []struct {
		role   Role
		method string
		want   bool
	}{
		{Viewer, "session.list", true},
		{Viewer, "session.history", true},
		{Viewer, "prompt.submit", false},
		{Viewer, "approval.respond", false},
		{Operator, "session.list", true},
		{Operator, "approval.respond", true},
		{Operator, "session.create", false}, // never on the allowlist, whoever asks
		{Operator, "config.set", false},
		{Role("admin"), "session.list", false},
	} {
		if got := tc.role.allows(tc.method); got != tc.want {
			t.Errorf("%s allows %s = %v, want %v", tc.role, tc.method, got, tc.want)
		}
	}
}

func TestRedeemIsSingleUseAndThreeStrikesVoid(t *testing.T) {
	store, err := openStore(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	code, err := store.newCode(Operator, "thor")
	if err != nil {
		t.Fatal(err)
	}
	token, device, err := store.redeem(code)
	if err != nil {
		t.Fatalf("first redeem: %v", err)
	}
	if device.Name != "thor" || device.Role != Operator || len(token) < 32 {
		t.Fatalf("paired %+v with a %d-char token", device, len(token))
	}
	if store.device(token) == nil {
		t.Fatal("the minted token does not resolve to the device")
	}
	if store.device(token+"x") != nil {
		t.Fatal("a wrong token resolved")
	}
	if _, _, err := store.redeem(code); err == nil {
		t.Fatal("the same code redeemed twice")
	}

	live, _ := store.newCode(Viewer, "spare")
	for range 3 {
		store.redeem("AAAAAAAAB")
	}
	if _, _, err := store.redeem(live); err == nil {
		t.Fatal("three wrong guesses did not void the live code")
	}
}

func TestPromptLeavesOnlyLengthAndHash(t *testing.T) {
	fields := promptFields("deploy the thing to prod")
	if fields["prompt_length"] != len("deploy the thing to prod") {
		t.Fatalf("length = %v", fields["prompt_length"])
	}
	digest, _ := fields["prompt_sha256"].(string)
	if len(digest) != 16 || strings.Contains(digest, "prod") {
		t.Fatalf("digest %q is not a truncated hex hash", digest)
	}
	if promptFields("another")["prompt_sha256"] == fields["prompt_sha256"] {
		t.Fatal("two different Prompts hashed alike")
	}
}

// The session authority answers an Approval only with a choice it offered: `once`
// (approve this command) or `deny`. "approve" is the legacy TUI's word and would be
// refused invalid_params, so the proxy must not let it out either.
func TestApprovalChoiceIsOnceOrDeny(t *testing.T) {
	for _, tc := range []struct {
		choice string
		want   bool
	}{
		{"once", true},
		{"deny", true},
		{"approve", false},
		{"always", false},
		{"", false},
	} {
		params := json.RawMessage(`{"choice":"` + tc.choice + `"}`)
		if got := approvalChoice(params); got != tc.want {
			t.Errorf("approvalChoice(%q) = %v, want %v", tc.choice, got, tc.want)
		}
	}
	if approvalChoice(json.RawMessage(`{}`)) {
		t.Error("approvalChoice with no choice allowed the call")
	}
}
