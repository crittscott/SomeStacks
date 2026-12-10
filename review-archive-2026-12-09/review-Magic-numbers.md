# Review: Magic-numbers

## Summary
This topic is in good shape. Tunable and geometric numbers are almost all named constants, several of them derived from vanilla's own (`LightEngine.MAX_LEVEL`, `Redstone.SIGNAL_MAX`, `Commands.LEVEL_*`, `GLFW.GLFW_KEY_V`). Every player-facing message goes through `en_us.json`, and every key the code names or composes exists there. Production and GameTest sources use no fully qualified class names outside Mixin target strings and javadoc links. What is left from the mod's growth is a few strings that two places must agree on but that are each written separately. The most important is the render-override JSON field names, which the reader and the writer each spell on their own.

## Findings

### 1. Render-override field names are spelled separately by the reader and the writer
- **Severity:** Medium
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/renderconfig/OverrideJsonCodec.java:29-31 (`FIELD_MODE`, `FIELD_OFFSET`, `FIELD_SCALE`, used by `parse`); common/src/main/java/com/github/crittscott/somestacks/renderconfig/ItemRenderConfig.java:48, 51, 54 (`optionalFieldOf("mode")`, `("scale")`, `("offset")` in `CODEC`, used by `OverrideJsonCodec.entryToJson`)
- **In plain English:** The file that saves your custom item looks (`item_overrides.json`, the generated dumps, and the measured cache) is written by one piece of code and read by another. Each one has its own copy of the setting names "mode", "scale" and "offset".
- **Consequence:** If someone renames a field in one place and not the other, it still compiles. The writer then saves a name the reader rejects as an "Unknown field". Every entry in a player's override file would be treated as malformed and set aside, and the cache would be thrown away and re-measured on every load. Nothing would fail loudly. A maintainer would notice only when players report that their item looks reset.
- **Action:** Declare the three field names once, as package-visible constants in `ItemRenderConfig` or by making `OverrideJsonCodec.FIELD_*` package-visible. Use those constants in both `ItemRenderConfig.CODEC`'s `optionalFieldOf` calls and the `switch` in `OverrideJsonCodec.parse`.
- **Action in plain English:** Both the saving code and the loading code will use one shared list of setting names, so they cannot drift apart. Players will see no difference.
- **Technical detail:** `OverrideJsonCodec.parse` decodes field by field: it switches on `field.getKey()` against its private `FIELD_*` constants, and any other key goes to the `default` branch, which marks the entry malformed. Encoding goes through `ItemRenderConfig.CODEC.encodeStart` in `entryToJson`, and that codec's `RecordCodecBuilder` names the fields with its own literals. The two classes are in the same package, so sharing the constants needs no new class.
- **Verdict:** Fixed
- **Fix:** `OverrideJsonCodec.FIELD_MODE`, `FIELD_SCALE` and `FIELD_OFFSET` are now package-visible and `ItemRenderConfig.CODEC`'s three `optionalFieldOf` calls use them.

### 2. Lang keys built from config keys and gallery ids have nothing checking them
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/command/SsCommand.java:110, 297 (`LIST_MESSAGE_PREFIX + list.key() + "." + outcome.id`); common/src/main/java/com/github/crittscott/somestacks/command/RenderGalleryGenerator.java:79, 100, 109, 118 (`Kind.id`, `Kind.contents`, `Phase.id` and the subject ids `mod`/`mods`/`list` at SsCommand.java:332-341, glued into keys); common/src/main/java/com/github/crittscott/somestacks/ServerConfig.java:424, 432, 467, 474 (the setting keys that become part of the message keys)
- **In plain English:** Some chat messages for the `/ss deny`, `/ss gen` and gallery commands look up their text by a name the code builds on the fly, partly from the names of config settings. Rename a config setting or a gallery type and those messages quietly turn into raw text such as `somestacks.command.list.disable_mods.added`.
- **Consequence:** Today all 45 composed keys exist (checked against `en_us.json`). But the key for a message now depends on a config key in `ServerConfig.Setting`, which is part of the TOML file, and on enum ids in `RenderGalleryGenerator`. A maintainer renaming one of those has no compile error and no test failure. An admin would be the first to see the broken message.
- **Action:** Add a GameTest check in common/src/gametest that loops over every `ServerConfig.Setting` used by `listEditTree` × `ListOutcome`, and every `RenderGalleryGenerator.Kind` × `Phase` × subject the commands send. It should assert that each composed key is present in the mod's `en_us.json`, read from the mod's resources. Alternatively, give `ListOutcome` and `Kind` explicit key strings that do not depend on `Setting.key()`.
- **Action in plain English:** An automatic test will catch a renamed setting or gallery type before any admin sees a raw message name in chat.
- **Technical detail:** `listKey` couples the lang file to the TOML schema: `somestacks.command.list.<setting key>.<outcome>`. `Kind.messageKey` composes `somestacks.command.gallery.<id>.<phase>.<subject>`. The code's own `Kind.skippedUnusableModsKey` / `unusableModKey` / `genModsUnusableKey` compose from `contents`. No gametest reads `en_us.json` or `Language`.
- **Verdict:** Fixed
- **Fix:** New GameTests `ConfigurationChecks.listCommandRepliesExistInLanguageFile` (runs the real `/ss deny` and `/ss gen` list commands through the server dispatcher) and `RenderGalleryChecks.galleryMessagesExistInLanguageFile` (every `Kind`, `Phase` and subject) assert that each reply key exists in `en_us.json`, read from the classpath by `ConfigurationChecks.languageKeys`; the three loaders' `ConfigurationGameTests` wrap both.

### 3. Config and override file names, and the legacy `ingots` field, are each written more than once
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/ServerConfigMigration.java:41 and fabric/src/main/java/com/github/crittscott/somestacks/FabricServerConfig.java:42 (`SomeStacksCommon.MODID + "-server.toml"`); common/src/main/java/com/github/crittscott/somestacks/client/ItemRenderOverrides.java:68, 70 and 162, 163 (`"item_overrides.json"`, `"generated_overrides"`, in the static fields and again in `Sandbox`); common/src/main/java/com/github/crittscott/somestacks/ServerConfigMigration.java:93, 159 (the legacy JSON key `"ingots"`)
- **In plain English:** The name of the server settings file, the name of the client's override file, and the name of an old setting that is being migrated are each typed out in two places.
- **Consequence:** World migration writes `serverconfig/somestacks-server.toml`, and Fabric reads its instance file under the same name. If they ever differ, a migrated world's policy goes into a file the loader never reads, and the admin's settings silently revert to defaults. For the override file, the test sandbox would exercise a different file name from the one players use. For `ingots`, the startup warning about custom ingot entries would go quiet for one of its two paths.
- **Action:** Add a single constant for the policy file name in common, for example `ServerConfig.FILE_NAME = SomeStacksCommon.MODID + "-server.toml"`, and use it in `ServerConfigMigration.prepareWorld` and `FabricServerConfig.loadFor`. In `ItemRenderOverrides`, add `USER_FILE_NAME` and `GENERATED_DIR_NAME` constants used by both the static initializers and `Sandbox`. In `ServerConfigMigration`, add a `LEGACY_INGOTS_FIELD` constant used at both lines. Whether to also pass the file name to the Forge/NeoForge `registerConfig` call depends on that overload existing on this checkout's loaders; confirm it before changing those calls.
- **Action in plain English:** Each file name and old setting name will be written down once, so the migration, the loader, and the tests always agree on which file to use. Players and admins will see no difference.
- **Technical detail:** On Forge/NeoForge, `ServerConfigMigration.prepareWorld` runs from `ServerPolicyMigrationMixin` before the loader opens its world SERVER config. It depends on the loader's default file name being `<modid>-server.toml`, which is a recalled loader fact, not something established from project source. A shared constant does not change that dependency, but it gives it one named home.
- **Related:** The two `Sandbox` copies of the override file names disappear if review-Test-completeness.md #5 removes `Sandbox` from shipped code.
- **Verdict:** Fixed
- **Fix:** Added `ServerConfig.FILE_NAME`, used by `ServerConfigMigration.prepareWorld` and `FabricServerConfig.loadFor`; `ItemRenderOverrides` got `USER_FILE_NAME` and `GENERATED_DIR_NAME` (used by its static fields and `Sandbox`), and `ServerConfigMigration` got `LEGACY_INGOTS_FIELD` (plus `LEGACY_JSON_FILE_NAME`). The Forge/NeoForge `registerConfig` calls were left alone.

### 4. Measured default scale written as `1.0f` instead of the shared default
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/client/measure/AutoRenderProfiles.java:275, 280
- **In plain English:** When automatic measurement gives up and falls back to the plain look, it types in its own "normal size" instead of using the mod's single setting for normal size.
- **Consequence:** `OverrideJsonCodec.DEFAULT_SCALE` is documented as the scale of an entry that names none, and `ItemRenderOverrides.toProfile`, `ClientRenderCommands` and `SsHelp` all use it. If it changes, measured fallbacks keep drawing at 1.0. The cached and dumped profiles would then disagree with what `/ss item <id> <mode>` and the help text say is the default.
- **Action:** Replace both `1.0f` scale arguments in `AutoRenderProfiles.compute` with `OverrideJsonCodec.DEFAULT_SCALE`.
- **Action in plain English:** Items the mod can't measure will always fall back to the same default size the commands and help describe.
- **Technical detail:** `new RenderProfile(RenderMode.TWO_D, 1.0f, RenderOffset.ZERO)` and `new RenderProfile(RenderMode.THREE_D, 1.0f, RenderOffset.ZERO)`. The `1.0f` in `fitScaleFactor` is a different quantity, a multiplier, and stays as it is.
- **Verdict:** Fixed
- **Fix:** Both `1.0f` scale arguments in `AutoRenderProfiles` now use `OverrideJsonCodec.DEFAULT_SCALE`.

### 5. Vertex UV offset is hard-coded while the vertex stride beside it is derived from vanilla's format
- **Severity:** Low
- **Confidence:** Likely
- **Where:** common/src/main/java/com/github/crittscott/somestacks/client/ItemCapture.java:42-45, 52 (`BLOCK_VERTEX_STRIDE` derived from `DefaultVertexFormat.BLOCK.getVertexSize()`; `BLOCK_POSITION_OFFSET = 0` and `BLOCK_UV_OFFSET = 4` literal); consumer at common/src/main/java/com/github/crittscott/somestacks/client/CubeRenderHelper.java:624-626
- **In plain English:** To draw flat item art, the mod reads texture positions out of the game's raw model data. It works out the size of each data record from the game itself, but it hard-codes where the texture position sits inside that record.
- **Consequence:** The comment explains where 4 comes from (three position floats plus a packed color), but if vanilla's block vertex layout differs in a port, the stride follows automatically while the offset silently stays wrong. 2-D items would then draw with scrambled textures and no error. Ports to 1.21.4 through 26.x are where a maintainer would hit this.
- **Action:** Derive both offsets from the same format the stride uses, e.g. `DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.UV0) / Integer.BYTES` and the same for `VertexFormatElement.POSITION`. This depends on `VertexFormat.getOffset(VertexFormatElement)` existing in 1.21.1. That is a recalled API, so the implementer must confirm it from permitted documentation or by compiling. If it does not exist, leave the literals and note in the comment that they must match `BLOCK_VERTEX_STRIDE`'s format.
- **Action in plain English:** The mod will ask the game where texture data sits, the same way it already asks how big each record is, so a future game update can't quietly scramble flat item pictures.
- **Technical detail:** The project source establishes that the layout is half-derived, half-literal. Whether the suggested vanilla accessor exists is unverified.
- **Verdict:** Fixed
- **Fix:** `ItemCapture.BLOCK_POSITION_OFFSET` and `BLOCK_UV_OFFSET` are now derived as `DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.POSITION / UV0) / Integer.BYTES`, like the stride; the accessor is a recalled API that compilation confirms, with the `0`/`4` literals plus a javadoc as the fallback.

### 6. Unexplained 180-degree turn before drawing block-mode items
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/client/CubeRenderHelper.java:466
- **In plain English:** Before drawing an item in "block" mode, the code turns it half a circle, and nothing says why.
- **Consequence:** Every other rotation in this class is either named (`GUI_Y_COUNTER_ROTATION_DEGREES`, `FACE_ROTATIONS`) or explained. This one is a bare `180` with no comment. A maintainer porting the render path, or comparing block mode with 3d mode, cannot tell whether it matches vanilla's item-display facing or corrects something else. They can't safely change it or keep it in step.
- **Action:** Give the rotation a named constant, or put a comment at the call, saying which facing it reproduces. For example, it might turn a block so its front faces the viewer the way the 3d/FIXED path draws it, if that is what it does. Use `180.0f` like the class's other `rotationDegrees` calls.
- **Action in plain English:** One line of explanation will say why block-mode items are turned around, so nobody "fixes" it by accident.
- **Technical detail:** `pose.mulPose(Axis.YP.rotationDegrees(180)); pose.translate(-0.5, -0.5, -0.5);` in `renderBlockItem`, just before `blockRenderer.renderSingleBlock`. The translate is the obvious recentering; the turn is not.
- **Verdict:** Fixed
- **Fix:** `CubeRenderHelper.renderBlockItem` now uses a named `BLOCK_MODE_Y_ROTATION_DEGREES = 180.0f` whose javadoc says what the turn does (it points the block's north face along +Z) and gives no reason beyond that.

### 7. Help audience line is assembled from a sentence fragment
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/command/SsHelp.java:33-35, 274-276; common/src/main/resources/assets/somestacks/lang/en_us.json:103-106
- **In plain English:** The help line saying who may run a command is built by dropping a phrase like "an operator, in game or from the server console" into "Run by %s." A translator can't make that read naturally in languages where the phrase has to change form to fit the sentence.
- **Consequence:** The project convention says lang entries are whole sentences, never fragments put together in code. German, French or Russian packs would have to translate `gate.*` as bare noun phrases out of context and then match the case or article that "Run by" needs. Translators will produce stilted or wrong help text.
- **Action:** Make each `Gate` own a whole-sentence key, for example `somestacks.command.help.audience.operator` = "Run by an operator, in game or from the server console.". Send `Component.translatable(topic.gate.audienceKey)` directly and remove `somestacks.command.help.audience`.
- **Action in plain English:** Each "who can run this" line will be a complete sentence in the language file, so translations read naturally. English players will see the same text as now.
- **Technical detail:** `Component.translatable("somestacks.command.help.audience", Component.translatable(topic.gate.audienceKey))` nests the fragment keys `help.gate.anyone`, `help.gate.operator` and `help.gate.server_admin_in_game` inside "Run by %s.".
- **Verdict:** Fixed
- **Fix:** Each `SsHelp.Gate` now owns a whole-sentence key (`somestacks.command.help.audience.<gate>`) sent directly with `Component.translatable`, and `en_us.json` drops `help.audience` and the three `help.gate.*` fragments with the English text unchanged.

## Drift from the expected way
There is little drift in this topic. Numbers come from vanilla constants where vanilla has one, there are no fully qualified class names, and no player-facing text sits outside the lang file. What remains is the "one concept, one home" rule applied to strings. Each of the following is a value written twice that should be one declaration: the JSON field names shared by a reader and a writer (1), file names and a legacy key (3), the default scale (4), and a vertex layout offset (5). It also covers lang keys whose correctness depends on unrelated identifiers (2). Two smaller items depart from the project's own text and comment rules: an unexplained rotation (6) and a fragment-assembled help sentence (7).
