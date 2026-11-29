import importlib.util
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
import zipfile

spec = importlib.util.spec_from_file_location('installer', Path(__file__).with_name('install-plugin-fleet.py'))
installer = importlib.util.module_from_spec(spec)
spec.loader.exec_module(installer)
SOURCE = 'a' * 40


def jar(path, name, version='1'):
    with zipfile.ZipFile(path, 'w') as archive:
        archive.writestr('plugin.yml', f'name: {name}\nversion: {version}\nmain: example.Main\n')


class Service:
    def __init__(self, active=True, fail_start=False):
        self.active, self.fail_start, self.calls = active, fail_start, []

    def __call__(self, *args):
        self.calls.append(args)
        status, text = 0, ''
        if args[0] == 'show':
            text = ('active\n' if self.active else 'inactive\n') if '--property=ActiveState' in args else 'loaded\n'
        elif args[0] == 'is-active':
            status = 0 if self.active else 3
        elif args[0] == 'stop':
            self.active = False
        elif args[0] == 'start':
            if self.fail_start:
                self.fail_start = False; status = 1
            else:
                self.active = True
        return subprocess.CompletedProcess(args, status, stdout=text, stderr='')


class FleetInstallerTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(); self.addCleanup(self.temp.cleanup)
        self.base = Path(self.temp.name); self.artifacts = self.base / 'artifacts'; self.artifacts.mkdir()
        self.root = self.base / 'game'; self.root.mkdir(); (self.root / 'server.properties').write_text('')
        self.plugins = self.root / 'plugins'; self.plugins.mkdir()
        jar(self.artifacts / 'DunerealmsGUI.jar', 'DunerealmsGUI', '2')
        jar(self.plugins / 'legacy-gui.jar', 'DunerealmsGUI', '1')
        jar(self.plugins / 'DuneNPC.jar', 'DuneNPC')
        jar(self.plugins / 'MCGUI.jar', 'MCGUI')
        self.inventory = {'servers': [{'id': 'test', 'root': str(self.root.resolve()), 'serviceUnit': 'test-game.service', 'artifacts': ['DunerealmsGUI.jar']}]}
        entry = dict(installer.identity(self.artifacts / 'DunerealmsGUI.jar'), filename='DunerealmsGUI.jar', sha256=installer.digest(self.artifacts / 'DunerealmsGUI.jar'))
        (self.artifacts / 'release-manifest.json').write_text(json.dumps({'sourceCommit': SOURCE, 'plugins': [entry]}))

    def deployment(self):
        return installer.plan(self.artifacts, self.inventory, SOURCE)

    def test_planning_is_read_only_and_requires_exact_source_and_hash(self):
        before = {p.name: p.read_bytes() for p in self.plugins.iterdir()}
        self.deployment()
        self.assertEqual(before, {p.name: p.read_bytes() for p in self.plugins.iterdir()})
        with self.assertRaises(ValueError):
            installer.plan(self.artifacts, self.inventory, 'b' * 40)
        with (self.artifacts / 'DunerealmsGUI.jar').open('ab') as stream:
            stream.write(b'tampered')
        with self.assertRaises(ValueError):
            self.deployment()

    def test_replaces_by_identity_and_preserves_backend_and_third_party(self):
        preserved = {n: (self.plugins / n).read_bytes() for n in ('DuneNPC.jar', 'MCGUI.jar')}
        service = Service()
        receipts = installer.apply(self.deployment(), self.base / 'backups', service)
        self.assertFalse((self.plugins / 'legacy-gui.jar').exists())
        self.assertEqual(installer.identity(self.plugins / 'DunerealmsGUI.jar')['version'], '2')
        for name, value in preserved.items():
            self.assertEqual((self.plugins / name).read_bytes(), value)
        self.assertTrue(service.active)
        self.assertEqual(json.loads(Path(receipts[0]).read_text())['status'], 'installed-service-active')
        self.assertTrue((Path(receipts[0]).parent / 'legacy-gui.jar').is_file())

    def test_failed_start_restores_original_bytes_and_filename(self):
        before = {p.name: p.read_bytes() for p in self.plugins.iterdir()}
        service = Service(fail_start=True)
        with self.assertRaises(RuntimeError):
            installer.apply(self.deployment(), self.base / 'backups', service)
        self.assertEqual(before, {p.name: p.read_bytes() for p in self.plugins.iterdir()})
        self.assertTrue(service.active)
        receipt = next((self.base / 'backups').rglob('receipt.json'))
        self.assertEqual(json.loads(receipt.read_text())['status'], 'rolled-back')

    def test_stopped_server_stays_stopped(self):
        service = Service(active=False)
        installer.apply(self.deployment(), self.base / 'backups', service)
        self.assertFalse(service.active)
        self.assertFalse(any(c[0] in ('stop', 'start') for c in service.calls))

    def test_no_invented_module_mapping_or_filename_collision(self):
        self.inventory['servers'][0]['artifacts'] = []
        with self.assertRaises(ValueError):
            self.deployment()
        self.inventory['servers'][0]['artifacts'] = ['DunerealmsGUI.jar']
        jar(self.plugins / 'DunerealmsGUI.jar', 'SomeOtherPlugin')
        with self.assertRaises(ValueError):
            self.deployment()

    def test_transitional_service_is_rejected_before_any_stop_or_write(self):
        service = Service()
        def transitional(*args):
            if '--property=ActiveState' in args:
                return subprocess.CompletedProcess(args, 0, stdout='activating\n', stderr='')
            return service(*args)
        before = {p.name: p.read_bytes() for p in self.plugins.iterdir()}
        with self.assertRaises(RuntimeError):
            installer.apply(self.deployment(), self.base / 'backups', transitional)
        self.assertEqual(before, {p.name: p.read_bytes() for p in self.plugins.iterdir()})
        self.assertFalse(any(c[0] == 'stop' for c in service.calls))

    def test_installation_rejects_files_changed_since_plan(self):
        deployment = self.deployment()
        (self.plugins / 'legacy-gui.jar').write_bytes(b'changed')
        service = Service()
        with self.assertRaises(ValueError):
            installer.apply(deployment, self.base / 'backups', service)
        self.assertFalse(any(c[0] == 'stop' for c in service.calls))


if __name__ == '__main__':
    unittest.main()
