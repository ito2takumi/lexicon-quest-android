"""Extract Vocabulary Lab data from legacy/index.html (the Web version).

Usage:
    python tools/extract_vocab.py inventory    # print the word inventory as JSON (layers combined like the Web version)
    python tools/extract_vocab.py report       # print a summary (counts, overlaps, missing fields)

Layers are applied in the same order as the Web version (from line 1454 on):
  1. Diagnostic DATA (word|definition, 25 domains x 12 words) and packs PK/EXT/GP/IELTS_CONTEXT
  2. ALL = words in the packs; diagnostic words not in a pack are added from DATA
  3. Definitions are overridden by DEFINITION_ROWS and EXTRA_ROWS (EXTRA_ROWS wins)
  4. Domain = the domain of the DATA word; otherwise the pack's dm; 'mutation' is fixed to 9
Uses only the standard library. legacy/index.html is only read, never modified.
"""
from __future__ import annotations

import json
import re
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LEGACY = ROOT / "legacy" / "index.html"


def _json_const(src: str, name: str):
    m = re.search(rf"const {name} *= *(\[.*?\]);\n", src, re.S)
    if not m:
        raise ValueError(f"{name} not found")
    return json.loads(m.group(1))


def _block(src: str, start: str, end: str) -> str:
    i = src.index(start)
    return src[i:src.index(end, i)]


def _split_lines(text: str, n: int) -> list[list[str]]:
    rows = []
    for line in text.split("\n"):
        parts = line.split("|")
        rows.append((parts + [""] * n)[:n])
    return rows


def load(src: str) -> dict:
    domains = _json_const(src, "DOM")
    data_block = _block(src, "const DATA=[", "`];") + "`"
    diag = []
    for d, text in enumerate(re.findall(r"`([^`]*)`", data_block)):
        for w, c in _split_lines(text, 2):
            diag.append({"w": w, "c": c, "d": d})

    packs = []
    pk_block = _block(src, "const PK=[", "].map(p=>")
    for i, (t, ic, dm, w) in enumerate(
            re.findall(r"\{t:'([^']*)',ic:'([^']*)',dm:([0-9]+|null),w:`([^`]*)`\}", pk_block)):
        words = [{"w": a, "d": b, "e": c or None, "et": None} for a, b, c in _split_lines(w, 3)]
        packs.append({"id": str(i), "t": t, "ic": ic, "dm": None if dm == "null" else int(dm),
                      "group": "foundation", "words": words})
    for name, group in (("EXT", "field"), ("GP", "gap")):
        block = _block(src, f"const {name}=[", "].map(([")
        for pid, t, ic, dm, w in re.findall(r"\['([a-z0-9-]+)','([^']*)','([^']*)',([0-9]+|null),`([^`]*)`\]", block):
            words = [{"w": a, "d": b, "et": c or None, "e": e or None} for a, b, c, e in _split_lines(w, 4)]
            packs.append({"id": pid, "t": t, "ic": ic, "dm": None if dm == "null" else int(dm),
                          "group": group, "words": words})
    context = _json_const(src, "IELTS_CONTEXT")
    packs.append({"id": "ielts-context", "t": "IELTS Reading · Phrasal Verbs in Context", "ic": "🔎", "dm": None,
                  "group": "context", "words": [{"w": r[0], "d": r[1], "et": r[2], "e": r[3]} for r in context]})

    revised = dict(_json_const(src, "DEFINITION_ROWS"))
    extra = _json_const(src, "EXTRA_ROWS")
    for word, d, ex, fig, topic in extra:
        revised[word] = d
    context_rows = _json_const(src, "CONTEXT_ROWS")
    subject = {q["w"]: context_rows[i] for i, q in enumerate(diag)}
    for word, d, ex, fig, topic in extra:
        subject[word] = [ex, fig]

    # ALL: words in packs (later packs win on the same word), then diagnostic words not in a pack
    allw: dict[str, dict] = {}
    for p in packs:
        for x in p["words"]:
            allw[x["w"]] = dict(x)
    for q in diag:
        allw.setdefault(q["w"], {"w": q["w"], "d": q["c"], "e": None, "et": None})

    by_domain = {q["w"]: q["d"] for q in diag}
    for p in packs:
        if p["dm"] is None:
            continue
        for x in p["words"]:
            by_domain.setdefault(x["w"], p["dm"])
    by_domain["mutation"] = 9

    diag_index = {q["w"]: i for i, q in enumerate(diag)}
    in_packs: dict[str, list[str]] = {}
    for p in packs:
        for x in p["words"]:
            in_packs.setdefault(x["w"], []).append(p["id"])

    words = []
    for w, x in allw.items():
        words.append({
            "headword": w,
            "definition": revised.get(w, x["d"]),
            "originalDefinition": x["d"],
            "example": x.get("e"),
            "etymology": x.get("et"),
            "domain": by_domain.get(w),
            "diagnosticIndex": diag_index.get(w),
            "packs": in_packs.get(w, []),
            "context": subject.get(w),
        })
    return {"domains": domains, "diagnostic": diag, "packs": packs, "context": context, "words": words}


def report(inv: dict) -> str:
    words = inv["words"]
    diag_words = [w for w in words if w["diagnosticIndex"] is not None]
    pack_words = [w for w in words if w["packs"]]
    lines = [
        f"分野: {len(inv['domains'])}",
        f"語の総数(重複なし): {len(words)}",
        f"  診断の語: {len(diag_words)}(うちパックにもある語: {sum(1 for w in diag_words if w['packs'])})",
        f"  パックの語: {len(pack_words)}(診断にない語: {sum(1 for w in pack_words if w['diagnosticIndex'] is None)})",
        f"  複数のパックに入っている語: {sum(1 for w in words if len(w['packs']) > 1)}",
        f"  句(空白を含む): {sum(1 for w in words if ' ' in w['headword'])}",
        f"  大文字を含む: {sum(1 for w in words if w['headword'] != w['headword'].lower())}",
        f"  [..] 付きの例文がない: {sum(1 for w in words if not (w['example'] and '[' in w['example']))}",
        f"  語源がない: {sum(1 for w in words if not w['etymology'])}",
        f"  分野が決まらない: {sum(1 for w in words if w['domain'] is None)}",
        f"  定義が修正版で上書き: {sum(1 for w in words if w['definition'] != w['originalDefinition'])}",
        "",
        "パック:",
    ]
    for p in inv["packs"]:
        dm = inv["domains"][p["dm"]] if p["dm"] is not None else "-"
        lines.append(f"  {p['id']:>13} [{p['group']}] {p['t']} ({len(p['words'])}語, 分野: {dm})")
    lines.append("")
    lines.append("診断の分野ごとの語数: " + str(sorted(Counter(q["d"] for q in inv["diagnostic"]).values())))
    lines.append("分野ごとの語数(全体): " + ", ".join(
        f"{inv['domains'][d]}={n}" for d, n in sorted(Counter(w["domain"] for w in words if w["domain"] is not None).items())))
    return "\n".join(lines)


def main(argv: list[str]) -> int:
    if len(argv) != 2 or argv[1] not in ("inventory", "report"):
        print(__doc__)
        return 2
    inv = load(LEGACY.read_text(encoding="utf-8"))
    sys.stdout.reconfigure(encoding="utf-8")
    print(json.dumps(inv, ensure_ascii=False, indent=2) if argv[1] == "inventory" else report(inv))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
