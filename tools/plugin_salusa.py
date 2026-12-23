"""Build allowlisted native Salusa overlays without replacing retained Kaitain subsystems."""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo

CORE = "com/example/dunerealms/"
TERRAIN = "com/example/duneterrain/"
GUI = "com/dunerealms/gui/SpiceMenus"
JARVIS = "com/dunerealms/jarvis/ExchangeInventory.class"
EXACT = {
    "core": {CORE + name + ".class" for name in {
        "SalusaWorms", "WormWorldProfile", "SandwormMobs", "SandwormMobs$1", "SandwormModel", "WormHitboxes",
        "WormEcology", "WormEcology$Bloom", "WormLifeCycle", "WormLifeCycle$Stage", "WormLifeCycle$Timing",
        "WormLifeCycle$VibrationMeter", "WormTransport", "WormTransport$Rig", "WormMakerModels", "WormMakerModels$Entry",
        "MakerSkin", "MakerSkin$Piece", "MakerEcologyActions", "WormHabitat", "WormBloomPlacement", "Thumper", "Thumper$Active",
    }},
    "terrain": {TERRAIN + "SalusaTerrain.class", TERRAIN + "SalusaTerrain$Provider.class"},
    "jarvis": {JARVIS},
    "gui": {GUI + ".class", GUI + "$Panel.class"},
}


def entries(archive):
    result = set(archive.namelist())
    if len(result) != len(archive.infolist()):
        raise ValueError("Duplicate archive entries")
    return result


def package(kind, jar, output):
    with ZipFile(jar) as source:
        target = EXACT[kind]
        if not target <= entries(source):
            raise ValueError("Incomplete Salusa donor " + str(target - entries(source)))
        with ZipFile(output, "x") as donor:
            for name in sorted(target):
                donor.writestr(ZipInfo(name), source.read(name))


def mutate(command, mode, old, new=b""):
    with TemporaryDirectory() as work:
        source, donor, result = (Path(work) / name for name in ("before.class", "donor.class", "after.class"))
        source.write_bytes(old)
        donor.write_bytes(new)
        subprocess.run([*command,
                        mode, str(source), str(donor), str(result)], check=True)
        return result.read_bytes()


def assemble(kind, capsule, baseline, destination, pinned_sha, classpath):
    if hashlib.sha256(baseline.read_bytes()).hexdigest() != pinned_sha:
        raise ValueError("Kaitain preimage hash differs")
    with TemporaryDirectory() as work:
        tool = Path(__file__).with_name("SalusaRetainedMerge.java")
        subprocess.run(["javac", "-cp", classpath, "-d", work, str(tool)], check=True)
        command = ["java", "-cp", work + os.pathsep + classpath, "SalusaRetainedMerge"]
        overlay(kind, capsule, baseline, destination, command)


def overlay(kind, capsule, baseline, destination, command):
    with ZipFile(capsule) as donor, ZipFile(baseline) as retained:
        incoming = entries(donor)
        original = entries(retained)
        if incoming != EXACT[kind]:
            raise ValueError("Unexpected Salusa donor scope")
        if kind == "core":
            main = CORE + "DuneCore.class"
            changes = {CORE + "SalusaV2" + name[len(CORE):]: mutate(command, "relocate", donor.read(name)) for name in sorted(incoming)}
            if changes.keys() & original:
                raise ValueError("Salusa mechanism already exists")
            changes[main] = mutate(command, "core", retained.read(main))
            hydration = CORE + "HydrationProfiles.class"
            changes[hydration] = mutate(command, "hydration", retained.read(hydration))
        elif kind == "terrain":
            main = TERRAIN + "DuneTerrain.class"
            if incoming & original:
                raise ValueError("Salusa generator already exists")
            changes = {name: donor.read(name) for name in incoming}
            changes[main] = mutate(command, "terrain", retained.read(main))
        elif kind == "jarvis":
            origin = "com/dunerealms/jarvis/ItemOrigin.class"
            changes = {JARVIS: mutate(command, "jarvis", retained.read(JARVIS), donor.read(JARVIS)),
                       origin: mutate(command, "origin", retained.read(origin))}
        else:
            if not incoming <= original:
                raise ValueError("Retained GUI spice menu layout missing")
            changes = {name: donor.read(name) for name in incoming}
        with ZipFile(destination, "x") as out:
            for info in retained.infolist():
                name = info.filename
                out.writestr(info, changes[name] if name in changes else retained.read(info))
            for name in sorted(changes.keys() - original):
                out.writestr(ZipInfo(name), changes[name])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_subparsers(dest="command", required=True)
    pack = modes.add_parser("package")
    pack.add_argument("kind", choices=EXACT)
    pack.add_argument("jar", type=Path)
    pack.add_argument("output", type=Path)
    install = modes.add_parser("assemble")
    install.add_argument("kind", choices=EXACT)
    for field in ("capsule", "baseline", "destination"):
        install.add_argument(field, type=Path)
    install.add_argument("--expected-sha", required=True)
    install.add_argument("--classpath", required=True)
    args = parser.parse_args()
    if args.command == "package":
        package(args.kind, args.jar, args.output)
    else:
        assemble(args.kind, args.capsule, args.baseline, args.destination, args.expected_sha, args.classpath)


if __name__ == "__main__":
    main()
