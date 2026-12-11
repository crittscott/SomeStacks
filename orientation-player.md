<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — player-facing behavior

Current behavior; see `orientation-code.md` for structure.

Three storage blocks; no block items, recipes, creative entries, or screens. Depositing creates a stack; emptying normally removes it.

Minecraft 1.21.11 on Forge, NeoForge, and Fabric. Client/server builds must match (Fabric's refusal names which). Fabric needs Fabric API and Common Protection API; the build includes the latter library.

## The three stack types

| Type | Capacity per block | Contents | Character |
| --- | --- | --- | --- |
| **Storage Stack** | 27 item stacks | Any allowed item | Bulk storage that merges, sorts, packs, grows and shrinks |
| **Singles Stack** | 64 items | Allowed non-ingots | A 4 x 4 x 4 display grid, one item per cell |
| **Bar Stack** | 64 items | Data-pack-defined ingots and bricks | Eight alternating layers of bars |

A vertical same-type run shares one inventory. Default height limit: 8 blocks (216 Storage slots, 512 Singles/Bar positions).

## Controls

The Stack Modifier is held `V` by default, rebindable under **Options -> Controls -> Some Stacks**.

Hold `V` and right-click air to cycle placement mode: Storage, Singles, Bar, Toggle Permanent. The mode shows above the hotbar and skips disabled types. It determines new blocks, leaving existing stacks unchanged. On Forge/NeoForge the cycle does not use the held item.

| Gesture | Result |
| --- | --- |
| Hold `V`, right-click air | Cycle placement mode |
| Hold `V` + item, right-click a stack | Deposit into that stack, whatever the selected mode |
| Hold `V` + item, right-click another block | Place the selected type against that face and make the first deposit; an allowed adjacent Singles/Bar Stack can instead receive the deposit |
| Right-click a stack, no `V`, no Shift | Extract the nearest stored item on the view ray |
| Toggle Permanent mode, hold `V`, empty hand, right-click a Storage Stack | Toggle whether that pile keeps empty blocks |
| Shift-right-click a Storage/Singles Stack with a redstone torch | Rotate that block's layout 90 degrees |
| Shift-right-click an occupied Singles cell with a soul torch | Rotate that item 90 degrees |

Forge/NeoForge allow deposits into adjacent Singles/Bar Stacks after consulting destination protection; aiming through an empty grounded cell at its support, whether an ordinary block or a full stack below, fills that cell. Fabric checks destination permission through Common Protection API providers.

Only the main hand acts; torches are not spent. Rotation shows above the hotbar; sound plays at most once per 4 ticks per player. Storage/Singles turn with structures. Sneaking keeps ordinary use except for torch gestures and the empty-hand permanence toggle, which works whatever the off hand holds. Modified clicks with no stack gesture keep ordinary held/off-hand use; plain extraction attempts remain consumed.

## Depositing and placing

Creating a stack, or growing a Storage pile by depositing, counts as placing a block for advancements; automated growth does not. Placement and first deposit are atomic: the item must be valid, the cell supported, the final shape unobstructed, the target replaceable, the run within its height limit, and the edit permitted. Failure leaves nothing behind. Ordinary placement replaces the clicked block when vanilla's placement context allows it, including grass and thin snow.

Placement in water waterlogs the stack. A top-face deposit onto an occupied or unsupported top cell adds a new block above the run, of the selected type; different types can sit beside or atop one another, and only contiguous same-type blocks share a run.

In creative mode, deposits do not reduce the held stack.

Deposits are rejected when the server has disabled the item's mod or exact item id; existing contents stay extractable. Items the selected type does not accept simply do nothing: Bar takes only items in the `somestacks:ingots` tag, Singles takes everything allowed that Bar does not.

## Extracting

Plain right-click targets the nearest rendered item on the view ray inside the clicked block.

- Storage: as much of the targeted stack as the hand can hold.
- Singles: one item.
- Bar: one bar, and any bars left unsupported above it collapse and drop. Stored Bar contents scatter like a chest's, even with block drops disabled.

The main hand must be empty or hold matching items/components with room. Plain clicks are consumed even when extraction fails.

Breaking or replacing a stack block drops its local contents; no block item drops. Storage runs above and below the gap settle independently. Removing a Bar Stack also removes the support seam beneath the Bars above it, so those collapse.

## Per-type behavior

### Storage

27 stacks shown as a 3 x 3 x 3 grid; the art does not change with count. A contiguous pile is one inventory: deposits merge into compatible partial stacks first, fill from the base up, and grow upward when full and allowed. Each scheduled settlement merges exact identities, restores stack sizes, sorts, packs down, and removes empty top blocks.

Storage is the only type with a permanence mode. A permanent pile keeps empty blocks; a temporary pile trims empty blocks from the top and vanishes when emptied. A redstone torch rotates one block's 3 x 3 x 3 layout, not the pile.

### Singles

64 items, one per cell in a 4 x 4 x 4 grid. An item currently valid for Bar is invalid here. Every item needs support: the lowest block's bottom layer rests on the world, every other cell rests on the one directly below, and support follows the same visible column across a block seam even when the two blocks have different rotations.

A deposit goes only into the cell the view selects; it does not search the column. Removing an item drops every occupied cell above it in that visible column down one layer, across seams, keeping each item's rotation; other columns and preexisting gaps are untouched. Empty top blocks remove themselves.

A redstone torch rotates a whole block; a soul torch rotates only the aimed item. Per-item rotation stays with the item when gravity moves it.

### Bar

64 server-approved ingots appear as cuboids in eight crossed layers of eight. Resource packs supply textures/tints instead of item models.

Every bar above the bottom layer must overlap a bar directly below, and support crosses a seam between adjacent Bar blocks. Removing a bar, or breaking a Bar block, drops every bar that loses support. Bars do not rotate.

## Shared block behavior

- **Water:** all three are waterloggable.
- **Light:** each cell holding a glowing `BlockItem` contributes a quarter of its light level (integer division); contributions add, capped at 15. Storage item count does not matter.
- **Pistons:** all three block piston movement.
- **Collision:** Storage is a full block. Singles and Bar collide only on occupied cells or bars; their empty space does not suffocate or fog the camera, but mobs treat the whole block as unpathable.
- **Targeting:** Singles and Bar have selection outlines around occupied cells or bars. Aiming through empty space can target a block behind the stack; empty stacks have no outline.
- **Sounds:** deposits, extraction, and rotations use registered Some Stacks sound events with specific subtitles; resource packs can replace them per type and action in `sounds.json`.

## Automation

Every block exposes the whole run on all sides: `IItemHandler` on Forge, transactional `ResourceHandler<ItemResource>` on NeoForge, and Transfer API on Fabric. Slots number from the bottom block up.

| Type | One slot | Slot limit |
| --- | --- | --- |
| Storage | one inventory slot | The smaller of 64 and the item's own maximum |
| Singles | one display cell | 1 |
| Bar | one bar position | 1 |

Storage advertises current positions plus one block of headroom below the height limit; headroom insertion can grow the run. Growth is refused when the type is disabled, the space is unreplaceable or blocked, a height limit is reached, or edit authority refuses the automation actor; growth a placement event vetoes is not offered again that tick. Automation acts as `[SomeStacks]`.

Storage insertion is positional at the call, then the next settlement packs and sorts. Singles and Bar accept only the exact empty supported position named. For extraction, Storage removes from the named slot then settles, Singles uses player-extraction gravity in one column, and Bar moves the topmost bar into the hole, avoiding the collapse.

Reentrant automation during another structural mutation is refused and can be retried next tick. On NeoForge and Fabric, all accesses to one run share staged contents until commit, across sides and blocks; aborts change nothing. Later operations see earlier ones, so one transfer can fill a layer and then the one above. Singles and Bar allow one structural extraction position per transaction, refusing other pending positions and further insertion.

## Comparators

A comparator reads the fill of the entire run, not just one block:

```text
0 when empty, otherwise floor(fill * 14) + 1
```

Storage counts each slot as a fraction of its legal stack size; Singles and Bar count occupied positions; a full run gives 15.

## Server configuration

Forge and NeoForge use loader-managed `somestacks-server.toml`, with per-world overrides under `<world>/serverconfig/`; file edits are picked up by the native config lifecycle. Fabric uses documented TOML defaults at `config/somestacks-server.toml`, reread by `/ss reload`.

| Setting | Default | Effect |
| --- | --- | --- |
| `piles.max_pile_height` | `8` | Maximum height of every same-type run, 1-64 |
| `stacks.enable_*_stack_block` | `true` | When false, blocks new placement and growth of that type |
| `compatibility.disable_mods` | empty | Refuses new items from listed namespaces in gestures and automation |
| `compatibility.disable_items` | `evilcraft:broom_part` | Refuses exact items in player deposits only; the default lists items that crash clients when drawn |
| `render_gallery.enabled` | `false` | Enables `/ss gallery` and `/ss ingotgallery` |
| `render_gallery.required_permission_level` | `3` | Permission level those two commands need |
| `render_gallery.placements_per_tick` | `64` | Throttles gallery construction |
| `render_gallery.gen_mods` / `gen_items` | empty | Namespace and item lists used by the `list` and `items` gallery forms |

Disabling types, items, mods, or ingot categories preserves contents. Clients receive enable flags on login and reload, skip disabled types when cycling, and leave a type that becomes disabled.

## Commands

`/ss` combines server administration with local render-authoring tools.

| Command | Permission | Purpose |
| --- | --- | --- |
| `/ss help [command]` | anyone | List or explain commands |
| `/ss item ...` / `reset` | anyone; client-local | Change how one item appears on that client |
| `/ss write changed\|<modid>\|all\|list` | anyone; client-local | Save changed item profiles, or generate complete profile files |
| `/ss gallery ...` / `/ss ingotgallery ...` | `render_gallery.required_permission_level`; off by default | Build Storage or Bar render galleries |
| `/ss gen ...` / `deny ...` | level 2 | Edit gallery lists or disabled lists; say when an edit could not be saved |
| `/ss reload` | level 2 | Refresh policy and synchronize changed client settings; Fabric rereads TOML |

Galleries build east over sandstone, one alphabetized column per mod over several ticks, skipping disabled mods/items. Fabric defaults malformed TOML fields; Forge/NeoForge validate TOML. A Fabric file that cannot be read keeps the active policy on reload (defaults at startup). Edit ingot classification in `somestacks:ingots`; `/reload` applies it.

## Item appearance

Storage and Singles show items in four modes: `2d` (flat art), `3d` (the FIXED renderer), `gui` (the inventory renderer), and `block` (a BlockItem's state, falling back to `3d`). Profiles also set scale and a three-component offset. A `2d` item whose model throws shows a red "ERR" cube until the next resource reload; the client log names the item.

Resolution order is local override, resource-pack data, then automatic measurement. A server resource pack can distribute profiles; local overrides keep priority. Measured results cache in `config/somestacks/measured_cache.json` until packs, mod versions, or a reload change.

`/ss item` changes the client's in-memory layer; `/ss write changed` saves it to `config/somestacks/item_overrides.json` and refuses while the file is unreadable. Namespace forms write whole files to output-only `config/somestacks/generated_overrides/`. Servers cannot run these or request writes.

For Bar appearance, resource packs map item ids to textures and tints under `assets/<namespace>/textures/bars/*.json`, with missing tints derived from the item's sprite and color. Bar mappings are not synchronized; different packs may show different bars.

## Extension points

- Data pack: edit `somestacks:ingots` to classify Bar items. The shipped tag includes optional `c:ingots`, `forge:ingots`, and `c:bricks` tags plus explicitly listed ingots and bricks; child tags are included only through normal tag composition.
- Resource pack (format 75; data packs use 94.1): action sounds (`sounds.json`), render profiles, and Bar mappings as above.
- Server: distribute Storage/Singles profiles and Bar mappings through a server resource pack.

## Protection and validation

Gestures honor vanilla block-use, loader results, build limits, obstruction, border and spawn protection. Forge/NeoForge consult destination interaction protection for neighbor deposits; Fabric consults Common Protection API for neighbor deposits, placement, growth, and removal. Removal honors game-mode block restrictions, and rotation and permanence need build permission, so Adventure players cannot rotate, toggle permanence or remove empty blocks, and a gesture protection refuses does not fall back to item use. Automation uses `[SomeStacks]`; player cleanup retains the player, mixed Storage cleanup uses automation. Forge/NeoForge publish accepted placements and restore denied snapshots without neighbor updates. All loaders fire native break hooks. Surviving edits emit sculk-detectable change; removing the final Single/Bar emits only destruction there.

The server checks hand, spectator/protection, item, target, support, enablement, height, and obstruction, and picks cells on the ray.

## Saved worlds

A world saved by the preceding 1.21.8 release upgrades its stored items on load; no older release is supported. Unreadable items stay saved and return when readable into a free valid slot. Warnings include dimension and position; failed retries warn once per location per server session.

Mod lists: 256 namespaces, 256 characters each; excess preserves policy. Reload reports online players and succeeds with none.

