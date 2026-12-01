"""Tests for ipa.py. Run with: python -m unittest discover -s tools"""
import unittest

import ipa


class IpaTest(unittest.TestCase):
    def test_stress_at_syllable_start(self):
        self.assertEqual(ipa.lookup("connect"), ("kəˈnɛkt", "cmudict"))
        self.assertEqual(ipa.lookup("importance")[0], "ˌɪmˈpɔrtəns")

    def test_unstressed_ah_and_er(self):
        self.assertEqual(ipa.arpabet_to_ipa("AH0 B AH1 V".split()), "əˈbʌv")
        self.assertEqual(ipa.arpabet_to_ipa("B ER1 D".split()), "bɝd")
        self.assertEqual(ipa.arpabet_to_ipa("B EH1 T ER0".split()), "ˈbɛtɚ")

    def test_phrase_joins_words(self):
        self.assertEqual(ipa.lookup("take issue with")[0], "teɪk ˈɪʃu wɪð")

    def test_falls_back_to_legacy_table(self):
        value, src = ipa.lookup("antediluvian")
        self.assertEqual(src, "legacy")
        self.assertTrue(value)

    def test_unknown_word(self):
        self.assertEqual(ipa.lookup("qzxv"), (None, "missing"))

    def test_matches_web_version_for_almost_all_words(self):
        leg = ipa.legacy_ipa()
        common = [w for w in leg if w in ipa.cmudict()]
        same = sum(ipa.arpabet_to_ipa(ipa.cmudict()[w]) == leg[w] for w in common)
        self.assertGreater(same / len(common), 0.99)


if __name__ == "__main__":
    unittest.main()
