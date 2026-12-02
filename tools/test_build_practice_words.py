"""Tests for build_practice_words.py. Run with: python -m unittest discover -s tools"""
import unittest

import build_practice_words as bpw

DICT = {
    "ship": ["SH", "IH1", "P"], "sheep": ["SH", "IY1", "P"], "sip": ["S", "IH1", "P"],
    "right": ["R", "AY1", "T"], "light": ["L", "AY1", "T"], "cat": ["K", "AE1", "T"],
}


class PracticeWordsTest(unittest.TestCase):
    def test_extra_words_skip_comments(self):
        self.assertEqual(bpw.extra_words("# c\nShip sheep # x\n\nsip"), ["ship", "sheep", "sip"])

    def test_words_without_stress_and_filtered(self):
        asset, _ = bpw.build(["Ship", "ice cream", "x-ray", "nosuchword", "ship"], [], DICT)
        self.assertEqual(asset["words"], [{"w": "ship", "p": ["SH", "IH", "P"]}])

    def test_minimal_pairs_for_confusable_sounds_only(self):
        asset, problems = bpw.build(["ship", "sheep", "sip", "right", "light", "cat"], [], DICT)
        pairs = {(p["a"], p["b"], p["pa"], p["pb"]) for p in asset["pairs"]}
        self.assertIn(("ship", "sheep", "IH", "IY"), pairs)
        self.assertIn(("ship", "sip", "SH", "S"), pairs)
        self.assertIn(("right", "light", "R", "L"), pairs)
        self.assertEqual(len(pairs), 3)
        self.assertIn("no minimal pair for TH-S", problems)

    def test_missing_extra_word_is_a_problem(self):
        _, problems = bpw.build([], ["ship", "zzzz"], DICT)
        self.assertIn("extra word not in CMUdict: zzzz", problems)


if __name__ == "__main__":
    unittest.main()
