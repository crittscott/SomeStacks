# Server administration

## The config file

Server policy is stored in documented TOML; loader-specific locations are:

- **Forge:** `<world>/serverconfig/somestacks-server.toml`, managed and watched by Forge.
- **NeoForge:** `config/somestacks-server.toml`, with optional `<world>/serverconfig/somestacks-server.toml` overrides, managed and watched by NeoForge.
- **Fabric:** `config/somestacks-server.toml` supplies instance defaults; `<world>/serverconfig/somestacks-server.toml`, when present, overrides it for that world. The instance file is created with defaults when missing; only the file in use is read. Every setting has an explanation. After editing the active file, run `/ss reload`. Malformed fields use their defaults and are logged with the file name. A file that cannot be read or parsed is logged with its name; at startup the world runs on the complete defaults, and `/ss reload` reports failure and keeps the active policy.

`/ss deny` and `/ss gen` edits update the running values and save the file immediately. If the file cannot be written, the command says so and the log names the file and the reason; the change stays in effect until the server stops, so repeat it after fixing the file.

| Setting | Section | Default | Effect |
| --- | --- | --- | --- |
| `max_pile_height` | `piles` | `8` | Maximum blocks in one vertical Storage pile, Singles column, or Bar column. Bounds both hand placement and automated growth. Range 1–64. |
| `enable_storage_stack_block` | `stacks` | `true` | When false, no new Storage Stacks are placed or grown. Existing ones keep working. |
| `enable_singles_stack_block` | `stacks` | `true` | The same for Singles Stacks. |
| `enable_bar_stack_block` | `stacks` | `true` | The same for Bar Stacks. |
| `disable_mods` | `compatibility` | empty | Namespaces whose items players and automation may not put into stacks. |
| `disable_items` | `compatibility` | `evilcraft:broom_part` | Item ids refused on player deposits. Automation is not affected. The default lists items that crash clients when drawn. |
| `placements_per_tick` | `render_gallery` | `64` | Blocks the gallery commands place per tick, floor included. |
| `enabled` | `render_gallery` | `false` | Whether `/ss gallery` and `/ss ingotgallery` can be run at all. |
| `required_permission_level` | `render_gallery` | `3` | Permission level `/ss gallery` and `/ss ingotgallery` require. Range 0–4. |
| `gen_mods` | `render_gallery` | empty | Namespaces the `list` gallery forms and `/ss write list` build, in alphabetical order. |
| `gen_items` | `render_gallery` | empty | Items `/ss gallery items` builds a row from. |

Disabling a type, mod, or item bars *new* contents. Anything already stored can still be taken out.

On every loader, an existing world JSON policy (`<world>/serverconfig/somestacks-server.json`) is migrated once to `<world>/serverconfig/somestacks-server.toml` before the world's policy is read; the original is retained as `somestacks-server.json.migrated`. An existing world TOML takes precedence and the JSON is left in place. JSON that cannot be migrated is retained for repair, and the server does not start until it is fixed or removed. Custom `compatibility.ingots` entries, in a migrated JSON or one left beside a world TOML, are logged for transfer to a data-pack item tag.

The server log records the active policy, including whether the gallery commands are enabled, their permission level, and their placements per tick, at startup and whenever it changes. The line begins "Loaded" when the world's file was applied at startup, "Using default" when it could not be read or its settings were rejected (a warning saying why comes first), "Reloaded" after `/ss reload` or a loader config event, and "Changed" after `/ss deny` or `/ss gen`.

## Ingots

What a Bar Stack holds is the item tag `somestacks:ingots`: ingots and bricks, despite the name. Singles Stacks take everything allowed that the tag does not, so widening one narrows the other by exactly as much. There is no config setting or command for it; it is ordinary data-pack data.

The shipped tag includes `#c:ingots`, `#forge:ingots`, and `#c:bricks` (all optional, so a missing one is ignored) plus a hand-picked list of vanilla and modded ingots and brick items. Blocks made from bricks, such as `minecraft:bricks` or brick stairs, are not included. Bricks draw with a brick-shaped bar texture rather than the ingot one. Child tags such as `c:ingots/iron` count only when the parent tag includes them, which the loaders' conventional tags normally do.

To change it, add a data pack to the world, e.g. `<world>/datapacks/my_ingots/`, containing `pack.mcmeta` and `data/somestacks/tags/item/ingots.json`:

```json
{
  "replace": false,
  "values": [
    "examplemod:steel_ingot",
    { "id": "#othermod:alloys", "required": false }
  ]
}
```

- `"replace": false` adds to the shipped list. `"replace": true` discards it, so the tag holds only what you list.
- An entry is an item id or `#` and a tag id. Mark entries from mods that may be absent `"required": false`; a missing required entry makes the whole tag fail to load.
- You cannot remove a single entry from the shipped list. To drop one, use `"replace": true` and list everything you want to keep.

Run `/reload` to apply the change. Items already in a stack stay where they are; the tag only decides what new deposits a Bar or Singles Stack accepts. `/ss ingotgallery` shows what the current tag accepts.

### Coming from 1.21.1

If an older world's `<world>/serverconfig/somestacks-server.json` contains `compatibility.ingots`, move those entries into a data-pack item tag. That field is not used for admission. On server start the mod logs a warning that names any entries in it other than the old defaults (`#forge:ingots*`, `#c:ingots*`, `#somestacks:ingots`, which the shipped tag already covers). Move those entries into a data pack as shown above, then delete the field to stop the warning. A `*` pattern such as `#forge:ingots*` cannot go into a tag; list the parent tag or the specific child tags instead.

## Permissions

The server side of `/ss` is an administrator's tool. Most of it is gated by vanilla's **Level 2**, the gamerule and world-editing level. `/ss item` and `/ss write` are the exception: they run entirely on the player's own client, change only that player's view and files, and need no permission.

The two gallery commands overwrite a region of the world outright without the protection checks a placement gesture answers to, so they answer to server config instead of a fixed level: `render_gallery.enabled` (`false` by default — both commands are refused until an admin turns this on) and `render_gallery.required_permission_level` (default `3`, the server-administration level an operator holds under the default `op-permission-level`).

The gallery commands also require a **player** rather than the console, because they build where the sender stands.

`/ss help` is available to everyone. Its translated usage forms and access descriptions remain visible even when the player cannot run the command.

## Command reference

| Command | Gate | Purpose |
| --- | --- | --- |
| `/ss item <item> <mode> [<scale> [<x> <y> [<z>]]]` | Anyone, client-local | Set how one item is drawn, in your own view, in memory. |
| `/ss item <item> reset` | Anyone, client-local | Drop your entry for that item. |
| `/ss write changed` | Anyone, client-local | Save what `/ss item` set to `config/somestacks/item_overrides.json`. |
| `/ss write <modid \| all \| list>` | Anyone, client-local | Dump resolved profiles to `config/somestacks/generated_overrides/`. |
| `/ss gallery <modid \| all \| list \| items>` | `render_gallery.required_permission_level` (default 3), in game; disabled by default | Build Storage Stack render galleries. |
| `/ss ingotgallery <modid \| all \| list>` | `render_gallery.required_permission_level` (default 3), in game; disabled by default | Build Bar Stack render galleries. |
| `/ss gen mod add\|remove\|list <modid>` | Level 2 | Edit the gallery namespace list. |
| `/ss gen item add\|remove\|list <item>` | Level 2 | Edit the gallery item list. |
| `/ss deny mod add\|remove\|list <modid>` | Level 2 | Edit the disabled namespace list. |
| `/ss deny item add\|remove\|list <item>` | Level 2 | Edit the disabled item list. |
| `/ss reload` | Level 2 | Refresh policy and synchronize changed client settings; report players online. |
| `/ss help [<command>]` | Anyone | Command forms, gates, and detail. |

Command edits to the four text lists update both the running server and the config file, so a later save cannot undo them.

Item ids are checked against the registry when added to a list. Mod namespaces are trimmed, lowercased, validated, and deduplicated; the mod need not be installed. Each mod list allows at most 256 unique namespaces of at most 256 characters. Malformed file entries are logged and omitted. A replacement exceeding either limit is rejected as a whole, retaining the active policy (defaults at startup); rejected command additions and reloads report failure.

### `/ss reload`

Refreshes server policy and sends client settings only when their synchronized values change. Fabric rereads the active `somestacks-server.toml`. Forge and NeoForge read the values published by their native TOML config lifecycle. Gallery enablement or permission changes refresh connected players' command availability. The confirmation reports players online, rather than packets sent; a successful reload returns command success even when nobody is online. Over-limit namespace policies, and on Fabric a file that cannot be read or parsed, leave the previous active policy intact and the command reports failure. This command does not reload render resources or data packs: use a resource reload for rendering changes and vanilla `/reload` for the ingot tag.

### Render galleries

A gallery is a review tool: a single-layer field of stacks over a uniform sandstone floor, built east of you, one column per namespace or item group with that group's rows running north. Each stack shows one layer — nine items for Storage, eight bars for Bar.

Galleries **overwrite** their floor and stack positions directly and do not apply the protection checks a placement gesture answers to. That is why they are disabled by default and, once enabled, default to a permission level above the rest of `ss`. A gallery covering every loaded mod in a large pack is tens of thousands of placements; `placements_per_tick` spreads that over ticks.

## What the server tells the client

On login and whenever synchronized settings change, the server sends each player the three stack-type enable flags and the namespace lists the client needs. The disabled-item list and the pile settings stay server-side. The ingot tag reaches clients the vanilla way, with the other item tags.

Item appearance is client resource data. To give players shared render profiles or Bar textures, ship them in a server resource pack.

## Protection and claim mods

On all three loaders, every placement and growth answers to one check: build limits, replaceability, the placing player's build permission (in Adventure mode, the held item's `can_place_on`; automation counts as a builder), border, spawn protection, and obstruction. Rotating a stack and toggling a pile's permanence also need build permission, so Adventure players cannot do either, and an Adventure player who empties a stack leaves the empty block standing, as they could not break it by hand. Deposits and extractions stay open to them, as a container's would. Player gestures use the real vanilla interaction pipeline. Forge/NeoForge fire native placement events before publishing new blocks, restoring full snapshots on denial. When a player deposits through a neighboring block into an adjacent Singles or Bar Stack, Forge/NeoForge first post a right-click event (`PlayerInteractEvent.RightClickBlock`) for that destination stack, so a claim mod can refuse the deposit there; other mods that listen for right-clicks receive this event too. Because a claim that refuses only through the placement event answers when the placement fires, a hopper or pipe may be offered the space above a full stack in such a claim and then be refused when it inserts; the stack stops offering that growth for the rest of the tick. Fabric queries Common Protection API for destination interaction, placement, growth, and removal. The API is bundled and required; claim mods provide its permission rules. Fabric additionally queries FTB Chunks directly for placement, growth, and deposits through a neighboring block when it is installed, and its automation acts as Fabric API's fake player, which claim mods can treat as a machine. NeoForge retains its direct FTB Chunks placement query alongside native events. At startup the log lists the protection mods queried directly, or `none detected`; Common Protection API's presence there does not show that a claim mod has registered with it.

Blocks the mod removes during cleanup fire native break hooks: Forge/NeoForge `BreakEvent`, or Fabric's `PlayerBlockBreakEvents` lifecycle plus Common Protection API break queries. Player cleanup retains the player actor, including the Bar collapse or Storage trimming that a player's break causes; automated or mixed deferred Storage edits use `[SomeStacks]`. A refused removal leaves the empty block standing. Extracting the final Single or Bar emits destruction only when cleanup succeeds; a surviving block emits change.

The gesture payload carries placement mode and modifier state; actions use vanilla block-use packets and their actual hit results. The server validates the main hand, spectator state, held item, target, support, enablement, height, obstruction, and edit authority. Cell targeting is recomputed server-side along the reach ray through the hit point.

## Saved item recovery

Saved stacks record the game data version. Preceding-release item NBT and component-format items migrate when loaded, along with layout rotation and permanence. Entries that cannot be read remain in saved recovery data and retry on later loads. Automatic cleanup keeps blocks containing recovery data so an apparently empty pile cannot erase those entries.
