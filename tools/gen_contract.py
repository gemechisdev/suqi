#!/usr/bin/env python3
"""Reads the app's Moshi data classes and Retrofit interfaces and writes the API contract the
Laravel tests check every response against.

    python3 tools/gen_contract.py > ../api/tests/contract/contract.json

Re-run it whenever Models.kt or an *Api.kt interface changes (CI fails if the file is stale)."""
import json, re, sys, pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/java/et/suqi/app/data"


def split_top(s, sep=","):
    out, depth, cur, quote = [], 0, "", False
    i = 0
    while i < len(s):
        c = s[i]
        if c == '"' and (i == 0 or s[i - 1] != "\\"):
            quote = not quote
        if not quote:
            if c in "([{<":
                depth += 1
            elif c in ")]}>" and not (c == ">" and s[i - 1] == "-"):
                depth -= 1
            elif c == sep and depth == 0:
                out.append(cur)
                cur = ""
                i += 1
                continue
        cur += c
        i += 1
    if cur.strip():
        out.append(cur)
    return out


def strip_comments(s):
    s = re.sub(r"/\*.*?\*/", "", s, flags=re.S)
    return re.sub(r"(?m)(^|[^:\"])//[^\n]*", r"\1", s)


def matching_paren(s, start):
    depth, quote = 0, False
    for i in range(start, len(s)):
        c = s[i]
        if c == '"' and s[i - 1] != "\\":
            quote = not quote
        if quote:
            continue
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return i
    raise ValueError("unbalanced")


def parse_models(text):
    models, enums = {}, set()
    text = strip_comments(text)
    enums.update(re.findall(r"enum class (\w+)", text))
    for m in re.finditer(r"@JsonClass\(generateAdapter = true\)\s*data class (\w+)\(", text):
        end = matching_paren(text, m.end() - 1)
        fields = []
        for part in split_top(text[m.end():end]):
            part = part.strip()
            if not part:
                continue
            fm = re.match(r"(?:@\w+(?:\([^)]*\))?\s+)*(?:val|var)\s+(\w+)\s*:\s*(.+?)(?:\s*=\s*(.+))?$", part, re.S)
            if not fm:
                raise ValueError(f"cannot parse field in {m.group(1)}: {part!r}")
            name, typ, default = fm.group(1), fm.group(2).strip(), fm.group(3)
            fields.append({"name": name, "type": typ, "hasDefault": default is not None})
        models[m.group(1)] = fields
    return models, enums


def parse_endpoints(text, consts):
    text = strip_comments(text)
    eps = []
    for m in re.finditer(r'@(GET|POST|PUT|DELETE|PATCH)\(\s*(SuqiEndpoints\.\w+|"[^"]*")\s*\)\s*suspend fun (\w+)\(', text):
        end = matching_paren(text, m.end() - 1)
        tail = text[end + 1:end + 200]
        rt = re.match(r"\s*:\s*ApiResponse<(.+?)>\s*(?:@|suspend|fun|\}|$)", tail + "\n}", re.S)
        if not rt:
            continue
        ref = m.group(2)
        path = ref.strip('"') if ref.startswith('"') else consts[ref.split(".")[1]]
        eps.append({"method": m.group(1), "path": path, "returns": rt.group(1).strip(), "name": m.group(3)})
    return eps


def main():
    models, enums = {}, set()
    for f in (ROOT / "model").glob("*.kt"):
        m, e = parse_models(f.read_text(encoding="utf-8", errors="ignore"))
        models.update(m)
        enums |= e
    for f in (ROOT / "api").glob("*.kt"):
        m, e = parse_models(f.read_text(encoding="utf-8", errors="ignore"))
        models.update(m)
    consts = dict(re.findall(r'const val (\w+) = "([^"]*)"', (ROOT / "api/SuqiEndpoints.kt").read_text(encoding="utf-8")))
    endpoints = []
    for f in sorted((ROOT / "api").glob("*Api*.kt")) + [ROOT / "api/SuqiApiService.kt"]:
        endpoints += parse_endpoints(f.read_text(encoding="utf-8", errors="ignore"), consts)
    seen, uniq = set(), []
    for e in endpoints:
        k = (e["method"], e["path"], e["returns"])
        if k not in seen:
            seen.add(k)
            uniq.append(e)
    json.dump({"models": models, "enums": sorted(enums), "endpoints": uniq}, sys.stdout, indent=1, sort_keys=True)
    print()


main()
