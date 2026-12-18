# ADR-8: Configuration and files

## 1. The question

How does the mod read, check, save and reload the server's settings, and how does it handle the player's own files?

It must satisfy PRD CF-1 to CF-11, CO-5, CO-6, CO-11 to CO-14 and CO-16, the principles AR-6, AR-11, AR-12 and AR-13, ADR-3 §7 (`/ss reload` empties the table of refusals), ADR-5 §6 (what players receive) and ADR-6 §8 (the old JSON file).

## 2. Decision in brief

1. **The mod reads and writes its settings file itself, on every loader,** with the TOML library night-config, as one renamed copy inside the mod's jar. Nothing is registered with a loader's config system.
2. **Two places, the same on every loader:** `config/somestacks-server.toml` for the instance, and `<world>/serverconfig/somestacks-server.toml`, which replaces it for one world.
3. **The file is read when the server starts and on `/ss reload`,** nothing else.
4. **A list edit by command is made to the list as it is in the file on disk.** The administrator's comments and the order of the settings stay.
5. **Every file the mod writes is written safely**, by one routine: a crash leaves the old file or the new one, never half of one.
6. **The player's overrides file is read again at each resource reload,** and the player's files are written by the same routine.

**Example.** An administrator adds `minecraft:dirt` to `disable_items` by editing the world's file, then types `/ss reload`. The mod reads the file, finds no error, keeps a copy as the last good one, logs the new settings and sends changed values to players. Later the administrator makes a typing error and types `/ss reload` again. The file can't be read. The settings in use stay, the command says why and names the line, and operators are told when they join until it is fixed.

### Glossary

Earlier ADRs' terms keep their meaning.

- **Settings file** — `somestacks-server.toml`, in either place.
- **Policy** — the server's settings in use, as one value that is never modified. A change replaces it.
- **Last good copy** — a copy of a settings file, made beside it each time it is read or saved and could be read (CF-3).
- **Writing safely** — writing a file to a second file and then putting that in place of the first in one step of the operating system.
- **Loader config system** — Forge's and NeoForge's own way of reading, watching and sending mods' settings files.

## 3. Evidence

| Fact | What it requires |
| --- | --- |
| Forge and NeoForge send every settings file of the server type in their config system to each joining player (PF-241). | Not used: the PRD sends players only four values (CF-6, ADR-5). |
| They watch those files, correct them, keep backups, and NeoForge deletes and recreates one it can't read (PF-235). | Not used: CF-8 says the mod never rewrites the administrator's file except for a list edit. |
| A file the mod reads itself, under its own name, is neither sent nor watched (PF-235, PF-241). | The mod's own file is safe from both. |
| Forge and NeoForge ship night-config, in four lines of versions; Fabric ships none (PF-233). 0.8.x calls it from common code on all three loaders and all ten versions, with its own copy on Fabric, and no clash with another mod's copy is recorded. | Use one renamed copy of night-config on every loader. |
| Writing back keeps the comments before each key and the order of the keys, not blank lines (PF-233). | List edits keep the administrator's comments. |
| Minecraft's own helper for replacing a file removes the old one first (PF-240). | Write safely with the mod's own routine. |
| The config folder and the world folder are known through one call each per loader, before the levels load (PF-224, PF-234). | One place to put both files. |
| The command tree is sent again with one call, and each command's condition is checked again then (PF-236). | CO-13 needs no more. |
| Each loader has a join event on the server thread, and the operator level can be asked in every version (PF-237). | Operators can be told on join. |
| The selected packs, and whether a server's or world's pack is active, are known on the client (PF-239). | CF-10 can be met. |

## 4. The settings file

### The reader

The mod calls night-config itself. It reads all of TOML, and keeps comments and order when writing. The mod carries one copy, renamed so that it can't meet another mod's copy or the loader's, so every loader and version runs the same library version.

- Do not use the loaders' config systems: they send the file to players, rewrite it, and work differently on each loader; Fabric has none (§3).
- Do not write a TOML reader of the mod's own: it would reject valid TOML that it doesn't know.

### Where

| File | Meaning |
| --- | --- |
| `config/somestacks-server.toml` | the instance's settings. Written with every setting and its explanation at the start if it doesn't exist (CF-1). |
| `<world>/serverconfig/somestacks-server.toml` | if it exists, the whole policy of that world. The instance file is then not used for that world (CO-12). |
| `<name>.toml.last-good` beside each | its last good copy |

- The folders come from one call each, in loader code (PF-234). In single-player the world folder is `saves/<world>`.
- **Files that 0.8.x wrote are read as they are,** since the keys are the same.
- **Files that only `PolicyFiles` writes whole:** a new instance file, and the TOML file that `OldPolicy` makes from the JSON (ADR-6 §8). Both are the mod's default text, with every setting and its explanation, and the values filled in.

### Moving from 0.8.x

At the start, in the first event that knows the world's folder (PF-224), in this order:

1. **0.8.x on NeoForge 26.3 kept the world's file in `<world>/syncedconfig/`.** If one is there, it becomes the world's file: an older file in `serverconfig` is renamed to `.old` (with a number added if that name is taken), and the one from `syncedconfig` is moved to `serverconfig` in one step. It is the newest one, since a world opened in 26.3 was last configured there. If the move fails, the `syncedconfig` file is read where it is for this session, and the JSON step is skipped.
2. **The JSON file of ADR-6 §8,** which counts only if the world still has no TOML file.
3. **`defaultconfigs/somestacks-server.toml`,** which modpacks use: if it exists and the instance file doesn't, it is copied once to be the instance file, on every loader. NeoForge's config system does the same; Forge's copies it into each new world instead (PF-243). So on Forge a later change to that folder by a modpack update does not reach new worlds; the instance file has to be changed too.

NeoForge 26.3 never reads `serverconfig` (PF-242), so a world's file there from 26.2 was ignored by 0.8.x on 26.3; the rule above uses it unless `syncedconfig` has one. The other places 0.8.x used are the same as these: Forge's and NeoForge's `serverconfig` file from 1.21.1 to 26.2, and the instance file on Fabric and NeoForge.

### Reading

At the start, after the steps above, and on `/ss reload` (CO-11). Both on the server thread. Do not watch the file: CF-1 has it read on `/ss reload`.

1. If ADR-6 §8 supplied the policy, because the JSON couldn't be written as TOML or couldn't be read in single-player, that policy is used. `/ss reload` runs ADR-6 §8 again in that case.
2. Otherwise read the world's file if it exists, else the instance file. If the instance file is missing at `/ss reload`, it is written again with defaults, as at the start.
3. If the file can't be read at all: at the start, read its last good copy, or else use all defaults; on `/ss reload`, keep the policy in use. The log names the file, the line, the reason, and which copy was used and when it was written. Operators are told (below).
4. Check each setting (CF-2, CF-4):
   - A value of the wrong kind or out of range, such as `8.0` or `-1`, gets the default, with a log line naming the file and the setting.
   - A list over its limit gets its default (CF-3).
   - An entry of a list that isn't a valid name is left out, with a log line. The rest of the list is kept.
   - A missing setting gets its default. A key the mod doesn't know is named in the log and ignored.
   - Two keys with the same name, or other faults that TOML itself forbids, mean the file can't be read. The file is read in night-config's REPLACE mode, which refuses a key written twice, into a config that keeps the order of the keys (PF-245).
5. If the file could be read, write its last good copy from the bytes that were read. A failure to write it is logged once and changes nothing else.
6. Make the new policy, log it in full (CF-5), and put it in place. Empty the table of refused automation (ADR-3 §7). Send the values players have to those whose values changed (ADR-5 §6); `/ss reload` reports how many (CO-11). If the gallery's settings changed, send the command tree again to every player (CO-13, PF-236). `PolicyFiles` makes the new policy and puts it in place; emptying the tables, sending values and sending the command tree are done by the caller, `command` or loader code, since `policy` uses neither `protection` nor `network` (ADR-9 §4.5).

**Operators are told** when they join, as long as the file in use couldn't be read, in one chat message naming the file and the log (CF-3). `/ss reload` says the same to the operator who typed it. A replaced value is only logged. In single-player the player is always told, whether or not cheats are on.

### Saving a list edit

Only `/ss deny` and `/ss gen` save (CF-8, CO-12):

1. Read the file from disk: the world's, or if the world has none, the instance file, whose text becomes the world's file. If it can't be read, nothing is saved, the edit isn't applied, and the command says why (CO-12). Saving is also refused while ADR-6 §8 supplies the policy.
2. Take the list as it is written in that file, unchecked, and add or remove the one entry. If that changes nothing, nothing is saved.
3. Put the new list into the file's content, and write the file safely with night-config. Comments before keys and the order of the keys stay (PF-245). Lost are: blank lines, comments inside a list, and a comment after the last key. A comment at the end of a key's line moves to the line before the key, and the edited list is written on one line.
4. The new policy is the one this file gives: reading steps 4 to 6 run on it, so values are checked, the change is logged as made by command (CF-5), players get changed values, and the command tree is sent again if needed (CO-13). Hand edits made since the last reload apply now too.
5. If writing fails, the command says so, and the edit lasts until the server stops or `/ss reload` succeeds (CO-12). Otherwise the last good copy is written too.

### The policy in memory

- **`Policy` is one value that is never modified**, with every setting checked and every list normalized. Code asks it, never the file.
- It belongs to the running server (AR-13). It is made at the start, replaced by a reload or an edit, and dropped when the server has stopped. No static field holds it.
- Only `PolicyFiles` makes one from a file.

## 5. Writing safely

One routine, `SafeFile`, in package `platform`, writes every file the mod writes: the settings files and their last good copies, the set-aside file of ADR-6, and the player's files. It takes the bytes to write.

1. Write them to `<name>.tmp` in the same folder, replacing any `.tmp` a crash may have left, and make sure they are on the disk, so that a power failure doesn't leave an empty file.
2. Move it in place of `<name>` in one step of the operating system.
3. If the move fails, for example because another program has the file open on Windows, try to remove the `.tmp` file, and report the failure. The old file is unchanged. The caller decides what that means: a command says so, the set-aside list tries later (ADR-6 §7). Nothing reads a `.tmp` file.

The same class renames files (`.migrated`, `.old`, `.damaged-<date>`), so that one class touches the mod's files.

## 6. The player's own files

All on the player's game, in `config/somestacks/` (CF-9 to CF-11). ADR-7 decides what the entries mean; the code is in its package `appearance`. This ADR decides how the files are handled.

| File | Read | Written |
| --- | --- | --- |
| `item_overrides.json` | at the first resource load, and again at each resource reload (CF-9) | by `/ss write changed` (CO-5) |
| `measured_cache.json` | at the first resource load only | after measuring, unless a server's or world's pack is active (CF-10); deleted at each later reload |
| `generated_overrides/<namespace>.json` | never (CF-11) | by `/ss write <modid>\|all\|list` (CO-6) |
| `stack_mode.json` | at client start | when the selected mode changes (CT-6; ADR-9 §12) |

- **JSON is read and written with Gson**, which Minecraft ships in every version. The files are read on the client thread, in a resource reload listener; the order among listeners is ADR-7 §5's.
- **`/ss item` entries in memory win over the file** until they are reset or saved (CF-9). A reload doesn't remove them. A reset removes the entry in memory, so the file's entry or the measurement applies again. They last as long as the game runs, also across worlds (AR-13).
- **`/ss write changed`** reads the file again from disk. If it can't be read, the command refuses (CO-5). Otherwise the entries for items changed in memory replace theirs, and every other entry is kept as it was written, readable or not (CO-5). Then it is written safely.
- **The measured cache** holds, beside the measurements, the measuring method's number, the selected pack names, and the version of each mod whose items are in it (PF-239). At the first resource load it is used only for items whose mod version is the same, and only if the method and the packs are. At each later reload, what is in memory is discarded and the file is deleted, since any reload can change models (CF-10). It is written whole, on one background thread, when the measuring of that reload has finished all items it was asked for. The deleting at a later reload is done on the same thread, so a write from before the reload can't come after it.
- **`/ss write`** collects the entries on the client thread, spread over frames as ADR-7 §4.4 decides, and writes the files on a background thread (CO-6). A second `/ss write` while one runs is refused. If one namespace's file can't be written, the others are still written, and the failures are listed at the end. A server can't start this (CO-16).
- **A file that can't be read** is named in the client log, and the mod works as if it were empty. The mod overwrites it only by `/ss write changed`, which refuses in that case, and by its own cache.

## 7. Where the code lives

| Part | Where |
| --- | --- |
| `SafeFile` | core, package `platform` |
| `Policy`: the settings, their defaults, limits and checks | core, package `policy` |
| `PolicyFiles`: the places, moving old files, reading, saving, last good copies, warnings, the log, the default text | core, package `policy` |
| `OldPolicy` (ADR-6 §8) | core, package `policy` |
| the player's files | core's client tree, package `appearance` (ADR-7 §5) |
| the config folder and world folder; the start, join and stopped events | loader code |
| night-config | one renamed copy inside the jar, on every loader |

**State added to ADR-2 §4's table:**

| State | Held by | Saved? | When it ends |
| --- | --- | --- | --- |
| the policy in use, and whether its file could be read | the server | in the settings files | the server has stopped |
| the overrides from the file | the resource reload | in `item_overrides.json` | the next resource reload |
| the `/ss item` entries | the player's game | in `item_overrides.json`, when saved | the game closes |
| measurements | the resource reload | in `measured_cache.json` | the next resource reload |
| whether the first resource load has happened, and whether a `/ss write` is running | the player's game | no | the game closes |

## 8. Consequences

**Better**
- One rule on every loader, for where the file is, when it is read and what an error does.
- An administrator's comments and the order of the settings survive list edits, and hand edits aren't lost by them.
- No file can be left half-written.
- Players receive only what ADR-5 sends, not the whole file.
- One library, night-config, on every loader.

**Worse, or needing care**
- **On Forge and NeoForge, saving the file does not apply it;** `/ss reload` does, as on Fabric (CF-1).
- **A list edit loses blank lines, comments inside a list and a comment after the last key** (§4).
- **A file in a world's `serverconfig` is that world's file in the PRD's sense on every loader.** A Fabric or NeoForge server whose worlds have none uses the instance file.

## 9. What writers may add under tier (b)

A new setting that the PRD adds, with its default, limit and explanation in the default text; a new player's file under `config/somestacks/` written with `SafeFile`. A new place for a file, or a second way to read or write one, needs an amendment (AR-12).

## 10. How it is checked

- **Script:** only `SafeFile` writes or renames the mod's files, and nothing in the mod calls a loader's config system.
- **Sample data:** the settings files 0.8.x wrote on each loader (`ADR-8-old-config.md` §2), kept in the repository and packed in the jar and read by `/ss samples` (ADR-6 §12, ADR-9 §10.4).
- **In the game, by the owner, once for each loader:**
  - a new instance: the file is written with every setting;
  - an edit and `/ss reload`, a typing error and `/ss reload`, the same error at a restart with and without a last good copy, and an operator joining;
  - `/ss deny` in a world without its own file: the world gets one, the instance file is unchanged, the comments are kept;
  - a hand edit to a list, then `/ss deny` without `/ss reload`: both changes stay;
  - a world from 0.8.x on Forge, on NeoForge 26.2 and on NeoForge 26.3.
- **Known from source only:** `defaultconfigs` (PF-243) and NeoForge 26.3 ignoring `serverconfig` (PF-242) were read in the loaders' code, not tried in the game; night-config's behavior (PF-245) was tried on every version the loaders ship.

| PRD | Decided in |
| --- | --- |
| CF-1 to CF-5, CF-8 | §4 |
| CF-6 | ADR-5 §6 |
| CF-7 | Minecraft's data packs (AR-6) |
| CF-9 to CF-11, CO-5, CO-6 | §6 |
| CO-11 to CO-14 | §4 |
| CO-16 | §6 |

## Appendix. History

- **Accepted** by the owner, 2026-12-17. Reviewed twice (`ADR-8-review-round-1.md`, `-2.md`); the last small corrections after round 2 were not reviewed again. The same day the Librarian's batch 016 (PF-242 to PF-245) corrected facts only, with no change of behavior.
- **The owner's answers, 2026-12-17** (both proposals accepted): `/ss item` settings last as long as the game runs, also across worlds, until saved or reset, with an AR-13 scope for the player's own authoring state; in single-player the player is always told when the settings file can't be read, whether or not cheats are on.
- **On acceptance,** these were changed to match: ADR-2 §4, PRD CF-3, ADR-6 §7 (`SafeFile`) and §8 (its place among the moving steps), principles AR-13 (the scope "the player's game while it runs").
- **2026-12-18, ADR-9:** §4 step 6 (who finishes a read), §6 (`stack_mode.json`) and §10 (the sample check).
- **2026-12-18:** made ahistorical; the summary of how 0.8.x handled settings on each loader (`ADR-8-old-config.md`) and the options narrative left the body.
