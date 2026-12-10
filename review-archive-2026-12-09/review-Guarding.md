# Review: Guarding

## Summary
Guarding is mostly where it belongs: client updates and the config payload are validated once at the trust boundary, filesystem and third-party model failures are isolated, and the server-side run, gesture and edit code largely trusts Minecraft, the loaders and its own callers. Most of what evolution left behind is small and harmless: guards for conditions the code itself already rules out, and one guard in the Forge and NeoForge config adapters that exists only for GameTests. The most important fix is to narrow the broad `RuntimeException` catches around policy and cache file parsing, which currently report the mod's own bugs to admins as "your file is broken".

## Findings

### 1. Config and cache readers treat the mod's own bugs as a broken file
- **Severity:** Medium
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/TomlPolicyFile.java:126, common/src/main/java/com/github/crittscott/somestacks/TomlPolicyFile.java:179, common/src/main/java/com/github/crittscott/somestacks/ServerConfigMigration.java:105, common/src/main/java/com/github/crittscott/somestacks/ServerConfigMigration.java:162, common/src/main/java/com/github/crittscott/somestacks/client/measure/AutoRenderProfiles.java:236
- **In plain English:** When the mod reads or writes its settings file, the old settings file, or its saved render measurements, it catches every kind of program error, not only "the file is unreadable or badly written". A mistake in the mod's own code then shows up as a warning telling the admin to fix their file.
- **Consequence:** A server admin who hits a defect in the mod's policy decoding or writing (a null dereference in `TomlPolicyFile.decode`, `Settings.from`, or `encode`) is told "Could not read server policy ...; Fix it and run /ss reload" or "Failed to write server policy", goes looking for a problem in a valid file, and the policy silently stays at its previous value or defaults. The maintainer gets no crash and no clear bug report. The same masking applies to the measured-cache reader on the client.
- **Action:** Catch only what the parsers and the filesystem throw. In `TomlPolicyFile.read` catch `IOException | ParsingException` (NightConfig's parse failure); in `TomlPolicyFile.write` catch `IOException` only, since encoding the mod's own `Settings` has no expected failure. In `ServerConfigMigration.readJson` and `reportRetainedIngots`, and in `AutoRenderProfiles.loadCacheOnce`, catch `IOException | JsonParseException` and replace the exception-driven type tests (`getAsJsonObject()`, `getAsString()` on a wrong-typed element) with explicit `isJsonObject()`/`isJsonPrimitive()` checks, as `ItemRenderOverrides` already does at lines 235 and 507.
- **Action in plain English:** The mod would still warn when a settings or cache file is genuinely unreadable or malformed, but a bug in the mod itself would surface as a real error instead of a misleading "fix your file" message.
- **Technical detail:** code-conventions.md says to catch the narrowest exceptions that can occur, not to use a caught exception as a type test, and not to catch ordinary processing defects and report them as malformed input. `AutoRenderProfiles.loadCacheOnce` states the intent in its comment ("a field of the wrong JSON type"), relying on `IllegalStateException`/`ClassCastException` from Gson accessors. `TomlPolicyFile.read` wraps `decode(...)`, which is pure mod code after `TomlParser.parse`. `TomlPolicyFile.write` wraps `TomlWriter.writeToString(encode(settings))`, which has no expected runtime failure. `ServerConfigMigration.readJson` wraps `TomlPolicyFile.decode` as well. `ItemRenderOverrides` shows the narrow form this mod already uses elsewhere.
- **Verdict:** Fixed
- **Fix:** Narrowed the catches to `IOException | ParsingException` (read), `IOException` (write) and `IOException | JsonParseException` (migration and cache), and replaced the exception-driven type tests with explicit `isJsonObject()`/`isJsonPrimitive()` checks.

### 2. Forge and NeoForge config listeners carry a guard that only GameTests need
- **Severity:** Low
- **Confidence:** Certain (backend check); Likely (spec check)
- **Where:** forge/src/main/java/com/github/crittscott/somestacks/ForgeServerConfig.java:70-75, neoforge/src/main/java/com/github/crittscott/somestacks/NeoForgeServerConfig.java:70-75
- **In plain English:** When the loader reloads the mod's settings file, the mod checks that the settings handler is still its own. In a real game it always is; only automated tests swap in a different handler.
- **Consequence:** Shipped code carries behavior that exists only for tests, which CLAUDE.md forbids, and a maintainer reading it looks for a production case where the backend changes and finds none. The second half of the check, `config.getSpec() == spec`, guards against config events for another spec on the mod's own event bus, where this mod registers exactly one config.
- **Action:** Remove `ServerConfig.backend() == this` from `onConfigChanged` in both adapters. Have the GameTests that install a temporary backend (`PolicyParityChecks`, the loaders' `ConfigurationGameTests`) not depend on it, which they already do in practice because they do not fire native config events while swapped. Remove the `ownSpec` comparison too, once the owner confirms that `ModConfigEvent` reaches only the owning mod's bus on Forge 52 and NeoForge 21.1. This is recalled and needs loader documentation or the owner's confirmation.
- **Action in plain English:** The config-reload hook would simply reload the policy whenever the loader says the mod's file changed. Players and admins would see no difference.
- **Technical detail:** `ServerConfig.install` is called once in production, from each entry point (`SomeStacksForge:50`, `SomeStacksNeoForge:43`, `SomeStacksFabric:29`); every other call is in `src/gametest`. `onConfigChanged` is reached only from `onLoading`/`onReloading`, which are registered on the mod's own bus.
- **Verdict:** Fixed (decision: keep both guards; the removal rested on recalled facts, so the comment was rewritten instead)
- **Fix:** Kept the backend and spec tests in both adapters' `onConfigChanged` and rewrote the comment to name the case each covers.

### 3. The "item resolves to no model" path can never run
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/client/ItemCapture.java:67, common/src/main/java/com/github/crittscott/somestacks/client/ItemCapture.java:150-165, common/src/main/java/com/github/crittscott/somestacks/client/measure/ModelMeasurement.java:67-69
- **In plain English:** The measuring code checks whether an item has no model at all, but by the time it checks, the code has already used that model, so the answer is always "it has one".
- **Consequence:** A maintainer reads a failure case ("item resolves to no model") and a documented fallback (`gui3d` "true when no model was resolved") that no item can reach. The measured-profile logic looks as if it handles a case it does not, and changes to it must keep a branch that tests cannot exercise.
- **Action:** Delete `ItemCapture.isEmpty()` and the `capture.isEmpty()` branch in `ModelMeasurement.measure`. Drop the "true when no model was resolved" clause from `gui3d()`'s javadoc. Keep `model` as a per-capture field only if `render` needs it, without promising absence to callers.
- **Action in plain English:** Removes a dead check from how the mod measures item models. Rendering and measurements stay exactly the same.
- **Technical detail:** `ItemCapture.capture` assigns `capture.model = renderer.getModel(...)` and immediately dereferences it (`capture.model.isGui3d()`, line 133) before returning. The only caller of `isEmpty()` is `ModelMeasurement.measure`, directly after `ItemCapture.capture(...)`. A null model would throw at line 133, which the surrounding `catch (RuntimeException)` would report as "measurement threw", never as "item resolves to no model".
- **Verdict:** Fixed
- **Fix:** Deleted `ItemCapture.isEmpty()` and the `ModelMeasurement.measure` branch, made `model` a local in `capture`, and dropped the "no model resolved" clause from the `gui3d()` javadoc.

### 4. Disabled-mod lookup re-normalizes namespaces that come from the item registry
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/ServerConfig.java:761-769; callers common/src/main/java/com/github/crittscott/somestacks/util/ItemOps.java:148, common/src/main/java/com/github/crittscott/somestacks/command/SsCommand.java:449, common/src/main/java/com/github/crittscott/somestacks/command/SsCommand.java:500
- **In plain English:** When the server checks whether an item's mod is blocked, it first trims and lowercases the mod's name, even though that name comes straight from the game's own item list and is always lowercase with no spaces.
- **Consequence:** The predicate promises to match "in any case", but every production caller passes a `ResourceLocation` namespace, which is already lowercase and trimmed. The client's matching predicate, `ClientServerSettings.isDisabled`, matches exactly. A maintainer sees two forms of one rule and must work out which is right. `isModDisabled` also runs for every automation insert through `BlockType.admits`.
- **Action:** Make `ServerConfig.isModDisabled` a plain `disabledMods.contains(namespace)` and document that it takes a registry namespace. Normalization stays where user text enters, in `prepareNamespaces` and `addListEntry`.
- **Action in plain English:** The server's "is this mod blocked?" check would look names up as given, the same way the client already does. Blocked mods stay blocked exactly as before.
- **Technical detail:** `ItemOps.isItemFromDisabledMod` passes `BuiltInRegistries.ITEM.getKey(...).getNamespace()`. `SsCommand.selectItems` passes a parsed `ResourceLocation`'s namespace. `galleryNamespaces` passes `ServerConfig::isModDisabled` as a predicate over `showable.keySet()`, which is built from registry keys. The GameTests pass lowercase literals. `disabledMods` is built from `prepareNamespaces`, which already normalized every entry.
- **Related:** review-Organization.md #3 consolidates the deny check built on this same predicate; fix the two together.
- **Verdict:** Fixed
- **Fix:** `ServerConfig.isModDisabled` is now a plain `disabledMods.contains(namespace)` documented as taking a registry namespace.


### 5. Fabric slot extraction has a check that can never fail
- **Severity:** Low
- **Confidence:** Certain
- **Where:** fabric/src/main/java/com/github/crittscott/somestacks/block/FabricRunItemStorage.java:361-364
- **In plain English:** When a hopper or pipe on Fabric takes items out of a stack, the code checks that it is taking at least one item, at a point where it already must be.
- **Consequence:** This is a dead branch in the transaction code, the most delicate adapter in the mod. A reader has to work out whether zero can really reach that point, and it cannot.
- **Action:** Delete the `if (amount <= 0) return 0;` block in `RunSlot.extract`.
- **Action in plain English:** Removes a do-nothing check from Fabric automation. Hoppers and pipes behave the same.
- **Technical detail:** `maxAmount == 0` has already returned, and `StoragePreconditions.notBlankNotNegative` rejects negatives, so `maxAmount >= 1`. `current.isEmpty()` has already returned, so `current.getCount() >= 1`. Therefore `amount = (int) Math.min(maxAmount, current.getCount()) >= 1`.
- **Verdict:** Fixed
- **Fix:** Deleted the unreachable `amount <= 0` return in `RunSlot.extract`.

### 6. The Fabric air-click mixin null-checks fields vanilla's own method relies on
- **Severity:** Low
- **Confidence:** Likely
- **Where:** fabric/src/main/java/com/github/crittscott/somestacks/mixin/MinecraftMixin.java:31-41
- **In plain English:** The hook that notices an empty-hand right-click into the air checks whether there is a player and a game mode, at a moment when the game only gets there with both present.
- **Consequence:** These are guards against an impossible state, plus `@Nullable` shadows that force them. The mixin's javadoc lists the vanilla gates it reapplies, and a reader can mistake these checks for real gates.
- **Action:** Drop the `player == null` and `gameMode == null` tests. Keep the `hitResult` handling, because vanilla itself tolerates a null `hitResult` there. Satisfy NullAway with a handler-local `@SuppressWarnings("NullAway")` whose reason says `startUseItem` runs only in a world and that vanilla dereferences both fields at its start. Confirm that vanilla 1.21.1 `Minecraft.startUseItem` dereferences `gameMode` and `player` unconditionally and runs only with a player present. This is recalled.
- **Action in plain English:** Removes two "is anyone playing?" checks from the right-click hook. Cycling the stack mode with an empty hand works as before.
- **Technical detail:** The injection is at `HEAD` of `startUseItem`. As recalled, vanilla's body begins with `this.gameMode.isDestroying()` and `this.player.isHandsBusy()` without null checks, and `handleKeybinds`, the caller, runs only with a player. Other guards in this mixin (`isDestroying`, `isHandsBusy`, the miss test) are real gates and stay.
- **Verdict:** Fixed (decision: remove; vanilla fact recorded [recalled] in mod-platform-notes.md)
- **Fix:** Dropped the `player` and `gameMode` null tests in `MinecraftMixin` (injection is at `HEAD`) and added a handler-local `NullAway` suppression with the vanilla reason.

### 7. Migration code re-tests the type of entries read from compound-typed lists
- **Severity:** Low
- **Confidence:** Likely
- **Where:** common/src/main/java/com/github/crittscott/somestacks/block/StackDataMigration.java:68, 78, 92, 234, 245, 435
- **In plain English:** When the mod upgrades old saved stacks, it asks the game for "the list of item entries", then checks each entry to see whether it really is an item entry, which the game has already guaranteed.
- **Consequence:** The migration layer reads as if non-compound entries can arrive and be set aside. A maintainer extending recovery would design for an input that cannot occur, while the real loss case, a list of the wrong element type, comes back empty from `getList` and is never seen by these checks.
- **Action:** Iterate those lists with `list.getCompound(i)` (or cast once per element) and remove the `instanceof CompoundTag` tests and their set-aside branches for non-compounds. Keep the slot-range and parse checks, which are real. Confirm that 1.21.1 `CompoundTag.getList(key, Tag.TAG_COMPOUND)` returns only compound elements (an empty list otherwise). This is recalled.
- **Action in plain English:** Simplifies the code that upgrades old worlds. Saved items are recovered or set aside exactly as now.
- **Technical detail:** Every list these loops walk comes from `getList(StackItemStorage.TAG_ITEMS | TAG_SET_ASIDE, Tag.TAG_COMPOUND)` (lines 63-64, 228, 230, 386, 393), and `retained` holds only copies of those entries. `isLegacyItem` at line 468 already uses `list.getCompound(i)` on the same lists without a type test.
- **Verdict:** Fixed (decision: remove; vanilla fact recorded [recalled] in mod-platform-notes.md)
- **Fix:** `StackDataMigration` now iterates those lists with `getCompound(i)` and no longer tests for or sets aside non-compound entries, keeping the slot and parse checks.

### 8. Gallery placement checks build height before a call that already does
- **Severity:** Low
- **Confidence:** Likely
- **Where:** common/src/main/java/com/github/crittscott/somestacks/command/RenderGalleryGenerator.java:405, common/src/main/java/com/github/crittscott/somestacks/command/RenderGalleryGenerator.java:467-469
- **In plain English:** Before placing a gallery block, the mod checks that the spot is inside the world's height limits, then asks the game to place the block, and the game makes the same check itself.
- **Consequence:** There is a redundant guard in front of a vanilla call, and a `placeStack` helper whose only content is that duplicate plus `setBlock`.
- **Action:** Remove the `isOutsideBuildHeight` tests. Have `fillStorageStack`/`fillBarStack` call `level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL)` directly and use its `false` result, then delete `placeStack`. Confirm that 1.21.1 `Level.setBlock` returns `false` outside build height. This is recalled.
- **Action in plain English:** Galleries are built exactly as before, with one less duplicate check.
- **Technical detail:** `placeStack` is `isOutsideBuildHeight` followed by `setBlock` returning its result. The floor loop at line 405 guards the same call the same way.
- **Verdict:** Fixed (decision: remove; vanilla fact recorded [recalled] in mod-platform-notes.md)
- **Fix:** Removed both build-height tests, made `fillStorageStack` and `fillBarStack` call `level.setBlock` directly and use its result, and deleted `placeStack`.

## Drift from the expected way
Drift in this topic is light and scattered rather than systemic. The trust boundaries (client block-entity updates, `GestureStatePkt`, `ConfigSyncPkt`, filesystem I/O, third-party model capture) are guarded where vanilla and the loaders expect. The departures are leftovers: broad exception catches used as type tests and defect masks around file parsing, where the mod's own `ItemRenderOverrides` already shows the narrow form (1). A production guard exists solely for GameTests (2). The rest are re-checks of facts the code, a codec, or vanilla already guarantees (3–8). None changes player-visible behavior.
