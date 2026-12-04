#!/usr/bin/env python3
"""Generate :link's Kotlin wire models from the pinned hermes-gateway-v1 contract.

    python3 link/protocol/generate.py                  # regenerate the models
    python3 link/protocol/generate.py --from PATH      # re-pin from Hermes, then generate

``--from`` reads Hermes's own ``apps/shared/src/gateway-contract.openrpc.json``, keeps the
methods in ALLOWLIST and every schema their results reach, and writes that extract over
``gateway-contract.openrpc.json`` next to this script. The extract is upstream text, never
edited by hand. Gradle runs the default mode on every build (``:link:generateProtocol``),
so the committed Kotlin sources never drift from the contract.

Model choices, deliberately simple:
- a closed set (``enum``) becomes ``String``: a new Hermes value degrades to a domain
  default instead of failing to decode;
- a type the generator cannot name (``additionalProperties``, bare ``{}``) becomes
  ``JsonElement``;
- a field the schema does not require stays nullable, so an older Hermes still decodes.
"""

import argparse
import json
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
CONTRACT = HERE / "gateway-contract.openrpc.json"
POLICY = HERE / "allowlist.json"
DEFAULT_OUT = HERE.parent / "build" / "generated" / "protocol" / "kotlin" / "io" / "github" / "hazm8" / "heimdall" / "link" / "protocol" / "GatewayContract.kt"
DEFAULT_METHOD_OUT = HERE.parent / "build" / "generated" / "protocol" / "kotlin" / "io" / "github" / "hazm8" / "heimdall" / "link" / "GatewayMethod.kt"

# The one method list Heimdall sends (ADR-0003): each method and the minimum Role
# it needs. Bifrost's table is generated from the same file, so the adapter and
# the proxy cannot name different methods.
ROLES = {"viewer", "operator"}


def policy():
    """The allowlist: method -> minimum Role. The source both sides are generated from."""
    raw = json.loads(POLICY.read_text(encoding="utf-8"))
    if not isinstance(raw, dict) or not raw:
        sys.exit("the allowlist must name at least one method")
    for method, role in raw.items():
        if role not in ROLES:
            sys.exit(f"{method} asks for an unknown role {role}")
    return raw


ALLOWLIST = set(policy())

KEYWORDS = {
    "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in",
    "interface", "is", "null", "object", "package", "return", "super", "this", "throw",
    "true", "try", "typealias", "typeof", "val", "var", "when", "while",
}


def refs(node):
    """Every schema name a JSON fragment references."""
    if isinstance(node, dict):
        if "$ref" in node:
            yield node["$ref"].rsplit("/", 1)[-1]
        for value in node.values():
            yield from refs(value)
    elif isinstance(node, list):
        for value in node:
            yield from refs(value)


# The method shapes the Deck reads from the session authority rather than the legacy
# TUI dispatcher. A method in both halves of Hermes's contract has one wire name and two
# shapes; these are the ones Heimdall has been moved onto. The rest stay on the legacy
# shape because that is still what the Deck decodes (`prompt.submit`'s canonical result
# declares no fields), and moving one is its own change.
AUTHORITY_SHAPES = {"approval.respond", "session.resume"}


def pin(upstream):
    """Write the extract: allowlisted methods plus every schema their results reach.

    Hermes names the legacy half ``methods`` and the session authority's half
    ``x-canonical-methods``; a method moves to the authority's shape by being listed in
    [AUTHORITY_SHAPES], and the rest keep the legacy entry they had.
    """
    contract = json.loads(Path(upstream).read_text(encoding="utf-8"))
    schemas = contract["components"]["schemas"]
    legacy = {m["name"]: m for m in contract["methods"]}
    canonical = {m["name"]: m for m in contract.get("x-canonical-methods") or []}
    missing = ALLOWLIST - (set(legacy) | set(canonical))
    if missing:
        sys.exit(f"upstream has no such method: {sorted(missing)}")

    def shape(name):
        if name in AUTHORITY_SHAPES:
            return canonical.get(name) or legacy[name]
        return legacy.get(name) or canonical[name]

    methods = [shape(name) for name in sorted(ALLOWLIST)]

    keep, queue = set(), [r for m in methods for r in refs(m["result"])]
    while queue:
        name = queue.pop()
        if name in keep:
            continue
        if name not in schemas:
            sys.exit(f"upstream has no schema {name}")
        keep.add(name)
        queue += list(refs(schemas[name]))

    extract = {
        "openrpc": contract["openrpc"],
        "info": contract["info"],
        "methods": methods,
        "components": {"schemas": {name: schemas[name] for name in sorted(keep)}},
    }
    CONTRACT.write_text(json.dumps(extract, indent=1), encoding="utf-8")
    print(f"pinned {len(methods)} methods / {len(keep)} schemas from {upstream}")


def camel(name):
    head, *rest = [part for part in name.split("_") if part]
    return head + "".join(part[:1].upper() + part[1:] for part in rest)


def kotlin_name(name):
    return f"`{name}`" if name in KEYWORDS else name


def method_constant(method):
    """The enum constant for a wire method: session.active_list -> SessionActiveList."""
    return "".join(part[:1].upper() + part[1:] for part in method.replace(".", "_").split("_") if part)


def wire_type(schema, schemas):
    """(Kotlin type, nullable) for one JSON-schema node. A closed set is a String."""
    if not isinstance(schema, dict):
        return "JsonElement", True
    if "$ref" in schema:
        name = schema["$ref"].rsplit("/", 1)[-1]
        return ("String" if "enum" in schemas.get(name, {}) else name), False
    if "anyOf" in schema:
        options = schema["anyOf"]
        nullable = any(option.get("type") == "null" for option in options if isinstance(option, dict))
        named = [option for option in options if isinstance(option, dict) and option.get("type") != "null"]
        return (wire_type(named[0], schemas)[0] if named else "JsonElement"), nullable
    kind = schema.get("type")
    if kind == "string":
        return "String", False
    if kind == "number":
        return "Double", False
    if kind == "integer":
        return "Long", False
    if kind == "boolean":
        return "Boolean", False
    if kind == "array":
        return f"List<{wire_type(schema.get('items', {}), schemas)[0]}>", False
    return "JsonElement", False


def default_literal(schema, kotlin_type):
    if "default" not in schema:
        return None
    value = schema["default"]
    if value is None:
        return "null"
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, str):
        return json.dumps(value)
    if isinstance(value, (int, float)):
        return f"{value}L" if kotlin_type == "Long" else repr(float(value))
    return None


def emit_schema(name, schema, schemas):
    lines = ["@Serializable", f"data class {name}("]
    required = set(schema.get("required") or [])
    fields = []
    for prop, spec in (schema.get("properties") or {}).items():
        spec = spec if isinstance(spec, dict) else {}
        kotlin_type, nullable = wire_type(spec, schemas)
        if prop not in required:
            default = default_literal(spec, kotlin_type)
            if default is None or default == "null":
                nullable, default = True, "null"
        else:
            default = None
        if nullable and not kotlin_type.endswith("?"):
            kotlin_type += "?"
        field = f'    @SerialName("{prop}") val {kotlin_name(camel(prop))}: {kotlin_type}'
        fields.append(field + (f" = {default}" if default is not None else "") + ",")
    lines += fields
    lines.append(")")
    return "\n".join(lines)


def generate(out):
    contract = json.loads(CONTRACT.read_text(encoding="utf-8"))
    schemas = contract["components"]["schemas"]
    body = "\n\n".join(
        emit_schema(name, schemas[name], schemas) for name in sorted(schemas) if "enum" not in schemas[name]
    )
    text = (
        "// Generated by link/protocol/generate.py from hermes-gateway-v1. Do not edit.\n"
        "// See link/protocol/README.md: change the contract extract, not this file.\n"
        "package io.github.hazm8.heimdall.link.protocol\n"
        "\n"
        "import kotlinx.serialization.SerialName\n"
        "import kotlinx.serialization.Serializable\n"
        "import kotlinx.serialization.json.JsonElement\n"
        "\n"
        f"{body}\n"
    )
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(text, encoding="utf-8")
    print(f"wrote {out}")


def generate_method(out):
    """The adapter's method enum, from the one allowlist Bifrost's table is generated from."""
    methods = policy()
    lines = [
        "// Generated by link/protocol/generate.py from allowlist.json. Do not edit.",
        "// See link/protocol/README.md: change the allowlist, not this file.",
        "package io.github.hazm8.heimdall.link",
        "",
        "/**",
        " * The one `hermes-gateway-v1` method list Heimdall sends.",
        " *",
        " * A call can only name a method through this enum, so nothing outside Bifrost's Role",
        " * allowlist (ADR-0003) can be sent by accident.",
        " */",
        "internal enum class GatewayMethod(",
        "    val wire: String,",
        ") {",
    ]
    lines += [f'    {method_constant(method)}("{method}"),' for method in sorted(methods)]
    lines.append("}")
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"wrote {out}")


def main():
    parser = argparse.ArgumentParser(description="Generate :link's Kotlin models for hermes-gateway-v1.")
    parser.add_argument("--from", dest="upstream", help="Hermes's gateway-contract.openrpc.json to re-pin from")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT, help="Kotlin file to write")
    parser.add_argument("--method-out", type=Path, default=DEFAULT_METHOD_OUT, help="Kotlin method enum to write")
    args = parser.parse_args()
    if args.upstream:
        pin(args.upstream)
    generate(args.out)
    generate_method(args.method_out)


if __name__ == "__main__":
    main()