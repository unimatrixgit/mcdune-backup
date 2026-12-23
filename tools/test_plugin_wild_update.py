import io
import unittest
from zipfile import ZipFile

from plugin_wild_update import assemble, digest, read_archive, write_archive


class WildUpdateOverlayTests(unittest.TestCase):
    def setUp(self):
        self.base = write_archive({
            "plugin.yml": b"name: JarvisTranslator\r\nsoftdepend: [WorldGuard]\r\n",
            "com/dunerealms/jarvis/JarvisTranslator.class": b"lobby native main",
            "com/dunerealms/jarvis/ArrakisBrewing.class": b"retained variant",
        })
        self.overlay = write_archive({
            "com/dunerealms/jarvis/JarvisTranslator.class": b"planet main",
            "com/dunerealms/jarvis/QuestObservations.class": b"new observations",
            "config.yml": b"fauna-quest-observations-enabled: true\n",
        })

    def apply(self, *, planet=False):
        result = assemble("JarvisConnector", self.base, self.overlay,
                          digest(self.base), digest(self.overlay), planet)
        return read_archive(result)

    def test_lobby_retains_main_and_brewing(self):
        result = self.apply()
        self.assertEqual(result["com/dunerealms/jarvis/JarvisTranslator.class"], b"lobby native main")
        self.assertEqual(result["com/dunerealms/jarvis/ArrakisBrewing.class"], b"retained variant")
        self.assertEqual(result["com/dunerealms/jarvis/QuestObservations.class"], b"new observations")
        self.assertEqual(result["plugin.yml"],
                         b"name: JarvisTranslator\r\nsoftdepend: [Citizens, WorldGuard]\r\n")

    def test_planet_main_is_included(self):
        self.assertEqual(self.apply(planet=True)["com/dunerealms/jarvis/JarvisTranslator.class"], b"planet main")

    def test_unrelated_overlay_entry_or_wrong_baseline_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "digest"):
            assemble("JarvisConnector", self.base, self.overlay, "wrong", digest(self.overlay), False)
        unrelated = write_archive({"com/dunerealms/jarvis/ArrakisBrewing.class": b"wrong"})
        with self.assertRaisesRegex(ValueError, "Unexpected entry"):
            assemble("JarvisConnector", self.base, unrelated, digest(self.base), digest(unrelated), False)

    def test_duplicate_entries_are_rejected(self):
        payload = io.BytesIO()
        with ZipFile(payload, "w") as archive:
            archive.writestr("class", b"a")
            with self.assertWarns(UserWarning):
                archive.writestr("class", b"b")
        with self.assertRaisesRegex(ValueError, "duplicate"):
            read_archive(payload.getvalue())


if __name__ == "__main__":
    unittest.main()
