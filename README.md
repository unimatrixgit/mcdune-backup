# DuneRealms plugins

This repository owns the first-party Minecraft plugins, their shared source, resource packs and build/test tooling. Website development lives in `unimatrix/web`.

## Build

Use Java 21 and Gradle 9.2.1. Build each module with `gradle -p MODULE test jar`. The Forgejo plugin workflow builds DuneEss, DuneLobby, DuneNPC, DuneRealms-minecraft-only, DuneRealmsGUI, DuneTerrain and JarvisConnector from one recorded commit.

`DuneRealmsGUI` retains the existing JARVIS-backed actions. The DuneMenus design is presentation only. DuneNPC remains the NPC/gameplay backend. ChestCommands is not required or bundled.

The gameplay pack builder overlays reviewed item-card, currency and Spy Module assets onto the SHA-1-pinned working GUI pack. It validates all glyph mappings and final ZIP contents and refuses to overwrite existing artwork. Build artifacts include source revision, JARs, resource-pack ZIP, manifest and SHA-256 checksums. Artifact creation is not deployment.

`network/` contains only retained plugin resource/build inputs. Historical website, world archives, server installation scripts and unrelated work logs are excluded.