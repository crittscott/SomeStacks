# Code review work split

This file divides the findings in the `review-*.md` files into lanes that can run at the same time. Each lane owns a set of files, and lanes in the same wave do not edit each other's files except where a row below says so. A later wave starts once the lanes it depends on are done. The detail for each finding lives in its review file; a lane's brief points there. The Build-environment review is out of scope for now.

Finding IDs: Corr (Correctness), Dead (Dead-code), Eff (Efficiency), Exp (Expected-way), Guard (Guarding), Jdoc (Javadocs), Leg (Legacy), LD (Loader-divergence), Log (Logging), Mag (Magic-numbers), MLO (Multiloader-organization), Net (Networking), Org (Organization), Prot (Protection), Rein (Reinvention), Test (Test-completeness). A finding split across lanes names the part each lane takes.

## Shared files

- `en_us.json`: lane 4 owns it. Lane 5 adds one key (Net #1), and lane 2 adds any keys Prot #1 needs. Each re-reads the file immediately before editing.
- `orientation-code.md`, `orientation-player.md`, `docs/*`: each lane updates only what describes the code it changed.
- New regression tests go in the test classes the lane owns.

## Wave 1: six lanes in parallel

### Lane 1: Client gestures
Owns `client/interaction/*` (to be deleted), `ClientGestures`, `StackGestures`, Forge `ForgeClientEvents`, Fabric `FabricClientEvents`, `mixin/MinecraftMixin`. Tests: `ClientGestureChecks`.

1. Org #1, client half: `StackGestures.claimsBlockClick`, `ClientGestures.airClick`/`blockClick`, and the loader call sites. Delete the rule package.
2. LD #1: settle from Fabric API's own source, which may be read, whether a non-`PASS` client `UseBlockCallback` result still sends the use packet. Then add the sync-only listener, or record the fact in `mod-platform-notes.md`.
3. The Jdoc #3 entries for `ForgeClientEvents.onRightClick` and `MinecraftMixin`. The Jdoc #4 entries for `ClientGestures.currentMode`/`displayModeMessage`. The Jdoc #1 entry for `ClientGestureChecks.gestureSyncSendsChangesAndResets`.

### Lane 2: Server gestures and edit gates
Owns `StackInteractions`, `WorldEdits`, `BlockType`, `ServerGestureState`, `AutomationActor`, `EditAuthority`, Forge `ForgeEditAuthority`, `ForgeStackInteractionEvents`, Fabric `FabricEditAuthority`, `FabricStackInteractionEvents`. Tests: `InteractionChecks`, both loaders' `ProtectionGameTests`, Forge `BarColumnGameTests`.

1. Org #1, server half: `StackInteractions.handleUnroutedClick`, called from both loaders' server listeners.
2. Prot #1: the Adventure build rule on `WorldEdits.removeChecked`. The rotate and permanence gestures follow vanilla and are refused when `!player.mayBuild()`. Add gametests both ways.
3. Guard #1, Dead #7 (`BlockType.rotateSound()`), and the `StackInteractions` half of Dead #6 (`handleExistingStack`/`applyExistingStack` become `void`; `StackBlock.use` already ignores the result, so its file needs no edit).
4. Guard #4, `WorldEdits.mayUseAdjacent` part. Mag #3, `UPDATE_RECURSION_LIMIT` part. Org #6, `AutomationActor` part: becomes a constant on `EditAuthority`.
5. Test #2: move both "protection refused the removal" scenarios into common, with a per-loader veto adapter. Test #7: rebuild the Forge placement test around a real stack placement.
6. Jdoc #1 entries in `InteractionChecks`. Jdoc #4 entries for `BlockType.isEnabled` and `ServerGestureState.clear`/`clearAll`.
7. Rein answer 2: remove the spectator/`mayInteract` guard from `applyExistingStack`, since vanilla refuses both before `Block.use`. Adjust any GameTest that relied on it through a direct `useItemOn` call.

### Lane 3: Blocks, runs, and automation storage
Owns `block/*` (`StackBlock`, the three blocks and block entities, `StackBlockEntity`, `StackRun`, `StoragePile`, `SinglesColumn`, `BarColumn`, `RunEdit`, `DropBatch`), `util/*` except `StackGestures` and `BlockType` (`SinglesCubeIdx`, `BarCubeIdx`, `CubeGrid`, `StackItemStorage`, `StackSort`, `StackPlacement`, `ItemOps`), Forge `ForgeRunItemStorage`, `ForgeCapabilityAttachment`, Fabric `FabricRunItemStorage`, and the automation sentence in `docs/server-admin.md`. Tests: `StoragePileChecks`, `SinglesColumnChecks`, `BarColumnChecks`, `StackFoundationChecks`, `GameTestScaffold`, `FabricGameTestSupport`.

1. Org #2: one support predicate per type.
2. Org #3: one Singles/Bar insertion implementation in `StackRun`. Then Eff #1: the per-tick automation growth verdict on `StackRun`, replacing `oncePerSweep`. Prot #2: correct the planning comments and the admin-doc sentence.
3. Dead #1: fold the Singles/Bar block and block-entity copies into `StackBlock`/`StackBlockEntity`.
4. Org #6, `StackSort`/`StackPlacement`/`RunEdit` parts. Moving `StackPlacement.stateFor` onto `StackBlock` changes one call in `StackInteractions:299`. Make that edit after lane 2 finishes, or hand it to lane 2.
5. Leg #2: the `extractAt(int)` and `relocateInto` parts, which also removes the Jdoc #3 `relocateInto` entry. Guard #2. Guard #4: the `at()` and `StackBlockEntity` parts. Dead #5. Dead #6: the `StackItemStorage` and `computeShape` parts. Mag #3: the `DEFAULT_SLOT_LIMIT` part.
6. Rein #1 (`noLootTable`). Dead #10 and Jdoc #2 (`ItemOps`). Jdoc #3: the `GameTestScaffold.seedSlot` entry.
7. Log #3: name the set-aside items. This lane may edit the set-aside warning in `ServerLifecycle`; lane 4 owns the rest of that file.
8. Tests: Test #8 (piston refusal, mob pathfinding), LD #3 (whole-storage Fabric insert), and the Jdoc #1 entries in this lane's `*Checks` classes.
9. Guard answer 1: `onPlace`/`onRemove` never run on a client level, so remove the client checks in `BarStackBE.collapseAbove`, `DropBatch.spawn` (after confirming its `BarStackBE.java:213` caller is server-only) and `StorageStackBlock.onPlace`, and fix `collapseAbove`'s javadoc.
10. Rein answer 1: `setChanged()` already notifies comparators, so the content-change paths call `level.blockEntityChanged` instead, leaving `StackRun.publishComparatorSignal` as the only notifier. Keep a comparator gametest.

### Lane 4: Server config and `/ss` commands
Owns `ServerConfig`, `ServerLifecycle` (except the lane 3 warning), `SsCommand`, `RenderGalleryGenerator`, `ClientRenderCommands`, `en_us.json`, Forge `ForgeServerConfig`, Fabric `FabricServerConfig`, `TomlPolicyFile`, `ServerConfigMigration`. Tests: `ServiceAndConfigChecks`, `TomlPolicyChecks`, both loaders' `CapabilityAndPersistenceGameTests`.

1. Leg #1: drop `Keys`, and make `ListSetting` a `Setting`. Then Dead #4: one entry normalizer.
2. LD #2 (`ServerLifecycle.reloadPolicy`), Guard #5, Log #1, Log #6, and the `ServerLifecycle.starting` part of Leg #2.
3. Org #4: fold `TomlPolicyFile` into `FabricServerConfig`. Then Log #5.
4. Log #4.
5. Dead #2, Mag #1, and the server and command parts of Eff #3.
6. Test #4 (delete the four duplicate loader tests) and Test #6.
7. Jdoc #4 entries: `FabricServerConfig.start`, `ServerConfig.settings`/`Settings.defaults`, `SsCommand.register`, `ClientRenderCommands.register`. Jdoc #1 entry in `ServiceAndConfigChecks`.
8. Guard answer 2: remove the type/spec filter in `ForgeServerConfig.queuePublication`, because Forge posts config events only for configs the mod registered, and it registers only `SPEC`.

### Lane 5: Networking and platform services
Owns Forge `ForgeNetworking`, `ForgePacketHandlers`, `ForgePlatformServices`, Fabric `FabricNetworking`, `FabricClientNetworking`, `FabricPlatformServices`, common `PlatformServices`, `GestureStatePkt`, `ConfigSyncPkt`.

1. Exp #3 (final Forge channel), then Org #5 (fold `ForgePacketHandlers` into `ForgeNetworking`).
2. Exp #2: Fabric typed packets, with the config broadcast left on the raw buffer.
3. Net #1, together with the disconnect-key half of Mag #2. Then the `"unknown"` half of Mag #2, which also edits one line in `ServiceAndConfigChecks`; coordinate with lane 4.
4. The Fabric broadcast forwarder part of Leg #2. Guard #6.
5. Jdoc #4 entries for `GestureStatePkt` and `ConfigSyncPkt`.

### Lane 6: Client rendering and measurement
Owns `CubeRenderHelper`, `StorageStackBER`, `SinglesStackBER`, `BarStackBER`, `BarTextureStore`, `ItemRenderOverrides`, `OverrideJsonCodec`, `AutoRenderProfiles`, `ModelMeasurement`, `ClientRenderPlatform`, Forge `ForgeModelMeasurer`, Fabric `FabricModelMeasurer`. Tests: `RenderOverrideChecks`, plus a new headless check class for Test #3.

1. Exp #1: one common measurement through vanilla's item renderer. Run its confirmation check before replacing the Forge probe.
2. Dead #3, Dead #8, Dead #9.
3. Guard #3, Mag #4, Log #2.
4. Eff #3, the `ItemRenderOverrides.installedNamespaces` part.
5. Test #3.

There are no gametests for drawing. The owner checks the result visually in MultiMC.

## Wave 2

### Lane 7: Forge use-first denial
Depends on lanes 1 and 2. Owns `ForgeStackInteractionEvents`.

1. Corr #2: deny item use on the server for the stack clicks the client claims, using lane 1's `StackGestures.claimsBlockClick`.

### Lane 8: Loader wiring and names
Depends on lanes 1, 4, and 5. Owns the loader entry points and client setup classes (`SomeStacks`, `SomeStacksFabric`, `SomeStacksFabricClient`, Forge and Fabric `*ClientRendering`), `ForgeRegistry`, and, for the moves only, `ForgeClientEvents`, `FabricClientEvents`, `FabricClientNetworking`.

1. MLO #1: matching file names and placement of the loader jobs on both loaders.
2. Jdoc #5 (Forge entry summary) and Jdoc #4 (`ForgeRegistry.init`).
3. Test #5: logout tests through each loader's real logout event. This edits `InteractionChecks.stateAndLogout` (lane 2's file) and `ServiceAndConfigChecks` (lane 4's file), now that both are done.

### Lane 9: Bar Stacks as a chunk-baked model
Depends on lanes 3, 6, and 8. Owns `BarStackBER`, `BarStackBlock`'s render shape, the Bar block model files, and the renderer registration in the loader client setup classes.

1. Eff #2. The loader API names in it are recalled, so confirm them against this checkout's Forge and Fabric versions first. Measure the frame rate before and after.

## Not in a lane

- Test #1 is a modkit change: `tools/validation.ps1` is managed. Add the second Fabric GameTest run with `-PwithCommonProtectionApi=true` in `../modkit`. Until that arrives, the owner does not run `ProtectionApiGameTests` by hand.
- Log open question 1 (whether a Forge dedicated server's console shows `/ss` feedback as raw lang keys) is still unanswered. Check it on a dedicated server before acting.

Every item follows this checkout's staged change workflow; the owner retains manual play-testing.
