"""Pinned archive transitions for the reviewed Navigator release."""

import argparse
import hashlib
import io
import json
from pathlib import Path
import re
import urllib.request
import zipfile

from plugin_pillager_abi import verify_contract

JARS = {
    'DuneMenus': 'DuneMenus/build/libs/DuneMenus.jar',
    'DunerealmsGUI': 'DuneRealmsGUI/build/libs/DunerealmsGUI.jar',
    'JarvisTranslator': 'JarvisConnector/build/libs/jarvistranslator.jar',
}


def archive(path):
    with zipfile.ZipFile(path) as jar:
        names = [name for name in jar.namelist() if not name.endswith('/')]
        if len(set(names)) != len(names):
            raise ValueError('Duplicate plugin archive entry')
        return {name: jar.read(name) for name in names}


def retained_tree(entries, omitted):
    rows = []
    for name, data in sorted(entries.items()):
        if name in omitted:
            continue
        if name == 'plugin.yml':
            data, count = re.subn(br'^version:[^\r\n]*', b'version: <navigator-version>', data, flags=re.M)
            if count != 1:
                raise ValueError('Expected exactly one plugin descriptor version')
        rows.append(name + '\0' + hashlib.sha256(data).hexdigest())
    return hashlib.sha256('\n'.join(rows).encode()).hexdigest()


def verify_module(path, contract, prior_sha=None):
    if prior_sha is not None and prior_sha not in contract['baselines']:
        raise ValueError('Installed plugin is not a reviewed Navigator input')
    entries = archive(path)
    match = re.search(br'^version:\s*([^\r\n]+)', entries['plugin.yml'], re.M)
    if not match or match[1].decode().strip() != contract['version']:
        raise ValueError('Unexpected Navigator plugin version')
    changed = set(contract['changedClasses'])
    for baseline in contract['baselines'].values():
        added = set(baseline['addedClasses'])
        if not (changed | added) <= entries.keys():
            raise ValueError('A reviewed Navigator class is missing')
        if retained_tree(entries, changed | added) != baseline['retainedTreeSha256']:
            raise ValueError('Navigator archive differs outside the reviewed classes and version')
    return {'version': contract['version'], 'baselines': len(contract['baselines'])}


def verify_jarvis(path, contract, abi, prior_sha=None):
    result = verify_module(path, contract, prior_sha)
    allowed = set(contract['changedClasses'])
    translator = 'com/dunerealms/jarvis/JarvisTranslator'
    classes = dict(abi['classes'])
    methods = classes[translator]['methods'] + [
        ['homeSmuggler', '(Lorg/bukkit/entity/Player;Ljava/util/UUID;Lcom/google/gson/JsonObject;)Ljava/util/concurrent/CompletableFuture;']
    ]
    classes[translator] = {**classes[translator], 'methods': methods}
    abi = {**abi, 'unchangedClassSha256': {
        name: sha for name, sha in abi['unchangedClassSha256'].items() if name not in allowed
    }, 'classes': classes}
    return {**result, **verify_contract(path, abi)}


def stage_pillager_baseline(directory, fixture):
    url = 'https://www.dunerealms.com/git/api/v1/repos/unimatrix/plugins/actions/artifacts/7691/zip'
    with urllib.request.urlopen(url, timeout=60) as response:
        payload = response.read(80_000_001)
    if len(payload)>80_000_000:
        raise ValueError('Unexpected Pillager baseline archive size')
    with zipfile.ZipFile(io.BytesIO(payload)) as wrapper:
        members = wrapper.infolist()
        if len(members)==1 and members[0].filename.endswith('.zip'):
            if members[0].file_size>80_000_000:
                raise ValueError('Unexpected nested Pillager baseline size')
            payload = wrapper.read(members[0])
    inputs = {}
    with zipfile.ZipFile(io.BytesIO(payload)) as baseline:
        for name, path in JARS.items():
            filename = Path(path).name
            expected = fixture['jarvisByServer']['caladan'] if name=='JarvisTranslator' else next(iter(fixture['modules'][name]['baselines']))
            data = baseline.read(filename)
            if hashlib.sha256(data).hexdigest()!=expected:
                raise ValueError('Pillager baseline hash differs: '+filename)
            inputs[filename] = data
    directory.mkdir(exist_ok=False)
    for filename, data in inputs.items():
        (directory/filename).write_bytes(data)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--contract', type=Path, default=Path('tools/navigator-transition.json'))
    parser.add_argument('--abi', type=Path, default=Path('JarvisConnector/src/test/resources/retained-jarvis-public-abi.json'))
    parser.add_argument('--stage-pillager-baseline', type=Path)
    parser.add_argument('--historical-jarvis', type=Path)
    parser.add_argument('--historical-frontends', type=Path)
    args = parser.parse_args()
    fixture = json.loads(args.contract.read_text())
    if args.stage_pillager_baseline is not None:
        stage_pillager_baseline(args.stage_pillager_baseline, fixture)
        return
    for name, path in JARS.items():
        if name == 'JarvisTranslator' and args.historical_jarvis is not None:
            path = args.historical_jarvis
        if name != 'JarvisTranslator' and args.historical_frontends is not None:
            path = args.historical_frontends / path
        guard = fixture['modules'][name]
        report = verify_jarvis(path, guard, json.loads(args.abi.read_text())) if name == 'JarvisTranslator' else verify_module(path, guard)
        print(name, json.dumps(report, sort_keys=True))


if __name__ == '__main__':
    main()
