# Client names across versions

Format and rules: `INDEX.md`. Path shorthand as in `networking.md`. "Client list": the Minecraft and loader classes and members used by the mod's client code (`client/` packages and client mixins of `common`, `fabric`, `forge` and `neoforge`) in 1.20.1, 1.21.1, 1.21.11 and 26.3. The full per-member table, with the declaration in each version, is `client-names-table.csv`: vanilla rows first, then one block per loader. `=` means the same as in the version before it.

How it was made: with the script described in `shared-names.md`, extended to the loaders' sources. As a second test the client code of 1.21.1, 1.21.11 and 26.3 was type-checked against the vanilla sources of the other versions from 1.21.1 on, and the errors were compared with the table. Not covered: 1.21.4, 1.21.8 and 26.1 to 26.2 may have names the mod never used; Forge's event library was not gathered for 1.21.4 and 1.21.8 (the Forge sources there show which names they import); members that mixins name in strings were looked up by hand.

"Valid" below means the source compiles, not that behaviour is the same. Groups in the table: `a` the same declaration in every version; `a*` the same source compiles although the declaration differs; `b` the same from 1.21.1, different in 1.20.1; `c` only renamed or moved; `d` changed shape. Loader rows that are none of the first three have `x`.

### PF-189 Which vanilla classes and members of the client list are the same in every version?
- Fact: 90 of 145 classes exist under the same full name in all ten versions. The entries below name the others. Members:

| Topic | a | a* | b | c | d |
| --- | --- | --- | --- | --- | --- |
| key mappings | 3 | 0 | 0 | 3 | 4 |
| screens and messages | 4 | 0 | 0 | 0 | 4 |
| resource reload | 19 | 0 | 0 | 0 | 4 |
| models and item drawing | 18 | 0 | 22 | 6 | 58 |
| block-entity renderers | 0 | 3 | 0 | 2 | 14 |
| textures | 14 | 0 | 0 | 14 | 11 |
| client commands | 4 | 0 | 0 | 2 | 0 |
| geometry | 77 | 0 | 0 | 0 | 0 |
| other | 36 | 5 | 3 | 18 | 4 |
| total | 175 | 8 | 25 | 45 | 99 |

  - In groups c and d an old and a new name count separately.
  - Geometry (JOML vectors and matrices, `Vec3`, `AABB`, `Direction`) is the same throughout.
  - "Other" is mostly the general names in `shared-names.md`: `ResourceLocation` to `Identifier` and `ResourceKey.location()` to `identifier()` in 1.21.11, `InteractionResultHolder` gone in 1.21.4, data components from 1.21.1. `Level.isClientSide()` is valid in every version; the field is private from 1.21.11. `Minecraft.getInstance`, `player`, `hitResult`, `gameMode`, `execute`, `MultiPlayerGameMode.isDestroying` and `LocalPlayer.isHandsBusy` are valid in every version.
  - Mixin targets: `Minecraft.startUseItem()` (private, no parameters) is in every version. `SpriteContents.originalImage` is a private field in every version. `BlockEntity.loadWithComponents` is from 1.21.1, with `ValueInput` from 1.21.8.
- Checked: by script, all versions; `MC/client/Minecraft.java` and `MC/client/renderer/texture/SpriteContents.java` by hand
- Versions: all compared
- Asked by: batch-010 N7; Cited by: none yet

### PF-190 Client names: key mappings
- Fact:

| Use | Versions | Name |
| --- | --- | --- |
| Make a mapping | to 1.21.8 | `new KeyMapping(String, InputConstants.Type, int, String category)` |
| | from 1.21.11 | the last parameter is a `KeyMapping.Category`, from `KeyMapping.Category.register(id)` |
| Key type | to 26.2 | `InputConstants.Type.KEYSYM` |
| | 26.3 | `InputConstants.Type.KEYBOARD` |
| Key number | all | `InputConstants.KEY_V` and the like. The numbers change in 26.3 (V: 86, then 25) |
| | to 26.2 | `GLFW.GLFW_KEY_V`. GLFW is gone in 26.3 |
| Tracked state | all | `KeyMapping.isDown()` (see PF-173) |

- Checked: by script, all versions; `com/mojang/blaze3d/platform/InputConstants.java` by hand
- Versions: all compared
- Asked by: batch-010 N7; Cited by: none yet

### PF-191 Fabric: is the key bound to a mapping physically down now?
- Fact: no single public call answers it. A mod gets the bound key, then asks by its type.
- Fact, the bound key:
  - Fabric: `KeyBindingHelper.getBoundKeyOf(mapping)`; from 26.1 `KeyMappingHelper.getBoundKeyOf(mapping)`.
  - Vanilla: the field `key` is not public (private, from 1.21.11 protected). `InputConstants.getKey(mapping.saveString())` is public in every version and gives the same key.
- Fact, the state:

| Bound to | to 1.21.8 | 1.21.11 to 26.2 | 26.3 |
| --- | --- | --- | --- |
| Keyboard key | `InputConstants.isKeyDown(long window, int key)`, with `Window.getWindow()` | `isKeyDown(Window, int)` | `isKeyDown(int)`; asks SDL, not one window |
| Mouse button | no Minecraft call takes a button number. `GLFW.glfwGetMouseButton(window, button)` | the same, with `Window.handle()` | the same gap. SDL's `SDLMouse.SDL_GetMouseState` gives a mask of buttons |
| Nothing | `mapping.isUnbound()` in every version. Test it first: the key number is then -1, which GLFW reports as an error, and 0 in 26.3 | | |

  - `MouseHandler.isLeftPressed()`, `isMiddlePressed()` and `isRightPressed()` are public in every version. They cover three buttons only, and presses made while a screen is open are not recorded.
  - Mouse button numbers: left 0, right 1, middle 2 up to 26.2; left 1, middle 2, right 3 in 26.3.
  - Up to 26.2 a key may have the type `SCANCODE` (a key GLFW has no name for). `isKeyDown` does not work for such a key.
  - `KeyMapping.isDown()` is not the physical state: it is cleared when a screen opens (PF-173).
- Checked: vanilla `com/mojang/blaze3d/platform/InputConstants.java` 1.20.1 and 1.21.8 `:185`, 1.21.11 `:200`, 26.1 and 26.2 `:195`, 26.3 `:220`; `MC/client/KeyMapping.java`, `MC/client/MouseHandler.java` 1.20.1 and 26.3 (`:386` for the SDL call); Fabric `fabric-key-binding-api-v1` `KeyBindingHelper.java`, 26.3 `KeyMappingHelper.java`
- Versions: every version by search.
- Unsettled: the SDL mouse call was seen in use in Minecraft's code; its returned mask was not tested, and LWJGL's SDL source was not read.
- Asked by: batch-010 N6; Cited by: none yet

### PF-192 Client names: screens and messages
- Fact:

| Use | Versions | Name |
| --- | --- | --- |
| Text above the hotbar | to 1.21.11 | `Player.displayClientMessage(text, true)` |
| | from 26.1 | `Player.sendOverlayMessage(text)` |
| Text in the chat, own client only | to 1.21.11 | `Player.displayClientMessage(text, false)` |
| | from 26.1 | `LocalPlayer.sendSystemMessage(text)`. It also exists in 1.20.1 and 1.21.1, but not in 1.21.4 to 1.21.11 |
| Texts, disconnect | all | `Component.translatable`, `Connection.disconnect(Component)`, `ClientPacketListener.getConnection()` |

  - The mod's client code opens no screen of its own, so screen classes are not in the list.
- Checked: by script, all versions
- Versions: all compared
- Asked by: batch-010 N7; Cited by: none yet

### PF-193 Client names: resource reload
- Fact:
  - Valid in every version: `SimplePreparableReloadListener` (`prepare`, `apply`), `ResourceManagerReloadListener.onResourceManagerReload`, `ResourceProvider.getResource`, `Resource.open`, `FileToIdConverter` (`json`, `idToFile`, `fileToId`, `listMatchingResources`), `PackRepository.getSelectedIds` and `getSelectedPacks`, `Pack.getPackSource`, `PackSource.SERVER` and `WORLD`.
  - Changed shape:

| Member | Change |
| --- | --- |
| `SimpleJsonResourceReloadListener` | constructor `(Gson, String)` to 1.21.1; from 1.21.4 `(Codec<T>, FileToIdConverter)`, and the class takes a type parameter. The prepared map holds `JsonElement`, then `T` |
| `PreparableReloadListener.reload` | 1.21.4: the two `ProfilerFiller` parameters dropped. 1.21.11: `(SharedState, Executor, PreparationBarrier, Executor)` |

  - Registration is done by the loader (PF-198).
- Checked: by script, all versions; `MC/server/packs/resources/PreparableReloadListener.java` by hand
- Versions: all compared
- Asked by: batch-010 N7; Cited by: none yet

### PF-194 Client names: models and item drawing
- Fact: the part that changes most. What these families do is in `rendering.md`. Names by version:

| Use | Versions | Name |
| --- | --- | --- |
| Get and draw an item model | 1.20.1, 1.21.1 | `ItemRenderer.getModel`, `render(..., BakedModel)` |
| | to 1.21.8 | `ItemRenderer.renderStatic(...)` |
| | from 1.21.4 | `Minecraft.getItemModelResolver().updateForTopItem(state, ...)` into an `ItemStackRenderState`. 1.21.8 drops the `boolean` parameter; from 1.21.11 the last object is an `ItemOwner`, not a `LivingEntity` |
| | from 1.21.11 | `ItemStackRenderState.submit(PoseStack, SubmitNodeCollector, int, int, int)` |
| Size of the model | from 1.21.8 | `ItemStackRenderState.visitExtents` |
| Quads | to 1.21.4 | `BakedModel.getQuads`; `BakedQuad.getVertices()`, `getSprite()`, `getDirection()`, `getTintIndex()` |
| | 1.21.8, 1.21.11 | record `BakedQuad`: `sprite()`, `direction()`, `tintIndex()`; 1.21.11 replaces the `int[]` by `position(i)` and `packedUV(i)` |
| | from 26.1 | `BakedQuad` moved to `resources.model.geometry`; sprite, tint index and render type are in `materialInfo()` |
| Catch the quads of an item | 1.21.11 | `OrderedSubmitNodeCollector.submitItem(..., List<BakedQuad>, RenderType, FoilType)` |
| | 26.1 to 26.2 | without the `RenderType` |
| | 26.3 | with `ItemQuads` in place of the list |
| Render types | to 1.21.8 | `renderer.RenderType.solid()`, `cutout()` |
| | from 1.21.11 | `renderer.rendertype.RenderTypes.solidMovingBlock()` and the like |
| Vertices | 1.20.1 | `VertexConsumer.vertex`, `color`, `uv`, `overlayCoords`, `uv2`, `normal`, `endVertex` |
| | from 1.21.1 | `addVertex`, `setColor`, `setUv`, `setOverlay`, `setLight`, `setNormal`. A class that implements the interface also needs `setLineWidth` from 1.21.11 |
| Whole quad | to 1.21.11 | `VertexConsumer.putBulkData`, with other parameters in 1.21.1 and in 1.21.11 |
| Rotate | to 26.2 | `PoseStack.mulPose(Quaternionf)` (PF-127) |
| | 26.3 | `rotate(Quaternionfc)`, `rotate(Axis, float)`, `rotateDegrees(Axis, float)` |

  - Valid in every version: `PoseStack` `pushPose`, `popPose`, `last`, `translate`, `scale`; `PoseStack.Pose.pose` and `normal`; `Axis.XP`, `YP`, `rotationDegrees`; `ItemDisplayContext`; `OverlayTexture.NO_OVERLAY`; `DefaultVertexFormat.BLOCK`.
  - `VertexFormat` and `VertexFormatElement` move to `com.mojang.renderpearl.api.vertex` in 26.3; `getOffset`, `POSITION` and `UV0` exist only from 1.21.1 to 26.1.2.
  - The collector classes (`SubmitNodeCollection`, `SubmitNodeStorage`) exist from 1.21.11. Their constructors change in 26.2 and again in 26.3.
- Checked: by script, all versions; `BakedQuad.java` and `PoseStack.java` in 26.3 by hand
- Versions: all compared
- Asked by: batch-010 N7; Cited by: none yet

### PF-195 Client names: block-entity renderers
- Fact:

| Use | Versions | Name |
| --- | --- | --- |
| Draw | to 1.21.4 | `BlockEntityRenderer<T>.render(T, float, PoseStack, MultiBufferSource, int, int)` |
| | 1.21.8 | the same with a `Vec3` (camera position) at the end |
| | from 1.21.11 | `BlockEntityRenderer<T, S>` with `createRenderState()`, `extractRenderState(...)`, `submit(S, PoseStack, SubmitNodeCollector, CameraRenderState)` |
| Render state | from 1.21.11 | `BlockEntityRenderState`, with the field `lightCoords` |
| Camera | 1.21.11 | `renderer.state.CameraRenderState` |
| | from 26.1 | `renderer.state.level.CameraRenderState` |
| Draw a block model | to 1.21.11 | `BlockRenderDispatcher.renderSingleBlock`; 1.21.11 also `submitBlock` on the collector |
| | from 26.1 | `BlockModelResolver.update` into a `BlockModelRenderState`, then `submit` |
| Buffers | to 26.1.2 | `MultiBufferSource.getBuffer` |
| | from 1.21.11 | `SubmitNodeCollector.submitCustomGeometry` gives a `VertexConsumer` |
| Full light | to 1.21.11 | `LightTexture.FULL_BRIGHT` |
| | from 26.1 | `LightCoordsUtil.FULL_BRIGHT` |

  - Valid as source in every version: `BlockEntityRenderers.register(type, MyRenderer::new)`, and a renderer constructor taking `BlockEntityRendererProvider.Context`. What the context offers changes: `getBlockRenderDispatcher()` to 1.21.8, `blockModelResolver()` from 26.1.
- Checked: by script, all versions
- Versions: all compared
- Asked by: batch-010 N7; Cited by: none yet

### PF-196 Client names: textures
- Fact:
  - Valid in every version: `NativeImage.read`, `getWidth`, `getHeight`, `close`; `TextureAtlas.LOCATION_BLOCKS` and `getSprite`; `TextureAtlasSprite.getU0` to `getV1` and `contents()`; `SpriteContents.name()`; `MissingTextureAtlasSprite.getLocation()`; `SpriteSource.TEXTURE_ID_CONVERTER`.
  - Changed:

| Old | New | From |
| --- | --- | --- |
| `NativeImage.getPixelRGBA(x, y)`, an ABGR number | `getPixel(x, y)`, an ARGB number | 1.21.4 |
| `FastColor.ARGB32.red` and the like | `ARGB.red` and the like | 1.21.4 |
| `Minecraft.getTextureAtlas(id)` (a `Function`) | `getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS)` | 1.21.11 |
| `resources.model.AtlasManager` | `resources.model.sprite.AtlasManager` | 26.1 |

  - `InventoryMenu.BLOCK_ATLAS` is gone from 1.21.4. `FastColor.ABGR32` is needed only for the old pixel number.
  - The image inside a sprite (`SpriteContents.originalImage`) is private in every version. Forge 1.20.1 adds `getOriginalImage()`.
- Checked: by script, all versions; `com/mojang/blaze3d/platform/NativeImage.java` and `SpriteContents.java` by hand
- Versions: all compared
- Asked by: batch-010 N7; Cited by: none yet

### PF-197 Client names: client commands
- Fact: valid in every version: `SharedSuggestionProvider.suggest`, and `CommandSourceStack.sendSuccess` and `sendFailure` (used by Forge's and NeoForge's client commands). `ResourceLocationArgument.id()` becomes `IdentifierArgument.id()` in 1.21.11. Vanilla has no client commands; registration is the loader's (PF-198).
- Checked: by script, all versions
- Versions: all compared
- Asked by: batch-010 N7; Cited by: none yet

### PF-198 Which loader client names change?
- Fact, Fabric (54 members: 26 the same everywhere, 1 compiles everywhere, 12 the same from 1.21.1):

| Old | New | From |
| --- | --- | --- |
| `ClientPlayNetworking.registerGlobalReceiver(PacketType, ...)`, `send(FabricPacket)` | with `CustomPacketPayload.Type` and `CustomPacketPayload`; handler gets a `Context` | 1.21.1 |
| none | `ClientConfigurationNetworking`, `ClientConfigurationConnectionEvents`, `PacketSender.disconnect` | 1.21.1 |
| `ColorProviderRegistry.ITEM` | none | 1.21.4 |
| `ResourceManagerHelper.registerReloadListener` (still there, deprecated) | `ResourceLoader.get(type).registerReloader(id, listener)` | 1.21.11 |
| `ResourceLoader.registerReloader` | `registerReloadListener` | 26.1 |
| `ClientCommandManager` | `ClientCommands` | 26.1 |
| `KeyBindingHelper.registerKeyBinding` | `KeyMappingHelper.registerKeyMapping` | 26.1 |

  - Last parameter of the client's login query handler: `Consumer<GenericFutureListener<...>>` in 1.20.1, `Consumer<PacketSendListener>` in 1.21.1, `Consumer<ChannelFutureListener>` from 1.21.8.
  - The same everywhere: `ClientModInitializer`, `ClientPlayConnectionEvents`, `ClientLoginConnectionEvents`, `ClientLifecycleEvents.CLIENT_STOPPING`, `ClientCommandRegistrationCallback`, `FabricClientCommandSource`, `UseBlockCallback`, event phases.
- Fact, Forge (43 members: 17 the same in all five versions):

| Old | New | From |
| --- | --- | --- |
| `network.simple.SimpleChannel`, `sendToServer(msg)` | `network.SimpleChannel`, `send(msg, PacketDistributor.SERVER.noArg())` | 1.21.1 |
| `eventbus.api.Event.Result` | `common.util.Result` | 1.21.8 |
| `IEventBus.addListener`, `eventbus.api.SubscribeEvent`, `EventPriority` | `getBus(BusGroup).addListener`, `eventbus.api.listener.SubscribeEvent`, `Priority` (a `byte`) | 1.21.8 |
| `RightClickBlock.setCanceled(boolean)` | none: a listener cancels by its return value | 1.21.8 |
| `registerBlockEntityRenderer` with one type parameter | with a second one for the render state; the call is the same | 1.21.11 |

- Fact, NeoForge (30 members: 22 the same in all nine versions):

| Old | New | From |
| --- | --- | --- |
| `RegisterClientReloadListenersEvent.registerReloadListener(listener)` | `AddClientReloadListenersEvent.addListener(id, listener)` | 1.21.4 |
| `PacketDistributor.sendToServer` | `ClientPacketDistributor.sendToServer` | 1.21.8 |
| `neoforge.common.util.TriState` | vanilla `net.minecraft.util.TriState` | 1.21.8 |
| none | `RegisterKeyMappingsEvent.registerCategory` | 1.21.11 |
| `registerBlockEntityRenderer` | as Forge | 1.21.11 |

- Checked: by script, every version each loader exists for; Forge's imports in 1.21.4 and 1.21.8 by search
- Versions: all compared. Forge's event library itself was read by the script only in 1.20.1, 1.21.1 and 1.21.11.
- Asked by: batch-010 N7; Cited by: none yet

### PF-286 Which client call shows text above the hotbar on the client itself?
- Fact:
  - To 1.21.11: `LocalPlayer.displayClientMessage(Component, true)`. It calls `ChatListener.handleSystemMessage(text, true)`, which calls `Gui.setOverlayMessage(text, false)` and the narrator. It is skipped when "hide matched names" is on and the text looks like it names a blocked player.
  - From 26.1: `LocalPlayer.sendOverlayMessage(Component)`. It calls `ChatListener.handleOverlay(text)`, which calls `Gui.setOverlayMessage(text, false)` (26.1, 26.1.2) or `Gui.hud.setOverlayMessage(text, false)` (26.2, 26.3: the overlay moved to the new `Hud` class) and the narrator, with no blocked-name test.
  - `Gui.setOverlayMessage(Component, boolean animate)` itself is public in 1.20.1 to 26.1.2; from 26.2 the method is on `Hud`, reached as `minecraft.gui.hud`. The two `LocalPlayer` calls are the only names that stay the same within each range. PF-192 lists the same calls.
- Checked: `MC/client/player/LocalPlayer.java` 1.20.1:454-456, 1.21.11:446-448, 26.1:444-446, 26.3:461-463; `MC/client/multiplayer/chat/ChatListener.java` 1.20.1:168-179, 26.1:213-232, 26.3:215-237; `MC/client/gui/Gui.java` 1.20.1:1291, 26.1.2:1188; 26.3 `MC/client/gui/Hud.java:1206-1210`
- Versions: all compared (1.21.1, 1.21.4, 1.21.8 as 1.20.1; 26.1.1 and 26.1.2 as 26.1; 26.2 as 26.3).
- Asked by: batch-023 question 2; Cited by: none yet
