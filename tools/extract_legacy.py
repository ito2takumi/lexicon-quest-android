"""Extract Word Components data from legacy/index.html (the Web version) and report duplicate elements.

Usage:
    python tools/extract_legacy.py elements            # print elements as JSON
    python tools/extract_legacy.py duplicates          # print the duplicate-element report

Uses only the standard library. legacy/index.html is only read, never modified.
"""
from __future__ import annotations

import json
import re
import sys
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LEGACY = ROOT / "legacy" / "index.html"

# One RAW entry: ["title","tier","kind","icon",`lines`]
RAW_ENTRY = re.compile(r'\["([^"]*)","([^"]*)","([a-z])","([^"]*)",`([^`]*)`\]')
CURR_ENTRY = re.compile(r"\{n:'([^']*)',g:'([^']*)',u:\[([0-9,]+)\]\}")
KIND_NAME = {"p": "prefix", "r": "root", "s": "suffix", "o": "old-english"}


def _block(src: str, start: str, end: str) -> str:
    i = src.index(start)
    return src[i:src.index(end, i)]


def load_units(src: str) -> list[dict]:
    """Same interpretation as the Web version's RAW -> U (split rules included)."""
    raw = _block(src, "const RAW=[", "\n];")
    units = []
    for i, (title, tier, kind, icon, text) in enumerate(RAW_ENTRY.findall(raw)):
        items = []
        for line in text.split("\n"):
            a, m, w = (line.split("|") + ["", ""])[:3]
            words = []
            for x in w.split(","):
                parts = x.split(":")
                f, j = parts[0], (parts[1] if len(parts) > 1 else "")
                words.append({"bracket": f, "word": re.sub(r"[\[\]]", "", f), "gloss": j})
            items.append({"form": a, "meaning": m, "examples": words})
        units.append({"index": i, "title": title, "tier": tier, "kind": kind, "icon": icon, "items": items})
    curr = _block(src, "const CURR=[", "];")
    for level, (_n, _g, ids) in enumerate(CURR_ENTRY.findall(curr), start=1):
        for u in ids.split(","):
            units[int(u)]["level"] = level
    return units


def element_rows(units: list[dict]) -> list[dict]:
    rows = []
    for u in units:
        for it in u["items"]:
            rows.append({
                "unit": u["index"], "unitTitle": u["title"], "level": u.get("level"), "kind": u["kind"],
                "form": it["form"], "forms": [f.strip() for f in it["form"].split("/") if f.strip()],
                "meaning": it["meaning"], "examples": it["examples"],
            })
    return rows


def _norm(form: str) -> str:
    """Keep the hyphen position: 'ant-' (prefix) and '-ant' (suffix) are different."""
    return form.strip().lower()


def shape(form: str) -> str:
    """Element type judged from the hyphen position (decides p/r/s even for Old English)."""
    f = form.strip()
    if f.endswith("-") and not f.startswith("-"):
        return "prefix"
    if f.startswith("-") and not f.endswith("-"):
        return "suffix"
    return "root"


def duplicate_groups(rows: list[dict]) -> list[list[dict]]:
    """Group rows that share at least one form, ignoring hyphens (union-find)."""
    parent = list(range(len(rows)))

    def find(x: int) -> int:
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    first: dict[str, int] = {}
    for i, r in enumerate(rows):
        for f in r["forms"]:
            key = _norm(f)
            if not key:
                continue
            if key in first:
                parent[find(i)] = find(first[key])
            else:
                first[key] = i
    groups: dict[int, list[dict]] = defaultdict(list)
    for i, r in enumerate(rows):
        groups[find(i)].append(r)
    return [g for g in groups.values() if len(g) > 1]


def classify(group: list[dict]) -> str:
    same_forms = len({tuple(sorted(r["forms"])) for r in group}) == 1
    same_meaning = len({r["meaning"] for r in group}) == 1
    if same_forms and same_meaning:
        return "A: 表記も意味も同じ"
    if same_forms:
        return "B: 表記が同じで、意味の書き方が違う"
    return "C: 表記が一部だけ重なる"


def report(rows: list[dict]) -> str:
    groups = duplicate_groups(rows)
    groups.sort(key=lambda g: (classify(g), _norm(g[0]["forms"][0])))
    out = [f"要素の行数: {len(rows)}  重複グループ: {len(groups)}  (重複に関わる行: {sum(len(g) for g in groups)})", ""]
    current = None
    for g in groups:
        c = classify(g)
        if c != current:
            out += ["", f"## {c}", ""]
            current = c
        out.append(f"- {' | '.join(sorted({r['form'] for r in g}))}")
        for r in g:
            ex = ", ".join(e["word"] for e in r["examples"])
            out.append(f"    L{r['level']} 単元{r['unit']:>2} {r['unitTitle']} [{KIND_NAME[r['kind']]}] "
                       f"{r['form']} = {r['meaning']}  (例: {ex})")
    return "\n".join(out)


def main(argv: list[str]) -> int:
    if len(argv) != 2 or argv[1] not in ("elements", "duplicates"):
        print(__doc__)
        return 2
    rows = element_rows(load_units(LEGACY.read_text(encoding="utf-8")))
    sys.stdout.reconfigure(encoding="utf-8")
    if argv[1] == "elements":
        print(json.dumps(rows, ensure_ascii=False, indent=2))
    else:
        print(report(rows))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
