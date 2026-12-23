import importlib.util
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile
sys.path.insert(0, str(Path(__file__).resolve().parent))
import plugin_menu_pack as contract
from test_plugin_fleet_install import Service, jar, installer


def module(name, filename):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).with_name(filename))
    result = importlib.util.module_from_spec(spec); spec.loader.exec_module(result); return result

builder = module('menu_builder', 'build-menu-resourcepack.py')
publisher = module('menu_publisher', 'publish-plugin-menu.py')
SOURCE = 'a' * 40


class MenuPackTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(); self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name); self.artifacts = self.root / 'artifacts'; self.artifacts.mkdir()
        self.pack = self.artifacts / ('DuneRealms-Menu-' + SOURCE + '.zip')
        self.metadata = builder.build(self.pack, SOURCE)

    def test_exact_transport_plus_only75_namespaced_assets_preserves_world_layers(self):
        base = builder.shared.entries(builder.INPUT); actual = builder.shared.entries(self.pack)
        overlay = {p.relative_to(builder.shared.SHARED).as_posix(): p.read_bytes() for p in builder.shared.SHARED.rglob('*') if p.is_file()}
        self.assertEqual(len(base), 116); self.assertEqual(len(overlay), 75)
        self.assertEqual({key: actual[key] for key in base}, base)
        self.assertEqual(set(actual) - set(base), set(overlay))
        self.assertTrue(all(name.startswith('assets/dunerealms/') for name in overlay))
        self.assertFalse(any('/textures/block/' in name or '/textures/entity/' in name for name in actual))
        self.assertEqual(self.metadata['cardMappings'], 389)
        first = self.pack.read_bytes(); builder.build(self.pack, SOURCE)
        self.assertEqual(first, self.pack.read_bytes())

    def test_published_url_and_actual_bytes_are_verified(self):
        class Response:
            def __enter__(self): return self
            def __exit__(self, *args): pass
            def geturl(self): return contract.menu_url(SOURCE)
            def read(self, limit): return self.payload[:limit]
        response = Response(); response.payload = self.pack.read_bytes()
        with patch.object(contract.urllib.request, 'urlopen', return_value=response):
            contract.verify_public_menu(contract.menu_url(SOURCE), self.metadata)
            response.payload = b'wrong'
            with self.assertRaises(ValueError): contract.verify_public_menu(contract.menu_url(SOURCE), self.metadata)
        with self.assertRaises(ValueError): contract.verify_public_menu('https://example.com/pack.zip', self.metadata)

    def test_publisher_is_idempotent_and_preserves_every_existing_route(self):
        store = self.root / 'downloads'; store.mkdir(); snippet = self.root / 'routes.conf'
        before = b'# existing worldpack routes\nlocation = /downloads/world.zip { return 404; }\n'; snippet.write_bytes(before)
        calls = []
        def run(*args): calls.append(args); return subprocess.CompletedProcess(args, 0)
        result = publisher.publish(self.artifacts, SOURCE, store, snippet)
        self.assertFalse(result['applied']); self.assertEqual(snippet.read_bytes(), before)
        publisher.publish(self.artifacts, SOURCE, store, snippet, True, run)
        self.assertTrue(snippet.read_bytes().startswith(before)); self.assertEqual((store / self.pack.name).read_bytes(), self.pack.read_bytes())
        after = snippet.read_bytes(); count = len(calls)
        self.assertTrue(publisher.publish(self.artifacts, SOURCE, store, snippet, True, run)['unchanged'])
        self.assertEqual(after, snippet.read_bytes()); self.assertEqual(count, len(calls))
        (store / self.pack.name).write_bytes(b'conflict')
        with self.assertRaises(ValueError): publisher.publish(self.artifacts, SOURCE, store, snippet, True, run)

    def test_nginx_failure_restores_config_and_removes_only_new_pack(self):
        store = self.root / 'downloads'; store.mkdir(); (store / 'world.zip').write_bytes(b'world')
        snippet = self.root / 'routes.conf'; before = b'# world routes\n'; snippet.write_bytes(before)
        def fail(*args): return subprocess.CompletedProcess(args, 1)
        with self.assertRaises(RuntimeError): publisher.publish(self.artifacts, SOURCE, store, snippet, True, fail)
        self.assertEqual(snippet.read_bytes(), before); self.assertFalse((store / self.pack.name).exists())
        self.assertEqual((store / 'world.zip').read_bytes(), b'world')

    def configuration_plan(self, existing=False, unified=False):
        if unified:
            self.metadata=dict(self.metadata,filename='DuneRealms-Resources-'+SOURCE+'.zip',unified=True,delivery='server',packId='c24c7cf5-a292-539d-971f-a96d8b838162')
            selected=self.artifacts/self.metadata['filename'];selected.write_bytes(self.pack.read_bytes())
            selected.with_suffix('.manifest.json').write_text(json.dumps(self.metadata))
        root = self.root / 'server'; root.mkdir(); plugins = root / 'plugins'; plugins.mkdir()
        (root / 'server.properties').write_bytes(b'resource-pack=existing-world.zip\nresource-pack-sha1=unchanged\n')
        for name in ('JarvisTranslator', 'DunerealmsGUI', 'MCGUI','DuneCore','DuneEss'):
            jar(plugins / (name + '.jar'), name)
        jar(self.artifacts / 'DuneMenus.jar', 'DuneMenus', '2.0.1')
        entry = dict(installer.identity(self.artifacts / 'DuneMenus.jar'), filename='DuneMenus.jar', sha256=installer.digest(self.artifacts / 'DuneMenus.jar'))
        entries=[entry]
        if unified:
            jar(self.artifacts/'DunerealmsGUI.jar','DunerealmsGUI','1.1.33')
            entries.append(dict(installer.identity(self.artifacts/'DunerealmsGUI.jar'),filename='DunerealmsGUI.jar',sha256=installer.digest(self.artifacts/'DunerealmsGUI.jar')))
        (self.artifacts / 'release-manifest.json').write_text(json.dumps({'sourceCommit': SOURCE, 'plugins': entries}))
        if existing:
            for relative in contract.config_payloads(self.metadata):
                target = plugins / relative; target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(b'# Managed by DuneRealms plugin CI; previous release\nold: retained\n')
        fixture={'parents':{},'reflectionRequirements':[],'variants':[{'kind':kind,'sha256':installer.digest(plugins/(name+'.jar'))} for kind,name in [('jarvis','JarvisTranslator'),('core','DuneCore'),('ess','DuneEss')]]}
        (self.artifacts/'preserved-backend-abi.json').write_text(json.dumps(fixture))
        inventory = {'mode':'gui-preserve-backends','menuPack': {'url': contract.menu_url(SOURCE,unified)}, 'servers': [{'id': 'test', 'root': str(root.resolve()), 'serviceUnit': 'test.service', 'artifacts': [row['filename'] for row in entries]}]}
        with patch.object(installer, 'verify_public_menu'):
            deployment = installer.plan(self.artifacts, inventory, SOURCE)
        return root, plugins, deployment

    def test_installer_writes_verified_external_pins_and_never_changes_worldpack(self):
        root, plugins, deployment = self.configuration_plan(); before = (root / 'server.properties').read_bytes()
        installer.apply(deployment, self.root / 'backup', Service())
        for config in deployment['servers'][0]['configurations']:
            self.assertEqual(installer.digest(plugins / config['path']), config['sha256'])
        engine = (plugins / 'MCGUI/config.yml').read_text()
        self.assertIn('telemetry: false', engine); self.assertIn('mode: external', engine); self.assertIn('public-url: ""', engine)
        self.assertEqual((root / 'server.properties').read_bytes(), before)

    def test_failed_restart_rolls_back_config_bytes_together_with_jars(self):
        root, plugins, deployment = self.configuration_plan(); before = (root / 'server.properties').read_bytes()
        with self.assertRaises(RuntimeError): installer.apply(deployment, self.root / 'backup', Service(fail_start=True))
        self.assertFalse((plugins / 'DuneMenus.jar').exists())
        self.assertFalse((plugins / 'MCGUI/config.yml').exists()); self.assertFalse((plugins / 'DunerealmsGUI/menu-pack.yml').exists())
        self.assertEqual((root / 'server.properties').read_bytes(), before)

    def test_existing_owned_config_is_backed_up_and_restored_exactly(self):
        _, plugins, deployment = self.configuration_plan(existing=True)
        before = {config['path']: (plugins / config['path']).read_bytes() for config in deployment['servers'][0]['configurations']}
        with self.assertRaises(RuntimeError): installer.apply(deployment, self.root / 'backup', Service(fail_start=True))
        for relative, payload in before.items():
            self.assertEqual((plugins / relative).read_bytes(), payload)
            self.assertEqual(next((self.root / 'backup').glob('*/test/configurations/' + relative)).read_bytes(), payload)

    def test_retained_economy_bytes_cannot_change_between_plan_and_install(self):
        _, plugins, deployment = self.configuration_plan()
        (plugins/'DuneEss.jar').write_bytes(b'changed backend')
        service=Service()
        with self.assertRaisesRegex(ValueError,'Retained backend changed'):installer.apply(deployment,self.root/'backup',service)
        self.assertFalse(any(call[0]=='stop' for call in service.calls))

    def test_unified_properties_and_owned_config_restore_together_after_readiness_failure(self):
        root,plugins,deployment=self.configuration_plan(existing=True,unified=True)
        before=(root/'server.properties').read_bytes()
        service=Service();receipt=Path(installer.apply(deployment,self.root/'backup',service)[0])
        self.assertIn('DuneRealms-Resources-',(root/'server.properties').read_text())
        self.assertIn('delivery: server',(plugins/'DunerealmsGUI/menu-pack.yml').read_text())
        from plugin_fleet_rollback import rollback_receipt
        rollback_receipt(receipt,SOURCE,True,service)
        self.assertEqual((root/'server.properties').read_bytes(),before)
        self.assertIn('old: retained',(plugins/'MCGUI/config.yml').read_text())

    def test_unified_failed_start_restores_original_properties(self):
        root,_,deployment=self.configuration_plan(unified=True);before=(root/'server.properties').read_bytes()
        with self.assertRaises(RuntimeError):installer.apply(deployment,self.root/'backup',Service(fail_start=True))
        self.assertEqual((root/'server.properties').read_bytes(),before)

    def test_reload_failure_restores_route_after_successful_nginx_validation(self):
        store = self.root / 'downloads'; store.mkdir(); snippet = self.root / 'routes.conf'
        before = b'# existing routes\n'; snippet.write_bytes(before); calls = []
        def run(*args):
            calls.append(args)
            return subprocess.CompletedProcess(args, 1 if len(calls) == 2 else 0)
        with self.assertRaises(RuntimeError): publisher.publish(self.artifacts, SOURCE, store, snippet, True, run)
        self.assertEqual(calls[0], ('nginx', '-t')); self.assertEqual(calls[1], ('systemctl', 'reload', 'nginx'))
        self.assertEqual(snippet.read_bytes(), before); self.assertFalse((store / self.pack.name).exists())


if __name__ == '__main__': unittest.main()
