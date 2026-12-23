"""Build and apply the narrowly scoped Wild Update archive overlays."""
import argparse
from hashlib import sha256
import io
import json
from pathlib import Path
import re
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

BRIDGE = "com/dunerealms/npc/CitizensBridge"
MODULES = {
    "DuneLobby": ("DuneRealms-Lobby.jar", "com/example/dunelobby/", ("DuneLobby",)),
    "DuneNPC": ("DuneRealms-NPC.jar", "com/example/dunenpc/", ("DuneNPC", "Smugglers")),
    "DuneRealmsGUI": ("DunerealmsGUI.jar", "com/dunerealms/gui/",
                      ("DuneGUI", "GuildRoutes", "PolQuestNpc", "QuartermasterNpc",
                       "QuestMenus", "Bearing", "JournalModel", "MissionTracker", "MenuPackPolicy")),
    "DuneMenus": ("DuneMenus.jar", "com/dunerealms/menus/", ("JarvisBackend", "TravelMenu")),
    "DuneTerrain": ("DuneRealms-Terrain.jar", "com/example/duneterrain/", ("DenseSpice",)),
    "JarvisConnector": ("jarvistranslator.jar", "com/dunerealms/jarvis/",
                        ("GuildTransport", "HusbandryObservations", "OrganisationHomeNpcs",
                         "QuestLoginSettle", "QuestObservations", "QuestSettleText",
                         "StarterKitFlow", "TravelBounty")),
}
CITIZENS = set(MODULES) - {"DuneMenus"}
CITIZENS_SHA = "158af2ce8b8a41c2a5d46a6703762e33a3190ea663c6139ef73e0997446c8715"


def digest(data):
    return sha256(data).hexdigest()


def read_archive(data):
    with ZipFile(io.BytesIO(data)) as archive:
        files = [entry for entry in archive.infolist() if not entry.is_dir()]
        if len(files) != len({entry.filename for entry in files}):
            raise ValueError("Archive contains duplicate entries")
        return {entry.filename: archive.read(entry) for entry in files}


def write_archive(entries):
    data = io.BytesIO()
    with ZipFile(data, "w", compression=ZIP_DEFLATED, compresslevel=9) as archive:
        for name, value in sorted(entries.items()):
            info = ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            archive.writestr(info, value, compress_type=ZIP_DEFLATED)
    return data.getvalue()


def class_family(entry, root):
    return entry == root + ".class" or entry.startswith(root + "$") and entry.endswith(".class")


def allowed(module, entry, planet):
    _, package, families = MODULES[module]
    if module in CITIZENS and class_family(entry, BRIDGE):
        return True
    if module == "JarvisConnector":
        if entry == "config.yml":
            return True
        if planet and entry == package + "JarvisTranslator.class":
            return True
    return any(class_family(entry, package + family) for family in families)


def extract(module, built):
    entries = read_archive(built)
    _, package, families = MODULES[module]
    required = {package + family + ".class" for family in families}
    if module in CITIZENS:
        required.add(BRIDGE + ".class")
    if module == "JarvisConnector":
        required.update({package + "JarvisTranslator.class", "config.yml"})
    if missing := required - entries.keys():
        raise ValueError(f"{module} missing compiled entries: {sorted(missing)}")
    return write_archive({name: blob for name, blob in entries.items() if allowed(module, name, True)})


def add_citizens_order(descriptor):
    # Preserve the deployed descriptor and its version. Citizens must load first.
    entries = re.findall(rb"(?m)^softdepend:\s*\[([^\r\n\]]*)\][ \t]*\r?$", descriptor)
    if len(entries) != 1:
        raise ValueError("Expected one inline softdepend list")
    if b"Citizens" in {item.strip() for item in entries[0].split(b",")}:
        return descriptor
    return re.sub(rb"(?m)^(softdepend:[ \t]*\[)", rb"\1Citizens, ", descriptor, count=1)


def assemble(module, baseline, payload, expected_baseline, expected_payload, planet):
    if digest(baseline) != expected_baseline or digest(payload) != expected_payload:
        raise ValueError("Unexpected baseline or overlay digest")
    source = read_archive(baseline)
    delta = read_archive(payload)
    if not delta or any(not allowed(module, entry, True) for entry in delta):
        raise ValueError("Unexpected entry in overlay")
    selected = {name: blob for name, blob in delta.items() if allowed(module, name, planet)}
    previous = {name: blob for name, blob in source.items() if name not in selected}
    if module in CITIZENS:
        previous["plugin.yml"] = add_citizens_order(previous["plugin.yml"])
    return write_archive(previous | selected)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="action", required=True)
    pack = sub.add_parser("extract")
    pack.add_argument("build_root", type=Path)
    pack.add_argument("output", type=Path)
    pack.add_argument("source")
    apply = sub.add_parser("assemble")
    apply.add_argument("module", choices=MODULES)
    apply.add_argument("baseline", type=Path)
    apply.add_argument("artifacts", type=Path)
    apply.add_argument("baseline_sha")
    apply.add_argument("source")
    apply.add_argument("output", type=Path)
    apply.add_argument("--lobby", action="store_true")
    args = parser.parse_args()
    if not re.fullmatch(r"[a-f0-9]{40}", args.source):
        parser.error("Expected an exact Git source commit")
    if args.action == "extract":
        args.output.mkdir()
        checksums = {}
        for module, (filename, _, _) in MODULES.items():
            overlay = extract(module, (args.build_root / module / "build" / "libs" / filename).read_bytes())
            (args.output / (module + ".overlay.zip")).write_bytes(overlay)
            checksums[module] = digest(overlay)
        (args.output / "wild-update.json").write_text(json.dumps({
            "release": "The Wild Update — Beta 1.0.3.0", "source": args.source,
            "citizensSha256": CITIZENS_SHA, "overlays": checksums,
        }, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    else:
        manifest = json.loads((args.artifacts / "wild-update.json").read_text(encoding="utf-8"))
        if manifest["source"] != args.source or manifest["citizensSha256"] != CITIZENS_SHA:
            raise ValueError("Unexpected release source or Citizens dependency")
        content = assemble(args.module, args.baseline.read_bytes(),
                           (args.artifacts / (args.module + ".overlay.zip")).read_bytes(),
                           args.baseline_sha, manifest["overlays"][args.module], not args.lobby)
        with args.output.open("xb") as target:
            target.write(content)
        print(digest(content))


if __name__ == "__main__":
    main()
