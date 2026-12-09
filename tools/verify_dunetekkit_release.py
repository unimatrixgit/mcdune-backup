"""Verify every staged file against an exact build, live baseline and release manifest."""

import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import re

GIT_SHA = re.compile(r"[0-9a-f]{40}")
SHA256 = re.compile(r"[0-9a-f]{64}")


def checked_file(root, name):
    relative = PurePosixPath(name)
    if relative.is_absolute() or ".." in relative.parts or "\\" in name or not relative.parts:
        raise ValueError(f"Invalid staged path: {name}")
    path = root.joinpath(*relative.parts)
    if not path.resolve().is_relative_to(root.resolve()) or path.is_symlink() or not path.is_file():
        raise ValueError(f"Expected a regular staged file: {name}")
    return path


def verify_hash(path, expected):
    with path.open("rb") as stream:
        actual = hashlib.file_digest(stream, "sha256").hexdigest()
    if not SHA256.fullmatch(expected) or actual != expected:
        raise ValueError(f"Checksum mismatch: {path.name}")


def verify(plan, artifacts, preimages, expected_source, expected_ci_run):
    if not GIT_SHA.fullmatch(expected_source) or plan["sourceCommit"] != expected_source:
        raise ValueError("Release source does not match the reviewed commit")
    if not expected_ci_run or plan["ciRun"] != expected_ci_run:
        raise ValueError("Release does not match the reviewed CI run")
    if plan.get("unresolvedConflicts") != []:
        raise ValueError("Retained preimage conflicts remain")
    if checked_file(artifacts, "SOURCE_COMMIT").read_text().strip() != expected_source:
        raise ValueError("Artifact source does not match the reviewed commit")
    if checked_file(artifacts, "CI_RUN_ID").read_text().strip() != expected_ci_run:
        raise ValueError("Artifact run ID does not match the reviewed CI run")
    seen = set()
    for entry in plan["files"]:
        target = entry["target"]
        if target in seen:
            raise ValueError(f"Duplicate release target: {target}")
        seen.add(target)
        verify_hash(checked_file(artifacts, entry["artifact"]), entry["sha256"])
        before = entry["beforeSha256"]
        if before is None:
            relative = PurePosixPath(target)
            if relative.is_absolute() or ".." in relative.parts or "\\" in target or not relative.parts:
                raise ValueError(f"Invalid release target: {target}")
            path = preimages.joinpath(*relative.parts)
            if not path.resolve().is_relative_to(preimages.resolve()) or path.exists() or path.is_symlink():
                raise ValueError(f"New artifact collides with an existing target: {target}")
        else:
            verify_hash(checked_file(preimages, target), before)
    if not seen:
        raise ValueError("Release has no files")
    return len(seen)


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--manifest", type=Path, required=True)
    cli.add_argument("--artifacts", type=Path, required=True)
    cli.add_argument("--preimages", type=Path, required=True)
    cli.add_argument("--source", required=True)
    cli.add_argument("--ci-run", required=True)
    args = cli.parse_args()
    count = verify(json.loads(args.manifest.read_text()), args.artifacts, args.preimages, args.source, args.ci_run)
    print(f"Verified CI source and live preimages for {count} staged files")
