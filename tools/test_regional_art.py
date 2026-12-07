import importlib.util
import io
import json
from pathlib import Path
import struct
import tempfile
import unittest
import zipfile
import zlib

HERE = Path(__file__).parent
helper_path = HERE / 'pack-helper.py'
if not helper_path.exists():
    helper_path = HERE / 'build_regional_art.py'
spec = importlib.util.spec_from_file_location('pack_helper', helper_path)
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)

def png(width=16, height=16):
    def chunk(kind, raw):
        return struct.pack('>I', len(raw)) + kind + raw + struct.pack('>I', zlib.crc32(kind + raw) & 0xffffffff)
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress((b'\0' + b'\xab\x8c\x45\xff' * width) * height)) + chunk(b'IEND', b'')

def archive(path, entries):
    with zipfile.ZipFile(path, 'w') as z:
        for key, raw in entries.items():
            z.writestr(key, raw)

class AssemblyTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.base = self.root / 'base.zip'
        self.overlay = self.root / 'overlay'
        self.overlay.mkdir()
        self.old = {'pack.mcmeta': b'{"pack":{"pack_format":75}}', 'untouched.bin': b'authored-original'}
        self.old.update({p: png() for p in h.SPRUCES})
        self.old.update({p: png(16, 16 * f) for p, f in h.ANIMATIONS.items()})
        self.old.update({p + '.mcmeta': b'{"animation":{"frametime":4}}' for p in h.ANIMATIONS})
        self.old['assets/test/textures/block/old.png'] = png()
        self.old[h.ATLAS] = json.dumps({'sources': [{'type': 'minecraft:single', 'resource': 'test:block/old', 'sprite': 'test:block/old'}]}).encode()
        archive(self.base, self.old)
        self.allowed = set()

    def tearDown(self):
        self.temp.cleanup()

    def put(self, path, raw):
        target = self.overlay / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(raw)
        self.allowed.add(path)

    def build(self, name='candidate.zip', **kwargs):
        return h.build(self.base, self.overlay, self.root / name, self.allowed,
                       expected_base_sha1=h.digest(self.base.read_bytes(), 'sha1'), **kwargs)

    def minimal(self):
        self.put('assets/test/textures/item/new.png', png(64, 64))

    def test_deterministic_raw_preservation_menu_classes_and_atlas_union(self):
        self.minimal()
        self.put(h.ATLAS, json.dumps({'sources': [{'type': 'minecraft:single', 'resource': 'test:item/new', 'sprite': 'test:item/new'}, {'type': 'minecraft:single', 'resource': 'test:block/old', 'sprite': 'test:block/old'}]}).encode())
        menu = self.root / 'retained.jar'
        old_menu = {h.MENU_PREFIX + k: v for k, v in self.old.items() if k.startswith('assets/')}
        old_menu.update({'plugin.yml': b'name: Retained', 'com/dunerealms/menus/MenuArt.class': b'\xca\xfe\xba\xbeEXACT'})
        archive(menu, old_menu)
        first = self.build('one.zip', menu_base=menu, menu_output=self.root / 'one.jar')
        second = self.build('two.zip', menu_base=menu, menu_output=self.root / 'two.jar')
        self.assertEqual(first['java']['sha256'], second['java']['sha256'])
        self.assertEqual(first['menu']['output']['sha256'], second['menu']['output']['sha256'])
        out = h.read_archive(self.root / 'one.zip')
        self.assertEqual(len(json.loads(out[h.ATLAS])['sources']), 2)
        self.assertTrue(all(out[k] == v for k, v in self.old.items() if k != h.ATLAS))
        self.assertEqual(h.read_archive(self.root / 'one.jar')['com/dunerealms/menus/MenuArt.class'], old_menu['com/dunerealms/menus/MenuArt.class'])

    def test_explicit_base_pin_rejects_wrong_input(self):
        self.minimal()
        with self.assertRaisesRegex(ValueError, 'base pack SHA1'):
            h.build(self.base, self.overlay, self.root / 'out.zip', self.allowed)

    def test_unknown_overlay_path_rejected(self):
        self.minimal()
        with self.assertRaisesRegex(ValueError, 'allowlisted'):
            h.read_overlay(self.overlay, {'assets/test/other.png'})

    def test_non_assets_and_class_overlay_rejected(self):
        self.put('plugin.yml', b'not allowed')
        with self.assertRaisesRegex(ValueError, 'Non-assets'):
            self.build()
        (self.overlay / 'plugin.yml').unlink()
        self.put('assets/test/Injected.class', b'no')
        with self.assertRaisesRegex(ValueError, 'asset type'):
            self.build()

    def test_spruce_and_existing_mcmeta_rejected(self):
        self.put(next(iter(h.SPRUCES)), png(64, 64))
        with self.assertRaisesRegex(ValueError, 'Protected'):
            self.build()
        for p in self.overlay.rglob('*.png'):
            p.unlink()
        self.put(next(iter(h.ANIMATIONS)) + '.mcmeta', b'{"animation":{"frametime":9}}')
        with self.assertRaisesRegex(ValueError, 'Protected'):
            self.build()

    def test_non_power_of_two_and_animation_frame_count_rejected(self):
        self.put('assets/test/textures/item/new.png', png(63, 64))
        with self.assertRaisesRegex(ValueError, 'power of two'):
            self.build()
        (self.overlay / 'assets/test/textures/item/new.png').unlink()
        self.put('assets/minecraft/textures/block/smoker_front_on.png', png(64, 128))
        with self.assertRaisesRegex(ValueError, 'frame count'):
            self.build()

    def test_png_corruption_rejected(self):
        raw = bytearray(png(64, 64))
        raw[29] ^= 1
        self.put('assets/test/textures/item/new.png', bytes(raw))
        with self.assertRaisesRegex(ValueError, 'CRC mismatch'):
            self.build()

    def test_missing_custom_texture_and_cycle_rejected_before_output(self):
        self.put('assets/test/models/item/new.json', b'{"parent":"minecraft:builtin/generated","textures":{"layer0":"test:item/missing"}}')
        with self.assertRaisesRegex(ValueError, 'Missing model/texture'):
            self.build()
        self.assertFalse((self.root / 'candidate.zip').exists())
        self.put('assets/test/models/item/new.json', b'{"parent":"test:item/new"}')
        with self.assertRaisesRegex(ValueError, 'Cyclic model'):
            self.build()

    def test_inherited_model_texture_alias_closes(self):
        self.minimal()
        self.put('assets/test/models/item/new.json', b'{"parent":"test:block/parent","textures":{"all":"test:item/new"}}')
        self.old['assets/test/models/block/parent.json'] = b'{"textures":{"particle":"#all"},"elements":[{"faces":{"north":{"texture":"#all"}}}]}'
        archive(self.base, self.old)
        self.assertEqual(self.build()['closure']['status'], 'PASS')

    def test_manifest_map_and_list_formats(self):
        for i, obj in enumerate([{'files': {'assets/test/a.png': 'hash'}}, {'assets': [{'path': 'assets/test/a.png'}]}, {'paths': ['assets/test/a.png']} ]):
            p = self.root / (str(i) + '.json')
            p.write_text(json.dumps(obj))
            self.assertEqual(h.manifest_paths([p]), {'assets/test/a.png'})

    def test_atlas_conflict_and_zip_traversal_rejected(self):
        source = {'type': 'minecraft:single', 'resource': 'test:block/old', 'sprite': 'test:block/old', 'extra': True}
        with self.assertRaisesRegex(ValueError, 'Conflicting atlas'):
            h.merge_atlas(self.old[h.ATLAS], json.dumps({'sources': [source]}).encode())
        bad = self.root / 'bad.zip'
        archive(bad, {'../escape': b'bad'})
        with self.assertRaisesRegex(ValueError, 'Unsafe'):
            h.read_archive(bad)

    def test_declared_hash_drift_and_wrong_menu_rejected(self):
        self.minimal()
        with self.assertRaisesRegex(ValueError, 'declared SHA256'):
            self.build(expected_overlay_hashes={'assets/test/textures/item/new.png': '0' * 64})
        wrong = self.root / 'wrong.jar'
        archive(wrong, {'plugin.yml': b'name: Wrong', 'wrong.class': b'no'})
        with self.assertRaisesRegex(ValueError, 'actual retained DuneMenus'):
            self.build(menu_base=wrong, menu_output=self.root / 'wrong-output.jar')

if __name__ == '__main__':
    unittest.main(verbosity=2)
