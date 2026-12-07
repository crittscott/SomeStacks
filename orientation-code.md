<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — code orientation

See `orientation-player.md` and `orientation-build.md`.

## Project shape

Java 21; Minecraft 1.21.1 on Fabric, Forge 52, and NeoForge 21.1; package `com.github.crittscott.somestacks`, id `somestacks`.

`common` folds into each loader JAR. Entry points are `SomeStacks<Loader>`; matching loader classes `<Loader><Job>`. `PlatformServices.Backend` supplies paths, versions, networking and edit authority; loaders own gesture/automation adapters. `CommonRegistry` supplies identifiers/lookups.

Three blocks; no block items, menus, or recipes:

`ShapedStackBlock`: Singles/Bar use content-shaped targeting/outlines/collision, full-block interaction, and empty visual shapes.

| Block | Block entity | Local storage |
| --- | --- | --- |
| `storage_stack_block` | `stack_be` | 27 item stacks |
| `singles_stack_block` | `singles_stack_be` | 64 single items in a 4 x 4 x 4 grid |
| `bar_stack_block` | `bar_stack_be` | 64 single items in eight alternating layers |

## Code map

| Area | Responsibility |
| --- | --- |
| `StackBlock`, `ShapedStackBlock`, `block/*StackBlock` | State, waterlogging, use, shapes, removal, comparators and publication |
| `StackBlockEntity`, `block/*StackBE` | Inventory, NBT, sync, lighting, batching, shapes, runs |
| `StackRun`, `StackRunItemAccess`, `StoragePile`, `SinglesColumn`, `BarColumn` | Runs, slots, publication, comparators, growth, cleanup |
| `StackItemStorage`, `SlotAccess` | Mutable local storage and read-only slot view |
| `CubeGrid`, `util/*CubeIdx`, `ViewRay` | Grid coordinates, ray selection, geometry, support and seams |
| `ServerConfig`, `TomlPolicyFile`, `ServerConfigMigration`, loader config adapters | Policy, its `Setting` table, persistence, JSON migration |
| `WorldEdits`, `EditAuthority` | World edits, actor authority, neighbor protection |
| `StackInteractions`, `ServerGestureState`, `StackGesture` | Block-use interpretation, gesture intent and state |
| `network/*` | Gesture-state and policy payloads |
| `renderconfig/*` | Render override types, validation, and codecs |
| `client/*` | Rendering, profiles, measurement, textures, gestures, commands |
| `SomeStacksServer`, `SsCommand`, `RenderGalleryGenerator` | Lifecycle, policy publication and logging, administration, galleries |
| Loader modules | Registration, transport, callbacks, rendering glue, native automation views |

## Loader integration

| Concern | Forge | NeoForge | Fabric |
| --- | --- | --- | --- |
| Metadata | `META-INF/mods.toml` | `META-INF/neoforge.mods.toml` | `fabric.mod.json`, mixin config |
| Entrypoint | `SomeStacksForge` | `SomeStacksNeoForge` | `SomeStacksFabric`, client `FabricClientSetup` |
| Networking | versioned `SimpleChannel` | versioned payload registrar | payload registry, configuration-phase `ProtocolPkt` marker |
| Gestures | interaction/input events | interaction/input events | callbacks plus air-click mixin |
| Automation | whole-run `IItemHandler` via `AttachCapabilitiesEvent` | whole-run `IItemHandler` | Transfer API `Storage<ItemVariant>` |
| Edit protection | vanilla, place/break events | vanilla, place/break events, FTB Chunks | vanilla, Common Protection API, FTB Chunks, break callbacks |

`*ClientSetup`: renderers, key, reload listeners; `*ClientEvents`: gestures, client commands, join/leave/stop to `SomeStacksClient`; `*ClientNetworking`: gesture sender, policy receive, Fabric handshake.

## Runtime and movement model

Block entities own local slots; server-only `StackRun` owns resolution, slots, headroom, publication and comparators. Concrete runs own movement. Members share one per-tick resolved run until structural edits.

`StackBlock` owns lifecycle and comparator plumbing with Storage settlement hooks. Block entities do not tick. Mutations batch client, light, comparator, and Storage settlement work. Blocks report run signals from per-slot fill fractions cached on mutation/load. `StackBlock.onRemove` drops contents and cascades while the entity is attached, then repairs surviving runs.

Movement models:

- `StoragePile` is a flat inventory from the base up. Settlement groups exact identities, sorts groups by item id, damage, and lazily memoized component text, restores legal stack sizes, writes only changed slots, packs down, and removes unneeded top blocks unless permanent or protected.
- `SinglesColumn` is positional. Extraction shifts one visual column down across rotation-aware seams, transports item rotation, preserves unrelated gaps, and does not collapse above a broken block.
- `BarColumn` is positional and overlap-supported. Player extraction and block removal cascade; automation extraction moves the topmost bar into the opened position instead.

Persistence uses block-entity NBT with a `HolderLookup.Provider` and registry-aware `ItemStack.CODEC`. Encode failure aborts serialization with slot and location context. All types save `DataVersion` and `Items`; Storage adds `Permanent`, and Singles adds `CubeRotations`. Storage and Singles layout rotation is the outer block's `horizontal_facing`; Singles item rotation remains block-entity data. Update tags omit `Permanent`, set-aside data, container contents, and book pages.

`StackDataMigration` upgrades saved items through DataFixerUpper; unversioned component items use 1.21.1 (3955), legacy byte-`Count` items use 1.20.1 (3465), and legacy `Rotation` becomes block state. Unreadable and slotless entries persist in `SetAside` and retry each load. Over-cap Storage entries split into free slots, then `SetAside`. Migration mixins run `ServerConfigMigration` before loaders read config: world JSON policy becomes TOML (original kept as `.migrated`), and custom `compatibility.ingots` entries are logged. Client updates need current format, unique slots, valid rotations, and no server-only fields; rejection changes nothing and warns once per connection. A Fabric client mixin on `loadWithComponents` and Forge/NeoForge subclass overrides validate before loading. Block migration waits for chunk attachment in `SomeStacksServer`'s queue, then marks dirty. Permanence belongs to the base; item rotation travels with Singles.

## Admission, automation, and edits

Storage accepts ordinary nonempty items; Bar accepts the reloadable `somestacks:ingots` item tag; Singles accepts allowed non-Bar items. `disable_mods` applies to gestures and automation, while `disable_items` applies only to player deposits; galleries skip both. Internal settlement, gravity, and backfill never reapply admission rules.

Loader-native views adapt `StackRunItemAccess` and span the run plus one headroom block while growth is allowed. Storage holds min(64, item limit); Singles/Bar hold one. Forge/NeoForge wrap common `RunItemHandlerBase` in native `RunItemHandler`; Fabric keeps one transaction adapter per block entity in an unsaved attachment. Fabric run views share the bottom block's ledger, judge support against staged contents via `acceptsAt`, share one growth-permission query per bulk insertion, and on outer commit apply removals, then additions in ascending slot order. A staged Singles/Bar extraction blocks insertion and needs no other pending change. `StackRun` refuses reentrant automation edits and keeps a refused automation growth for the tick.

`WorldEdits.mayPlace` is the one placement and growth gate (build height, replaceability, the actor's `mayUseItemAt`, border, spawn, loader authority); `placeChecked` adds obstruction. Automated edits use the `[SomeStacks]` identity. Player-caused cleanup retains the player; automated or mixed Storage settlement uses automation. Fabric and Forge cache a packet-dropping `SyntheticPlayer` per dimension; NeoForge uses its fake-player factory; actors clear on server stop. Forge/NeoForge fire native place events against snapshots and restore denied state. Removal fires native break events. Fabric queries the bundled Common Protection API for placement, neighbor use, and removal; Fabric and NeoForge also query FTB Chunks placement. Removal applies vanilla game-mode restrictions first. Placement completion (`setPlacedBy`, `BLOCK_PLACE`) lives in `WorldEdits`. Outer edits emit `BLOCK_PLACE`/`BLOCK_DESTROY`; player content and rotation edits emit `BLOCK_CHANGE` while the stack survives.

## Player interaction and networking

`StackGesture` classifies main-hand intent for both sides: permanence, block rotation, item rotation, deposit/placement, then extraction; the server picks cells and destinations. Loader hooks call `ClientGestures.airClick`/`blockClick`. Forge/NeoForge take block clicks at `LOWEST` with canceled ones; Fabric syncs in an early phase. Claims (cancel, Fabric `SUCCESS`) keep use packets. A payload sends mode (stable id) and modifier when changed; published policy moves a disabled mode on.

The only play-phase server-to-client payload is one bounded `ConfigSyncPkt` snapshot (protocol 6; 256 unique namespaces of up to 256 characters per list), sent only when the normalized snapshot changes. `ClientServerSettings` publishes it immutably. `/ss item` and `/ss write` act locally.

`StackBlock.useItemOn`/`useWithoutItem` take unsneaking clicks (Forge/NeoForge deny item use); hooks send sneak rotation and neighbors to `handleUnroutedClick`. `StackInteractions` validates hand, spectator, item, support, enablement, height, obstruction, authority, and build permission for rotation and permanence. Placement resolves replaceable targets through `BlockPlaceContext`; placement plus first deposit is atomic and fires `PLACED_BLOCK`. Unhandled uses pass; plain extraction stays consumed. Rotation reads are pure; edits set native facing, inherited before Storage placement. Cells are selected server-side along a ray through the vanilla hit.

Neighbor deposits consult Forge/NeoForge right-click events or Fabric's bundled Common Protection API, guarded against recursion. Brigadier handles commands; Fabric forwards unclaimed client `ss` forms.

## Configuration and presentation

`ServerConfig` publishes immutable policy. Forge/NeoForge use native SERVER configs; TOML overrides live in `<world>/serverconfig/`; specs and `TomlPolicyFile` (Fabric) build from `ServerConfig.Setting`. `/ss deny`/`gen` save through the backend. `/ss reload` and native config events share one refresh resyncing only changed client settings, and command trees on gallery access changes; an unreadable file keeps current policy (defaults at start). `SsCommand.selectNamespaces` serves galleries and `/ss write`.

`GridStackBER` renders Storage/Singles through `CubeGrid` and `CubeRenderHelper`; Bar uses resource-defined cuboids and tints, and its contents drop as item entities regardless of block drops. Profile precedence is user, resource pack, then measurement. `ItemCapture` records baked quads, tints, and optional bounds. Each distinct stack prepares its model or 2-D plates once in a bounded LRU cleared on reload, so time-dependent models freeze; a throwing 2-D capture draws `stack_cube_error` until reload. Bar caches cuboids, UVs, and tints on the entity until a content update or resource reload. `/ss write changed` keeps malformed entries and refuses an unreadable file. `measured_cache.json` uses format 3 and is keyed by resource packs and owning-mod versions.

2-D selection: thinnest/longest axis ratio.

## GameTests

`somestacks_gametest` is excluded from `build`. Shared checks in `common/src/gametest` apply policy in memory, click through vanilla block use, and reach automation through `GameTestScaffold.Automation`; JSON config tests are Fabric-only. Loader wrappers are annotated `@GameTest` methods (Fabric holders listed in `fabric/mod.gradle`, Forge/NeoForge `@GameTestHolder`), with `AutomationAndPersistence` names. `/ssclienttest` (aim at a stack; release Shift/V) also checks profile layers and commands, Bar presentation caching, and native client update ingress.

Fabric GameTests install a Common Protection API provider and reject gameplay callbacks during destination queries.

