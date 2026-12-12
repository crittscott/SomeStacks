<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — code orientation

## Project shape

Java 25; Minecraft 26.3 (unobfuscated, no mappings) on Fabric and NeoForge; package `com.github.crittscott.somestacks`, id `somestacks`.

`common` folds into loader JARs. NeoForge glue uses loader prefixes; platform services sit beside entrypoints. `PlatformServices.Backend` supplies paths, versions, networking and edit authority; loaders own adapters. `CommonRegistry` supplies lookups.

`StackBlock` owns lifecycle/comparator plumbing with Storage settlement hooks; `StackRun` shares checked growth installation and top trimming. Geometry supplies one support predicate per positional type for live, staged, and snapshot occupancy. Three blocks; no block items, menus, or recipes:

`ShapedStackBlock`: Singles/Bar use content-shaped targeting/outlines/collision, full-block interaction, and empty visual shapes. Rays pass through gaps.

| Block | Block entity | Local storage |
| --- | --- | --- |
| `storage_stack_block` | `stack_be` | 27 item stacks |
| `singles_stack_block` | `singles_stack_be` | 64 single items in a 4 x 4 x 4 grid |
| `bar_stack_block` | `bar_stack_be` | 64 single items in eight alternating layers |

## Code map

| Area | Responsibility |
| --- | --- |
| `StackBlock`, `ShapedStackBlock`, `block/*StackBlock` | State, waterlogging, use, shapes, removal, comparators and publication |
| `StackBlockEntity`, `block/*StackBE` | Inventory, NBT, sync, lighting, batching, `markDataChanged`, shapes, rotations and runs |
| `StackRun`, `StoragePile`, `SinglesColumn`, `BarColumn` | Runs, slots, publication, comparators, mutation, growth and cleanup |
| `StackItemStorage`, `SlotAccess` | Mutable local storage and read-only slot view |
| `CubeGrid`, `util/*CubeIdx`, `ViewRay` | Grid coordinates, ray selection, geometry, support and seams |
| `ServerConfig`, `TomlPolicyFile`, `ServerConfigMigration`, loader config adapters | Policy, its `Setting` table, persistence, JSON migration |
| `WorldEdits`, `EditAuthority` | World edits, automation authority, adjacent-target protection |
| `StackInteractions`, `ServerGestureState` | Vanilla block-use interpretation and gesture state |
| `network/*` | Gesture-state and server-to-client synchronization payloads |
| `renderconfig/*` | Shared render override types, JSON validation, and codecs |
| `client/*` | Rendering, profiles, measurement, textures, client gestures and commands |
| `SomeStacksServer`, `SsCommand`, `RenderGalleryGenerator` | Server lifecycle, administration and galleries |
| Loader modules | Registration, transport, callbacks, rendering glue, native automation views |

## Loader integration

| Concern | NeoForge | Fabric |
| --- | --- | --- |
| Metadata | `META-INF/neoforge.mods.toml` | `fabric.mod.json`, mixin config |
| Entrypoint | `SomeStacksNeoForge` | `SomeStacksFabric`, client `FabricClientSetup` |
| Networking | versioned payload registrar | payload registry, configuration-phase `ProtocolPkt` marker |
| Gestures | interaction/input events | callbacks plus air-click mixin |
| Automation | whole-run `ResourceHandler<ItemResource>` | Transfer API `Storage<ItemVariant>` |
| Edit protection | vanilla plus place/break events | vanilla, Common Protection API queries, and break callbacks |

Client: `<Loader>ClientSetup` registers renderers, key and reload listeners; `<Loader>ClientEvents`: gestures, client commands, join/leave/stop to `SomeStacksClient`; `<Loader>ClientNetworking`: gesture sender, policy receive, Fabric handshake.

## Runtime and movement model

A maximal vertical run is central. Block entities own local slots; server-only `StackRun` owns resolution, slots, headroom, publication and comparators. All members share one per-tick resolved run; structural edits invalidate affected caches.

Block entities do not tick. Mutations batch publication and settlement; cached slot contributions supply comparators. Removal drops local contents and cascades, then repairs surviving runs.

Movement models:

- `StoragePile` is a flat inventory from the base up. Settlement groups exact identities, sorts by `SortKey` (item id, damage, component text), restores legal stack sizes, packs down, and removes unneeded top blocks unless permanent or protected.
- `SinglesColumn` is positional. Extraction shifts one visual column down across rotation-aware seams, transports item rotation, preserves unrelated gaps, and does not collapse above a broken block.
- `BarColumn` is positional and overlap-supported. Player extraction and block removal cascade; automation extraction moves the top bar into the gap instead.

Persistence uses `ValueInput`/`ValueOutput` and registry-aware `ItemStack.CODEC`; `StackDataMigration.readTag` keeps raw disk/wire types at the boundary. Encode failure aborts serialization. All types save `DataVersion` and `Items`; Storage adds `Permanent`, and Singles adds `CubeRotations`. Storage and Singles layout rotation is the outer block's `horizontal_facing`; Singles item rotation remains block-entity data. Update tags omit `Permanent`, set-aside data, container contents, and book pages.

`StackDataMigration` owns version upgrades, raw SetAside retention/retries, Storage overflow splitting, and session diagnostics. It upgrades the preceding 26.1 (0.8.3) release; missing DataVersion means current. Failures retain raw tags and original slots, and `WorldEdits.removeChecked` never removes a block holding them. Entities defer reporting until attachment. Client ingress rejects malformed/version-mismatched inventories, duplicate/noninteger slots, invalid rotations, and server-only fields atomically before inherited component loading. Fabric guards native loading with a mixin; NeoForge uses registered subclasses. Rejection logs once per connection. Permanence belongs to the base.

## Admission, automation, and edits

Storage takes nonempty items; Bar the reloadable `somestacks:ingots` tag; Singles allowed non-Bar items. `disable_mods` covers gestures and automation, `disable_items` only player deposits; galleries skip both. Settlement, gravity, and backfill skip admission.

Native views expose `StackRun` plus one headroom block. Storage capacity is min(64, item limit); positional slots hold one item. Adapters share `RunTransferLedger` staging, rollback, extraction limits, and ordered replay. Native transactions stay in each loader. `acceptsAt` checks staged support before growth; bulk insertion shares a permission query and rechecks authority at commit. Outer commits remove first, then insert bottom-up with fresh run resolution. Positional extraction permits one position without other pending positions or later insertion. NeoForge prepares growth through native placement events, restores it silently, then installs/fills/publishes at commit. `StackRun` refuses reentrant automation edits (`beginAutomationEdit`/`endAutomationEdit`) and alone remembers a vetoed growth per tick (`refuseAutomationGrowth`).

`WorldEdits.mayPlace` is the one placement and growth gate (height, replaceability, the actor's `mayUseItemAt`, border, spawn, loader authority); `placeChecked` adds obstruction. Automation uses the `[SomeStacks]` identity (`EditAuthority.AUTOMATION_PROFILE`) through fake-player factories. Removal applies vanilla game-mode restrictions first. Cleanup keeps the responsible player, including for collapse or trimming a player's break causes; automated or mixed Storage cleanup uses automation. NeoForge fires place events against snapshots and restores denied state; Fabric queries Common Protection API for placement, neighbor use, and removal around break callbacks. Player stack creation fires `PLACED_BLOCK`; growth awards nothing. Edits emit `BLOCK_PLACE`/`BLOCK_DESTROY`, or `BLOCK_CHANGE` for surviving player edits.

## Player interaction and networking

`StackGesture` shares pure main-hand intent between client and server: permanence, block rotation, item rotation, modified deposit/placement, then extraction; targeting stays server-side. NeoForge handles block clicks at `LOWEST` (Fabric in a later phase) and denies the held item's use, `onItemUseFirst` included, for a claimed click; cancellation and Fabric `SUCCESS` suppress local use while retaining vanilla block-use packets. A payload sends mode (stable id), modifier, and a one-shot `airUseClaimed` that NeoForge's `RightClickItem` listener consumes to cancel item use; policy moves a disabled mode on.

`ClientServerSettings` publishes immutable policy; `SomeStacksClient` owns shared lifecycle. Fabric sends one bounded `ConfigSyncPkt`; NeoForge applies native SYNCED config with no clientbound custom payload. Policy lists bound namespace size/count. Protocol 8 covers both formats. Disconnect clears settings and diagnostics.

`StackBlock.useItemOn`/`useWithoutItem` handle non-sneaking clicks; loader hooks handle sneaking torch rotation and neighbor actions. `StackInteractions` validates hand, spectator/protection state, items, support, policy, height, obstruction, and authority, plus build permission for rotation and permanence. New placement resolves replacement through `BlockPlaceContext`; `StackBlock` builds placement and growth state. Placement plus first deposit is atomic. A top-face deposit a stack refuses goes to a Singles/Bar Stack above it. Unhandled uses pass through; a claimed gesture another listener denied, and plain extraction attempts, are consumed. Cell selection follows the server ray through the vanilla hit; clients send no cell index.

Neighbor deposits consult NeoForge right-click events or Fabric Common Protection API queries. Guards prevent recursive gestures. Brigadier handles commands; Fabric forwards unclaimed client `ss` forms.

## Configuration and presentation

`ServerConfig` publishes immutable policy; the NeoForge spec and `TomlPolicyFile` build from `ServerConfig.Setting`. NeoForge uses native SYNCED `ModConfigSpec` with the explicit `somestacks-server.toml` filename and loader-managed world overrides; `TomlPolicyFile` reads Fabric TOML with per-field defaults. Backends return settings; the facade applies them. `/ss deny` and `/ss gen` persist edits; an unsaved one (`ServerConfig.ListEdit`) warns in log and reply.
 Reloads and edits share publication. Fabric sends only changed snapshots; NeoForge owns native sync. Gallery access changes resend command trees. An unreadable Fabric file keeps the active policy (defaults at start).

BERs prepare presentation before queued submission using frame light. Storage/Singles share `GridStackBER`, `CubeGrid`, and `CubeRenderHelper`, caching until content, rotation, or profile changes; time-dependent models freeze. Bar caches geometry/UVs/tints until content or resource-generation changes. Profiles resolve user, resource pack, then measurement. `ItemCapture` owns quads, tints, and render types. Special features disqualify 2-D projection. Item-atlas art caches 2,048 recent stacks; failures draw stack_cube_error until reload. Block mode submits native features, falling back to FIXED for non-model blocks. Measured caches key format, packs, mods. Data format: 121.0.

Bar tints resolve on first render; authored colors stay and reload clears computed tints. `/ss write changed` keeps malformed entries and refuses an unreadable file.

2-D selection uses thinnest/longest axis ratio; cache format 4.

## GameTests

`somestacks_gametest` is excluded from build. `GameTestCatalog` lists shared tests once with loaders and `LoaderHooks` calls; each loader's `SomeStacksGameTests` registers them; a `test_instance` file sets each one's timeout and environment. Loader-native tests stay in loader files. Tests cover placement/protection, cleanup, persistence/migration, capacity, transactions, movement, render data, vetoes, and policy sync. `/ssclienttest` checks callbacks, capture/geometry, GUI extents, cache invalidation, queued rendering, and atomic update rejection including inherited components. Gallery-budget and catalog config-saving tests run alone.

