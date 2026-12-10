# Review: Magic-numbers

## Summary
The code is in good shape for this topic: production code sends no literal player text, every translation key used in code exists in `en_us.json`, tunable and geometric numbers are named constants (often derived from vanilla's, such as `Commands.LEVEL_*`, `LightEngine.MAX_LEVEL`, `Block.UPDATE_ALL`), and fully qualified class names appear only in GameTest sources. What evolution left behind is help text that restates code-owned counts, lang lines and message keys assembled from fragments, and a few hand-rolled conversions where vanilla names the operation. The most useful fix is to make the gallery and list message keys a closed set, so a mistyped piece becomes a compile error instead of a raw key in chat. The namespace limits declared twice are covered by Networking finding 1, the migration's repeated old-item test and field names by Legacy findings 2 and 3, and the `"Rotation"` literal by Legacy finding 1.

## Findings

### 1. Help text states gallery counts the code owns
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/resources/assets/somestacks/lang/en_us.json:124 ("nine items to a stack"), :151 ("one bar per ingot and eight to a block"); owning values at common/src/main/java/com/github/crittscott/somestacks/command/RenderGalleryGenerator.java:52 and :59 (`StorageCubeIdx.LAYER_SIZE`, `BarCubeIdx.LAYER_SIZE`)
- **In plain English:** `/ss help gallery` and `/ss help ingotgallery` say how many items go on each gallery stack, but those numbers are typed into the text instead of being taken from the game logic, unlike the other help lines that quote limits.
- **Consequence:** If a stack's layer size changes (as it would for a different grid), the help keeps telling server admins the old count. `SsHelp` already passes code-owned values into `item.detail.2`, `gen.detail.3` and `deny.detail.2`, so these two lines are the inconsistent ones.
- **Action:** Change the two lang entries to take `%s` arguments and pass `StorageCubeIdx.LAYER_SIZE` and `BarCubeIdx.LAYER_SIZE` through `SsHelp.detail(...)` for `gallery.detail.1` and `ingotgallery.detail.1` (or expose `Kind.itemsPerStack` and pass that).
- **Action in plain English:** The help reads the per-stack count from the same place the gallery builder does. Admins see the same text today; it stays correct if the layout ever changes.
- **Technical detail:** `SsHelp.detail(key, args)` exists for exactly this ("with the values it states taken from the code that owns them"). The two entries are the only help details that embed a code-owned number as prose.
- **Verdict:** Confirmed.
- **Fix:** Both help entries take `%s`; `SsHelp` passes `Kind.itemsPerStack()` (help now shows 9 and 8 as numerals).

### 2. Each help index line is assembled from two lang fragments
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/command/SsHelp.java:220–228; common/src/main/resources/assets/somestacks/lang/en_us.json:108–109
- **In plain English:** Each line of `/ss help` ("/ss gallery - Build galleries…") is glued together in code from two separate translation pieces, "  /ss %s" and " - %s".
- **Consequence:** A translator cannot reorder or re-punctuate the line (for example, putting the description first or using a different separator), which the project's lang rule forbids; a translation pack has to translate two meaningless fragments.
- **Action:** Replace `index_command` and `index_summary` with one key, e.g. `"somestacks.command.help.index_line": "  /ss %s - %s"`, and pass the command name and summary as arguments, styling them with `Component.literal(topic.name).withStyle(YELLOW)` / `Component.translatable(topic.summaryKey).withStyle(GRAY)` as the arguments rather than by appending.
- **Action in plain English:** Each help line becomes one whole sentence in the language file. The help looks the same in English; translators can arrange it naturally.
- **Technical detail:** `topic_title` (:254–257) already shows the whole-line pattern with two arguments; the index line should follow it. Styled arguments keep the two colors.
- **Verdict:** Confirmed.
- **Fix:** One `somestacks.command.help.index_line` key ("  /ss %s - %s") with styled arguments; `index_command`/`index_summary` deleted. The separator is now yellow instead of gray.

### 3. Gallery and list message keys are composed from loose string fragments
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/command/SsCommand.java:270–272, :306–311, :521, :528, :534, :594, :599, :608, :613, :625, :634; common/src/main/java/com/github/crittscott/somestacks/command/RenderGalleryGenerator.java:76–108
- **In plain English:** Several chat messages pick their text by gluing words like "created_partial", "mods" or "removed" into a translation name at run time.
- **Consequence:** A typo in one of those words still compiles and shows the player the raw key (e.g. `somestacks.command.gallery.bar.create.mods`) instead of a sentence. `listKey` also builds lang names from `ServerConfig.Setting.key()`, so renaming a config setting silently breaks the eight list messages for that setting.
- **Action:** Make the closed sets enums: a gallery `Phase` (`BUILDING("building")`, `CREATED("created")`, `CREATED_PARTIAL("created_partial")`), the subject ids `mod`/`mods`/`list` as constants on `Subject`, and a list `Outcome` enum (`ADDED`, `CONTAINS`, `EMPTY`, `ENTRIES`, `MISSING`, `REMOVED`) taken by `listKey`. Keep the key prefix in one constant, as `LIST_MESSAGE_PREFIX` already is.
- **Action in plain English:** The pieces of message names come from a fixed list in the code rather than free-typed words. Players see no change; a mistyped piece becomes a compile error instead of a broken chat line.
- **Technical detail:** "Name sentinel values. Use an enum … for a closed set." `galleryMessage(kind, "created_partial", …)` and `listKey(list, "contains")` pass bare strings; the valid values are listed only in javadoc.
- **Verdict:** Confirmed.
- **Fix:** `RenderGalleryGenerator.Phase` enum, `Subject` constants, and a `ListOutcome` enum taken by `listKey`; every composed key is unchanged and present in `en_us.json`.

### 4. Color channel arithmetic is hand-rolled beside vanilla's color helpers
- **Severity:** Low
- **Confidence:** Likely
- **Where:** common/src/main/java/com/github/crittscott/somestacks/client/BarTextureStore.java:367–370; common/src/main/java/com/github/crittscott/somestacks/client/ItemCapture.java:234–237
- **In plain English:** Two spots take colors apart or put them together with raw bit-shifting and `* 255`, while the same files already use Minecraft's own color helper for everything else.
- **Consequence:** The ABGR byte order at BarTextureStore:370 is easy to get wrong when edited or ported (the shifts are the only record of which byte is which), and a wrong order silently tints every auto-tinted bar the wrong hue. Readers must decode the shifts to confirm it.
- **Action:** At BarTextureStore:370 read channels with `FastColor.ABGR32.alpha/red/green/blue(abgr)` (or convert with the vanilla ABGR→ARGB helper), and at ItemCapture:236 use vanilla's float-to-ARGB helper (`FastColor.ARGB32.colorFromFloat(a, r, g, b)`) if it exists in 1.21.1. These names are recalled, not verified: confirm them in the 1.21.1 `FastColor` API before changing working code, and leave the code as it is if they are absent.
- **Action in plain English:** Color conversions use Minecraft's built-in helpers instead of hand-written bit math. Bars look the same; the code says what each step means.
- **Technical detail:** `NativeImage.getPixelRGBA` returns ABGR; the code builds ARGB from `abgr >>> 24, abgr & 255, (abgr >>> 8) & 255, (abgr >>> 16) & 255`. The file already uses `FastColor.ARGB32.red/green/blue/alpha/color/multiply`. Needed evidence: the 1.21.1 `net.minecraft.util.FastColor` member list.
- **Verdict:** Confirmed (owner: guess the API).
- **Fix:** `BarTextureStore` reads channels with `FastColor.ABGR32`; `ItemCapture` uses `FastColor.ARGB32.colorFromFloat` and its one-line `color` helper is gone.

### 5. Chunk coordinates computed with a raw bit shift
- **Severity:** Low
- **Confidence:** Likely
- **Where:** common/src/main/java/com/github/crittscott/somestacks/block/StackBlockEntity.java:605
- **In plain English:** To find which chunk a block is in, the code divides by 16 with a bit trick instead of using Minecraft's named helper for it.
- **Consequence:** Minor: a reader must recognize `>> 4` as block-to-chunk conversion; it is the one place the mod spells out a platform conversion vanilla names.
- **Action:** Use `SectionPos.blockToSectionCoord(pos.getX())` / `SectionPos.blockToSectionCoord(pos.getZ())`, or pass a `ChunkPos` built from `pos` if `getChunkNow` is reached through one. This helper is recalled as present in 1.21.1; confirm before changing.
- **Action in plain English:** The chunk lookup uses Minecraft's own name for the conversion. Nothing behaves differently.
- **Technical detail:** `serverLevel.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4)` in `finishPendingMigration`. Needed evidence: the 1.21.1 `SectionPos` API.
- **Verdict:** Confirmed.
- **Fix:** `finishPendingMigration` uses `SectionPos.blockToSectionCoord`.

### 6. GameTests use fully qualified class names instead of imports
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/gametest/java/com/github/crittscott/somestacks/gametest/AutomationAndPersistenceChecks.java:416, :421, :466; common/src/gametest/java/com/github/crittscott/somestacks/gametest/BarColumnChecks.java:85; common/src/gametest/java/com/github/crittscott/somestacks/gametest/ProtectionChecks.java:223; fabric/src/gametest/java/com/github/crittscott/somestacks/gametest/ProtectionApiGameTests.java:142; fabric/src/gametest/java/com/github/crittscott/somestacks/gametest/ProtectionGameTests.java:240
- **In plain English:** A few test files spell out a class's full package path inline instead of importing it at the top, as the rest of the code does.
- **Consequence:** These lines are longer and harder to scan, and a package move is missed by import-organizing tools. It is test code only.
- **Action:** Import `com.github.crittscott.somestacks.block.StackDataMigration`, `com.mojang.brigadier.exceptions.CommandSyntaxException`, `net.minecraft.world.level.block.SnowLayerBlock`, and `net.minecraft.world.phys.shapes.Shapes`, and use the simple names.
- **Action in plain English:** Tests name classes the same way the rest of the mod does. Nothing a player sees changes.
- **Technical detail:** The project rule allows fully qualified names only in reflective strings, Mixin targets and javadoc links. No production source has one outside those exemptions (Mixin `targets` strings in the Forge/NeoForge `ServerPolicyMigrationMixin` and javadoc `{@link}`s are exempt).
- **Verdict:** Confirmed.
- **Fix:** All seven sites import `StackDataMigration`, `CommandSyntaxException`, `SnowLayerBlock` and `Shapes`.

## Drift from the expected way
Drift in this topic is small and local. Player text is fully in the lang file, the disconnect messages carry fallbacks as required, and numbers either derive from vanilla constants or are named. The departures are leftovers: help prose that restates code values (1), two lang fragments glued into a line (2), closed sets passed as bare strings (3), and a couple of hand-rolled conversions where vanilla names the operation (4, 5). The fully qualified names (6) are confined to test sources.
