"""Graft the Arrakis worm lifecycle and cosmetic GUI policy onto pinned builds."""
import argparse
import hashlib
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo

PREFIX = "com/example/dunerealms/"
CORE = PREFIX + "DuneCore.class"
HOOKS = PREFIX + "WormHooks.class"
MOBS = PREFIX + "SandwormMobs.class"
MODEL = PREFIX + "SandwormModel.class"
GUI = "com/dunerealms/gui/CentralItemModelPolicy.class"
FAMILIES = ("WormEcology", "WormLifeCycle", "WormBloomPlacement", "WormHabitat")
GUI_BASELINES = {
    "c4537aabf717621874b66f375b430b3d7acf0bb7903a355c78aed6e7002e875e",
    "c039417b1a41583c1c436494190e439178e32aa86100af68845cb101168fd2d0",
}


def names(archive):
    result = set(archive.namelist())
    if len(result) != len(archive.namelist()):
        raise ValueError("Duplicate archive entries")
    return result


def lifecycle(name):
    return any(name == PREFIX + family + ".class" or
               name.startswith(PREFIX + family + "$") and name.endswith(".class")
               for family in FAMILIES)


def package(core, gui, output):
    with ZipFile(core) as src, ZipFile(gui) as display:
        classes = names(src)
        admitted = {CORE, MOBS, MODEL} | {name for name in classes if lifecycle(name)}
        if not ({PREFIX + family + ".class" for family in FAMILIES} | admitted) <= classes:
            raise ValueError("Expected lifecycle donors")
        if GUI not in names(display):
            raise ValueError("Expected cosmetic policy donor")
        with ZipFile(output, "x") as archive:
            for name in sorted(admitted):
                archive.writestr(ZipInfo(name), src.read(name))
            archive.writestr(ZipInfo(GUI), display.read(GUI))


def rewrite(base, destination, replacements):
    with ZipFile(destination, "x") as out:
        for entry in base.infolist():
            name = entry.filename
            out.writestr(entry, replacements[name] if name in replacements else base.read(entry))
        for name in sorted(replacements.keys() - names(base)):
            out.writestr(ZipInfo(name), replacements[name])


def mutate(classpath, retained, donor=None):
    if not classpath:
        raise ValueError("An ASM classpath is required")
    with TemporaryDirectory() as work:
        source, compiled, result = (Path(work) / n for n in ("before.class", "donor.class", "after.class"))
        source.write_bytes(retained)
        inputs = [str(source)]
        if donor is not None:
            compiled.write_bytes(donor)
            inputs.append(str(compiled))
        subprocess.run(["java", "--class-path", classpath, str(Path(__file__).with_name("WormLifeCycleCoreMerge.java")),
                        *inputs, str(result)], check=True)
        return result.read_bytes()


def verify_abi(retained, donor, classpath):
    if not classpath:
        raise ValueError("An ASM classpath is required")
    with TemporaryDirectory() as work:
        before, after = (Path(work) / filename for filename in ("before.class", "after.class"))
        before.write_bytes(retained)
        after.write_bytes(donor)
        subprocess.run(["java", "--class-path", classpath,
                        str(Path(__file__).with_name("WormLifeCycleCoreMerge.java")),
                        "--check-abi", str(before), str(after)], check=True)


def assemble(capsule, baseline, destination, kind, expected, classpath):
    baseline_hash = hashlib.sha256(baseline.read_bytes()).hexdigest()
    if baseline_hash != expected or len(expected) != 64:
        raise ValueError("Unexpected baseline hash")
    if kind == "gui" and expected not in GUI_BASELINES:
        raise ValueError("Unknown retained GUI baseline")
    with ZipFile(capsule) as donor, ZipFile(baseline) as retained:
        available = names(donor)
        original = names(retained)
        new_classes = {name for name in available if lifecycle(name)}
        if available != {CORE, MOBS, MODEL, GUI} | new_classes:
            raise ValueError("Unexpected donor class scope")
        if not {PREFIX + family + ".class" for family in FAMILIES} <= available:
            raise ValueError("Required lifecycle class missing")
        if kind == "gui":
            if GUI not in original:
                raise ValueError("Missing retained cosmetic policy")
            verify_abi(retained.read(GUI), donor.read(GUI), classpath)
            replacements = {GUI: donor.read(GUI)}
        else:
            if not {CORE, HOOKS, MOBS, MODEL} <= original or new_classes & original:
                raise ValueError("Unexpected retained Core class scope")
            for name in (MOBS, MODEL):
                verify_abi(retained.read(name), donor.read(name), classpath)
            replacements = {name: donor.read(name) for name in new_classes | {MOBS, MODEL}}
            replacements[CORE] = mutate(classpath, retained.read(CORE), donor.read(CORE))
            replacements[HOOKS] = mutate(classpath, retained.read(HOOKS))
        rewrite(retained, destination, replacements)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    pack = commands.add_parser("package")
    for field in ("core", "gui", "output"):
        pack.add_argument(field, type=Path)
    install = commands.add_parser("assemble")
    for field in ("capsule", "baseline", "destination"):
        install.add_argument(field, type=Path)
    install.add_argument("--kind", choices=("core", "gui"), required=True)
    install.add_argument("--expected", required=True)
    install.add_argument("--classpath")
    args = parser.parse_args()
    if args.command == "package":
        package(args.core, args.gui, args.output)
    else:
        assemble(args.capsule, args.baseline, args.destination, args.kind, args.expected, args.classpath)


if __name__ == "__main__":
    main()
