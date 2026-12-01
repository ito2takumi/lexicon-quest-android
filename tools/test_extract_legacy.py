"""Tests for extract_legacy.py. Run with: python -m unittest discover -s tools"""
import unittest

import extract_legacy as x


class MergeElementsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.rows = x.element_rows(x.load_units(x.LEGACY.read_text(encoding="utf-8")))
        cls.merged = {m["id"]: m for m in x.merge_elements(cls.rows)}

    def test_counts(self):
        self.assertEqual(len(self.rows), 226)
        self.assertEqual(len(self.merged), 221)

    def test_every_legacy_key_maps_to_exactly_one_element(self):
        keys = [k for m in self.merged.values() for k in m["legacyKeys"]]
        self.assertEqual(len(keys), len(set(keys)))
        self.assertEqual(set(keys), {f"e:{r['unit']}:{r['form']}" for r in self.rows})

    def test_duplicates_merged(self):
        anti = self.merged["el_anti"]
        self.assertEqual(anti["forms"], ["anti-", "ant-"])
        self.assertEqual(anti["level"], 2)
        self.assertEqual(len(anti["examples"]), 4)
        self.assertEqual(self.merged["el_fore"]["meaning"], "ahead of time; before")
        self.assertEqual(self.merged["el_fore"]["origins"], ["oe"])

    def test_same_spelling_different_meaning_stays_separate(self):
        self.assertEqual(self.merged["el_in_not"]["meaning"], "not")
        self.assertEqual(self.merged["el_in_into"]["meaning"], "in; into")

    def test_every_element_has_valid_origins(self):
        allowed = {"latin", "greek", "oe", "other"}
        for m in self.merged.values():
            self.assertTrue(m["origins"], m["id"])
            self.assertTrue(set(m["origins"]) <= allowed, m["id"])
        self.assertEqual(self.merged["el_tri"]["origins"], ["latin", "greek"])
        self.assertEqual(self.merged["el_un"]["origins"], ["oe"])

    def test_hyphen_position_matters(self):
        self.assertEqual(self.merged["el_en"]["kind"], "s")
        self.assertIn("ant-", self.merged["el_anti"]["forms"])
        self.assertNotIn("-ant", self.merged["el_anti"]["forms"])


if __name__ == "__main__":
    unittest.main()
