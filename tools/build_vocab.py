"""Generate the Vocabulary Lab JSON (SPEC 5.3).

Usage:
    python tools/build_vocab.py        # write vocab_words.json, vocab_packs.json, context_items.json to app/src/main/assets/

Inputs:
    legacy/index.html          the Web version (read only)
    tools/vocab_src/meta.tsv   pos, difficulty and US spelling of the Web version's words
    tools/vocab_src/existing_edits.tsv   rewritten definitions and added examples for the Web version's words
Word breakdowns are computed here with the same rules as the Web version's cbOf and stored in JSON (the app does not compute them).
Uses only the standard library.
"""
from __future__ import annotations

import csv
import json
import re
import sys
from pathlib import Path

import extract_legacy
import extract_vocab
import ipa
import legacy_media

ROOT = Path(__file__).resolve().parent.parent
SRC = Path(__file__).resolve().parent / "vocab_src"
ASSETS = ROOT / "app" / "src" / "main" / "assets"

# SPEC 5.3: domain IDs in the same order as the Web version's DOM
DOMAIN_IDS = [
    "anthropology", "archaeology", "chemistry", "geology", "space", "physics", "biology", "ecology",
    "medicine", "genetics", "psychology", "linguistics", "sociology", "economics", "politics", "philosophy",
    "mathematics", "computing", "engineering", "architecture", "meteorology", "oceanography", "agriculture",
    "arts", "history",
]
DOMAIN_NAMES = [
    "Anthropology", "Archaeology", "Chemistry", "Geology", "Space Science", "Physics", "Biology",
    "Ecology & Environment", "Medicine & Anatomy", "Genetics & Evolution", "Psychology", "Linguistics",
    "Sociology & Education", "Economics & Finance", "Politics & Law", "Philosophy & Logic",
    "Mathematics & Statistics", "Computing & Technology", "Engineering & Metallurgy",
    "Architecture & Urban Planning", "Meteorology & Climate", "Oceanography & Geography", "Agriculture & Food",
    "Arts & Literature", "History & Religion",
]
# Web version pack ID -> (new ID, group)
PACK_IDS = {
    "0": ("pk_steel", "foundation"), "1": ("pk_land", "foundation"), "2": ("pk_history_power", "foundation"),
    "3": ("pk_change", "foundation"),
    "e0": ("pk_archaeology", "field"), "e1": ("pk_chemistry", "field"), "e2": ("pk_medicine", "field"),
    "e3": ("pk_architecture", "field"), "e4": ("pk_economics", "field"), "e5": ("pk_biology", "field"),
    "e6": ("pk_geology", "field"),
    "g0": ("pk_gaps", "gap"), "g1": ("pk_academic_adjectives", "gap"), "g2": ("pk_academic_verbs", "gap"),
    "g3": ("pk_fixed_phrases", "phrase"), "g4": ("pk_collocations", "phrase"),
    "ielts-context": ("pk_context", "context"),
}
POS = {"n": "noun", "v": "verb", "adj": "adj", "adv": "adv", "phr": "phrase"}


def word_id(headword: str) -> str:
    s = re.sub(r"[^a-z0-9]+", "_", headword.lower()).strip("_")
    if not s:
        raise ValueError(f"cannot make an ID from: {headword!r}")
    return "wd_" + s


def load_meta() -> dict[str, dict]:
    meta = {}
    with (SRC / "meta.tsv").open(encoding="utf-8", newline="") as f:
        for row in csv.reader(f, delimiter="\t"):
            if not row or row[0].startswith("#"):
                continue
            hw, pos, diff, *rest = row
            if hw in meta:
                raise ValueError(f"meta.tsv: duplicate {hw!r}")
            meta[hw] = {"pos": POS[pos], "difficulty": int(diff), "us": rest[0] if rest and rest[0] else None}
    return meta


def load_edits() -> dict[str, dict]:
    """vocab_src/existing_edits.tsv: rewritten definitions and added examples for the Web version's words (keyed by US-spelling headword)."""
    edits = {}
    path = SRC / "existing_edits.tsv"
    if not path.exists():
        return edits
    with path.open(encoding="utf-8", newline="") as f:
        for row in csv.reader(f, delimiter="	", quoting=csv.QUOTE_NONE):
            if not row or row[0].startswith("#"):
                continue
            hw, definition, example = (row + ["", ""])[:3]
            if hw in edits:
                raise ValueError(f"existing_edits.tsv: duplicate {hw!r}")
            if example and not re.search(r"\[.+?\]", example):
                raise ValueError(f"existing_edits.tsv: the example for {hw!r} has no [...]")
            edits[hw] = {"definition": definition.strip() or None, "example": example.strip() or None}
    return edits


NEW_WORD_COLUMNS = ("domain", "headword", "pos", "difficulty", "definition", "example", "split")


def load_new_words() -> list[dict]:
    """vocab_src/new_words_*.tsv: new words for the diagnostic pool (SPEC 5.3). Self-written.
    Columns: domain ID, headword (US spelling), pos (n/v/adj/adv/phr), difficulty (1-3), definition, example ([...] required),
    split (optional, CBX form such as "duct|ile". Only for words that split into elements)"""
    out = []
    for path in sorted(SRC.glob("new_words_*.tsv")):
        with path.open(encoding="utf-8", newline="") as f:
            for n, row in enumerate(csv.reader(f, delimiter="	", quoting=csv.QUOTE_NONE), start=1):
                if not row or row[0].startswith("#"):
                    continue
                if len(row) < 6:
                    raise ValueError(f"{path.name}:{n}: too few columns")
                rec = dict(zip(NEW_WORD_COLUMNS, (row + [""])[:7]))
                if rec["domain"] not in DOMAIN_IDS:
                    raise ValueError(f"{path.name}:{n}: unknown domain {rec['domain']!r}")
                rec["pos"] = POS[rec["pos"]]
                rec["difficulty"] = int(rec["difficulty"])
                rec["where"] = f"{path.name}:{n}"
                out.append(rec)
    return out


# ---------- Word breakdowns (port of the Web version's cbOf) ----------

def _template_block(src: str, start: str) -> str:
    i = src.index(start) + len(start)
    return src[i:src.index("`.trim()", i)]


def breakdown_tables(src: str):
    units = extract_legacy.load_units(src)
    el = []  # Web version EL: {s, m, k}
    for u in units:
        for it in u["items"]:
            m0 = re.sub(r"\(.*?\)", "", it["meaning"].split(";")[0]).strip()
            for f in it["form"].split("/"):
                t = f.strip()
                s = t.replace("-", "").lower()
                if len(s) >= 2:
                    k = "p" if t.endswith("-") else "s" if t.startswith("-") else "r"
                    el.append({"s": s, "m": m0, "k": k})
    # The 6 extra elements the Web version adds to EL (from line 1057; the first line is the marker itself)
    extras = "ion|act or state|s" + _template_block(src, "`ion|act or state|s")
    for line in extras.split("\n"):
        if line.strip():
            s, m, k = line.split("|")
            el.append({"s": s, "m": m, "k": k})
    cbx = {}
    for line in _template_block(src, "const CBX={};`").split("\n"):
        if line.strip():
            w, sp = line.split(":", 1)
            cbx[w] = sp
    written = dict(extract_vocab._json_const(src, "BREAKDOWN_ROWS"))
    return el, cbx, written


def cb_of(word: str, el: list[dict], cbx: dict[str, str]) -> list[dict] | None:
    sp = cbx.get(word.lower().strip())
    if not sp:
        return None
    return cb_split(sp, el)


def cb_split(sp: str, el: list[dict]) -> list[dict]:
    """A split string in CBX form ("cor=thoroughly|ros|ion") -> parts. Same rules as the Web version's cbOf."""
    ps = sp.split("|")
    n = len(ps)
    out = []
    for i, p in enumerate(ps):
        eq = p.find("=")
        t = p if eq < 0 else p[:eq]
        mo = None if eq < 0 else p[eq + 1:]
        pf = "p" if n > 1 and i == 0 else "s" if n > 1 and i == n - 1 else "r"
        if mo == "":
            out.append({"t": t, "m": None, "k": "x"})
            continue
        c = [e for e in el if e["s"] == t]
        e = (next((x for x in c if x["k"] == pf), None) or next((x for x in c if x["k"] == "r"), None)
             or (next((x for x in c if x["k"] == "p"), None) if i < n - 1 else None)
             or (next((x for x in c if x["k"] == "s"), None) if i > 0 else None))
        if mo:
            out.append({"t": t, "m": mo, "k": pf})
        elif e:
            out.append({"t": t, "m": e["m"], "k": e["k"]})
        else:
            out.append({"t": t, "m": None, "k": "x"})
    return out


def element_index(src: str) -> dict[tuple[str, str], str]:
    """(form without hyphens, p/r/s) -> element ID"""
    merged = extract_legacy.merge_elements(extract_legacy.element_rows(extract_legacy.load_units(src)))
    idx = {}
    for m in merged:
        for f in m["forms"]:
            k = {"prefix": "p", "suffix": "s", "root": "r"}[extract_legacy.shape(f)]
            idx.setdefault((f.replace("-", "").lower(), k), m["id"])
    return idx


def make_breakdown(legacy_hw: str, el, cbx, written, elements, split: str | None = None) -> dict | None:
    parts = cb_split(split, el) if split else cb_of(legacy_hw, el, cbx)
    text = None if split else written.get(legacy_hw)
    if parts is None and text is None:
        return None
    out_parts = [{
        "text": p["t"], "meaning": p["m"],
        "elementId": elements.get((p["t"].lower(), p["k"])) if p["k"] != "x" else None,
    } for p in (parts or []) if p["t"]]
    return {"text": text, "parts": out_parts}


# ---------- Assembly ----------

def _us_in_brackets(example: str | None, legacy_hw: str, us: str | None) -> str | None:
    if not example or not us:
        return example

    def fix(m: re.Match) -> str:
        inner = m.group(1)
        def rep(mm: re.Match) -> str:
            s = mm.group(0)
            return us[0].upper() + us[1:] if s[0].isupper() else us
        return "[" + re.sub(re.escape(legacy_hw), rep, inner, flags=re.I) + "]"

    return re.sub(r"\[(.+?)\]", fix, example)


def build(src: str) -> tuple[dict, dict, dict]:
    inv = extract_vocab.load(src)
    meta = load_meta()
    el, cbx, written = breakdown_tables(src)
    elements = element_index(src)

    missing = [w["headword"] for w in inv["words"] if w["headword"] not in meta]
    extra = [hw for hw in meta if hw not in {w["headword"] for w in inv["words"]}]
    if missing or extra:
        raise ValueError(f"meta.tsv mismatch: missing {missing}, unknown {extra}")

    context_words = {r[0] for r in inv["context"]}
    words, id_of = [], {}
    for w in inv["words"]:
        hw_legacy = w["headword"]
        m = meta[hw_legacy]
        hw = m["us"] or hw_legacy
        wid = word_id(hw)
        if wid in id_of.values():
            raise ValueError(f"duplicate ID {wid}")
        id_of[hw_legacy] = wid
        value, _src = ipa.lookup(hw)
        if value is None:
            value, _src = ipa.lookup(hw_legacy)
        if value is None:
            raise ValueError(f"no IPA for {hw!r}; add it to tools/ipa_manual.json")
        entry = {
            "id": wid,
            "headword": hw,
            "pos": m["pos"],
            "definition": w["definition"],
            "example": _us_in_brackets(w["example"], hw_legacy, m["us"]),
            "etymology": None if hw_legacy in context_words else w["etymology"],
            "domain": DOMAIN_IDS[w["domain"]] if w["domain"] is not None else None,
            "difficulty": m["difficulty"],
            "inDiagnosticPool": w["diagnosticIndex"] is not None,
            "ipa": value,
            "breakdown": make_breakdown(hw_legacy, el, cbx, written, elements),
        }
        if m["us"]:
            entry["legacyHeadwords"] = [hw_legacy]
        if w["diagnosticIndex"] is not None:
            entry["legacyDiagnosticIndex"] = w["diagnosticIndex"]
        # SPEC 5.8: In context sentence, flow diagram, concept figure, photo
        ctx = w.get("context")
        if ctx and ctx[0]:
            entry["context"] = ctx[0]
        if ctx and len(ctx) > 1 and ctx[1]:
            entry["figure"] = ctx[1]
        if (plot := legacy_media.plot_for(hw_legacy)):
            entry["plot"] = plot
        if (photo := legacy_media.photo_for(hw_legacy)):
            entry["photo"] = photo
        words.append(entry)

    packs = []
    for p in inv["packs"]:
        pid, group = PACK_IDS[p["id"]]
        packs.append({
            "id": pid, "title": p["t"], "group": group,
            "domain": DOMAIN_IDS[p["dm"]] if p["dm"] is not None else None,
            "wordIds": [id_of[x["w"]] for x in p["words"]],
            "legacyIds": [p["id"]],
        })

    for rec in load_new_words():
        hw = rec["headword"].strip()
        wid = word_id(hw)
        if wid in id_of.values() or any(w["id"] == wid for w in words):
            raise ValueError(f"{rec['where']}: duplicate ID {wid} ({hw})")
        value, _src = ipa.lookup(hw)
        if value is None:
            raise ValueError(f"{rec['where']}: no IPA for {hw!r}; add it to tools/ipa_manual.json")
        words.append({
            "id": wid,
            "headword": hw,
            "pos": rec["pos"],
            "definition": rec["definition"].strip(),
            "example": rec["example"].strip(),
            "etymology": None,
            "domain": rec["domain"],
            "difficulty": rec["difficulty"],
            "inDiagnosticPool": True,
            "ipa": value,
            "breakdown": make_breakdown(hw, el, cbx, written, elements, split=rec["split"].strip() or None)
            if rec["split"].strip() else None,
        })

    edits = load_edits()
    by_hw = {w["headword"]: w for w in words}
    unknown = [hw for hw in edits if hw not in by_hw]
    if unknown:
        raise ValueError(f"existing_edits.tsv: unknown words {unknown}")
    for hw, e in edits.items():
        if e["definition"]:
            by_hw[hw]["definition"] = e["definition"]
        if e["example"]:
            by_hw[hw]["example"] = e["example"]

    context = []
    for n, r in enumerate(inv["context"], start=1):
        w, d, note, e, sentence, correct, *alts = r
        context.append({
            "id": f"cx_{n:03d}", "wordId": id_of[w], "note": note,
            "sentence": sentence, "correct": correct, "distractors": alts,
        })

    return (
        {"schemaVersion": 1,
         "domains": [{"id": i, "name": n} for i, n in zip(DOMAIN_IDS, DOMAIN_NAMES)],
         "words": words},
        {"schemaVersion": 1, "packs": packs},
        {"schemaVersion": 1, "items": context},
    )


def write_all() -> list[Path]:
    src = extract_legacy.LEGACY.read_text(encoding="utf-8")
    out = []
    for name, data in zip(("vocab_words.json", "vocab_packs.json", "context_items.json"), build(src)):
        path = ASSETS / name
        path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")
        out.append(path)
    return out


def main() -> int:
    sys.stdout.reconfigure(encoding="utf-8")
    for p in write_all():
        print(f"wrote {p.relative_to(ROOT).as_posix()}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
