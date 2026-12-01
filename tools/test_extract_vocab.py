"""Tests for extract_vocab.py. Run with: python -m unittest discover -s tools"""
import unittest

import extract_vocab as v


class InventoryTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.inv = v.load(v.LEGACY.read_text(encoding="utf-8"))

    def test_counts(self):
        self.assertEqual(len(self.inv["domains"]), 25)
        self.assertEqual(len(self.inv["diagnostic"]), 300)
        self.assertEqual(len(self.inv["packs"]), 17)
        self.assertEqual(len(self.inv["context"]), 18)
        self.assertEqual(len(self.inv["words"]), 495)

    def test_headwords_unique(self):
        hw = [w["headword"] for w in self.inv["words"]]
        self.assertEqual(len(hw), len(set(hw)))

    def test_definition_override_applied(self):
        tepid = next(w for w in self.inv["words"] if w["headword"] == "tepid")
        self.assertNotEqual(tepid["definition"], tepid["originalDefinition"])


if __name__ == "__main__":
    unittest.main()
