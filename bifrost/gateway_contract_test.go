package main

import (
	"os"
	"testing"
)

// Pins the one Hermes output Bifrost depends on: `hermes gateway attach --json`.
// Skipped unless BIFROST_LIVE=1, because it needs a running gateway on this PC.
//
//	go test -run TestAttachContract -v ./...   (with BIFROST_LIVE=1)
func TestAttachContract(t *testing.T) {
	if os.Getenv("BIFROST_LIVE") != "1" {
		t.Skip("set BIFROST_LIVE=1 to check the live gateway")
	}
	path := os.Getenv("BIFROST_HERMES")
	if path == "" {
		path = "hermes"
	}
	url, ticket, err := mint(path)
	if err != nil {
		t.Fatalf("mint: %v", err)
	}
	upstream, err := dialUpstream(url, ticket)
	if err != nil {
		t.Fatalf("dial: %v", err)
	}
	upstream.Close()
}
