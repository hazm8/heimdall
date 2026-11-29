# Security

Heimdall is a remote control for an agent system that can run commands on your
PC. We treat security as a core feature, not an afterthought.

## Design principles

- Private by default: no public internet exposure; connections run over Tailscale.
- Pairing needs the PC console; a single-use Pairing Code enrols a Device, and `bifrost revoke` cuts it off at once.
- Authentication on top of the network: every device has its own token, checked by Bifrost.
- Least privilege: each device may only call the Hermes methods it has been granted.
- Explicit approval: Hermes's own Approval system stays in charge of sensitive actions.
- Audit: every remote action and Approval decision is recorded on the PC.
- Heimdall never executes shell commands itself.

The full model is in [ADR-0003](docs/adr/0003-bifrost-device-security-model.md).

## Reporting a vulnerability

Please **don't** open a public issue. Use GitHub's
[private vulnerability reporting](https://github.com/hazm8/heimdall/security/advisories/new)
instead. We'll acknowledge it as soon as we can.
