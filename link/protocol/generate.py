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
DEFAULT_OUT = HERE.parent / "build" / "generated" / "protocol" / "kotlin" / "io" / "github" / "hazm8" / "heimdall" / "link" / "protocol" / "GatewayContract.kt"

# The only methods HermesGateway's Bifrost adapter sends (ADR-0003). Mirror of
# GatewayMethod in BifrostConnection.kt; a :link test asserts the two agree.
ALLOWLIST = {
    "session.list",
    "session.active_list",
    "session.history",
    "session.resume",
    "prompt.submit",
    "session.interrupt",
    "approval.respond",
}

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


def pin(upstream):
    """Write the extract: allowlisted methods plus every schema their results reach."""
    contract = json.loads(Path(upstream).read_text(encoding="utf-8"))
    schemas = contract["components"]["schemas"]
    methods = [m for m in contract["methods"] if m["name"] in ALLOWLIST]
    missing = ALLOWLIST - {m["name"] for m in methods}
    if missing:
        sys.exit(f"upstream has no such method: {sorted(missing)}")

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


def main():
    parser = argparse.ArgumentParser(description="Generate :link's Kotlin models for hermes-gateway-v1.")
    parser.add_argument("--from", dest="upstream", help="Hermes's gateway-contract.openrpc.json to re-pin from")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT, help="Kotlin file to write")
    args = parser.parse_args()
    if args.upstream:
        pin(args.upstream)
    generate(args.out)


if __name__ == "__main__":
    main()