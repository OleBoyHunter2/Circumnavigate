<font size = "4">**Say farewell to immersion-breaking world borders, and greetings to wrapped worlds! This mod visually and functionally tiles a finite world so that you can walk across from one border to the other.**</font>
<br>

<ins>**Please note this is an ALPHA. No stable or expected functionality or future support is guaranteed.**</ins>

##  Tutorial:<br>
Watch [this video](https://www.youtube.com/watch?v=bmkUSeLEE7Y) or read the [wiki](https://github.com/FamroFexl/Circumnavigate/wiki) for setup information.

## Updates:
**Current Functionality:**
- Wrapped chunk sending and loading
- World wrapping settings GUI
- Wrapped block destruction/placement
- Wrapped player positioning (for proper block collision and interaction distance)
- Entity Handling (teleportation, hitboxes, spawning, riding)
- Vanilla client support
- Redstone/block update handling (redstone, explosions, light updates, fluids, pistons)
- Stopping over-bounds chunk generation and storage
- Proper nether limits and portal handling
- Overworld wrapped world generation
- Nether wrapped world generation
- Multiplayer-safe runtime wrapping commands

**Future Updates (🔴 Alpha):** (not exclusive)
- Entity handling (pathing)
- Wrapped structure and feature generation

**Future Updates (🟠 Beta/ 🟢 Release):**
- Wrapped coordinate support in commands?
- Wrapped chunk shifting? 
- Map item support? 
- Curvature shader? 
- Developer API? 
- Datapack coordinate wrapping?

## Minecraft 26.3 port

This tree is a port of Circumnavigate to **Minecraft 26.3** (Fabric). All game code, assets and behavior still belong to the original authors (Famro Fexl, Skidam) and remain under **AGPL-3.0-only**; see [LICENSE](LICENSE).

**Toolchain**

| Component | Version |
| --- | --- |
| Minecraft | 26.3 |
| Fabric Loader | 0.20.1 |
| Fabric API | 0.166.2+26.3 |
| Java | 25 |
| Gradle / Loom | Gradle 9.x / Loom 1.19 |

**Building and running**

```powershell
.\gradlew build          # compile, validate the access widener, and produce the jar
.\gradlew runServer      # dedicated server smoke test (needs run/eula.txt)
.\gradlew runClient      # development client
```

The jar is written to `build/libs/`.

**Multiplayer commands**

Wrapping can be inspected and changed on a running server without restarting it. The commands require gamemaster permission (level 2) and are available as both `/circumnavigate` and `/circ`:

| Command | Description |
| --- | --- |
| `/circ info [dimension]` | Show the wrapping settings of a dimension. |
| `/circ list` | Show every dimension and whether it is wrapped. |
| `/circ set <dimension> <xMin> <xMax> <zMin> <zMax> [axis] [shift] [wrappedWorldGen]` | Set the chunk bounds (and optionally the shift and wrapped world generation). |
| `/circ bounds <dimension> <min> <max>` | Set square X/Z bounds. |
| `/circ shift <dimension> <X\|Z> <amount>` | Change the world shift. |
| `/circ wrappedworldgen <dimension> <true\|false>` | Toggle wrapped world generation. |
| `/circ preset <name>` | Apply a preset to the overworld and nether. |
| `/circ disable <dimension>` | Disable wrapping for a dimension. |
| `/circ save` | Write the settings to `level.dat`. |

Changes are pushed to every connected client immediately: the server sends the new transformer, forgets the old chunk copies, wraps players and entities that fell outside the new bounds, and rebuilds the chunk tracking views. Settings are also saved automatically after each change.

**Port notes**

- Minecraft 26.x ships unobfuscated, so the project uses official (Mojang) names everywhere and no longer remaps: there are no `mappings` in `build.gradle` and mixins target official names (intermediary names such as `method_45492` are invalid).
- `circumnavigate.accesswidener` was rewritten for 26.3 and includes the protected `NoiseStack` layer array used by wrapped world generation; `validateAccessWidener` passes.
- GUI code is ported to the 26.3 rendering API (`GuiGraphicsExtractor`, `extractRenderState`/`extractMenuBackground`, `RenderPipelines.GUI_TEXTURED`, `InputWithModifiers`).
- Networking builds 26.3 packet records directly instead of re-encoding buffers, and uses `ChannelFutureListener` in place of the removed `PacketSendListener`.
- Explosions are handled on `ServerExplosion` (`Explosion` is now an interface), and minecart rail movement is wrapped in `OldMinecartBehavior`/`NewMinecartBehavior`.

**Verification (2026-12-01)**

- `.\gradlew build` succeeds and `validateAccessWidener` passes; the jars are written to `build/libs/`.
- Dedicated server smoke test (wrapping enabled) reaches `Done (...)! For help, type "help"`, force-generates the whole 64-chunk (128×128 block) domain, saves the overworld, nether and end, and stops cleanly.
- Seam check on that freshly generated world: boundary height deltas (X: mean 1.10, p95 5, max 24 blocks; Z: mean 1.61, p95 8, max 14) are statistically comparable to interior deltas (mean 0.77/0.79, p95 4, max 43/46), i.e. there is no cliff at the wrap.
- `.\gradlew runClient` reaches the main menu and joins a singleplayer world via `--quickPlaySingleplayer`; the `ClientLevel`, `SectionOcclusionGraph`, chunk-tracking, debug HUD and debug-renderer mixins all apply without errors, including a `-Denv=dev` run. The F3 wrapping entry sorts directly after the player-position block, matching upstream's insertion point.
- A wrapping-enabled test world (8×8 chunk domain with the spawn next to the +X seam) loads on both sides: `WrappingSettings` are read from `level.dat`, written back on shutdown, and `DimensionTransformer` wraps/unwraps positions across the seam as expected.

**Parity with upstream 1.21.1**

| Upstream feature | 26.3 port |
| --- | --- |
| Wrapped chunk sending/loading/tracking | `chunk.*`, `propagators.*`, packet mixins |
| Wrapped block/entity/redstone/light/fluid/piston updates | `block.*`, `entity.*`, `light.*`, `gameevent.*` |
| Wrapping settings GUI, persistence and networking | client screens, `worldInit.*`, `DimensionWrappingPayload` |
| Overworld/nether/end wrapped world generation | `processing.worldgen.WrappedWorldgen` + worldgen mixins |
| Badlands pillars / frozen-ocean surface extension | `worldgen.MaterialSystemMixin` |
| Dev mode + hidden debug data (pathfinding, structures, neighbour updates) | `debug.SharedConstantsMixin`, `debug.ServerDebugSubscribersMixin` + client debug subscriptions |
| F6 extra debug renderers | `client.storage.DebugVariables`, `KeyboardHandlerMixin`, `DebugRendererMixin` |
| F3 wrapping lines | `WrappingDebugEntry` + `DebugScreenEntriesMixin` (id sorts directly after the player-position entry) |
| Wrap-bound chunk-border gizmos | `ChunkBorderRendererMixin` |
| Iris `dimensionBounds` uniform | `CommonUniformsMixin` (compile-only, gated on Iris) |

**World generation notes**

- In 26.3 `NoiseStack` is the single choke point for density, biome, surface-rule and feature noise, so wrapped sampling is applied there (including the `Perlin`/`SmearedPerlin` fast paths), in `SimplexNoise`, and in the compiled density samplers (`NoiseFunction.*Sampler`, `ShiftNoiseFunction.ShiftB`).
- The horizontal octave scale (and horizontal `shift_x`/`shift_z`) is intentionally discarded so the torus angle always maps to the true block coordinate; only Y keeps its scale. This mirrors upstream's 1.21.1 behaviour.
- Each noise instance derives a stable seed from its permutation table and offsets instead of consuming an extra `RandomSource` value. Worlds are reproducible across restarts and vanilla's seed stream is untouched, but noise seeds are not bit-identical to upstream 1.21.1.
- `SimplexNoise.get(DDD)` uses `z` for the torus angle and `y` for the vertical axis. This fixes an upstream 1.21.1 branch that used `y` for both; the horizontal seam behaviour is the same.

**Obsolete upstream sources**

`unported/` keeps the original 1.21.1 sources for reference. The following are intentionally not compiled because 26.3 replaced the hooks they targeted:

- `mixin-debug/DebugPacketsMixin`, `PathMixin`, `ServerLevelMixin`: replaced by 26.3 debug subscriptions (`DebugSubscriptions.ENTITY_PATHS`, `NEIGHBOR_UPDATES`, `STRUCTURES`) and `PathFinder#setCaptureDebug`.
- `mixin-worldgen/BlendedNoiseMixin`, `NormalNoiseMixin`, `PerlinNoiseMixin`, `ImprovedNoiseMixin`, `PerlinSimplexNoiseMixin` and the `DensityFunction*` mixins: replaced by the `NoiseStack`, `SimplexNoise` and `NoiseFunction.Sampler` hooks. `ImprovedNoise` and `PerlinSimplexNoise` no longer exist in 26.3, and `NormalNoise` is now only a parameter holder.
- `client-debug/DebugScreenOverlayMixin`: replaced by the `DebugScreenEntries`-based `WrappingDebugEntry`.
- `client-debug/DebugRendererMixin` and `KeyboardHandlerMixin`: ported, re-expressed against 26.3's renderer list and `KeyEvent` API.

**Iris**

Iris compatibility is compiled against Iris `1.11.7+mc26.3` (`compileOnly`, never bundled) and is only applied when Iris is loaded. It registers the chunk-space `dimensionBounds` uniform used by the bundled `Circumnavigate Curvature Shader`. It has not been runtime-tested with Iris installed in this environment.

**Lithium**

`fabric.mod.json` declares `lithium:options` overrides that turn off ten Lithium optimizations. They replace code Circumnavigate hooks, or read chunks directly with unwrapped coordinates, so they would crash or ignore the seam. `world.game_events.dispatch` is the one that crashed on world load. The rest of Lithium stays enabled, and players do not need to edit `lithium.properties`. When updating Lithium, recheck this list against `lithium-fabric-mixin-config.md` in its jar.

**C2ME and ScalableLux**

Both are supported through mixins in `compat.mixins.json`, which only apply when the mod is loaded, and were tested with C2ME `0.4.2-alpha.0.126+26.3` and ScalableLux `0.3.0-alpha.0.7+26.3`.

- C2ME loads the chunks around a player itself. `c2me.PlayerNoTickLoaderMixin` makes it load those across the world bounds. Its native noise replaces the noise classes wrapped world generation hooks, so `c2me:incompatibleConfig` in `fabric.mod.json` turns that one option off.
- ScalableLux replaces the light engines. `scalablelux.StarLightEngineMixin` gives it the chunks across the world bounds, and `scalablelux.SchedulingUtilMixin` locks them for its worker threads.

**Other mods**

- Hooks use `@WrapOperation` instead of `@Redirect`, as only one mod can redirect a call. Keep it that way: both Lithium and Create: Steam 'n' Rails redirect calls Circumnavigate needs.
- Past the world bounds, the client and the server use different coordinates. `PacketTransformer` translates vanilla packets and `ModdedPackets` those of other mods, if they are records with a position. When updating Minecraft, check for new packets with a position: one that is missing makes things vanish for players who crossed the bounds.
