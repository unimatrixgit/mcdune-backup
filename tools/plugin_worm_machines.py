"""Package scoped v3 machine classes and assemble exact retained Arrakis/Kaitain variants."""

import argparse
import hashlib
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZipFile, ZipInfo

PREFIX = "com/example/dunerealms/"
CORE = PREFIX + "DuneCore.class"
SALUSA_DONOR = PREFIX + "SalusaWorms.class"
VISUALS = {"MakerSkin", "WormMakerModels", "WormMakerModels$Entry"}
DONORS = {CORE, SALUSA_DONOR} | {PREFIX + name + ".class" for name in VISUALS}
PINS = {
    "arrakis": "1e9b3e889a19617a0a9abfa8156ca924b301ea0b52fb54c1ab0616cc0e097c2b",
    "kaitain": "d4443580e1bba287830c67b3e000bb44fa1bdfa6b6b56201be2b3d197de1c3ee",
}
NEW = {
    "MakerCrawl", "MachineController", "MachineDepositGeneration", "MachineDepositRecovery", "MachineDeployment",
    "MachineHarvest", "MachineHarvestCycle", "MachineHarvesterWorker", "MachineHome", "MachineLedger",
    "MachineProtection", "MachineRefineryWorker", "MachineRoutes", "MachineRules", "MachineStockTransfers",
    "MachineRig", "MachineWormLinks", "MachineSupplies", "MachineYard", "MachineYardApply", "MachineYardJournal", "MachineYardOwnership",
    "MachineYardWorker", "RefineryBlueprint",
}


def names(archive):
    result = set(archive.namelist())
    if len(result) != len(archive.infolist()):
        raise ValueError("Duplicate archive entry")
    return result


def payload(entries):
    classes = {
        name for name in entries
        if name.startswith(PREFIX) and name.endswith(".class")
        and name.removeprefix(PREFIX).removesuffix(".class").split("$", 1)[0] in NEW
    }
    missing = {PREFIX + name + ".class" for name in NEW} - classes
    if missing:
        raise ValueError(f"Missing machine class: {sorted(missing)}")
    return classes


def package(source, output):
    with ZipFile(source) as compiled:
        original = names(compiled)
        selected = payload(original) | DONORS
        if not selected <= original:
            raise ValueError("Missing intended Core donors")
        with ZipFile(output, "x") as capsule:
            for name in sorted(selected):
                capsule.writestr(ZipInfo(name), compiled.read(name))


def retained_classes(role):
    ecology = PREFIX + ("WormEcology" if role == "arrakis" else "SalusaV2WormEcology")
    mapping = {CORE: CORE, ecology + ".class": CORE, ecology + "$Bloom.class": CORE}
    relocation = "" if role == "arrakis" else "SalusaV2"
    for helper in VISUALS:
        mapping[PREFIX + relocation + helper + ".class"] = PREFIX + helper + ".class"
    mapping[PREFIX + relocation + "MakerEcologyActions.class"] = CORE
    if role == "kaitain":
        mapping[PREFIX + "SalusaV2SalusaWorms.class"] = SALUSA_DONOR
    return mapping


def assemble(role, donor_path, baseline, output, classpath):
    if hashlib.sha256(baseline.read_bytes()).hexdigest() != PINS[role]:
        raise ValueError("Retained Core is not the exact supported baseline")
    with ZipFile(donor_path) as donor, ZipFile(baseline) as retained, tempfile.TemporaryDirectory() as temp:
        original = names(retained)
        incoming = names(donor)
        addition = payload(incoming)
        if incoming != addition | DONORS or not addition.isdisjoint(original):
            raise ValueError("Unexpected Core capsule payload or retained overlap")
        scope = retained_classes(role)
        if not set(scope) <= original:
            raise ValueError("Missing retained role class")
        work = Path(temp)
        helper = Path(__file__).with_name("WormMachinesRetainedMerge.java")
        subprocess.run(["javac", "-cp", classpath, "-d", str(work), str(helper)], check=True)
        from os import pathsep
        command = ["java", "-cp", str(work) + pathsep + classpath, "WormMachinesRetainedMerge", role]
        changes = {}
        for name, reference in scope.items():
            a, b, result = (work / f"{stem}.class" for stem in ("before", "source", "after"))
            a.write_bytes(retained.read(name))
            b.write_bytes(donor.read(reference))
            subprocess.run(command + [str(a), str(b), str(result)], check=True)
            changes[name] = result.read_bytes()
        with ZipFile(output, "x") as staged:
            for entry in retained.infolist():
                staged.writestr(entry, changes[entry.filename] if entry.filename in changes else retained.read(entry))
            for name in sorted(addition):
                staged.writestr(ZipInfo(name), donor.read(name))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_subparsers(dest="action", required=True)
    pack = modes.add_parser("package")
    pack.add_argument("source", type=Path)
    pack.add_argument("output", type=Path)
    merge = modes.add_parser("assemble")
    merge.add_argument("role", choices=PINS)
    for name in ("donor", "baseline", "output"):
        merge.add_argument(name, type=Path)
    merge.add_argument("--classpath", required=True)
    args = parser.parse_args()
    if args.action == "package":
        package(args.source, args.output)
    else:
        assemble(args.role, args.donor, args.baseline, args.output, args.classpath)
