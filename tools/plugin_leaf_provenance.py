"""Replace only the Jarvis native leaf listener with a hash-pinned provenance build."""
import argparse
from pathlib import Path
from plugin_wild_update import digest, read_archive, write_archive

ENTRY = "com/dunerealms/jarvis/NativeLeafDecay.class"

def assemble(baseline, baseline_sha, donor, donor_sha, output):
    old = baseline.read_bytes()
    supplied = donor.read_bytes()
    if digest(old) != baseline_sha or digest(supplied) != donor_sha:
        raise ValueError("Unexpected leaf listener inputs")
    baseline_entries = read_archive(old)
    candidate = supplied if donor.suffix == ".class" else read_archive(supplied)[ENTRY]
    if not candidate.startswith(b"\xca\xfe\xba\xbe"):
        raise ValueError("Invalid leaf listener bytecode")
    if candidate == baseline_entries[ENTRY]:
        raise ValueError("Expected updated placement-aware listener")
    baseline_entries[ENTRY] = candidate
    with output.open("xb") as stream:
        stream.write(write_archive(baseline_entries))
    print(digest(output.read_bytes()))

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("baseline_sha")
    parser.add_argument("donor", type=Path)
    parser.add_argument("donor_sha")
    parser.add_argument("output", type=Path)
    assemble(**vars(parser.parse_args()))
