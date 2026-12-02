"""Tests for check_passage_coverage.py. Run with: python -m unittest discover -s tools"""
import unittest

import check_passage_coverage as cpc

DICT = {"the": ["DH", "AH0"], "cat": ["K", "AE1", "T"], "can't": ["K", "AE1", "N", "T"], "well": ["W", "EH1", "L"]}


def passage(pid="ps_001", text=None, **kw):
    p = {"id": pid, "title": "T", "topic": "daily", "genre": "narrative", "text": text or "the cat " * 35}
    p.update(kw)
    return p


class PassageTest(unittest.TestCase):
    def test_words_split_on_hyphens_and_keep_apostrophes(self):
        self.assertEqual(cpc.words("Well-known cat, can't 'the'."), ["well", "known", "cat", "can't", "the"])

    def test_counts_phonemes_without_stress(self):
        out, total, _ = cpc.build([passage()], DICT)
        self.assertEqual(out[0]["wordCount"], 70)
        self.assertEqual(out[0]["phonemeCoverage"], {"AE": 35, "AH": 35, "DH": 35, "K": 35, "T": 35})
        self.assertEqual(total["AE"], 35)

    def test_reports_problems(self):
        _, _, problems = cpc.build(
            [passage(), passage(text="the dog " * 20, topic="sports")], DICT)
        text = "\n".join(problems)
        self.assertIn("ps_001: duplicate id", text)
        self.assertIn("40 words", text)
        self.assertIn("not in CMUdict: dog", text)
        self.assertIn("topic must be", text)
        self.assertIn("phoneme ZH: 0", text)


if __name__ == "__main__":
    unittest.main()
