"""Package and assemble only the tested Arrakis worm v2 changes."""
import argparse
import hashlib
from pathlib import Path
import tempfile
import subprocess
from zipfile import ZipFile, ZipInfo

PREFIX = "com/example/dunerealms/"
CORE = PREFIX + "DuneCore.class"
BASELINE = "f4c27008463998f3d8667d6ccfdd1576edad3743c8e6ff5eb61b4da8221c6a58"

RETAINED = {
    "SandwormMobs", "SandwormModel", "WormEcology", "WormEcology$Bloom",
    "WormLifeCycle", "WormLifeCycle$Stage", "WormLifeCycle$Timing", "WormLifeCycle$VibrationMeter",
    "WormMakerModels", "WormMakerModels$Entry", "WormTransport", "WormTransport$Rig",
}
ADDITIONS = {
    "SandwormMobs$1", "MakerEcologyActions", "MakerSkin", "MakerSkin$Piece", "Thumper", "Thumper$Active",
}
NAMES = {PREFIX + name + ".class" for name in RETAINED | ADDITIONS} | {CORE}


def entries(archive):
    result = set(archive.namelist())
    if len(result) != len(archive.infolist()):
        raise ValueError("Duplicate archive entry")
    return result


def package(source, output):
    with ZipFile(source) as compiled:
        if not NAMES <= entries(compiled):
            raise ValueError("Missing intended worm v2 classes")
        with ZipFile(output, "x") as capsule:
            for name in sorted(NAMES):
                capsule.writestr(ZipInfo(name), compiled.read(name))


def merge_core(classpath, retained, donor):
    with tempfile.TemporaryDirectory() as work:
        before, compiled, after = (Path(work) / name for name in ("before.class", "donor.class", "after.class"))
        before.write_bytes(retained)
        compiled.write_bytes(donor)
        subprocess.run(["java", "--class-path", classpath, str(Path(__file__).with_name("WormV2CoreMerge.java")),
                        str(before), str(compiled), str(after)], check=True)
        return after.read_bytes()


def assemble(capsule, baseline, destination, classpath):
    if hashlib.sha256(baseline.read_bytes()).hexdigest() != BASELINE:
        raise ValueError("Not the current retained Arrakis Core")
    with ZipFile(capsule) as donor, ZipFile(baseline) as retained:
        if entries(donor) != NAMES:
            raise ValueError("Wrong worm v2 capsule scope")
        actual = entries(retained)
        expected_additions = {PREFIX + name + ".class" for name in ADDITIONS}
        if NAMES - actual != expected_additions:
            raise ValueError("Unexpected Arrakis Core entry inventory")
        replacements = {name: donor.read(name) for name in NAMES - {CORE}}
        replacements[CORE] = merge_core(classpath, retained.read(CORE), donor.read(CORE))
        with ZipFile(destination, "x") as out:
            for info in retained.infolist():
                name = info.filename
                out.writestr(info, replacements[name] if name in replacements else retained.read(info))
            for name in sorted(expected_additions):
                out.writestr(ZipInfo(name), replacements[name])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    pack = commands.add_parser("package")
    pack.add_argument("source", type=Path)
    pack.add_argument("output", type=Path)
    install = commands.add_parser("assemble")
    for field in ("capsule", "baseline", "destination"):
        install.add_argument(field, type=Path)
    install.add_argument("--classpath", required=True)
    args = parser.parse_args()
    if args.command == "package":
        package(args.source, args.output)
    else:
        assemble(args.capsule, args.baseline, args.destination, args.classpath)


if __name__ == "__main__":
    main()
