import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
import zipfile

spec = importlib.util.spec_from_file_location('reset', Path(__file__).with_name('reset-arrakis-terrain.py'))
reset = importlib.util.module_from_spec(spec)
spec.loader.exec_module(reset)


class FakeService:
    def __init__(self): self.running = True; self.fail_start = False
    def active(self): return self.running
    def stop(self): self.running = False
    def start(self):
        if self.fail_start:
            self.fail_start = False
            raise RuntimeError('simulated startup failure')
        self.running = True


class ResetTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name).resolve() / 'arrakis-server'
        self.root.mkdir()
        self.original_root = reset.APPROVED_ROOT
        reset.APPROVED_ROOT = self.root
        self.addCleanup(setattr, reset, 'APPROVED_ROOT', self.original_root)
        self.world = self.root / 'arrakis'
        self.dimension = self.world / 'dimensions/minecraft/overworld'
        for name in reset.CHUNKS:
            path = self.dimension / name
            path.mkdir(parents=True)
            (path / 'test.dat').write_bytes(('original ' + name).encode())
        for name in ['players/data', 'players/stats', 'players/advancements', 'data/minecraft', 'datapacks', 'dimensions/minecraft/overworld/data']:
            path = self.world / name
            path.mkdir(parents=True, exist_ok=True)
            (path / 'preserved.dat').write_bytes(('earned ' + name).encode())
        (self.world / 'level.dat').write_bytes(b'opaque original seed and world identity')
        (self.dimension / 'paper-world.yml').write_text('preserved world settings')
        (self.root / 'server.properties').write_text('# old timestamp\nlevel-name=arrakis\nserver-port=25565\n')
        (self.root / 'bukkit.yml').write_text('worlds:\n  arrakis:\n    generator: DuneTerrain:arrakis\n')
        plugins = self.root / 'plugins'
        (plugins / 'DuneTerrain').mkdir(parents=True)
        (plugins / 'DuneTerrain/config.yml').write_text('server:\n  planet: arrakis\n')
        self.target = plugins / 'legacy-terrain.jar'
        self.jar(self.target, 'DuneTerrain', 'old')
        self.jar(plugins / 'retained.jar', 'JarvisTranslator', 'working')
        self.artifacts = self.root.parent / 'artifacts'
        self.artifacts.mkdir()
        self.incoming = self.artifacts / 'DuneRealms-Terrain.jar'
        self.jar(self.incoming, 'DuneTerrain', 'new')
        self.source = 'a' * 40
        (self.artifacts / 'SOURCE_COMMIT').write_text(self.source)
        (self.artifacts / 'release-manifest.json').write_text(json.dumps({'sourceCommit': self.source, 'plugins': [{**reset.identity(self.incoming), 'filename': self.incoming.name, 'sha256': reset.digest(self.incoming)}]}))
        self.service = FakeService()

    def jar(self, path, name, version):
        with zipfile.ZipFile(path, 'w') as jar:
            jar.writestr('plugin.yml', f'name: {name}\nversion: {version}\nmain: com.example.duneterrain.DuneTerrain\n')

    def plan(self): return reset.plan(self.root, self.artifacts, self.source, reset.digest(self.target))

    def test_only_chunk_directories_reset_and_rollback_keeps_current_player_progress(self):
        protected = reset.protected(self.world)
        receipt = reset.apply(self.plan(), self.service, 'test')
        self.assertEqual(protected, reset.protected(self.world))
        self.assertTrue(self.service.active())
        self.assertEqual(reset.digest(self.incoming), reset.digest(self.target))
        for name in reset.CHUNKS: self.assertEqual([], list((self.dimension / name).iterdir()))
        player = self.world / 'players/data/preserved.dat'
        player.write_bytes(b'new earned progress since canary')
        (self.root / 'server.properties').write_text('# Paper new timestamp\nlevel-name=arrakis\nserver-port=25565\n')
        reset.rollback(receipt, self.service)
        self.assertEqual(b'new earned progress since canary', player.read_bytes())
        for name in reset.CHUNKS: self.assertEqual(('original ' + name).encode(), (self.dimension / name / 'test.dat').read_bytes())
        reset.rollback(receipt, self.service)  # Receipt rollback is idempotent.

    def test_start_failure_restores_original_chunks_and_plugin(self):
        before = reset.tree(self.world)
        old = reset.digest(self.target)
        self.service.fail_start = True
        with self.assertRaises(RuntimeError): reset.apply(self.plan(), self.service, 'failure')
        self.assertEqual(old, reset.digest(self.target))
        self.assertEqual(before, reset.tree(self.world))
        self.assertTrue(self.service.active())

    def test_mismatched_source_or_jar_cannot_stop_service(self):
        with self.assertRaises(ValueError): reset.plan(self.root, self.artifacts, 'b' * 40, reset.digest(self.target))
        self.incoming.write_bytes(b'changed artifact')
        with self.assertRaises(ValueError): self.plan()
        self.assertTrue(self.service.active())

    def test_another_server_root_is_never_allowed(self):
        other = self.root.parent / 'lobby'
        other.mkdir()
        with self.assertRaises(ValueError): reset.plan(other, self.artifacts, self.source)

    def test_config_change_after_plan_refused_without_world_mutation(self):
        value = self.plan()
        before = reset.tree(self.world)
        (self.root / 'bukkit.yml').write_text('changed generator')
        with self.assertRaises(ValueError): reset.apply(value, self.service, 'config')
        self.assertEqual(before, reset.tree(self.world))
        self.assertTrue(self.service.active())


if __name__ == '__main__': unittest.main()
