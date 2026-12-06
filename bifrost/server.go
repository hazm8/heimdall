package main

import (
	"encoding/json"
	"flag"
	"fmt"
	"log"
	"net"
	"net/http"
	"os"
	"os/signal"
	"strings"
	"sync"
	"time"

	"github.com/gorilla/websocket"
)

const (
	defaultListen = "127.0.0.1:8790" // the task passes the PC's Tailscale address
	defaultAdmin  = "127.0.0.1:8791"
	writeWait     = 10 * time.Second
)

type peer struct {
	ws *websocket.Conn
	mu sync.Mutex // gorilla allows one writer at a time
}

// sockets tracks live device sockets so `revoke` cuts them at once, not at the
// device's next dial.
type sockets struct {
	mu     sync.Mutex
	byName map[string][]*websocket.Conn
}

func (s *sockets) add(name string, conn *websocket.Conn) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.byName[name] = append(s.byName[name], conn)
}

func (s *sockets) drop(name string, conn *websocket.Conn) {
	s.mu.Lock()
	defer s.mu.Unlock()
	live := s.byName[name][:0]
	for _, c := range s.byName[name] {
		if c != conn {
			live = append(live, c)
		}
	}
	s.byName[name] = live
}

func (s *sockets) cut(name string) {
	s.mu.Lock()
	defer s.mu.Unlock()
	for _, c := range s.byName[name] {
		c.WriteControl(websocket.CloseMessage,
			websocket.FormatCloseMessage(websocket.ClosePolicyViolation, "this device was revoked"),
			time.Now().Add(writeWait))
		c.Close()
	}
}

// names lists Devices holding a live socket right now. It is the tray's
// authority for "connected", which is fresher than status.json.
func (s *sockets) names() []string {
	s.mu.Lock()
	defer s.mu.Unlock()
	out := make([]string, 0, len(s.byName))
	for name, conns := range s.byName {
		if len(conns) > 0 {
			out = append(out, name)
		}
	}
	return out
}

func (p *peer) write(kind int, data []byte) error {
	p.mu.Lock()
	defer p.mu.Unlock()
	p.ws.SetWriteDeadline(time.Now().Add(writeWait))
	return p.ws.WriteMessage(kind, data)
}

func serve(args []string) {
	fs := flag.NewFlagSet("serve", flag.ExitOnError)
	listen := fs.String("listen", defaultListen, "device socket address")
	admin := fs.String("admin", defaultAdmin, "loopback admin address")
	data := fs.String("data", defaultDataDir(), "device database and audit directory")
	hermes := fs.String("hermes", "hermes", "path to the hermes CLI")
	logFile := fs.String("log", "", "write the daemon log here (the scheduled task does; a terminal build logs to stderr)")
	fs.Parse(args)

	// Every way out of the daemon leaves a record behind, written before the
	// log is even open, because "the port closed and nobody knows why" is the
	// failure this exists to end.
	st := newStatusWriter(*data)

	if *logFile != "" {
		file, err := os.OpenFile(*logFile, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o600)
		if err != nil {
			st.fatal("cannot open %s: %v", *logFile, err)
		}
		log.SetOutput(file)
	}

	store, err := openStore(*data)
	if err != nil {
		st.fatal("cannot open %s: %v", *data, err)
	}
	ac, err := newAudit(*data)
	if err != nil {
		st.fatal("cannot open the audit log: %v", err)
	}

	live := &sockets{byName: map[string][]*websocket.Conn{}}
	mux := http.NewServeMux()
	mux.HandleFunc("POST /pair", func(w http.ResponseWriter, r *http.Request) {
		var body struct {
			Code string `json:"code"`
		}
		if json.NewDecoder(r.Body).Decode(&body) != nil {
			answer(w, 400, "malformed pair request", nil)
			return
		}
		token, device, err := store.redeem(strings.ToUpper(strings.TrimSpace(body.Code)))
		if err != nil {
			ac.write(event{"event": "pair", "outcome": "denied"})
			answer(w, 403, err.Error(), nil)
			return
		}
		ac.write(event{"event": "pair", "device": device.Name, "role": string(device.Role), "outcome": "paired"})
		log.Printf("paired %s as %s", device.Name, device.Role)
		answer(w, 200, "", map[string]any{"token": token, "name": device.Name, "role": device.Role})
	})
	mux.HandleFunc("GET /ws", func(w http.ResponseWriter, r *http.Request) {
		deviceSocket(w, r, store, ac, live, *hermes)
	})

	go adminServer(*admin, store, ac, live, *listen, st)

	// The tray is part of the daemon: it reads the same store, sockets and
	// status record, so there is no IPC. It starts before the bind so a cold
	// logon shows "waiting" rather than nothing (#78).
	tray := newTrayController(store, live, st, adminURL(*admin), *listen, func() error {
		_, _, err := mint(*hermes)
		return err
	})
	startTray(tray, *data)
	go tray.probeHermes()

	ln, err := bindWhenReady(*listen, func(w waiting) { st.waiting(*listen, w) })
	if err != nil {
		st.fatal("cannot listen on %s: %v", *listen, err)
	}
	st.listening(*listen)
	log.Printf("bifrost listening on ws://%s/ws (admin %s)", *listen, *admin)

	// A console build is stopped with Ctrl-C. Say so, so a later reader can
	// tell a deliberate stop from a crash. The task's own stop is a kill and
	// cannot be recorded here; `bifrost status` catches that gap by asking the
	// address instead of trusting the file.
	stop := make(chan os.Signal, 1)
	signal.Notify(stop, os.Interrupt)
	go func() {
		<-stop
		st.stopped("stopped by hand")
		os.Exit(0)
	}()

	if err := http.Serve(ln, mux); err != nil {
		st.fatal("serve: %v", err)
	}
}

// adminServer is loopback only: the `bifrost pair|revoke|devices` commands run as
// the same user and talk to it. Nothing on the network can reach these routes.
func adminServer(addr string, store *Store, ac *audit, live *sockets, listen string, st *statusWriter) {
	if err := http.ListenAndServe(addr, adminHandler(store, ac, live, listen)); err != nil {
		st.fatal("bifrost admin: %v", err)
	}
}

// adminHandler is the loopback admin surface, without the listener, so tests
// can drive it over httptest and exercise the same route the tray uses.
func adminHandler(store *Store, ac *audit, live *sockets, listen string) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("POST /codes", func(w http.ResponseWriter, r *http.Request) {
		var body struct {
			Name string `json:"name"`
			Role string `json:"role"`
		}
		json.NewDecoder(r.Body).Decode(&body)
		role := Role(strings.ToLower(body.Role))
		if role != Viewer && role != Operator {
			answer(w, 400, "role must be viewer or operator", nil)
			return
		}
		if strings.TrimSpace(body.Name) == "" {
			answer(w, 400, "name is required", nil)
			return
		}
		code, err := store.newCode(role, body.Name)
		if err != nil {
			answer(w, 500, err.Error(), nil)
			return
		}
		answer(w, 200, "", map[string]any{"code": code, "address": listen})
	})
	mux.HandleFunc("POST /revoke", func(w http.ResponseWriter, r *http.Request) {
		var body struct {
			Name string `json:"name"`
		}
		json.NewDecoder(r.Body).Decode(&body)
		if !store.revoke(body.Name) {
			answer(w, 404, "no device named "+body.Name, nil)
			return
		}
		live.cut(body.Name)
		ac.write(event{"event": "revoke", "device": body.Name, "outcome": "revoked"})
		answer(w, 200, "", nil)
	})
	mux.HandleFunc("GET /devices", func(w http.ResponseWriter, r *http.Request) {
		answer(w, 200, "", map[string]any{"devices": store.list()})
	})
	return mux
}

func answer(w http.ResponseWriter, status int, problem string, data any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	json.NewEncoder(w).Encode(map[string]any{"error": problem, "data": data})
}

var upgrader = websocket.Upgrader{ReadBufferSize: 1 << 16, WriteBufferSize: 1 << 16}

// deviceSocket admits one Thor, dials its own upstream socket, and joins the two.
func deviceSocket(w http.ResponseWriter, r *http.Request, store *Store, ac *audit, live *sockets, hermesPath string) {
	token := strings.TrimPrefix(r.Header.Get("Authorization"), "Bearer ")
	device := store.device(token)
	if device == nil {
		ac.write(event{"event": "connect", "socket": r.RemoteAddr, "outcome": "denied"})
		http.Error(w, "unauthorised", http.StatusUnauthorized)
		return
	}
	url, ticket, err := mint(hermesPath)
	if err != nil {
		ac.write(event{"event": "connect", "device": device.Name, "outcome": "upstream-unavailable"})
		http.Error(w, err.Error(), http.StatusServiceUnavailable)
		return
	}
	upstream, err := dialUpstream(url, ticket)
	if err != nil {
		ac.write(event{"event": "connect", "device": device.Name, "outcome": "upstream-refused"})
		http.Error(w, err.Error(), http.StatusBadGateway)
		return
	}
	deviceConn, err := upgrader.Upgrade(w, r, nil)
	if err != nil {
		upstream.Close()
		return
	}
	ac.deviceEvent("connect", device.Name, device.Role, "device", "", "connected", "")
	log.Printf("%s (%s) connected from %s", device.Name, device.Role, r.RemoteAddr)

	live.add(device.Name, deviceConn)
	deviceSide, upstreamSide := &peer{ws: deviceConn}, &peer{ws: upstream}
	relay(deviceSide, upstreamSide, device, ac)
	live.drop(device.Name, deviceConn)
	store.markSeen(device.Name)
	upstream.Close()
	deviceConn.Close()
	ac.deviceEvent("disconnect", device.Name, device.Role, "device", "", "closed", "")
}

// relay copies both directions until either side closes. Device frames are judged
// first: a method outside the Role never reaches Hermes.
func relay(deviceSide, upstreamSide *peer, device *Device, ac *audit) {
	done := make(chan struct{}, 2)

	go func() { // upstream → device: byte for byte, including no-id events
		defer func() { done <- struct{}{} }()
		for {
			kind, data, err := upstreamSide.ws.ReadMessage()
			if err != nil {
				deviceSide.write(websocket.CloseMessage,
					websocket.FormatCloseMessage(websocket.CloseGoingAway, "Hermes closed the connection"))
				return
			}
			if deviceSide.write(kind, data) != nil {
				return
			}
		}
	}()

	go func() { // device → upstream
		defer func() { done <- struct{}{} }()
		for {
			kind, data, err := deviceSide.ws.ReadMessage()
			if err != nil {
				upstreamSide.write(websocket.CloseMessage,
					websocket.FormatCloseMessage(websocket.CloseNormalClosure, ""))
				return
			}
			f, ok := parseFrame(data)
			if kind != websocket.TextMessage || !ok || f.Method == "" {
				deviceSide.write(websocket.TextMessage, refusal(f.ID, f.Method))
				continue
			}
			permitted := device.Role.allows(f.Method) &&
				allowedParams(f.Params) &&
				(f.Method != "approval.respond" || approvalChoice(f.Params))
			session := sessionOf(f.Params)
			if !permitted {
				deviceSide.write(websocket.TextMessage, refusal(f.ID, f.Method))
				ac.deviceEvent("call", device.Name, device.Role, "device", f.Method, "denied", session)
				continue
			}
			detail := auditDetail(f.Method, f.Params)
			if detail != nil {
				detail["event"], detail["device"], detail["role"] = "call", device.Name, string(device.Role)
				detail["method"] = f.Method
				if session != "" {
					detail["session_id"] = session
				}
				ac.write(detail)
			} else {
				ac.deviceEvent("call", device.Name, device.Role, "device", f.Method, "forwarded", session)
			}
			if upstreamSide.write(kind, data) != nil {
				return
			}
		}
	}()

	<-done
}

func pair(args []string) {
	fs := flag.NewFlagSet("pair", flag.ExitOnError)
	name := fs.String("name", "", "device name, e.g. thor")
	role := fs.String("role", string(Operator), "viewer or operator")
	admin := fs.String("admin", defaultAdmin, "the running daemon's admin address")
	fs.Parse(args)
	if *name == "" {
		log.Fatal("bifrost pair: --name is required")
	}
	var out struct {
		Code    string `json:"code"`
		Address string `json:"address"`
	}
	if err := adminCall("POST", "/codes", *admin, map[string]string{"name": *name, "role": *role}, &out); err != nil {
		log.Fatalf("bifrost pair: %v", err)
	}
	fmt.Printf("\n  Pairing Code: %s\n  Address:      %s\n\n  Valid 5 minutes, once. Type both on the Thor.\n\n", out.Code, out.Address)
}

func revoke(args []string) {
	fs := flag.NewFlagSet("revoke", flag.ExitOnError)
	name := fs.String("name", "", "device name")
	admin := fs.String("admin", defaultAdmin, "the running daemon's admin address")
	fs.Parse(args)
	if *name == "" {
		log.Fatal("bifrost revoke: --name is required")
	}
	if err := adminCall("POST", "/revoke", *admin, map[string]string{"name": *name}, nil); err != nil {
		log.Fatalf("bifrost revoke: %v", err)
	}
	fmt.Printf("%s revoked; any socket it holds is closed now.\n", *name)
}

func devices(args []string) {
	fs := flag.NewFlagSet("devices", flag.ExitOnError)
	admin := fs.String("admin", defaultAdmin, "the running daemon's admin address")
	fs.Parse(args)
	var out struct {
		Devices []Device `json:"devices"`
	}
	if err := adminCall("GET", "/devices", *admin, nil, &out); err != nil {
		log.Fatalf("bifrost devices: %v", err)
	}
	if len(out.Devices) == 0 {
		fmt.Println("no paired devices")
		return
	}
	for _, d := range out.Devices {
		seen := "never"
		if d.LastSeen > 0 {
			seen = time.Unix(d.LastSeen, 0).Format(time.RFC3339)
		}
		fmt.Printf("%-16s %-9s last seen %s\n", d.Name, d.Role, seen)
	}
}

// statusCmd answers "can the Thor get in right now?" from the record the
// daemon leaves on disk, and from whether the address answers. It is the
// alarm the daemon cannot raise itself: it exits non-zero whenever the answer
// is no, so a scheduled check is just
//
//	bifrost status || schtasks /run /tn Bifrost
func statusCmd(args []string) {
	fs := flag.NewFlagSet("status", flag.ExitOnError)
	data := fs.String("data", defaultDataDir(), "device database and audit directory")
	asJSON := fs.Bool("json", false, "print the record as JSON, for a machine")
	fs.Parse(args)

	record, err := readStatus(*data)
	recorded := err == nil
	if !recorded {
		record = status{}
	}
	v := assess(record, recorded, answers(record.Address), time.Now())

	if *asJSON {
		report := struct {
			status
			Open bool `json:"open"`
		}{record, v.Open}
		raw, err := json.MarshalIndent(report, "", "  ")
		if err != nil {
			log.Fatalf("bifrost status: %v", err)
		}
		fmt.Println(string(raw))
	} else {
		fmt.Println(v.Headline)
		for _, fact := range v.Facts {
			fmt.Println("  " + fact)
		}
		if !recorded {
			fmt.Println("  (looked in " + *data + ")")
		}
		if v.Hint != "" {
			fmt.Println()
			fmt.Println(v.Hint)
		}
	}
	if !v.Open {
		os.Exit(1)
	}
}

// answers says whether something is listening on addr right now. The record on
// disk can be stale — a killed daemon cannot write its own obituary — so the
// address itself is the last word.
func answers(addr string) bool {
	if addr == "" {
		return false
	}
	conn, err := net.DialTimeout("tcp", addr, 2*time.Second)
	if err != nil {
		return false
	}
	conn.Close()
	return true
}
