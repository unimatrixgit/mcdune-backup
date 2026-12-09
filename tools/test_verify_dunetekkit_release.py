import copy
import hashlib
from pathlib import Path
import tempfile
import unittest

from verify_dunetekkit_release import verify

SOURCE = "a" * 40
RUN = "1234"


class ReleaseProvenanceTest(unittest.TestCase):
    def test_exact_artifacts_and_captured_preimages_required(self):
        with tempfile.TemporaryDirectory() as working:
            root = Path(working)
            artifacts = root / "artifacts"
            live = root / "preimages"
            artifacts.mkdir()
            live.mkdir()
            (artifacts / "SOURCE_COMMIT").write_text(SOURCE)
            (artifacts / "CI_RUN_ID").write_text(RUN)
            new = b"reviewed artifact"
            before = b"snapshot of live plugin"
            (artifacts / "replacement.jar").write_bytes(new)
            old = live / "current.jar"
            old.write_bytes(before)
            manifest = {
                "sourceCommit": SOURCE,
                "ciRun": RUN,
                "unresolvedConflicts": [],
                "files": [{
                    "target": "current.jar",
                    "artifact": "replacement.jar",
                    "beforeSha256": hashlib.sha256(before).hexdigest(),
                    "sha256": hashlib.sha256(new).hexdigest(),
                }],
            }
            self.assertEqual(1, verify(manifest, artifacts, live, SOURCE, RUN))
            with self.assertRaisesRegex(ValueError, "reviewed CI run"):
                verify(manifest, artifacts, live, SOURCE, "9999")
            (artifacts / "CI_RUN_ID").write_text("9999")
            with self.assertRaisesRegex(ValueError, "Artifact run ID"):
                verify(manifest, artifacts, live, SOURCE, RUN)
            (artifacts / "CI_RUN_ID").write_text(RUN)
            unresolved = copy.deepcopy(manifest)
            unresolved["unresolvedConflicts"] = ["DuneCore.onEnable"]
            with self.assertRaisesRegex(ValueError, "conflicts remain"):
                verify(unresolved, artifacts, live, SOURCE, RUN)
            old.write_bytes(b"new live hotfix")
            with self.assertRaisesRegex(ValueError, "Checksum mismatch"):
                verify(manifest, artifacts, live, SOURCE, RUN)


if __name__ == "__main__":
    unittest.main()
