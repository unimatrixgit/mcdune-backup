"""Isolate vanilla block sprites used by custom inventory models from the item atlas.

Does not alter any placed model, vanilla model, PNG pixels, or unrelated ZIP entry.
A model shared by placed and inventory graphs requires a separately reviewed clone.
"""
from __future__ import annotations
import argparse
import copy
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

ATLAS = 'assets/minecraft/atlases/items.json'
STAMP = (1980, 1, 1, 0, 0, 0)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def read_zip(path):
    with ZipFile(path) as archive:
        names = [entry.filename for entry in archive.infolist() if not entry.is_dir()]
        if len(set(names)) != len(names):
            raise ValueError('Duplicate archive paths')
        return {name: archive.read(name) for name in names}


def identifier(value):
    if not isinstance(value, str) or not value or value.startswith('#'):
        raise ValueError(f'Invalid resource identifier: {value!r}')
    namespace, _, path = value.partition(':') if ':' in value else ('minecraft', ':', value)
    if not namespace or not path or '\\' in path or any(part in ('', '.', '..') for part in path.split('/')):
        raise ValueError(f'Unsafe resource identifier: {value!r}')
    return namespace + ':' + path


def asset(kind, value, suffix='.json'):
    namespace, path = identifier(value).split(':', 1)
    return f'assets/{namespace}/{kind}/{path}{suffix}'


def model_id(path):
    namespace, tail = path[len('assets/'):].split('/models/', 1)
    return identifier(namespace + ':' + tail[:-5])


def references(value):
    """Find vanilla blockstate and modern item model references, never textures."""
    if isinstance(value, dict):
        for key, child in value.items():
            if (key == 'model' or (key == 'base' and str(value.get('type', '')).endswith('special'))) and isinstance(child, str):
                yield identifier(child)
            elif key != 'textures':
                yield from references(child)
    elif isinstance(value, list):
        for child in value:
            yield from references(child)


def transform(before, vanilla=None):
    vanilla = vanilla or {}
    effective = dict(vanilla)
    effective.update(before)
    after = dict(before)
    if ATLAS not in before:
        raise ValueError('Full input pack must contain its items atlas')
    atlas = json.loads(before[ATLAS])
    if not isinstance(atlas.get('sources'), list):
        raise ValueError('Items atlas sources must be an array')
    aliases, retained, resources = {}, [], {}
    for source in atlas['sources']:
        if not isinstance(source, dict):
            raise ValueError('Invalid atlas source')
        single = source.get('type') in ('single', 'minecraft:single')
        sprite = identifier(source.get('sprite', source.get('resource'))) if single else None
        if single and sprite.startswith('minecraft:block/'):
            resource = identifier(source.get('resource'))
            if sprite in resources and resources[sprite] != resource:
                raise ValueError(f'Conflicting unsafe sprite sources: {sprite}')
            resources[sprite] = resource
            aliases[sprite] = 'dunerealms:item/native_block/' + sprite.replace(':', '/', 1)
        else:
            retained.append(source)
    png_proof = {}
    for sprite, alias in sorted(aliases.items()):
        src = asset('textures', resources[sprite], '.png')
        dst = asset('textures', alias, '.png')
        if src not in effective:
            raise ValueError(f'Missing exact effective PNG: {src}; provide --client-jar')
        raw = effective[src]
        if not raw.startswith(b'\x89PNG\r\n\x1a\n'):
            raise ValueError(f'Not a PNG: {src}')
        if dst in effective and effective[dst] != raw:
            raise ValueError(f'Alias already contains different pixels: {dst}')
        after[dst] = raw
        # Preserve native animation metadata as well as exact image bytes.
        if src + '.mcmeta' in effective:
            metadata = effective[src + '.mcmeta']
            if dst + '.mcmeta' in effective and effective[dst + '.mcmeta'] != metadata:
                raise ValueError(f'Alias animation metadata collision: {dst}')
            after[dst + '.mcmeta'] = metadata
        png_proof[sprite] = {'resource': resources[sprite], 'alias': alias,
                             'source': 'pack' if src in before else 'client-jar',
                             'sha256': digest(raw)}

    models = {}
    ignored_unregistered = []
    def get_model(mid):
        if mid.startswith('minecraft:builtin/'):
            return {}
        if mid not in models:
            path = asset('models', mid)
            if path not in effective:
                raise ValueError(f'Unresolved model graph: {mid}; provide exact --client-jar if absent')
            obj = json.loads(effective[path])
            if not isinstance(obj, dict):
                raise ValueError(f'Model is not an object: {mid}')
            models[mid] = obj
        return models[mid]

    def closure(roots):
        found, visiting = set(), set()
        def visit(mid):
            if mid in visiting:
                raise ValueError(f'Cyclic model parent: {mid}')
            if mid in found:
                return
            visiting.add(mid)
            obj = get_model(mid)
            if obj.get('parent'):
                visit(identifier(obj['parent']))
            visiting.remove(mid)
            found.add(mid)
        for mid in sorted(roots):
            visit(mid)
        return found

    placed_roots, item_roots = set(), set()
    for path, raw in effective.items():
        if path.startswith('assets/') and '/blockstates/' in path and path.endswith('.json'):
            if vanilla and path.startswith('assets/minecraft/') and path not in vanilla:
                ignored_unregistered.append(path)
            else:
                placed_roots.update(references(json.loads(raw)))
        if path.startswith('assets/') and '/items/' in path and path.endswith('.json'):
            item_roots.update(references(json.loads(raw)))
        if path.startswith('assets/') and '/models/item/' in path and path.endswith('.json') and not path.startswith('assets/minecraft/'):
            item_roots.add(model_id(path))
    placed = closure(placed_roots)
    items = closure(item_roots)
    changes = {}
    for mid in sorted(items):
        path = asset('models', mid)
        if path not in before or mid.startswith('minecraft:'):
            continue
        old = get_model(mid)
        textures = old.get('textures', {})
        if not isinstance(textures, dict):
            raise ValueError(f'Invalid texture map: {mid}')
        changed = {key: aliases[identifier(value)] for key, value in textures.items()
                   if isinstance(value, str) and not value.startswith('#') and identifier(value) in aliases}
        # A custom leaf can inherit concrete vanilla texture bindings. Override them
        # locally, preserving the vanilla parent and geometry verbatim.
        inherited = {}
        chain, current = set(), old
        while current.get('parent'):
            parent = identifier(current['parent'])
            if parent in chain:
                raise ValueError(f'Cyclic model parent: {mid}')
            chain.add(parent)
            current = get_model(parent)
            inherited = {**current.get('textures', {}), **inherited}
        inherited.update(textures)
        for key, value in inherited.items():
            if isinstance(value, str) and not value.startswith('#') and identifier(value) in aliases:
                changed[key] = aliases[identifier(value)]
        if not changed:
            continue
        if mid in placed:
            raise ValueError(f'Shared placed/item model needs an explicit clone: {mid}')
        updated = copy.deepcopy(old)
        updated.setdefault('textures', {}).update(changed)
        old_shape, new_shape = copy.deepcopy(old), copy.deepcopy(updated)
        old_shape.pop('textures', None)
        new_shape.pop('textures', None)
        if old_shape != new_shape:
            raise AssertionError('Geometry/parent changed')
        after[path] = (json.dumps(updated, indent=2, ensure_ascii=False) + '\n').encode()
        changes[path] = {'bindings': changed, 'geometryUnchanged': True}
    if aliases:
        atlas['sources'] = retained
        after[ATLAS] = (json.dumps(atlas, indent=2, ensure_ascii=False) + '\n').encode()
    # Fail closed if a protected graph was changed, even indirectly by a new alias.
    if any(asset('models', mid) in before and after[asset('models', mid)] != before[asset('models', mid)] for mid in placed):
        raise AssertionError('Placed model changed')
    changed_paths = sorted(n for n in before if before[n] != after[n])
    added_paths = sorted(set(after) - set(before))
    expected = set(changes) | ({ATLAS} if aliases else set())
    if set(changed_paths) != expected or not set(before).issubset(after):
        raise AssertionError('Unexpected archive scope')
    proof = {'schema': 1, 'unsafeSprites': png_proof, 'customItemModels': changes,
             'changed': changed_paths, 'added': added_paths, 'removed': [],
             'placedModelCount': len(placed), 'placedModelsUnchanged': True,
             'ignoredUnregisteredMinecraftBlockstates': sorted(ignored_unregistered),
             'before': {n: digest(b) for n, b in sorted(before.items())},
             'after': {n: digest(b) for n, b in sorted(after.items())}}
    return after, proof


def write_zip(path, data):
    with ZipFile(path, 'w', compression=ZIP_DEFLATED, compresslevel=9) as archive:
        for name, raw in sorted(data.items()):
            info = ZipInfo(name, STAMP)
            info.compress_type = ZIP_DEFLATED
            info.create_system = 3
            info.external_attr = 0o100644 << 16
            archive.writestr(info, raw, compress_type=ZIP_DEFLATED, compresslevel=9)


def isolate(source, output, proof_path, client_jar=None):
    if Path(source).resolve() == Path(output).resolve():
        raise ValueError('Output must differ from input')
    before = read_zip(source)
    vanilla = read_zip(client_jar) if client_jar else {}
    after, proof = transform(before, vanilla)
    repeated, _ = transform(after, vanilla)
    if after != repeated:
        raise AssertionError('Transformation is not idempotent')
    write_zip(output, after)
    proof.update({'inputSha256': digest(Path(source).read_bytes()),
                  'outputSha256': digest(Path(output).read_bytes()),
                  'clientJarSha256': digest(Path(client_jar).read_bytes()) if client_jar else None,
                  'rawIdempotent': True})
    Path(proof_path).write_text(json.dumps(proof, indent=2) + '\n', encoding='utf-8')
    return proof


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('input', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--proof', required=True, type=Path)
    parser.add_argument('--client-jar', type=Path)
    args = parser.parse_args()
    isolate(args.input, args.output, args.proof, args.client_jar)


if __name__ == '__main__':
    main()



