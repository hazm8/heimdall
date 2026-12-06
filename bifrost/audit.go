package main

import (
	"crypto/sha256"
	"encoding/json"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"sync"
	"time"
)

// audit keeps one JSON line per event: who, what, allowed or denied, the outcome,
// and the Session. Prompt text goes in as length and hash only — never content,
// tokens or Transcripts.
type audit struct {
	mu     sync.Mutex
	dir    string
	out    io.Writer
	size   int64
	buffer int64
}

const auditRotateBytes = 8 << 20

func newAudit(dir string) (*audit, error) {
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return nil, err
	}
	a := &audit{dir: dir}
	return a, a.open()
}

// close releases the audit file, so a test (or a clean shutdown) can remove the
// data directory on Windows, where an open handle blocks it.
func (a *audit) close() {
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.out != nil {
		a.out.(*os.File).Close()
		a.out = nil
	}
}

func (a *audit) open() error {
	if a.out != nil {
		a.out.(*os.File).Close()
	}
	path := filepath.Join(a.dir, "audit-"+time.Now().Format("20060102")+".jsonl")
	file, err := os.OpenFile(path, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o600)
	if err != nil {
		return err
	}
	info, err := file.Stat()
	if err != nil {
		file.Close()
		return err
	}
	a.out, a.size = file, info.Size()
	return nil
}

type event map[string]any

func (a *audit) write(e event) {
	e["time"] = time.Now().UTC().Format(time.RFC3339)
	line, err := json.Marshal(e)
	if err != nil {
		return
	}
	line = append(line, '\n')
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.size+int64(len(line)) > auditRotateBytes {
		if a.open() != nil {
			return // keep the old file rather than drop the record
		}
	}
	n, _ := a.out.Write(line)
	a.size += int64(n)
}

// promptFields is the only trace a Prompt leaves: its length and a salted-free
// digest, so Bifrost can tell two Prompts apart without storing what was said.
func promptFields(text string) event {
	sum := sha256.Sum256([]byte(text))
	return event{"prompt_length": len(text), "prompt_sha256": fmt.Sprintf("%x", sum[:8])}
}

func (a *audit) deviceEvent(kind, device string, role Role, socket, method, outcome, session string) {
	e := event{"event": kind, "device": device, "role": string(role), "socket": socket, "outcome": outcome}
	if method != "" {
		e["method"] = method
	}
	if session != "" {
		e["session_id"] = session
	}
	a.write(e)
}
