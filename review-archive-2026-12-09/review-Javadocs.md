# Review: Javadocs

## Summary
The Javadocs are in good shape. Every public and protected member is documented, and the most recent Javadoc audit on disk (`.validation/javadoc/20261206T012948206Z-0009f2/inventory.json`) reports zero issues across all seven production and GameTest scopes. The production docs describe the current code, with no history or change narratives. I checked about 1,070 production Javadocs and spot-checked their claims against the code; none contradicts its code except one stated count. All 443 `@GameTest` methods reach reproduction text, either directly or through a "See {@link}" to the shared check. The most important fix is a handful of test Javadocs whose "to reproduce in-game" steps a person cannot actually perform or observe; those should say "No in-game form" or give steps that work.

## Findings

### 1. Some test reproduction steps cannot be performed or observed by a player
- **Severity:** Medium
- **Confidence:** Certain
- **Where:** common/src/gametest/java/com/github/crittscott/somestacks/gametest/StoragePileChecks.java:53; common/src/gametest/java/com/github/crittscott/somestacks/gametest/AutomationChecks.java:278; common/src/gametest/java/com/github/crittscott/somestacks/gametest/ProtectionChecks.java:611; common/src/gametest/java/com/github/crittscott/somestacks/gametest/SynchronizationChecks.java:37; common/src/gametest/java/com/github/crittscott/somestacks/gametest/InteractionChecks.java:649; common/src/gametest/java/com/github/crittscott/somestacks/gametest/InteractionChecks.java:699
- **In plain English:** Each automated test is supposed to come with instructions a person can follow in a real game to see the same thing. A few of these instructions ask for something no player can do, like aiming a hopper at one particular slot or making two things happen in the same game tick. Others describe a result you cannot see, or never say what result to look for.
- **Consequence:** The owner play-tests by following these Javadocs in MultiMC. For these tests he either cannot set up the scenario or cannot tell pass from fail, so the manual check is wasted. The automated test is also the only proof of that behavior, which the Javadoc does not admit.
- **Action:** Rewrite each Javadoc so it either gives steps a player can perform with a stated expected observation, or says "No in-game form" and states what it guards, as code-conventions.md § Comments and docs requires:
  - `depositFillsCompatiblePartialBeforeEmptySlot`: say "No in-game form", because the deposit schedules a settle that consolidates the pile on the next tick. This Javadoc already says a click cannot observe the fill order.
  - `storageInsertionAnswersForTheSlotItIsGiven`: say "No in-game form: a vanilla hopper cannot choose the slot it inserts into", matching its Singles and Bar siblings at AutomationChecks.java:121 and :206. Keep the observable half as a separate sentence if wanted: a hopper's stone settles to the base.
  - `mixedStorageSettlementUsesAutomationForCleanup`: give no same-tick steps. Say "No in-game form" for the mixed-actor tick, and explain that it guards the automation identity used when a player and automation both emptied the pile before one settle.
  - `configSnapshotsRoundTripAndPublishAtomically`: state the expected observation, such as which modes the cycle skips and which namespaces `/ss write list` dumps. Otherwise say "No in-game form" for the codec size bound and the atomic publication.
  - `deniedCleanupEmitsOnlyBlockChange`: name the setup, as its ProtectionChecks neighbors do ("inside a claim that denies you block removal").
  - `extractionEventsFollowBlockSurvival` and `deniedCleanupEmitsOnlyBlockChange`: say how the person tells a change vibration from a destroy vibration. If no practical way exists, mark that part "No in-game form".
- **Action in plain English:** These test descriptions will either give steps a person can really follow, with the result to look for, or say plainly that the behavior can only be checked by the automated test. The owner stops spending play-test time on steps that cannot work.
- **Technical detail:**
  - StoragePileChecks.java:53-58 says "this calls the pile's deposit directly to pin which slot fills first, which a click cannot observe slot by slot", then gives in-game steps to observe exactly that. `StoragePile.deposit` (StoragePile.java:234-259) calls `markDirtyBy`, and the settle that follows (`settle()`, StoragePile.java:415) consolidates by identity and repacks from the base. After that settle, filling partial-first and filling empty-first leave identical contents.
  - AutomationChecks.java:278 asks the player to "target a named Storage slot with item automation". The test inserts at flat slot 20 through `GameTestScaffold.Automation.insert(20, …)`. Its siblings at :121 and :206 already say a vanilla hopper cannot choose the position.
  - ProtectionChecks.java:611-614 requires a player click and a hopper pull "in the same tick". The test does both back to back, then calls `settle()` directly (:650-652).
  - SynchronizationChecks.java:37-39 tells the player to "inspect mode cycling and /ss write list" but gives no expected result. The body checks the `ConfigSyncPkt` codec round trip, the 132 KiB bound and `ClientServerSettings.apply`.
  - InteractionChecks.java:699 says "deny cleanup" with no setup. In the test, `observer.install(..., actor -> false)` refuses every removal.
- **Verdict:** Fixed
- **Fix:** Rewrote the six javadocs to give observable steps with expected results or state "No in-game form" for the parts a player cannot perform.

### 2. Forty-eight test Javadocs never say what the test proves
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/gametest/java/com/github/crittscott/somestacks/gametest/AutomationChecks.java:69, :92, :175, :232, :257, :278, :312, :351; ClientCallbackChecks.java:116; ConfigurationChecks.java:409; InteractionChecks.java:500, :544, :649, :699, :791; PolicyParityChecks.java:28; ProtectionChecks.java:567, :611, :1010, :1055, :1177, :1189, :1202, :1215, :1227, :1239; RenderDataChecks.java:49, :100; StoragePileChecks.java:590, :617, :663; UseFirstChecks.java:40 (all under common/src/gametest/java/com/github/crittscott/somestacks/gametest/); fabric/src/gametest/java/com/github/crittscott/somestacks/gametest/AutomationAndPersistenceGameTests.java:37, ConfigurationGameTests.java:76, :150, FabricTransferGameTests.java:130, :514, InteractionGameTests.java:90, ProtectionGameTests.java:150, :268, :514, :684; forge/src/gametest/java/com/github/crittscott/somestacks/gametest/AutomationAndPersistenceGameTests.java:29, ConfigurationGameTests.java:106, ProtectionGameTests.java:356; neoforge/src/gametest/java/com/github/crittscott/somestacks/gametest/AutomationAndPersistenceGameTests.java:30, ConfigurationGameTests.java:108, ProtectionGameTests.java:351
- **In plain English:** Most test descriptions open with one sentence saying what rule the test protects, then how to see it in-game. These 48 jump straight to "To reproduce in-game", so the reader has to work out what is being checked from the steps.
- **Consequence:** In the committed Javadoc (`docs/javadoc/*-gametest`), each method's summary is its first sentence. For these 48 tests the summary is just "To reproduce in-game:", so a maintainer scanning the index cannot tell what each test guards. Some of these tests also check things the steps never mention. For example, the six `…InSimulationAndCommit` checks (ProtectionChecks.java:1177-1239) also prove that a simulated insertion refuses, which has no in-game form, but their Javadocs give only the committed half.
- **Action:** Open each listed Javadoc with one sentence stating the behavior it guards, in the style already used at StoragePileChecks.java:76 or BarColumnChecks.java:48. Where part of what the test checks has no in-game equivalent (simulation, actor identity, packet counts), add "No in-game form for …" for that part.
- **Action in plain English:** Each of these test descriptions will start by saying what rule it protects, and will say which parts can only be checked automatically. The generated test documentation will then list meaningful summaries.
- **Technical detail:** Found by extracting every Javadoc block whose first sentence begins "To reproduce". The loader wrappers that only say "See {@link Check#method}" inherit the problem from their targets. The listed loader-module methods are the loader-only tests whose own Javadoc starts that way.
- **Verdict:** Fixed
- **Fix:** All 48 javadocs now open with one sentence naming the behavior they guard, with "No in-game form for …" added where part of the check has no in-game equivalent.

### 3. Forge and NeoForge logout/shutdown Javadocs miscount the measured cache's save points
- **Severity:** Low
- **Confidence:** Certain
- **Where:** forge/src/main/java/com/github/crittscott/somestacks/client/ForgeClientEvents.java:118, :129; neoforge/src/main/java/com/github/crittscott/somestacks/client/NeoForgeClientEvents.java:110, :121
- **In plain English:** These notes say the client saves its measured item-size cache at "two" moments, leaving a game and shutting down. A third exists: the cache is also saved right after a `/ss write` dump.
- **Consequence:** A maintainer changing when the cache is written will trust "two save points" and miss the save in `ItemRenderOverrides.handleDumpRequest`. The docs also state a count of code elsewhere, which CLAUDE.md § Code Comments forbids because such counts go stale exactly like this.
- **Action:** Drop the count and the cross-reference. Say only what each listener does, for example "Runs SomeStacksClient#onDisconnect, which saves the measured render profile cache", and likewise for `onStopping`.
- **Action in plain English:** The notes will stop claiming a number of save points and just say what each one does, so nobody is misled into missing the save after a dump.
- **Technical detail:** `AutoRenderProfiles.saveCache()` has three callers: `SomeStacksClient.onDisconnect` (SomeStacksClient.java:21), `SomeStacksClient.onStopping` (:35) and `ItemRenderOverrides.handleDumpRequest` (ItemRenderOverrides.java:438). The `handleDumpRequest` Javadoc (ItemRenderOverrides.java:400) itself says the cache "is saved once the dump is done rather than waiting for logout".
- **Verdict:** Fixed
- **Fix:** The Forge and NeoForge `onLoggingOut` and `onStopping` javadocs no longer count save points and just say each runs `SomeStacksClient#onDisconnect` or `#onStopping`, which saves the measured render profile cache.

### 4. Mixin Javadocs carry "recalled, not confirmed" provenance instead of a plain reason
- **Severity:** Low
- **Confidence:** Certain
- **Where:** fabric/src/main/java/com/github/crittscott/somestacks/mixin/StackBlockEntityClientUpdateMixin.java:14-23; forge/src/main/java/com/github/crittscott/somestacks/mixin/ServerPolicyMigrationMixin.java:12-19; neoforge/src/main/java/com/github/crittscott/somestacks/mixin/ServerPolicyMigrationMixin.java:12-19
- **In plain English:** Each code patch that reaches into the game must explain why the simpler options don't work. Three of these explanations end with a note that the reason is remembered rather than checked. That note belongs in the project's platform-notes file, where such facts are tracked.
- **Consequence:** The Javadoc both justifies the Mixin and casts doubt on the justification, so a maintainer cannot tell whether the Mixin is needed. Meanwhile mod-platform-notes.md, the place CLAUDE.md designates for platform facts and how they are known, has no entry for the Fabric `loadWithComponents` fact. When it is eventually verified or disproved, nobody will know to update these Javadocs.
- **Action:** State the reason plainly in each Javadoc. Record the platform fact with its provenance in mod-platform-notes.md: the Forge/NeoForge `ServerAboutToStartEvent` ordering already has an entry at mod-platform-notes.md:72, and the Fabric `loadWithComponents` behavior needs a new `[recalled]` entry. Drop the parenthetical "(recalled …, not confirmed from source)" from all three Javadocs.
- **Action in plain English:** The explanations in the code will just give the reason. The note on how sure we are moves to the project's platform-notes file, where it can be checked and updated in one place.
- **Technical detail:** CLAUDE.md § Reference files directs platform facts, "marked with how it is known", into mod-platform-notes.md. code-conventions.md § Comments and docs says "A javadoc states what is true now." The three Javadocs end with "(recalled vanilla behavior, as is {@code loadWithComponents} being final, not confirmed from source)", "(recalled Forge ordering, not confirmed from source)" and "(recalled NeoForge ordering, not confirmed from source)".
- **Verdict:** Fixed
- **Fix:** Dropped the "recalled, not confirmed" parentheticals from the three mixin javadocs and stated each reason plainly; mod-platform-notes.md already records both facts, so it needed no change.


## Drift from the expected way
No drift from vanilla or loader conventions shows up in the Javadocs. Mixin Javadocs explain why loader events don't suffice, loader adapters name the native event and priority they use and why, and the docs describe the code as it is. The departures are from the project's own documentation rules: test reproduction text that cannot be followed (finding 1) or that omits what the test proves (finding 2), a stated count of code elsewhere (finding 3), and provenance hedges in Javadoc instead of mod-platform-notes.md (finding 4). Each touches a handful of places rather than a widespread pattern.


