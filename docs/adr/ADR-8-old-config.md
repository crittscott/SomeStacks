# ADR-8 input: how the present mod handles configuration and its own files

Status: inventory, written 2026-12-17 as input to ADR-8 (configuration and files). It describes the code as it is, with citations, and decides nothing. Read in full: 26.3 and 1.21.1. The other eight versions were compared file by file and only their differences read. Platform facts come only from `redo/survey/` (PF numbers); nothing here was run.

## Terms and path abbreviations

- **Policy**: the server settings held in `somestacks-server.toml` (PRD §11.1).
- **Instance file**: `config/somestacks-server.toml` in the game folder. **World file**: the same name inside the world folder (`<world>/serverconfig/`, or `<world>/syncedconfig/` on NeoForge 26.3).
- **Selected file** (Fabric): the one file the mod reads and writes for a running world.
- **Spec**: the loader's config declaration object (`ForgeConfigSpec`, `ModConfigSpec`). The loader reads, corrects, watches and writes its file; the mod only reads and sets values.
- **Mod-owned TOML**: `TomlPolicyFile`, the mod's own reader and writer, built on night-config.
- `~` = `common/src/main/java/com/github/crittscott/somestacks`; `fabric~`, `forge~`, `neoforge~` = the same package under that module. `<v>/` prefixes a version checkout. Without a version, a citation is 26.3.
- "20/C n" = finding n of `1.20.1/reviews/Correctness.md`; "Dnn" = `redo/failure-analysis/evidence-git-history.md`.

## 1. Server policy

### 1.1 Which code reads and writes the file

| Version | Fabric | Forge | NeoForge |
|---|---|---|---|
| 1.20.1 | `FabricServerConfig` reads and writes the TOML itself with night-config 3.6.7, shaded and renamed into the jar (`1.20.1/fabric/mod.gradle:39-42,57`) | Forge spec, type `SERVER` (`1.20.1/forge~/ForgeServerConfig.java:78`) | – |
| 1.21.1 | `FabricServerConfig` → common `TomlPolicyFile`; night-config 3.6.7 as a nested jar, not renamed (`1.21.1/fabric/mod.gradle:21-22`) | Forge spec, `SERVER` (`1.21.1/forge~/SomeStacksForge.java:49`) | NeoForge spec, `SERVER` (`1.21.1/neoforge~/SomeStacksNeoForge.java:42`) |
| 1.21.4 – 1.21.11 | as 1.21.1 | as 1.21.1 (`ForgeServerConfig` identical to 1.21.1 in 1.21.4 and 1.21.8; names only in 1.21.11) | as 1.21.1 |
| 26.1 – 26.2 | as 1.21.1 | – | NeoForge spec, `SERVER` (`26.2/neoforge~/SomeStacksNeoForge.java:40`) |
| 26.3 | as 1.21.1 | – | NeoForge spec, `SYNCED`, file name given explicitly (`neoforge~/SomeStacksNeoForge.java:41-42`) |

From 1.21.1, all three loaders sit behind one interface, `ServerConfig.Backend` with `loadFor`, `reload`, `save` (`~/ServerConfig.java:38-65`). Each loader installs its backend at mod construction (`fabric~/SomeStacksFabric.java:29`; `neoforge~/SomeStacksNeoForge.java:43`). The field list, sections, comments, ranges and defaults are declared once in the enums `ServerConfig.Section` and `ServerConfig.Setting` (`~/ServerConfig.java:359-685`); the Fabric writer (`~/TomlPolicyFile.java:56-71`) and the Forge and NeoForge specs (`neoforge~/NeoForgeServerConfig.java:30-60`) are built from them. 1.20.1 has an older shape: `ServerConfig.start(reader, saver, syncClients)` with three lambdas (`1.20.1/~/ServerConfig.java:515-530`) and the TOML code inside `FabricServerConfig`.

The common module calls night-config directly (`~/TomlPolicyFile.java:3-8`, `~/ServerConfigMigration.java:3-4`); on Forge and NeoForge that is the loader's own copy (PF-233).

### 1.2 Where the files are, and which one counts

| Loader | Files | Which counts | Source |
|---|---|---|---|
| Fabric, all versions | instance file, created with defaults if missing at every start; world file `<world>/serverconfig/` optional | the world file if it exists at start, else the instance file. Only the selected file is parsed | `fabric~/FabricServerConfig.java:41-48`; `1.20.1/fabric~/FabricServerConfig.java:149-176` |
| Forge 1.20.1 – 1.21.11 | `<world>/serverconfig/somestacks-server.toml` only | the loader's | `1.21.1/docs/server-admin.md:7`; PF-224 |
| NeoForge 1.21.1 – 26.2 | instance file; `<world>/serverconfig/` overrides it | the loader's | `1.21.1/dev/mod/mod-platform-notes.md:48`; PF-224 |
| NeoForge 26.3 | instance file; `<world>/syncedconfig/` overrides it | the loader's. Whether an old `<world>/serverconfig/` file is read is unknown (PF-230) | `docs/server-admin.md:9`; PF-224, PF-230 |

The world file overrides the instance file as a whole, never field by field, on every loader.

### 1.3 When the policy is read

| Moment | Fabric | Forge, NeoForge |
|---|---|---|
| Server start | `SERVER_STARTING` → `SomeStacksServer.onServerStarting` → `ServerConfig.loadFor`, which first applies the defaults, then reads (`fabric~/SomeStacksFabric.java:39`; `~/SomeStacksServer.java:60-69`; `~/ServerConfig.java:188-200`) | the loader has already loaded the file; `ServerAboutToStartEvent` → `onServerStarting` → `backend.reload()`, which copies the spec's values (`neoforge~/SomeStacksNeoForge.java:63-65`; `neoforge~/NeoForgeServerConfig.java:63-65,108-110`) |
| `/ss reload` | rereads the selected file from disk (`fabric~/FabricServerConfig.java:51-53`) | copies the spec's values again; **the file is not read** (`neoforge~/NeoForgeServerConfig.java:108-110`; `1.21.1/forge~/ForgeServerConfig.java:109`) |
| File watcher | none | the loader watches the file (PF-235) and posts `ModConfigEvent.Loading` / `Reloading`; the backend checks the spec is its own and calls `SomeStacksServer.onConfigFileChanged`, which moves the reload to the server thread and drops it if that server has stopped (`neoforge~/NeoForgeServerConfig.java:67-97`; `~/SomeStacksServer.java:89-99`). Which thread posts the event is open (PF-111) |
| Command edit | the edit is applied in memory and saved; nothing is reread first (`~/ServerConfig.java:782-820`) | same; the loader's save then fires `Reloading` inside the save call (`26.3/dev/mod/mod-platform-notes.md:83`) |

### 1.4 Errors and values over the limits

| Case | Fabric (`TomlPolicyFile`) | Forge, NeoForge |
|---|---|---|
| Wrong type in a field | that field gets its default; warning names field and file (`~/TomlPolicyFile.java:73-78,94-111,136-154`) | the loader corrects the file and writes it back, after a backup (PF-235) |
| Number out of range | limited to the range; warning "Corrected …" (`~/TomlPolicyFile.java:94-106`) | the loader's correction (PF-235) |
| Key or section missing or misspelled | default, **no warning** (`~/TomlPolicyFile.java:157-160`; 20/C 83) | the loader's correction |
| Unknown keys | ignored without a warning | the loader's correction (removal is a platform detail not in the survey) |
| Namespace list with an entry over 256 characters or more than 256 entries | the **whole** policy is refused: at start the defaults stay, on reload the active policy stays (`~/ServerConfig.java:751-770,188-200,209-220`) | same, applied to the spec's values |
| Malformed namespace or item id | entry skipped with a warning (`~/ServerConfig.java:756-760,723-739`) | same |
| `disable_items`, `gen_items` length | no limit | no limit |
| File cannot be parsed, at start | warning naming the file; complete defaults for this session (`~/TomlPolicyFile.java:122-134`; `~/ServerConfig.java:188-191`); log line "Server policy left at defaults" (`~/SomeStacksServer.java:63-64`) | NeoForge backs it up, deletes it and writes the defaults (PF-235); the mod sees only the result |
| File cannot be parsed, at `/ss reload` | active policy kept; command fails with "policy_rejected" (`~/SomeStacksServer.java:110-113`; `~/command/SsCommand.java:631-636`) | not reachable through `/ss reload`, which reads no file |
| Operators told in chat | never | never |
| Last-good copy | **none exists in any version** (a search of all ten checkouts for `last good`, `.bak`, `backup`, `ATOMIC_MOVE`, `REPLACE_EXISTING` and temporary files in main code finds nothing) | the loader's backup of a corrected file (PF-235) |

1.20.1 Fabric still catches every `RuntimeException` in `read` and `write` (`1.20.1/fabric~/FabricServerConfig.java:128,223`), which D84 removed elsewhere.

### 1.5 `/ss deny` and `/ss gen`

- Gate: vanilla level 2 (`~/command/SsCommand.java:287,319-321`). Item ids added by command are checked against the registry (`:304-306`); namespaces are trimmed, lowercased and validated (`~/ServerConfig.java:782-788`).
- An edit is applied in memory, then saved through the backend, then published (`~/ServerConfig.java:817-820`; `~/command/SsCommand.java:662-713`). The result is `UNCHANGED`, `SAVED` or `UNSAVED` (`~/ServerConfig.java:239-249`); `UNSAVED` sends "list_unsaved" to the source (`~/command/SsCommand.java:716-721`). 1.20.1 has no such result: the Fabric saver's boolean is dropped, so a failed write reports success (`1.20.1/~/ServerConfig.java:674-676,749-787`; 20/C 52).
- **Where it saves.** Fabric: the selected file, which is the **instance file** when the world has none; no world file is created (`fabric~/FabricServerConfig.java:45,56-58`). Forge: the world file. NeoForge: whichever file the loader loaded (`spec.save()`, `neoforge~/NeoForgeServerConfig.java:115-121`).
- **A file that could not be read is overwritten.** Fabric keeps the selected path after a parse failure, so the next edit writes the defaults plus the edit over the admin's file; only the log warns (`~/TomlPolicyFile.java:129`; 20/C 27, open).
- **Hand edits since the last read are overwritten** on Fabric, because the whole in-memory policy is written (`~/TomlPolicyFile.java:174-183`; 20/C 82, open).
- **Comments and order.** Fabric writes the file from the declaration each time: fixed order, the mod's comments and range lines, a tab before each key; the admin's own comments, blank lines and layout are lost (`~/TomlPolicyFile.java:56-71`). Forge and NeoForge write through night-config, which keeps a comment that stands directly before a key and keeps key order, but not blank lines or layout (PF-233).
- **Write method.** Fabric: `Files.writeString` onto the live file, not atomic (`~/TomlPolicyFile.java:174-183`; 20/C 81, open). NeoForge's FML writes with `REPLACE_ATOMIC`, Forge with `REPLACE` (PF-233). The Forge and NeoForge backends always report success (`neoforge~/NeoForgeServerConfig.java:115-121`).

### 1.6 How values reach clients

| Version and loader | Route | What the client receives |
|---|---|---|
| Fabric, all | `ConfigSyncPkt` at join and when a client field changes (`~/SomeStacksServer.java:138-144,188-190`; `fabric~/FabricPlatformServices.java:22-24,40-42`) | three enable flags, `gen_mods`, **`disable_mods`** (`~/network/ConfigSyncPkt.java` record fields; `fromSettings`) |
| Forge 1.20.1 – 1.21.11, NeoForge 1.21.1 – 1.21.11 | `ConfigSyncPkt` as Fabric (`1.21.1/neoforge~/NeoForgePlatformServices.java:22-24,40-42`; `1.21.1/forge~/ForgePlatformServices.java:23-25,41-43`) | as Fabric; in addition the loader sends the **whole file** at login (PF-241) |
| NeoForge 26.1 – 26.3 | no mod packet (`neoforge~/NeoForgePlatformServices.java:21-23,39-41`); the loader sends the whole file at login and, from 1.21.8, again when it changes (PF-85, PF-241); the client builds its snapshot from the spec on `ModConfigEvent` (`neoforge~/client/NeoForgeClientNetworking.java:25-41`) | the whole file |

The client uses `disable_mods` to choose namespaces for `/ss write` (`~/client/ClientRenderCommands.java:243`). Publication sends again only when the client fields changed, and sends the command tree again to every player when gallery access changed (`~/SomeStacksServer.java:127-147`). 1.20.1 Fabric sends during the first load, before the player list exists, and can crash a dedicated server (`issues.md` 1.20.1; 20/C 15, open in 1.20.1 only).

### 1.7 What the log says

- Fabric start: "Created server policy at …" when the instance file is created; "Reading server policy from <path>" (`~/TomlPolicyFile.java:86-92`; `fabric~/FabricServerConfig.java:46`).
- Every loader: "Server policy {loaded | left at defaults | reloaded | changed}: Storage …, Singles …, Bar …, maximum run height …, galleries … at permission …, … placements per tick, disabled mods: …, disabled items: …" (`~/SomeStacksServer.java:154-170`). `gen_mods` and `gen_items` are not in it. A reload that changes nothing logs nothing (`:130`). 1.20.1 uses one fixed form, "Server policy active: …", which includes gallery list sizes (`1.20.1/~/ServerConfig.java:716-731`).
- `/ss reload` replies with the number of players **online**, not the number of clients updated (`~/command/SsCommand.java:637-640`).

### 1.8 JSON migration (summary; detail in `ADR-6-old-formats.md` §5.2)

`ServerConfigMigration.prepareWorld` converts `<world>/serverconfig/somestacks-server.json` to the world TOML unless the TOML exists, renames the JSON to `.json.migrated`, and throws `IllegalStateException` if the JSON can't be read or the TOML can't be written (`~/ServerConfigMigration.java:48-80,197-206`). The exception stops a dedicated server and a single-player world alike. It runs on Fabric in every version, and on Forge and NeoForge only in 1.21.1, through a Mixin at the head of `ServerLifecycleHooks.handleServerAboutToStart` (`1.21.1/forge~/mixin/ServerPolicyMigrationMixin.java:27-30`; `1.21.1/neoforge~/mixin/ServerPolicyMigrationMixin.java:27-29`). From 1.21.4 Forge and NeoForge only call `reportRetainedIngots` (`~/SomeStacksServer.java:65`). The migrated TOML always becomes a world file on Fabric, so it then hides the instance file even when it holds only defaults (20/C 90, open). An existing `.json.migrated` makes the rename fail; the JSON then stays and is only reported (`:197-206`). `ingot_tags` is not looked for. The ingot message names the tag `somestacks:ingots` (`:191`), which the PRD renames `somestacks:bars`.

### 1.9 Differences from the PRD

| PRD | Present code |
|---|---|
| CF-1 same rules on every loader | three location rules (§1.2); Fabric applies edits only on `/ss reload`, Forge and NeoForge on the file watcher, and `/ss reload` there reads no file (§1.3) |
| CF-2 ranges | `required_permission_level` 0–4, not 2–4 (`~/ServerConfig.java:494-501`); `placements_per_tick` 1–2147483647, not 1–4096 (`:504-510`); no limit on `disable_items` or `gen_items`; `disable_items` does not apply to automation (`:482`; owner decision recorded as 20/C 58) |
| CF-3 per-field fallback, last-good copy, op warning | per-field fallback on Fabric only, missing keys silent; an over-limit list rejects the whole policy; no last-good copy; no op warning; Forge and NeoForge rewrite or reset the file (§1.4) |
| CF-4 | met for namespaces and command-added item ids; file item ids are trimmed and lowercased but not de-duplicated (`~/ServerConfig.java:714-717,723-739`) |
| CF-5 | met, except a reload with no change logs nothing and `gen_*` lists are not logged (§1.7) |
| CF-6 only enables and `gen_mods` | `disable_mods` is sent too; on Forge and NeoForge the whole file is sent by the loader (§1.6) |
| CF-8 the mod never rewrites the admin's file except on a list save | Fabric recreates a deleted world file with defaults on `/ss reload` (`~/TomlPolicyFile.java:122-123`; 20/C 35, open); Forge and NeoForge rewrite corrected files (PF-235) |
| CO-11 reports how many clients were updated | reports players online (§1.7) |
| CO-12 saves to the world file; refuses when the file can't be parsed | Fabric saves to the instance file when there is no world file; does not refuse; Forge and NeoForge never report a failed save (§1.5) |
| CO-13 | met (`~/SomeStacksServer.java:132-137`) |

## 2. The TOML file as written

Captured from `26.3/fabric/run/config/somestacks-server.toml` (written by the mod; CRLF line ends; each key indented by a tab). Fabric and Forge files of 1.20.1, 1.21.1 and 26.3 are the same apart from what the table below lists.

```toml
#Stack piles: vertical runs of one stack type that share one inventory.
[piles]
	#Tallest a run of one stack type may grow, in blocks. Player deposits and automation stop growing a run at this height.
	#Range: 1 ~ 64
	max_pile_height = 8
#Which stack types players and automation may create.
#Turning a type off blocks new placement and growth only; existing stacks keep working and their contents stay extractable.
[stacks]
	#Storage Stack: 27 item stacks per block that merge, sort, and pack down.
	enable_storage_stack_block = true
	#Singles Stack: a 4 x 4 x 4 display grid holding one item per cell.
	enable_singles_stack_block = true
	#Bar Stack: 64 ingots per block in 8 alternating layers; ingots are the somestacks:ingots item tag.
	enable_bar_stack_block = true
#Items refused by stacks. Disabling never removes or ejects existing contents.
[compatibility]
	#Mod ids (item namespaces) whose items players and automation may not put into stacks, e.g. ["examplemod"].
	#Galleries skip these mods. Edit in game with /ss deny.
	disable_mods = []
	#Item ids players may not deposit into stacks, e.g. ["minecraft:stone"]. Automation is not affected.
	#Galleries skip these items. The default lists items known to crash clients when drawn. Edit in game with /ss deny.
	disable_items = ["evilcraft:broom_part"]
#Render galleries: /ss gallery and /ss ingotgallery build rows of stacks showing every item of chosen mods,
#for checking how items render. Galleries bypass placement protection, so they are off by default.
[render_gallery]
	#Whether /ss gallery and /ss ingotgallery are available.
	enabled = false
	#Permission level needed to run the gallery commands (0 = everyone, 4 = owner).
	#Range: 0 ~ 4
	required_permission_level = 3
	#Stacks a gallery places per server tick; lower values spread the work over more ticks.
	#Range: 1 ~ 2147483647
	placements_per_tick = 64
	#Mod ids the gallery 'list' form builds, one column per mod. Edit in game with /ss gen.
	gen_mods = []
	#Item ids the gallery 'items' form builds as a single column. Edit in game with /ss gen.
	gen_items = []
```

| Difference | Where |
|---|---|
| NeoForge 26.3 adds a blank line after each section, writes `# Default: <v>` before the range line, and a space after `#` on those two lines; the range of `placements_per_tick` reads `# Range: > 1` | `26.3/neoforge/run/config/somestacks-server.toml` |
| Forge 1.21.1 adds a blank line after each section and writes `#Range: > 1` for `placements_per_tick` | `1.21.1/forge/run/world/serverconfig/somestacks-server.toml` |
| 1.20.1 Fabric: identical text | `1.20.1/fabric/run/config/somestacks-server.toml` |

Section and key names are the same in every version (`ADR-6-old-formats.md` §5.1). The comments still name `/ss ingotgallery` and `somestacks:ingots`, which the PRD renames (CO-8, AP-8).

## 3. Client files

All three are under `config/somestacks/` (`PlatformServices.modConfigFolder()`; `~/client/ItemRenderOverrides.java:67-70`; `~/client/measure/AutoRenderProfiles.java:240-242`). The entry format is shared (`~/renderconfig/OverrideJsonCodec.java`): a JSON object keyed by item id; each value is an object with optional `mode` (`2d`, `3d`, `block`, `gui`), `scale` (0.01–20) and `offset` (a list of three numbers, each −1 to 1) (`~/renderconfig/OverrideJsonCodec.java:20-56`; `~/renderconfig/RenderMode.java:12-21`; `~/renderconfig/RenderOffset.java:20-32`). A bad field is logged and dropped; the rest of the entry is kept (`OverrideJsonCodec.java:107-178`). An entry with no fields is dropped and so vanishes from the file on the next write (`:175`; 20/C 46, open).

| | `item_overrides.json` | `measured_cache.json` | `generated_overrides/<ns>.json` |
|---|---|---|---|
| Contents | the player's overrides | `{"format": 4, "packs": "<selected pack ids joined by newlines>", "versions": {<ns>: <mod version>}, "entries": {…}}` (`AutoRenderProfiles.java:55-61,129-161`) | complete resolved profiles of one namespace |
| Read | once per game run, on first use (first resolve or `/ss item`) (`ItemRenderOverrides.java:501-549`). **Not reread on resource reload** (CF-9 Δ not built) | once per game run, on first measurement (`AutoRenderProfiles.java:163-238`) | never |
| Written | `/ss write changed` (`ItemRenderOverrides.java:367-401`) | when changed: at disconnect, at client stop, after `/ss write <ns>` (`~/client/SomeStacksClient.java:18-22,37-39`; `ItemRenderOverrides.java:441`) | `/ss write <modid\|all\|list>`, on the client thread, measuring every item first (`ItemRenderOverrides.java:416-488`); CO-6's non-blocking form is not built |
| Atomic | no, `Files.writeString` (`:384`; 20/C 45, open) | no (`AutoRenderProfiles.java:154-156`) | no (`ItemRenderOverrides.java:465`) |
| Bad file | marked unreadable; ignored; never overwritten; each `/ss write changed` tries it again and refuses while it stays bad (`:113-117,368-377,513-521`). Partly bad entries are kept verbatim and written back (`:81-85,535-541`) | warning; the cache starts empty and is not marked changed, so the file stays until something new is measured (`:234-237`) | – |
| Invalidation (CF-10) | – | whole file discarded if `format` differs or the pack list differs; one entry discarded if its namespace's mod version differs or the item is gone (`:176-228`). Every resource reload after the first clears memory and deletes the file (`:102-123`). Nothing distinguishes a manual reload from a pack change. Server and world packs: 1.20.1 does not save measurements taken under them (`1.20.1/~/client/measure/AutoRenderProfiles.java:371-379`); other versions do, stamped with that pack list | – |

Other client points:

- `/ss item` entries live in `USER_OVERRIDES`; the items edited or reset this run are in `SESSION_EDITS`, which outrank the file's entries when it is read later (`ItemRenderOverrides.java:79-88,299-322,529-541`). They are kept for the whole game run, across worlds and resource reloads; nothing drops them except a write and restart. 1.20.1 has no `SESSION_EDITS`, so a reset made while the file was unreadable is undone when the file is fixed (`1.20.1/~/client/ItemRenderOverrides.java:492-499`; 20/C 43).
- `/ss write changed` writes memory over the file; hand edits made to the file during the run are lost (20/C 44, open).
- Resource-pack overrides (`assets/<ns>/item_render_overrides/**.json`) are read in `prepare` in sorted file order, skipping files whose name is not an installed namespace; entries inside a file for other namespaces are not refused (`ItemRenderOverrides.java:207-259`). AP-2 Δ is not built.
- The 0.8.2 server directory `config/somestacks/server_item_overrides/` is no longer read (`ADR-6-old-formats.md` §5.3).
- Cache format numbers are per checkout and do not mean the same thing across versions: 2 in 1.20.1 and 1.21.4, 3 in 1.21.1 and 1.21.8, 4 from 1.21.11.

## 4. Static and long-lived state holding configuration (AR-13)

| State | Holds | Created | Reset | Source |
|---|---|---|---|---|
| `ServerConfig.backend` | the loader backend | mod construction | never | `~/ServerConfig.java:123-139` |
| `ServerConfig.settings`, `disabledMods`, `disabledItems` (static volatile) | active policy and lookup sets | class load (defaults) | to defaults at the next server start, **not at stop**, so the last world's policy stays readable after a world closes | `~/ServerConfig.java:127-129,188-189` |
| `SomeStacksServer.publishedPolicy`, `clientSnapshot`, `runningServer` | last published policy and packet, current server | server start | server stop | `~/SomeStacksServer.java:25-27,60-81` |
| `FabricServerConfig.file` | selected file | each server start | replaced at the next start | `fabric~/FabricServerConfig.java:19,45` |
| `NeoForgeServerConfig.INSTANCE` and its spec values | the spec | class load | the loader's values | `neoforge~/NeoForgeServerConfig.java:23-42` |
| `ClientServerSettings.policy` | the server's client fields | class load | disconnect | `~/client/ClientServerSettings.java:18,77`; `~/client/SomeStacksClient.java:18-22` |
| `ItemRenderOverrides.CONFIG_MAP` (public, mutable) | resource-pack overrides | each resource reload | replaced each reload | `~/client/ItemRenderOverrides.java:76,283-291` |
| `USER_OVERRIDES`, `USER_SET_ASIDE`, `SESSION_EDITS`, `userFileState` | user file and `/ss item` | first use | never (tests only, through `Sandbox`) | `:79-101,144-205` |
| `userFile`, `generatedDir` (static, not final) | paths | class load | swapped by `Sandbox` in tests | `:67-70,162-167` |
| `RESOLVED_PROFILES`, `generation` | resolved profiles | on use | every reload and every `/ss item` | `:90-99,127-130` |
| `cachedNamespaces` | installed namespaces | first use | never | `:96,270-281` |
| `AutoRenderProfiles.CACHE`, `cacheLoaded`, `dirty`, `initialResourceLoadSeen` | measured cache | first use | every resource reload after the first | `~/client/measure/AutoRenderProfiles.java:72-75,102-123` |
| 1.20.1: `ServerConfig.reader`, `saver`, `syncClients`; `ForgeServerConfig.server` | per-world lambdas, current server | server start | server stop (`clear`, `stop`); 1.20.1 also resets `settings` at stop | `1.20.1/~/ServerConfig.java:69-74,679-686`; `1.20.1/forge~/ForgeServerConfig.java:33,98-101` |

Threads: the Forge and NeoForge file watcher's call is moved to the server thread (`~/SomeStacksServer.java:89-99`); the NeoForge client policy update is moved to the client thread (`neoforge~/client/NeoForgeClientNetworking.java:38-40`). `AutoRenderProfiles.saveCache` runs in the disconnect callback, which on Fabric may run on the network thread (`issues.md` 1.20.1, unverified).

## 5. Known config and file bugs

| Bug | State | Source |
|---|---|---|
| D10: reload never reached clients; then five more reload bugs across loaders (watcher-thread bake, stale command trees, Fabric lost policy on failed reload, NeoForge file edits not reapplied) | fixed, recurred per loader | `evidence-git-history.md:33` |
| D08: `disable_items` case mismatch; malformed id threw on every deposit | fixed | `evidence-git-history.md:31` |
| D25: measured cache kept after resource-pack change; three later invalidation fixes | fixed, recurred | `evidence-git-history.md:48` |
| D28: override scale accepted infinity | fixed | `evidence-git-history.md:51` |
| D29: config bake read data-pack state off the server thread | fixed | `evidence-git-history.md:52` |
| D77: unreadable render-override file overwritten | fixed | `evidence-git-history.md:100` |
| D84 / A09/G 1: policy readers caught all exceptions and blamed the admin's file | fixed from 1.21.1; 1.20.1 Fabric still catches `RuntimeException` | `evidence-git-history.md:107`; `evidence-review-records.md:137`; §1.4 |
| 20/C 15: Fabric dedicated server crashes at start with non-default synced policy | open in 1.20.1 | `issues.md` (1.20.1); `evidence-review-records.md:82` |
| 20/C 27: list command overwrites a policy file the server could not read | open (Fabric, all versions); only a log warning | `1.20.1/reviews/Correctness.md:163`; §1.5 |
| 20/C 33: measured cache kept after model changes that keep the pack list and mod versions | open | `Correctness.md` #33; §3 |
| 20/C 35: Fabric selects the file once; reload recreates a deleted world file with defaults | open | `Correctness.md:531`; §1.9 |
| 20/C 43: reset during an unreadable user file undone once fixed | open in 1.20.1; fixed later by `SESSION_EDITS` | `Correctness.md` #43; §3 |
| 20/C 44: `/ss write changed` overwrites hand edits made during the run | open | `Correctness.md` #44 |
| 20/C 45, 81: user file and Fabric policy written in place; a failed write can empty them | open | `Correctness.md` #45, #81 |
| 20/C 46: an entry with no fields is dropped and removed from the file | open | `Correctness.md` #46 |
| 20/C 52: list command reports success when the Fabric file could not be written | open in 1.20.1; fixed from 1.21.1 (`ListEdit.UNSAVED`) | `Correctness.md` #52 |
| 20/C 82: Fabric list command overwrites hand edits since the last read | open | `Correctness.md` #82 |
| 20/C 83: misspelled or missing setting silently defaulted | open | `Correctness.md` #83 |
| 20/C 88: cache file that cannot be deleted on reload is reused next run | open | `Correctness.md` #88 |
| 20/C 90: migrated Fabric world policy hides the instance file | open | `Correctness.md:420` |
| JSON policy not converted on Forge (1.20.1, 1.21.4 – 1.21.11) and NeoForge (1.21.4 – 26.3) | open | `issues.md` per version; `ADR-6-old-formats.md` §5.2 |
| NeoForge 26.3 may not read a world file left in `<world>/serverconfig/` by 26.2 | unknown (PF-230) | new in this inventory |
| `/ss reload` on Forge and NeoForge rereads no file | as built | new in this inventory; §1.3 |
| Fabric `/ss deny` writes the instance file when the world has none, changing every world of the instance | as built | new in this inventory; §1.5 |

`redo/failure-analysis.md:60` groups 20/C 27, 43–46, 81–83 as the "file of record" class (R11): an in-memory copy and a hand-editable file diverge, and failed or partial writes are not modelled.

## 6. Points the rebuild must decide

**Server policy**

1. Which file is the world's on each loader, given that Forge and NeoForge keep their own folders (`serverconfig`, `syncedconfig`) and the PRD names `<world>/serverconfig/` for all? If the mod owns the file on Forge and NeoForge too, is anything still registered with the loader's config system, given that the loader then rewrites, backs up, resets and sends the file by itself (PF-235, PF-241)?
2. What happens to a TOML that a present NeoForge or Forge build wrote and corrected, and to a 26.3 NeoForge world file in `syncedconfig`?
3. Is the policy read once at start and then only on `/ss reload`, or also on a file watcher of the mod's own? If a watcher, on which thread does it read, and how does it reach the server thread?
4. Before a `/ss deny|gen` save, is the file reread and the edit applied to what is on disk, so that hand edits survive?
5. When the world has no world file, does a list save create one from the instance file's current values, or from the active policy?
6. Is an over-limit list cut to its limit, or replaced by its default (CF-3 says default)? Does that warning say which entries were dropped?
7. Are missing, misspelled and unknown keys warned about?
8. What exactly is the last-good copy: its name, when it is refreshed (load, save, or both), and whether a copy made from a file the mod had to correct counts as good?
9. How are operators told: once at join, at every join until fixed, or also on `/ss reload`?
10. Does the writer keep the admin's comments and layout, or rewrite the file from the declaration as Fabric does now? Is the order of a hand-edited file kept?
11. Should `required_permission_level` and `placements_per_tick` values outside the PRD's new ranges (0–1, above 4096) in existing files be limited with a warning?
12. Are `gen_mods` and `gen_items` included in the policy log line?

**Client files**

13. Is `item_overrides.json` reread on every resource reload, and how are in-memory `/ss item` entries merged with a file that changed on disk?
14. Does `/ss write changed` merge with the file on disk (20/C 44), and does an entry with no fields survive (20/C 46)?
15. What key invalidates the measured cache (20/C 33): pack ids only, pack file sizes and dates, all mod versions, the measurement method number?
16. How does the mod tell a manual resource reload from the first load and from a server pack being applied, and are measurements under server or world packs kept in memory but not saved (CF-10)?
17. Is one write helper used for every file (policy, last-good copy, `set_aside.dat`, client files), and what does it do when the move fails on Windows?
18. Which of the client state in §4 belongs to the game run, which to a client session, and which to a resource-reload generation?

**For the Librarian** (not answered by `redo/survey/INDEX.md` as of 2026-12-17)

19. PF-230 is open: does NeoForge 26.3's `ConfigTracker` read or move an existing `<world>/serverconfig/<name>.toml`?
20. PF-111 is open: on which thread does FML post `ModConfigEvent.Reloading` from its file watcher, on Forge and on NeoForge?
21. PF-233 is open on one point: can a Fabric mod nest night-config as a jar-in-jar beside another mod's copy, and does a shaded, renamed copy (as 1.20.1 does) avoid that?
22. When FML corrects a config file (PF-235), does it keep keys the spec does not declare, and does it rewrite the comments from the spec over the admin's comments?
23. Does `ModConfigSpec.save()` / `ForgeConfigSpec.save()` throw, log, or say nothing when the write fails?
24. Is there a loader or vanilla event that says why a client resource reload happened (first load, F3+T, pack selection change, server pack applied)?
25. Not a platform question, for the ADR author: what `Files.move` with `ATOMIC_MOVE` and `REPLACE_EXISTING` does on Windows when the target is open in another program (PF-240 covers only vanilla's helper).
