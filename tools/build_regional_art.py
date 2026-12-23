"""Deterministic, allowlisted artwork pack assembly; Python standard library only.

CLI: pack-helper.py BASE OVERLAY OUTPUT --allow-manifest JSON [repeat]
     [--vanilla CLIENT.jar] [--menu-base RETAINED.jar --menu-output CACHE.jar]
     [--manifest PROOF.json]

The items atlas supplied by OVERLAY is a fragment and is unioned into the base.
Only assets/ paths in explicit manifests may enter the overlay. No deployment.
"""
import argparse
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import re
import struct
import zipfile
import zlib

BASE_SHA1 = 'db7cf8ecf926afcf71b352fcf7852468c7b223b2'
ATLAS = 'assets/minecraft/atlases/items.json'
MENU_PREFIX = 'menu-art/pack/'
SPRUCES = frozenset('assets/minecraft/textures/' + p for p in (
    'block/spruce_door_top.png', 'block/spruce_door_bottom.png',
    'block/spruce_trapdoor.png', 'item/spruce_door.png'))
ANIMATIONS = {'assets/minecraft/textures/block/' + n + '.png': f for n, f in (
    ('blast_furnace_front_on', 2), ('smoker_front_on', 3), ('stonecutter_saw', 3))}
IDENTIFIER = re.compile(r'^[a-z0-9_.-]+:[a-z0-9_./-]+$')

def require(condition, message):
    if not condition:
        raise ValueError(message)

def digest(data, algorithm='sha256'):
    return hashlib.new(algorithm, data).hexdigest()

def safe_path(name, directory=False):
    require(isinstance(name, str) and name and '\\' not in name and ':' not in name,
            'Invalid archive path: ' + repr(name))
    path = PurePosixPath(name)
    require(not path.is_absolute() and '..' not in path.parts and str(path).rstrip('/') == name.rstrip('/'),
            'Unsafe archive path: ' + name)
    require(directory or not name.endswith('/'), 'Unexpected directory: ' + name)
    return name

def read_archive(path):
    result = {}
    with zipfile.ZipFile(path) as archive:
        for info in archive.infolist():
            name = safe_path(info.filename, directory=info.is_dir())
            require(name not in result, 'Duplicate archive entry: ' + name)
            require(not (info.flag_bits & 1), 'Encrypted entry not supported: ' + name)
            result[name] = archive.read(info)
    return result

def write_archive(path, entries):
    output = io.BytesIO()
    with zipfile.ZipFile(output, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for name in sorted(entries):
            info = zipfile.ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            info.create_system = 3
            info.external_attr = ((0o40755 if name.endswith('/') else 0o100644) << 16)
            if name.endswith('/'):
                info.external_attr |= 0x10
            info.compress_type = zipfile.ZIP_STORED if name.endswith('/') else zipfile.ZIP_DEFLATED
            archive.writestr(info, entries[name], compress_type=info.compress_type, compresslevel=9)
    payload = output.getvalue()
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    require(not path.exists() or path.read_bytes() == payload,
            'Refusing to overwrite different output: ' + str(path))
    path.write_bytes(payload)
    require(read_archive(path) == entries, 'Output archive raw readback mismatch')
    return {'path': str(path), 'sha256': digest(payload), 'sha1': digest(payload, 'sha1'), 'bytes': len(payload)}

def manifest_paths(paths):
    allowed = set()
    for path in paths:
        obj = json.loads(Path(path).read_text(encoding='utf-8-sig'))
        if isinstance(obj, dict):
            values = obj.get('paths', obj.get('assets', obj.get('files')))
        else:
            values = obj
        require(isinstance(values, (dict, list)), 'Manifest needs paths/assets/files: ' + str(path))
        values = values.keys() if isinstance(values, dict) else values
        for value in values:
            name = value.get('path') if isinstance(value, dict) else value
            safe_path(name)
            require(name.startswith('assets/'), 'Non-assets whitelist entry: ' + name)
            allowed.add(name)
    require(allowed, 'An explicit nonempty path allowlist is required')
    return allowed

def manifest_hashes(paths):
    expected = {}
    for path in paths:
        obj = json.loads(Path(path).read_text(encoding='utf-8-sig'))
        values = obj.get('paths', obj.get('assets', obj.get('files'))) if isinstance(obj, dict) else obj
        pairs = values.items() if isinstance(values, dict) else ((v.get('path'), v.get('sha256')) for v in values if isinstance(v, dict))
        for name, value in pairs:
            if isinstance(value, dict):
                value = value.get('sha256')
            if value is not None:
                require(isinstance(value, str) and re.fullmatch('[0-9a-fA-F]{64}', value), 'Invalid declared SHA256: ' + str(name))
                value = value.lower()
                require(name not in expected or expected[name] == value, 'Conflicting declared SHA256: ' + name)
                expected[name] = value
    return expected

def read_overlay(folder, allowed):
    folder = Path(folder).resolve()
    result = {}
    for path in sorted(folder.rglob('*')):
        require(not path.is_symlink(), 'Overlay symlinks are not supported: ' + str(path))
        if not path.is_file():
            continue
        name = safe_path(path.relative_to(folder).as_posix())
        require(name.startswith('assets/'), 'Non-assets overlay entry: ' + name)
        require(name in allowed, 'Overlay path not explicitly allowlisted: ' + name)
        require(path.suffix in ('.png', '.json', '.mcmeta'), 'Unexpected overlay asset type: ' + name)
        result[name] = path.read_bytes()
    require(result, 'Overlay is empty')
    return result

def merge_atlas(old, fragment):
    left = json.loads(old) if old is not None else {'sources': []}
    right = json.loads(fragment)
    require(isinstance(left, dict) and isinstance(right, dict), 'Atlas must be an object')
    require(set(right) == {'sources'}, 'Atlas fragment may contain only sources')
    require(isinstance(left.get('sources'), list) and isinstance(right.get('sources'), list), 'Invalid atlas sources')
    result = dict(left)
    sources, seen = [], {}
    for source in left['sources'] + right['sources']:
        require(isinstance(source, dict) and isinstance(source.get('type'), str), 'Malformed atlas source')
        if source['type'] in ('single', 'minecraft:single'):
            require(isinstance(source.get('resource'), str), 'Single atlas source needs resource')
            key = ('single', source['resource'], source.get('sprite', source['resource']))
        else:
            key = ('other', json.dumps(source, sort_keys=True, separators=(',', ':')))
        if key in seen:
            require(seen[key] == source, 'Conflicting atlas source: ' + str(key))
        else:
            sources.append(source)
            seen[key] = source
    result['sources'] = sources
    return (json.dumps(result, indent=2, ensure_ascii=False) + '\n').encode('utf-8')

def png_dimensions(data, name):
    require(data.startswith(b'\x89PNG\r\n\x1a\n'), 'Invalid PNG signature: ' + name)
    offset, dimensions, compressed, ended = 8, None, [], False
    while offset < len(data):
        require(offset + 12 <= len(data), 'Truncated PNG chunk: ' + name)
        length = struct.unpack_from('>I', data, offset)[0]
        kind = data[offset + 4:offset + 8]
        end = offset + 8 + length
        require(end + 4 <= len(data), 'PNG chunk exceeds data: ' + name)
        payload = data[offset + 8:end]
        require((zlib.crc32(kind + payload) & 0xffffffff) == struct.unpack_from('>I', data, end)[0],
                'PNG CRC mismatch: ' + name)
        if kind == b'IHDR':
            require(dimensions is None and offset == 8 and length == 13, 'Invalid PNG IHDR: ' + name)
            dimensions = struct.unpack_from('>II', payload)
        if kind == b'IDAT':
            compressed.append(payload)
        if kind == b'IEND':
            require(length == 0 and end + 4 == len(data), 'Invalid PNG ending: ' + name)
            ended = True
        offset = end + 4
    require(dimensions and ended and compressed, 'PNG lacks required chunks: ' + name)
    require(zlib.decompress(b''.join(compressed)), 'Empty PNG image data: ' + name)
    width, height = dimensions
    power2 = lambda n: n > 0 and n & (n - 1) == 0
    require(power2(width), 'PNG width must be power of two: ' + name)
    if name in ANIMATIONS:
        require(height == width * ANIMATIONS[name], 'Native animation frame count changed: ' + name)
    else:
        require(power2(height), 'PNG height must be power of two: ' + name)
    return [width, height]

def effective_entries(base, overlay, prefix=''):
    result = dict(base)
    for name, payload in overlay.items():
        destination = prefix + name
        if name in SPRUCES or (name.endswith('.mcmeta') and destination in base):
            require(destination in base and base[destination] == payload, 'Protected spruce/mcmeta change: ' + name)
        if name in {ATLAS, 'assets/minecraft/atlases/blocks.json'}:
            payload = merge_atlas(base.get(destination), payload)
        result[destination] = payload
    return result

def verify_references(entries, roots, vanilla=None):
    """Resolve changed item/model graphs against the entire effective base+overlay.

    Unchanged legacy graphs are retained byte-exact, not rewritten or re-certified.
    Native resources may fall back to the installed client (if supplied), otherwise
    native-only dependencies are explicitly recorded as implicit, not verified.
    """
    native, referenced, visiting, finished = {}, set(), set(), set()
    implicit = set()
    def get(path):
        if path in entries:
            return entries[path]
        if vanilla is not None and path in vanilla:
            native[path] = 'verified client dependency'
            return vanilla[path]
        if path.startswith('assets/minecraft/') and vanilla is None:
            implicit.add(path)
            return None
        raise ValueError('Missing model/texture dependency: ' + path)
    def resource(ref, category, extension):
        ref = ref if ':' in ref else 'minecraft:' + ref
        require(IDENTIFIER.fullmatch(ref) and '..' not in ref, 'Invalid resource reference: ' + ref)
        ns, name = ref.split(':', 1)
        return 'assets/' + ns + '/' + category + '/' + name + extension
    def texture(ref):
        require(not ref.startswith('#'), 'Unresolved texture alias: ' + ref)
        path = resource(ref, 'textures', '.png')
        get(path)
        referenced.add(path)
    def model(ref, overrides=None):
        ref = ref if ':' in ref else 'minecraft:' + ref
        if ref.startswith('minecraft:builtin/'):
            return {}
        path = resource(ref, 'models', '.json')
        require(path not in visiting, 'Cyclic model inheritance: ' + path)
        raw = get(path)
        referenced.add(path)
        if raw is None:
            return {}
        obj = json.loads(raw)
        visiting.add(path)
        nested_overrides = dict(obj.get('textures', {}))
        nested_overrides.update(overrides or {})
        inherited = model(obj['parent'], nested_overrides) if isinstance(obj.get('parent'), str) else {}
        textures = dict(inherited)
        textures.update(obj.get('textures', {}))
        textures.update(overrides or {})
        def resolve(value, seen=None):
            seen = set() if seen is None else seen
            if value.startswith('#'):
                key = value[1:]
                require(key not in seen and key in textures, 'Missing/cyclic texture alias ' + value + ' in ' + path)
                seen.add(key)
                return resolve(textures[key], seen)
            return value
        for value in textures.values():
            texture(resolve(value))
        for element in obj.get('elements', []):
            for face in element.get('faces', {}).values():
                if 'texture' in face:
                    texture(resolve(face['texture']))
        visiting.remove(path)
        finished.add(path)
        return textures
    def item_tree(obj):
        if isinstance(obj, dict):
            if obj.get('type') in ('model', 'minecraft:model') and isinstance(obj.get('model'), str):
                model(obj['model'])
            for value in obj.values():
                item_tree(value)
        elif isinstance(obj, list):
            for value in obj:
                item_tree(value)
    for path in sorted(roots):
        if path.endswith('.json') and '/models/' in path:
            namespace, local = path[len('assets/'):].split('/models/', 1)
            model(namespace + ':' + local[:-5])
        elif path.endswith('.json') and '/items/' in path:
            item_tree(json.loads(entries[path]))
        elif '/atlases/' in path and path.endswith('.json'):
            for source in json.loads(entries[path]).get('sources', []):
                if source.get('type') in ('single', 'minecraft:single'):
                    texture(source['resource'])
    return {'status': 'PASS', 'scope': 'Every overlaid item/model/atlas and recursive dependencies in effective base+overlay',
            'references': sorted(referenced), 'verifiedClientDependencies': sorted(native),
            'implicitNativeDependencies': sorted(implicit), 'unchangedLegacyGraphsRecertified': False}

def delta(base, result, allowed):
    require(set(base) <= set(result), 'Archive entry removal detected')
    changed = sorted(name for name in base if base[name] != result[name])
    added = sorted(set(result) - set(base))
    require(set(changed + added) <= set(allowed), 'Unallowlisted archive delta')
    return {'added': added, 'changed': changed, 'removed': [],
            'unchangedOldEntries': len(base) - len(changed),
            'changes': {name: {'before': digest(base[name]) if name in base else None, 'after': digest(result[name])}
                        for name in changed + added},
            'entries': {name: digest(raw) for name, raw in sorted(result.items())}}

def build(base_path, overlay_folder, output_path, allowed, vanilla_path=None,
          menu_base=None, menu_output=None, expected_base_sha1=BASE_SHA1, expected_overlay_hashes=None):
    base_path, overlay_folder, output_path = Path(base_path), Path(overlay_folder), Path(output_path)
    require(digest(base_path.read_bytes(), 'sha1') == expected_base_sha1, 'Wrong immutable base pack SHA1')
    require(output_path.resolve() != base_path.resolve(), 'Output must not replace base')
    require(not output_path.resolve().is_relative_to(overlay_folder.resolve()), 'Output must be outside overlay')
    require(bool(menu_base) == bool(menu_output), 'menu-base and menu-output must be supplied together')
    if menu_base:
        require(Path(menu_base).resolve() != Path(menu_output).resolve(), 'Menu output must not replace retained input')
        require(Path(menu_output).resolve() not in (base_path.resolve(), output_path.resolve()), 'Conflicting output paths')
    base = read_archive(base_path)
    overlay = read_overlay(overlay_folder, allowed)
    for name, expected in (expected_overlay_hashes or {}).items():
        if name in overlay:
            require(digest(overlay[name]) == expected, 'Overlay differs from declared SHA256: ' + name)
    pngs = {name: png_dimensions(raw, name) for name, raw in overlay.items() if name.endswith('.png')}
    result = effective_entries(base, overlay)
    for name in SPRUCES:
        require(base.get(name) == result.get(name), 'Spruce texture changed: ' + name)
    native_meta = [name for name in base if name.endswith('.mcmeta')]
    require(all(base[name] == result[name] for name in native_meta), 'Native mcmeta changed')
    for name, frames in ANIMATIONS.items():
        if name in overlay:
            require(pngs[name][1] == pngs[name][0] * frames, 'Wrong native frame count')
            require(name + '.mcmeta' in result, 'Native animation metadata absent: ' + name)
    vanilla = read_archive(vanilla_path) if vanilla_path else None
    closure = verify_references(result, overlay, vanilla)
    proof = {'status': 'PASS', 'kind': 'local pack assembly; no deployment',
             'base': {'path': str(base_path), 'sha1': expected_base_sha1, 'sha256': digest(base_path.read_bytes())},
             'overlay': {name: digest(raw) for name, raw in sorted(overlay.items())},
             'pngs': pngs, 'protectedSpruce': sorted(SPRUCES), 'preservedMcmeta': {p: digest(base[p]) for p in native_meta},
             'closure': closure, 'javaDelta': delta(base, result, overlay)}
    menu_result = None
    if menu_base:
        old_menu = read_archive(menu_base)
        require('com/dunerealms/menus/MenuArt.class' in old_menu and 'plugin.yml' in old_menu,
                'Menu input must be an actual retained DuneMenus archive')
        menu_result = effective_entries(old_menu, overlay, MENU_PREFIX)
        require(all(menu_result[name] == raw for name, raw in old_menu.items() if name.endswith('.class')),
                'Native class changed in menu cache')
        require({name for name in menu_result if name.endswith('.class')} == {name for name in old_menu if name.endswith('.class')},
                'Native class added/removed in menu cache')
        cache = {name[len(MENU_PREFIX):]: raw for name, raw in menu_result.items() if name.startswith(MENU_PREFIX)}
        menu_closure = verify_references(cache, overlay, vanilla)
        proof['menu'] = {'base': str(menu_base), 'baseSha256': digest(Path(menu_base).read_bytes()),
                         'closure': menu_closure, 'nativeClassesUnchanged': True,
                         'delta': delta(old_menu, menu_result, [MENU_PREFIX + n for n in overlay])}
    proof['java'] = write_archive(output_path, result)
    if menu_result is not None:
        proof['menu']['output'] = write_archive(menu_output, menu_result)
    return proof

def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('base', type=Path)
    parser.add_argument('overlay', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--allow-manifest', action='append', required=True, type=Path)
    parser.add_argument('--vanilla', type=Path)
    parser.add_argument('--menu-base', type=Path)
    parser.add_argument('--menu-output', type=Path)
    parser.add_argument('--manifest', type=Path)
    args = parser.parse_args(argv)
    proof = build(args.base, args.overlay, args.output, manifest_paths(args.allow_manifest),
                  args.vanilla, args.menu_base, args.menu_output,
                  expected_overlay_hashes=manifest_hashes(args.allow_manifest))
    proof['allowManifests'] = [{'path': str(p), 'sha256': digest(p.read_bytes())} for p in args.allow_manifest]
    path = args.manifest or Path(str(args.output) + '.manifest.json')
    encoded = (json.dumps(proof, indent=2, ensure_ascii=False) + '\n').encode('utf-8')
    require(not path.exists() or path.read_bytes() == encoded, 'Refusing to replace different proof: ' + str(path))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(encoded)
    print(json.dumps({'status': 'PASS', 'java': proof['java'], 'menu': proof.get('menu', {}).get('output'),
                      'overlayFiles': len(proof['overlay']), 'manifest': str(path)}, indent=2))

if __name__ == '__main__':
    main()
