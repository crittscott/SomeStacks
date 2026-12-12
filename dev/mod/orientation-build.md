<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — build orientation

`build-guide.md` describes the managed build for Minecraft 1.21.1. SomeStacks adds its own behavior through the root and module `mod.gradle` files; `gradle.properties` holds mod identity, integration versions, and deliberately retained metadata compatibility ranges.

## Dependencies and integration

Common compiles against NightConfig core and TOML. Fabric nests both with Loom's `include` (jar-in-jar); Forge-family loaders supply NightConfig. No additional configuration mod is required.

Fabric bundles Common Protection API as a nested library through `include`; users need no separate installation. Other claim integrations, including FTB Chunks, remain compile-only and unbundled; common compiles FTB Chunks' claim API against the `ftb-chunks-fabric` artifact (`modCompileOnly`, FTB maven), since FTB publishes no common artifact.

| Mod-owned dependency | Version |
| --- | --- |
| `night_config_version` | `3.6.7` |
| `common_protection_api_version` | `1.0.0` |
| `ftb_chunks_version` | `2101.1.21` |

## GameTests and resources

The root `configureSomeStacksLoader` hook registers `generateGameTestStructures`, which decodes `common/src/gametest/fixtures/somestacks_empty.nbt.b64` into each loader's generated GameTest resources, and adds `runClientGameTests` for the `/ssclienttest` smoke command. Each loader invokes that hook once from its `mod.gradle`. Fabric lists its test holders, including `SomeStacksGameTests`, which generates the shared catalog tests, and passes them through `modGameTestProperties` for dynamic protection-holder selection where present.

SomeStacks shares Java packages between common and its loader adapters. Forge-family development runs load both source sets through `loom.mods.main`; the hook removes common from `developmentForge`/`developmentNeoForge` to avoid loading its packages again in a separate Java module. Production artifacts retain the managed common transformation and bundling.

SomeStacks has no common access widener or common Mixin config. Its existing loader Mixin configs and metadata remain mod-owned. The 1.21.1 Forge hook also registers the server-policy migration Mixin before world configuration selection.

Fabric retains Loom's direct Mixin remapping (`useLegacyMixinAp = false`); its existing Mixin configs declare no refmap.

## Runtime compatibility

The root `mod.gradle` takes loader metadata ranges from the `mod_*_version_range` properties, retaining SomeStacks' existing supported runtime ranges. Exact build and platform pins are managed by modkit in `gradle/platform.properties`.
