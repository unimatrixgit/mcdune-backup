# DuneMenus presentation

Owner-supplied DuneMenus layouts, wired to the existing JARVIS public API. The Java presentation uses the installed MC GUI canvas transport. Bedrock uses native Floodgate forms from the same definitions. No demo backend, ChestCommands or additional confirmation intermediary is installed.

Build and deployment are exclusively through the canonical plugin CI workflow. Keep DunerealmsGUI.jar (NPC/backend services and canvas transport), DuneNPC.jar, and jarvistranslator.jar. DuneMenus.jar contains the supplied presentation definitions and adapter. Do not run the historical installer that removes DunerealmsGUI.

`/dm` and the existing GUI commands open the replacement. Existing NPC contact/service callbacks are presented through ServiceMenu, preserving their permissions, quotes and revisions. `/sellall`, administration commands and scoreboard controls stay with their original handlers.

The source ZIP and its SHA-256 are recorded in REFERENCE.md. Previews are reference artwork, not evidence of a deployed or pixel-identical screen. Runtime rendering and every callback family must be verified before deployment is reported complete.
