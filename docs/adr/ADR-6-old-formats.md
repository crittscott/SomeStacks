# Old saved-data formats: input for ADR-6

Inventory of everything the present mod has saved in a world, made 2026-12-16 from the mod's own source and Git history. No platform source was read. Statements about what Minecraft or a loader does are marked **[platform]** and are questions for the Librarian, not facts.

## Terms and path abbreviations

- **Data version**: the integer Minecraft gives each of its versions, used to choose the conversions its data fixer applies. The mod's code uses 3465 for 1.20.1 and 3955 for 1.21.1.
- **Set-aside entry**: a saved item entry that could not be put in a slot and is kept unchanged under the key `SetAside`.
- **Layout rotation**: the quarter turn of a whole Storage or Singles block. **Cube rotation**: the quarter turn of one Singles item.
- `~` = `common/src/main/java/com/github/crittscott/somestacks`. A citation starts with a version directory (`26.3/~/…`) or a Git revision: `0.8.0:` = commit `40355746`, `0.8.2:` = tag `v0.8.2`, `45db548f:` = that commit. File names without a directory: `StackBlockEntity`, `StorageStackBE`, `SinglesStackBE`, `BarStackBE`, `StackDataMigration`, `StackBlock` and the block classes are in `~/block/`; `StackItemStorage`, `QuarterTurns`, `CubeGrid` and the `…CubeIdx` classes in `~/util/`.

## 1. Block entity data

### 1.1 Formats and who wrote them

| Format | Version | Written by | Released? |
|---|---|---|---|
| **A** | 0.8.0 | Minecraft 1.20.1 | Probably. Commits `36a279a6` "Prep for release" and `40355746` "Create curseforge page" (2026-08-25), `mod_version=0.8.0`. 1.21.1's tests call 1.20.1 "the preceding release" (`1.21.1/common/src/gametest/…/AutomationAndPersistenceChecks.java:740`). There is no tag. |
| **B** | 0.8.2 | Minecraft 1.21.1 | Yes. Tag `v0.8.2`, the repository's only tag; the PRD calls it released (`redo/PRD-final.md:9`, CF-12 at `:246`). |
| **B2** | 0.8.2 | Minecraft 1.21.3 waypoint, commit `45db548f` (2026-10-03) | Not known. Jars exist in `jars/0.8.2/`. No release record found. |
| **C** | 0.8.3 | Minecraft 1.20.1, present code | Not established, see below. |
| **D** | 0.8.3 | Minecraft 1.21.1 to 26.3, present code; also the 1.21.4 waypoint of 0.8.2 (`907252df`) and the waypoints 1.21.5, 1.21.6, 1.21.9 (`8cb2dd0c`, `0b260ebd`, `9f3b9571`) | Not established, see below. |

Whether 0.8.3 has been released is contradictory in the sources. The PRD says "0.8.3 if it ships first" (`redo/PRD-final.md:246`) and there is no tag. The checkouts say "The mod is released for" all ten versions (`1.20.1/CLAUDE.md:79`), and 26.1's documents call "1.21.11 (0.8.3)" the preceding release (`26.1/dev/mod/orientation-player.md:178`). Jars for all ten versions are in `jars/`. The jars were not opened; which commit each was built from is inferred from dates.

### 1.2 Block entity type ids

The same in every format and version: `somestacks:stack_be` (Storage; not `storage_stack_be`), `somestacks:singles_stack_be`, `somestacks:bar_stack_be`. `1.20.1/~/CommonRegistry.java:36,39,42`; `:29,32,35` in the other nine; `0.8.2:fabric/…/FabricRegistry.java:50,53,57`, same lines in 0.8.0.

### 1.3 Keys

"Yes" means written. The `Items` key of the block entity holds a compound, and inside it another `Items` key holds the list.

| Key | Type | Blocks | Meaning | A | B | B2 | C | D |
|---|---|---|---|---|---|---|---|---|
| `DataVersion` | int | all | Minecraft data version at save | – | – | yes | yes (3465) | yes |
| `Items.Items` | list of compounds | all | one entry per occupied slot | yes | yes | yes | yes | yes |
| `Items.Size` | int | all | slot count | yes | yes | yes | – | – |
| `Items.SetAside` | list, only when not empty | all | set-aside entries, unchanged | – | – | yes | yes | yes |
| `Rotation` | int | Storage, Singles | layout rotation | yes | yes | yes | – | – |
| `Permanent` | boolean (byte) | Storage | this block's permanence | yes | yes | yes | yes | yes |
| `CubeRotations` | int array, 64 | Singles | cube rotation per slot | yes | yes | yes | yes | yes |

Each entry of `Items.Items` has `Slot` (int) and the item:

| Item form | Keys | Formats |
|---|---|---|
| Item tag form | `id` string, `Count` byte, `tag` compound (optional) | A, C |
| Component form | `id` string, `count` int, `components` compound (optional) | B, B2, D |

Write code:

- A: `0.8.0:StackItemStorage.java:141-155`, `StorageStackBE.java:317-321`, `SinglesStackBE.java:515-522`, `BarStackBE.java:457-459`.
- B: `0.8.2:StackItemStorage.java:151-164`, `StorageStackBE.java:318-323`, `SinglesStackBE.java:516-524`, `BarStackBE.java:459-461`.
- B2: `45db548f:StackDataMigration.java:37`, `StackItemStorage.java:29-31,156,162`, `StorageStackBE.java:327-328`, `SinglesStackBE.java:523,527`.
- C: `1.20.1/StackBlockEntity.java:788-793`, `StackItemStorage.java:243-259`, `StorageStackBE.java:217-218`, `SinglesStackBE.java:322-326`.
- D:

| Version | `StackBlockEntity` | `StackItemStorage` | `Permanent` in `StorageStackBE` | `CubeRotations` in `SinglesStackBE` |
|---|---|---|---|---|
| 1.21.1 | 823-837 | 227, 257-263 | 236 | 213 |
| 1.21.4 | 797-799 | 227, 258, 263 | 236 | 213 |
| 1.21.8 | 818-820 | 262, 293, 298 | 236 | 214 |
| 1.21.11 | 777-779 | 264, 296, 301 | 235 | 213 |
| 26.1 | 777-779 | 263, 294, 299 | 235 | 216 |
| 26.1.1 | 777-779 | 268, 300, 305 | 234 | 216 |
| 26.1.2 | 778-780 | 261, 293, 298 | 235 | 214 |
| 26.2 | 780-782 | 265, 296, 301 | 233 | 213 |
| 26.3 | 773-787 | 277-298 | 234 | 213 |

### 1.4 Meaning of the values

- **Slots are local to the block**: Storage 0–26, Singles and Bar 0–63. The cell order is the same in 0.8.0, 0.8.2 and the checked present versions: Storage and Singles `y * layer + z * edge + x`, from the bottom; Bar by layer, then row, with a layer's own number of bars along X (`0.8.0:` and `0.8.2:SinglesCubeIdx.java:239,272`, `StorageCubeIdx.java:95`, `BarCubeIdx.java:253`; `1.20.1/CubeGrid.java:69,133`, `BarCubeIdx.java:197`; `26.3/CubeGrid.java:91,153`, `BarCubeIdx.java:186`).
- **Rotation**: 0 north, 1 west, 2 south, 3 east in the present conversion to block state (`26.3/QuarterTurns.java`, `1.20.1/StackBlockEntity.java:547-564`). The cell turning for 0–3 is the same in all of them (`0.8.0:` and `0.8.2:StorageCubeIdx.java:79`, `26.3/CubeGrid.java:108`). In C and D layout rotation is in the block state, see part 4.
- **Rotation values in A and B are not checked**: they are stored as `rotation % 4` (`0.8.0:StorageStackBE.java:126`), so a negative value is possible; present code normalizes.
- **Permanence** is saved per Storage block. The lowest block of the pile decides, and settling (repacking a pile's contents) copies its value to the others (`26.3/~/block/StoragePile.java:167-186,447-460`). Blocks of one pile can therefore hold different values on disk.
- **Not saved by any format**: pile height, position in the pile, the mod's version, or a version number of the mod's own format. The player's stack mode is not saved either.
- An item that cannot be encoded makes the present code throw `IllegalStateException` while saving that block entity (`26.3/StackBlockEntity.java:776-784`, `StackItemStorage.java:283-288`). What the game then does with the chunk is **[platform]**.
- The loaders may add their own keys beside the mod's (`ForgeData`, `ForgeCaps`, `NeoForgeData`, `neoforge:attachments`; survey PF-31). The mod's code writes none of them itself.
- The client update is a separate, reduced form of C and D: no `SetAside`, no container or book contents (`26.3/StackBlockEntity.java:794-806`, `StackItemStorage.java:57-61,271-275`). In A and B it was the full saved form (`0.8.2:StorageStackBE.java:336-340`). It is not on disk.

### 1.5 Examples

Written by hand from the code above, not copied from a world. The game's own keys (`id`, `x`, `y`, `z`) are left out.

```
A, Storage:  {Items:{Size:27, Items:[{Slot:0, id:"minecraft:iron_sword", Count:1b, tag:{Damage:5}}]}, Rotation:1, Permanent:1b}
B, Singles:  {Items:{Size:64, Items:[{Slot:0, id:"minecraft:brick", count:1}]}, Rotation:1, CubeRotations:[I; 2,0,…]}
B, partly converted, see 2.2: the block entity still has form A
B2, Storage: {DataVersion:<1.21.3>, Items:{Size:27, Items:[…], SetAside:[…]}, Rotation:1, Permanent:0b}
C, Storage:  {DataVersion:3465, Items:{Items:[{Slot:0, id:"…", Count:1b, tag:{…}}]}, Permanent:1b}
D, Storage:  {DataVersion:3955, Items:{Items:[{Slot:0, id:"…", count:1, components:{…}}],
              SetAside:[{Slot:3, id:"missingmod:thing", count:4}]}, Permanent:1b}
D, Bar:      {DataVersion:3955, Items:{Items:[{Slot:0, id:"minecraft:iron_ingot", count:1}]}}
```

## 2. What the present code accepts on load

### 2.1 Per version

| Present code for | No `DataVersion` | Item tag form (`Count`) | `Rotation` key |
|---|---|---|---|
| 1.20.1 | Accepted. `DataVersion` is never read from disk; there is no conversion code (`StackBlockEntity.java:695-713`) | Its own form | **Ignored; layout rotation is lost** (reading removed in `21aeb70f`) |
| 1.21.1 | Taken as 3955 (`StackDataMigration.java:46,374`) | Recognized per entry: byte `Count`, no `count`; fixed from 3465 (`:48,437,476-479`), also when the block is stamped with the current version (`:380,463-473`) | Put in the block state, then removed (`:408-415`; `StackBlockEntity.java:623-669,707-711`) |
| 1.21.4 | Taken as 3955 (`:46,374`) | **Not recognized.** Fixed only when the block's `DataVersion` is 3465 | As 1.21.1 (`:400-407`; `StackBlockEntity.java:618-638,674-679`) |
| 1.21.8 | Taken as 3955 (`:49,398`) | As 1.21.4 | As 1.21.1 (`:424-429`; `StackBlockEntity.java:630-647,691-694`) |
| 1.21.11 to 26.3 | **Taken as the current version, so nothing is fixed** (1.21.11 `:389-393`; 26.1, 26.1.1 `:392`; 26.1.2 `:391`; 26.2 and 26.3 `:390`) | As 1.21.4 | **Ignored; layout rotation is lost** |

- Conversion passes each entry of `Items` and `SetAside` through Minecraft's data fixer as an item, then writes the mod's `Slot` back (`26.3/StackDataMigration.java:423-450`). The mod's own keys are not changed by it. The block is then marked for saving.
- `Size` is ignored by all present versions.
- 1.21.1 applies a saved `Rotation` only after the chunk is ready, through a queue (`1.21.1/~/SomeStacksServer.java:31,205-215`).
- The documented support is only for the immediately preceding release (`1.21.1/dev/code-review.md:16`, `26.1/dev/mod/orientation-player.md:178`). The losses in the table at 1.21.11 and later follow from that when a world skips versions.

### 2.2 1.20.1 items inside later worlds

0.8.2 converts 1.20.1 items one entry at a time, when `count` is absent, from 3465 (`0.8.2:StackItemStorage.java:35,191-201`). It does so only when the chunk loads. Chunks not loaded since the upgrade still hold form A. The owner's decision records this (`1.21.1/dev/mod/mod-review-decisions.md`, heading "Saved data"). So a released 0.8.2 world can hold **A and B in different chunks, both without any version mark**.

### 2.3 Cases the present conversion leaves unconverted

1. **An A chunk opened first in 1.21.4 or later.** It is fixed from 3955, or not at all, never from 3465. The result depends on how Minecraft reads an entry with `Count` and no `count` **[platform]**. The mod's own count check treats a missing `count` as 1 (`26.3/StackItemStorage.java:84`).
2. **A missing mod's 1.20.1 entry.** 1.21.1 replaces an entry only if the fixed result can be read (`1.21.1/StackDataMigration.java:450-453`). Otherwise the raw item tag form stays in `SetAside`, inside a block stamped 3955. 1.21.4 and later then fix it from 3955.
3. **An entry on which the data fixer throws.** The raw entry is kept, but the block is stamped with the current version, so 1.21.4 and later do not try it again (`26.3/StackDataMigration.java:408,444-448`).

Cases 2 and 3 share a cause: one `DataVersion` per block, none per set-aside entry.

## 3. Unreadable items, overfull stacks, forbidden states

| Case | 0.8.0, 0.8.2 | Present code |
|---|---|---|
| Item cannot be read (for example, its mod is missing) | Empty slot; **lost at the next save** (`0.8.0:StackItemStorage.java:157-166`, `0.8.2:…:184`) | Entry kept unchanged in the block's `SetAside`, with a warning naming place and ids (`26.3/StackItemStorage.java:237-274,316-345`; 1.21.1 `:226-264`; 1.20.1 `:304-327`) |
| Slot out of range | Ignored; **lost at the next save** (`0.8.2:…:183`) | `SetAside` |
| Slot used twice, missing or not an int | Not examined | `SetAside`; in 1.20.1 a missing `Slot` reads as 0 |
| List entry that is not a compound | Not examined | 1.21.1 and 1.21.4: dropped by the typed list read (`1.21.1/StackItemStorage.java:229-231`). 1.21.8 and later: kept (`26.3/…:48-69,254-260`) |
| Storage stack over the limit | Not split at load | One legal stack stays, the rest goes to free slots of the same block, then `SetAside` (`26.3/…:76-165`; 1.21.1 `:61-151`; 1.20.1 `:278-327`). From 1.21.1 the split runs only if some `count` is above 64 (`26.3/…:80-91`), so 64 of an item limited to 16 is not split by itself |
| Singles or Bar entry with count above 1 | Not split at load | Not split at load |
| `CubeRotations` of wrong length | Ignored, all zero (`0.8.2:SinglesStackBE.java:506-510`) | All zero (`26.3/SinglesStackBE.java:196-206`; 1.20.1 `:309-318`) |
| Floating Singles, unsupported Bars, empty Singles or Bar blocks | – | Loaded as they are; not corrected until an edit (`26.3/SinglesStackBE.java:146-158`, `~/block/SinglesColumn.java:230-264`) |
| Item the present policy forbids | – | Loaded; policy is not checked at load |

**Where recovered items are kept**: only in the block's own `Items.SetAside`. No version has a level-wide or world-wide file. NeoForge's registered attachment `run_resources` is described in code as "Runtime-only" (`1.21.11/neoforge/…/NeoForgeRegistry.java:52`).

**When they return**: at a later load, only to the original slot, only if it is empty. Settling refills slots, so an entry may never return (20/C 19).

**What is still lost in present code**:

- **Breaking the block, in every version.** Only live slots drop; set-aside entries go with the block (`26.3/~/util/ItemOps.java:61-68`, `StackBlockEntity.java:590-606`; 1.21.1 `:602-604`; 1.20.1 `StorageStackBlock.java:99`, `SinglesStackBlock.java:98`).
- **Automatic removal of an emptied block, in 1.20.1.** `removeChecked` has no check for set-aside entries (`1.20.1/~/server/WorldEdits.java:259-279`), although the changelog says cleanup preserves such blocks (`1.20.1/CHANGELOG.md:21`). The other nine versions check (`~/server/WorldEdits.java:225` in 1.21.1, 1.21.4, 1.21.8; `:241` or `:242` later).

## 4. Block states

Block ids, the same everywhere: `somestacks:storage_stack_block`, `somestacks:singles_stack_block`, `somestacks:bar_stack_block` (`1.20.1/~/CommonRegistry.java:27,30,33`; `:20,23,26` in 1.21.1 and 26.3; `0.8.2:fabric/…/FabricRegistry.java:23,32,41`, same in 0.8.0).

| Property | Values | Storage | Singles | Bar | Default |
|---|---|---|---|---|---|
| `light` | 0–15 | all formats | all formats | all formats | 0 |
| `waterlogged` | true, false | all formats | all formats | all formats | false |
| horizontal facing | north, south, west, east | C, D | C, D | never | north |

- A, B and B2 have only `light` and `waterlogged`: `0.8.0:StorageStackBlock.java:43,50-56`; `0.8.2:StorageStackBlock.java:45-58`, `SinglesStackBlock.java:52-66`, `BarStackBlock.java:53-67`; `45db548f:StorageStackBlock.java:58`, `SinglesStackBlock.java:66`, `BarStackBlock.java:67`.
- C: `1.20.1/StackBlock.java:65-66`, `StorageStackBlock.java:49-51`, `SinglesStackBlock.java:47-49`. D: `light` at `StackBlock.java:60-61` (1.21.1), `:59-60` (1.21.4, 1.21.8), `:56-57` (1.21.11 to 26.3); facing at `:173-175` (1.21.1), `:173-174`, `:169-170`, `:170-171` (26.1.1), `:168-169` (26.2, 26.3).
- Facing is Minecraft's `HORIZONTAL_FACING`. Its saved name is believed to be `facing` **[platform]**. How Minecraft loads a state that lacks a newly added property is also **[platform]**; the present code relies on getting the default.
- Bar has no rotation in any saved format. The PRD makes Bar Stacks rotatable (BR-5), so there is no old value to read for it.

## 5. Server policy and other files

### 5.1 Policy files

| File | Written by | Place |
|---|---|---|
| `somestacks-server.json` | 0.8.0, 0.8.2, every loader | `<world>/serverconfig/` (`0.8.0:fabric/…/SomeStacksFabric.java:46-47`, `forge/…/SomeStacks.java:73-74`; `0.8.2:fabric/…/SomeStacksFabric.java:48-49`, `forge/…/SomeStacks.java:80-81`, `neoforge/…/SomeStacksNeoForge.java:78-79`) |
| `somestacks-server.toml`, Fabric | 0.8.3 | `config/` of the instance, created with defaults; `<world>/serverconfig/` replaces it if present (`1.20.1/…/FabricServerConfig.java:137-175`, `1.21.11/…:33-53`) |
| same, Forge | 0.8.3 | `<world>/serverconfig/` (`1.21.1/docs/server-admin.md:7`) |
| same, NeoForge | 0.8.3 | `config/` of the instance; `<world>/serverconfig/` replaces it if present (`1.21.1/docs/server-admin.md:8`, `dev/mod/mod-platform-notes.md:48`) |
| `somestacks-server.json.migrated` | 0.8.3 | the JSON, renamed, beside the world TOML |

Sections and keys (`0.8.2:~/ServerConfig.java:165-186,194-227`; TOML `1.21.1/~/ServerConfig.java:349-501`, `26.3/…:361-523`):

| Section | Keys |
|---|---|
| `piles` | `max_pile_height` (1–64, default 8) |
| `stacks` | `enable_storage_stack_block`, `enable_singles_stack_block`, `enable_bar_stack_block` |
| `compatibility` | `disable_mods`, `disable_items`; JSON only: `ingots` (0.8.2), `ingot_tags` (0.8.0, `0.8.0:~/ServerConfig.java:172,201`) |
| `render_gallery` | `enabled` (false), `placements_per_tick` (64), `required_permission_level` (0–4, default 3), `gen_mods`, `gen_items` |

### 5.2 Migration from JSON to TOML

If the world TOML exists, it wins and the JSON stays. Otherwise the JSON is converted, the TOML written, the JSON renamed. Malformed fields take defaults and numbers out of range are limited to the range. An unreadable JSON stops the server with a message naming both files (`1.21.1/~/ServerConfigMigration.java:48-203`). Custom `ingots` are only reported in the log (`:39,109-112`); `ingot_tags` is not looked for.

| Version | Fabric | Forge | NeoForge |
|---|---|---|---|
| 1.20.1 | yes (`FabricServerConfig.java:149-176`) | **no** (`ForgeServerConfig.java:78`) | – |
| 1.21.1 | yes (`:41`) | yes (`mixin/ServerPolicyMigrationMixin.java:30`) | yes (`:29`) |
| 1.21.4 to 26.3 | yes (`:41` to `:43`) | **no** | **no** |

In the "no" cells of 1.21.4 and later, the only call is the log report about ingots (`~/SomeStacksServer.java:62` or `:65`), and defaults apply silently. The documents of those versions say the opposite, "On every loader" (`1.21.4/docs/server-admin.md:29`, `26.3/docs/server-admin.md:30`).

### 5.3 Instance files, not in the world

Client: `config/somestacks/item_overrides.json`, `generated_overrides/*.json`, `measured_cache.json` (`1.21.1/~/client/ItemRenderOverrides.java:62-71`, `client/measure/AutoRenderProfiles.java:244`). 0.8.2 also read `config/somestacks/server_item_overrides/*.json` on the server (`0.8.2:~/ServerOverridesLoader.java:25`); present code has no mention of that directory.

No other world file was found.

## 6. Known data-loss bugs

"Evidence" is in `redo/failure-analysis/`.

| Bug | State | Source |
|---|---|---|
| D49: 1.21.1 port saved and sent only `{Slot:n}`; all contents lost | Fixed `fe6f9f5c`, 2026-09-05, before 0.8.2 | `evidence-git-history.md:72` |
| D50: older saves not converted; fixed separately in several versions | Fixed `364a9849` (before 0.8.2), then `45db548f`, `21aeb70f`, `2d8d8245`, `a81361bd`, `f7ccdb18`, `72a4d092` | `evidence-git-history.md:73` |
| D07: losses between simulated and real automation transfers | see source | `evidence-git-history.md:30` |
| 20/C 16: `/setblock`, `/fill`, `/clone … move`, structures spill or duplicate contents | Open; unverified in 1.21.1 | `evidence-review-records.md:83`, `issues.md:20` |
| 20/C 18: set-aside items deleted when the block is broken or cleaned up | Breaking: open everywhere. Cleanup: open in 1.20.1 | `evidence-review-records.md:85`; part 3 |
| 20/C 19: set-aside item never returns once its slot is refilled | Open | `evidence-review-records.md:86`; part 3 |
| 20/C 54: lava may destroy Singles and Bar Stacks | Open; unverified in 1.21.1 | `issues.md:21` |
| 20/C 90: migrated Fabric world policy hides the instance file | see source | `evidence-review-records.md:117` |
| 0.8.0 layout rotation lost in 0.8.3 for 1.20.1 | Open; new in this inventory. The release-format test does not check it (`1.20.1/common/src/gametest/…/CapabilityAndPersistenceChecks.java:168-255`) | part 2.1 |
| 1.20.1 entries in `SetAside`, or in chunks first opened in 1.21.4 or later, are not converted from 3465 | Open; new | part 2.3 |
| JSON policy silently ignored on Forge (1.20.1, 1.21.4 and later) and NeoForge (1.21.4 and later) | Open; new for 1.21.4 and later. 1.20.1 Forge was known (`redo/PRD-original.md:279`) | part 5.2 |

Two further records, 20/C 17 and 20/C 74, are at `redo/failure-analysis.md:43`.

## 7. Points the rebuild must decide

**Which data to accept**

1. Which formats must each Minecraft version read? AR-20 says every earlier format (`redo/principles.md:284-287`); CF-12 says the latest release for the same Minecraft version (`redo/PRD-final.md:246`).
2. Were 0.8.3, or the 0.8.2 jars for 1.21.3 and 1.21.4, ever given to players? Does the answer change what must be read?
3. Must a 0.8.0 or 0.8.2 world open correctly when it goes straight to 1.21.11 or later?
4. Which data version does a block without `DataVersion` have, given that A and B both lack it?
5. Is an item in tag form recognized by its keys, in every version and also inside `SetAside`?
6. Must 1.20.1 read the `Rotation` key?

**The new form**

7. Are the old ids, key names and nesting kept, or is there a new form beside them? What marks the new form?
8. Must an older mod version be able to open data the rebuild saved?
9. Are `light`, `waterlogged` and facing kept as block state properties, with the same names?
10. Where is Bar rotation saved, and what does an old Bar Stack get?
11. Where is permanence saved, now that it belongs to the pile? What if old blocks of one pile disagree?
12. How are the new states of ADR-2 (pending blocks, not yet published, lost support, contents waiting to drop) saved, and what do old blocks get for them?

**Set-aside items**

13. When, and by what step, do old in-block `SetAside` entries move to the storage of CF-13? ADR-5's second review says loading changes nothing outside the block entity (`redo/adr/ADR-5-review-round-2.md:81`).
14. What is kept with each entry: its own data version, dimension, position, slot, cube rotation, time?
15. What happens to entries when the block is broken, blown up, replaced by a command or copied by a structure? Can copying duplicate them?
16. If conversion of an entry fails, is it tried again in a later version, and how is that known?
17. Where does a recovered item go if its slot, block or dimension no longer exists?

**Invalid contents**

18. Are stacks above the item's own limit split at load, at 64, or at the first edit?
19. What happens to Singles and Bar entries with a count above 1?
20. What happens to entries that are not compounds, and to `CubeRotations` of the wrong length?
21. Are floating Singles, unsupported Bars and empty blocks corrected? When, and what if the neighbouring chunk is not loaded?
22. If one item cannot be encoded at save, what is saved, and what happens to the rest of the block?

**Policy files**

23. On which versions and loaders is the 0.8.0 and 0.8.2 JSON converted?
24. Are `ingots` and `ingot_tags` converted, reported or ignored?
25. Which file is the world's policy on each loader, and is the difference on NeoForge kept?
26. If both JSON and TOML exist, or a `.json.migrated` already exists, which counts?

**For the Librarian** (not answered by `redo/survey/INDEX.md` as of 2026-12-16; related: PF-26, PF-27, PF-31, and the item codec entry at `redo/survey/shared-names.md:134`)

27. What does Minecraft do with a saved block state that lacks a new property, or has an unknown one?
28. What is the saved name of `HORIZONTAL_FACING` in each version?
29. From 1.21.1 on, how is an item entry with `Count` and no `count` read, with and without the data fixer, and from which data version?
30. Does Minecraft's own chunk upgrade change the mod's block entity data or its nested items? Does it alter `DataVersion` inside a block entity?
31. What happens to the chunk when a block entity throws while saving, in each version? PF-27 answers this only for loading: the error is logged and the block entity is dropped.
