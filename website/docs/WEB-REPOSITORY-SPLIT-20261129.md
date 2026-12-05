# Website repository split and item-card correction

The owner authorised `unimatrix/web` for the website and `unimatrix/plugins`
for Minecraft code, packs and game-server deployment. This change removes
the latter sources, world archives and plugin build tooling from the current
website tree. Existing Git history is retained.

The cookbook previously read plugin and network source directories. Its required
inputs are now website-owned under `website/data/cookbook`. A regression fixture
checks all 32 published recipes and the exact bytes of all 16 emitted icons.
The input manifest records provenance and hashes. Item-design export utilities
used by the website's tests move into `website/scripts`.

The shared My Account menu now exposes the existing DuneForge workspace at
`https://cp.dunerealms.com/#forge/git-workspace`. The shared footer opens the root
DuneGit register, so it no longer sends users to the retired combined-repo URL.

## Custom-item investigation

The public Exchange response was inspected on 29 November 2026. Listing 9,
Paul's Chopper, was a J.A.R.V.I.S. HQ listing without quality, MK or native
metadata in its public response. Listings for cobblestone and the memorial bone
already carried those fields. The card was rendering the response it received.

The retained native connector handles two formats: compressed Bukkit item NBT
and an `HQ1` HMAC-signed item-design envelope. The website only supported the
first. The new HQ reader verifies the existing game-link credential, validates
the registered template and material, and carries the saved name, grade, mark,
lore and enchantments through both the signed-in and public Exchange paths.
It never issues an item or changes a stored listing. Invalid signatures,
templates and material mismatches fail closed. Serialized payloads, signatures
and credentials are not included in public responses. Existing native item
grades are preserved rather than inferred from material names.

## Verification and release status

- Local production build passed with 2,534 embedded assets.
- Twenty-eight targeted checks passed, including signed HQ presentation,
  public/private boundaries, cookbook equality, navigation, exports and CI policy.
- The first complete local suite encountered denied loopback connections;
  its failed publication/proxy checks passed when rerun with loopback access
  (10 passed, 4 platform skips). The complete unrestricted rerun finished:
  1,846 tests, 1,840 passed, 6 skipped, zero failures.
- Linux deployment tests require `fcntl`; native Windows cannot run them.
  Linux CI run 909 (API run970, job983) passed for code commit
  `207002b48ae0820d0d20ed7ab4f6650054c00409`, including build, website tests
  and deployment policy. Review-branch artifact upload/deployment were skipped
  as required by the main-only publication guard.
- This document records source/build work. It does not claim a live deployment.

No SSH changes were made for this batch. The owner authorises SSH only for the
designated coordinating web/scope chat to resolve blockers. Any later alteration
must be committed in source or deployment configuration with verification.
