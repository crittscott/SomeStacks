<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — code orientation

## Project shape

Java 21; Minecraft 1.21.11 on Forge (pinned 61.1.5), NeoForge, and Fabric; package `com.github.crittscott.somestacks`, id `somestacks`.

`common` folds into each loader JAR. Entry points are `SomeStacks<Loader>`; other loader classes are `<Loader><Job>`. `PlatformServices.Backend` supplies paths, versions, networking and edit authority; loaders own gesture/automation adapters. `CommonRegistry` supplies lookups.

`StackBlock` owns lifecycle/comparator plumbing with Storage settlement hooks; `StackRun` shares checked growth installation and top trimming. Geometry supplies one support predicate per positional type for live, staged, and snapshot occupancy. Three blocks; no block items, menus, or recipes:

`ShapedStackBlock`: Singles/Bar use content-shaped targeting/outlines/collision, full-block interaction, and empty visual shapes; rays pass through gaps.

| Block | Block entity | Local storage |
| --- | --- | --- |
| `storage_stack_block` | `stack_be` | 27 item stacks |
| `singles_stack_block` | `singles_stack_be` | 64 single items in a 4 x 4 x 4 grid |
| `bar_stack_block` | `bar_stack_be` | 64 single items in eight alternating layers |

## Code map

| Area | Responsibility |
| --- | --- |
| `StackBlock`, `ShapedStackBlock`, `block/*StackBlock` | State, waterlogging, use, shapes, removal, comparators and publication |
| `StackBlockEntity`, `block/*StackBE` | Inventory, NBT, sync, lighting, batching, `markDataChanged`, shared shape cache, rotations and runs |
| `StackRun`, `StoragePile`, `SinglesColumn`, `BarColumn` | Runs, slots, publication, comparators, growth and cleanup |
| `StackItemStorage`, `SlotAccess` | Mutable local storage and read-only slot view |
| `CubeGrid`, `util/*CubeIdx`, `ViewRay` | Grid coordinates, ray selection, geometry and support |
| `ServerConfig`, `TomlPolicyFile`, `ServerConfigMigration`, loader config adapters | Policy, `Setting` table, persistence, JSON migration |
| `WorldEdits`, `EditAuthority` | World edits, automation authority, adjacent-target protection |
| `StackInteractions`, `StackGesture`, `ServerGestureState` | Vanilla block-use interpretation and gesture state |
| `network/*` | Gesture-state and server-to-client synchronization payloads |
| `renderconfig/*` | Shared render override types, JSON validation, and codecs |
| `client/*` | Rendering, profiles, measurement, textures, client gestures and commands |
| `SomeStacksServer`, `SsCommand`, `RenderGalleryGenerator` | Server lifecycle, administration and galleries |
| Loader modules | Registration, transport, callbacks, rendering, native automation views |

## Loader integration

| Concern | Forge | NeoForge | Fabric |
| --- | --- | --- | --- |
| Metadata, entry | `META-INF/mods.toml`, `SomeStacksForge` | `META-INF/neoforge.mods.toml`, `SomeStacksNeoForge` | `fabric.mod.json`, mixin config, `SomeStacksFabric`, client `FabricClientSetup` |
| Networking | versioned `SimpleChannel` | versioned payload registrar | payload registry, configuration-phase `ProtocolPkt` marker |
| Gestures | interaction/input events | interaction/input events | callbacks plus air-click mixin |
| Automation | whole-run `IItemHandler` via `AttachCapabilitiesEvent` | whole-run `ResourceHandler<ItemResource>` | Transfer API `Storage<ItemVariant>` |
| Edit protection | vanilla plus place/break events | vanilla plus place/break events | vanilla, Common Protection API queries, and break callbacks |

Forge: EventBus 7 `BusGroup`, boolean cancellation, `Result` denial. Client: `<Loader>ClientSetup` (Fabric's client entrypoint) registers renderers, key and reload listeners; `<Loader>ClientEvents`: gestures, client commands, join/leave/stop to `SomeStacksClient`; `<Loader>ClientNetworking`: gesture sender, policy receive, Fabric handshake.

## Runtime and movement model

A maximal vertical run is central. Block entities own local slots; server-only `StackRun` owns resolution, headroom, publication and comparators. Members share one per-tick resolved run; structural edits invalidate caches.

Block entities do not tick. Mutations batch client, light, comparator and settlement; comparators use per-slot fill fractions cached on mutation/load. `preRemoveSideEffects` drops contents and cascades; removal hooks then repair surviving runs.

Movement models:

- `StoragePile` is a flat inventory from the base up. Settlement groups exact identities, sorts by `SortKey` (item id, damage, component text), restores legal stack sizes, packs down, and removes unneeded top blocks unless permanent or protected.
- `SinglesColumn` is positional. Extraction shifts one visual column down across rotation-aware seams, transports item rotation, preserves unrelated gaps, and does not collapse above a broken block.
- `BarColumn` is positional and overlap-supported. Player extraction and block removal cascade; automation extraction moves the top bar into the gap instead.

Persistence uses `ValueInput`/`ValueOutput` and registry-aware `ItemStack.CODEC`. `StackDataMigration.readTag` preserves raw disk/wire types. Encode failure aborts serialization. All types save `DataVersion` and `Items`; Storage adds `Permanent`, and Singles adds `CubeRotations`. Storage/Singles layout rotation is the block's `horizontal_facing`; Singles item rotation is block-entity data. Update tags omit `Permanent`, set-aside data, container contents, and book pages.

`StackDataMigration` owns version upgrades (the preceding 1.21.8 release, through DataFixerUpper; missing DataVersion means current), SetAside retention/retries, Storage overflow splitting, and diagnostics. Failures keep raw tags and slots (`WorldEdits.removeChecked` never removes a block holding them); entities defer reporting until attachment. Client ingress atomically rejects malformed or version-mismatched inventories, bad slots or rotations, and server-only fields before inherited component loading: Fabric guards native loading with a mixin; Forge/NeoForge registered subclasses override native update hooks. Rejection logs once.

## Admission, automation, and edits

Storage takes nonempty items; Bar takes the reloadable `somestacks:ingots` tag; Singles takes allowed non-Bar items. `disable_mods` covers gestures and automation, `disable_items` only player deposits; galleries skip both. Settlement, gravity, and backfill skip admission.

Native views expose `StackRun` plus one headroom block. Storage holds min(64, item limit); positional slots hold one. Forge's `ForgeRunItemHandler` simulates or commits each call at once. NeoForge/Fabric adapters share `RunTransferLedger` staging, rollback, extraction limits, and ordered replay. `acceptsAt` checks staged support before growth; bulk insertion shares a permission query and rechecks authority at commit. Outer commits remove first, then insert bottom-up. NeoForge prepares growth through native placement events, restores it silently, then installs, fills and publishes at commit. `StackRun` refuses reentrant automation edits (`beginAutomationEdit`/`endAutomationEdit`) and remembers a vetoed growth for the tick (`refuseAutomationGrowth`), on every loader.

`WorldEdits.mayPlace` is the one placement and growth gate (height, replaceability, the actor's `mayUseItemAt`, border, spawn, loader authority); `placeChecked` adds obstruction. Automation uses the `[SomeStacks]` identity (`EditAuthority.AUTOMATION_PROFILE`): Forge caches a connection-safe actor per dimension; NeoForge and Fabric use fake-player factories. Removal applies vanilla game-mode restrictions first. Cleanup keeps the responsible player, including for collapse or trimming a player's break causes; automated or mixed Storage cleanup uses automation. Forge/NeoForge fire place events against snapshots and restore denied state; Fabric queries Common Protection API for placement, neighbor use, and removal around break callbacks. `PLACED_BLOCK` fires from `WorldEdits`. Edits emit `BLOCK_PLACE`/`BLOCK_DESTROY`, or `BLOCK_CHANGE` for surviving player edits.

## Player interaction and networking

`StackGesture` shares pure main-hand intent across sides: permanence, block rotation, item rotation, modified deposit/placement, then extraction; targeting stays server-side. Forge/NeoForge take block clicks at `LOWEST` (Forge syncs state at `HIGHEST`, Fabric early) and deny the held item's use, `onItemUseFirst` included, for a claimed click; cancellation and Fabric `SUCCESS` keep vanilla use packets. A payload sends mode (stable id) and modifier on change, plus a one-shot `airUseClaimed` that Forge/NeoForge `RightClickItem` listeners consume to cancel item use; policy moves a disabled mode on.

`ClientServerSettings` publishes immutable policy; `SomeStacksClient` owns the join/disconnect/stopping lifecycle. All loaders deliver one bounded `ConfigSyncPkt` snapshot at login and on policy change; lists bound namespace size/count. Protocol 7; Fabric's configuration-phase handshake disconnects with distinct messages for a missing mod and a version mismatch. Disconnect clears settings. Servers cannot request client render writes.

`StackBlock.useItemOn`/`useWithoutItem` take non-sneaking clicks; loader hooks send sneaking torch rotation and neighbor clicks to `handleUnroutedClick`. `StackInteractions` validates hand, spectator/protection state, items, support, policy, height, obstruction, and authority, plus build permission for rotation and permanence. New placement resolves replacement through `BlockPlaceContext`; overflow and neighbor deposits keep their target resolution. Placement plus first deposit is atomic. A top-face deposit a stack refuses goes to a Singles/Bar Stack above it. Unhandled uses pass through; a claimed gesture another listener denied is consumed; plain extraction attempts remain consumed. Rotation reads are pure; edits use native facing, inherited before Storage placement. Cells follow the server ray; clients send no cell index.

Neighbor deposits consult Forge/NeoForge right-click events or Fabric Common Protection API, without recursion.

## Configuration and presentation

`ServerConfig` publishes immutable policy. Forge/NeoForge use native SERVER configs (`<world>/serverconfig/somestacks-server.toml`); specs and `TomlPolicyFile` (Fabric) build from `ServerConfig.Setting`. Backends return settings; the facade applies them. `/ss deny` and `/ss gen` persist edits; an unsaved one (`ServerConfig.ListEdit`) warns in log and reply. Reloads and list edits share publication: changed client snapshots resync players; gallery access changes resend command trees. An unreadable file keeps the active policy (defaults at start) and is named once. Policy logs list gallery access and deny lists.

BERs prepare presentation before queued submission. Storage/Singles share `GridStackBER`, `CubeGrid`, and `CubeRenderHelper`, caching until content, rotation, or profile changes (time-dependent models freeze). Bar caches geometry/UVs/tints until content or resources change; its contents scatter like a chest's. Profiles resolve user, resource pack, then measurement. `ItemCapture` owns quads, tints, and render types; measurement uses vanilla extents. Item-atlas art caches 2,048 recent stacks; failures draw stack_cube_error. Measured caches key format, packs, and mod versions. `/ss write changed` keeps malformed entries and refuses an unreadable file. Data format: 94.1.

2-D selection uses thinnest/longest axis ratio; cache format 4.

## GameTests

`somestacks_gametest` is excluded from build. Common `GameTestCatalog` lists each shared test once, with its loaders and its call into a `*Checks` scenario through per-loader `LoaderHooks`; each loader's `SomeStacksGameTests` registers those entries plus its own loader-API tests as `somestacks_gametest:<name>` functions, and vanilla `test_instance` JSON supplies structure, timeout, and environment. `/ssclienttest` checks callbacks, capture/geometry, GUI extents, caches, queued rendering, and atomic update rejection.
