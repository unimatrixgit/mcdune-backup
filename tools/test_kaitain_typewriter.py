import hashlib
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location('repair', Path(__file__).with_name('fix-kaitain-typewriter.py'))
repair = importlib.util.module_from_spec(spec)
spec.loader.exec_module(repair)


class CompatibilityGuard(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)/'kaitain'
        self.root.mkdir()
        p = self.root/'plugins'
        (p/'Typewriter/extensions').mkdir(parents=True)
        self.candidate = Path(self.tmp.name)/'incoming.jar'
        self.metadata = {'extension': {'name': 'Basic', 'engineVersion': '0.9.0-beta-177'},
                         'entries': [{'id': 'option', 'className': 'fixture.Option'}]}
        with zipfile.ZipFile(self.candidate, 'w') as z:
            z.writestr('extension.json', json.dumps(self.metadata))
            z.writestr('fixture/Option.class', b'\xca\xfe\xba\xbe')
        (p/'Typewriter-0.8.0.jar').write_bytes(b'retained engine')
        (p/'OtherPlugin.jar').write_bytes(b'other runtime')
        (self.root/repair.RELATIVE).write_bytes(b'old extension')
        self.page = {'entries': [{'id': 'home', 'blueprintId': 'option', 'triggers': []}]}
        for folder in ['pages', 'staging']:
            d = p/'Typewriter'/folder
            d.mkdir()
            (d/'dunerealms_navigator.json').write_text(json.dumps(self.page))
        (p/'Typewriter/config.yml').write_text('enabled: false\n')
        self.policy = {**repair.POLICY, 'engineSha256': repair.digest(p/'Typewriter-0.8.0.jar'),
                       'previousExtensionSha256': repair.digest(self.root/repair.RELATIVE),
                       'extensionSha256': repair.digest(self.candidate),
                       'extensionSha512': repair.digest(self.candidate, 'sha512')}
        self.addCleanup(patch.stopall)
        patch.object(repair, 'ROOT', self.root).start()
        patch.dict(repair.POLICY, self.policy).start()

    def test_exact_engine_and_existing_page_are_required(self):
        before = repair.plan(self.candidate, self.root)
        self.assertIn('plugins/OtherPlugin.jar', before)
        (self.root/'plugins/Typewriter-0.8.0.jar').write_bytes(b'wrong version')
        with self.assertRaisesRegex(ValueError, 'engine differs'):
            repair.plan(self.candidate, self.root)

    def test_unknown_entries_and_dangling_triggers_are_rejected(self):
        for entry in [{'id': 'x', 'blueprintId': 'absent'},
                      {'id': 'x', 'blueprintId': 'option', 'triggers': ['missing']}]:
            with self.assertRaises(ValueError):
                repair.validate_page({'entries': [entry]}, self.metadata)

    def test_vendor_byte_drift_is_rejected(self):
        self.candidate.write_bytes(b'not the official release')
        with self.assertRaisesRegex(ValueError, 'Unreviewed'):
            repair.extension(self.candidate)

    def test_other_server_is_refused(self):
        with self.assertRaisesRegex(ValueError, 'Only the reviewed Kaitain'):
            repair.plan(self.candidate, self.root.parent)

    def test_failed_start_restores_only_extension(self):
        before = repair.snapshot(self.root)
        starts = []
        def service(*args):
            if args[0] == 'is-active': return 'active'
            if args[0] == 'show': return 'inactive'
            if args[0] == 'start':
                starts.append(1)
                if len(starts) == 1: raise RuntimeError('start refused')
            return ''
        with self.assertRaisesRegex(RuntimeError, 'start refused'):
            repair.apply(self.candidate, Path(self.tmp.name)/'rollback', self.root, service=service)
        self.assertEqual(repair.snapshot(self.root), before)
        self.assertEqual(len(starts), 2)

    def test_stale_plan_does_not_restore_over_new_config(self):
        config = self.root/'plugins/Typewriter/config.yml'
        def service(*args):
            if args[0] == 'is-active': return 'active'
            if args[0] == 'stop': config.write_text('new independent setting\n')
            if args[0] == 'show': return 'inactive'
            return ''
        with self.assertRaisesRegex(ValueError, 'changed after planning'):
            repair.apply(self.candidate, Path(self.tmp.name)/'rollback', self.root, service=service)
        self.assertEqual(config.read_text(), 'new independent setting\n')
        self.assertEqual((self.root/repair.RELATIVE).read_bytes(), b'old extension')

    def test_only_identical_staging_shutdown_rewrite_is_allowed(self):
        before = repair.snapshot(self.root)
        staging = self.root/'plugins/Typewriter/staging/dunerealms_navigator.json'
        st = staging.stat()
        import os
        os.utime(staging, ns=(st.st_atime_ns, st.st_mtime_ns + 1000000000))
        self.assertTrue(repair.unchanged(before, repair.snapshot(self.root)))
        staging.write_text('{"changed":true}')
        self.assertFalse(repair.unchanged(before, repair.snapshot(self.root)))


if __name__ == '__main__':
    unittest.main()
