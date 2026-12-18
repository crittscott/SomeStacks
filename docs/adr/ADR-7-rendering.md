# ADR-7: Drawing stacks

## 1. The question

How does the client draw the contents of Storage, Singles and Bar blocks, on every version and loader, at least as fast as 0.8.3 (QA-4), with no code for any graphics mod (QA-7)?

It must satisfy PRD AP-1 to AP-5, AP-7, BR-1 and BR-2, CO-4 to CO-6, CF-9 to CF-11, the principles AR-6 (with its exception for cached geometry), AR-11, AR-13, AR-14, AR-15, QA-4 and QA-7, ADR-1 §6 and §7 (shims) and ADR-8 §6 (the player's files).

`ADR-7-old-rendering.md` describes how 0.8.3 draws stacks on each version. This ADR takes one of its methods and the look of each version from it. 0.8.3's drawing is the model for the redo's: where this ADR does not decide a drawing question, the answer is what 0.8.3 does on that version, read in `ADR-7-old-rendering.md` and in the 0.8.3 client drawing code it cites. Writers read that code and follow it; do not copy it into the source tree.

## 2. Decision in brief

1. **One method on every version: 0.8.3's method on 1.21.11 and later.** Everything that can be prepared is prepared when a block's drawing is rebuilt, and kept on the block. Each frame only chooses the visible faces and draws what was kept.
2. **What is drawn is decided in the core;** only the calls to vanilla are in shims (ADR-1 §7).
3. **`2d` items and bars are the mod's own geometry. `3d`, `gui` and `block` items are vanilla's resolved item or block model, kept** and drawn by vanilla each frame.
4. **The look of each version stays as 0.8.3 draws it there,** except where the PRD changes it.
5. **Rebuilds that come all at once, after a resource reload or `/ss item`, are spread over frames,** within a share of each frame's time.
6. **Every drawing of another mod's item is caught,** when the item is first prepared and in every frame. An item that fails shows the ERR cube in that mode until the next resource reload (AP-4b).

**Example.** A player places a Singles stack and fills it with 64 different items. The client's copy of the block receives the new contents, and its drawing becomes stale. In the next frame the block is rebuilt: each distinct item's profile is looked up or measured, each `2d` item gets a reference to its shared plates and one transform per slot, and each `3d` item gets a resolved item kept, after one trial draw. From then on, each frame the block chooses the `2d` faces that face the camera, writes their plates with the block's light, and has vanilla draw the kept `3d` items. Nothing is resolved or measured again until the contents, the block's turn, a profile or the resource packs change.

### Glossary

Terms of `ADR-7-old-rendering.md` keep their meaning, except that a stored item's place is a **slot** (principles VO-1), not a cell: render mode, profile, override, measurement, plate, background cube, flat art, capture, resolve, extract and submit, packed light.

- **0.8.3's method** — how 0.8.3 draws stacks on 1.21.11 and later (`ADR-7-old-rendering.md`): a store on each block, prepared at a rebuild, from which each frame draws.
- **Drawing** (of a block) — everything kept on the client's copy of a stack block to draw it.
- **Rebuild** — making a block's drawing from its contents, the profiles and the resource packs.
- **Stale** — a drawing whose inputs changed since it was built.
- **Kept item** — vanilla's resolved form of one stack for one display context: a `BakedModel` (1.20.1, 1.21.1), an `ItemStackRenderState` (from 1.21.4), or a block model (`block` mode).
- **Trial** — drawing a kept item once, at the rebuild, into an output that keeps nothing, to find out whether it throws.
- **Resource generation** — a counter raised at each resource reload. **Profile generation** — a counter raised at each profile change.

## 3. Evidence

| Fact | What it requires |
| --- | --- |
| Measured with the render scene of `redo/proof-render/`: 0.8.3 is faster than vanilla's item renderer, by about 1.4 times on 1.20.1 and by 5 times to unusable on 26.3. Of 0.8.3's methods, the one on 1.21.11 and later is the fastest measured. | The mod's own geometry where it can; vanilla's item renderer only for items that need it. 0.8.3's method is the starting point. |
| Computing the six face transforms ahead of time gains nothing measurable. | Keep 0.8.3's form: per slot one transform and references to shared plates (§4.2). |
| Resolving models each frame costs most of the frame rate. | Models are resolved only at a rebuild (QA-4, AP-4c). |
| A resolved item depends on item, components, context, level, owner and seed; a resource reload replaces every model and sprite, so a kept one is stale (PF-98, PF-254). | A rebuild after every resource reload, and drawings of an older resource generation are not drawn. |
| On 1.20.1 to 1.21.8, custom renderers and per-call quads run again at every draw (PF-94, PF-95); from 1.21.11 special renderers run inside `submit` (PF-96), and custom-geometry callbacks run later in the frame (PF-251). | A trial is not enough; each frame's draw is caught too (§4.7). |
| The renderer interface changes at 1.21.8 and 1.21.11 (PF-101); item resolving and drawing change at 1.21.4, 1.21.8 and 1.21.11, and the model parts below them at 26.1 and 26.3 (PF-93, PF-97). | Shims as §5 lists. |
| A renderer is called only within 64 blocks. Forge tests the block entity's `getRenderBoundingBox()`, by default the collision shape's bounds; NeoForge tests the renderer's box, by default the unit cube (PF-102, PF-103, PF-250). | The core's block entity declares the unit cube as its render box. |
| Light is taken at the block's own position (PF-246). | One light per block, read each frame. |
| Animated sprites animate however they are drawn, if drawn with the atlas that holds them; from 1.21.11 item textures are in their own atlas (PF-248). | Plates keep the item's own render type from 1.21.11, as 0.8.3 does. |
| Pipelines cull back faces; from 1.21.11 the block shader has no shading by normal (PF-249). | Shading, if any, is in the vertex colours, as in 0.8.3. |
| `visitExtents` exists from 1.21.8 and covers special models (PF-247). | Measuring on 1.21.8 and later needs no drawing; earlier versions measure by recording a draw. |
| A Bar model baked into chunk meshes is invisible under Sodium without Indium. | Nothing is put into chunk meshes. |
| From 1.21.4, a compass or clock resolved with no holder shows position 0 (PF-99). | AP-4c holds with no holder (§4.6). |

## 4. The decision

### 4.1 The method

0.8.3's method on every version. It is the fastest measured, and what differs between versions is only the calls to vanilla. Its cached geometry is AR-6's exception: vanilla's item renderer is slower.

- Do not draw every item with vanilla's item renderer: it is slower on every version measured.
- Do not keep a drawing method per version family: a fix made in one family would be missing in the others (QA-3).
- Do not bake geometry into chunk meshes: it is invisible under Sodium without Indium (§3).

### 4.2 The drawing of a block

Kept on the client's copy of the block entity, in a field the core sees only as an object (common code loads no client class).

**For a Storage or Singles block:**
- **One drawn item per distinct stack** (item and components; the count is not drawn) with its profile and, by mode: for `2d`, a reference to its flat art and its six face transforms; for `3d`, `gui` and `block`, its kept item; or the ERR mark.
- **One slot record per occupied slot:** its drawn item, its full transform (slot position, the block's turn, the item's own turn, the profile's scale and offset, and for `gui` the counter-rotation 0.8.3 uses, `ADR-7-old-rendering.md` §2.1), and its centre, for the face test.
- **The render types** the block's plates use.

**For a Bar block:** one bar record per bar: the corners of its cuboid in the block's coordinates, its texture region and its tint, prepared at the rebuild.

**What it was built from:** the contents (by reference: ADR-2's `Contents` is never modified), the block's turn, the profile generation and the resource generation. The drawing is stale when any of these differs.

**Shared between blocks:**
- **Flat art**: an item's plates with their tints, keyed by item and components, holding references to the model's own quads, not copies. At most 2,048, the least recently used dropped first.
- **Profiles**, one per item (§4.5).
- **Bar sprites and tints** (AP-7).
- **Failure marks**, per item and mode (§4.7).

### 4.3 Each frame

For each stack block vanilla asks for (PF-102):

1. **If its drawing is stale or missing,** it is put in the rebuild queue (§4.4), once. A drawing of an older resource generation is not drawn while it waits; a drawing that is stale for any other reason is drawn while it waits.
2. **Faces.** For each `2d` slot, each face of its background cube is tested against the camera position, using the slot's centre and the face's direction. For each bar, each face is tested using its own corners. Faces turned away are skipped.
   - From 1.21.11 the chosen faces travel in the frame's render state, which the submit step reads (PF-101, PF-251); the block's drawing is not changed by a frame.
3. **Writing.** The chosen faces of all `2d` backgrounds are written together, then the plates grouped by render type; for bars, the chosen faces of all bars. Each face's plates are written through one product of the slot's transform and the face transform. The block's packed light is used for all of them.
4. **Kept items.** For each `3d`, `gui` or `block` slot: a pose stack of the mod's own, set to the block's pose times the slot's transform (the core multiplies the pose and normal matrices itself, which every version allows, PF-127, PF-194), is handed with the kept item and the block's light to vanilla. A fault can then leave nothing behind in vanilla's pose stack (§4.7).

Nothing in a frame resolves a model, measures, reads a file or allocates per slot.

### 4.4 Rebuilds

- **Where:** on the render thread, at the first renderer call of each frame, from one ordered queue, before any block is drawn. A rebuild looks up each distinct stack's profile (measuring if needed, §4.5), resolves and tries what is new (§4.7), and replaces the drawing in one step. It always makes new render-state objects: a kept one may still be read later in the frame (PF-96).
- **How much per frame:** each frame may spend on rebuilds as much time as the rest of the previous frame took (its time without rebuilds), and never less than 2 milliseconds. A frame's start, and the time of the previous frame, are known from each loader's frame-start event: Forge `RenderTickEvent` (start), NeoForge `RenderFrameEvent.Pre`, Fabric `WorldRenderEvents.START` up to 1.21.8; from 1.21.11, Fabric has none before extraction, so its event at the end of extraction marks the frame instead (PF-261). The events' names change between loader versions, so this loader code has variants. After a resource reload the share is taken from the shorter of the last two frames, so that the long frame that applied the reload doesn't make the next one long too. Blocks over that share wait in the queue for the next frame.
- **Order:** blocks whose contents or turn changed first, so that a deposit shows at once; then the others, nearest to the camera first. A block entity that is removed is dropped from the queue.
- **What this means for the player:** in normal play, a changed block is rebuilt in the next frame, before it is drawn. After a resource reload (F3+T, a change of packs, or joining a server with a server pack) or a `/ss item` change, every stack in view needs a rebuild. The game keeps running at about half its frame rate while the stacks fill in, nearest first. Do not rebuild them all in one frame: that pauses the game. After a reload the waiting stacks show no contents; after `/ss item` they show the old look.
- **`/ss write`** (CO-6): its items are measured through the same share of each frame, after any queued blocks, and its progress is counted in items. The files are written on ADR-8's background thread.

### 4.5 Profiles and measuring

- **Profile lookup** follows AP-2 and AP-3.
- **Measuring** runs inside a rebuild, so it counts against the frame's share. Its result is kept in memory for the resource generation.
- **The rule (AP-4):** pressure plates and carpets in `gui` when usable; otherwise `2d` when the item draws only plain item quads and its thinnest side is under 10% of its longest; otherwise `3d`, fitted to 90% of the slot (75% for buttons). One rule on every version. Do not use the model's "flat in the inventory" flag.
- **How it measures:** from 1.21.8 by `visitExtents` (PF-247), with nothing drawn; on 1.20.1 to 1.21.4 by recording what vanilla's draw writes. Both through the `capture` shim (§5).
- **The same resolve** is used for measuring, trials and drawing (AR-6's shared item transform): the `FIXED` context (`GUI` for pressure plates and carpets), the block entity's level, no holder, seed 0.

### 4.6 How each mode looks

**As 0.8.3 draws it on each version**, apart from the changes the PRD makes (AP-4a, AP-4b) and these, which make the versions alike:

- **`2d`:** the background cube at 90% of the slot, `somestacks:block/stack_cube`, solid. Plates on each face at 87.5% of the face, times the profile's scale, moved by its offset. Render type of the plates and shading: as 0.8.3 on each version (cutout with one normal per face before 1.21.11; the item's own render type from 1.21.11, which keeps the items atlas bound, PF-248). Animated sprites move (PF-248). No glint: a recorded capture leaves out the glint render type (PF-258).
- **`3d` and `gui`:** the kept item, drawn by vanilla, with its glint and special renderers.
- **`block`:** the block item's block model, kept and drawn by vanilla, for an item with a plain block model; otherwise `3d`, decided from the item at the rebuild (AP-4a).
- **Bars:** the cuboid 0.8.3 uses (6 × 3 × 2 pixels, `BarCubeIdx`), with the ingot or brick base texture (BR-2, AP-7). Bricks and ingots draw at the same size; the brick texture shows that bricks are rough. Tints from the sprite image the atlas holds until the next reload (PF-259), derived at the first rebuild that needs them.
- **Items whose look depends on time or holder** keep the look they had at the rebuild (AP-4c), resolved with no holder: from 1.21.4 a compass or clock shows position 0 (PF-99).

### 4.7 Faults in other mods' items (AP-4b, AR-15)

- **At the rebuild, each distinct stack (item and components) not yet tried in this resource generation and client session is tried in its mode, once for all blocks:** for `2d`, the capture of its plates; for `3d` and `gui`, one draw of the kept item into an output of the mod's own that keeps nothing; for `block`, one draw of the block model into the same output. From 1.21.11 that output runs what a submit leaves for later: custom-geometry callbacks, and the animation and drawing of models submitted with `submitModel` (PF-256), into nowhere.
- **In every frame,** each draw of a kept item (§4.3 step 4) is caught.
- **When either throws:** the mod's own pose stack is dropped, the item is marked failed **in that mode** until the next resource reload, the client log names the item and mode once, and its slots show the ERR cube from the next frame. A later `/ss item` to another mode is tried afresh, so the fix AP-4b names works.
- **Items that write points one part at a time,** on 1.20.1 to 1.21.8. A throw in the middle of a point leaves it half-written, and the next write to that buffer would throw inside vanilla (PF-255). Vanilla writes item quads as whole points, so only items drawn by their own code do this, and the trial's recording shows which. Those items are drawn into a buffer of the mod's own, whose batch is ended inside the catch; vanilla's buffers are never touched. A throw that leaves a quad with fewer than four points garbles the rest of that batch for one frame, after which the item is marked failed.
- **What remains out of reach,** in one case:
  - **Drawing that vanilla does later in the frame,** from 1.21.11: models submitted with `submitModel` (the bodies of chests, shields and the like, including modded ones) and, on Fabric, quads emitted by other mods' models are drawn after the mod's calls have returned (PF-256). A throw there is in vanilla's code.
  - On Fabric, quads that another mod's model emits are written by Fabric's renderer later in the frame (PF-256, PF-258), and the trial can't run them.
  - The trial runs the animation and drawing of submitted models once, so a model that always fails is caught. A model that passes once and fails later in this case, or a Fabric model that emits faulty quads, can still crash the client. The PRD accepts this case (AP-4b): faults in other mods' items are not this mod's responsibility. A player can force another mode with `/ss item`, and an administrator can forbid the item (`disable_items`).

### 4.8 What is not done

- **No culling against neighbouring blocks or slots.** Contents of a stack can be seen between slots.
- **The 64-block distance stays** (PF-102). Contents drawn outside the unit cube (scales up to 20, AP-3) are not drawn when the block's cube is out of view.
- **No code for graphics mods.** Shader mods may draw shadows of `2d` slots and bars with faces missing, since faces are chosen against the camera, not the light (`issues.md`, 1.20.1). This is accepted under QA-7.

## 5. Where the code lives

| Part | Where |
| --- | --- |
| `Appearance`: profile lookup, the override layers and their files (ADR-8 §6), measuring; the package's governing class | core client tree, package `appearance` |
| `StackDrawing`: a Storage or Singles block's drawing, rebuilds, the queue and the frame's share, the face test, trials | the same |
| `FlatArt`: plates and their tints, shared | the same |
| `BarDrawing`: bars' corners, sprites and tints | the same |
| `StackRenderer`, `BarRenderer`: receiving a frame; `ClientCommand`: `/ss item`, `/ss write` | core client tree, package `appearance` |
| the render box (unit cube): `public AABB getRenderBoundingBox()`, one form in every Forge version | core, on the block entity, without `@Override` (PF-103, PF-287; only Forge calls it) |
| resolving an item, drawing a kept item, and drawing a block model | shim `itemrender`: variants A (1.20.1, also 1.21.1), B1 (1.21.4), B2 (1.21.8), C (1.21.11), D (26.1, also 26.3; block models through `BlockModelResolver`, PF-195) |
| capturing plates, measuring, and the trial's output that keeps nothing | shim `capture`: variants 1.20.1, 1.21.1 (also 1.21.4), 1.21.8, 1.21.11, 26.1, 26.3 (vertex writing changes at 1.21.1, `submitItem` at 26.1 and 26.3, PF-194). The 1.20.1 and 1.21.1 variants draw through `itemrender` into a `DrawOutput` of their own around a recording buffer |
| `DrawOutput`: what items and geometry are drawn into (a buffer source, or a submit collector), and writing the mod's own points | shim `drawoutput`: variants 1.20.1, 1.21.1, 1.21.11. `blockentityrenderer` makes it from the frame; the core passes it on; `itemrender` and `capture` draw into it |
| receiving a frame (`render`, or extract and submit) and the camera position | shim `blockentityrenderer` (ADR-1 §7): a superclass that the core's `StackRenderer` and `BarRenderer` extend (ADR-1 §6). On 1.20.1 to 1.21.4, where `render` has no camera position, it is read from the game's camera |
| registering the renderers and reload listeners | loader code |

- **1.20.1's loader differences** (Forge's render passes, item tints, PF-100) are captured by recording what vanilla's draw writes into a buffer source, which includes them with the render type asked for and the tint (PF-258).
- **The sprite image for Bar tints** is read in loader code: `getOriginalImage()` on Forge and NeoForge, an accessor mixin on Fabric (PF-259).
- **Reload listeners** (client): one, registered by each loader, which runs after the model manager (PF-238, PF-244). It reads the override files (ADR-8 §6) and `assets/<ns>/textures/bars/*.json` (AP-7), raises the resource generation, empties flat art, measured profiles, Bar sprites and failure marks.
- **The measured cache** is written, through ADR-8's background thread, when the rebuild queue becomes empty after a rebuild that measured something, and when the player leaves the world.
- `appearance` holds these seven classes and ADR-8 §6's file handling, within DS-5's limit.

**State added to ADR-2 §4's table** (scopes of AR-13):

| State | Held by | Saved? | When it ends |
| --- | --- | --- | --- |
| a block's drawing | the client's copy of the block | no | the copy is removed, or a rebuild replaces it |
| flat art, failure marks, the set of tried stacks | the client, for one resource generation and one client session | no | the next resource reload, or leaving the world |
| profiles, Bar sprites and tints | the client, for one resource generation | profiles in `measured_cache.json` (ADR-8 §6) | the next resource reload |
| the rebuild queue | the client session | no | leaving the world |

The resource generation and profile generation counters are static; the architecture document lists them with the other static state (AR-13).

## 6. Consequences

**Better**
- One method on every version, so a fix is made once.
- Every version has a per-block store.
- The game keeps running after a resource reload or `/ss item` with many stacks in view.
- No item crashes the client through the mod's own calls, in any mode, except in the one case of §4.7, which the PRD accepts.
- An ERR item can be fixed with `/ss item`, as AP-4b says.

**Worse, or needing care**
- **After a resource reload, stack contents appear over a moment** (§4.4).
- **The trial costs one extra draw per distinct stack** in each resource generation.
- **On Forge and NeoForge, contents larger than the block disappear at the edge of the view** (§4.8).

## 7. What writers may add under tier (b)

A different value for the frame's share after measuring. A fifth mode, drawing outside the block-entity renderer, or resolving a model outside a rebuild, a trial or a measurement needs an amendment.

## 8. How it is checked

- **The pass mark (QA-4):** the render scene of `redo/proof-render/`, with the new mod and 0.8.3 on the same machine and settings, on the oldest version of each variant: 1.20.1, 1.21.4, 1.21.8, 1.21.11, 26.1 and 26.3, on Fabric and NeoForge (Forge on 1.20.1). At each of the four sizes the new mod is at least as fast. The kit also logs how long the 32 × 32 floor takes to fill after F3+T.
- **Sodium:** the owner looks at the render scene with Sodium where a build exists (QA-4's compatibility check).
- **In the game, by the owner:** the gallery commands (CO-8) on each variant: each mode, an item that fails (ERR) and its fix by `/ss item`, a compass, a resource reload with many stacks in view, a deposit during that reload.
- **Script:** no model is resolved outside a rebuild, a trial or a measurement.

| PRD | Decided in |
| --- | --- |
| AP-1, AP-4, AP-4a | §4.5, §4.6 |
| AP-2, AP-3, AP-5 | §4.5; ADR-8 §6 |
| AP-4b | §4.7 |
| AP-4c | §4.6 |
| AP-7, BR-1, BR-2 | §4.6 |
| CO-4 to CO-6, CF-9 to CF-11 | §4.4, §5; ADR-8 §6 |

## Appendix. History

- **Accepted** by the owner, 2026-12-17. Reviewed twice (`ADR-7-review-round-1.md`, `-2.md`), with the Librarian's batches 017 and 018 (PF-246 to PF-261); the last small corrections after round 2 were not reviewed again.
- **The owner's answers, 2026-12-17:** rebuilds after a resource reload or `/ss item` are spread over frames, nearest first; one rule on every version, the shape decides `2d`; bars for bricks and ingots are the same size, only the base texture differs (BR-2); faults in other mods' items are not this mod's responsibility, and `/ss item` and `disable_items` are the remedies.
- **On acceptance,** these were changed to match: ADR-1 §7 (shim names), PRD Appendix A (half-transparent `2d` pictures), ADR-2 §4, ADR-8 §6 and §7, PRD AP-4, AP-4b and BR-2.
- **The measurement** behind §3 (`proof-render/`, render scene at 16, 64, 256 and 1,024 stacks): 0.8.3 on 26.3 reached 630, 243, 59 and 15.5 frames per second; on 1.20.1, 367, 106, 28 and 6.9. 0.8.3 on 1.21.1 to 1.21.8 was not measured, and has no per-block store. Resolving models each frame took 0.8.x on 26.1.2 from 120 to 5 frames per second.
- **2026-12-18, ADR-9:** §2, §4.2 and §5 (words, classes and shim names).
- **2026-12-18, wording** corrected from `architecture-review-round-1.md`; no decision changed.
- **2026-12-18, structure amendments** (recorded in ADR-1's history appendix): §5 (`DrawOutput` and the render box).
- **2026-12-18:** made ahistorical; the measured frame rates moved from §3 to this appendix.
- **2026-12-18:** §1 makes 0.8.3's drawing the model for drawing questions this ADR leaves open; its code is read and followed, not copied (owner).
