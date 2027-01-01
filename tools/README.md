# Website staging compatibility

This directory contains no plugin or game-server tooling. It keeps the existing
installed website staging command (`git archive COMMIT website tools`) compatible
while the website-only staging script is rolled out. Current source builds need
only `website/`; editor export utilities live in `website/scripts/`.
