"""Check the practice passages and write passages.json (SPEC 5.4).

Usage:
    python tools/check_passage_coverage.py           # check, print the phoneme totals, write the asset
    python tools/check_passage_coverage.py --check   # check only (exit code 1 on problems)

Reads tools/passages_src.json (hand-written) and writes pronunciation/src/main/assets/passages.json.
Uses only the standard library.
"""
from __future__ import annotations

import json
import re
import sys
from collections import Counter
from pathlib import Path

import ipa

ROOT = Path(__file__).resolve().parent.parent
SRC = Path(__file__).resolve().parent / "passages_src.json"
OUT = ROOT / "pronunciation" / "src" / "main" / "assets" / "passages.json"

PHONEMES = [
    "AA", "AE", "AH", "AO", "AW", "AY", "EH", "ER", "EY", "IH", "IY", "OW", "OY", "UH", "UW",
    "B", "CH", "D", "DH", "F", "G", "HH", "JH", "K", "L", "M", "N", "NG", "P", "R", "S", "SH",
    "T", "TH", "V", "W", "Y", "Z", "ZH",
]
TOPICS = {"daily", "science"}
GENRES = {"narrative", "news", "dialogue", "explanation", "procedure"}
MIN_WORDS, MAX_WORDS = 65, 80
MIN_PER_PHONEME = 10

_WORD = re.compile(r"[A-Za-z']+")


def words(text: str) -> list[str]:
    """Words as letters and apostrophes; hyphens and other marks separate words"""
    return [w.strip("'").lower() for w in _WORD.findall(text) if w.strip("'")]


def phonemes_of(word: str, d: dict[str, list[str]]) -> list[str] | None:
    phones = d.get(word)
    if phones is None:
        return None
    return [p.rstrip("012") for p in phones]


def build(src: list[dict], d: dict[str, list[str]]) -> tuple[list[dict], Counter, list[str]]:
    """Return (passages for the asset, phoneme totals, problems)"""
    problems: list[str] = []
    out: list[dict] = []
    total: Counter = Counter()
    seen: set[str] = set()
    for p in src:
        pid = p.get("id", "?")
        if pid in seen:
            problems.append(f"{pid}: duplicate id")
        seen.add(pid)
        if not re.fullmatch(r"ps_\d{3}", pid):
            problems.append(f"{pid}: id must look like ps_001")
        if p.get("topic") not in TOPICS:
            problems.append(f"{pid}: topic must be one of {sorted(TOPICS)}")
        if p.get("genre") not in GENRES:
            problems.append(f"{pid}: genre must be one of {sorted(GENRES)}")
        ws = words(p["text"])
        if not MIN_WORDS <= len(ws) <= MAX_WORDS:
            problems.append(f"{pid}: {len(ws)} words (must be {MIN_WORDS}-{MAX_WORDS})")
        cov: Counter = Counter()
        for w in ws:
            ph = phonemes_of(w, d)
            if ph is None:
                problems.append(f"{pid}: not in CMUdict: {w}")
                continue
            cov.update(ph)
        total.update(cov)
        out.append({
            "id": pid,
            "title": p["title"],
            "topic": p["topic"],
            "genre": p["genre"],
            "text": p["text"],
            "wordCount": len(ws),
            "phonemeCoverage": {k: cov[k] for k in PHONEMES if cov[k]},
        })
    for k in PHONEMES:
        if total[k] < MIN_PER_PHONEME:
            problems.append(f"phoneme {k}: {total[k]} in all passages (need {MIN_PER_PHONEME})")
    return out, total, problems


def main(argv: list[str]) -> int:
    src = json.loads(SRC.read_text(encoding="utf-8"))
    out, total, problems = build(src, ipa.cmudict())
    topics = Counter(p["topic"] for p in out)
    print(f"{len(out)} passages ({dict(topics)})")
    print("  ".join(f"{k}:{total[k]}" for k in sorted(PHONEMES, key=lambda k: total[k])))
    for msg in problems:
        print("PROBLEM:", msg)
    if problems:
        return 1
    if "--check" not in argv:
        OUT.parent.mkdir(parents=True, exist_ok=True)
        OUT.write_text(json.dumps(out, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
        print("wrote", OUT.relative_to(ROOT).as_posix())
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
