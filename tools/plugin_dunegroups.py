"""Verify or assemble the reviewed Arrakis-only JARVIS transition."""

import argparse
from copy import copy
import hashlib
from pathlib import Path
import re
from zipfile import ZipFile


BASELINE = '883969e04ef6a3436e6ebef54112d16a1311555226b386ae75a8c1199556c7ca'
CONFIG_BASELINE = 'c90db002680004ac5784fdb3fdb38a6ccc0e6b9018a3bdcb6abfb109fc5d4a14'
VENDORS = {
    'towny': ('Towny-0.103.2.0.jar', 'c8d7d59984eaf2606fce4192e860f7f969f3384e5a51b26b97225efbbe747c70'),
    'medievalfactions': ('medieval-factions-11.1.0-all.jar', 'a3d5d448a15c3a864e90db659342782584bc3284b434ff926f21019d51e3350e'),
}
PREFIX = 'com/dunerealms/jarvis/'
REPLACED = {
    PREFIX + name + '.class' for name in
    ('ImperialRaid', 'ImperialRaid$Order', 'ImperialRaidWorker', 'JarvisTranslator', 'NativeKeyWorker')
} | {'plugin.yml'}
ADDED = {
    PREFIX + name + '.class' for name in
    ('CentralClanDirectory', 'ClanDirectory', 'DuneGroupsAcknowledgements',
     'DuneGroupsAcknowledgements$Writer', 'DuneGroupsKeyWorker', 'FactionClanDirectory',
     'NativeKeys', 'OrganisationDirectory', 'OrganisationDirectory$Group',
     'OrganisationDirectory$Home', 'OrganisationDirectory$War')
}


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def enable_backend(config):
    headers = list(re.finditer(r'(?m)^native:[ \t]*(?:#[^\r\n]*)?(\r?\n)', config))
    if len(headers) != 1:
        raise ValueError('Expected exactly one native config section')
    header = headers[0]
    nested = re.match(r'(?m)(?:[ \t]+[^\r\n]*\r?\n|[ \t]*\r?\n)*', config[header.end():])[0]
    key = re.search(r'(?m)^([ ]+)server-key:[ \t]*arrakis[ \t]*(?:#[^\r\n]*)?\r?$', nested)
    if not key or re.search(r'(?m)^\s+backend\s*:', nested):
        raise ValueError('Expected the Arrakis native config without a backend override')
    return config[:header.end()] + key[1] + 'backend: dunegroups' + header[1] + config[header.end():]


def names(archive):
    records = archive.namelist()
    if len(set(records)) != len(records):
        raise ValueError('Duplicate archive entry')
    return set(records)


def verify_artifact(artifact, source):
    pinned = {'jarvistranslator.jar', 'DuneGroups.jar', 'SOURCE_COMMIT',
              'plugin_dunegroups.py', 'install-plugin-fleet.py', 'write-plugin-manifest.py',
              'plugin_menu_pack.py', 'plugin_backend_abi.py', 'plugin_fleet_rollback.py',
              'plugin_pack_properties.py', 'plugin_pillager_abi.py'}
    lines = (artifact / 'SHA256SUMS').read_text().splitlines()
    sums = dict(line.split('  ', 1)[::-1] for line in lines)
    if len(lines) != len(sums) or sums.keys() != pinned or any(
        digest(artifact / name) != checksum for name, checksum in sums.items()
    ):
        raise ValueError('Unexpected DuneGroups artifact manifest')
    if (artifact / 'SOURCE_COMMIT').read_text().strip() != source:
        raise ValueError('Unexpected DuneGroups source')


def transition(baseline, compiled, candidate, assemble=False):
    if digest(baseline) != BASELINE:
        raise ValueError('Expected exact Arrakis retained JARVIS')
    with ZipFile(baseline) as old, ZipFile(compiled) as built:
        kept = names(old)
        if not REPLACED <= kept or kept & ADDED or not REPLACED | ADDED <= names(built):
            raise ValueError('Unexpected JARVIS transition inputs')
        updates = {name: built.read(name) for name in REPLACED | ADDED}
        old_descriptor = old.read('plugin.yml').replace(b'\r\n', b'\n')
        new_descriptor = updates['plugin.yml'].replace(b'\r\n', b'\n')
        if new_descriptor.replace(b', DuneGroups]', b']') != old_descriptor or b', DuneGroups]' not in new_descriptor:
            raise ValueError('Expected only the DuneGroups soft dependency in the descriptor')
        if assemble:
            with ZipFile(candidate, 'x') as out:
                for entry in old.infolist():
                    name = entry.filename
                    out.writestr(copy(entry), updates[name] if name in updates else old.read(entry))
                for name in sorted(ADDED):
                    out.writestr(copy(built.getinfo(name)), updates[name])
        with ZipFile(candidate) as incoming:
            if names(incoming) != kept | ADDED:
                raise ValueError('Unexpected DuneGroups candidate entries')
            for name in kept | ADDED:
                expected = updates[name] if name in updates else old.read(name)
                if incoming.read(name) != expected:
                    raise ValueError(f'Unreviewed JARVIS change: {name}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('baseline', type=Path)
    parser.add_argument('artifact', type=Path)
    parser.add_argument('source')
    parser.add_argument('candidate', type=Path)
    args = parser.parse_args()
    verify_artifact(args.artifact, args.source)
    transition(args.baseline, args.artifact / 'jarvistranslator.jar', args.candidate, assemble=True)
