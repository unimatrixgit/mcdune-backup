"""Add authenticated proxy pack readiness without replacing retained menu code."""
import argparse
import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory

from plugin_wild_update import digest, read_archive, write_archive

GUI = "com/dunerealms/gui/"
PATCHED = [GUI + name + ".class" for name in ("MCGUIMenus", "MenuPackPolicy", "MenuPackReadiness")]
NEW = [
    GUI + "ProxyMenuPack.class",
    GUI + "ProxyMenuPack$Challenge.class",
    "com/dunerealms/pack/PackSessionProof.class",
]


def assemble(baseline, baseline_sha, donor, donor_sha, output, classpath):
    existing = baseline.read_bytes()
    compiled = donor.read_bytes()
    if digest(existing) != baseline_sha or digest(compiled) != donor_sha:
        raise ValueError("Unexpected baseline or donor checksum")
    retained = read_archive(existing)
    source = read_archive(compiled)
    if any(entry in retained for entry in NEW):
        raise ValueError("The reviewed baseline already contains a pack session implementation")
    java_home = os.environ.get("JAVA_HOME")
    executable = "java.exe" if os.name == "nt" else "java"
    java = str(Path(java_home) / "bin" / executable) if java_home else executable
    helper = Path(__file__).with_name("NetworkPackMenuMerge.java")
    with TemporaryDirectory() as temporary:
        temp = Path(temporary)
        for index, entry in enumerate(PATCHED):
            old, new, merged = (temp / f"{index}-{name}.class" for name in ("retained", "donor", "merged"))
            old.write_bytes(retained[entry])
            new.write_bytes(source[entry])
            subprocess.run([java, "--class-path", classpath, str(helper), str(old), str(new), str(merged)], check=True)
            retained[entry] = merged.read_bytes()
    for entry in NEW:
        retained[entry] = source[entry]
    with output.open("xb") as candidate:
        candidate.write(write_archive(retained))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("baseline_sha")
    parser.add_argument("donor", type=Path)
    parser.add_argument("donor_sha")
    parser.add_argument("output", type=Path)
    parser.add_argument("classpath", help="ASM core and tree JARs")
    assemble(**vars(parser.parse_args()))
