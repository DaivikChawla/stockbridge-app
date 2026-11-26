#!/usr/bin/env python3
"""Generate kotlinx.serialization models for android/core/model from backend/openapi.json.

Stdlib only (no Java needed). Handles what FastAPI emits for this API: objects, string enums, `$ref`,
OpenAPI 3.1 nullables (`anyOf: [T, {type: null}]`), arrays, maps (`additionalProperties`), `const`, and
defaults. JSON field names stay snake_case on the wire through @SerialName; Kotlin names are camelCase.

    python3 scripts/gen_kotlin_models.py backend/openapi.json <output .kt file>
"""
from __future__ import annotations

import json
import keyword
import re
import sys
from pathlib import Path

PACKAGE = "com.teamterra.stockbridge.core.model.api"
SKIP = {"HTTPValidationError", "ValidationError"}  # FastAPI internals; our errors are `Problem`
KOTLIN_KEYWORDS = {"as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in", "interface",
                   "is", "null", "object", "package", "return", "super", "this", "throw", "true", "try", "typealias",
                   "typeof", "val", "var", "when", "while"}


def camel(name: str) -> str:
    parts = re.split(r"[_\-\s]+", name)
    out = parts[0] + "".join(p[:1].upper() + p[1:] for p in parts[1:])
    return f"`{out}`" if out in KOTLIN_KEYWORDS or keyword.iskeyword(out) and out in KOTLIN_KEYWORDS else out


def const_name(value: str) -> str:
    n = re.sub(r"[^A-Za-z0-9]+", "_", value).strip("_").upper()
    return n if n and not n[0].isdigit() else f"V_{n}"


def ref_name(ref: str) -> str:
    return ref.rsplit("/", 1)[-1]


def kt_type(schema: dict) -> tuple[str, bool]:
    """(Kotlin type, nullable)."""
    if "$ref" in schema:
        return ref_name(schema["$ref"]), False
    if "anyOf" in schema or "oneOf" in schema:
        options = schema.get("anyOf") or schema.get("oneOf")
        non_null = [o for o in options if o.get("type") != "null"]
        nullable = len(non_null) < len(options)
        if len(non_null) == 1:
            t, _ = kt_type(non_null[0])
            return t, nullable
        return "JsonElement", nullable
    if "const" in schema:
        return {bool: "Boolean", int: "Int", float: "Double"}.get(type(schema["const"]), "String"), False
    t = schema.get("type")
    if isinstance(t, list):
        non_null = [x for x in t if x != "null"]
        inner, _ = kt_type({**schema, "type": non_null[0]}) if len(non_null) == 1 else ("JsonElement", False)
        return inner, "null" in t
    if t == "string":
        return "String", False
    if t == "integer":
        return ("Long" if schema.get("format") == "int64" else "Int"), False
    if t == "number":
        return "Double", False
    if t == "boolean":
        return "Boolean", False
    if t == "array":
        inner, n = kt_type(schema.get("items", {}))
        return f"List<{inner}{'?' if n else ''}>", False
    if t == "object" or "additionalProperties" in schema:
        ap = schema.get("additionalProperties")
        if isinstance(ap, dict) and ap:
            inner, n = kt_type(ap)
            return f"Map<String, {inner}{'?' if n else ''}>", False
        return "JsonObject", False
    return "JsonElement", False


def kt_default(schema: dict, kt: str, nullable: bool) -> str | None:
    if "default" in schema:
        d = schema["default"]
        if d is None:
            return "null"
        if isinstance(d, bool):
            return "true" if d else "false"
        if isinstance(d, (int, float)) and kt in ("Int", "Long", "Double"):
            return f"{d}L" if kt == "Long" else (f"{float(d)}" if kt == "Double" else str(d))
        if isinstance(d, str):
            if "$ref" in schema or kt not in ("String",):
                return f"{kt}.{const_name(d)}"
            return json.dumps(d, ensure_ascii=False)
        if isinstance(d, list) and not d:
            return "emptyList()"
        if isinstance(d, dict) and not d:
            return "emptyMap()" if kt.startswith("Map") else None
        return None
    if "const" in schema:
        return json.dumps(schema["const"]) if isinstance(schema["const"], str) else str(schema["const"]).lower()
    return "null" if nullable else None


def doc(text: str | None, indent: str = "") -> list[str]:
    if not text:
        return []
    lines = [ln.rstrip() for ln in text.strip().splitlines()]
    return [f"{indent}/**"] + [f"{indent} * {ln.replace('*/', '* /')}".rstrip() for ln in lines] + [f"{indent} */"]


def gen_enum(name: str, s: dict) -> list[str]:
    out = doc(s.get("description")) + ["@Serializable", f"enum class {name} {{"]
    for v in s["enum"]:
        out.append(f'    @SerialName("{v}") {const_name(str(v))},')
    out.append("}")
    return out


def gen_class(name: str, s: dict) -> list[str]:
    props = s.get("properties", {})
    required = set(s.get("required", []))
    out = doc(s.get("description")) + ["@Serializable"]
    if not props:
        return out + [f"class {name}"]
    out.append(f"data class {name}(")
    for pname, ps in props.items():
        kt, nullable = kt_type(ps)
        optional = pname not in required
        default = kt_default(ps, kt, nullable or optional)
        if optional and default is None:
            nullable, default = True, "null"
        if default == "null":
            nullable = True
        field = f'    @SerialName("{pname}") val {camel(pname)}: {kt}{"?" if nullable else ""}'
        if default is not None:
            field += f" = {default}"
        out += doc(ps.get("description"), "    ") + [field + ","]
    out.append(")")
    return out


def generate(spec: dict) -> str:
    schemas = spec.get("components", {}).get("schemas", {})
    body: list[str] = []
    for name in sorted(schemas):
        if name in SKIP or name.startswith("Body_"):
            continue
        s = schemas[name]
        body += (gen_enum(name, s) if "enum" in s else gen_class(name, s)) + [""]
    head = [
        "// GENERATED by scripts/gen-api-clients.sh from backend/openapi.json. Do not edit by hand.",
        f"// API: {spec['info']['title']} {spec['info']['version']}",
        "@file:Suppress(\"unused\")",
        "",
        f"package {PACKAGE}",
        "",
        "import kotlinx.serialization.SerialName",
        "import kotlinx.serialization.Serializable",
        "import kotlinx.serialization.json.JsonElement",
        "import kotlinx.serialization.json.JsonObject",
        "",
    ]
    return "\n".join(head + body).rstrip() + "\n"


def main() -> None:
    src, dest = Path(sys.argv[1]), Path(sys.argv[2])
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text(generate(json.loads(src.read_text())), encoding="utf-8")


if __name__ == "__main__":
    main()
