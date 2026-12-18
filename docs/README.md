# Some Stacks — planning documents and their inputs

The planning documents, in order of precedence (principles GV-1, §8):

1. `PRD-final.md` — what the mod does: stack types, controls, depositing, extracting, automation, configuration, protection, commands, presentation and networking. Its glossary defines "0.8.x", the released mod.
2. `principles.md` — quality attributes and design principles: how decisions are made, structure, vocabulary, architecture rules, documentation, review, and the document set with its inputs.
3. `adr/` — decision records, one subject each:
   - `ADR-1-version-strategy.md`: one shared core, version shims, rendering families, the repository, builds and releases, and the source tree's own tooling.
   - `ADR-2-pile-and-operations.md`: where contents are held, how they change, and the publish step that updates the world.
   - `ADR-3-protection-and-actors.md`: who an action is done for, and how claims and protection are respected.
   - `ADR-4-clicks.md`: how a right-click becomes a deposit, a placement, an extraction or another gesture.
   - `ADR-5-client-and-server.md`: what the player's game and the server tell each other, and the protocol version.
   - `ADR-6-saving.md`: how stacks are saved, how worlds of 0.8.x load, what happens to items that can't be read, and the release notes.
   - `ADR-7-rendering.md`: drawing stacks on the client.
   - `ADR-8-configuration.md`: the server's settings file, reading, saving and reloading it, and the player's own files.
   - `ADR-9-blocks-commands-and-structure.md`: packages and dependencies, who holds scoped state, shim names, registration, the commands and galleries, the sample check, and how stack blocks answer the game's own rules.
4. `architecture.md` — the structure the ADRs decided: the package tree, allowed dependencies, vocabulary, thread points, static state, PRD trace, the AR-18 contract, per-version call lists and the tier-(b) register.
5. `process.md` — the stages in which the code is written: stage 0 the `universal/` source tree and its build, stage 1 the class tree as stubs, stage 2 methods and data per subsystem, stage 3 probe mods, stage 4 writing; the owner reads the output at every review point.

Each document ends with an appendix, "History", that names its review files. Those files are kept outside the source tree, in `redo-records/` in the SomeStacks directory (ADR reviews in `redo-records/adr/`), with `PRD-original.md` (0.8.x as built) and `architecture-gaps-old.md`. They are history: do not read them unless the owner asks.

Inputs (evidence the documents cite; they decide nothing):

- `survey/` — the platform survey: `INDEX.md` lists the `PF-` entries; `sources.md` lists the platform sources.
- `redo/failure-analysis.md` in the SomeStacks directory — the causes of 0.8.x's defects, which the principles' rules prevent. Evidence ledgers in `redo/failure-analysis/`.
- `adr/ADR-6-old-formats.md`, `adr/ADR-7-old-rendering.md`, `adr/ADR-8-old-config.md` — how 0.8.x saves, draws and reads its settings.
- `redo/proof-adr-1/` — the throwaway proof build of ADR-1's source layout.
- `redo/proof-render/` — the throwaway kit for the rendering measurement (`RUN.md`).

`../CLAUDE.md` holds the agent rules for the source tree: building, writing, and platform source. `redo/CLAUDE.md` holds the rules for the proofs and probes.
