# Native Ender Chest and Shulker Shell loot

The pack changes only the two named vanilla loot tables. Normal survival mining
with the required tool returns one Ender Chest without requiring Silk Touch;
native creative/protection checks still own block breaking. Registered custom
DuneChest storage retains its separate existing handler and original item data.
Each shulker drops two shells. No quest, account, XP or money state is changed.

Target: the retained Paper 26.2.135 data format 107.1. The source definitions were
exercised on that exact native runtime in a disposable world. Future Paper
upgrades require their own pack compatibility and native loot checks.

Install one copy in each backend's actual primary `level-name` world datapacks
directory. It governs that server's dimensions through the shared loot manager.
Before installation, inspect every enabled pack and any plugin handlers for
conflicting overrides. Preserve existing packs and their priorities.

Activate only at an approved clean server restart. Do **not** use Bukkit reload
or `minecraft:reload` on the current production stack: the latter replaces the
native RecipeManager, while retained JARVIS recipe/origin registrations listen
to ServerLoadEvent. A successful vanilla-only loot reload is insufficient proof
that the network's custom recipes survive.

Verify exact canonical source/checksums, pack discovery/enabled state, clean
startup, and preservation of the retained recipes and unrelated files. Do not
spawn live test items or perform real banking/quest transactions as a check.
