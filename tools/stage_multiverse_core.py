"""Package the immutable official Multiverse-Core input for Lobby only."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import re
from urllib.request import Request, urlopen
import zipfile

ROOT = Path(__file__).resolve().parents[1]

def verify(data, pin):
    for kind in ("sha256", "sha512"):
        if hashlib.new(kind, data).hexdigest() != pin[kind]:
            raise ValueError("Unexpected official Multiverse checksum")
    with zipfile.ZipFile(io.BytesIO(data)) as jar:
        descriptor = jar.read("plugin.yml").decode()
    for key, value in (("name", "Multiverse-Core"), ("version", pin["version"])):
        if not re.search(r"^" + key + r":\s*['\"]?" + re.escape(value) + r"['\"]?\s*$", descriptor, re.M):
            raise ValueError("Unexpected Multiverse plugin identity")
    if pin["scope"] != ["lobby"] or pin["optionalModulesInstalled"]:
        raise ValueError("Only Core on Lobby is authorized")

def stage(output, source, supplied=None):
    if not re.fullmatch(r"[a-f0-9]{40}", source):
        raise ValueError("An exact source commit is required")
    pin_path = ROOT / "network/lobby/multiverse-core.json"
    pin = json.loads(pin_path.read_text())
    if supplied:
        data = supplied.read_bytes()
    else:
        request = Request(pin["url"], headers={"User-Agent": "DuneRealms-reviewed-build/1"})
        with urlopen(request, timeout=60) as response:
            data = response.read(8 * 1024 * 1024 + 1)
    verify(data, pin)
    output.mkdir(exist_ok=False)
    (output / pin["filename"]).write_bytes(data)
    (output / "config.yml").write_bytes((ROOT / "network/lobby/multiverse-config.yml").read_bytes())
    (output / "multiverse-core.json").write_bytes(pin_path.read_bytes())
    (output / "LICENSE-Multiverse-Core.md").write_bytes((ROOT / "network/lobby/multiverse-LICENSE.md").read_bytes())
    (output / "SOURCE_COMMIT").write_text(source + "\n")
    sums = [hashlib.sha256(p.read_bytes()).hexdigest() + "  " + p.name for p in sorted(output.iterdir())]
    (output / "SHA256SUMS").write_text("\n".join(sums) + "\n")

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("source")
    parser.add_argument("--supplied", type=Path)
    args = parser.parse_args()
    stage(args.output, args.source, args.supplied)
