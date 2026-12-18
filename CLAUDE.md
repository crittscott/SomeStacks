This directory is the source tree of Some Stacks: one tree for every Minecraft version and loader, on the branch `universal` (ADR-1 §8). Its planning documents are in `docs/`; `docs/README.md` lists them in order of precedence. `docs/PRD-final.md` says what the mod does, and `docs/principles.md` says how decisions are made and which rules the design must obey. Read the parts of `docs/principles.md` and `docs/process.md` that govern your task before you start it.

# Ground rules

- Git stays with the owner, as in the root `CLAUDE.md`. Do not run git or gh.
- Do not read or copy the 0.8.x checkouts (the version directories beside this one) or modkit. 0.8.x's behavior is in the PRD. The one exception is drawing: 0.8.3's drawing code is read and followed, not copied, as `docs/adr/ADR-7-rendering.md` §1 says.
- Review records, `PRD-original.md` (0.8.x as built) and other history are kept in `../redo-records/`. Do not read them unless the owner asks.
- Agents decide programming questions and record them as the documents say (principles GV-5). Ask the owner only about tier (a) matters, behavior the documents do not decide (principles GV-6), and Git.
- At most two agents run at once, the Librarian included. Each agent's model, tool calls and tokens are logged in `../token-usage-notes.md`.

# Building

Agents may run any Gradle task in this tree's builds (`version/<version>/`), except tasks that open a game window, which the owner runs. On a file-lock failure, stop and ask the owner whether Dropbox sync is off before retrying.

**The runner.** `build.py`, run from `universal/`, is the one command that checks and builds the tree:

```powershell
Set-Location D:\Dropbox\Vault\code\minecraft\intellijprojects\SomeStacks\universal; python build.py                 # all ten versions
Set-Location D:\Dropbox\Vault\code\minecraft\intellijprojects\SomeStacks\universal; python build.py 1.20.1 26.3     # only these
```

- Stage 1 runs `scripts/check.py` (exit code 0 means it passed). If it fails, the runner stops unless given `--keep-going`; `--skip-checks` leaves stage 1 out.
- Stage 2 runs `gradlew build` in each version named, one after another. `build` compiles, runs the resource check and makes the jars. `--task <task>` runs another task instead, such as `check` or `compileJava`. `--jars` lists the jars of each version that passed.
- For a version that fails it prints only the first errors (compiler errors, `resource check:` lines, or Gradle's own summary) and keeps the whole log in `version/<version>/build/runner.log`. Exit code 2 means a file was locked: stop and ask the owner about Dropbox sync.

**Dropbox and cleaning.** `dropbox-ignore.ps1` marks each version's `.gradle/`, `build/` and `run/` directories as ignored by Dropbox (rerun it after a Gradle `clean` or a new version). `cleandevs.ps1` empties `build/` and `run/` without removing them, so the marks stay. The owner runs these; agents do not.

**One version by hand.** Each `version/<version>/` is its own Gradle build; open one in the editor to work on it. `gradlew.bat build` there does what the runner does for that version; `gradlew.bat showVariants` lists the variant of each shim that version builds; `gradlew.bat :<loader>:checkResources` runs the resource check alone.

**Where the build logic is.**
- `gradle/shared.properties`: the mod's id, name, version, license and other values that are the same for every version, and the plugin versions.
- `version/<version>/gradle.properties`: that version's numbers (Minecraft, loaders, Java, pack format, loader and library versions). The directory's name must equal `minecraft_version`.
- `gradle/variants.gradle`: the variant rule of ADR-1 §6. A directory under `shim/` or `loader/<loader>/shim/` that has a `shared/` directory or directories named for versions is a shim; each build takes its `shared/` and its newest variant not later than the build's version, nothing if every variant is later, and `shared/` alone if there are no variants. Other directories under a shim root are searched for shims in the same way, so `shim/client/<concept>/` and `loader/fabric/shim/protection/<claim mod>/` also work.
- `gradle/resources.gradle`: the resource check of ADR-1 §8, a task in every loader module's `check`. Its tables list the data and asset directories each version reads; a directory not in them fails the check and is added there. Its `ownFormatDirectories` and `ownFormatCheck` are where stage 4 adds the check of the mod's own formats.
- The metadata templates (`loader/fabric/resources/fabric.mod.json`, `loader/forge/resources/META-INF/mods.toml`, `loader/neoforge/resources/META-INF/neoforge.mods.toml`, and `core/resources/pack.mcmeta`) are filled from these properties when resources are processed.
- Finished jars: `version/<version>/<loader>/build/libs/somestacks-<loader>-<version>-<mod version>.jar`. Files ending in `-dev` or `-dev-shadow` are steps on the way to it.

# Writing

Write documents in literal, plain words. Use no metaphors and no invented phrases: say "each fix is copied to every branch", not "hand-carrying is the cost". Define a term in a glossary before using it (owner, 2026-12-15).

# Platform source (principles GV-7, GV-8, GV-9)

Platform source means the source of Minecraft, the loaders (Forge, NeoForge, Fabric), Fabric API, and the integrated claim and protection mods. Graphics mods such as Sodium are not studied (GV-7).

- **Only the Librarian reads platform source.** The Librarian is the agent briefed to answer platform questions. Every other agent reads the survey in `docs/survey/`, and does not open, search or read platform source or jars.
  - The one exception is review. A reviewer may read the lines a survey entry cites, to check it, and searches no further.
- **Asking.** Before starting work, an agent reads its plan, lists every platform question the plan raises, and checks `docs/survey/INDEX.md`. It sends the unanswered ones to the Librarian in one batch. A question found during work stops only the work that depends on it.
- **The Librarian's sources.** Each release version's sources live in `../../SomeGooglyEyes/othersource/platform-<version>/`, listed in that directory's `SOURCES.md` (jar name, version, and what it holds). The 1.20.1 directory shows the layout.
  - The Librarian may find source jars (including the decompiled Minecraft sources the build tools leave in Gradle and Loom caches), open them and extract them into that directory. This overrides the no-jar rules in the version checkouts' `CLAUDE.md` files and in agent memory, for the Librarian only, and for this purpose only.
  - Where a version's sources do not exist yet, the Librarian generates them by running a source-generation Gradle task, in this tree's build for that version or in that version's checkout, one at a time. In a version checkout, the exception in the root `CLAUDE.md` ("Git and Gradle") sets the limits: no other Gradle task, and no edit to any file there. If the sources cannot be produced, it reports what is missing and why. On a file-lock failure it stops and asks whether Dropbox sync is off before retrying.
- **The Librarian's answers.** The Librarian reports what the platform does, with citations, never what the mod should do. Each answer is a survey entry, in the format `docs/survey/INDEX.md` gives, entered before the answer is returned. A question already in the index is answered from the entry.
- **Version comparison** follows GV-7: read a fact in full on the oldest version it applies to, then compare the cited files on each later version and re-read only where they differ. Comparisons are only between sources that use the same names.
