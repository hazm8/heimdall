package main

import (
	"errors"
	"fmt"
	"sync"
	"time"
)

// trayController is the tray's brain, kept free of Windows so it can be tested
// on CI: it turns Bifrost's own state into a trayModel, and mints a Pairing
// Code through the loopback admin route the `bifrost pair` command uses.
type trayController struct {
	store     *Store
	live      *sockets
	status    *statusWriter
	adminBase string
	listen    string
	probe     func() error // asks Hermes to attach; nil means never probed

	mu      sync.Mutex
	now     func() time.Time
	hermes  hermesReadiness
	pairing bool
	code    string
	expires time.Time
	pairErr string
}

func newTrayController(store *Store, live *sockets, status *statusWriter, adminBase, listen string, probe func() error) *trayController {
	return &trayController{
		store: store, live: live, status: status, adminBase: adminBase, listen: listen,
		probe: probe, now: time.Now,
	}
}

// model is the current state, shared by the icon and the pop-up.
func (c *trayController) model() trayModel {
	st, recorded := c.status.snapshot()
	c.mu.Lock()
	hermes, now := c.hermes, c.now()
	c.mu.Unlock()
	return describeTray(st, recorded, c.listen, c.store.list(), c.live.names(), hermes, now)
}

// page is the pop-up's data: state A/C, or state B while a code is showing.
func (c *trayController) page() trayPage {
	c.mu.Lock()
	p := trayPage{
		Model: c.modelLocked(), Now: c.nowLocked(),
		Pairing: c.pairing, Code: c.code, Expires: c.expires, PairError: c.pairErr,
	}
	c.mu.Unlock()
	return p
}

// modelLocked is model without re-locking, for page. The status writer and
// store have their own locks, which are never held in the other order.
func (c *trayController) modelLocked() trayModel {
	st, recorded := c.status.snapshot()
	return describeTray(st, recorded, c.listen, c.store.list(), c.live.names(), c.hermes, c.now())
}

func (c *trayController) nowLocked() time.Time { return c.now() }

// html is what the pop-up shows right now.
func (c *trayController) html() string { return renderPopup(c.page()) }

// newCode mints a Pairing Code for the current Device, with no revoke first:
// re-pairing the same name already replaces that Device's token when the code
// is redeemed (#78). The code is returned by the admin route and rendered; it
// is never logged.
func (c *trayController) newCode() error {
	device := currentDevice(c.store.list(), c.live.names())
	if device == nil {
		return errors.New("no Device is paired yet; run `bifrost pair --name <device>` on the PC")
	}
	var out struct {
		Code    string `json:"code"`
		Address string `json:"address"`
	}
	if err := adminCallBase(c.adminBase, "POST", "/codes",
		map[string]string{"name": device.Name, "role": string(device.Role)}, &out); err != nil {
		return fmt.Errorf("cannot mint a Pairing Code: %w", err)
	}
	if out.Code == "" {
		return errors.New("the daemon returned an empty Pairing Code")
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	c.pairing = true
	c.code = out.Code
	c.expires = c.now().Add(pairCodeTTL)
	c.pairErr = ""
	return nil
}

// pairFailed returns the pop-up to state A/C with the reason the mint failed.
func (c *trayController) pairFailed(err error) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.pairing = false
	c.pairErr = err.Error()
}

func (c *trayController) cancel() {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.pairing = false
	c.code = ""
	c.pairErr = ""
}

// probeHermes asks Hermes whether it is ready and remembers the answer. It is
// paid once when the daemon starts, once when the pop-up opens if the answer is
// stale, and on the dial path is not needed: a successful Thor connection is
// its own proof, and a failed one is recorded here by the caller.
func (c *trayController) probeHermes() {
	if c.probe == nil {
		return
	}
	err := c.probe()
	c.recordHermes(err)
}

func (c *trayController) recordHermes(err error) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.hermes = hermesReadiness{Ready: err == nil, Known: true, At: c.now()}
}

// hermesStale says whether the last Hermes answer is old enough to ask again.
func (c *trayController) hermesStale(after time.Duration) bool {
	c.mu.Lock()
	defer c.mu.Unlock()
	return !c.hermes.Known || c.now().Sub(c.hermes.At) > after
}
