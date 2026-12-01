"""Tests for build_vocab.py / validate_vocab.py. Run with: python -m unittest discover -s tools"""
import json
import unittest

import build_vocab as b
import validate_vocab as v


class BuildVocabTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        src = b.extract_legacy.LEGACY.read_text(encoding="utf-8")
        cls.words, cls.packs, cls.context = b.build(src)
        cls.by_hw = {w["headword"]: w for w in cls.words["words"]}

    def test_generated_files_are_up_to_date(self):
        for name, data in (("vocab_words.json", self.words), ("vocab_packs.json", self.packs),
                           ("context_items.json", self.context)):
            on_disk = json.loads((b.ASSETS / name).read_text(encoding="utf-8"))
            self.assertEqual(data, on_disk, f"run: python tools/build_vocab.py ({name})")

    def test_counts(self):
        n_new = len(b.load_new_words())
        self.assertEqual(len(self.words["words"]), 495 + n_new)
        self.assertEqual(sum(w["inDiagnosticPool"] for w in self.words["words"]), 300 + n_new)
        self.assertEqual(len(self.packs["packs"]), 17)
        self.assertEqual(len(self.context["items"]), 18)

    def test_us_spelling_keeps_legacy_headword(self):
        w = self.by_hw["artifact"]
        self.assertEqual(w["id"], "wd_artifact")
        self.assertEqual(w["legacyHeadwords"], ["artefact"])
        self.assertIn("[artifact]", w["example"])

    def test_legacy_diagnostic_index_covers_0_to_299(self):
        idx = sorted(w["legacyDiagnosticIndex"] for w in self.words["words"] if "legacyDiagnosticIndex" in w)
        self.assertEqual(idx, list(range(300)))
        self.assertEqual(self.by_hw["kinship"]["legacyDiagnosticIndex"], 0)

    def test_phrase_id(self):
        self.assertEqual(self.by_hw["take issue with"]["id"], "wd_take_issue_with")

    def test_breakdown_precomputed(self):
        parts = self.by_hw["ductile"]["breakdown"]["parts"]
        self.assertEqual([p["text"] for p in parts], ["duct", "ile"])
        self.assertEqual(parts[1]["elementId"], "el_ile")
        self.assertEqual(self.by_hw["corrosion"]["breakdown"]["parts"][0]["elementId"], "el_com")

    def test_pack_groups(self):
        groups = {p["id"]: p["group"] for p in self.packs["packs"]}
        self.assertEqual(groups["pk_fixed_phrases"], "phrase")
        self.assertEqual(groups["pk_gaps"], "gap")
        self.assertEqual(groups["pk_context"], "context")

    def test_validator_passes(self):
        self.assertEqual(v.check(self.words["words"], self.packs["packs"], self.context["items"], final=False), [])


if __name__ == "__main__":
    unittest.main()
