"""Plan the in-place DuneChest replacement for the protected fleet deployer."""

import argparse
import hashlib
import json
from pathlib import Path
import re
from zipfile import ZipFile


MAIN = "com.example.dunechest.DuneChest"


def sha256(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def descriptor(path):
    with ZipFile(path) as jar:
        if "plugin.yml" not in jar.namelist():
            return ""
        return jar.read("plugin.yml").decode("utf-8")


def field(text, name):
    match = re.search(rf"^{name}:[ \t]*(.*)$", text, re.MULTILINE)
    return match.group(1).strip().strip("\042\047") if match else None


def plan(root, candidate, candidate_sha256, predecessor_sha256):
    plugins = root / "plugins"
    if root.is_symlink() or plugins.is_symlink() or not plugins.is_dir():
        raise ValueError("Expected a regular backend plugins directory")
    for folder in (plugins / "DuneChest", plugins / "DuneTekkit"):
        if folder.is_symlink() or (folder.exists() and not folder.is_dir()):
            raise ValueError(f"Unexpected storage path: {folder}")
    legacy, newer = (plugins / name for name in ("DuneChest", "DuneTekkit"))
    storage_names = ("storage-blocks.yml", "storage-inventories.yml")
    for folder in (legacy, newer):
        for name in storage_names:
            path = folder / name
            if path.is_symlink() or (path.exists() and not path.is_file()):
                raise ValueError(f"Unexpected storage file: {path}")
    if all(any((folder / name).is_file() for name in storage_names) for folder in (legacy, newer)):
        raise ValueError("Both plugin directories contain storage data")
    if not candidate.is_file() or candidate.is_symlink() or sha256(candidate) != candidate_sha256:
        raise ValueError("DuneTekkit artifact differs from the verified release")
    incoming = descriptor(candidate)
    if (field(incoming, "name"), field(incoming, "main"), field(incoming, "provides")) != (
        "DuneTekkit", MAIN, "[DuneChest]"
    ):
        raise ValueError("DuneTekkit descriptor or DuneChest alias differs")

    matches = []
    for path in plugins.glob("*.jar"):
        if path.is_symlink():
            raise ValueError(f"Symlinked plugin needs reconciliation: {path}")
        info = descriptor(path)
        if field(info, "name") in {"DuneChest", "DuneTekkit"} or field(info, "main") == MAIN:
            matches.append(path)
    if len(matches) != 1:
        raise ValueError("Expected exactly one installed DuneChest or DuneTekkit runtime")
    predecessor = matches[0]
    existing = descriptor(predecessor)
    if field(existing, "name") not in {"DuneChest", "DuneTekkit"} or field(existing, "main") != MAIN:
        raise ValueError("Unexpected installed storage plugin descriptor")
    if sha256(predecessor) != predecessor_sha256:
        raise ValueError("Storage plugin changed since the reviewed preimage")

    # The protected deployer replaces this exact path atomically after the clean-save gate.
    # Plugin data directories are never moved by this migration.
    return {
        "target": predecessor.relative_to(root).as_posix(),
        "candidate": candidate.name,
        "beforeSha256": predecessor_sha256,
        "sha256": candidate_sha256,
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("root", type=Path)
    parser.add_argument("candidate", type=Path)
    parser.add_argument("candidate_sha256")
    parser.add_argument("predecessor_sha256")
    args = parser.parse_args()
    print(json.dumps(plan(args.root, args.candidate, args.candidate_sha256, args.predecessor_sha256)))
