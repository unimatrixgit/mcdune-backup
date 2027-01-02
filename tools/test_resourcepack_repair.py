"""Offline regression check. Set DUNE_REPAIR_BASELINE_DIR for the two pinned
published ZIPs and DUNE_REPAIR_CLIENT_JAR for an installed 26.3 client JAR."""
import importlib.util
import json
import os
import pathlib
import tempfile
import unittest
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location('repair', ROOT/'tools/build-resourcepack-repair.py')
repair = importlib.util.module_from_spec(SPEC); SPEC.loader.exec_module(repair)

def unpack(path):
    with zipfile.ZipFile(path) as z:
        assert z.testzip() is None
        return {name:z.read(name) for name in z.namelist() if not name.endswith('/')}

def texture_path(ref):
    namespace,leaf = ref.split(':',1) if ':' in ref else ('minecraft',ref)
    return f'assets/{namespace}/textures/{leaf}.png'

def model_path(ref):
    namespace,leaf = ref.split(':',1) if ':' in ref else ('minecraft',ref)
    return f'assets/{namespace}/models/{leaf}.json'

def model_refs(value):
    if isinstance(value,dict):
        for key,child in value.items():
            if key=='model' and isinstance(child,str) and value.get('type') in ('model','minecraft:model'):
                yield child
            else:
                yield from model_refs(child)
    elif isinstance(value,list):
        for item in value:
            yield from model_refs(item)

class RepairTest(unittest.TestCase):
    def test_delivery_pins_match_the_immutable_manifest(self):
        manifest=json.loads((ROOT/'DuneRealmsGUI/resourcepack-repair/manifest.json').read_text())
        active=json.loads((ROOT/'DuneRealmsGUI/fauna-pack/manifest.json').read_text())
        manifest['base'].update(active['base'])
        manifest['planets'].update(active['planets'])
        npc=json.loads((ROOT/'DuneRealmsGUI/npc-skins/manifest.json').read_text())
        self.assertEqual(npc['baseId'],manifest['baseId'])
        manifest['base'].update(npc['base'])
        beta=json.loads((ROOT/'DuneRealmsGUI/beta-artwork/manifest.json').read_text())
        self.assertEqual(beta['baseId'],manifest['baseId'])
        self.assertEqual(beta['base']['world'],beta['base']['lobby'])
        manifest['base'].update(beta['base'])
        manifest['planets'].update(beta['planets'])
        resources=ROOT/'DuneRealmsGUI/src/main/resources'
        java=ROOT/'DuneRealmsGUI/src/main/java/com/dunerealms/gui'
        network=(resources/'gui-pack.yml').read_text()
        policy=(java/'NetworkArtworkPolicy.java').read_text()
        material=(resources/'planet-textures.yml').read_text()
        self.assertNotEqual(manifest['baseId'],manifest['planetId'])
        for scope,record in manifest['base'].items():
            block=network.split('\n'+scope+':\n',1)[1].split('\n\n',1)[0].splitlines()[:2]
            self.assertEqual([line.strip() for line in block],['url: '+record['url'],'sha1: '+record['sha1']])
            for text in (network,policy):
                self.assertIn(record['url'],text); self.assertIn(record['sha1'],text)
        for key,record in manifest['planets'].items():
            self.assertIn('  '+key+':',material)
            self.assertIn(record['url'],material); self.assertIn(record['sha1'],material)
            self.assertIn(record['previous']['url']+'|'+record['previous']['sha1'],material)

    def test_world_art_preserves_custom_assets_and_spice_but_not_planet_mobs_or_sand(self):
        baseline={'pack.mcmeta':b'{"pack":{"pack_format":64}}',
            'assets/dunerealms/items/equipment/foo.json':b'item',
            'assets/minecraft/textures/block/dried_kelp_top.png':b'spice',
            'assets/minecraft/textures/block/sand.png':b'sand',
            'assets/minecraft/textures/entity/rabbit/gold.png':b'mob'}
        result=repair.world_artwork(baseline)
        self.assertEqual(result['assets/dunerealms/items/equipment/foo.json'],b'item')
        self.assertEqual(result['assets/minecraft/textures/block/dried_kelp_top.png'],b'spice')
        self.assertNotIn('assets/minecraft/textures/block/sand.png',result)
        self.assertNotIn('assets/minecraft/textures/entity/rabbit/gold.png',result)
        self.assertEqual(json.loads(result['pack.mcmeta'])['pack']['max_format'],[97,1])

    def test_fauna_fixes_particle_and_both_atlases_without_modifying_geometry(self):
        baseline={'pack.mcmeta':b'{"pack":{"pack_format":64}}',
            'assets/dunerealms/textures/entity/jerboa.png':b'\x89PNGoriginal',
            'assets/minecraft/atlases/items.json':b'{"sources":[{"type":"single","resource":"old:existing"}]}'}
        for name in repair.FAUNA:
            baseline[f'assets/dunerealms/models/entity/{name}.json']=json.dumps(
                {'textures':{'fur':repair.SPRITE,'body':'minecraft:block/terracotta'},'elements':[{'from':[1,2,3]}]}).encode()
        result=repair.arrange_fauna(baseline)
        for name in repair.FAUNA:
            file=f'assets/dunerealms/models/entity/{name}.json'
            fixed=json.loads(result[file])
            self.assertEqual(fixed['textures'].pop('particle'),'#body' if name=='tiny_worm' else '#fur')
            self.assertEqual(fixed,json.loads(baseline[file]))
        for atlas in ('blocks','items'):
            sources=json.loads(result[f'assets/minecraft/atlases/{atlas}.json'])['sources']
            self.assertIn({'type':'minecraft:single','resource':repair.SPRITE,'sprite':repair.SPRITE},sources)
        self.assertEqual(json.loads(result['assets/minecraft/atlases/items.json'])['sources'][0]['resource'],'old:existing')

    @unittest.skipUnless(os.environ.get('DUNE_REPAIR_BASELINE_DIR'),'pinned release archives not supplied')
    def test_published_baselines_preserved_and_manifest_pins_match(self):
        base=pathlib.Path(os.environ['DUNE_REPAIR_BASELINE_DIR'])
        network=base/'DuneRealms-Network-Artwork-v3.zip'
        arrakis=base/'DuneRealms-Materials-arrakis-v4.zip'
        old=unpack(network); old_arrakis=unpack(arrakis)
        with tempfile.TemporaryDirectory() as tmp:
            out=pathlib.Path(tmp); manifest=repair.build(network,arrakis,out)
            self.assertEqual(manifest,json.loads((ROOT/'DuneRealmsGUI/resourcepack-repair/manifest.json').read_text()))
            world=unpack(out/manifest['base']['world']['filename'])
            lobby=unpack(out/manifest['base']['lobby']['filename'])
            self.assertEqual({k:v for k,v in lobby.items() if k!='pack.mcmeta'},{k:v for k,v in old.items() if k!='pack.mcmeta'})
            self.assertEqual({k:v for k,v in world.items() if k!='pack.mcmeta'},{k:v for k,v in old.items() if k!='pack.mcmeta' and not repair.SAND.match(k) and not k.startswith('assets/minecraft/textures/entity/')})
            self.assertEqual(len([k for k in world if k.startswith('assets/dunerealms/items/equipment/')]),64)
            for key,desc in manifest['planets'].items():
                current=unpack(out/desc['filename'])
                self.assertEqual(json.loads(current['pack.mcmeta'])['pack']['max_format'],[97,1])
                if key=='arrakis':
                    changes={'pack.mcmeta',*(f'assets/dunerealms/models/entity/{n}.json' for n in repair.FAUNA)}
                    for name, data in old_arrakis.items():
                        if name not in changes: self.assertEqual(current[name],data,name)
                    for n in repair.FAUNA:
                        file=f'assets/dunerealms/models/entity/{n}.json'
                        model=json.loads(current[file]); model['textures'].pop('particle')
                        self.assertEqual(model,json.loads(old_arrakis[file]),n)
                else:
                    previous=unpack(repair.OLD_PLANETS/f'DuneRealms-Materials-{key}-v2.zip')
                    self.assertEqual({k:v for k,v in current.items() if k!='pack.mcmeta'},{k:v for k,v in previous.items() if k!='pack.mcmeta'})
            jar=os.environ.get('DUNE_REPAIR_CLIENT_JAR')
            if jar:
                with zipfile.ZipFile(jar) as vanilla:
                    self.assertEqual(json.loads(vanilla.read('version.json'))['pack_version']['resource_minor'],1)
                    available=set(vanilla.namelist())|set(world)
                for file, data in world.items():
                    if file.startswith('assets/dunerealms/items/') and file.endswith('.json'):
                        for ref in model_refs(json.loads(data)):
                            self.assertIn(model_path(ref),available,(file,ref))
                    if file.startswith('assets/dunerealms/models/') and file.endswith('.json'):
                        for ref in json.loads(data).get('textures',{}).values():
                            if isinstance(ref,str) and not ref.startswith('#'):
                                self.assertIn(texture_path(ref),available,(file,ref))

if __name__=='__main__': unittest.main()
