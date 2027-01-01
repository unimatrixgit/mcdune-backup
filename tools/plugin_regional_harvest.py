"""Stage the Caladan hazelnut tag and scoped coastal food JAR overlays."""
import argparse
import hashlib
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo

JARVIS = "com/dunerealms/jarvis/"
TERRAIN = "com/example/duneterrain/"
CATALOGUE = "regional-cooking.json"
SCOPES = {
    "jarvis": (JARVIS + "RegionalCooking.class", {JARVIS + "HazelnutPods.class", JARVIS + "SeaSaltHarvest.class"}, {CATALOGUE}),
    "gui": ("com/dunerealms/gui/RegionalCookbook.class", set(), {CATALOGUE}),
    "terrain": (TERRAIN + "DuneTerrain.class", {TERRAIN + "SeaSaltDeposits.class"}, set()),
}
TAG_FILES = {"pack.mcmeta", "data/minecraft/tags/block/supports_cocoa.json"}


def entries(archive):
    result = set(archive.namelist())
    if len(result) != len(archive.infolist()):
        raise ValueError("Duplicate archive entry")
    return result


def scope(kind):
    main, additions, resources = SCOPES[kind]
    return main, additions, resources, {main} | additions | resources


def package(kind, source, output):
    _, _, _, expected = scope(kind)
    with ZipFile(source) as donor:
        if not expected <= entries(donor):
            raise ValueError("Expected complete compiled harvest donor")
        with ZipFile(output, "x") as out:
            for name in sorted(expected):
                out.writestr(ZipInfo(name), donor.read(name))


def mutate(classpath, retained, donor):
    with TemporaryDirectory() as work:
        source, compiled, result = (Path(work) / name for name in ("before.class", "donor.class", "after.class"))
        source.write_bytes(retained)
        compiled.write_bytes(donor)
        subprocess.run(["java", "--class-path", classpath, str(Path(__file__).with_name("RegionalHarvestMerge.java")),
                        str(source), str(compiled), str(result)], check=True)
        return result.read_bytes()


def assemble(kind, capsule, baseline, destination, expected_sha, classpath):
    if hashlib.sha256(baseline.read_bytes()).hexdigest() != expected_sha:
        raise ValueError("Retained preimage hash differs")
    main, additions, resources, expected = scope(kind)
    with ZipFile(capsule) as donor, ZipFile(baseline) as retained:
        actual = entries(retained)
        if entries(donor) != expected or expected - actual != additions:
            raise ValueError("Unexpected compiled or retained class/resource scope")
        replacements = {name: donor.read(name) for name in additions | resources}
        replacements[main] = mutate(classpath, retained.read(main), donor.read(main))
        with ZipFile(destination, "x") as out:
            for info in retained.infolist():
                name = info.filename
                out.writestr(info, replacements[name] if name in replacements else retained.read(info))
            for name in sorted(additions):
                out.writestr(ZipInfo(name), replacements[name])


def datapack(source, output):
    actual = {file.relative_to(source).as_posix() for file in source.rglob("*") if file.is_file()}
    if actual != TAG_FILES:
        raise ValueError("Unexpected Caladan datapack scope")
    with ZipFile(output, "x") as pack:
        for name in sorted(TAG_FILES):
            pack.writestr(ZipInfo(name), (source / name).read_bytes())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_subparsers(dest="command", required=True)
    pack = modes.add_parser("package")
    pack.add_argument("kind", choices=SCOPES)
    pack.add_argument("source", type=Path)
    pack.add_argument("output", type=Path)
    data = modes.add_parser("datapack")
    data.add_argument("source", type=Path)
    data.add_argument("output", type=Path)
    install = modes.add_parser("assemble")
    install.add_argument("kind", choices=SCOPES)
    for field in ("capsule", "baseline", "destination"):
        install.add_argument(field, type=Path)
    install.add_argument("--expected-sha", required=True)
    install.add_argument("--classpath", required=True)
    args = parser.parse_args()
    if args.command == "package":
        package(args.kind, args.source, args.output)
    elif args.command == "datapack":
        datapack(args.source, args.output)
    else:
        assemble(args.kind, args.capsule, args.baseline, args.destination, args.expected_sha, args.classpath)


if __name__ == "__main__":
    main()
