# ADR-6: Saving and loading

## 1. The question

How are stacks saved, how does a world saved by 0.8.x load without losing anything, and what happens to an item that can't be read?

It must satisfy PRD CF-12 to CF-15, CO-17 and SB-14, the principles QA-5, AR-4, AR-11, AR-13, AR-14 and AR-20, ADR-2 §4 (which state is saved) and ADR-5 §5 (the load method changes nothing outside the block before it is in a server's world).

## 2. Decision in brief

1. **Each block saves its own contents**, in one new form. Block names, block entity names and block properties stay as 0.8.x saved them.
2. **Every version of the mod reads every form 0.8.x has saved**, with the same code. Nobody has to open a world in one version before another.
3. **How old an item is, is decided by the item itself**, not only by a mark on the block, so a 1.20.1 stack of 64 is not read as one item.
4. **A block read from an old form is saved once in the new form**, so each old chunk is converted once.
5. **Loading and saving never fail as a whole.** A problem with one item affects that item only.
6. **An item that can't be read goes, unchanged, to one list for the world**, in a file of the mod's own. The file is always written first. Only then does an item leave a block or reach a player.
7. **The old JSON settings are converted on every loader**, by one piece of code.

**Example.** A world from 0.8.2 is opened in 26.3 for the first time. One Singles block, turned to face west, was last saved in 1.20.1. It holds 20 bricks and a gem from a mod that is gone. The bricks load and face as before. The gem goes to the world's list with its place, and a log line names it. If that mod is installed again later, the gem returns to the block the next time its chunk loads.

### Glossary

Earlier ADRs' terms keep their meaning.

- **Data version** — the number Minecraft gives each of its versions. Saved data carries it, so that later versions know what to convert.
- **Data fixer** — the part of Minecraft that converts data saved by an older version.
- **Saved form** — the names and arrangement in which the mod saves a block. 0.8.x saved five, A to D in `ADR-6-old-formats.md`.
- **Entry** — the saved data of one slot: the item, its slot and, for Singles, its rotation.
- **Set aside** — kept as an unchanged entry outside the block, because it can't be read or has no place (PRD CF-13).
- **Set-aside list** — all such entries of one world, kept in one file.
- **Unread entry** — an entry that a block holds but couldn't put into a slot, until it is on the set-aside list.
- **Marking a chunk for saving** — telling Minecraft that the chunk has changed, so that it is saved at the next opportunity (PF-131). Nothing is sent to players or neighbors.

## 3. Evidence

| Fact | What it requires |
| --- | --- |
| Minecraft's conversion of a chunk leaves a mod's block data untouched, and nothing tells the mod how old the chunk was (PF-216). | The mod converts, and must see the age from its own data. |
| 0.8.0 and 0.8.2 saved no version. A world of 0.8.2 can hold items in the 1.20.1 form and the 1.21.1 form (`ADR-6-old-formats.md` §2.2). | No single assumption for a block without a mark is right. |
| A 1.20.1 item has the key `Count`, a later one `count`. Read unconverted, the 1.20.1 form gives one item without data, and no error (PF-213). | Recognize the form by these keys. |
| Minecraft converts one saved item with one call, the same in all versions. Data labeled too old can be damaged (PF-215). | Convert item by item. Never convert twice. |
| When part of an item can't be read, Minecraft returns the item without that part. Only a direct call shows the error (PF-213). | Ask for the error, and set the whole item aside. |
| An unreadable count becomes 1 without an error in most versions (PF-213). | Read the count ourselves. |
| A mod can keep a raw entry exactly as it was (PF-214). | Set-aside entries are unchanged. |
| If loading a block entity fails with an error, its data is gone at the next save (PF-220). If saving one fails, Fabric doesn't save the whole chunk, and Forge and NeoForge lose that block's contents (PF-221). | Neither may fail. |
| Minecraft's storage for a mod's world data: from 1.21.4, a file that can't be read is overwritten with an empty one at the next save. Vanilla, Fabric and Forge write straight into the file, so a crash can damage it. The upgrade to 26.1 leaves a mod's file at the old place (PF-217 to PF-219). | Not suitable for items that must not be lost. |
| After a crash, a chunk can be newer than such a file, or older (PF-218). | The order of writing must be chosen so that nothing is lost. |
| A block gets its saved data before it has a world when its chunk loads, and after that when a command or structure places it (PF-222). The save method is also called when nothing is being saved (PF-223). | Loading has two steps. Saving changes nothing. |
| A saved block without a property gets the default value, without a log line (PF-226). | Old blocks face north until the saved rotation is applied. |
| In 0.8.x, a Singles item's own rotation counts from north; the block's rotation moves the item to another place but doesn't turn it (0.8.2 `SinglesStackBER`, 26.3 `CubeRenderHelper.java:418-475`). The PRD counts it from the block (SB-12). | Convert the number. |
| The upgrade to 26.1 leaves an unknown folder in the world folder where it is (PF-231). NeoForge 26.3 doesn't read `<world>/serverconfig` (PF-230). | The mod's own folder is safe. The mod reads the old JSON file itself. |
| One item that can't be written inside a box gives no partial result for the box (PF-229). | Each slot of a block is written on its own. |
| The only way to stop a server from starting is an error. In single-player, that closes the whole game with a crash report (PF-225). | A single-player world with an unreadable old settings file opens with default settings (§8). |

## 4. What a block saves

Everything is under one key, `Stack`, in the block entity's data:

| Key | Holds | When |
| --- | --- | --- |
| `Form` | the form number, starting at 1 | always |
| `DataVersion` | Minecraft's data version | always |
| `Entries` | for each occupied slot: `Slot`, `Item` in Minecraft's own form, and `Turn` for a Singles item that is turned | always |
| `Permanent` | yes | if permanent |
| `Unpublished`, `LostSupport` | yes | while so (ADR-2 §4) |
| `Pending` | for each pending block: its entries, its rotation and its actor | while there are any |
| `Unread` | unread entries, each with its own data version and `Turn` | until the list has them (§7) |

- **`Turn`** counts quarter turns counterclockwise seen from above, relative to the block, as 0.8.x's data does. SN-3's soul torch turns clockwise, so it takes 1 away. 0 is left out.
- **The names of blocks, block entities and block properties are 0.8.x's:** `light`, `waterlogged` and `facing`. Bar has `facing` (BR-5). An old Bar block faces north, which is how 0.8.x drew it. The default values must never change after the first release, because 26.3 saves a block in its default state without them (PF-226).
- **The item is under its own key,** so the mod's keys and Minecraft's never mix.
- **One key for everything** means that each version's shim only hands one piece of data over in each direction. The core does the rest, the same for all versions.
- **A higher form number than the mod knows** is read as the highest form it knows. Later forms may only add keys (§11).
- **The loaders' own data** in the block entity is kept, because the shim calls the method it overrides (PF-31).

**Saving an item can't stop the rest.** Each slot is written on its own, so a fault affects only its slot. If Minecraft can't write an item's data, the mod asks for the error and saves the part Minecraft could write. If there is no such part, it saves the item's name and count. The log names the item and the place. Do not let a write error through: it costs either all changes in the chunk or all contents of the block (PF-221).

**0.8.x can't read the new form.** It shows the stacks empty, and saves them empty. Going back to 0.8.x therefore needs a backup of the world, as going back to an older Minecraft does (§13).

## 5. Loading

There is one route for every kind of saved data: a chunk, a command, a structure, an item with block data (AR-4).

**Step 1: read.** This may happen before the block has a world. It changes only the block entity.

1. If `Stack` is there, read it. If not, read the old form (§6).
2. For each entry: find out how old it is, convert it, read it (below).
3. Put it into its slot. If the slot's number is impossible or already used, use a free slot of the block. If the count is more than the slot may hold, the rest goes to free slots of the same block (CF-14).
4. What can't be read, or finds no slot, becomes an unread entry. So does every entry 0.8.x had set aside (§6).

**Until step 2 has run,** a block read from an old form, or holding unread entries, gives and accepts nothing, in trials and in real calls (ADR-2 §8). Its save method writes the data it was given. So `/data get`, F3+I, `/clone` and saved structures see the old form until then. That does no harm, since every route reads it.

**Step 2: in the world.** It runs in the publish step of ADR-2 §7, which lists such a block when it enters a server's world or is loaded while there (ADR-2 §8):

1. **Before the publish step's own first step:** turn each block that an old form saved turned. The old rotation is added to the block's present `facing`, which is north in an old chunk, and something else only if a structure placed it turned. For a structure placed mirrored the direction is wrong; that is accepted, as such structures are rare. The same checks as for every other edit apply (ADR-2 §7).
2. Find the pile and arrange it, as ADR-2 §7 says.
   - **If any block of the pile came from an old form,** this one arrangement moves unsupported bars down, as when automation leaves a hole, and drops nothing (CF-12). Otherwise ADR-2 applies, and bars without support topple.
   - **Permanence:** among the blocks that came from an old form, the lowest decides. If the pile also has newer blocks, the two parts join as SB-13 says: permanent if either is.
3. Mark the chunk of each block that came from an old form for saving. Then the note "came from an old form" ends. Each old chunk is converted once.
4. Compare each entry the block read in step 1 with the entries of the set-aside list waiting for that position (§7, "From the list back").

The handing over of unread entries runs on its own (§7). A block holding unread entries doesn't count as empty, so ADR-2 §7 step 6 doesn't remove it.

### How old is an item?

| The entry has | Its data version is |
| --- | --- |
| `Count` as a number, and no `count` | 3465 (1.20.1), whatever mark the block has |
| neither of these, and the entry or block has a data version | that one |
| the same, and no data version anywhere | 3955 (1.21.1), since only 0.8.2 saved such data |

- If it is older than the running version, Minecraft's data fixer converts this one entry. Then it is read.
- In 1.20.1 nothing is converted. An entry in a later form can't be read there, and is set aside with its own data version. It returns when the world is opened in a later version.
- **Minecraft is asked for the item and for errors.** With any error, the whole entry is set aside unchanged. A sword isn't put into the stack without an enchantment whose mod is missing, because the enchantment would then be gone for good.
- **The count is taken from the saved number**, and the item is read with a count of one. So Minecraft's limit of 99 and its silent change to 1 don't matter. A missing count is 1, as in Minecraft. A count below 1 can't be read.
- **A conversion that fails with an error** leaves the entry as it was, with its old data version. It is tried again in the next version.
- **One case can't be detected:** 1.21.1 data that 0.8.3 stamped with a later version. It is tried with that number. If there is an error, it is set aside unchanged, which is the best possible result.

## 6. The old forms

One class, `OldForms`, knows the five old forms. It turns them into the same values that the new form gives. No other code knows that old forms exist.

| Old data | Becomes |
| --- | --- |
| `Items.Items` | the entries |
| `Items.SetAside` | unread entries, whether they can be read or not, so that CF-13's rules apply when they return |
| `Rotation`, 0 to 3 (0.8.0, 0.8.2) | the block's rotation for step 0: north, west, south, east |
| `CubeRotations` | each Singles entry's `Turn`: the old number minus the block's old rotation, modulo 4. The block's old rotation is `Rotation` in forms A, B and B2, and the block's `facing` in C and D. If the list is too short, the missing numbers are 0 |
| `Permanent` | permanence |
| `Items.Size` | ignored |

- Slot numbers mean the same places as in 0.8.x (`ADR-6-old-formats.md` §1.4).
- **Every Minecraft version reads all five forms (CF-12).** It is the same code everywhere.
- A Singles or Bar entry with a count above 1 is split into free slots, like any other.

## 7. Items that can't be read

### Where they are kept

In a file of the mod's own. This is an exception to AR-6's preference for Minecraft's own routes.

- Do not keep set-aside items in the block: they would be lost when the block is broken, and an emptied block could not be removed.
- Do not use Minecraft's storage for a mod's world data: it can overwrite a file it couldn't read, can leave a half-written file, and loses the file on the upgrade to 26.1 (§3).

### The file

`<world>/somestacks/set_aside.dat`, one for the whole world, in Minecraft's NBT format, with a form number. Every backup of the world includes it.

- **Writing:** on the server thread, with `SafeFile` (ADR-8 §5): to a second file beside it, which then replaces the first. A crash leaves either the old or the new file, and both are complete.
- **When:** at most once a second, at the end of a server tick in which something waits to be written, and once more when the server is stopping, before the levels are saved (PF-137). Until a write has succeeded, everything stays where it was.
- **If it can't be read at the start,** it is renamed to `set_aside.damaged-<date>.dat`, never overwritten, and a new list is begun. If it can't be renamed either, the mod keeps no list in this session, and blocks keep their unread entries. The log names the file, and operators are told when they join, as CF-3 does for settings.
- **If it can't be written,** nothing moves, and `/ss recovered give` says so. The log says it once, not at every try.

Each entry on the list has a number, the dimension and position, the stack type, the slot, `Turn`, the raw data with its data version, the date, the reason, and a state: *waiting*, or *handed out*, with the time.

### The write

Every move between a block or a player and the list happens in one call with the write, before any other code runs:

1. Each waiting move is checked again: the block is loaded and of the same type, or the player is online, and how much fits, worked out by a change that is discarded.
2. Only what can still move is changed on the list: new entries added, returning ones marked *handed out* with the time.
3. The file is written. If that fails, nothing moves, and everything waits for the next try.
4. The moves are made: blocks give up their entries and their chunks are marked for saving; items are inserted or given.

What can't move stays as it was. This runs at most once a second, at the end of a server tick in which something waits. It runs at once when a block holding unread entries is removed, and when the server is stopping. Steps 1 and 4 are run by `pile`, steps 2 and 3 by `SetAside`, in the same call. At a block's removal, the write covers that block's own entries only; returns into other blocks wait for the next end-of-tick write. A hand-out by `/ss recovered give` moves nothing into or out of a block, and `SetAside` runs it alone (ADR-9 §4.4).

### From the block to the list

- A block that holds unread entries puts its position on the server's list of moves. If it leaves the level before the write, it is taken off that list; its chunk still holds the entries.
- After the write, the publish step removes the block if it is now empty and its pile isn't permanent.
- **A crash after the write and before the chunk is saved** leaves the entry in both places. Step 4 of §5 then finds it (below).
- **Unread entries follow the contents** (SB-14). A removal that drops the contents hands them to the list, and the file is written at once. A removal or clearing that makes the contents vanish, such as `/setblock` or `/clone ... move`, removes them too, as it removes the contents of a chest. A copy made by `/clone` or a structure has its own, as it has its own contents.

### From the list back

- **By itself:** when a chunk loads, a waiting entry for a position in it is returned if a stack block of the same type stands there, and the entry can now be read. It is inserted as CF-13 says. "Its original block" can only mean a block of the same type at the same position, since the mod can't know more. That can be a block another player placed there later.
- **By command:** `/ss recovered give` (CO-17). If the file can't be written, it refuses with a message.
- **An entry also found in its block** (step 4 of §5): the block's data still had it, for example after a crash. The comparison uses the position and the raw saved data, not the slot. Such an entry is marked *handed out*, with the time, so it never returns by itself, and an operator still sees it.
- **When the server's stopped event comes,** *handed out* entries are deleted, since the world has been saved.
- **After a crash,** the item of a *handed out* entry may or may not be in the world. `/ss recovered list` shows the time it was handed out, with the advice to look in the world first. An operator who can't find the item can give it again.

### Contents waiting to drop

They are kept in the same file (ADR-2 §4). Nearly always they drop in the same publish step in which they were put on that list, and nothing is written. Only if their chunk isn't loaded do they stay. They are then written at once, and dropped when the chunk is loaded.

## 8. The old settings file

0.8.0 and 0.8.2 saved the server's settings as `<world>/serverconfig/somestacks-server.json` on every loader.

- **One class in the core, `OldPolicy`, converts it, on every loader and version.** It runs at the first event in which the world's folder is known, before any level loads (PF-224), after NeoForge 26.3's `syncedconfig` step of ADR-8 §4.
- If the TOML file for this world already exists, that one counts, and the JSON file is left alone. The log names both files, because 0.8.x may have written that TOML with default values.
- Otherwise the settings are read, the TOML file is written, and the JSON file is renamed to `.json.migrated`. If that name is taken, a number is added. If the TOML file can't be written, the values read are used, the JSON stays, and it is tried again at the next start. Operators are warned as CF-3 says.
- Single bad values get their default, with a log line (CF-3).
- Items listed as bars, `ingots` in 0.8.2 and `ingot_tags` in 0.8.0, are named in the log with the data-pack tag they belong in (CF-15).
- **If the file as a whole can't be read, a dedicated server doesn't start** (CF-15). The message names both files.
- **In single-player, the world opens with default settings instead,** and a red chat message names the file. The file stays, and is tried again at the next start. Until then `/ss deny` and `/ss gen` refuse to save.

## 9. Where the code lives

| Part | Where |
| --- | --- |
| `Saving`: the package's governing class | core, package `saving` |
| `SavedStack`: the new form, in both directions between saved data and values | core, package `saving` |
| `SavedItem`: one entry, its age, converting and reading it | core, package `saving` |
| `OldForms` | core, package `saving` |
| `SetAside`: the list, its file and its entries | core, package `setaside` |
| `OldPolicy` | core, package `policy` |
| the load and save methods Minecraft calls; reading a raw entry | shim `blockentitydata` (ADR-1 §6) |
| reading, writing and converting one item | item data shim |
| the events for start, stopping and stopped | loader code |

- `saving` may use `contents`, `actor`, `stacktype` and `platform`. `setaside` may use those and `saving`. `pile` uses `saving` and `setaside`; `command` uses `setaside`.
- `saving` returns values. Only `pile` puts them into a block (ADR-2 §5).

**State added to ADR-2 §4's table:**

| State | Held by | Saved? | When it ends |
| --- | --- | --- | --- |
| unread entries | each block entity | yes | the file with them has been written |
| rotation from an old form, and "came from an old form" | each block entity | in the old form itself, saved unchanged until step 2 | step 2 |
| the set-aside list, with contents waiting to drop | the server | its own file | the server has stopped |
| moves waiting for the next write, and the time of the last write | the server | no | the next write |

"Contents waiting to drop" is held by the server's list, with its dimension, not by the level.

## 10. Consequences

**Better**
- One piece of code reads every old world, in every version and on every loader. A fix to it is made once.
- Skipping Minecraft versions loses nothing.
- One bad item can't cost a block or a chunk.
- Items from a missing mod survive when their block is broken.

**Worse, or needing care**
- **The old forms must be readable for good.** `OldForms` can never be removed.
- **A file of our own is one more thing to get right:** writing, damage, the order after a crash.
- **After a crash, an operator may have to check** whether an item that was handed out is in the world.
- **An unread item leaves its slot.** Other items may fill it. A returned item can get another slot.
- **Converting takes time when an old chunk first loads.** It can't be spread over ticks (AR-14), since it happens inside loading. It happens once for each chunk, and ADR-2 accepts one check of each pile at that moment.
- **1.20.1 items of other mods that hold things under those mods' own keys** are converted only as far as Minecraft does it, as in a chest (PF-215).
- **Items in a turned Storage block face another way after the update.** 0.8.x didn't turn them with the block. SB-12 does, and 0.8.x's data has no number that could keep their old direction (§13).
- **An item that Minecraft can't save loses only the part that can't be saved.** A shulker box with one faulty item inside loses its whole contents (PF-229). The other slots are not affected (§4).

## 11. What writers may add under tier (b)

A new key in the saved form, if a block without it loads as before, with the form number raised. Anything that changes the meaning of an existing key needs an amendment.

## 12. How it is checked

- **Script:** only `saving` and the two shims name a saved key. Only the item data shim calls the data fixer.
- **Sample data:** the repository holds one sample of each old form, packed in the jar. An operator command, `/ss samples`, loads them all through `Saving` (ADR-9 §10.4; AR-16's one exception) and prints what came out, so it can be compared after a port. This is not a test suite. It is one list of sample data, because reading code can't show what Minecraft's data fixer does.
- **In the game, by the owner:**
  - a world of 0.8.0 (1.20.1), opened in 1.20.1, in 1.21.1 and directly in 26.3;
  - a world of 0.8.2 (1.21.1), opened in 1.21.1 and directly in 26.3;
  - in each: turned Storage and Singles blocks, turned items, a permanent pile, a full stack of 64, an item of a mod that is then removed, broken with its block, and installed again.

| PRD | Decided in |
| --- | --- |
| CF-12 | §5, §6 |
| CF-13, CO-17 | §7 |
| CF-14 | §5 |
| CF-15 | §8 |

## 13. Release notes

The release notes of the first release tell players:

- **Make a backup of each world before opening it.** 0.8.x can't read the new saved form: a world opened in this release and then in 0.8.x shows its stacks empty, and saves them empty (§4).
- **Items in a turned Storage block face another way** after the update (§10).
- **A set-aside item returns to a stack block of the same type at its old position,** which may be a stack placed there later (§7).
- **On Forge and NeoForge, saving the settings file does not apply it;** `/ss reload` does (ADR-8 §4).
- **On Forge, a modpack's `defaultconfigs` copy of the settings file is copied once to the instance file and does not reach new worlds after that** (ADR-8 §4).

## Appendix. History

- **Accepted** by the owner, 2026-12-17. Reviewed twice (`ADR-6-review-round-1.md`, `-2.md`); the last small corrections after round 2 were not reviewed again.
- **The owner's answers, 2026-12-17** (all four proposals accepted): an unreadable old settings file in single-player opens the world with defaults and a red chat message, and the file is tried again at the next start; the list keeps a handed-out entry until the server stops and shows when it was handed out; an item Minecraft can't save loses only the part that can't be saved; the changes of §13 are accepted, with a note in the release notes.
- **On acceptance,** these were changed to match: PRD CF-12, CF-13, CO-17 and CF-15; principles QA-5; ADR-2 §4, §5, §7 and §8; ADR-5 §7 (Bar's property is part of protocol version 10).
- **2026-12-18, ADR-9:** §7 (who runs the write), §9 (`setaside`, `Saving`) and §12 (the sample check ships in the released mod).
- **2026-12-18:** made ahistorical; §13 states the release-note obligations that were part of the owner's answers.
- **2026-12-18:** §13 lists the two settings changes of ADR-8 §4 that players and modpack makers notice.
