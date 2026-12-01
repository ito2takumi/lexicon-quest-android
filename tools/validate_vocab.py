"""Check the Vocabulary Lab JSON (SPEC 5.3).

Usage:
    python tools/validate_vocab.py           # checks that must pass at every stage
    python tools/validate_vocab.py --final   # also checks the targets after the expansion (800 words, 12:12:8, examples for every word)
Exits with 1 if there are problems. Uses only the standard library.
"""
from __future__ import annotations

import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
POS = {"noun", "verb", "adj", "adv", "phrase"}
# Examples where the [...] does not contain the headword itself (checked and correct)
BRACKET_EXCEPTIONS = {
    "wd_a_finding_holds",  # "...the finding [held]": the Web version's context example; only the verb is the target
}
POOL_PER_DOMAIN = 32
POOL_DIFFICULTY = {1: 12, 2: 12, 3: 8}


def load():
    def j(name):
        return json.loads((ASSETS / name).read_text(encoding="utf-8"))
    return j("vocab_words.json")["words"], j("vocab_packs.json")["packs"], j("context_items.json")["items"]


def check(words, packs, context, final: bool) -> list[str]:
    import build_vocab  # DOMAIN_IDS
    errors = []
    ids = Counter(w["id"] for w in words)
    errors += [f"duplicate ID: {k}" for k, n in ids.items() if n > 1]
    hws = Counter(w["headword"].lower() for w in words)
    errors += [f"duplicate headword: {k}" for k, n in hws.items() if n > 1]
    domains = set(build_vocab.DOMAIN_IDS)
    for w in words:
        wid = w["id"]
        if not re.fullmatch(r"wd_[a-z0-9_]+", wid):
            errors.append(f"{wid}: invalid ID format")
        if not (w.get("definition") or "").strip():
            errors.append(f"{wid}: no definition")
        if w.get("pos") not in POS:
            errors.append(f"{wid}: invalid pos {w.get('pos')!r}")
        if w.get("difficulty") not in (1, 2, 3):
            errors.append(f"{wid}: invalid difficulty")
        if not (w.get("ipa") or "").strip():
            errors.append(f"{wid}: no IPA")
        if w.get("domain") is not None and w["domain"] not in domains:
            errors.append(f"{wid}: unknown domain {w['domain']!r}")
        if w.get("inDiagnosticPool") and w.get("domain") is None:
            errors.append(f"{wid}: a diagnostic pool word has no domain")
        ex = w.get("example")
        if ex and not re.search(r"\[.+?\]", ex):
            errors.append(f"{wid}: the example has no [...]")
        elif ex and wid not in BRACKET_EXCEPTIONS:
            inner = re.search(r"\[(.+?)\]", ex).group(1).lower()
            head = w["headword"].lower()
            if " " in head:
                # Phrases: OK if it contains any content word of 4+ letters (allows "took issue with" etc.)
                ok = any(t in inner for t in head.split() if len(t) >= 4)
            else:
                ok = inner[:3] == head[:3]
            if not ok:
                errors.append(f"{wid}: [{inner}] in the example does not match the headword {head!r}")
        if final and not ex:
            errors.append(f"{wid}: no example")
    known = set(ids)
    for p in packs:
        for x in p["wordIds"]:
            if x not in known:
                errors.append(f"{p['id']}: unknown word {x}")
    for c in context:
        if c["wordId"] not in known:
            errors.append(f"{c['id']}: unknown word {c['wordId']}")
        if len(c["distractors"]) != 3:
            errors.append(f"{c['id']}: there must be 3 distractors")
        if not re.search(r"\[.+?\]", c["sentence"]):
            errors.append(f"{c['id']}: the sentence has no [...]")
    if final:
        per = defaultdict(Counter)
        for w in words:
            if w.get("inDiagnosticPool"):
                per[w["domain"]][w["difficulty"]] += 1
        for d in build_vocab.DOMAIN_IDS:
            c = per[d]
            if sum(c.values()) != POOL_PER_DOMAIN:
                errors.append(f"pool {d}: {sum(c.values())} words (needs {POOL_PER_DOMAIN})")
            for k, n in POOL_DIFFICULTY.items():
                if c[k] != n:
                    errors.append(f"pool {d}: difficulty {k} has {c[k]} words (needs {n})")
    return errors


def main(argv: list[str]) -> int:
    sys.stdout.reconfigure(encoding="utf-8")
    final = "--final" in argv[1:]
    errors = check(*load(), final=final)
    for e in errors:
        print(e)
    print(f"{'NG' if errors else 'OK'}: {len(errors)} problems" + (" (--final)" if final else ""))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
