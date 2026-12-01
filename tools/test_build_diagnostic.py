"""Tests for build_diagnostic.py. Run with: python -m unittest discover -s tools"""
import json
import unittest

import build_diagnostic as d


class BuildDiagnosticTest(unittest.TestCase):
    def test_render_embeds_pool_and_domains(self):
        data = d.pool_data()
        self.assertEqual(len(data["domains"]), 25)
        self.assertTrue(all(w["dom"] for w in data["pool"]))
        html = d.render(data)
        self.assertNotIn("/*__DATA__*/null", html)
        self.assertIn('"wd_kinship"', html)
        self.assertIn("LQD2.", html)

    def test_script_cannot_be_closed_by_data(self):
        html = d.render({"domains": [], "pool": [{"id": "wd_x", "w": "x", "d": "</script><b>", "dom": "a",
                                                    "lv": 1, "pos": "noun", "ipa": ""}]})
        self.assertEqual(html.count("</script>"), 1)


if __name__ == "__main__":
    unittest.main()
