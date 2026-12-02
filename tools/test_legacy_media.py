"""Tests for legacy_media.py. Run with: python -m unittest discover -s tools"""
import unittest

import legacy_media as m


class LegacyMediaTest(unittest.TestCase):
    def test_svg_to_shapes(self):
        shapes = m.svg_to_shapes('<path class="plot" d="M1 2L3 4"/><circle class="spot" cx="5" cy="6" r="4"/>'
                                 '<text x="10" y="20" text-anchor="middle">-2</text><rect class="water" x="0" y="0" width="460" height="160"/>')
        self.assertEqual(shapes[0], {"t": "path", "cls": "plot", "d": "M1 2L3 4"})
        self.assertEqual(shapes[1], {"t": "circle", "cls": "spot", "cx": 5, "cy": 6, "r": 4})
        self.assertEqual(shapes[2], {"t": "text", "x": 10, "y": 20, "text": "-2", "anchor": "middle"})
        self.assertEqual(shapes[3]["w"], 460)

    def test_all_plots_convert(self):
        for word in m._plots():
            p = m.plot_for(word)
            self.assertTrue(p["shapes"], word)
            self.assertTrue(all(s["t"] in {"path", "circle", "rect", "ellipse", "text"} for s in p["shapes"]))

    def test_photo_rules(self):
        self.assertEqual(m.photo_for("atoll")["topic"], "South Keeling Islands")
        self.assertIn("url", m.photo_for("atoll"))
        ore = m.photo_for("ore")  # only in PHOTOS -> the topic is the word itself
        self.assertEqual(ore["topic"], "ore")
        self.assertIsNone(m.photo_for("kinship-not-a-word"))


if __name__ == "__main__":
    unittest.main()
