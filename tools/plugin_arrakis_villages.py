"""Package the village changes and apply them to the audited live Arrakis Terrain JAR."""
import argparse
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile, ZipInfo

BASELINE = "27a472ce6b4473c6d992b484b77dc15df38628fb4fd1556ed412569e0c7177c3"
PREFIX = "com/example/duneterrain/"
CHANGED = {PREFIX + name + ".class" for name in (
    "DesertVillages", "AbandonedVillages", "AbandonedVillages$Site",
)}
ADDED = {PREFIX + name + ".class" for name in (
    "ArrakisTrailRuins", "ArrakisTrailRuins$Piece", "ArrakisTrailRuins$Placed", "ArrakisTrailRuins$Position",
)}


def names(archive):
    result = set(archive.namelist())
    if len(result) != len(archive.namelist()):
        raise ValueError("Duplicate archive entry")
    return result


def package(source, output):
    with ZipFile(source) as donor:
        if not (CHANGED | ADDED) <= names(donor):
            raise ValueError("Missing intended Terrain donor classes")
        with ZipFile(output, "x") as capsule:
            for name in sorted(CHANGED | ADDED):
                capsule.writestr(ZipInfo(name), donor.read(name))


def assemble(capsule, baseline, output):
    if sha256(baseline.read_bytes()).hexdigest() != BASELINE:
        raise ValueError("Unreviewed Arrakis Terrain baseline")
    with ZipFile(capsule) as donor, ZipFile(baseline) as retained:
        old = names(retained)
        if names(donor) != CHANGED | ADDED or not CHANGED <= old or ADDED & old:
            raise ValueError("Unexpected Terrain class scope")
        with ZipFile(output, "x") as candidate:
            for entry in retained.infolist():
                source = donor if entry.filename in CHANGED else retained
                candidate.writestr(entry, source.read(entry.filename))
            for name in sorted(ADDED):
                candidate.writestr(ZipInfo(name), donor.read(name))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_subparsers(dest="command", required=True)
    pack = modes.add_parser("package")
    pack.add_argument("source", type=Path)
    pack.add_argument("output", type=Path)
    install = modes.add_parser("assemble")
    for field in ("capsule", "baseline", "output"):
        install.add_argument(field, type=Path)
    args = parser.parse_args()
    if args.command == "package":
        package(args.source, args.output)
    else:
        assemble(args.capsule, args.baseline, args.output)


if __name__ == "__main__":
    main()
