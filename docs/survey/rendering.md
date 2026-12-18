# Rendering

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/` = `minecraft/net/minecraft/`; `F/` = `forge/net/minecraftforge/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `N/` = `neoforge/net/neoforged/neoforge/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`; `FA/` = `fabric-api/`; `CR/` = `MC/client/renderer/`; `IR` = `CR/entity/ItemRenderer.java`; `RS` = `CR/item/ItemStackRenderState.java`; `MR` = `CR/item/ItemModelResolver.java`; `LR` = `CR/LevelRenderer.java`. "All versions" means every release version in `sources.md`, at the loader builds there; lower declared minimum builds are not checked. Sources under "Checked" were read; those under "Versions" were compared by script and reread only where they differ.

### PF-93 Which versions share the same calls from an `ItemStack` to drawn geometry?
- Fact: Vanilla's calls have these shapes.

| Family | Versions | Resolve | Draw |
| --- | --- | --- | --- |
| A | 1.20.1, 1.21.1 | `ItemRenderer.getModel` gives a `BakedModel` | `ItemRenderer.render(..., MultiBufferSource, ..., BakedModel)` |
| B1 | 1.21.4 | `ItemModelResolver.updateForTopItem` fills an `ItemStackRenderState`; takes `leftHand` and a `LivingEntity` | `ItemStackRenderState.render(PoseStack, MultiBufferSource, light, overlay)` |
| B2 | 1.21.8 | as B1 without `leftHand` | as B1 |
| C | 1.21.11 | as B2 with an `ItemOwner` in place of the `LivingEntity` | `ItemStackRenderState.submit(PoseStack, SubmitNodeCollector, light, overlay, outlineColor)` |
| D | 26.1, 26.1.1, 26.1.2, 26.2, 26.3 | as C | as C |

  - C and D have the same two entry points and parameter types. They differ below them: the model and layer classes, where the render type is kept, and `submitItem` (PF-97).
  - The block-entity renderer interface changes at different points: one shape in 1.20.1 to 1.21.4, one more parameter in 1.21.8, extract and submit from 1.21.11 (PF-101). So 1.21.4 has the old renderer interface with the new item calls.
- Checked: as PF-94 to PF-97
- Versions: all compared. 26.1.1 and 26.1.2 have the same `RS`, `MR`, `LR` and collector files as 26.1.
- Asked by: batch-001 B17; Cited by: none yet

### PF-94 1.20.1 and 1.21.1: what do resolving and drawing an item do?
- Fact:
  - Resolve: `getModel` looks the item up in a per-item cache, then runs the model's overrides, which evaluate the item's property functions for the stack, level, entity and seed. The result is a shared `BakedModel`.
  - Draw: `render` applies the model's transform for the display context, moves by -0.5 on each axis, then picks the render type and foil. It asks the model for its quads seven times (six sides and none) and looks up the tint of each tinted quad, at every call.
  - `renderStatic` does both at every call. Items with a custom renderer draw through `BlockEntityWithoutLevelRenderer` instead of quads. Trident and spyglass swap to their flat model for GUI, ground and fixed contexts inside `render`.
- Checked: 1.20.1 vanilla `IR:88-99, 101-164, 205-266`, `CR/ItemModelShaper.java:25-53`, `CR/block/model/ItemOverrides.java:69-98`
- Versions: 1.21.1 has the same signatures (`IR:102-158, 210-254`); foil-buffer details differ.
- Asked by: batch-001 B17; Cited by: none yet

### PF-95 1.21.4 and 1.21.8: what do resolving and drawing an item do?
- Fact:
  - Resolve: `updateForTopItem` clears the given state, reads the stack's `item_model` component, finds that `ItemModel` and runs its `update`. The model adds layers to the state. Foil, tint colours and special-renderer arguments are computed here and kept in the layer.
  - What the layer keeps: in 1.21.4 the `BakedModel`, whose quads are still fetched at each draw; in 1.21.8 the quads, the transform, the render type and the extents.
  - Draw: `render` goes through the layers, applies each transform and writes the quads. It does not need the stack, and changes nothing in the state.
  - `ItemRenderer.renderStatic` still exists and resolves into a scratch state at every call.
- Checked: 1.21.4 vanilla `MR:39-76`, `RS:83-182`, `CR/item/BlockModelWrapper.java:34-57`, `IR:139-166`; 1.21.8 vanilla `MR:27-55`, `RS:32-255`, `CR/item/BlockModelWrapper.java:40-102`, `IR:127-153`
- Versions: these two only.
- Asked by: batch-001 B17; Cited by: none yet

### PF-96 1.21.11: what do resolving and submitting an item do?
- Fact:
  - Resolve is as 1.21.8, except for `ItemOwner`, an interface with level, position and visual rotation that `Entity` implements. `ItemOwner.offsetFromOwner` wraps one with an offset. `renderStatic` is gone.
  - `submit` does not draw. Each layer applies its transform and calls `SubmitNodeCollector.submitItem` with the display context, light, overlay, outline colour, tints, quads, render type and foil. The collector copies the pose and keeps references to the tint array and quad list. The geometry is written later in the frame, when the collected features are drawn.
  - So clearing or re-resolving the same state between its submit and the feature draw changes what the waiting submission refers to.
- Checked: 1.21.11 vanilla `RS:110-249`, `MR:28-67`, `MC/world/entity/ItemOwner.java:7-43`, `CR/SubmitNodeCollection.java:181-197`, `CR/feature/ItemFeatureRenderer.java:20-50`, `LR:655-658`
- Versions: this version only.
- Asked by: batch-001 B17; Cited by: none yet

### PF-97 26.1 to 26.3: what differs from 1.21.11 below the same calls?
- Fact:
  - `ItemRenderer` is gone; `ItemFeatureRenderer` writes the quads.
  - `BlockModelWrapper` is now `CuboidItemModelWrapper`. The render type is no longer in the layer or in `submitItem`; it comes from each quad's material.
  - The layer has an extra local transform matrix. Tints are an `IntList`, copied to an array at each submit.
  - 26.1 to 26.2 keep a mutable list of quads in the layer (`prepareQuadList`). 26.3 keeps a shared, immutable `ItemQuads`, already split into solid and translucent (`setQuads`), and `submitItem` takes it.
- Checked: 26.1 vanilla `RS:114-257`, `CR/item/CuboidItemModelWrapper.java:37-103`, `CR/feature/ItemFeatureRenderer.java:25-139`; 26.2 vanilla `CR/feature/ItemFeatureRenderer.java:25-153`; 26.3 vanilla `MC/client/resources/model/geometry/ItemQuads.java:9-42`, `CR/SubmitNodeCollection.java:392-427`
- Versions: in 26.1.1, 26.1.2 and 26.2, `RS`, `MR` and `CuboidItemModelWrapper` are identical to 26.1. In 26.3 `MR` is too, and the other two differ only as stated.
- Asked by: batch-001 B17; Cited by: none yet

### PF-98 Which parts of a resolved item can be kept, and what makes them stale?
- Fact:
  - A resource reload replaces all item models (`ModelManager` applies the new ones on the client thread) and builds new block-entity renderer objects. A kept `BakedModel` or render state still points at the old quads and sprites.
  - The resolved result depends on the stack's item and components, the display context, the level, the entity or owner, and the seed. The draw depends on light, overlay and pose, which are passed per draw.
  - `renderStatic` and the resolver keep no cache per stack. The GUI uses `TrackingItemStackRenderState`, which records the parts that make up the model's identity (from 1.21.8).
  - `ItemStackRenderState.isAnimated()` (from 1.21.8) is true for foil and for models with animated sprites. It is not set for a model chosen by time or angle (PF-99).
- Checked: 1.20.1 vanilla `MC/client/resources/model/ModelManager.java:123, 229`, `IR:268-270`, `CR/blockentity/BlockEntityRenderDispatcher.java:125-131`; 1.21.11 vanilla `MC/client/resources/model/ModelManager.java:156, 290-295`; 26.1 vanilla `CR/item/CuboidItemModelWrapper.java:77-102`; 26.3 vanilla `CR/item/TrackingItemStackRenderState.java:9-20`
- Versions: model replacement: 1.21.4 (292), 1.21.8 (284), 26.1 (298), 26.3 (242). `setAnimated` is called by the same two model classes in 1.21.8, 1.21.11, 26.1 and 26.3 (one renamed, PF-97).
- Asked by: batch-001 B17; Cited by: none yet

### PF-99 How do compasses, clocks and other changing items get their look?
- Fact:
  - The needle or dial position is chosen when the model is resolved, not when it is drawn. A kept result stays as it was.
  - 1.20.1 and 1.21.1: item property functions such as `angle` and `time`, run by the model overrides. From 1.21.4: range, select and condition models with properties such as `CompassAngle`, `Time`, `Cooldown`, `UseDuration` and `LocalTime`.
  - From 1.21.4 a compass or clock needs a holder: with no entity (or owner) and none on the stack, the position is 0. The compass also uses the holder's position and rotation.
  - The wobble state sits in the shared property object, not in the stack, and moves at most once per game tick.
  - `RangeSelectItemModel` does not mark the state animated, so `isAnimated()` does not tell a caller that the look depends on time.
- Checked: 1.21.8 vanilla `CR/item/RangeSelectItemModel.java:25-80`, `CR/item/properties/numeric/Time.java:20-60`, `CR/item/properties/numeric/CompassAngleState.java:30-120`, `CR/item/properties/numeric/NeedleDirectionHelper.java:15-90`; 1.20.1 vanilla `CR/item/ItemProperties.java:85, 121-176` (registrations only)
- Versions: 1.21.11 to 26.3 as 1.21.8, with `ItemOwner`. 1.21.4: the same classes, not compared line by line.
- Asked by: batch-001 B17; Cited by: PRD AP-4c

### PF-100 What do the loaders change between an item and its geometry?
- Fact:
  - Forge and NeoForge, 1.20.1 to 1.21.4: the transform goes through a model hook. A model may return several render passes; NeoForge also asks each pass for its render types. Up to 1.21.1 custom renderers come from the item's client extensions.
  - NeoForge 1.21.8: the model wrapper takes an optional render type.
  - Fabric: up to 1.21.4 a model may emit quads through `FabricBakedModel.emitItemQuads`. From 1.21.8 a render-state layer has a Fabric `emitter()` for extra quads, kept apart from the vanilla quad list.
- Checked: 1.20.1 Forge `FP/client/renderer/entity/ItemRenderer.java:125-165`; 1.21.1 Forge same file `:124-157`, NeoForge `NP/client/renderer/entity/ItemRenderer.java:125-158`; 1.20.1 Fabric `FA/fabric-renderer-api-v1/net/fabricmc/fabric/api/renderer/v1/model/FabricBakedModel.java:125`; 1.21.8 Fabric `FA/fabric-renderer-api-v1/net/fabricmc/fabric/api/renderer/v1/render/FabricLayerRenderState.java:29-43`
- Versions: Fabric `emitItemQuads` 1.21.1 (125), 1.21.4 (132); layer emitter 1.21.11 (44), 26.1 (47), 26.3 (44). Forge and NeoForge in 1.21.11 and later keep vanilla's `submit` signature; the rest of their item path there is not yet compared.
- Asked by: batch-001 B17; Cited by: none yet

### PF-101 What is the block-entity renderer interface in each version?
- Fact:
  - 1.20.1, 1.21.1, 1.21.4: `render(blockEntity, partialTick, poseStack, MultiBufferSource, light, overlay)`.
  - 1.21.8: the same with the camera position added; `shouldRenderOffScreen()` loses its block-entity parameter.
  - 1.21.11 to 26.3, three steps: `createRenderState()`, called for every block entity drawn, each frame; `extractRenderState(blockEntity, state, partialTick, cameraPosition, breakProgress)`, which may read the block entity; `submit(state, poseStack, SubmitNodeCollector, cameraRenderState)`, which gets only the state. All visible block entities are extracted before any is submitted.
  - The `submit` camera parameter is `CameraRenderState`, in package `net.minecraft.client.renderer.state` in 1.21.11 and `net.minecraft.client.renderer.state.level` from 26.1 (see below). Every other type in the signatures keeps its full name from 1.21.11 to 26.3: `BlockEntityRenderState` (`...renderer.blockentity.state`), `SubmitNodeCollector` (`...renderer`), `ModelFeatureRenderer.CrumblingOverlay` (record `(int progress, PoseStack.Pose cameraPose)`, nested in `...renderer.feature.ModelFeatureRenderer`), `PoseStack`, `Vec3`.
  - The steps run on the render thread, which is the client game thread.
  - The pose passed to `render` or `submit` is already moved to the block's corner, relative to the camera.
- Checked: vanilla `CR/blockentity/BlockEntityRenderer.java`, whole interface in every release version (26.1.1 and 26.1.2 too, from batch-003); import lines 3-12, `createRenderState` 16, `extractRenderState` 18-22, `submit` 24 in 1.21.11 and 26.1 to 26.3; `CR/state/CameraRenderState.java:1-20` (1.21.11); `CR/state/level/CameraRenderState.java` 26.1:1-31, 26.2:1-33, 26.3:1-35; `CR/feature/ModelFeatureRenderer.java:126` (1.21.11), 129 (26.1 to 26.1.2), 43 (26.2, 26.3); 1.20.1 `LR:1249-1288`; 1.21.11 `LR:846-905`, `CR/blockentity/BlockEntityRenderDispatcher.java:77-113`
- Versions: the interface file is identical in 26.1 to 26.3; against 1.21.11 only the `CameraRenderState` import (line 9) differs, and parameter names. `CameraRenderState` members: 1.21.11 has `blockPos`, `pos`, `initialized`, `entityPos`, `orientation`. 26.1, 26.1.1 and 26.1.2 (identical) drop `entityPos` and add `xRot`, `yRot`, `isPanoramicMode`, `cullFrustum`, `fogType`, `fogData`, `hudFov`, `depthFar`, `projectionMatrix`, `viewRotationMatrix`, `entityRenderState` (a `CameraEntityRenderState`). 26.2 adds `isFrustumCaptured`, `smartCull`. 26.3 keeps those and adds `isFirstPerson`, `cameraEntityPartialTicks`. All are public fields; the class implements `FabricRenderState` in every version. Extraction is in `LR` up to 26.1.2 and in `CR/extract/LevelExtractor.java` from 26.2 (26.3 read: 299-344).
- Corrected 2026-12-15 (batch-003 E1): the entry said the interface is the same from 1.21.11 to 26.3; the `CameraRenderState` package changes at 26.1. Recheck: ADR-1 and the proof build, and any document naming that import.
- Asked by: batch-001 B18, batch-003 E1; Cited by: none yet

### PF-102 When is a block-entity renderer skipped?
- Fact: It is called only if all of these hold.
  - The block entity was found when its section was last meshed, and that section is in view. If `shouldRenderOffScreen` is true, it is in a global list instead and section visibility does not matter.
  - `shouldRender` is true: by default the block's centre is within `getViewDistance()`, 64, of the camera.
  - The block entity has a level and its type accepts its block state.
  - From 1.21.11, unless global: its section has faded in to at least 0.3.
  - Forge and NeoForge also: its render box meets the view frustum (PF-103). Vanilla and Fabric test the frustum per section, not per block entity.
- Checked: 1.20.1 vanilla `LR:1249-1288`, `CR/blockentity/BlockEntityRenderDispatcher.java:69-78`; 1.21.11 vanilla `LR:846-890`, `CR/blockentity/BlockEntityRenderDispatcher.java:77-97`, `CR/chunk/SectionCompiler.java:122-124`; 26.3 vanilla `CR/extract/LevelExtractor.java:299-344`, `CR/blockentity/BlockEntityRenderDispatcher.java:72-96`
- Versions: 1.21.1 and 1.21.4 as 1.20.1. From 1.21.8 the global list belongs to the client level (`MC/client/multiplayer/ClientLevel.java:148-166`) and is not filled by meshing. From 26.2 the section records every block entity, and the off-screen choice is made at extraction.
- Asked by: batch-001 B18; Cited by: none yet

### PF-103 Forge and NeoForge: what box is tested against the view?
- Fact:
  - Forge, all versions: `blockEntity.getRenderBoundingBox()`, a method of the block entity. The default is the bounds of the block's collision shape; if that shape is empty, an infinite box.
  - NeoForge, all versions: `renderer.getRenderBoundingBox(blockEntity)`, a method of the renderer. The default is the block's unit cube.
  - When the box is out of view, the renderer is not called, even if it would draw outside the box. The test also applies to global (off-screen) renderers.
- Checked: 1.20.1 Forge `F/common/extensions/IForgeBlockEntity.java:105-145`, `FP/client/renderer/LevelRenderer.java:1293, 1326`; 1.21.11 Forge `F/common/extensions/IForgeBlockEntity.java:79-106`; 1.21.1 NeoForge `N/client/extensions/IBlockEntityRendererExtension.java:12-23`, `N/client/ClientHooks.java:947-949`, `NP/client/renderer/LevelRenderer.java:1034, 1067`
- Versions: Forge 1.21.1 (1031, 1064), 1.21.4 (838, 869), 1.21.8 (790, 825), 1.21.11 (865, 894). NeoForge 1.21.4 (902, 931), 1.21.8 (885, 918); from 1.21.11 the test is in `NP/client/renderer/blockentity/BlockEntityRenderDispatcher.java` (1.21.11 97, 26.1 92, 26.2 and 26.3 91).
- Asked by: batch-001 B18; Cited by: none yet

### PF-104 What causes a section to be meshed again?
- Fact:
  - `level.sendBlockUpdated` on the client marks every section within one block of the position. It does not compare the two states passed.
  - A block state change on the client also calls `setBlocksDirty`, which marks the same sections only if the two states have different models.
  - A light change in the section marks it. So does light data arriving with a chunk, for the sections around it.
  - A received block-entity data packet does not: the handler loads the data (PF-30) and marks nothing dirty.
  - Update flag 8 marks the section as player-changed; with the matching "chunk builder" option that section is meshed on the render thread at once.
  - A dirty section is meshed only while it is in view.
- Checked: 1.20.1 vanilla `MC/client/multiplayer/ClientLevel.java:573-584`, `LR:2197-2237, 2569-2618`, `MC/client/multiplayer/ClientPacketListener.java:1265-1278`, `MC/client/multiplayer/ClientChunkCache.java:179-181`; 26.3 vanilla `CR/extract/LevelExtractor.java:165-180, 521-572`, `LR:938-967`
- Versions: the same methods in all versions, in `LR` up to 26.1.2 and in `LevelExtractor` from 26.2. Block-entity packet handlers in 1.21.1 to 26.2 call no `sendBlockUpdated` either (searched).
- Asked by: batch-001 B18; Cited by: none yet

### PF-105 What does chunk meshing see, and on which thread does it run?
- Fact:
  - Meshing runs on a background worker. Near or player-changed sections run on the render thread instead when the chunk builder option asks for it. So block models may be asked for quads on either.
  - Before that, on the render thread, vanilla copies the block states around the section. The map of block entities is copied too, but the block entities in it are the live objects. Light and biome tint are read from the live level.
- Checked: 1.20.1 vanilla `CR/chunk/RenderRegionCache.java:19-88`, `CR/chunk/RenderChunk.java:24-50`, `CR/chunk/RenderChunkRegion.java:46-67`, `CR/chunk/ChunkRenderDispatcher.java:110-125, 443-480`; 1.21.11 vanilla `CR/chunk/RenderRegionCache.java:13-45`, `CR/chunk/SectionCopy.java:23-48`; 26.3 vanilla `CR/chunk/RenderRegionCache.java:13-46`, `CR/chunk/SectionRenderDispatcher.java:100, 157-160, 305-310`
- Versions: 1.21.1 and 1.21.4 copy the nine chunks around the section; from 1.21.8 it is the 27 sections around it. 26.1 to 26.3 as 1.21.11; from 26.2 the copy is made during extraction.
- Asked by: batch-001 B18, B20; Cited by: none yet

### PF-106 Forge and NeoForge: how does block-entity data reach a block's mesh?
- Fact:
  - `BlockEntity.getModelData()` returns a `ModelData` object, which the loader stores. The block's model gets it when its section is meshed (the model's own `getModelData`, then its quads).
  - The stored object is refreshed only after `requestModelDataUpdate()`, which `onLoad` also calls. That call does not mark the section dirty (PF-104).
  - Where the block entity's `getModelData()` runs:
    - Forge 1.20.1: on the render thread, when the mesh task is created.
    - Forge 1.21.1 to 1.21.11: inside the mesh task, so normally on a worker thread, reading the live block entity.
    - NeoForge, all versions: only on the client thread, when the region is copied. `requestModelDataUpdate` from another thread throws.
  - The model itself runs on the meshing thread (PF-105).
- Checked: 1.20.1 Forge `F/client/model/data/ModelDataManager.java:35-101`, `FP/client/renderer/chunk/ChunkRenderDispatcher.java:505-531`, `F/common/extensions/IForgeBlockEntity.java:88-91, 153-177`; 1.21.1 Forge `F/client/model/data/ModelDataManager.java:36-78`, `FP/client/renderer/chunk/SectionCompiler.java:46-90`, vanilla `CR/chunk/SectionRenderDispatcher.java:524-545`; 1.21.1 NeoForge `N/client/model/data/ModelDataManager.java:34-173`, `NP/client/renderer/chunk/RenderRegionCache.java:45-48`
- Versions: Forge 1.21.4 (`SectionCompiler` 50), 1.21.8 (51) and 1.21.11 (50) as 1.21.1. NeoForge `ModelDataManager` behaves the same in 1.21.4 to 26.3; from 1.21.8 it is in `N/model/data/`.
- Unsettled: the worker thread on Forge 1.21.1 and later is read from the call path, not seen running. Logging the thread name in `getModelData()` settles it.
- Asked by: batch-001 B18, B20; Cited by: principles AR-11

### PF-107 Fabric: how does block-entity data reach a block's mesh?
- Fact:
  - A block entity implements `RenderDataBlockEntity.getRenderData()`. Fabric calls it on the render thread for the block entities in the region, each time a region is copied for meshing, and stores the results. There is no request step, and it marks no section dirty (PF-104).
  - The model reads the result on the meshing thread with `getBlockEntityRenderData(pos)` on the block view. The documentation says the returned object must be safe to use from several threads.
  - The model emits quads: 1.20.1 and 1.21.1 `FabricBakedModel.emitBlockQuads`, with a render context; 1.21.4 the same name with a `QuadEmitter` first; from 1.21.8 `FabricBlockStateModel.emitQuads`.
- Checked: 1.20.1 `FA/fabric-block-view-api-v2/net/fabricmc/fabric/mixin/blockview/client/ChunkRendererRegionBuilderMixin.java:45-116`, `FA/fabric-block-view-api-v2/net/fabricmc/fabric/mixin/blockview/client/ChunkRendererRegionMixin.java:34-54`, `FA/fabric-block-view-api-v2/net/fabricmc/fabric/api/blockview/v2/RenderDataBlockEntity.java:28-48`, `FA/fabric-renderer-api-v1/net/fabricmc/fabric/api/renderer/v1/model/FabricBakedModel.java:87-112`
- Versions: 1.21.1 hooks the copy of each chunk, with the same effect. 1.21.4 to 26.3 have the same classes, but their hook code is not yet compared. The module is `fabric-block-getter-api-v2` from 26.1. Emit lines: 1.21.4 104; `FabricBlockStateModel` 1.21.8 and 1.21.11 83, 26.1 and 26.3 90.
- Asked by: batch-001 B18, B20; Cited by: none yet

### PF-127 Which public `PoseStack` methods exist in each version, and what can `PoseStack.Pose` rotate?
- Fact: `com.mojang.blaze3d.vertex.PoseStack` in all ten versions; all methods public. Methods present in every version and unchanged in parameters: `translate(double,double,double)`, `translate(float,float,float)`, `scale(float,float,float)`, `rotateAround(<quaternion>, float, float, float)`, `pushPose()`, `popPose()`, `last()`, `setIdentity()`. Methods that change:

| Method | 1.20.1 | 1.21.1 | 1.21.4 | 1.21.8, 1.21.11 | 26.1, 26.1.1, 26.1.2, 26.2 | 26.3 |
| --- | --- | --- | --- | --- | --- | --- |
| `translate(Vec3)` | no | no | yes | yes | yes | yes |
| `mulPose(Quaternionf)` | yes | yes | yes | `Quaternionfc` | `Quaternionfc` | removed; now `rotate(Quaternionfc)` |
| `rotateAround` quaternion type | `Quaternionf` | `Quaternionf` | `Quaternionf` | `Quaternionfc` | `Quaternionfc` | `Quaternionfc` |
| `rotate(Axis, float)` and `rotateDegrees(Axis, float)` | no | no | no | no | no | yes |
| `mulPoseMatrix(Matrix4f)` | yes | no (now `mulPose(Matrix4f)`) | no | no | no | no |
| `mulPose(Matrix4f)` / `mulPose(Matrix4fc)` | no | `Matrix4f` | `Matrix4f` | `Matrix4fc` | `Matrix4fc` | `Matrix4fc` |
| `mulPose(Transformation)` | no | no | no | no | yes | yes |
| `clear()` / `isEmpty()` (true when only the base pose is left) | `clear()` | `clear()` | `clear()` | `isEmpty()` | `isEmpty()` | `isEmpty()` |

  - `mulPose` overloads: 1.20.1 has one, the quaternion. 1.21.1 and 1.21.4 have two, quaternion and `Matrix4f`. 1.21.8 and 1.21.11 have two, `Quaternionfc` and `Matrix4fc`. 26.1 to 26.2 have three, adding `Transformation`. 26.3 has two (`Matrix4fc`, `Transformation`); the quaternion form is `rotate`.
  - In 1.20.1 `mulPoseMatrix(Matrix4f)` multiplies only the position matrix; the 1.21.1 `mulPose(Matrix4f)` also updates the normal matrix.
  - `PoseStack.Pose` rotation: 1.20.1, 1.21.1, 1.21.4: none; only `pose()` (a `Matrix4f`) and `normal()` (a `Matrix3f`) are public, so a caller rotates those itself. 1.21.8 and 1.21.11: `rotate(Quaternionfc)` and `rotateAround(Quaternionfc, x, y, z)`, each also rotating the normal matrix. 26.1 to 26.2: the same two. 26.3: those two plus `rotate(Axis, float)` (radians) and `rotateDegrees(Axis, float)`. `Pose` also has public `translate`, `scale`, `setIdentity`, `mulPose(Matrix4fc)` from 1.21.8, `mulPose(Transformation)` from 26.1, `copy()` and `transformNormal` from 1.21.1, `set(Pose)` public from 1.21.11 (package-private in 1.21.8).
  - `PoseStack` itself changes from a deque (to 1.21.4) to a list with an index (1.21.8 on); `last()` returns the current `Pose` in all.
- Checked: 1.20.1 `com/mojang/blaze3d/vertex/PoseStack.java:21-104` (`mulPose` 48, `rotateAround` 54, `clear` 73, `mulPoseMatrix` 83, `Pose` 88-104); 1.21.1 `:22-133` (`mulPose` 44, 79; `Pose` 92-133); 1.21.4 `:23-138` (`translate(Vec3)` 32; `mulPose` 49, 84); 1.21.8 `:26-166` (`mulPose` 42, 80; `isEmpty` 72; `Pose.rotate` 134, `rotateAround` 139, `mulPose` 150); 1.21.11 as 1.21.8 (differs only in `Pose.set`, line 95, public); 26.1 `:27-175` (`mulPose(Transformation)` 85, `Pose.rotate` 139, `rotateAround` 144, `Pose.mulPose(Transformation)` 166); 26.3 `:28-195` (`rotate` 44, 48, 52; `Pose.rotate` 148, 153, 158)
- Versions: all ten read: 26.1, 26.1.1, 26.1.2 and 26.2 are byte-identical files (checksum); 1.21.11 differs from 1.21.8 only in `Pose.set` being public.
- Asked by: batch-003 E2; Cited by: none yet

### PF-212 Which vanilla item pictures depend on the contents of a container or bundle, on book data, or on other data of the stack?
- Fact, short answer:
  - Containers: no vanilla picture shows the contents of a shulker box or of any other container item. The box's color is part of the item.
  - Books: no vanilla picture depends on the text, the author or the pages. A written book always has the glint, through its class in 1.20.1 and through `enchantment_glint_override` later.
  - Bundles: 1.20.1 and 1.21.1 depend on how full the bundle is (property `filled`). From 1.21.4 the normal picture does not depend on the contents. In a GUI only, a bundle with a selected entry shows as open with that item. The selected entry is not part of the item's message form, so a stack received from the server has none.
- Fact, data that does change a vanilla picture:

| Item | 1.20.1 NBT | Component, 1.21.1 and later |
| --- | --- | --- |
| Bundle | `Items` | `bundle_contents` |
| Crossbow | `Charged`, `ChargedProjectiles` | `charged_projectiles` |
| Shield | `BlockEntityTag`: `Base`, `Patterns`; the tag's presence alone changes the base picture | `base_color`, `banner_patterns` |
| Banner | `BlockEntityTag`: `Patterns` | `banner_patterns` |
| Decorated pot | `BlockEntityTag`: `sherds` | `pot_decorations` |
| Player head | `SkullOwner` | `profile` |
| Armor trim | `Trim` | `trim` |
| Dyed leather | `display.color` | `dyed_color` |
| Potions, tipped arrow | `Potion`, `CustomPotionColor`, `CustomPotionEffects` | `potion_contents` |
| Firework star | `Explosion.Colors` | `firework_explosion` |
| Filled map item | `display.MapColor` | `map_color`, to 26.2; the component does not exist in 26.3 |
| Compass | `LodestonePos`, `LodestoneDimension`, `LodestoneTracked` | `lodestone_tracker` |
| Light; from 1.21.4 also bee nest and beehive; later also test block and copper golem statue | `BlockStateTag` | `block_state` |
| Elytra | `Damage` | `damage` |
| Any, by resource pack | `CustomModelData` | `custom_model_data`; from 1.21.4 also `item_model` |
| Glint | `Enchantments`, or the item's class | `enchantments`, `enchantment_glint_override` |

- Fact, resource packs: in 1.20.1 and 1.21.1 a pack can use only the registered item properties. From 1.21.4 an item model can test whether any component is present. From 1.21.8 it can also test or select by a component's value. So from 1.21.4 a pack can make a picture depend on `container` or on book components.
- Checked: 1.20.1 `MC/client/renderer/item/ItemProperties.java:101-250`, `MC/client/renderer/BlockEntityWithoutLevelRenderer.java:90-165`, `MC/client/color/item/ItemColors.java`, `MC/world/item/BundleItem.java:28-38`, `MC/world/item/WrittenBookItem.java:176`; 1.21.1 the same client files; 1.21.4 to 26.3 `MC/client/renderer/item/properties/`, `MC/client/renderer/special/`, `MC/client/data/models/ItemModelGenerators.java` (`generateBundleModels`), `MC/world/item/component/BundleContents.java` (`STREAM_CODEC`)
- Versions: all. The item property, special renderer, generator and bundle files of 26.1.1 and 26.1.2 are the same as in 26.1 (compared). `ComponentMatches` and `ComponentContents` are absent in 1.21.4 and present from 1.21.8.
- Unsettled: the item model files are not gathered. That the 1.20.1 and 1.21.1 bundle models use `filled` follows from the registered property, not from the model file. The vanilla jar's `assets/minecraft/models/item/bundle.json` would show it.
- Asked by: batch-012 Q5; Cited by: none yet

### PF-246 What light value does a block-entity renderer receive: the block's own position or a neighbour's?
- Fact: the block's own position, on every loader and in every version. Up to 1.21.8 `BlockEntityRenderDispatcher.setupAndRender` passes `LevelRenderer.getLightColor(level, blockEntity.getBlockPos())` as `light` to `render`. From 1.21.11 the default `extractRenderState` calls `BlockEntityRenderState.extractBase`, which sets `lightCoords` the same way (26.1 to 26.2 `LevelRenderer.getLightCoords`, 26.3 `LightCoordsUtil.getLightCoords`). With no level the value is full light (`15728880`).
- Fact, what the value is: if the block state has emissive rendering, full light. Otherwise the sky light and block light stored at that position, with the block light raised to the block's own light emission. The light engine lowers light entering a position by at least 1 and by the block's light-blocking value (`getLightBlock`), so a block that blocks all light (value 15) has 0 stored at its own position, apart from its own emission. No neighbour is read.
- Checked: 1.20.1 vanilla `CR/blockentity/BlockEntityRenderDispatcher.java:80-91`, `LR:3244-3261`, `MC/world/level/lighting/LightEngine.java:81-82`, `MC/world/level/lighting/BlockLightEngine.java` (`propagateIncrease`); 1.21.11 vanilla `CR/blockentity/BlockEntityRenderer.java:18-22`, `CR/blockentity/state/BlockEntityRenderState.java:24-31`; 26.3 vanilla same files (`:31`), `MC/util/LightCoordsUtil.java:105-131`
- Versions: the `setupAndRender` line is the same in vanilla, Forge and NeoForge 1.21.1 (86), 1.21.4 (97), 1.21.8 (98, Forge 99, NeoForge 97). The `extractBase` line is the same in Forge and NeoForge 1.21.11 and NeoForge 26.1 and 26.3. Fabric changes neither.
- Asked by: batch-017 L1; Cited by: none yet

### PF-247 From 1.21.11, does `ItemStackRenderState.visitExtents` include special-model geometry, or only baked quads?
- Fact: it visits, for each layer, the points that the layer's item model gave through `setExtents`, moved by the layer's transform. Vanilla sets them in three models: the plain quad model (`BlockModelWrapper`, from 26.1 `CuboidItemModelWrapper`: the corners of its quads), `MissingItemModel`, and `SpecialModelWrapper`, which takes them from the special renderer's `getExtents`. `getExtents` has no default in `SpecialModelRenderer`, so every special renderer gives its own points. Both kinds are computed once per model and kept (`Suppliers.memoize`).
- Fact: a layer whose model does not call `setExtents` adds no points. On Fabric, quads a model adds through the renderer API's `emitter()` are added to the extents automatically; the vanilla quads still need `setExtents`.
- Fact: `visitExtents` exists from 1.21.8 (not in 1.21.4). In 1.21.8 `SpecialModelWrapper` gives a new supplier on each update, which asks the special renderer each time the points are visited.
- Checked: 1.21.11 vanilla `RS:96-130`, `CR/item/SpecialModelWrapper.java:25-66`, `CR/item/BlockModelWrapper.java:53-76, 116`, `CR/special/SpecialModelRenderer.java:30`; 1.21.11 Fabric `fabric-renderer-api-v1/net/fabricmc/fabric/api/renderer/v1/render/FabricLayerRenderState.java:30-45`; 26.3 vanilla `CR/item/CuboidItemModelWrapper.java:55-58, 99`, `CR/item/SpecialModelWrapper.java:38-66`
- Versions: callers of `setExtents` searched in vanilla, Forge and NeoForge of 1.21.8, 1.21.11, 26.1 and 26.3; the same three models in each.
- Asked by: batch-017 L2; Cited by: none yet

### PF-248 Do quads with an animated sprite show the animation when drawn as custom geometry from an atlas?
- Fact: yes, in every version, as long as the geometry is drawn with the texture of the atlas that holds the sprite. Animation is done by writing the current frame into the atlas texture itself, at the sprite's place: up to 1.21.8 by uploading the frame (`TextureAtlasSprite.Ticker.tickAndUpload`), from 1.21.11 by drawing it into the atlas on the GPU (`SpriteContents.AnimationState.drawToAtlas`). It runs from `TextureManager.tick`, called once per client tick. So any quad that samples the sprite's area of that atlas shows the current frame, however it was drawn.
- Fact, which atlas: a sprite's atlas is `TextureAtlasSprite.atlasLocation()`. From 1.21.11 item textures (`textures/item/`) are in a separate `items` atlas (`textures/atlas/items.png`), not the block atlas; up to 1.21.8 they are in the block atlas. The vanilla `solidMovingBlock` render type binds the block atlas (PF-249).
- Checked: 1.20.1 vanilla `CR/texture/TextureAtlas.java:50-127`; 1.21.11 vanilla `CR/texture/TextureAtlas.java:84-245`, `CR/texture/TextureAtlas.java:46`, `MC/client/resources/model/AtlasManager.java:37`, `MC/client/data/AtlasProvider.java:118-126`; 26.3 vanilla `CR/texture/TextureAtlas.java:83-130`; `Minecraft.java` `textureManager.tick()` (1.20.1:1758, 26.3:1175)
- Versions: 1.21.4 as 1.20.1; 26.1 as 1.21.11. `atlasLocation()` exists in 1.20.1, 1.21.11 and 26.3.
- Asked by: batch-017 L3; Cited by: none yet

### PF-249 Does `solidMovingBlock` (1.21.11 to 26.3) cull back faces and shade by normal?
- Fact, culling: yes. It uses the `SOLID_BLOCK` pipeline, which does not call `withCull(false)`, and a pipeline culls unless told not to (`cull.orElse(true)`).
- Fact, shading: no. The `core/block` vertex shader sets the colour to vertex colour times the light-map value at the vertex's light coordinates, and does not use the normal; from 26.1 it has no normal input at all. The pipeline has no light-direction uniform. So any shading by face direction must already be in the vertex colours. The render type also binds the block atlas (`TextureAtlas.LOCATION_BLOCKS`) and uses the light map.
- Checked: 1.21.11 vanilla `CR/rendertype/RenderTypes.java:32-42, 409-410`, `CR/RenderPipelines.java:33-47, 143`, `com/mojang/blaze3d/pipeline/RenderPipeline.java:485`; 1.21.11 and 26.3 `assets/minecraft/shaders/core/block.vsh` and `block.fsh`, read from the Forge `client-extra.jar` in the Loom cache; 26.3 vanilla `CR/RenderPipelines.java:87-127, 463-465`, `CR/rendertype/RenderTypes.java:30, 526-533`, `com/mojang/renderpearl/api/pipeline/RenderPipeline.java:422`
- Versions: 26.1 to 26.2 `RenderPipeline` `cull.orElse(true)` (26.1:387, 26.2:413); 26.1, 26.2 and 26.3 `block.vsh` compared.
- Asked by: batch-017 L4; Cited by: none yet

### PF-250 Forge 1.21.1 to 1.21.11: is a block entity whose collision shape is smaller than what it draws culled by the default render box?
- Fact: yes. Forge's default `getRenderBoundingBox()` is the bounds of the block's collision shape at its position (an infinite box only when that shape is empty, for a few named vanilla blocks, or when reading the shape throws). If that box is outside the view frustum, the renderer is not called, even if what it would draw reaches into view (PF-103). So parts drawn outside the collision box disappear when the box leaves the view. NeoForge's default is the unit cube of the block, so there only parts drawn outside the block are affected. Vanilla and Fabric test only the section (PF-102).
- Checked: 1.21.1 Forge `F/common/extensions/IForgeBlockEntity.java:84-110`; 1.21.11 Forge same file `:79-105`
- Versions: per PF-103.
- Asked by: batch-017 L5; Cited by: none yet

### PF-251 K3 (1.21.11 to 26.3): when is a `submitCustomGeometry` callback run, and are its pose and light still valid?
- Fact: each submission is run once per frame, in the same frame, after every entity and block entity has been submitted. The callback gets `(PoseStack.Pose, VertexConsumer)`. The pose is a copy of the pose stack's top made at `submitCustomGeometry`, so later changes to the pose stack do not affect it. No light is passed: the callback uses whatever it holds itself.
  - 1.21.11: `LevelRenderer` submits entities and block entities, then `FeatureRenderDispatcher.renderAllFeatures` runs every custom submission (grouped by render type), then clears the lists.
  - 26.1 to 26.1.2: solid custom submissions run in `renderSolidFeatures`, translucent ones in `renderTranslucentFeatures`.
  - 26.2 and 26.3: `LevelRenderer.render` submits all features, then `prepareFrame` runs every callback once to write its vertices (`CustomFeatureRenderer.buildGroup`); the written vertices are drawn later in the frame's passes. Translucent render types go to a separate phase.
- Fact: block-entity render states are made anew for each block entity drawn in each frame (PF-101), so a callback that reads its own state reads this frame's values.
- Checked: 1.21.11 vanilla `CR/SubmitNodeCollection.java:200-203`, `CR/SubmitNodeCollector.java:18-20`, `CR/feature/CustomFeatureRenderer.java` (whole), `CR/feature/FeatureRenderDispatcher.java:52-71`, `LR:650-660`; 26.1 vanilla `CR/feature/CustomFeatureRenderer.java:25-29`, `LR:672, 689`; 26.3 vanilla `CR/SubmitNodeCollection.java:430-440`, `CR/feature/CustomFeatureRenderer.java` (whole), `CR/feature/FeatureRenderDispatcher.java:61-100, 379-392`, `LR:185-206`
- Versions: 26.1.2 as 26.1; 26.2 has `prepareFrame` (`LR:176`).
- See also PF-256 (which mod code runs during feature drawing).
- Asked by: batch-017 L6; Cited by: none yet

### PF-252 Which vanilla items draw something other than item quads?
- Fact, 1.20.1 and 1.21.1: items whose model has the parent `builtin/entity` are drawn by `BlockEntityWithoutLevelRenderer`: 16 banners, 16 beds, 17 shulker boxes, chest, trapped chest, ender chest, conduit, decorated pot, shield, and 7 heads and skulls (creeper, dragon, piglin, player, skeleton, wither skeleton, zombie). The trident uses its flat model in the `GUI`, `GROUND` and `FIXED` display contexts and `BlockEntityWithoutLevelRenderer` in all others.
- Fact, 1.21.4 and 1.21.8: the items whose item model uses `minecraft:special` are the same list, with the trident in all contexts (63 items). 1.21.8 splits the player head into its own special type.
- Fact, 1.21.11 to 26.1.2: add the 8 copper chests and the 8 copper golem statues (79 items).
- Fact, 26.2 and 26.3: beds are no longer special; their item model is a composite of two block models (63 items).
- Fact, other: bundles (17) use `bundle/selected_item`, which draws the selected item inside the bundle when one is selected. Every other vanilla item model is made of quad models.
- Checked: item model files in `assets/minecraft/models/item/` (1.20.1, 1.21.1) and `assets/minecraft/items/` (1.21.4 and later) of the Forge `client-extra.jar` in the Loom cache for each version, listed by script; 1.20.1 vanilla `IR:110-160`, `CR/BlockEntityWithoutLevelRenderer.java:62-170`
- Versions: all ten listed by script; 1.21.1 `IR:116-153` as 1.20.1.
- Asked by: batch-017 L7; Cited by: none yet

### PF-253 26.3: what does `ItemStackRenderState.submit` do per call for a plain item model?
- Fact, per layer (a plain item model has one):
  - `poseStack.pushPose()`: copies the top pose into a kept pose object (a new one only the first time the stack is that deep); the item transform and local transform are multiplied into it.
  - Tints: if the layer has tint values, they are copied into a new `int[]`; otherwise a shared empty array is used.
  - `submitItem`: one more copy of the pose (a new `PoseStack.Pose`); one new `ItemFeatureRenderer.Submit` record for the solid quads and one for the translucent quads, each only if that list is not empty, plus one for an outline if an outline colour is given. The quad lists are not copied (`ItemQuads` is shared, PF-97).
  - Each record is added to a list of its phase. A translucent record also has its distance to the camera computed at submit.
- Fact, later in the frame: translucent records are sorted by distance (back to front) in `prepareFrame`, unless improved transparency is on, in which case they go to an unsorted phase. Solid item records are not sorted. Then each quad is written once into a vertex buffer with the record's pose, light and tint; the render type comes from each quad's material.
- Checked: 26.3 vanilla `RS:112-118, 152-260`, `CR/SubmitNodeCollection.java:60-95, 391-427`, `CR/feature/ItemFeatureRenderer.java:25-125`, `CR/feature/phase/SimpleFeatureRenderPhase.java` (whole), `CR/feature/phase/TranslucentFeatureRenderPhase.java:24-48`, `com/mojang/blaze3d/vertex/PoseStack.java:60-74, 189-192`
- Versions: 26.3 only (asked). Not timed.
- Asked by: batch-017 L8; Cited by: none yet

### PF-254 Is an atlas sprite replaced by a new object on every resource reload?
- Fact: yes, in every version. Each reload stitches every atlas again: `SpriteLoader` creates a new `TextureAtlasSprite` for every sprite, and `TextureAtlas.upload` replaces its name-to-sprite map with the new ones and uploads the new texture. A sprite kept from before the reload is a different object that still holds its old place in the atlas; the atlas texture now has the new layout. The stitching runs in `ModelManager` up to 1.21.8 and in `AtlasManager`, a reload listener of its own, from 1.21.11.
- Checked: `CR/texture/SpriteLoader.java` (the `new TextureAtlasSprite` line) and `CR/texture/TextureAtlas.java` (`upload`) in 1.20.1 (162; 57), 1.21.1 (142; 60), 1.21.4 (142; 55), 1.21.8 (147; 68), 1.21.11 (137; 88), 26.1 (136; 85), 26.3 (136; 87); 1.20.1 vanilla `MC/client/resources/model/ModelManager.java:113, 182-195`; 1.21.11 and 26.3 vanilla `MC/client/resources/model/AtlasManager.java` (`reload`, `loadAndStitch`, `upload`)
- Versions: as listed.
- See also PF-259: the old sprite's decoded image is closed at the next upload.
- Asked by: batch-017 L9; Cited by: none yet

### PF-255 1.20.1 to 1.21.8: if an item's draw throws after writing some vertices, what is left in the buffer, and does a later write or the end of the batch throw?
- Fact, 1.20.1: `BufferBuilder` counts a vertex only at `endVertex`. Vanilla item quads are written whole (`putBulkData`, which writes all elements of each vertex and ends it), so a throw from model code before or between quads leaves only whole vertices. A throw in the middle of a vertex written element by element (for example by a custom renderer using `vertex(...).color(...)...endVertex()`) leaves the builder partway through a vertex. Then the next element-by-element `vertex` call throws `IllegalStateException` (the current element is not the position), and the next whole-vertex write writes at the wrong offset and its `endVertex` throws "Not filled all elements of the vertex". Ending the batch (`end`) does not check: it keeps the counted vertices, drops the partial bytes and resets the builder.
- Fact, 1.21.1 to 1.21.8: `BufferBuilder` counts a vertex when it starts (`addVertex`) and checks the previous one then. After a vertex that was started but not finished, the next vertex of any kind throws "Missing elements in vertex", and so does `build()` when the batch ends (`MultiBufferSource.BufferSource.endBatch` calls `build()` without catching).
- Fact, all these versions: if a throw leaves a quad with fewer than four whole vertices, nothing throws for that. Quads are drawn as groups of four from the start of the buffer, so every later quad in that batch is drawn from the wrong vertices.
- Fact: a throw from a block-entity renderer is not caught by vanilla; `BlockEntityRenderDispatcher` turns it into a crash report.
- Checked: 1.20.1 vanilla `com/mojang/blaze3d/vertex/BufferBuilder.java:186-320`, `com/mojang/blaze3d/vertex/BufferVertexConsumer.java:20-30`, `com/mojang/blaze3d/vertex/VertexFormat.java:161-167`; 1.21.1 vanilla `com/mojang/blaze3d/vertex/BufferBuilder.java:48-150, 243-250`, `CR/MultiBufferSource.java:42-104`
- Versions: the "Missing elements in vertex" check in `endLastVertex` is present in 1.21.4, 1.21.8, 1.21.11 and 26.3.
- Asked by: batch-018 Q1; Cited by: none yet

### PF-256 1.21.11 to 26.3: which code that other mods supply runs later, during feature drawing, and not inside `submit`?
- Fact, inside `ItemStackRenderState.submit` (runs at once): a special-model renderer's `submit`. What it submits is drawn later.
- Fact, later in the frame (PF-251 gives when):
  - `submitCustomGeometry` callbacks.
  - For models submitted with `submitModel`: the model's `setupAnim` and `renderToBuffer`. A mod's `Model` subclass runs then.
  - Fabric 1.21.11 (Indigo): quads a model added through the layer's `emitter()` are kept in the layer (not copied, as vanilla does not copy the quad list) and written by Indigo's item feature drawing. The mod's `ItemRenderTypeGetter`, if set, is called then for each quad. 26.3 Fabric has no `ItemRenderTypeGetter`; mesh quads are still written during feature drawing.
- Fact: the item model's own `update` code (vanilla, loader or mod) runs at resolve time, before `submit`.
- Checked: 26.3 vanilla `RS:152-260`, `CR/OrderedSubmitNodeCollector.java:38-200`, `CR/feature/ModelFeatureRenderer.java:38-39`; 1.21.11 vanilla `CR/feature/ModelFeatureRenderer.java:95-96`; 1.21.11 Fabric `fabric-renderer-indigo/net/fabricmc/fabric/mixin/client/indigo/renderer/ItemStackRenderStateLayerRenderStateMixin.java`, `fabric-renderer-indigo/net/fabricmc/fabric/impl/client/indigo/renderer/render/ItemRenderContext.java:57-157`, `fabric-renderer-indigo/net/fabricmc/fabric/mixin/client/indigo/renderer/ItemFeatureRendererMixin.java:37-80`; 26.3 Fabric `fabric-renderer-api-v1` (search for `renderTypeGetter`, `emitter()`)
- Unsettled: Forge and NeoForge 1.21.11+ item model extensions were not searched for further callbacks.
- Asked by: batch-018 Q2; Cited by: none yet

### PF-257 Which render type does vanilla give a plain item's quads, are those batches sorted, and does the shader light by the normal?
- Fact, 1.20.1 and 1.21.1 (`ItemBlockRenderTypes.getRenderType(stack, cull)`): an item that is not a block item gets `Sheets.translucentCullBlockSheet()` (`entity_translucent_cull`) when `cull` is true, which it is for every non-block item, else `Sheets.translucentItemSheet()` (`item_entity_translucent_cull`). A block item gets `Sheets.cutoutBlockSheet()` (`entity_cutout`) unless its block is translucent; a translucent block gets one of the two translucent types, by the fabulous-graphics setting and the `cull` rule (false for half-transparent blocks and stained glass panes outside the GUI and first person). All on the block atlas.
- Fact, 1.21.4 and 1.21.8 (`ItemBlockRenderTypes.getRenderType(stack)`, set by `BlockModelWrapper`): not a block item, `Sheets.translucentItemSheet()`; a block item, `translucentItemSheet()` if the block is translucent, else `cutoutBlockSheet()`.
- Fact, Forge and NeoForge: a model may name its own render types; the default (`getRenderTypes` in 1.20.1 and 1.21.1, `BlockModelWrapper` in NeoForge 1.21.8) falls back to the vanilla choice through `RenderTypeHelper.getFallbackItemRenderType` (not read).
- Fact, sorting: the two translucent types are created with `sortOnUpload` true. When their batch ends, the quads are sorted by distance from the camera before drawing. `entity_cutout` is not sorted.
- Fact, shading: all three shaders (`rendertype_entity_cutout`, `rendertype_entity_translucent_cull`, `rendertype_item_entity_translucent_cull`; `entity` from 1.21.4) set the vertex colour with `minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color)`, so they light by the normal using the two light directions set for the pass.
- Fact, 1.21.11: a plain item model whose quads use the `items` atlas gets `Sheets.translucentItemSheet()` (`itemEntityTranslucentCull` on the items atlas); one on the block atlas gets the block rule. The type sorts on upload. 26.1 to 26.3: each quad's material carries its item render type (`itemCutout` or `itemTranslucent`, on the atlas the sprite is in); sorting of submits is in PF-253.
- Checked: 1.20.1 vanilla `IR:120-140`, `CR/ItemBlockRenderTypes.java:344-365`, `CR/Sheets.java:46-49, 127-131`, `CR/RenderType.java:100-171, 1076-1084`; 1.21.1 vanilla `CR/ItemBlockRenderTypes.java:370-377`, `CR/RenderType.java:95-148`, `CR/MultiBufferSource.java:91-100`; 1.21.4 and 1.21.8 vanilla `CR/ItemBlockRenderTypes.java` (383-390; 393-401), `CR/RenderType.java` (125, 166; 119, 151); shaders `assets/minecraft/shaders/core/` of 1.20.1, 1.21.4, 1.21.8 from the Forge `client-extra.jar` in the Loom cache; 1.20.1 Forge `F/client/extensions/IForgeBakedModel.java:100-103`; 1.21.11 vanilla `CR/item/BlockModelWrapper.java:40-48, 125-147`, `CR/rendertype/RenderTypes.java:154-160`; 26.3 vanilla `MC/client/resources/model/geometry/BakedQuad.java:76-96`, `CR/Sheets.java:35-44`
- Asked by: batch-018 Q3; Cited by: none yet

### PF-258 1.20.1 Fabric and Forge: does recording what `ItemRenderer.render` writes into a buffer source capture loader-added geometry with its render type and tint?
- Fact, Forge: yes. The patched `render` loops over `model.getRenderPasses(stack, fabulous)` and, for each pass, over `getRenderTypes(stack, fabulous)`, asks the given buffer source for each type (`getFoilBuffer` or `getFoilBufferDirect`) and writes the quads with `putBulkData`, the tint from `itemColors.getColor` already multiplied into the colour. Items with a custom renderer call `IClientItemExtensions...getCustomRenderer().renderByItem` with the same buffer source.
- Fact, Fabric (Indigo): yes for a model that is not a vanilla adapter. A mixin cancels vanilla's draw and `ItemRenderContext` calls `model.emitItemQuads`. Each quad goes to a buffer taken from the same buffer source. The render type is not one the quad names: Indigo picks `Sheets.translucentCullBlockSheet()`, `Sheets.translucentItemSheet()` or `Sheets.cutoutBlockSheet()` from the quad's blend mode and the item. The tint (`ItemColors`, which Fabric's item colour registry fills) is multiplied into the vertex colour, and the light is raised to at least the given light.
- Fact, both: with foil, the buffer is a combined consumer that also asks the buffer source for the glint render type, so a recording source sees that type too.
- Checked: 1.20.1 Forge `FP/client/renderer/entity/ItemRenderer.java:91-224`; 1.20.1 Fabric `fabric-renderer-indigo/net/fabricmc/fabric/mixin/client/indigo/renderer/ItemRendererMixin.java:44-52`, `fabric-renderer-indigo/net/fabricmc/fabric/impl/client/indigo/renderer/render/ItemRenderContext.java:93-275`
- Unsettled: another Fabric renderer than Indigo (for example one from a graphics mod) may write differently; not studied (principles owner decision 13).
- Asked by: batch-018 Q4; Cited by: none yet

### PF-259 After an atlas is uploaded, is a sprite's decoded image still held, and how is it read on each loader?
- Fact: yes, in every version, until the next reload. `SpriteContents` keeps `originalImage` (and its mip levels, of which level 0 is the same image) after upload; vanilla still reads it for transparency tests. The images are closed by `TextureAtlas.clearTextureData`, which the next `upload` calls first, so after a reload the old sprite's image is freed (the old sprite object itself is replaced, PF-254).
- Fact, access: the field `originalImage` is private in vanilla in every version.
  - Forge, all versions (1.20.1 to 1.21.11 read): `SpriteContents.getOriginalImage()` added by Forge, public.
  - NeoForge, all versions (1.21.1 to 26.3): `getOriginalImage()`, public.
  - Fabric: Fabric API offers no accessor or access widener for it; a mod needs its own accessor mixin.
  - `byMipLevel` is made public by Forge and NeoForge; in vanilla it is package-private up to 1.21.11 and private from 26.1.
- Checked: `MC/client/renderer/texture/SpriteContents.java` 1.20.1:31-47, 148-152; 26.3:53-90, 204-208; `CR/texture/TextureAtlas.java` 1.20.1:56, 136-138; 1.21.8:66, 152-154; 1.21.11:86, 271-272; 26.3:85, 270-273; patched `SpriteContents.java` of Forge and NeoForge in every version listed; search of Fabric API 1.20.1, 1.21.11 and 26.3 for `SpriteContents`
- Versions: as listed.
- Asked by: batch-018 Q5; Cited by: none yet

### PF-260 Forge 1.21.1 to 1.21.11: is `getRenderBoundingBox()` still `public AABB getRenderBoundingBox()` on the block entity?
- Fact: yes. It is `default AABB getRenderBoundingBox()` in the interface `IForgeBlockEntity` (`AABB` = `net.minecraft.world.phys.AABB`), which the patched `BlockEntity` implements and does not override. The patched `LevelRenderer` calls `blockEntity.getRenderBoundingBox()`. So a public method of that name and type with no parameters on a block entity class replaces the default.
- Checked: Forge `F/common/extensions/IForgeBlockEntity.java` 1.20.1:105, 1.21.1:84, 1.21.4:83, 1.21.8:79, 1.21.11:79; `FP/world/level/block/entity/BlockEntity.java` class line in each (20, 31, 31, 39, 42; no `getRenderBoundingBox` in that file); `FP/client/renderer/LevelRenderer.java` calls (PF-103)
- Asked by: batch-018 Q6; Cited by: none yet

### PF-261 Is there a per-frame call before block-entity renderers run that a mod can use without a mixin?
- Fact, every loader and version: a frame-start event fires before the level is drawn: Forge `TickEvent.RenderTickEvent` with phase `START` (1.20.1), `TickEvent.RenderTickEvent.Pre` on its own bus (1.21.11; both posted by `onRenderTickStart`, 1.20.1 to 1.21.11), NeoForge `RenderFrameEvent.Pre` (1.21.1 to 26.3). Fabric's `WorldRenderEvents.START` (1.20.1 to 1.21.8) fires at the start of `LevelRenderer.render`.
- Fact, just before block entities, 1.20.1 to 1.21.8:
  - Forge 1.20.1 and 1.21.1: `RenderLevelStageEvent` stage `AFTER_ENTITIES`, right before the block-entity loop. Forge 1.21.4 to 1.21.11 has no `RenderLevelStageEvent` in its sources.
  - NeoForge 1.21.1 and 1.21.4: stage `AFTER_ENTITIES`; 1.21.8: `RenderLevelStageEvent.AfterEntities`; each right before the block-entity step.
  - Fabric: `WorldRenderEvents.AFTER_ENTITIES`, at the `blockentities` profiler step, before block entities.
- Fact, from 1.21.11: block-entity renderers run in two steps (PF-101). Only the frame-start events of Forge and NeoForge come before extraction. Fabric 1.21.11 has extraction events only after block entities are extracted (`AFTER_BLOCK_OUTLINE_EXTRACTION`, `END_EXTRACTION`), and render events before submitting (`START_MAIN`, `BEFORE_ENTITIES`); 26.3 Fabric has `LevelRenderEvents.START_MAIN` and `COLLECT_SUBMITS` and extraction events after extraction.
- Checked: `Minecraft.java` frame-start calls: Forge 1.20.1:1194, 1.21.1:1221, 1.21.4:1280, 1.21.8:1311, 1.21.11:1357; NeoForge 1.21.1:1220, 1.21.4:1286, 1.21.8:1309, 1.21.11:1362, 26.3:1332; `FP/client/renderer/LevelRenderer.java` 1.20.1:1286-1287, 1.21.1:1024-1025; `NP/client/renderer/LevelRenderer.java` 1.21.1:1027-1028, 1.21.4:628-633, 1.21.8:612-618; Fabric `fabric-rendering-v1/.../mixin/client/rendering/WorldRendererMixin.java` 1.20.1:61-89, 1.21.1, 1.21.4, 1.21.8; `LevelRendererMixin.java` 1.21.11:80-133, 26.3:72-117, `LevelExtractorMixin.java` 26.3:64-76; 1.21.11 vanilla `LR:496-499`
- Asked by: batch-018 Q7; Cited by: none yet

### PF-287 Forge 1.20.1 to 1.21.11: is the block entity's render box the same in every version?
- Fact: Yes, one form fits all five: `default AABB getRenderBoundingBox()` in `IForgeBlockEntity` (`net.minecraft.world.phys.AABB`), which the patched `BlockEntity` implements; a block entity overrides it with `public AABB getRenderBoundingBox()`. Its only caller is the patched `LevelRenderer`, which tests the box against the view before calling the block entity's renderer (PF-103). No variant is needed. NeoForge has no such method on the block entity (its box is a renderer method, PF-103), and Fabric has none.
- Checked: Forge `F/common/extensions/IForgeBlockEntity.java` 1.20.1:105, 1.21.1:84, 1.21.4:83, 1.21.8:79, 1.21.11:79; callers `FP/client/renderer/LevelRenderer.java` 1.20.1:1293, 1326; 1.21.1:1031, 1064; 1.21.4:838, 869; 1.21.8:790, 825; 1.21.11:865, 894 (search for `getRenderBoundingBox()` in the patched client sources)
- Versions: all five Forge versions. See PF-260.
- Asked by: batch-023 question 3; Cited by: none yet
