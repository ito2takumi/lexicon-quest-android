"""Extract Word Components data from legacy/index.html (the Web version) and report duplicate elements.

Usage:
    python tools/extract_legacy.py elements            # print elements as JSON
    python tools/extract_legacy.py duplicates          # print the duplicate-element report
    python tools/extract_legacy.py merged              # print elements merged per SPEC 5.2 (with IDs and legacy keys)
    python tools/extract_legacy.py components          # write app/src/main/assets/components.json

Tests: python -m unittest discover -s tools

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
COMPONENTS_JSON = ROOT / "app" / "src" / "main" / "assets" / "components.json"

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


# Elements with the same spelling but different meanings get IDs by meaning (SPEC 5.1, 5.2).
# Key: (legacy unit number, legacy form string)
ID_OVERRIDES = {
    (10, "in-/im-"): "el_in_not",
    (18, "in-/im-/en-"): "el_in_into",
}
ORIGIN_BY_TITLE = (("Latin", "latin"), ("Greek", "greek"), ("Old English", "oe"))
KIND_LETTER = {"prefix": "p", "root": "r", "suffix": "s"}

# Origins for elements whose unit title does not say (SPEC 5.2). Assigned from etymology.
# "other" = mainly via French with an unclear source.
_L, _G, _O = ("latin",), ("greek",), ("oe",)
ORIGIN_BY_ID = {
    # Level 1: prefixes
    "el_dis": _L, "el_in_not": _L, "el_inter": _L, "el_mis": _O, "el_over": _O, "el_pre": _L,
    "el_re": _L, "el_un": _O, "el_under": _O,
    "el_bi": _L, "el_mega": _G, "el_micro": _G, "el_mid": _O, "el_multi": _L, "el_poly": _G,
    "el_semi": _L, "el_super": _L, "el_tri": ("latin", "greek"), "el_uni": _L,
    # Level 1: suffixes and roots
    "el_able": _L, "el_er": ("oe", "latin"), "el_ful": _O, "el_ish": _O, "el_ist": _G, "el_less": _O,
    "el_ly": _O, "el_ment": _L, "el_ness": _O, "el_tion": _L,
    "el_aud": _L, "el_bio": _G, "el_dict": _L, "el_geo": _G, "el_graph": _G, "el_phon": _G,
    "el_port": _L, "el_scrib": _L, "el_spect": _L, "el_struct": _L,
    # Level 2
    "el_auto": _G, "el_co": _L, "el_de": _L, "el_ex": _L, "el_non": _L, "el_post": _L, "el_pro": _L,
    "el_tele": _G,
    "el_al": _L, "el_en": _O, "el_hood": _O, "el_ism": _G, "el_ity": _L, "el_ive": _L,
    "el_ize": ("greek", "latin"), "el_ology": _G, "el_ous": _L, "el_ship": _O,
    # Level 3
    "el_ad": _L, "el_com": _L, "el_dif": _L, "el_ef": _L, "el_il": _L, "el_in_into": _L, "el_intra": _L,
    "el_op": _L, "el_se": _L, "el_sup": _L,
    "el_gram": _G, "el_cardi": _G, "el_derm": _G, "el_gastr": _G, "el_hem": _G, "el_neo": _G,
    "el_neur": _G, "el_ortho": _G, "el_osteo": _G, "el_pan": _G,
    "el_age": _L, "el_ance": _L, "el_ant": _L, "el_ary": _L, "el_ate": _L, "el_ee": _L, "el_ian": _L,
    "el_ic": ("greek", "latin"), "el_let": ("other",), "el_ure": _L, "el_ward": _O,
    # Level 6
    "el_aceous": _L, "el_acious": _L, "el_esque": ("other",), "el_ific": _L, "el_ile": _L,
    "el_ine": _L, "el_itious": _L, "el_ory": _L, "el_ose": _L, "el_vorous": _L,
    "el_archy": _G, "el_ard": ("other",), "el_cide": _L, "el_ectomy": _G, "el_itude": _L,
    "el_loquy": _L, "el_mancy": _G, "el_mony": _L, "el_ule": _L,
}


def _origin(unit_title: str) -> str | None:
    for word, tag in ORIGIN_BY_TITLE:
        if word in unit_title:
            return tag
    return None  # The unit title does not say (Everyday etc.); decided later


def _uniq(seq):
    seen, out = set(), []
    for x in seq:
        if x not in seen:
            seen.add(x)
            out.append(x)
    return out


def _base_id(form: str) -> str:
    s = re.sub(r"[^a-z]", "", form.split("/")[0].lower())
    if not s:
        raise ValueError(f"cannot make an ID from: {form!r}")
    return "el_" + s


def merge_elements(rows: list[dict]) -> list[dict]:
    """Merge duplicates into one element each (SPEC 5.2). Raises if IDs collide."""
    overridden = {i for i, r in enumerate(rows) if (r["unit"], r["form"]) in ID_OVERRIDES}
    rest = [r for i, r in enumerate(rows) if i not in overridden]
    groups = [[r] for i, r in enumerate(rows) if i in overridden]
    dup = duplicate_groups(rest)
    in_dup = {id(r) for g in dup for r in g}
    groups += dup + [[r] for r in rest if id(r) not in in_dup]

    merged = []
    for g in groups:
        g = sorted(g, key=lambda r: (r["level"], r["unit"]))
        forms = _uniq(f for r in g for f in r["forms"])
        meanings = _uniq(m.strip() for r in g for m in r["meaning"].split(";") if m.strip())
        el_id = ID_OVERRIDES.get((g[0]["unit"], g[0]["form"])) or _base_id(forms[0])
        shapes = {shape(f) for f in forms}
        merged.append({
            "id": el_id,
            "forms": forms,
            "meaning": "; ".join(meanings),
            "kind": KIND_LETTER[shapes.pop()] if len(shapes) == 1 else "?",
            "origins": sorted({o for r in g if (o := _origin(r["unitTitle"]))}),
            "level": g[0]["level"],
            "examples": [e for r in g for e in r["examples"]],
            "legacyKeys": [f"e:{r['unit']}:{r['form']}" for r in g],
            "unit": g[0]["unit"],
        })
    ids = defaultdict(list)
    for m in merged:
        ids[m["id"]].append(m["legacyKeys"])
    clash = {k: v for k, v in ids.items() if len(v) > 1}
    if clash:
        raise ValueError(f"ID collision: {clash}")
    for m in merged:
        extra = ORIGIN_BY_ID.get(m["id"])
        if m["origins"] and extra:
            raise ValueError(f"{m['id']}: origin already set by unit title; remove it from ORIGIN_BY_ID")
        if not m["origins"]:
            if not extra:
                raise ValueError(f"{m['id']}: origin unknown; add it to ORIGIN_BY_ID")
            m["origins"] = list(extra)
    unused = set(ORIGIN_BY_ID) - set(ids)
    if unused:
        raise ValueError(f"ORIGIN_BY_ID has unknown IDs: {sorted(unused)}")
    return sorted(merged, key=lambda m: (m["level"], m["legacyKeys"][0]))


def level_info(src: str) -> list[dict]:
    curr = _block(src, "const CURR=[", "];")
    out = []
    for level, (name, goal, ids) in enumerate(CURR_ENTRY.findall(curr), start=1):
        out.append({"level": level, "name": name.split("·")[-1].strip(), "goal": goal,
                    "units": [int(u) for u in ids.split(",")]})
    return out


def build_components(src: str) -> dict:
    """Build components.json (SPEC 5.2). For now the units follow the Web version's 22 units."""
    units = load_units(src)
    merged = merge_elements(element_rows(units))
    by_unit = defaultdict(list)
    for m in merged:
        by_unit[m["unit"]].append(m)
    levels = level_info(src)
    out_units, counter = [], defaultdict(int)
    for lv in levels:
        for ui in lv["units"]:
            u = units[ui]
            counter[(lv["level"], u["kind"])] += 1
            # Keep the Web version's element order inside the unit
            order = {it["form"]: n for n, it in enumerate(u["items"])}
            els = sorted(by_unit[ui], key=lambda m: order[m["legacyKeys"][0].split(":", 2)[2]])
            out_units.append({
                "id": f"un_{lv['level']}_{u['kind']}_{counter[(lv['level'], u['kind'])]:02d}",
                "level": lv["level"], "kind": u["kind"], "title": u["title"], "legacyIndex": ui,
                "elementIds": [m["id"] for m in els],
            })
    import ipa  # tools/ipa.py (SPEC 5.7)

    import legacy_media  # SPEC 5.8

    def with_ipa(ex: dict) -> dict:
        value, _src = ipa.lookup(ex["word"])
        if value is None:
            raise ValueError(f"no IPA for {ex['word']!r}; add it to tools/ipa_manual.json")
        out = {**ex, "ipa": value}
        if (photo := legacy_media.photo_for(ex["word"].lower())):
            out["photo"] = photo
        if (plot := legacy_media.plot_for(ex["word"].lower())):
            out["plot"] = plot
        return out

    elements = [{
        "id": m["id"], "forms": m["forms"], "meaning": m["meaning"], "kind": m["kind"],
        "origins": m["origins"], "examples": [with_ipa(e) for e in m["examples"]], "legacyKeys": m["legacyKeys"],
    } for m in merged]
    return {
        "schemaVersion": 1,
        "levels": [{"level": lv["level"], "name": lv["name"], "goal": lv["goal"]} for lv in levels],
        "units": out_units,
        "elements": elements,
    }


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
    if len(argv) != 2 or argv[1] not in ("elements", "duplicates", "merged", "components"):
        print(__doc__)
        return 2
    src = LEGACY.read_text(encoding="utf-8")
    rows = element_rows(load_units(src))
    sys.stdout.reconfigure(encoding="utf-8")
    if argv[1] == "components":
        COMPONENTS_JSON.parent.mkdir(parents=True, exist_ok=True)
        text = json.dumps(build_components(src), ensure_ascii=False, indent=2) + "\n"
        COMPONENTS_JSON.write_text(text, encoding="utf-8", newline="\n")
        print(f"wrote {COMPONENTS_JSON.relative_to(ROOT).as_posix()}")
    elif argv[1] == "elements":
        print(json.dumps(rows, ensure_ascii=False, indent=2))
    elif argv[1] == "merged":
        print(json.dumps(merge_elements(rows), ensure_ascii=False, indent=2))
    else:
        print(report(rows))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
