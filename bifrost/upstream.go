package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"os/exec"
	"time"

	"github.com/gorilla/websocket"
)

const (
	gatewayProtocol = "hermes-gateway-v1"
	ticketPrefix    = "hermes-gateway-ticket."
)

// mint asks Hermes for one-use upstream ticket. `hermes gateway attach --json` is
// the only command Bifrost ever runs, it takes no input from a device, and it is
// here alone so a real minting API replaces just this function.
//
// It costs ~6 s (a Python CLI start), so it is paid per dial, not per call.
// shortcut: a dial costs one CLI start; move to the control pipe if reconnects matter.
func mint(hermesPath string) (url, ticket string, err error) {
	cmd := exec.Command(hermesPath, "gateway", "attach", "--json")
	hideConsole(cmd)
	raw, err := cmd.Output()
	if err != nil {
		return "", "", fmt.Errorf("hermes gateway attach failed: %w", err)
	}
	var attach struct {
		State    string `json:"state"`
		URL      string `json:"url"`
		Ticket   string `json:"ticket"`
		Protocol string `json:"protocol"`
	}
	if err = json.Unmarshal(raw, &attach); err != nil {
		return "", "", fmt.Errorf("hermes answered with unreadable JSON: %w", err)
	}
	if attach.State != "ready" || attach.Ticket == "" || attach.URL == "" {
		return "", "", fmt.Errorf("Hermes is not ready (%s)", attach.State)
	}
	if attach.Protocol != gatewayProtocol {
		return "", "", fmt.Errorf("Hermes speaks %q, not %q", attach.Protocol, gatewayProtocol)
	}
	return attach.URL, attach.Ticket, nil
}

// dialUpstream opens the owner's own socket with the ticket as a subprotocol, the
// way hermes_cli/gateway_client.py does. A refused ticket fails the upgrade with 403.
func dialUpstream(url, ticket string) (*websocket.Conn, error) {
	dialer := websocket.Dialer{
		Subprotocols:     []string{gatewayProtocol, ticketPrefix + ticket},
		HandshakeTimeout: 10 * time.Second,
	}
	conn, res, err := dialer.Dial(url, nil)
	if err != nil {
		if res != nil {
			return nil, fmt.Errorf("Hermes refused the ticket (%s)", res.Status)
		}
		return nil, fmt.Errorf("Hermes is unreachable: %w", err)
	}
	if conn.Subprotocol() != gatewayProtocol {
		conn.Close()
		return nil, errors.New("Hermes did not echo " + gatewayProtocol)
	}
	return conn, nil
}

// frame is the part of a JSON-RPC message Bifrost judges and audits.
type frame struct {
	ID     json.RawMessage `json:"id"`
	Method string          `json:"method"`
	Params json.RawMessage `json:"params"`
}

func parseFrame(text []byte) (frame, bool) {
	var f frame
	if err := json.Unmarshal(text, &f); err != nil {
		return f, false
	}
	return f, true
}

func sessionOf(params json.RawMessage) string {
	var p struct {
		SessionID string `json:"session_id"`
	}
	json.Unmarshal(params, &p)
	return p.SessionID
}

// refusal is what a device gets for a method its Role does not cover: the same
// JSON-RPC error Hermes gives for a bad call, so the app's GatewayFailure path
// shows it without any Bifrost-specific handling. The method is named in the
// error data, so the device can tell which call was turned away.
func refusal(id json.RawMessage, method string) []byte {
	body := map[string]any{
		"jsonrpc": "2.0",
		"id":      id,
		"error": map[string]any{
			"code":    403,
			"message": "forbidden",
			"data":    map[string]any{"reason": "forbidden", "method": method},
		},
	}
	raw, _ := json.Marshal(body)
	return raw
}

// allowedParams refuses any call that carries a parameter ADR-0003 names: yolo,
// api_key, base_url and the rest. The ban is not tied to one method — a Thor
// must never hand Hermes a Session that runs without approval, whatever the
// call is dressed up as — and the method list holds no session-creating call
// for the ban to hide behind.
func allowedParams(params json.RawMessage) bool {
	if len(params) == 0 {
		return true
	}
	var p map[string]json.RawMessage
	if json.Unmarshal(params, &p) != nil {
		return false
	}
	for _, forbidden := range []string{"yolo", "api_key", "base_url", "safe_mode",
		"ignore_rules", "toolsets", "accept_hooks", "client_env"} {
		if _, present := p[forbidden]; present {
			return false
		}
	}
	return true
}

// approvalChoice: v0.1 decides approve-once or deny, never "always approve". The
// session authority calls allow-once "once" and refuses anything else invalid_params,
// so "approve" — the legacy TUI's word — must not leave this proxy either.
func approvalChoice(params json.RawMessage) bool {
	var p struct {
		Choice string `json:"choice"`
	}
	if json.Unmarshal(params, &p) != nil {
		return false
	}
	return p.Choice == "once" || p.Choice == "deny"
}

// auditDetail summarises the parts of a permitted call worth recording.
func auditDetail(method string, params json.RawMessage) event {
	switch method {
	case "prompt.submit":
		var p struct {
			Text string `json:"text"`
		}
		if json.Unmarshal(params, &p) == nil {
			return promptFields(p.Text)
		}
	case "approval.respond":
		var p struct {
			Choice string `json:"choice"`
		}
		json.Unmarshal(params, &p)
		return event{"choice": p.Choice}
	}
	return nil
}
