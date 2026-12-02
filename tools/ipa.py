"""Generate IPA from CMUdict (SPEC 5.7).

Usage:
    python tools/ipa.py <word or phrase> ...      # print IPA (and where it came from)
    python tools/ipa.py --compare                 # compare with the Web version's IPA table

Lookup order: (1) CMUdict, (2) the Web version's IPA table, (3) the hand-written table tools/ipa_manual.json.
Uses only the standard library.
"""
from __future__ import annotations

import json
import re
import sys
from functools import lru_cache
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CMUDICT = ROOT / "third_party" / "cmudict" / "cmudict.dict"
MANUAL = Path(__file__).resolve().parent / "ipa_manual.json"
LEGACY = ROOT / "legacy" / "index.html"

# SPEC 5.7 / 7.3: IPA for display (R is written r; AH and ER depend on stress).
# Azure returns R as ɹ; matching Azure's output uses pronunciation/.../Phonemes.kt, not this table.
CONSONANTS = {
    "B": "b", "CH": "tʃ", "D": "d", "DH": "ð", "F": "f", "G": "ɡ", "HH": "h", "JH": "dʒ", "K": "k",
    "L": "l", "M": "m", "N": "n", "NG": "ŋ", "P": "p", "R": "r", "S": "s", "SH": "ʃ", "T": "t",
    "TH": "θ", "V": "v", "W": "w", "Y": "j", "Z": "z", "ZH": "ʒ",
}
VOWELS = {
    "AA": "ɑ", "AE": "æ", "AO": "ɔ", "AW": "aʊ", "AY": "aɪ", "EH": "ɛ", "EY": "eɪ", "IH": "ɪ",
    "IY": "i", "OW": "oʊ", "OY": "ɔɪ", "UH": "ʊ", "UW": "u",
}

# English onsets that can start a syllable (used to place stress marks)
_ONSETS = {
    tuple(o.split()) for o in """
    P R|P L|B R|B L|T R|D R|K R|K L|G R|G L|F R|F L|TH R|SH R|V R
    S P|S T|S K|S M|S N|S L|S W|S F|S P R|S P L|S T R|S K R|S K W|S K L
    T W|D W|K W|G W|TH W|S K Y|S P Y
    P Y|B Y|K Y|G Y|M Y|F Y|V Y|HH Y|N Y|L Y
    """.replace("\n", "|").split("|") if o.strip()
}


def _legal_onset(cluster: tuple[str, ...]) -> bool:
    if not cluster:
        return True
    if len(cluster) == 1:
        return cluster[0] != "NG"
    return cluster in _ONSETS


def arpabet_to_ipa(phones: list[str]) -> str:
    vowel_idx = [i for i, p in enumerate(phones) if p[-1].isdigit()]
    # Start position of each syllable: give as many consonants as possible to the next syllable (legal onsets only)
    starts = []
    prev_end = 0
    for n, vi in enumerate(vowel_idx):
        if n == 0:
            starts.append(0)
        else:
            lo = prev_end
            s = vi
            while s - 1 >= lo and _legal_onset(tuple(phones[s - 1:vi])):
                s -= 1
            starts.append(s)
        prev_end = vi + 1
    stress_at = {}
    for st, vi in zip(starts, vowel_idx):
        d = phones[vi][-1]
        if d == "1":
            stress_at[st] = "ˈ"
        elif d == "2":
            stress_at[st] = "ˌ"
    out = []
    for i, p in enumerate(phones):
        if i in stress_at and len(vowel_idx) > 1:
            out.append(stress_at[i])
        base, digit = (p[:-1], p[-1]) if p[-1].isdigit() else (p, None)
        if base == "AH":
            out.append("ə" if digit == "0" else "ʌ")
        elif base == "ER":
            out.append("ɚ" if digit == "0" else "ɝ")
        elif base in VOWELS:
            out.append(VOWELS[base])
        else:
            out.append(CONSONANTS[base])
    return "".join(out)


@lru_cache(maxsize=1)
def cmudict() -> dict[str, list[str]]:
    d: dict[str, list[str]] = {}
    for line in CMUDICT.read_text(encoding="utf-8").splitlines():
        line = line.split("#", 1)[0].strip()
        if not line:
            continue
        word, *phones = line.split()
        if "(" in word:  # use only the first pronunciation
            continue
        d[word] = phones
    return d


@lru_cache(maxsize=1)
def legacy_ipa() -> dict[str, str]:
    src = LEGACY.read_text(encoding="utf-8")
    return json.loads(re.search(r"const IPA=(\{.*?\});", src, re.S).group(1))


@lru_cache(maxsize=1)
def manual_ipa() -> dict[str, str]:
    if not MANUAL.exists():
        return {}
    data = json.loads(MANUAL.read_text(encoding="utf-8"))
    return {k: v for k, v in data.items() if not k.startswith("_")}


def lookup(text: str) -> tuple[str | None, str]:
    """Return (IPA, source). source is cmudict / legacy / manual / missing.
    For a phrase, each word is looked up and joined with spaces. A hand-written entry for the whole phrase wins."""
    key = text.strip().lower()
    if key in manual_ipa():
        return manual_ipa()[key], "manual"
    words = re.findall(r"[a-z']+", key)
    parts, sources = [], set()
    for w in words:
        if w in manual_ipa():
            parts.append(manual_ipa()[w])
            sources.add("manual")
        elif w in cmudict():
            parts.append(arpabet_to_ipa(cmudict()[w]))
            sources.add("cmudict")
        elif w in legacy_ipa():
            parts.append(legacy_ipa()[w])
            sources.add("legacy")
        else:
            return None, "missing"
    if not parts:
        return None, "missing"
    order = ("manual", "legacy", "cmudict")
    return " ".join(parts), next(s for s in order if s in sources)


def _compare() -> None:
    leg = legacy_ipa()
    same = diff = 0
    samples = []
    for w, v in leg.items():
        if w not in cmudict():
            continue
        g = arpabet_to_ipa(cmudict()[w])
        if g == v:
            same += 1
        else:
            diff += 1
            if len(samples) < 25:
                samples.append(f"  {w}: generated {g} / Web {v}")
    print(f"Matches Web: {same}  differs: {diff}")
    print("\n".join(samples))


def main(argv: list[str]) -> int:
    sys.stdout.reconfigure(encoding="utf-8")
    if argv[1:] == ["--compare"]:
        _compare()
        return 0
    if len(argv) < 2:
        print(__doc__)
        return 2
    for w in argv[1:]:
        ipa, src = lookup(w)
        print(f"{w}\t{ipa}\t{src}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
