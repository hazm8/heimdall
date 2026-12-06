// Bifrost is the only way a Thor reaches Hermes: per-device tokens, a Role
// allowlist over hermes-gateway-v1, an audit log, and a pass-through proxy to
// the owner's own /api/ws. See docs/adr/0003-bifrost-device-security-model.md.
package main

import (
	"bytes"
	"encoding/json"
	"fmt"
	"net/http"
	"os"
	"path/filepath"
)

func main() {
	if len(os.Args) < 2 {
		usage()
	}
	switch os.Args[1] {
	case "serve":
		serve(os.Args[2:])
	case "status":
		statusCmd(os.Args[2:])
	case "pair":
		pair(os.Args[2:])
	case "revoke":
		revoke(os.Args[2:])
	case "devices":
		devices(os.Args[2:])
	default:
		usage()
	}
}

func usage() {
	fmt.Fprint(os.Stderr, `bifrost — the Thor's way into Hermes

  bifrost serve    run the proxy (the scheduled task runs this)
  bifrost status   say whether the Thor has a way in, and why not
  bifrost pair     --name <device> [--role viewer|operator]  print a Pairing Code
  bifrost revoke   --name <device>
  bifrost devices  list paired devices and when each was last seen

serve flags: -listen <host:port> -admin <host:port> -data <dir> -hermes <path>
status flags: -data <dir> -json
`)
	os.Exit(2)
}

func defaultDataDir() string {
	if dir := os.Getenv("LOCALAPPDATA"); dir != "" {
		return filepath.Join(dir, "Bifrost")
	}
	home, _ := os.UserHomeDir()
	return filepath.Join(home, ".bifrost")
}

func adminURL(hostport string) string { return "http://" + hostport }

// adminCall posts one JSON request to the running daemon and returns its body.
func adminCall(method, path, hostport string, body any, out any) error {
	return adminCallBase(adminURL(hostport), method, path, body, out)
}

// adminCallBase is adminCall against an explicit base URL, so the tray can be
// pointed at a test server as well as the real loopback listener.
func adminCallBase(base, method, path string, body any, out any) error {
	payload, err := json.Marshal(body)
	if err != nil {
		return err
	}
	req, err := http.NewRequest(method, base+path, bytes.NewReader(payload))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", "application/json")
	res, err := http.DefaultClient.Do(req)
	if err != nil {
		return fmt.Errorf("is `bifrost serve` running? %w", err)
	}
	defer res.Body.Close()
	var envelope struct {
		Error string          `json:"error"`
		Data  json.RawMessage `json:"data"`
	}
	if err := json.NewDecoder(res.Body).Decode(&envelope); err != nil {
		return fmt.Errorf("bifrost answered %s with no JSON", res.Status)
	}
	if envelope.Error != "" {
		return fmt.Errorf("%s", envelope.Error)
	}
	if out == nil || len(envelope.Data) == 0 {
		return nil
	}
	return json.Unmarshal(envelope.Data, out)
}
