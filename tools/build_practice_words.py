"""Build the word list for phoneme practice (SPEC 7.5.1).

Usage:
    python tools/build_practice_words.py           # build and write the asset
    python tools/build_practice_words.py --check   # build and report only

Sources: Vocabulary Lab headwords, Word Components example words, practice passages, and
tools/practice_extra_words.txt. Writes pronunciation/src/main/assets/practice_words.json:
    { "words": [{"w": "think", "p": ["TH", "IH", "NG", "K"]}, ...],
      "pairs": [{"a": "ship", "b": "sheep", "pa": "IH", "pb": "IY"}, ...] }
Uses only the standard library.
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

import check_passage_coverage as passages
import ipa

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
EXTRA = Path(__file__).resolve().parent / "practice_extra_words.txt"
OUT = ROOT / "pronunciation" / "src" / "main" / "assets" / "practice_words.json"

# Confusable pairs for Japanese speakers (SPEC 7.5.1)
CONFUSABLE = [
    ("IH", "IY"), ("R", "L"), ("TH", "S"), ("DH", "Z"), ("V", "B"), ("F", "HH"),
    ("AE", "AH"), ("AE", "EH"), ("UH", "UW"), ("ER", "AA"), ("SH", "S"), ("OW", "AO"),
]

_ONLY_LETTERS = re.compile(r"[a-z]+")


def extra_words(text: str) -> list[str]:
    out = []
    for line in text.splitlines():
        line = line.split("#", 1)[0]
        out += [w.lower() for w in line.split()]
    return out


def source_words() -> tuple[list[str], list[str]]:
    """(words from the app data, hand-written extra words)"""
    vocab = json.loads((ASSETS / "vocab_words.json").read_text(encoding="utf-8"))
    comps = json.loads((ASSETS / "components.json").read_text(encoding="utf-8"))
    src = json.loads(passages.SRC.read_text(encoding="utf-8"))
    words = [w["headword"] for w in vocab["words"]]
    words += [ex["word"] for el in comps["elements"] for ex in el.get("examples", [])]
    for p in src:
        words += passages.words(p["text"])
    return [w.lower() for w in words], extra_words(EXTRA.read_text(encoding="utf-8"))


def build(app_words: list[str], extras: list[str], d: dict[str, list[str]]) -> tuple[dict, list[str]]:
    """Return (asset, problems). App words that are phrases, not plain letters or not in CMUdict are skipped;
    an extra word not in CMUdict is a problem (the list is hand-written and must stay clean)."""
    problems = [f"extra word not in CMUdict: {w}" for w in extras if w not in d]
    entries: dict[str, list[str]] = {}
    for w in app_words + extras:
        if w in entries or not _ONLY_LETTERS.fullmatch(w) or w not in d:
            continue
        entries[w] = [p.rstrip("012") for p in d[w]]
    words = [{"w": w, "p": entries[w]} for w in sorted(entries)]

    # Minimal pairs: same phonemes except one position, where one has pa and the other pb
    by_shape: dict[tuple, list[tuple[str, int]]] = {}
    for w, ph in entries.items():
        for i, x in enumerate(ph):
            key = (tuple(ph[:i]), tuple(ph[i + 1:]))
            by_shape.setdefault(key, []).append((w, i))
    pairs = []
    seen = set()
    for shape, members in by_shape.items():
        for wa, ia in members:
            for wb, ib in members:
                if wa >= wb:
                    continue
                xa, xb = entries[wa][ia], entries[wb][ib]
                for pa, pb in CONFUSABLE:
                    if (xa, xb) in ((pa, pb), (pb, pa)):
                        a, b = (wa, wb) if xa == pa else (wb, wa)
                        if (a, b) not in seen:
                            seen.add((a, b))
                            pairs.append({"a": a, "b": b, "pa": pa, "pb": pb})
    pairs.sort(key=lambda p: (p["pa"], p["pb"], p["a"], p["b"]))
    for pa, pb in CONFUSABLE:
        if not any(p["pa"] == pa and p["pb"] == pb for p in pairs):
            problems.append(f"no minimal pair for {pa}-{pb}")
    return {"words": words, "pairs": pairs}, problems


def main(argv: list[str]) -> int:
    app_words, extras = source_words()
    asset, problems = build(app_words, extras, ipa.cmudict())
    counts = {f"{pa}-{pb}": sum(1 for p in asset["pairs"] if p["pa"] == pa and p["pb"] == pb) for pa, pb in CONFUSABLE}
    print(f"{len(asset['words'])} words, {len(asset['pairs'])} minimal pairs")
    print("  ".join(f"{k}:{v}" for k, v in counts.items()))
    for msg in problems:
        print("PROBLEM:", msg)
    if problems:
        return 1
    if "--check" not in argv:
        OUT.parent.mkdir(parents=True, exist_ok=True)
        OUT.write_text(json.dumps(asset, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
        print("wrote", OUT.relative_to(ROOT).as_posix())
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
