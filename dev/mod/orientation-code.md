<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — code orientation

## Project shape

Java 25; Minecraft 26.1.1 (unobfuscated, no mappings) on Fabric and NeoForge; package `com.github.crittscott.somestacks`, id `somestacks`.

`common` folds into each loader JAR. Entry points are `SomeStacks<Loader>`; other loader classes `<Loader><Job>`. `PlatformServices.Backend` supplies paths, versions, networking and edit authority; loaders own gesture/automation adapters. `CommonRegistry` supplies lookups.

`StackBlock` owns shared lifecycle/comparator plumbing; `StackRun` shares growth and top trimming; geometry has one support predicate per positional type.

`ShapedStackBlock`: Singles/Bar use content-shaped targeting/outlines/collision, full-block interaction and empty visual shapes; rays pass gaps.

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
| `StackInteractions`, `ServerGestureState` | Vanilla block-use interpretation and gesture state |
| `network/*` | Gesture-state and server-to-client synchronization payloads |
| `renderconfig/*` | Shared render override types, JSON validation, and codecs |
| `client/*` | Rendering, profiles, measurement, textures, client gestures and commands |
| `SomeStacksServer`, `SsCommand`, `RenderGalleryGenerator` | Server lifecycle, administration and galleries |
| Loader modules | Registration, transport, callbacks, rendering, native automation views |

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

A maximal vertical run is central. Block entities own local slots; server-only `StackRun` owns resolution, headroom, publication and comparators. Members share one per-tick resolved run; structural edits invalidate caches.

Block entities do not tick. Mutations batch client, light, comparator and settlement; comparators use per-slot fill fractions cached on mutation/load. `preRemoveSideEffects` drops contents and cascades; removal hooks then repair surviving runs.

Movement models:

- `StoragePile` is a flat inventory from the base up. Settlement groups exact identities, sorts by `SortKey` (item id, damage, component text), restores legal stack sizes, packs down, and removes unneeded top blocks unless permanent or protected.
- `SinglesColumn` is positional. Extraction shifts one visual column down across rotation-aware seams, transports item rotation, preserves unrelated gaps, and does not collapse above a broken block.
- `BarColumn` is positional and overlap-supported. Player extraction and block removal cascade; automation extraction moves the top bar into the gap instead.

Persistence uses `ValueInput`/`ValueOutput` and registry-aware codecs. Raw field collection preserves malformed types. Encode failure aborts serialization. All types save `DataVersion` and `Items`; Storage adds `Permanent`, Singles `CubeRotations`. Layout rotation is the block's `horizontal_facing`; Singles item rotation is block-entity data. Update tags omit `Permanent`, set-aside data, container contents and book pages.

`StackDataMigration` upgrades saved items from the preceding 26.1 (0.8.3) release via DataFixerUpper; absent `DataVersion` reads as current, and it owns `SetAside` retention, retries, and load reporting; unreadable entries keep raw tags and retry each load (`WorldEdits.removeChecked` never removes a block holding them), with warnings naming dimension/position (once per location/session); entities defer reporting until attachment. Over-cap Storage splits into free slots, then SetAside. Client ingress atomically rejects malformed inventories, bad slots or rotations and server-only fields before inherited component loading: Fabric guards `loadWithComponents` with a client-only mixin; NeoForge uses checked subclass overrides. Rejection logs once per connection. Permanence belongs to the base and survives adoption.

## Admission, automation, and edits

Storage takes nonempty items; Bar the reloadable `somestacks:ingots` tag; Singles allowed non-Bar items. `disable_mods` covers gestures and automation, `disable_items` only player deposits; galleries skip both. Settlement, gravity, and backfill skip admission.

Native views expose `StackRun` plus one headroom block. Storage holds min(64, item limit); positional slots hold one. Adapters share `RunTransferLedger` staging, rollback, extraction limits and ordered replay; native transactions stay in each loader. `acceptsAt` checks staged support before growth; bulk insertion shares a permission query and rechecks authority at commit. Outer commits remove first, then insert bottom-up with fresh run resolution. NeoForge prepares growth through native placement events inside the simulation, restores it silently, then installs, fills and publishes at commit. `StackRun` refuses reentrant automation edits (`beginAutomationEdit`/`endAutomationEdit`) and alone writes the per-tick memory of a vetoed growth (`refuseAutomationGrowth`), so a placement-event veto is refused once per tick.

`WorldEdits.mayPlace` is the one placement and growth gate (height, replaceability, the actor's `mayUseItemAt`, border, spawn, loader authority); `placeChecked` adds obstruction. Automation uses the `[SomeStacks]` identity (`EditAuthority.AUTOMATION_PROFILE`) through fake-player factories. Removal applies vanilla game-mode restrictions first. Cleanup keeps the responsible player, including for collapse or trimming a player's break causes; automated or mixed Storage cleanup uses automation. NeoForge fires place events against snapshots and restores denied state; Fabric queries Common Protection API for placement, neighbor use, and removal around break callbacks. Player stack creation fires `PLACED_BLOCK`. Edits emit `BLOCK_PLACE`/`BLOCK_DESTROY`, or `BLOCK_CHANGE` for surviving player edits.

## Player interaction and networking

`StackGesture` shares pure main-hand intent: permanence, block rotation, item rotation, modified deposit/placement, then extraction; targeting stays server-side. NeoForge takes block clicks at `LOWEST` (Fabric after the default phase) and denies the held item's use, `onItemUseFirst` included, for a claimed click; cancellation and Fabric `SUCCESS` keep vanilla use packets. A payload sends mode (stable id) and modifier on change, plus a one-shot `airUseClaimed` that NeoForge's `RightClickItem` listener consumes to cancel item use; policy moves a disabled mode on.

`ClientServerSettings` publishes immutable policy; `SomeStacksClient` owns the join/disconnect/stopping lifecycle. A bounded `ConfigSyncPkt` snapshot carries policy: Fabric sends it as a play payload at login and on change; NeoForge derives it from native config sync. Lists bound namespace size/count. Protocol 8; Fabric's configuration-phase handshake disconnects with distinct missing-mod and version-mismatch messages. Disconnect clears settings. Servers cannot request client render writes.

`StackBlock.useItemOn`/`useWithoutItem` take non-sneaking clicks; loader hooks send sneaking torch rotation and neighbor clicks to `handleUnroutedClick`. `StackInteractions` validates hand, spectator/protection state, items, support, policy, height, obstruction, and authority, plus build permission for rotation and permanence. New placement resolves replacement through `BlockPlaceContext`; `StackBlock` builds placement and growth state. Placement plus first deposit is atomic and fires vanilla's `PLACED_BLOCK` for the player; automated growth awards nothing. A top-face deposit a stack refuses goes to a Singles/Bar Stack above it. Unhandled uses pass; a claimed gesture another listener denied, and plain extraction attempts, are consumed. Rotation reads are pure; edits use native facing, inherited before Storage placement. Cells follow the server ray through the vanilla hit; clients send no cell index.

Neighbor deposits consult NeoForge right-click events or Fabric Common Protection API, without recursion.

## Configuration and presentation

`ServerConfig` publishes immutable policy. NeoForge uses a native synced SERVER config (`<world>/serverconfig/somestacks-server.toml` overrides) whose client events publish policy; specs and `TomlPolicyFile` (Fabric, `config/somestacks-server.toml`) build from `ServerConfig.Setting`. Backends return settings, empty when unreadable; the facade applies them. `/ss deny` and `/ss gen` persist edits; an unsaved one (`ServerConfig.ListEdit`) warns in log and reply. Reloads and edits share publication: changed client snapshots resync players; gallery access changes resend command trees. An unreadable Fabric file keeps the active policy (defaults at start) and is named once. Policy logs list gallery access and deny lists.

BERs extract presentation before queued submission using frame light. Storage/Singles share `GridStackBER`, `CubeGrid`, and `CubeRenderHelper`, caching until content, rotation, or profile changes (time-dependent models freeze). Bar caches geometry/UVs/tints until content or resources change; contents scatter like a chest's. Profiles resolve user, resource pack, then measurement. `ItemCapture` owns quads, tints, and render types; measurement uses vanilla extents. Special features disqualify 2-D projection. Item-atlas art caches 2,048 recent stacks; failures draw `stack_cube_error` until reload. Block mode submits native features, else FIXED for non-model blocks. Measured caches key format, packs, and mod versions. `/ss write changed` keeps malformed entries and refuses an unreadable file. Data format: 101.1.

2-D axis-ratio selection. Cache format 4.

## GameTests

`somestacks_gametest` is excluded from `build`. `GameTestCatalog` lists each shared test once, calling its check through per-loader `LoaderHooks`; each loader's `SomeStacksGameTests` registers it and its native tests in `TEST_FUNCTION`. Timeouts and environments are `test_instance` JSON. Checks click via vanilla block use; automation uses `GameTestScaffold.Automation`. Fabric adds a Common Protection provider; NeoForge tests its place and click events. `/ssclienttest` checks callbacks, capture/geometry, GUI extents, caches, queued rendering, atomic update rejection.

