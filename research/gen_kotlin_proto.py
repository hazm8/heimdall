"""Prototype: OpenRPC (hermes-gateway-v1) -> kotlinx.serialization data classes for a method/event allowlist.
Canonical method definitions (x-canonical-methods) override legacy `methods` of the same name.
Not compiled (no kotlinc on this host); output is for shape review only."""
import json, re, sys

SRC = "M:/Hermes/hermes-agent/apps/shared/src/gateway-contract.openrpc.json"
METHODS = ["runtime.describe", "session.list", "session.info", "session.active_list", "subagent.list", "subagent.roster",
           "subagent.tail", "session.transcript", "session.resume", "session.detach", "session.events.since",
           "prompt.submit", "prompt.receipt", "session.interrupt", "approval.pending", "approval.respond",
           "clarify.respond", "session.create", "projects.list", "projects.tree", "subagent.interrupt", "session.steer"]
EVENTS = ["gateway.ready", "sessions.changed", "message.start", "message.delta", "message.complete", "tool.start",
          "tool.complete", "tool.progress", "status.update", "subagent.start", "subagent.progress", "subagent.complete",
          "subagent.tool", "approval.cancelled", "request.cancel", "session.info", "session.title", "error",
          "todo.updated", "thinking.delta", "reasoning.delta"]

c = json.load(open(SRC, encoding="utf-8"))
S = c["components"]["schemas"]
methods = {**{m["name"]: m for m in c["methods"]}, **{m["name"]: m for m in c["x-canonical-methods"]}}
events = {n["name"]: n for n in c["x-notifications"]}
emitted, queue = {}, []

def ref_name(r): return r.split("/")[-1]
def camel(s):
    p = re.split(r"[_\-]", s); return p[0] + "".join(x[:1].upper() + x[1:] for x in p[1:])

def ktype(sch):
    """(KotlinType, nullable)"""
    if "$ref" in sch:
        n = ref_name(sch["$ref"]); queue.append(n); return n, False
    if "anyOf" in sch:
        alts = [a for a in sch["anyOf"] if a.get("type") != "null"]
        nullable = len(alts) < len(sch["anyOf"])
        if len(alts) == 1:
            t, _ = ktype(alts[0]); return t, nullable
        return "kotlinx.serialization.json.JsonElement", nullable   # rare multi-type unions
    if "enum" in sch or "const" in sch: return "String", False
    t = sch.get("type")
    if t == "string": return "String", False
    if t == "integer": return "Long", False
    if t == "number": return "Double", False
    if t == "boolean": return "Boolean", False
    if t == "array":
        it, _ = ktype(sch.get("items", {})); return f"List<{it}>", False
    if t == "object" and isinstance(sch.get("additionalProperties"), dict):
        vt, _ = ktype(sch["additionalProperties"]); return f"Map<String, {vt}>", False
    return "kotlinx.serialization.json.JsonElement", False

def emit(name):
    if name in emitted: return
    sch = S[name]
    if sch.get("type") == "string" and "enum" in sch:
        vals = "\n".join(f'    @SerialName("{v}") {re.sub(r"[^A-Za-z0-9]", "_", v).upper() or "EMPTY"},' for v in sch["enum"])
        emitted[name] = f"@Serializable\nenum class {name} {{\n{vals}\n}}\n"; return
    if "oneOf" in sch:  # discriminated union: hand-write when needed (none in Heimdall's closure)
        emitted[name] = f"// TODO oneOf/discriminator: {name}\ntypealias {name} = kotlinx.serialization.json.JsonObject\n"; return
    req = set(sch.get("required", []))
    lines = []
    for prop, ps in sch.get("properties", {}).items():
        t, nullable = ktype(ps)
        optional = prop not in req
        ann = f'@SerialName("{prop}") ' if camel(prop) != prop else ""
        q = "?" if (nullable or optional) else ""
        default = " = null" if q else ""
        lines.append(f"    {ann}val {camel(prop)}: {t}{q}{default},")
    body = "\n".join(lines)
    emitted[name] = f"@Serializable\ndata class {name}(\n{body}\n)\n" if lines else f"@Serializable\nclass {name}\n"

for m in METHODS:
    for p in methods[m]["params"]: ktype(p["schema"])
    if "result" in methods[m]: ktype(methods[m]["result"]["schema"])
for e in EVENTS:
    for p in events[e]["params"]: ktype(p["schema"])
while queue: emit(queue.pop())

out = ["// GENERATED from gateway-contract.openrpc.json (prototype)", "package heimdall.gateway.model", "",
       "import kotlinx.serialization.SerialName", "import kotlinx.serialization.Serializable", ""]
out += [emitted[k] for k in sorted(emitted)]
out.append("object RpcMethods {")
for m in METHODS:
    pr = ref_name(methods[m]["params"][0]["schema"]["$ref"]); rs = ref_name(methods[m]["result"]["schema"]["$ref"])
    out.append(f'    // "{m}": params={pr} result={rs}')
out.append("}")
open(sys.argv[1] if len(sys.argv) > 1 else "M:/Hermes/cache/scratch/heimdall-research/GatewayModels.kt", "w", encoding="utf-8").write("\n".join(out))
print(f"classes={len(emitted)} oneOf_todo={sum('TODO oneOf' in v for v in emitted.values())} lines={sum(v.count(chr(10)) for v in emitted.values())}")
