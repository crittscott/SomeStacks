<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — build orientation

`build-guide.md` describes the managed build for Minecraft 1.21.11. SomeStacks adds its own behavior through the root and module `mod.gradle` files; `gradle.properties` holds mod identity, integration versions, and deliberately retained metadata compatibility ranges.

## Dependencies and integration

Common compiles against NightConfig core and TOML. Fabric nests both with Loom's `include` (jar-in-jar); Forge-family loaders supply NightConfig. No additional configuration mod is required.

Fabric bundles Common Protection API as a nested library through `include`; users need no separate installation. Its existing metadata and test registration are retained. Any other claim integrations declared by the checkout remain compile-only and unbundled.

| Mod-owned dependency | Version |
| --- | --- |
| `night_config_version` | `3.6.7` |
| `common_protection_api_version` | `1.0.0` |

## GameTests and resources

The root `configureSomeStacksLoader` hook registers `generateGameTestStructures`, which decodes `common/src/gametest/fixtures/somestacks_empty.nbt.b64` into each loader's generated GameTest resources, and adds `runClientGameTests` for the `/ssclienttest` smoke command. Each loader invokes that hook once from its `mod.gradle`. Every GameTest is a vanilla test function registered by the loader's GameTest mod (`somestacks_gametest`) plus a vanilla `test_instance` JSON carrying its structure, timeout and environment: in `common/src/gametest/resources` when every loader runs it the same way, otherwise in the loader's own GameTest resources. The fabric GameTest metadata declares a `main` entrypoint rather than `fabric-gametest` holders; the mod defines no `modGameTestProperties`.

SomeStacks shares Java packages between common and its loader adapters. Forge-family development runs load both source sets through `loom.mods.main`; the hook removes common from `developmentForge`/`developmentNeoForge` to avoid loading its packages again in a separate Java module. Production artifacts retain the managed common transformation and bundling.

SomeStacks has no common access widener or common Mixin config. Its existing loader Mixin configs and metadata remain mod-owned.

The mod also declares compile-only JSR 305 because its sources retain `javax.annotation.Nullable`; this is additional to the managed platform annotation dependency.

Fabric retains Loom's direct Mixin remapping (`useLegacyMixinAp = false`); its existing Mixin configs declare no refmap.

## Runtime compatibility

The root `mod.gradle` takes loader metadata ranges from the `mod_*_version_range` properties, retaining SomeStacks' existing supported runtime ranges. Exact build and platform pins are managed by modkit in `gradle/platform.properties`.
