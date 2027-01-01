# DuneReload (staged)

Install once during a normal backend restart. The default configuration has no active layer.
Run from the console or grant dunerealms.reload to trusted operators only.

1. Publish an immutable, CI-built additive ZIP and put its URL, SHA-256 and SHA-1 in the candidate section of config.yml. Preserve active and previous. The example is the emerald splitter pack. Avoid offering the same assets from two plugins.
2. Run /dunereload apply on the intended backend. The plugin checks the approved HTTPS host, source-bound path, both hashes and archive structure off-thread before offering the layer. Check client status in logs. Clients can decline.
3. Use /dunereload status to inspect state, /dunereload refresh to repeat the offer or /dunereload rollback to restore the previous layer. A first rollback removes this layer only.
4. For settings, register a main-thread callback via register(plugin, runnable) and use /dunereload settings <plugin>. Each participating plugin must parse and validate first, then swap its own settings safely. No adapters are installed yet.

No JAR unloading, proxy pin changes, player-data writes or whole-server reloads. New Java code still requires a protected restart. Test on a standalone server before deployment, including declined downloads, reconnects and rollback.
