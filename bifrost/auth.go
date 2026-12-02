package main

import (
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"math/big"
	"os"
	"path/filepath"
	"sync"
	"time"
)

type Role string

const (
	Viewer   Role = "viewer"
	Operator Role = "operator"
)

// The one method list Heimdall sends (GatewayMethod in :link). A method not
// listed here is denied, whatever Role is asking.
var methods = map[string]Role{
	"session.list":        Viewer,
	"session.active_list": Viewer,
	"session.history":     Viewer,
	"session.resume":      Operator,
	"prompt.submit":       Operator,
	"session.interrupt":   Operator,
	"approval.respond":    Operator,
}

// allows: the Role is a superset of the method's minimum. An unknown method is
// never allowed, so a new Hermes method needs an entry here before it is reachable.
func (r Role) allows(method string) bool {
	need, known := methods[method]
	switch {
	case !known:
		return false
	case r == Operator:
		return true
	case r == Viewer:
		return need == Viewer
	}
	return false
}

var (
	ErrUnknownCode = errors.New("no such Pairing Code: it may have expired, or already been used")
	ErrWrongCode   = errors.New("wrong Pairing Code")
)

const (
	pairCodeLength  = 10
	pairCodeTTL     = 5 * time.Minute
	pairCodeStrikes = 3
	// No look-alikes: the Thor's user reads this off a PC screen and types it on a gamepad keyboard.
	pairAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
)

type Device struct {
	Name     string `json:"name"`
	Role     Role   `json:"role"`
	Token    string `json:"token_sha256"`
	LastSeen int64  `json:"last_seen"`
}

type pending struct {
	role    Role
	name    string
	expires time.Time
}

// Store is the device database and the live Pairing Codes. Only token hashes are
// kept, so a copy of devices.json cannot impersonate a Thor.
type Store struct {
	mu      sync.Mutex
	path    string
	devices []*Device
	pending map[string]*pending
	failed  int // wrong guesses; three void every live Code
}

func openStore(dir string) (*Store, error) {
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return nil, err
	}
	s := &Store{path: filepath.Join(dir, "devices.json"), pending: map[string]*pending{}}
	raw, err := os.ReadFile(s.path)
	if errors.Is(err, os.ErrNotExist) {
		return s, nil
	}
	if err != nil {
		return nil, err
	}
	return s, json.Unmarshal(raw, &s.devices)
}

func (s *Store) save() error {
	raw, err := json.MarshalIndent(s.devices, "", "  ")
	if err != nil {
		return err
	}
	return os.WriteFile(s.path, raw, 0o600)
}

func randomCode() (string, error) {
	out := make([]byte, pairCodeLength)
	for i := range out {
		n, err := rand.Int(rand.Reader, big.NewInt(int64(len(pairAlphabet))))
		if err != nil {
			return "", err
		}
		out[i] = pairAlphabet[n.Int64()]
	}
	return string(out), nil
}

// newCode registers one Pairing Code. Re-pairing a name replaces that device, so
// `pair --name thor` is also the way to give a reset Thor a new token.
func (s *Store) newCode(role Role, name string) (string, error) {
	code, err := randomCode()
	if err != nil {
		return "", err
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	now := time.Now()
	for k, p := range s.pending {
		if now.After(p.expires) {
			delete(s.pending, k)
		}
	}
	s.pending[code] = &pending{role: role, name: name, expires: now.Add(pairCodeTTL)}
	return code, nil
}

// redeem exchanges a Pairing Code for a device token, once. Three wrong guesses
// void every live Code, so a stolen Thor cannot sit there guessing.
func (s *Store) redeem(code string) (token string, device Device, err error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	p, ok := s.pending[code]
	if !ok || time.Now().After(p.expires) {
		s.failed++
		if s.failed >= pairCodeStrikes {
			s.pending, s.failed = map[string]*pending{}, 0
		}
		return "", Device{}, ErrUnknownCode
	}
	raw := make([]byte, 32)
	if _, err = rand.Read(raw); err != nil {
		return "", Device{}, err
	}
	token = base64.RawURLEncoding.EncodeToString(raw)
	sum := sha256.Sum256([]byte(token))
	device = Device{Name: p.name, Role: p.role, Token: hex.EncodeToString(sum[:]), LastSeen: time.Now().Unix()}
	replaced := false
	for i, d := range s.devices {
		if d.Name == p.name {
			s.devices[i], replaced = &device, true
			break
		}
	}
	if !replaced {
		s.devices = append(s.devices, &device)
	}
	delete(s.pending, code)
	s.failed = 0
	return token, device, s.save()
}

// device resolves a bearer token to its Device, or nil.
func (s *Store) device(token string) *Device {
	sum := sha256.Sum256([]byte(token))
	want := hex.EncodeToString(sum[:])
	s.mu.Lock()
	defer s.mu.Unlock()
	for _, d := range s.devices {
		if subtle.ConstantTimeCompare([]byte(d.Token), []byte(want)) == 1 {
			seen := *d
			d.LastSeen = time.Now().Unix()
			return &seen
		}
	}
	return nil
}

// markSeen persists the last time a device connected, so `bifrost devices` survives
// a restart.
func (s *Store) markSeen(name string) {
	s.mu.Lock()
	defer s.mu.Unlock()
	for _, d := range s.devices {
		if d.Name == name {
			d.LastSeen = time.Now().Unix()
			s.save()
			return
		}
	}
}

func (s *Store) revoke(name string) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	for i, d := range s.devices {
		if d.Name == name {
			s.devices = append(s.devices[:i], s.devices[i+1:]...)
			s.save()
			return true
		}
	}
	return false
}

func (s *Store) list() []Device {
	s.mu.Lock()
	defer s.mu.Unlock()
	out := make([]Device, 0, len(s.devices))
	for _, d := range s.devices {
		out = append(out, *d)
	}
	return out
}
