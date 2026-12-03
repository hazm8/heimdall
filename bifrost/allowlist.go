package main

// The one method allowlist Heimdall sends: link/protocol/allowlist.json.
//
// It names the methods and the minimum Role each one needs (ADR-0003). It
// lives beside the pinned contract whose methods it names. Bifrost's table
// (allowlist_gen.go) and the Thor's adapter are both generated from it, so the
// two halves cannot drift: a method the adapter may send is a method the proxy
// admits, and no other.
//
//go:generate go run ./cmd/genallowlist -in ../link/protocol/allowlist.json -out allowlist_gen.go
