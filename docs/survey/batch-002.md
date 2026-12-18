# Batch 002: what a shared core could rely on (for ADR-1)

Asked by the coordinating session, 2026-12-15. ADR-1 decides whether one core source can be shared by all ten Minecraft versions, and whether it may import Minecraft classes. These questions ask which Minecraft names and signatures are the same everywhere.

Scope list: the Minecraft classes and members used by today's non-client main code. Take them by script from `1.21.1/common/src/main/java` and `26.3/common/src/main/java` (leave out packages and classes that are client-only or rendering). Reading the mod's own code is fine; change nothing there.

C1. For each class on the scope list: in which versions does it exist under the same full name, where was it renamed or moved, and where was it added or removed?

C2. For each method, field and constructor on the scope list: is the same call valid source in all ten versions? Group the results:
  - (a) valid everywhere from 1.20.1 to 26.3;
  - (b) valid from 1.21.1 to 26.3 but not in 1.20.1;
  - (c) renamed only (same parameters and meaning), with the version of the rename;
  - (d) changed shape (parameters, return type, replaced by something else), with the version.
  Count each group, and name every member in (c) and (d).

C3. The same for methods a block, block entity or item-related class *overrides* (the callbacks the mod receives): `updateShape`, `useItemOn`/`use`, `onRemove` and its successors, shape and light queries, save and load, update packets. Cite existing entries where they already answer.

C4. What does 1.20.1 lack that the others share? In particular: item data as NBT against data components (equality, copying, saving a stack), registry access in save and load, resource-location construction.

C5. Between 26.1, 26.1.1 and 26.1.2: what differs in vanilla Minecraft's code at all, and in the parts of Fabric API and NeoForge the survey covers? Would the same source, and the same compiled class files as far as source shows, work on all three? Say what the source cannot settle.

C6. Do Forge and NeoForge change the source-level signature of any scope-list member in their patched Minecraft, so that shared source that compiles against vanilla would not compile against them?
