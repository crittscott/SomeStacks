<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — code orientation

## Project shape

Java 21; Minecraft 1.21.4 on Fabric, Forge, and NeoForge; package `com.github.crittscott.somestacks`, id `somestacks`.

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

Forge uses the Forge 54 event bus. Client: `<Loader>ClientSetup` registers renderers, key, and reload listeners (NeoForge through `AddClientReloadListenersEvent`; Fabric's is the client entrypoint); `<Loader>ClientEvents`: gestures, client commands, join/leave/stop to `SomeStacksClient`; `<Loader>ClientNetworking`: gesture sender, policy receive, Fabric handshake.

## Runtime and movement model

Block entities own local slots; server-only `StackRun` owns resolution, slots, headroom, publication and comparators. Concrete runs own movement. Members share one per-tick resolved run until structural edits.

`StackBlock` owns lifecycle, comparators and Storage settlement hooks. Block entities do not tick. Mutations batch client, light, comparator and settlement work. Blocks report run signals from per-slot fill fractions cached on mutation/load. `StackBlock.onRemove` drops contents and cascades while the entity is attached, then repairs surviving runs.

- `StoragePile` is a flat inventory from the base up. Settlement groups exact identities, sorts by `SortKey` (item id, damage, memoized component text), restores legal stack sizes, writes only changed slots, packs down, and removes unneeded top blocks unless permanent or protected.
- `SinglesColumn` is positional. Extraction shifts one visual column down across rotation-aware seams, transports item rotation, preserves unrelated gaps, and does not collapse above a broken block.
- `BarColumn` is positional and overlap-supported. Player extraction and block removal cascade; automation extraction moves the top bar into the gap instead.

Persistence is block-entity NBT through registry-aware `ItemStack.CODEC`. All types save `DataVersion` and `Items`; Storage adds `Permanent`, and Singles adds `CubeRotations`. Storage/Singles layout rotation is the block's `horizontal_facing`; Singles item rotation is block-entity data. Update tags omit `Permanent`, set-aside data, container contents, and book pages.

`StackDataMigration` upgrades saved items through DataFixerUpper; absent `DataVersion` means 1.21.1 (3955), and legacy `Rotation` becomes block state (`applyLegacyRotation`, saved later through `pendingMigrationSave`). Unreadable and slotless entries persist in `SetAside` and retry each load; `WorldEdits.removeChecked` never removes a block holding them. Over-cap Storage entries split into free slots, then `SetAside`. `ServerConfigMigration` converts world JSON policy to TOML (called from Fabric's `FabricServerConfig`) and logs custom `compatibility.ingots` entries at start. Client updates need current format, unique slots, valid rotations, no server-only fields; rejection changes nothing and warns once per connection. Validation precedes inherited component loading: a Fabric client mixin guards `loadWithComponents`, and registered Forge/NeoForge subclasses override update hooks. Permanence belongs to the base; item rotation travels with Singles.

## Admission, automation, and edits

Storage accepts ordinary nonempty items; Bar accepts the reloadable `somestacks:ingots` item tag; Singles accepts allowed non-Bar items. `disable_mods` covers gestures and automation, `disable_items` only player deposits; galleries skip both. Settlement never reapplies admission.

Loader-native views adapt `StackRun` and span the run plus one headroom block while growth is allowed. Storage holds min(64, item limit); Singles/Bar hold one. Forge/NeoForge wrap common `RunItemHandlerBase` in `ForgeRunItemHandler`/`NeoForgeRunItemHandler`; Fabric's `FabricStackBlockEntities.Storage/Singles/Bar` (interface `Automated`) each hold a `FabricRunItemStorage`. Fabric run views share the bottom block's ledger, judge support on staged contents via `acceptsAt`, and on outer commit apply removals, then additions by ascending slot. A staged Singles/Bar extraction blocks insertion and needs no other pending change. `StackRun` refuses reentrant automation edits and keeps a refused automation growth for the tick.

`WorldEdits.mayPlace` is the one placement and growth gate (build height, replaceability, the actor's `mayUseItemAt`, border, spawn, loader authority); `placeChecked` adds obstruction. Automated edits use the `[SomeStacks]` identity. Player cleanup, including collapse or trimming a player's break causes, retains the player; deferred Storage settlement for automated or mixed causes uses automation. Forge caches a packet-dropping `SyntheticPlayer` per dimension; NeoForge uses its fake-player factory and Fabric uses Fabric API's `FakePlayer`. Forge/NeoForge fire place events against snapshots and restore denied state; removal fires break events. Fabric queries Common Protection API for placement, neighbor use, and removal around break callbacks. Removal applies vanilla game-mode restrictions first. Outer edits emit `BLOCK_PLACE`/`BLOCK_DESTROY`; player content and rotation edits emit `BLOCK_CHANGE` while the stack survives.

## Player interaction and networking

`StackGesture` classifies main-hand intent for both sides: permanence, block rotation, item rotation, deposit/placement, then extraction; the server picks cells and destinations. Loader hooks call `ClientGestures.airClick`/`blockClick`. Forge/NeoForge take block clicks at `LOWEST` with canceled ones; Fabric syncs early. Claims (cancel, Fabric `SUCCESS`) keep use packets. A payload sends mode (stable id) and modifier when changed, and a held-item air cycle also carries a one-shot `airUseClaimed` that Forge/NeoForge server `RightClickItem` listeners consume to cancel the item use; published policy moves a disabled mode on.

The only play-phase server-to-client payload is one bounded `ConfigSyncPkt` snapshot (protocol 7; per list 256 unique namespaces of up to 256 characters), sent only when it changes. `ClientServerSettings` publishes it immutably. `/ss item` and `/ss write` act locally.

`StackBlock.useItemOn`/`useWithoutItem` take unsneaking clicks (Forge/NeoForge deny the held item's use, `onItemUseFirst` too; a claimed gesture another listener denied is consumed without acting); hooks send sneaking gestures and neighbors to `handleUnroutedClick`. `StackInteractions` validates hand, spectator, item, support, enablement, height, obstruction, authority, and build permission for rotation and permanence. Placement resolves replaceable targets through `BlockPlaceContext`; placement plus first deposit is atomic and fires `PLACED_BLOCK`. A top-face deposit a stack refuses goes into a Singles/Bar Stack above it before placement is tried. Unhandled uses pass; plain extraction stays consumed. Rotation reads are pure; edits set native facing, inherited before Storage placement.

Neighbor deposits consult Forge/NeoForge right-click events or Fabric Common Protection API, without recursion. Fabric forwards unclaimed client `ss` forms.

## Configuration and presentation

`ServerConfig` publishes immutable policy. Forge/NeoForge use native SERVER configs; specs and `TomlPolicyFile` (Fabric) build from `ServerConfig.Setting`. `/ss deny`/`gen` save through the backend; an unsaved edit (`ServerConfig.ListEdit`) warns in log and command. `/ss reload` and native config events (`SomeStacksServer.onConfigFileChanged`) share one refresh resyncing only changed client settings, and command trees on gallery access changes; an unreadable file keeps current policy (defaults at start), naming the file once. `SsCommand.selectNamespaces` serves galleries and `/ss write`.

`GridStackBER` renders Storage/Singles through `CubeGrid` and `CubeRenderHelper`; Bar uses resource-defined cuboids and tints (`BarTextureStore`, a `SimpleJsonResourceReloadListener`); its contents drop regardless of block drops and scatter like a chest's. Profile precedence is user, resource pack, then measurement. `ItemCapture` records baked quads, tints, and optional bounds. Each distinct stack (item, components, count) prepares its model or 2-D plates once in a bounded LRU until eviction or reload, so time-dependent models freeze; a throwing 2-D capture draws `stack_cube_error` until reload. Bar caches cuboids, UVs, and tints on the entity until content changes or resources reload. `/ss write changed` keeps malformed entries and refuses an unreadable file. `measured_cache.json` is keyed by format version, resource packs, and owning-mod versions. 2-D selection: thinnest/longest axis ratio.

## GameTests

`somestacks_gametest` is excluded from `build`. Shared checks in `common/src/gametest` apply policy in memory, click through vanilla block use, and reach automation through `GameTestScaffold.Automation`; JSON config tests are Fabric-only. Loader wrappers are `@GameTest` methods (Fabric holders in `fabric/mod.gradle`; Forge/NeoForge `@GameTestHolder`); `UseFirstGameTests` is Forge/NeoForge only. `/ssclienttest` (aim at a stack; release Shift/V) checks profile layers, commands, Bar caching, and client update ingress.

Fabric GameTests install a Common Protection API provider.
