<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — code orientation

## Project shape

Java 21; Minecraft 1.21.8 on Fabric, Forge, and NeoForge; package `com.github.crittscott.somestacks`, id `somestacks`.

`common` folds into each loader JAR. Entry points are `SomeStacks<Loader>`; other loader classes `<Loader><Job>`. `PlatformServices.Backend` supplies paths, versions, networking and edit authority; loaders own gesture/automation adapters. `CommonRegistry` supplies identifiers/lookups.

Three blocks; no block items, menus, or recipes. `ShapedStackBlock`: Singles/Bar use content-shaped targeting/outlines/collision, full-block interaction, and empty visual shapes.

| Block | Block entity | Local storage |
| --- | --- | --- |
| `storage_stack_block` | `stack_be` | 27 item stacks |
| `singles_stack_block` | `singles_stack_be` | 64 single items in a 4 x 4 x 4 grid |
| `bar_stack_block` | `bar_stack_be` | 64 single items in eight alternating layers |

## Code map

| Area | Responsibility |
| --- | --- |
| `StackBlock`, `ShapedStackBlock`, `block/*StackBlock` | State, use, shapes, removal, comparators, publication |
| `StackBlockEntity`, `block/*StackBE` | Inventory, NBT, sync, lighting, batching, shapes, runs |
| `StackRun`, `StoragePile`, `SinglesColumn`, `BarColumn` | Runs, slots, growth, cleanup |
| `StackItemStorage`, `SlotAccess` | Mutable local storage and read-only slot view |
| `CubeGrid`, `util/*CubeIdx`, `ViewRay` | Grid coordinates, ray selection, geometry, support and seams |
| `ServerConfig`, `TomlPolicyFile`, `ServerConfigMigration`, loader config adapters | Policy, its `Setting` table, persistence, JSON migration |
| `WorldEdits`, `EditAuthority` | World edits, actor authority, neighbor protection |
| `StackInteractions`, `ServerGestureState`, `StackGesture` | Block-use interpretation, gesture intent and state |
| `renderconfig/*` | Render override types, validation, and codecs |
| `client/*` | Rendering, profiles, measurement, textures, gestures, commands |
| `SomeStacksServer`, `SsCommand`, `RenderGalleryGenerator` | Lifecycle, policy publication and logging, administration, galleries |

## Loader integration

| Concern | Forge | NeoForge | Fabric |
| --- | --- | --- | --- |
| Metadata, entry | `META-INF/mods.toml`, `SomeStacksForge` | `META-INF/neoforge.mods.toml`, `SomeStacksNeoForge` | `fabric.mod.json`, mixin config, `SomeStacksFabric`, client `FabricClientSetup` |
| Networking | versioned `SimpleChannel` | versioned payload registrar | payload registry, configuration-phase `ProtocolPkt` marker |
| Gestures | interaction/input events | interaction/input events | callbacks plus air-click mixin |
| Automation | whole-run `IItemHandler` on `ForgeStackBlockEntities` (own `LazyOptional`) | whole-run `IItemHandler` via capabilities | Transfer API `Storage<ItemVariant>` on `FabricStackBlockEntities` |
| Edit protection | vanilla, place/break events | vanilla, place/break events | vanilla, Common Protection API, break callbacks |

Forge uses EventBus 7 (`BusGroup`). Client: `<Loader>ClientSetup` registers renderers, key, and reload listeners (NeoForge through `AddClientReloadListenersEvent`; Fabric's is the client entrypoint); `<Loader>ClientEvents`: gestures, client commands, join/leave/stop to `SomeStacksClient`; `<Loader>ClientNetworking`: gesture sender, policy receive, Fabric handshake.

## Runtime and movement model

Block entities own local slots; server-only `StackRun` owns resolution, slots, headroom, publication and comparators. Concrete runs own movement; members share one per-tick resolved run until structural edits.

`StackBlock` owns lifecycle, comparators, settlement hooks. Block entities do not tick; mutations batch client, light, comparator and settlement work. Run signals come from per-slot fill fractions cached on mutation/load. `preRemoveSideEffects` drops contents and cascades; block removal hooks then repair surviving runs.

- `StoragePile` is a flat inventory from the base up. Settlement groups exact identities, sorts by `SortKey`, restores legal stack sizes, writes only changed slots, packs down, and removes unneeded top blocks unless permanent or protected.
- `SinglesColumn` is positional. Extraction shifts one visual column down across rotation-aware seams, transports item rotation, preserves unrelated gaps, and does not collapse above a broken block.
- `BarColumn` is positional and overlap-supported. Player extraction and block removal cascade; automation extraction moves the top bar into the gap instead.

Persistence uses `ValueInput`/`ValueOutput` and registry-aware `ItemStack.CODEC`; `StackDataMigration.readTag` preserves raw types at the boundary. All types save `DataVersion` and `Items`; Storage adds `Permanent`, and Singles adds `CubeRotations`. `saveClientStackData` writes the data disk and update tags share; `saveStackData` adds disk-only data. Layout rotation is the outer block's `horizontal_facing`; Singles item rotation is block-entity data. Update tags omit `Permanent`, set-aside data, container contents, and book pages.

`StackDataMigration` upgrades saved items through DataFixerUpper; absent `DataVersion` means 1.21.1 (3955), and legacy `Rotation` becomes block state. Unreadable, slotless, and non-compound entries persist in `SetAside` and retry each load; `WorldEdits.removeChecked` never removes a block holding them. Over-cap Storage entries split into free slots, then `SetAside`. `ServerConfigMigration` converts world JSON policy to TOML on Fabric and logs custom `compatibility.ingots` entries. Client updates are decoded once and need current format, unique slots, valid rotations, no server-only fields; rejection changes nothing, warns once. Validation precedes inherited component loading: a Fabric client mixin guards `loadWithComponents`, and registered Forge/NeoForge subclasses override native update hooks. Permanence belongs to the base; item rotation travels with Singles.

## Admission, automation, and edits

Storage accepts ordinary nonempty items; Bar accepts the reloadable `somestacks:ingots` item tag; Singles accepts allowed non-Bar items. `disable_mods` covers gestures and automation, `disable_items` only player deposits; galleries skip both. Settlement never reapplies admission.

Loader-native views adapt `StackRun` and span the run plus one headroom block while growth is allowed. Storage holds min(64, item limit); Singles/Bar hold one. Forge/NeoForge wrap `RunItemHandlerBase` in `ForgeRunItemHandler`/`NeoForgeRunItemHandler`; Fabric's `FabricStackBlockEntities.Storage/Singles/Bar` each hold a `FabricRunItemStorage`. Fabric run views share the bottom block's ledger, judge support on staged contents via `acceptsAt`, and on outer commit apply removals, then additions by ascending slot. A staged Singles/Bar extraction blocks insertion and needs no other pending change. `StackRun` refuses reentrant automation edits and keeps a refused automation growth for the tick.

`WorldEdits.mayPlace` is the one placement and growth gate (build height, replaceability, the actor's `mayUseItemAt`, border, spawn, loader authority); `placeChecked` adds obstruction. Automation uses `[SomeStacks]`. Player cleanup, including collapse or trimming a player's break causes, retains the player; deferred Storage settlement for automated or mixed causes uses automation. Forge caches a packet-dropping `SyntheticPlayer` per dimension; NeoForge uses its fake-player factory and Fabric uses Fabric API's `FakePlayer`. Forge/NeoForge fire place events against snapshots and restore denied state; removal fires break events. Fabric queries Common Protection API for placement, neighbor use, and removal around break callbacks. Removal applies vanilla game-mode restrictions first. Outer edits emit `BLOCK_PLACE`/`BLOCK_DESTROY`; player content and rotation edits emit `BLOCK_CHANGE` while the stack survives.

## Player interaction and networking

`StackGesture` classifies main-hand intent for both sides: permanence, block rotation, item rotation, deposit/placement, then extraction; the server picks cells and destinations. Hooks call `ClientGestures.airClick`/`blockClick`. Forge/NeoForge take block clicks at `LOWEST` with canceled ones (Forge syncs state at `HIGHEST`); Fabric syncs early. Claims (cancel, Fabric `SUCCESS`) keep use packets. A payload sends mode (stable id) and modifier when changed; a held-item air cycle also carries a one-shot `airUseClaimed` that Forge/NeoForge `RightClickItem` listeners consume to cancel item use; published policy moves a disabled mode on.

The only play-phase server-to-client payload is one bounded `ConfigSyncPkt` snapshot (protocol 7; per list 256 unique namespaces of up to 256 characters), sent only when it changes. `ClientServerSettings` publishes it immutably. `/ss item` and `/ss write` act locally.

`StackBlock.useItemOn`/`useWithoutItem` take unsneaking clicks (Forge/NeoForge deny the held item's use, `onItemUseFirst` too; a claimed gesture another listener denied is consumed without acting); hooks send sneaking gestures and neighbors to `handleUnroutedClick`. `StackInteractions` validates hand, spectator, item, support, enablement, height, obstruction, authority, and build permission for rotation and permanence. Placement resolves replaceable targets through `BlockPlaceContext`; placement plus first deposit is atomic and fires `PLACED_BLOCK`. A top-face deposit a stack refuses goes into a Singles/Bar Stack above it before placement is tried. Unhandled uses pass; plain extraction is consumed. Rotation reads are pure; edits set native facing, inherited before Storage placement.

Neighbor deposits consult Forge/NeoForge right-click events or Fabric Common Protection API, without recursion.

## Configuration and presentation

`ServerConfig` publishes immutable policy. Forge/NeoForge use native SERVER configs; TOML overrides live in `<world>/serverconfig/`; specs and `TomlPolicyFile` (Fabric) build from `ServerConfig.Setting`. `/ss deny`/`gen` save through the backend; an unsaved edit (`ServerConfig.ListEdit`) warns in log and command. `/ss reload` and native config events (`onConfigFileChanged`) share one refresh resyncing only changed client settings, and command trees on gallery access changes; an unreadable file keeps current policy (defaults at start), naming the file once. `SsCommand.selectNamespaces` serves galleries and `/ss write`.

`GridStackBER` renders Storage/Singles through `CubeGrid` and `CubeRenderHelper`; Bar uses resource-defined cuboids and tints (`BarTextureStore`, a `SimpleJsonResourceReloadListener`); its contents drop regardless of block drops and scatter like a chest's. Profiles: user, resource pack, then measurement. `ItemCapture` records baked quads, tints, bounds. Each distinct stack (item, components, count) prepares its model or 2-D plates once in a bounded LRU until eviction or reload, so time-dependent models freeze; a throwing 2-D capture draws `stack_cube_error`. Bar caches cuboids, UVs, and tints on the entity until content changes or resources reload. `/ss write changed` keeps malformed entries and refuses an unreadable file. `measured_cache.json` is keyed by format version, resource packs, and owning-mod versions. Resources target pack format 63.


## GameTests

`somestacks_gametest` is excluded from `build`. Shared checks in `common/src/gametest` apply policy in memory, click through vanilla block use, and reach automation through `GameTestScaffold.Automation`. `GameTestCatalog` lists each shared test once (name, loaders, call); each loader's `SomeStacksGameTests` registers it into the test-function registry with that loader's `*GameTestSupport.HOOKS`. Test instances (structure, timeout, environment) are `data/somestacks/test_instance/<name>.json`, in common for tests on every loader, in Forge/NeoForge for theirs. Fabric-only tests (Transfer API, Common Protection API, TOML backend, protocol refusal, air-gesture predicate) stay `@GameTest` methods of `fabric-gametest` entrypoints; Forge's automation-actor test and `UseFirstGameTests` register beside the catalog. Catalog checks that save the native config run in their own `config_*` environments. Data format 80. `/ssclienttest` (aim at a stack; release Shift/V) checks profile layers, commands, Bar caching, client update ingress.

Fabric GameTests install a Common Protection API provider.
