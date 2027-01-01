import copy
import json
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile
import isolate_vanilla_item_sprites as subject

PNG = b'\x89PNG\r\n\x1a\nexact authored pixels'

def encode(obj):
    return json.dumps(obj).encode()


def fixture():
    return {
        subject.ATLAS: encode({'sources': [
            {'type': 'single', 'resource': 'minecraft:block/cherry_planks'},
            {'type': 'minecraft:single', 'resource': 'dunerealms:authored/copper', 'sprite': 'minecraft:block/cut_copper'},
            {'type': 'single', 'resource': 'dunerealms:item/custom'},
            {'type': 'directory', 'source': 'item', 'prefix': 'item/'}]}),
        'assets/minecraft/textures/block/cherry_planks.png': PNG,
        'assets/dunerealms/textures/authored/copper.png': PNG + b'copper',
        'assets/dunerealms/textures/authored/copper.png.mcmeta': b'{"animation":{"frametime":4}}',
        'assets/dunerealms/items/timer.json': encode({'model': {'type': 'minecraft:model', 'model': 'dunerealms:machines/timer'}}),
        'assets/dunerealms/models/machines/timer.json': encode({'parent': 'minecraft:block/cube', 'textures': {'north':'minecraft:block/cherry_planks','south':'minecraft:block/cut_copper','up':'#north'}, 'elements':[{'from':[0,0,0],'to':[16,16,16]}]}),
        'assets/minecraft/models/block/cube.json': encode({'textures': {}, 'ambientocclusion':True}),
        'assets/minecraft/blockstates/cherry_planks.json': encode({'variants': {'': {'model':'minecraft:block/cherry_planks'}}}),
        'assets/minecraft/models/block/cherry_planks.json': encode({'parent':'minecraft:block/cube','textures':{'all':'minecraft:block/cherry_planks'}}),
        'assets/dunerealms/models/block/crop_stem.json': encode({'textures':{'wood':'minecraft:block/cherry_planks'},'elements':[{'from':[7,0,7],'to':[9,16,9]}]}),
        'assets/minecraft/blockstates/tripwire.json': encode({'multipart':[{'apply':{'model':'dunerealms:block/crop_stem'}}]}),
        'pack.mcmeta': b'{"pack":{"description":"test"}}',
        'private-unchanged.bin': b'unchanged',
    }


class IsolationTest(unittest.TestCase):
    def test_exact_pngs_geometry_placed_graph_and_atlas_sources(self):
        before=fixture()
        after, proof=subject.transform(before)
        model=json.loads(after['assets/dunerealms/models/machines/timer.json'])
        self.assertEqual(model['textures']['north'],'dunerealms:item/native_block/minecraft/block/cherry_planks')
        self.assertEqual(model['textures']['south'],'dunerealms:item/native_block/minecraft/block/cut_copper')
        self.assertEqual(model['textures']['up'],'#north')
        self.assertEqual(model['elements'],json.loads(before['assets/dunerealms/models/machines/timer.json'])['elements'])
        self.assertEqual(after['assets/dunerealms/textures/item/native_block/minecraft/block/cut_copper.png'],PNG+b'copper')
        self.assertEqual(after['assets/dunerealms/textures/item/native_block/minecraft/block/cut_copper.png.mcmeta'],before['assets/dunerealms/textures/authored/copper.png.mcmeta'])
        for path in ('assets/dunerealms/models/block/crop_stem.json','assets/minecraft/models/block/cherry_planks.json','assets/minecraft/blockstates/tripwire.json','private-unchanged.bin'):
            self.assertEqual(after[path],before[path])
        self.assertEqual(json.loads(after[subject.ATLAS])['sources'],json.loads(before[subject.ATLAS])['sources'][2:])
        self.assertEqual(proof['removed'],[])
        self.assertEqual(set(proof['before']),set(before))
        self.assertEqual(set(proof['after']),set(after))
        self.assertEqual(subject.transform(after)[0],after)

    def test_effective_pack_texture_overrides_vanilla_fallback(self):
        before=fixture();png=before.pop('assets/minecraft/textures/block/cherry_planks.png')
        vanilla={'assets/minecraft/textures/block/cherry_planks.png':png+b'vanilla'}
        after,proof=subject.transform(before,vanilla)
        alias='assets/dunerealms/textures/item/native_block/minecraft/block/cherry_planks.png'
        self.assertEqual(after[alias],png+b'vanilla')
        self.assertEqual(proof['unsafeSprites']['minecraft:block/cherry_planks']['source'],'client-jar')
        before['assets/minecraft/textures/block/cherry_planks.png']=png+b'override'
        self.assertEqual(subject.transform(before,vanilla)[0][alias],png+b'override')

    def test_inherited_vanilla_bindings_are_overridden_in_custom_item_only(self):
        before=fixture()
        path='assets/dunerealms/models/machines/timer.json'
        before[path]=encode({'parent':'minecraft:block/cherry_planks'})
        after,_=subject.transform(before)
        self.assertEqual(json.loads(after[path])['textures']['all'],'dunerealms:item/native_block/minecraft/block/cherry_planks')
        self.assertEqual(after['assets/minecraft/models/block/cherry_planks.json'],before['assets/minecraft/models/block/cherry_planks.json'])

    def test_shared_direct_or_parent_item_model_fails_before_output(self):
        for root in ('dunerealms:machines/timer','dunerealms:block/bridge'):
            with self.subTest(root=root):
                before=fixture()
                before['assets/minecraft/blockstates/shared.json']=encode({'variants':{'':{'model':root}}})
                if root.endswith('bridge'):
                    before['assets/dunerealms/models/block/bridge.json']=encode({'parent':'dunerealms:machines/timer'})
                with self.assertRaisesRegex(ValueError,'explicit clone'):
                    subject.transform(before)

    def test_missing_source_and_alias_collision_fail_closed(self):
        before=fixture();del before['assets/minecraft/textures/block/cherry_planks.png']
        with self.assertRaisesRegex(ValueError,'exact effective PNG'):
            subject.transform(before)
        before=fixture();before['assets/dunerealms/textures/item/native_block/minecraft/block/cherry_planks.png']=PNG+b'other'
        with self.assertRaisesRegex(ValueError,'different pixels'):
            subject.transform(before)

    def test_actual_sprite_identity_controls_source_selection(self):
        before=fixture();atlas=json.loads(before[subject.ATLAS]);atlas['sources'].append({'type':'single','resource':'minecraft:block/cherry_planks','sprite':'dunerealms:item/already_safe'})
        before[subject.ATLAS]=encode(atlas)
        after,_=subject.transform(before)
        self.assertEqual(json.loads(after[subject.ATLAS])['sources'][-1]['sprite'],'dunerealms:item/already_safe')

    def test_deterministic_zip_and_second_pass_identical_whole_archive(self):
        with tempfile.TemporaryDirectory() as temp:
            base=Path(temp);source=base/'input.zip';subject.write_zip(source,fixture())
            one,two=base/'one.zip',base/'two.zip'
            proof=subject.isolate(source,one,base/'proof.json')
            subject.isolate(one,two,base/'proof2.json')
            self.assertEqual(one.read_bytes(),two.read_bytes())
            self.assertTrue(proof['rawIdempotent'])
            with ZipFile(one) as archive:
                self.assertTrue(all(info.date_time==subject.STAMP for info in archive.infolist()))
            self.assertEqual(json.loads((base/'proof.json').read_text())['outputSha256'],subject.digest(one.read_bytes()))

    def test_only_actual_native_blockstate_roots_are_live_and_missing_live_parent_fails(self):
        before=fixture()
        # Complete native fallback inventory of registered blockstates. A pack-only
        # compatibility name is not a registered Java26.2 block.
        vanilla={name:raw for name,raw in before.items() if '/blockstates/' in name}
        before['assets/minecraft/blockstates/black_wool_slab.json']=encode({'variants':{'':{'model':'minecraft:block/nonexistent_compatibility'}}})
        after,proof=subject.transform(before,vanilla)
        self.assertIn('assets/minecraft/blockstates/black_wool_slab.json',proof['ignoredUnregisteredMinecraftBlockstates'])
        self.assertEqual(after['assets/minecraft/blockstates/black_wool_slab.json'],before['assets/minecraft/blockstates/black_wool_slab.json'])
        before['assets/minecraft/blockstates/cherry_planks.json']=encode({'variants':{'':{'model':'minecraft:block/broken_native'}}})
        with self.assertRaisesRegex(ValueError,'broken_native'):
            subject.transform(before,vanilla)

if __name__=='__main__':
    unittest.main()

