# Circumnavigate 0.7.2+26.3 — push report

Version bumped 0.7 → 0.7.2 (`gradle.properties`, `CHANGELOG.md`).
Tested on Minecraft 26.3 / Fabric Loader 0.20.1 with the full "Fabulously Optimized" pack (Lithium, C2ME, ScalableLux, Create, Steam 'n' Rails, Sodium, Iris, ModernFix) and with Circumnavigate alone.

## New features
- **C2ME support** — no-tick view distance now loads the correct wrapped chunks near the seam; incompatible native-acceleration option disabled automatically.
- **ScalableLux support** — light engine cache/scheduling are wrapped-aware (only active on wrapped worlds ≥ 5 chunks wide).
- **Absolute coordinates** — F3 (position, block, chunk, looking-at) and F3+C show true world coordinates however many laps you've made; client-side position is shown as an extra line.
- **Other mods past the bounds** — Create contraptions, value-settings, custom payloads and spawn packets are transformed automatically (reflective record transform), no per-mod code.
- **Light crosses the seam** — block and sky light propagate over the world bounds; no sky-light leaks into caves beside it.
- **Cross-seam explosions** — damage, knockback and exposure work across the bounds.
- **Cross-seam entity pushing**, compasses point to the nearest copy of their target, display-entity offsets preserved.
- New packet coverage for 26.3: entity position sync, minecarts, transient blocks (falling blocks), waypoints, teleport acceptance, pick-block, test-block packets.

## Bugs fixed
- Crash on world load with **Lithium** (`@Redirect` conflict in GameEventDispatcher) — conflicting Lithium options disabled via `lithium:options`.
- **Steam 'n' Rails** crash (`broadcast_X` redirector conflict) — every `@Redirect` converted to MixinExtras `@WrapOperation`, so other mods can coexist.
- "Trying to schedule tick in not loaded position" errors (neighbour shape updates across bounds; 26.3 moved the position argument).
- Coordinates staying relative after crossing the world bounds.
- Momentum/flying bug after crossing the bounds (teleport/position-packet client-position desync).
- TNT, mobs, items, boats, minecarts vanishing for players who crossed the bounds.
- World disappearing after riding a vehicle for half a world; chunks missing after long teleports; respawn/death position desync.
- Swapped unwrap in explosion position/eye calculation; wrong-axis bound check in `splitAcrossBounds`.
- Thread-safety: chunk-map transformer is now a `ThreadLocal`; worldgen guard cache is immutable.

## Known issues (not fixed in this push)
- **Invisible wall at the world bound in existing saves** — the server collides with terrain in out-of-bounds "phantom" chunks left by earlier builds, rubber-banding the player at x = -512 and leaving ghost blocks after TNT there. Cause not yet confirmed; investigating block-collision chunk lookup.
- Structures don't wrap across the seam (upstream limitation).
- Existing chunks keep their old light until relit.
