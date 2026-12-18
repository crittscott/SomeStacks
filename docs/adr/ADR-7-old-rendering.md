# ADR-7 input: how the present mod draws its stacks

Status: inventory, written 2026-12-17 as input to ADR-7 (rendering). It describes the code of Some Stacks 0.8.3 as it is, with citations, and decides nothing. Read in full: 1.20.1 and 26.3. The other eight versions were compared file by file (checksums of every client and render-configuration file) and only their differences read. Platform facts come only from `redo/survey/` (PF numbers); no platform source was read and nothing was run.

## Terms and path abbreviations

- **Stack block**: a Storage, Singles or Bar block. **Cell**: one item's box inside a Storage or Singles block (27 cells in a 3×3×3 grid, or 64 in a 4×4×4 grid). **Bar**: one cuboid of a Bar block (64 per block, eight layers of eight).
- **Renderer** (BER): the block-entity renderer of a stack block. The block itself has no model (`RenderShape.INVISIBLE`, `~/block/StackBlock.java:287-288`), so everything a player sees of a stack's contents is drawn by its renderer.
- **Render mode**: how one item is drawn in its cell: `2d`, `3d`, `block` or `gui` (§2). **Profile**: a mode with a scale and an offset (`~/client/RenderProfile.java`). **Override**: a profile, or part of one, set by a file or by `/ss item`. **Measurement**: the automatic choice of a profile from the item's model (§5). **Measured cache**: the client file `config/somestacks/measured_cache.json`.
- **Plate**: a quad of an item model that faces along Z, that is, the front or back face of a flat item picture. **Background cube**: the small textured cube a `2d` item's plates are laid on. **Flat art**: an item's plates with their tints, ready to lay on a background cube.
- **Capture**: resolving an item's model and recording, without drawing, the quads and tints it would draw (`ItemCapture` from 1.21.1).
- **Grid cache**: the per-block record of prepared cells, kept on the block entity in the field `renderCache`. **Bar cache**: the same for a Bar block. **Generation**: a counter that a cache stores at build time and compares with the current value; a different value makes the cache stale.
- **Resolve** (a model): turn an `ItemStack` into the model or render state that will be drawn (PF-94 to PF-97). **Extract / submit**: the two per-frame steps of a renderer from 1.21.11 (PF-101).
- **Packed light**: the one light value per block that the platform hands to a renderer.
- `~` = `common/src/main/java/com/github/crittscott/somestacks`; `fabric~`, `forge~`, `neoforge~` = the same package under that module. `<v>/` prefixes a version checkout. Without a version, a citation is 26.3. `CRH` = `~/client/CubeRenderHelper.java`; `GSB` = `~/client/GridStackBER.java`; `BSB` = `~/client/BarStackBER.java`; `IRO` = `~/client/ItemRenderOverrides.java`; `ARP` = `~/client/measure/AutoRenderProfiles.java`; `MM` = `~/client/measure/ModelMeasurement.java`; `IC` = `~/client/ItemCapture.java`; `SBE` = `~/block/StackBlockEntity.java`.
- "Eff n" = finding n of `1.20.1/reviews/done-Efficiency.md` (the 2026-12-13 complete Efficiency review). "Dnn" = `redo/failure-analysis/evidence-git-history.md`.

## 1. The parts

### 1.1 Classes, per stack type

| Part | Storage and Singles | Bar |
|---|---|---|
| Renderer | `GridStackBER`, one class for both, built by `storage(...)` or `singles(...)` with the grid, the cell scale and a per-slot item rotation (Storage always 0, Singles from `getCubeRotation`) (`GSB:54-76`) | `BarStackBER` (`BSB:38`) |
| Drawing | `CubeRenderHelper`: profiles, cache building, the four modes, the whole `2d` path (`CRH:79`) | `BarStackBER` itself; shares only the face-corner table of `CRH` (`CRH:813-815`, `BSB:246`) |
| Model capture | `ItemCapture` (`IC:32`; from 1.21.1). 1.20.1 reads model quads directly through `ClientRenderPlatform.quadGroups` (`1.20.1/~/client/ClientRenderPlatform.java:143-152`) | `ItemCapture`, only to derive an automatic tint (`~/client/BarTextureStore.java:257-282`) |
| What decides the look | `ItemRenderOverrides` (override layers and the resolved-profile cache, `IRO:61`), `AutoRenderProfiles` (measured cache, `ARP:54`), `ModelMeasurement` (`MM:19`) | `BarTextureStore`: `assets/<ns>/textures/bars/*.json` mappings and automatic tints (`~/client/BarTextureStore.java:48`) |
| Commands | `ClientRenderCommands`: `/ss item`, `/ss item … reset`, `/ss write changed|all|list|<modid>` (`~/client/ClientRenderCommands.java:90-154`) | none |
| Server side | `RenderGalleryGenerator` places galleries of filled stacks for checking appearance, a bounded number per tick (`~/command/RenderGalleryGenerator.java:33-42`) | the same generator builds Bar galleries |
| Cache holder | `StackBlockEntity.renderCache`, an opaque `Object` so common code loads no client class (`SBE:84-88, 759-770`) | the same field |

Lifecycle hooks, all in `~/client/SomeStacksClient.java`: `onResourceReload` clears measured profiles, resolved profiles, flat art and Bar sprite regions (`:29-34`); `onDisconnect` and `onStopping` save the measured cache (`:18-22, 37-39`). Each loader registers the three renderers and three client reload listeners (item overrides, bar textures, render caches) and nothing else for rendering (`fabric~/client/FabricClientSetup.java:55-66`; `neoforge~/client/NeoForgeClientSetup.java:64-80`). PF-238 and PF-244 say a mod's listener applies after the model manager on every loader, so all three run after new models are in place.

How they connect, 26.3: each frame, vanilla calls `extractRenderState` for every visible stack block (PF-101, PF-102). `GSB` passes the block's slots, grid, layout rotation, cell scale, item rotations, level, position and camera position to `CRH.extractGridItems`, and stores the returned grid cache on the block entity (`GSB:84-106`). `submit` hands the prepared frame to `CRH.submitGridItems` (`GSB:109-115`). `BSB` does the same with its own Bar cache (`BSB:147-213`).

### 1.2 Code families

The code splits into three groups of versions that share a drawing method. These are not the same groups as the platform's (PF-93): 1.21.1 shares code with 1.21.4 and 1.21.8, and 1.21.11 with 26.x.

| Code family | Versions | Renderer interface (PF-101) | Model held | Per-block grid cache | Notes |
|---|---|---|---|---|---|
| K1 | 1.20.1 | `render(..., MultiBufferSource, light, overlay)` | `BakedModel` from `ItemRenderer.getModel` (`1.20.1/CRH:214-227`) | yes (`1.20.1/GSB:88-92, 182-213`) | only family with loader-specific render code (§1.3) |
| K2 | 1.21.1, 1.21.4, 1.21.8 | as K1; 1.21.8 adds the camera position (`1.21.8/GSB:88-89`) | 1.21.1: `BakedModel` with stack and context (`1.21.1/CRH:250, 326-327`); 1.21.4, 1.21.8: `ItemStackRenderState` (`1.21.4/CRH:320-327`) | **no**: one global map of prepared items, looked up for every cell in every frame (`1.21.1/CRH:256-262, 302-315`) | `GridStackBER` is a 101-line pass-through to `CRH.renderGridItems` (`1.21.1/GSB:81-99`) |
| K3 | 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3 | extract and submit | `ItemStackRenderState`; block mode: 1.21.11 a `BlockState` submitted with `collector.submitBlock` (`1.21.11/CRH:556`), 26.1 on a `BlockModelRenderState` from `BlockModelResolver` (`26.1/CRH`, `CRH:445-452`) | yes (`CRH:215-243`) | `2d` geometry goes out as one `submitCustomGeometry` per render type per block (`CRH:514-523`). A plate's render type: 1.21.11 the one the item submitted (`1.21.11/IC:41`, `1.21.11/CRH:668`); 26.1 on the quad's own material (`CRH:688`, PF-97). 26.3 receives `ItemQuads` (`IC:154-160`) |

Within K3, 26.1 to 26.3 differ only in names, comments and how the face tables are indexed (compared line by line). Within K2, 1.21.4 differs from 1.21.1 only in the model API (`updateForTopItem` and `ItemStackRenderState.render` in place of `getModel` and `ItemRenderer.render`) and 1.21.8 from 1.21.4 only in method names and the camera parameter.

The Bar renderer is identical from 1.21.1 to 1.21.8 apart from the camera parameter, and from 1.21.11 to 26.3 apart from comments.

### 1.3 Loader differences

- **1.20.1 only.** `ClientRenderPlatform.Backend` (`1.20.1/~/client/ClientRenderPlatform.java:53-88`) has three loader methods: render passes, item tint, and a sprite's decoded image.
  - Render passes: Fabric returns the one model (`1.20.1/fabric~/client/FabricRenderPlatform.java:18-21`); Forge calls `model.getRenderPasses(stack, fabulous)` with vanilla's "fabulous" rule copied (`1.20.1/forge~/client/ForgeRenderPlatform.java:20-23, 40-49`). PF-100 says Forge item models may have several passes.
  - Item tint: Fabric `ColorProviderRegistry.ITEM` (`FabricRenderPlatform.java:24-27`); Forge `Minecraft.getItemColors()` (`ForgeRenderPlatform.java:25-28`).
  - Sprite image, for Bar tints: Forge `getOriginalImage()`, Fabric an accessor mixin (`1.20.1/fabric~/mixin/SpriteContentsAccessor.java`).
  - `ModelMeasurement.Backend.gui3d`: Fabric reads `model.isGui3d()`; Forge reads it from the model its camera-transform hook substitutes (`1.20.1/fabric~/client/measure/FabricModelMeasurer.java:10-12`; `1.20.1/forge~/client/measure/ForgeModelMeasurer.java:17-20`).
  - Forge render box: `StackBlockEntity.getRenderBoundingBox()` returns the block's unit cube (`1.20.1/SBE:94, 112, 668-670`). It replaces Forge's default, which is the collision shape's bounds, asked every frame (PF-103; Eff 26).
- **1.21.1 and later.** No loader-specific rendering code beyond registration. Neither `getRenderBoundingBox` (Forge) nor the renderer's bounding box (NeoForge) is overridden in any later version (searched), so Forge 1.21.1 to 1.21.11 use the collision-shape default again and NeoForge the unit cube (PF-103).
- **Client update.** NeoForge rejects malformed updates in `handleUpdateTag` and `onDataPacket`; Fabric through a mixin on `loadWithComponents` (`fabric~/mixin/StackBlockEntityClientUpdateMixin.java:22-34`). Either way an accepted update ends in `loadClientUpdate`, which drops the render cache (`SBE:737-751`).

## 2. The four render modes

### 2.1 What each mode means and how it is drawn

| Mode | Meaning (PRD AP-1) | How it is drawn, 26.3 | How it is drawn, 1.20.1 |
|---|---|---|---|
| `2d` | flat art on a small background cube | The mod's own geometry. Background cube: inset to 90% of the cell (`CRH:109, 162-167`), texture `somestacks:block/stack_cube` from the block atlas, render type `solidMovingBlock` (`CRH:515-518, 704-725`). Plates: laid on every visible face of the cube with a per-face transform (`CRH:659-670`): turned onto the face, 0.001 outside it, depth squeezed to 1%, art at 87.5% of the face times the profile's scale, moved by the profile's offset. Plates keep the item's own render type, grouped by type (`CRH:680-702`). Every vertex gets an upward normal, so all faces are lit the same (`CRH:817-845`) | Same geometry, written into `RenderType.solid()` for every background and then `RenderType.cutout()` for every plate of the block, in that order, so the batch is not ended twice per cell (`1.20.1/GSB:136-157`; Eff 3). Each face gets its own outward normal (`1.20.1/CRH:608-618`) |
| `3d` | the item as an item frame draws it | The kept `ItemStackRenderState`, resolved with the `FIXED` context, is submitted at the cell's centre with the profile's scale and offset (`CRH:453-461, 565-584`) | `ItemRenderer.render(stack, FIXED, …, model)` with the kept `BakedModel` (`1.20.1/CRH:306-330`) |
| `gui` | the item as an inventory slot draws it | As `3d` with the `GUI` context, after a counter-rotation of −45° about Y and −30° about X that cancels most of the inventory tilt (`CRH:586-601`) | The same with `GUI` (`1.20.1/CRH:332-358`; rotation `1.20.1/~/client/ClientRenderPlatform.java:102-105`) |
| `block` | a block item's plain block model | If the item is a `BlockItem` whose default state has `RenderShape.MODEL`, its block model is kept as a `BlockModelRenderState` and submitted turned 180° about Y and moved by −0.5 (`CRH:445-452, 574-577`). Otherwise the item is prepared and drawn as `3d` (`CRH:453-461`) | `BlockRenderDispatcher.renderSingleBlock` with the default block state. A non-block item draws nothing (`1.20.1/CRH:404-407`). A non-`MODEL` block, or one whose draw threw once, draws as `3d` (`1.20.1/CRH:415-441`) |

The cell transform is the same for all modes: move to the cell's corner for the block's layout rotation, scale by the cell scale (Singles 0.5, Storage 0.5 × Storage cell ÷ Singles cell), and turn by the item's own quarter turns about the cell's centre (`CRH:115-139, 467-478, 548-556`). A stack's count is not drawn; one stack is one item picture (`1.20.1/GSB:44`).

### 2.2 How an item's mode is chosen

`IRO.resolve(stack)` returns a profile per **item**, not per stack, and caches it until any change to the overrides or a resource reload (`IRO:90, 127-130, 332-337`). The order (`IRO:339-354`):

1. **User layer**: in-memory `/ss item` entries plus `config/somestacks/item_overrides.json` (`IRO:79, 299-316, 501-549`).
2. **Resource-pack layer**: `assets/<ns>/item_render_overrides/<ns>.json`, read in file-name order on resource reload; a file whose name is not an installed namespace is skipped unread (`IRO:72-76, 207-259, 283-291`).
3. The first layer with an entry owns the whole profile: missing scale is 1, missing offset 0, and only a missing mode is measured (`IRO:349-353`).
4. **Measurement** for items in no layer (`ARP.get`, `ARP:86-95`; §5).

There are no built-in defaults besides measurement's fallbacks (§5). `/ss item <item> <mode> [scale [x y [z]]]` puts a user entry; `reset` removes it; both bump the generation, so every grid cache in view is rebuilt on the next frame (`IRO:299-316`; `CRH:239-242`). `/ss write changed` writes the user layer, keeping entries it could not parse and refusing to overwrite an unreadable file (`IRO:367-401`). `/ss write <ns>|all|list` resolves and measures every item of the chosen namespaces in one call on the client thread and writes `generated_overrides/<ns>.json` (`IRO:416-488`); the PRD's "runs without freezing" (CO-6) is a change from this.

## 3. The cached geometry

### 3.1 26.3 (K3)

What is built, by `CRH.buildCache`, the first frame a block is extracted with no current cache (`CRH:354-366, 385-430`):

- One **entry** per distinct stack in the block, keyed by item, component patch and count (`CRH:291-295, 403-417`). An entry holds the profile and either flat art plus six per-face art matrices (`2d`), a `BlockModelRenderState` (`block`), or an `ItemStackRenderState` (`3d`, `gui`) (`CRH:254-259, 432-462`). Model resolution happens here and nowhere else in drawing: `updateForTopItem(state, stack, context, level, null, 0)`, with the block entity's level, **no owner** and seed 0 (`CRH:458-460`), and `blockModels.update(...)` for block mode (`CRH:449`).
- One **cell** per occupied slot: entry index, block-local box, quarter turns, the background cube's full transform and its centre (`CRH:265-272, 418-422`).
- The distinct plate render types of the block (`CRH:222-223, 407-413`).
- **Flat art** is shared by every block through a global map keyed like an entry, kept in access order and limited to 2,048 entries (`CRH:300-314`). It is built by capturing the stack in the `FIXED` context and keeping plates only (`CRH:604-635, 680-702`). It holds references to the model's own baked quads, not copies (`IC:154-160`; PF-97 says 26.3 quads are shared and immutable).

Size: per block, at most 64 cells (Singles) or 27 (Storage), each with one `Matrix4f` and one `AABB`, and at most as many entries as distinct stacks. Global: at most 2,048 flat-art records; one resolved profile and one measured profile per item ever seen (both unbounded maps, `IRO:90`, `ARP:72`).

What makes it stale:

| Cause | Effect | Where |
|---|---|---|
| Contents change (an accepted client update) | cache dropped, rebuilt next frame | `SBE:749` |
| Layout rotation (block facing) | checked every frame against the cache | `CRH:239-242` |
| Profile change (`/ss item`, user file read, resource reload) | generation bump; all grid caches stale | `IRO:127-130`; `CRH:241` |
| Resource reload | flat art and capture failures cleared; profiles cleared; measured cache cleared and its file deleted (not on the first load) | `SomeStacksClient.java:29-34`; `CRH:645-649`; `ARP:102-123` |
| Light | not cached; read each frame | `CRH:381` |
| Neighbours | not used at all | – |
| Time, holder | never; a compass or clock shows the look it had at build time, with no holder, which from 1.21.4 is position 0 (PF-99) | `CRH:246-250` |
| Single-item rotation (Singles) | only through a content update, which drops the cache | `SBE:749` |

What runs each frame, per visible block (`CRH:341-383, 507-537`): the staleness check; a new `int[]` of visible-face masks; for each `2d` cell, six dot products against the camera position (`CRH:485-498`); a new `Frame`. In submit: if any `2d` face is visible, one custom-geometry submission for the backgrounds and one per plate render type, whose callbacks write 4 vertices per visible background face and 4 per plate per visible face (`CRH:704-791`); for each `3d`, `gui` or `block` cell, a pose push, the profile transform and a submit of the kept state (`CRH:524-536, 565-584`). No model is resolved and no inventory or level is read in submit (`CRH:200-208`).

### 3.2 1.20.1 (K1)

- Per-block grid cache of cells split into `2d` cells and other cells, each with box, rotation, the stack and its prepared item; valid for one generation and one layout rotation (`1.20.1/GSB:81-92, 182-213`). Dropped by `loadClientUpdate` (`1.20.1/SBE:740`).
- A `2d` prepared item holds its plates per render pass and the background sprite; another mode holds its `BakedModel` (`1.20.1/CRH:191-202, 214-227`). Plates come from a global map keyed by the identity of each pass's `BakedModel`, never limited, cleared on reload (`1.20.1/CRH:155-160, 446-476`).
- Each frame, per `2d` cell: visible faces and their art matrices are computed with new objects (`1.20.1/CRH:493-554`), and the tint of each layer is asked of the item colour provider (`1.20.1/CRH:556-606`; colour is not cached because it can depend on the stack, `:568-570`). Per `3d`/`gui` cell: `ItemRenderer.render` with the kept model, which asks the model for its quads and tints at every call and draws custom renderers (PF-94). Per `block` cell: `renderSingleBlock`.

### 3.3 1.21.1 to 1.21.8 (K2)

There is no per-block grid cache. For every occupied cell in every frame, `renderGridItems` builds a key record (item, component patch, count), looks it up in a global access-ordered map of up to 2,048 prepared items, and draws (`1.21.1/CRH:179-213, 252-315`). The map is cleared when the profile generation changes (`1.21.1/CRH:303-307`). `2d` visible faces and art matrices are computed per cell per frame, and each `2d` cell asks for the solid buffer and then the cutout buffer, so the two alternate cell by cell (`1.21.1/CRH:491-521`), which is the pattern Eff 3 removed from 1.20.1. On 1.21.4, the kept `ItemStackRenderState` still fetches quads from its `BakedModel` at each draw (PF-95).

### 3.4 Bar (all versions)

The Bar cache is a list of up to 64 records (box, layer, UV regions of the sprite, texture and final tint), built the first frame after the cache is dropped or the resource generation changes (`BSB:110-117, 147-181`; `1.20.1/BSB:209-245`). UV regions are cached per sprite (`BSB:95-96, 215-228`). The automatic tint is derived on first use and kept until reload (`~/client/BarTextureStore.java:57-58, 395-408`). Each frame: one custom-geometry submission (26.3) or one solid buffer (1.20.1) and 6 faces × 4 vertices for every bar, 1,536 vertices for a full block, with no face culling (`BSB:184-272`; Eff 12). 26.3 also builds a `PoseStack` per block and pushes, moves and scales it for every bar every frame (`BSB:198-211`); 1.20.1 stores the box corners in the record and writes from them (`1.20.1/BSB:187-207, 301`; Eff 24). Every bar has the same cuboid shape (`~/util/BarCubeIdx.java:31-55`); ingots and bricks differ only by texture (`assets/somestacks/textures/block/minecraft/base_ingot.png`, `base_brick.png`; mappings `textures/bars/default.json`).

## 4. Light, transparency, culling and special items

- **Light.** Every cell and bar of a block uses the one packed light the platform extracts for the block entity (`CRH:381`; `BSB:193`; `1.20.1/GSB:127-133`). The block does not occlude (`StackBlock.java:160`) and emits the light of its contents through a `light` block-state property (`StackBlock.java:55-57, 163`). `2d` plates are captured at full brightness and drawn with the frame light (`IC:105-106`). Overlay is always `NO_OVERLAY`, so breaking progress shows no crack on the contents.
- **Transparency.** `2d` backgrounds are solid; plates keep the item's render type (26.3, `CRH:688`) or are forced to cutout (1.20.1 to 1.21.8, `1.21.1/CRH:519`), so a translucent item picture loses its translucency in `2d` before 1.21.11. `3d`, `gui` and `block` use whatever vanilla picks.
- **Culling.** `2d`: only background-cube faces turned away from the camera are skipped (`CRH:480-498`); neighbours and other blocks are not considered. `3d`, `gui`, `block`, Bar: no culling by the mod. Whole blocks: vanilla's per-section rules and the 64-block view distance, not changed (PF-102); Forge and NeoForge also test a render box (§1.3, PF-103). The camera-position test may drop faces from shader shadow passes (root `issues.md`, 1.20.1 entry "2d cells may drop faces from shader shadow maps"; unverified).
- **Glint.** `2d` never shows glint: 1.21.1 to 1.21.8 capture a copy with `enchantment_glint_override` false (`1.21.1/IC:125-127`); K3 ignores the foil argument it receives (`IC:173-182`); 1.20.1 reads quads only. `3d` and `gui` draw glint through vanilla. `block` draws none.
- **Animated textures.** Plates keep the sprite's atlas UVs, so they show whatever the atlas holds when drawn; whether that animates was not established (Librarian question L3). Animated models (compass, clock, crossbow pull) are frozen (§3.1).
- **Items vanilla draws specially** (beds, banners, shields, heads, chests, tridents, items with custom renderers from other mods): measurement marks them not flat-projectable when the capture sees anything other than baked quads — 1.20.1 when no pass exposes quads (`1.20.1/MM:168-179`), 1.21.1 to 1.21.8 when anything is written vertex by vertex (`1.21.1/MM:73`), K3 when any feature other than item quads is submitted (`IC:107-111`) — so they get `3d` (`ARP:286-289`). In `3d` and `gui` they are drawn by vanilla from the kept state; in `block` mode a block with a non-`MODEL` render shape falls back to `3d` (`CRH:445-447`). The special renderer's arguments are those computed at build time (PF-95).
- **Failures.** `2d`: a capture that throws marks the item, logs once, and draws the error cube (`stack_cube_error`) until reload (`CRH:604-635`). `block` in 1.20.1 to 1.21.8: a throw marks the item and draws it as `3d` until reload (`1.20.1/CRH:426-441`; `1.21.1/CRH:471-486`; D31). `3d`, `gui`, and `block` in K3: no catch, so a throwing model is not contained (PRD AP-4b; D53).

## 5. Measuring

- **When.** Lazily, the first time `IRO.resolve` meets an item no layer configures, which is inside `buildCache`, inside `extractRenderState`: on the render thread, during a frame (`CRH:437`; `IRO:345-346`; `ARP:86-95`). Also for every item of the chosen namespaces in `/ss write` (`IRO:416-441`). Results are kept per item in memory and written to `measured_cache.json` on disconnect, on stop and after a dump (`ARP:129-161`; `SomeStacksClient.java:18-39`).
- **How, 26.3** (`ARP:257-360`; `MM:39-79`):
  - Pressure plates and carpets: measured in `GUI` behind the counter-rotation; if usable they get `gui`, fitted.
  - Every other item: measured in `FIXED`. `2d` when the capture is flat-projectable (only item quads, at least one) and the thinnest side of the declared extents is under 10% of the longest; then scale 1, no offset. Otherwise `3d`, scaled so the longest side spans 90% of the cell (75% of that for buttons) and centred.
  - Nothing measured, extents under 0.001, or a throw: `3d`, scale 1, no offset; a throw is logged.
  - Bounds come from `ItemStackRenderState.visitExtents`, the model's declared extents, transformed by the pose (`IC:96-103`), with no level, no owner, seed 0 (`IC:90-92`).
- **How, earlier.** 1.20.1 measures by letting `renderStatic` draw into a buffer that records positions, so custom-drawn items are measured from what they draw (`1.20.1/MM:31-38, 191-219`). 1.21.1 to 1.21.8 record what `ItemRenderer.render` / `ItemStackRenderState.render` write (`1.21.8/IC`, `putBulkData` at `:208`). **1.20.1, 1.21.1 and 1.21.4 also choose `2d` when the model reports itself not 3-D in the GUI (`gui3d` false)**, whatever its shape (`1.20.1/ARP:447-449`; `1.21.4/ARP:308-310`); 1.21.8 and later use the shape test only (`1.21.8/ARP:305-306`). PRD AP-4 describes the older rule.
- **Cache invalidation** (`ARP:38-53, 163-238`): a format number (4 in 26.3, 2 in 1.20.1), the selected resource packs as one string, each namespace's mod version, a missing item, and any resource reload after the first. Only 1.20.1 refuses to save measurements taken while a server or world pack is selected (`1.20.1/ARP:57-60, 371-378`), as PRD CF-10 notes.
- **Cost.** Per item: one model resolution and one capture (two for plates and carpets), plus a hash-map insert. No timing is recorded anywhere in the repository. Eff 22 found that 1.20.1 read the measured cache and user file on the render thread in the first frame that drew a stack and moved both into a reload listener's background preparation (`1.20.1/~/client/RenderCacheReloadListener.java:28-38`); 26.3 still reads both on the render thread at first use (`ARP:163-238`; `IRO:501-549`).
- **Bar tint.** On the first draw of an unmapped or auto-tinted Bar item: a `GUI` capture, the first quad's sprite and tint, and an average of the sprite's pixels (`~/client/BarTextureStore.java:257-282, 329-366`). 26.3 reads and decodes the texture file again through the resource manager on the render thread (`:309-327`); 1.20.1 averages the image the atlas already holds (`1.20.1/~/client/BarTextureStore.java:359`; Eff 21). Deriving it at first render, not at reload, is the fix for D63 (tints computed before item models were ready).

## 6. Known problems and what was tuned

### 6.1 Performance history

| When | Change | Measured result | Source |
|---|---|---|---|
| 2026-07-25 | `2d`: drop the edge quads of item pictures and keep only plates, then cache each pass's plates by model identity | uncapped frame rate with spartanweaponry items 15 → 117 | owner memory `2d-render-face-matrix-caching-no-gain.md` |
| 2026-07-25 | `2d`: precompute the six face matrices and normals, cut allocations per cell from about 14 to 2 | no change; reverted | same |
| 2026-10-18 | 26.1.2: per-block grid cache, global flat-art cache, one submission per render type per block | – | owner memory `render-no-per-frame-model-resolve.md` |
| 2026-10-18 | 26.1.2: variant resolving every model each frame to keep compasses and clocks moving | 120 → 5 fps at a gallery position; reverted; models frozen (D64) | same; `redo/principles.md:113` |
| 2026-11-30 | Bar as a chunk-baked model | rejected: invisible under Sodium without Indium on Fabric 1.20.1 | owner memory `rendering-must-work-everywhere.md`; `1.20.1/dev/mod/mod-platform-notes.md:43` |
| 2026-12-13 | 1.20.1 Efficiency batch: per-block grid cache (Eff 29), backgrounds before art (Eff 3), Bar corners precomputed (Eff 24), Forge render box (Eff 26), settings files read off the render thread (Eff 22), Bar tint from the decoded image (Eff 21) | not measured | `1.20.1/reviews/done-Efficiency.md` |
| 2026-12-17 | Render measurement, Fabric, no graphics mod, 16/64/256/1,024 Singles stacks | 1.20.1: 367, 106, 28, 6.9 fps; 26.3: 630, 243, 59, 15.5 fps | principles owner decision 23; `redo/proof-render/RUN.md` |

### 6.2 Problems found in the present code

1. The 1.20.1 fixes of 2026-12-13 were not carried to other versions: 1.21.1 to 1.21.8 have no per-block grid cache and alternate buffers per `2d` cell (§3.3); 26.3's Bar pushes a pose per bar per frame (§3.4); no version after 1.20.1 sets the Forge render box (§1.3); 26.3 reads its settings files and Bar textures on the render thread (§5).
2. The rule that picks `2d` differs between versions (§5), and from PRD AP-4 on 1.21.8 and later.
3. `3d`, `gui` and (K3) `block` draws are not protected against a throwing model (§4; PRD AP-4b).
4. Before 1.21.11, `2d` plates are forced to cutout (§4).
5. Bar draws all six faces of every bar (Eff 12, open in every version).
6. `/ss item` and every resource reload make every visible grid cache rebuild in the next frame, all in one frame (§2.2, §3.1).
7. The flat-art key includes the count, so Storage slots holding the same item in different counts are captured separately (`CRH:291-295`).
8. Compasses, clocks and other holder-dependent items are drawn with no holder; from 1.21.4 their needle sits at 0 (PF-99), not at the look the player last saw.
9. 1.20.1 issues: the `2d` camera test and shader shadow passes; Fabric's disconnect callback may save the measured cache off the render thread (root `issues.md`, 1.20.1).
10. History (`redo/failure-analysis/evidence-git-history.md`): 12 render defects, among them multi-pass items drawn without layers because measuring and drawing walked passes differently (D17), mirrored `2d` faces from six hand-written projections (D20), override winner set by map order (D21), measured cache surviving a pack change (D25), an unbalanced pose stack after a throwing block draw (D31), crashing third-party models (D53), uneven `2d` lighting (D60), and per-frame model resolution (D64). No automated test covers drawing; the client checks (`/ssclienttest`) cover capture, cache invalidation and queued rendering (`dev/mod/orientation-code.md:101`).

## 7. For ADR-7

### 7.1 Points to decide

1. Which code family's method is the starting point: K3's per-block cache with frame-time face selection, or K1's (the two measured versions are K1 and K3; K2 was not measured).
2. Whether one family of drawing code serves every version (PF-93's five platform shapes), and where the version-specific parts sit (principles: rendering may sit in shims per family).
3. What a cached cell holds per mode, and whether `3d`, `gui` and `block` keep a vanilla state object (submitted each frame) or the mod's own copy of the geometry.
4. Whether `2d` keeps its own geometry, and which render types its backgrounds and plates use (cutout versus the item's own).
5. Cache key and lifetime: per block, per distinct stack (with or without count), global limits, and what invalidates them (contents, rotation, profile change, reload).
6. How rebuilds after a reload or a `/ss item` are spread so they do not land in one frame (principles: exceptions spread over frames).
7. Where and when measurement runs: lazily inside a frame, ahead of drawing, or spread over frames; and which thread reads the client files.
8. The `2d` selection rule (shape only, or also the model's 3-D flag) and the fitting constants (90% fill, 75% for buttons, 10% flatness, pressure plates and carpets in `gui`).
9. The holder used when a frozen compass or clock is resolved (none, the block, or a stand-in), given PF-99.
10. Light and shading: one packed light per block, and face normals or one upward normal for `2d`.
11. Face culling: keep the camera test for `2d`; add one for Bar; whether to consider neighbouring cells or blocks.
12. The render box on Forge and NeoForge (PF-103) and whether the 64-block view distance stays (PF-102).
13. Failure handling in every mode: what is caught, when the error cube is shown, and how long a failed item stays failed (PRD AP-4b).
14. Glint and translucency in `2d` (today: no glint).
15. Bar geometry: one shape or ingot and brick shapes (PRD BR-2), per-frame work per bar, and the tint derivation's source image.
16. The shared item transform of AR-6 for measuring and drawing: which pose, context, level and owner both use.
17. How the pass mark is checked for each code family, given that only 1.20.1 and 26.3 were measured.

### 7.2 Questions for the Librarian

- L1. What light value does the default `extractRenderState` (and, before 1.21.11, the `light` passed to `render`) give: the block's own position, or a neighbour's?
- L2. From 1.21.11, does `ItemStackRenderState.visitExtents` include special-model and custom-renderer geometry, or only baked quads?
- L3. Do quads of an animated sprite show the animation when drawn as custom geometry from the block atlas, in each version?
- L4. Does `solidMovingBlock` (1.21.11 to 26.3) cull back faces and apply directional shading by normal?
- L5. Forge 1.21.1 to 1.21.11: with the default render box, is a stack block culled when its collision shape is smaller than its drawn contents?
- L6. Are submitted custom-geometry callbacks (K3) run once per frame, and is the frame's light and pose still valid when they run?
- L7. Which vanilla items, per version, submit anything other than item quads (special models), so that measurement gives them `3d`?
- L8. What does `ItemStackRenderState.submit` cost per call in 26.3 for a plain item model (copies per submit, PF-97)?
- L9. Is the block atlas sprite of a `2d` background or plate replaced (new object) on every resource reload, in each version?
