<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — code orientation

## Project shape

Java 17 / Minecraft 1.20.1; package `com.github.crittscott.somestacks`, id `somestacks`. Baselines: Forge 47.4.10, Fabric Loader 0.16.14 / API 0.92.11+1.20.1.

`common` bundles in both loaders; platform services install before initialization. Fabric mixins: no refmap.

Three block/entity types; no items, menus, recipes:

| Block | Block entity | Local storage |
| --- | --- | --- |
| `storage_stack_block` | `stack_be` | 27 item stacks |
| `singles_stack_block` | `singles_stack_be` | 64 single items in a 4 x 4 x 4 grid |
| `bar_stack_block` | `bar_stack_be` | 64 bars in eight alternating layers |

## Code map

| Area | Responsibility |
| --- | --- |
| `StackBlock`, `block/*StackBlock` | Base: light, water, no loot, facing, placement state, dynamic shapes, `use`, comparators; subclasses: fresh-cell support, removal |
| `StackBlockEntity`, `block/*StackBE` | Inventory, NBT, sync, light, batching, rotations, run caches, per-cell deposit/shape |
| `StackRun`, `StoragePile`, `SinglesColumn`, `BarColumn` | Run bounds, flat slots, headroom, growth gate, comparators, publication, movement |
| `StackItemStorage` | Block-local slots, admission, and NBT persistence |
| `CubeGrid`, `util/*CubeIdx`, `ViewRay` | Cell geometry/rotation, support; `ViewRay` cell targeting |
| `ServerConfig` | Immutable `Settings`, `Setting` file declaration, reader/saver, deny sets |
| `PlatformServices`, `ServerLifecycle` | Loader paths/version/reach/transport/authority; shared session and sync |
| `client/renderconfig` | Client profiles, modes, offsets, JSON codec |
| `WorldEdits`, `EditAuthority` | Placement queries and transactions, adjacent protection, automated removal |
| `StackInteractions`, `StackGestures`, `ServerGestureState` | Gestures, click classification, targeting, synced mode/modifier |
| Loader entry points, registries, network | Native registration; common IDs and block properties; lifecycle/transport |
| Forge/Fabric `*RunItemStorage` | Whole-run native storage views |
| `common/.../client` | Renderers, profiles, measurement, bar textures, `ClientRenderCommands` |
| `SsCommand`, `RenderGalleryGenerator` | Server admin, galleries, gallery/dump namespace choice |

## Loader integration

| Concern | Forge | Fabric |
| --- | --- | --- |
| Metadata | `META-INF/mods.toml` | `fabric.mod.json`, `somestacks.mixins.json` |
| Entrypoints | `SomeStacksForge`, client `ForgeClientSetup` | `SomeStacksFabric`, client `FabricClientSetup` |
| Networking | `SimpleChannel` protocol 6; mismatch rejected | Protocol 6 login query; missing-mod/version-mismatch messages, English fallbacks; client JOIN rejects bad handshake; `FabricPacket` types |
| Gestures | `Block.use`; LOWEST `RightClickBlock` for sneaking/adjacent/claimed-stack item DENY | `Block.use`; late `UseBlockCallback` for sneaking/adjacent; air-click mixin |
| Client commands | `RegisterClientCommandsEvent` | `ClientCommandRegistrationCallback` plus server pass-through |
| Rendering | Shared BERs through registration/render seams | Shared BERs through Renderer API-aware seams |
| Automation | Whole-run `IItemHandler` capabilities | Whole-run Transfer API `Storage<ItemVariant>` providers |
| Server policy | Native `ForgeConfigSpec` TOML, reload events | `FabricServerConfig` TOML; JSON migration |
| Player protection | Vanilla plus interaction/place events | Vanilla plus `UseBlockCallback`; CPA for adjacent deposits |
| Automated edits | Vanilla plus place/break events | Vanilla, break callbacks, CPA/FTB/OPAC placement queries |

Naming: entry points `SomeStacks<Loader>`; other loader files `<Loader><Job>`, same job on both. `*ClientSetup`: backends, renderers, key, reload listeners. `*ClientEvents`: gestures, client commands, join/leave sync reset, measured-cache saving. `*ClientNetworking`: sender, policy receive, Fabric handshake.

## Runtime and movement

Entities do not tick. Mutations schedule publication and Storage settlement; structural edits invalidate cached run bounds. Comparators read the run; light and waterlogging are local.

- `StoragePile` fills bottom-up, grows. Settlement consolidates (`ItemOps.consolidate`), sorts by id/damage/tags/count, copies only rewritten slots, packs, and trims empty tops unless permanent/protected. Extraction schedules settlement; breaking drops local contents and splits runs. Publication skips piles emptied by trimming.
- Singles/Bar `StackRun.insertAt` fills one named empty position `*CubeIdx.isGrounded` supports. `SinglesColumn` extraction shifts one visual column down across rotated seams, carrying item rotation. Cleanup trims empty tops; breaking leaves the column above.
- `BarColumn` uses positional overlap support and alternating axes. Player extraction/removal cascades unsupported bars; automation backfills from the topmost bar.

`Containers.dropItemStack` drops contents regardless of `doTileDrops`; `BarStackBE.DropBatch` consolidates copied drops per block.

`StackItemStorage` persists local inventory in block-entity NBT stamped with `DataVersion`:

| Type | Saved data |
| --- | --- |
| Storage | `Items`, `Permanent` |
| Singles | `Items`, one `CubeRotations` entry per cell |
| Bar | `Items` |

Unreadable, out-of-range, or duplicate-slot entries stay verbatim in `Items.SetAside`, retried each load, logged. Storage loads split entries above 64 into free slots, then `SetAside`.

Storage permanence follows the base. Storage/Singles use `horizontal_facing`; getters are pure. Storage growth keeps the base facing; gesture joins prefer below, then above. Native placement keeps its facing; `onPlace` inherits permanence only. Singles gravity preserves item rotation.

Client `load` uses `loadClientUpdate`: current `DataVersion`, valid slots/items/rotations. Update tags drop `Permanent` and `SetAside` (both rejected), block-item `Items`, and book `pages`.

## Admission, automation, and edits

`BlockType` owns admission and policy messages: Storage takes nonempty items; Bar requires `BarStackBE.INGOTS`; Singles excludes it. Mod denial applies to players/automation; exact-item denial applies to players. Internal moves and saves bypass admission.

Adapters read `advertisedStack` (run, else local slot) and `slotLimit`/`admits`; Fabric admits once per call. `ForgeCapabilityAttachment` uses `LazyOptional` invalidation. Fabric caches adapters per entity (`FabricStorageOwner`); all sides/blocks share the base ledger. Singles/Bar allow one extraction position per transaction. Views include headroom; retained Fabric views resolve on access. Growth checks run fresh; Forge sees a claim veto only at commit, then the run refuses automation growth for that tick. `StackRun.beginAutomationEdit` refuses reentrancy.

`WorldEdits.mayPlace` is the one placement gate: height, replaceability, `mayUseItemAt`, border/spawn, `EditAuthority.mayPlace`; `placeChecked` adds obstruction; gestures and `StackRun.canGrowSpace` ask it first. Null actors are loader fake players with `EditAuthority.AUTOMATION_PROFILE`. Forge uses place/break events, snapshot rollback, and `onPlace`/`markAndNotifyBlock` publication, refusing reentrancy and foreign capture.

Fabric removal asks Common Protection API, then `PlayerBlockBreakEvents`. Fabric `mayPlace` ANDs the bundled Common Protection API, `FtbChunksProtection`, and `OpacProtection`; adjacent deposits also ask `canInteractBlock`.

Checked edits emit `BLOCK_PLACE`/`BLOCK_DESTROY` only on success. Removal checks `blockActionRestricted`, then uses `removeBlock` (fluid stays) with the original actor/state/entity; Fabric sends `CANCELED` on veto, `AFTER` on success. Cleanup from a player's extraction, toggle, or break (`playerWillDestroy`) uses that player; otherwise automation. Successful gestures emit `BLOCK_CHANGE` unless extraction removed the block.

## Player interaction and networking

`Block.use`/`handleExistingStack` handles permanence, deposit/top placement, and extraction, else `PASS`; loader events route sneaking torch rotation and other-block clicks through `handleUnroutedClick`; rotation and permanence require `mayBuild`. `ClientGestures.airClick`/`blockClick` claim clicks via `StackGestures`, as the server decides, sending changed mode/modifier state first; canceled Forge clicks and Fabric's `gesture_sync` phase sync too. Reconnect resets sync; logout/start/stop clear gesture state and sound pacing. With the modifier down the client consumes main-hand item use (cycling the mode at air); the server refuses it.

`StackInteractions` has one deposit and one extract path through `StackBlockEntity` (`depositFromHand`, `extractIntoHand`, targets along `ViewRay.through`); `StackBlock.firstDepositShape` preflights new blocks, so first placement/deposit is atomic and awards the placed-block criterion. `BlockType` picks sounds from `CommonRegistry.Sound`. Unhandled stack clicks pass; sneaking/off-hand use does not mutate. Adjacent deposits check both positions and guard recursion.

`SomeStacksCommon.PROTOCOL_VERSION` versions both transports; `StackMode` and Forge messages have explicit wire ids. Fabric negotiates during login and resets acceptance per connection. `ConfigSyncPkt` sends flags and both namespace lists; network-thread decoding rejects invalid counts/namespaces, duplicates, and trailing data. Client-thread `ClientServerSettings` replaces one immutable snapshot and advances a newly disabled selected mode. Gesture handlers ignore disconnected players.

## Configuration and presentation

`ServerConfig.Setting` declares each field once; Forge's spec and `FabricServerConfig` build from it. Forge publishes on the server thread; Fabric rereads its world or instance file on `/ss reload`. Unreadable or over-limit policy starts on defaults; reload keeps current policy and fails. Commands save active policy. Publication drops malformed namespaces; limits: 256 names of 256 characters. Only changed client policy syncs (one broadcast); login always sends it. `ServerLifecycle.reloadPolicy` is the one reload path; it resends command trees on gallery-access change and logs changes.

Galleries (off, permission 3 by default) build over ticks, skip denied items, bypass protection.

Resources (`common/src/main/resources`):

- `somestacks:ingots` item tag: Bar admission; galleries read it on demand.
- `assets/somestacks/sounds.json`: the `CommonRegistry.Sound` events.
- `assets/<namespace>/item_render_overrides/*.json`: Storage/Singles profiles.
- `assets/<namespace>/textures/bars/*.json`: Bar textures/tints.

`CubeGrid` caches geometry/quarter turns; setters normalize rotations, updates reject invalid ones. `BarCubeIdx` shares rendering/targeting shapes; Singles/Bar unions optimize per rebuild. Profile precedence: user -> pack -> measurement; offsets use `RenderOffset`. Failed flat capture logs once and draws `stack_cube_error` until reload. Measurement errors log once per item and reload. Bar caches sprites/UVs; derived tints use the first GUI quad, on first render. Bar mappings load sorted, absent items skipped; overrides skip absent namespaces. Warnings name files; reload/edits clear caches.

Flat models use 2-D, others 3-D. Measurement captures `ItemRenderer.renderStatic` vertices; `gui3d` is a loader seam.

`measured_cache.json` keys by format/packs/versions. `/ss item` edits memory; `/ss write changed` saves, keeping malformed user entries verbatim, refusing while the file is unreadable; namespace forms write output-only profiles.

## Tests

`somestacks_gametest` is a dev-only mod per loader. Shared checks (`common/src/gametest`) click through vanilla block use (`InteractionChecks.use`) and reach automation through `GameTestScaffold.Automation`. `GameTestCatalog` lists each shared test once; each loader's `SomeStacksGameTests` generates them with one `@GameTestGenerator` and its `*GameTestSupport.HOOKS`. Loader-native `@GameTest`s: Forge config, protection events, use-first; Fabric TOML/JSON migration, login, Transfer, protection callbacks, CPA.

