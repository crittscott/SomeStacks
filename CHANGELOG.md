# Changelog

## 0.8.3 — Minecraft 1.20.1

For Fabric and Forge.

### Changed

- Stack gestures use vanilla block interactions, with deposit, extraction, and rotation targets selected by the server from the clicked point and line of sight. Only the main hand acts.
- Placement, neighboring-stack deposits, growth, and cleanup respect protection checks. Automated edits use `[SomeStacks]`; cleanup caused by a player retains that player's attribution.
- `/ss item` and `/ss write` run locally without operator permission. Item render profiles resolve local overrides first, then resource packs, then automatic measurement. Servers distribute profiles through their server resource pack instead of server override files.
- Stack actions use registered sound events with subtitles, customizable through resource-pack `sounds.json`. The old data-pack sound mappings are removed.
- Server policy uses `somestacks-server.toml` on every loader, with the same settings, ranges, and explanations on both. On Fabric, existing world JSON policy migrates automatically; the original is retained as `somestacks-server.json.migrated`. Existing TOML takes precedence.
- Bar Stacks accept ingots and bricks through the `somestacks:ingots` item tag alone. The `compatibility.ingots` setting and `/ss ingot` command are removed; move custom entries into a data pack. On Fabric, existing custom entries are logged during config migration.
- `/ss reload` refreshes server policy and synchronizes changed client settings. Use vanilla `/reload` for item-tag changes.

### Added and fixed

- Bar Stacks render bricks with their own brick-shaped bars. Blocks made from bricks remain excluded.
- Stack placement, removal, and content changes emit vibrations for sculk sensors.
- Saved items record their data version and migrate on load. Unreadable items remain in saved recovery data and retry on later loads; cleanup preserves blocks containing recovery data.
- Singles and Bar selection outlines follow occupied cells, allowing clicks through empty space.
- Item rendering caches prepared profiles and presentations, refreshes them after edits or resource reloads, and displays a red "ERR" cube when a flat item model fails to render.
- `/ss write changed` never overwrites a render override file it could not read, and keeps entries it cannot use exactly as written.
- `/ss deny item add` and `/ss gen item add` complete item ids from a bare name, as vanilla commands do. `/ss gen mod list` shows the list in alphabetical order, the order galleries use.
- Holding the Stack Modifier never uses the main-hand item, including after a block click no gesture handles (for example while sneaking), so food, bows, thrown items, and buckets no longer appear to act and then resync.
- A selected placement type the server disables moves to the next enabled mode at once. Placing a disabled type, or depositing into a full Storage pile at maximum height, now explains the refusal above the hotbar.
- On Fabric, the Stack Modifier no longer cycles the mode while breaking a block or steering a boat. On Forge, another mod that handles a right-click on a block first keeps it on the client as it already did on the server.
- Stacks no longer send nearby players the contents of stored shulker boxes and other filled containers, or the pages of stored books, which they never drew.
- In Adventure mode, a Storage deposit that grows the pile follows the same rule as placing a stack: the held item's `CanPlaceOn` list.
- In Adventure mode, stacks follow vanilla's build rule: torch rotations and the permanence toggle do nothing, and an emptied stack stays standing unless the held item's `CanDestroy` list allows breaking it. Deposits and extraction still work.
- On Fabric, `/ss reload` of a policy file that cannot be read keeps the current policy and reports the failure instead of switching to defaults. Startup still falls back to defaults, and the log names the file and the cause.
- On Fabric, a client with a different Some Stacks version is told the versions differ instead of being told to install the mod.
- On Fabric, items drawn by special renderers (shields, chests, banners, beds, heads) are sized in stacks from what they draw, as on Forge. Measured item sizes are rebuilt once.
- On Fabric, another client mod that takes a right-click on a stack no longer leaves the server reading an old placement mode.
- `/ss gallery` accepts a mod name in any letter case, as `/ss write` does.
- On Forge, a tool that acts on blocks before they are used (such as a modded wrench) no longer acts first on a stack click Some Stacks handles; the stack gesture applies, as on Fabric.
- Server logs list the disabled mods and items by name, name the items set aside from a stack, and count only the Bar textures and render overrides that took effect.
- Placing a stack against grass, snow, or another replaceable block replaces it instead of placing one block further out.
- Storage slots hold at most 64 items for players, automation, and settlement alike; saved Storage stacks above 64 split into free slots, then into set-aside storage, when the world loads.
- A click on a stack that runs no gesture is no longer used up: with the Stack Modifier and an empty main hand, the off-hand item is used as usual, and with the Stack Modifier and an item in Toggle Permanent mode, the item's use on the block (such as placing it) applies, though the Stack Modifier still keeps the main-hand item from being eaten, thrown, or drawn. Extraction attempts are still consumed.
- Rendering Bar Stacks reuses prepared presentation between frames.
- Network protocol 6: client and server must both run this version.
- Expanded loader GameTest coverage for interactions, protection, automation, persistence, and migration.

### Protection integrations

- Fabric bundles Common Protection API 1.0.0 (nested in the jar; no separate install) and queries it for placement, growth, neighbor deposits and interaction, and removal, so claim mods are respected without a separate install; FTB Chunks and Open Parties and Claims remain optional direct integrations. Protection checks no longer simulate right-clicks that other mods could act on. Forge uses native interaction, placement, and break hooks.
