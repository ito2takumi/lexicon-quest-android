"""Photo and concept-figure data carried over from the Web version (SPEC 5.8). Used by build_vocab.py and extract_legacy.py.

- Photos: MEDIA_ROWS (word -> Wikipedia article title) and PHOTOS (word -> [fixed image URL, source page]) from legacy/index.html
- Concept figures: tools/vocab_src/legacy_plots.json (expanded once from the Web version's plotted). SVG is turned into a shape list here
Uses only the standard library.
"""
from __future__ import annotations

import json
import re
from functools import lru_cache
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LEGACY = ROOT / "legacy" / "index.html"
PLOTS = Path(__file__).resolve().parent / "vocab_src" / "legacy_plots.json"

_TAG = re.compile(r"<(path|circle|rect|ellipse|text)\b([^>]*?)(?:/>|>(.*?)</text>)", re.S)
_ATTR = re.compile(r'([a-z-]+)="([^"]*)"')
_NUM = ("x", "y", "cx", "cy", "r", "rx", "ry", "width", "height")


@lru_cache(maxsize=1)
def _photos() -> tuple[dict[str, str], dict[str, list[str]]]:
    src = LEGACY.read_text(encoding="utf-8")
    media = dict(json.loads(re.search(r"const MEDIA_ROWS *= *(\[.*?\]);\n", src, re.S).group(1)))
    fixed = json.loads(re.search(r"const PHOTOS = (\{.*?\});\n", src, re.S).group(1))
    return media, fixed


def photo_for(legacy_word: str) -> dict | None:
    """Same rule as the Web version's figureHtml: topic = MEDIA_ROWS, or the word itself if it has a PHOTOS entry"""
    media, fixed = _photos()
    topic = media.get(legacy_word) or (legacy_word if legacy_word in fixed else None)
    if not topic:
        return None
    out = {"topic": topic}
    if legacy_word in fixed:
        out["url"], out["link"] = fixed[legacy_word][0], fixed[legacy_word][1]
    return out


def svg_to_shapes(svg: str) -> list[dict]:
    """Concept figure SVG -> list of shapes. Only the elements and attributes the Web version uses"""
    shapes = []
    for tag, attrs, text in _TAG.findall(svg):
        a = dict(_ATTR.findall(attrs))
        shape = {"t": tag}
        if "class" in a:
            shape["cls"] = a["class"]
        if tag == "path":
            shape["d"] = a["d"]
        for k in _NUM:
            if k in a:
                v = float(a[k])
                shape["w" if k == "width" else "h" if k == "height" else k] = int(v) if v.is_integer() else v
        if tag == "text":
            shape["text"] = text
            if a.get("text-anchor") == "middle":
                shape["anchor"] = "middle"
        shapes.append(shape)
    return shapes


@lru_cache(maxsize=1)
def _plots() -> dict[str, dict]:
    data = json.loads(PLOTS.read_text(encoding="utf-8"))
    return {k: v for k, v in data.items() if not k.startswith("_")}


def plot_for(legacy_word: str) -> dict | None:
    p = _plots().get(legacy_word)
    if not p:
        return None
    return {"caption": p["caption"], "shapes": svg_to_shapes(p["svg"])}
