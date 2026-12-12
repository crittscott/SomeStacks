# Build guide

How the shared build works in this Minecraft 26.1.2 checkout. modkit renders this file and the build files it describes; `dev/mod/orientation-build.md` describes only what Some Stacks adds. The active build files are the truth.

## Who owns which build file

| File | Owner | Holds |
| --- | --- | --- |
| `settings.gradle`, each module's `build.gradle`, `gradle/code-analysis.gradle`, `config/pmd/trial.xml`, the wrapper, each loader's `gradle.properties` | modkit | the shared build |
| `gradle/platform.properties` | modkit | exact versions of Minecraft, the loaders, Java, Gradle plugins and build tools for 26.1.2, and `enabled_platforms` |
| `gradle.properties` | the mod | Gradle settings, the mod's identity and version, and the versions of the mod's own dependencies |
| `mod.gradle` at the root and in each module | the mod | the mod's repositories, dependencies, extra resource-expansion properties, runs, and tasks |

`settings.gradle` loads `gradle/platform.properties`, uses it for plugin versions, and gives its values to every project as properties, so build scripts read `minecraft_version` and `mod_version` alike. Each `build.gradle` ends by applying its directory's `mod.gradle` when one exists. The root `mod.gradle` runs before any module is configured: it may add entries to `sharedModProperties` and repositories to `subprojects`.

## Build shape

The Groovy-DSL build has `common` plus the loaders in `enabled_platforms` (fabric, neoforge). The root applies Architectury Loom and Architectury, mappings, and Java settings to every subproject. Minecraft 26.1.2 is built with Mojang names and no remapping (Loom's no-remap plugin): each loader's Shadow JAR of its own output and the transformed common output is the production artifact, and its plain JAR is classified `dev`. There is no Maven publication or stable public API. Architectury supplies `@ExpectPlatform` and its transformation at build time; Architectury API is not required at runtime.

`common` compiles against Fabric Loader for the Mixin annotations only; common code must not use Fabric Loader API. When common provides `src/main/resources/somestacks.accesswidener`, all modules use it through `loom.accessWidenerPath`; the Forge-family loaders convert it to access-transformer rules for production. Mods without that file do not register widener injection or conversion. For Forge, a mod-owned `forge/src/main/resources/META-INF/accesstransformer.cfg` is authoritative: the build packages it without attempting widener conversion. That transformer must contain the required common access rules as well as any Forge-only rules; the mod owns keeping them synchronized. When no transformer is supplied, Forge converts the common widener into the production JAR.

Each loader module compiles against common through the `common` configuration. Fabric also places it on its runtime and development classpaths and lists common's sources in `loom.mods`; the Forge-family loaders receive common in runs only through their `development<Loader>` configuration, which Architectury's runtime transformer rewrites for `@ExpectPlatform`, and not through `loom.mods`, because a second, untransformed copy would split its packages across two modules. When common provides `somestacks-common.mixins.json`, the Forge-family loaders register it themselves; a mod using common Mixins lists that config in its Fabric metadata.

Every loader calls the root `configureGameTests` helper, which creates a `gametest` source set over the shared assertions under `common/src/gametest`, registers `gametestJavadoc`, and clears the development GameTest world before each GameTest server run. Each loader adds its own wrappers and the `somestacks_gametest` development mod's metadata, and wires the source set into a `runGameTestServer` run; Fabric writes a JUnit-style report to `fabric/build/gametest-report.xml`. A module's `mod.gradle` may set `ext.modGameTestProperties` to a map of extra metadata placeholders; the managed resource task tracks and expands them when processing the GameTest resources.

Loader metadata (`fabric.mod.json`, `META-INF/mods.toml`, `META-INF/neoforge.mods.toml`), `pack.mcmeta`, and Mixin configs are expanded from the root `sharedModProperties` map (mod identity, homepage with source and issue URLs derived from it, Java levels, pack formats) plus each loader's version requirements. Those start at the declared minimums: `fabric_loader_minimum`, `fabric_api_minimum`, `forge_minimum` and `neoforge_minimum`, each defaulting to its build version in `gradle/platform.properties`. A mod that runs on older loader or API versions sets the minimum in `gradle.properties`; the build still compiles against the pinned version, so the mod owns checking that it uses nothing newer. A minimum newer than the build version, or (Forge family) outside its release line, fails configuration. Forge-family ranges end at the next release line. In `fabric.mod.json` the `${fabric_loader_version}` and `${fabric_api_version}` placeholders expand to the minimums. The Forge-family loaders copy common's `pack.mcmeta` into their own resource root, so it is a data pack in development as well as in the JAR. Mixin configs take their Java level from `mixin_java_version` (Forge family) or `java_version` (Fabric).

On Windows, use `gradlew.bat`; `gradlew` is the POSIX launcher. The wrapper selects Gradle; the machine's Java configuration selects its host JVM, which must be Java 21 or newer for google-java-format. The toolchain from `java_version` controls ordinary compilation, Javadoc, and game execution, and sets Fabric's minimum Java. Sources and Javadoc use UTF-8. Every module produces a sources JAR; each loader includes common's main sources.

## Documentation and JARs

Each subproject has a production `javadoc` task, and each loader a `gametestJavadoc` that includes the shared package-private GameTest assertions. Root `generateDocs` synchronizes their HTML into committed `docs/javadoc/<module>/` and `docs/javadoc/<loader>-gametest/` trees. `docs/index.html` is the hand-maintained landing page; `docs/.nojekyll` makes GitHub Pages serve generated files unchanged.

`collectJars` copies enabled loaders' existing production JARs to the shared `../jars` for local launchers. It builds nothing, skips missing files, and keeps other versions. `cleanDev` empties each module's `build/` and `run/`; `clean` empties `build/`. Both keep the directories and their `../dropbox-ignore.ps1` marks.

## Formatting and analysis

The root applies Spotless to every module's Java sources: google-java-format in AOSP style, import reordering, trailing-whitespace trimming, final newlines, and `// spotless:off` / `// spotless:on`. `spotlessApply` rewrites files; `spotlessCheck` is not attached to `check`, so formatting never fails a build.

`-Pquality=compiler` enables javac lint; `-Pquality=errorprone` adds Error Prone defaults; `-Pquality=nullaway` also adds NullAway over `com.github.crittscott.somestacks` with non-null defaults, honoring dependency nullability and checking `@Contract` predicates. Checker modes compile with `errorprone_java_version` and `--release` at `java_version`; checks are advisory, with no `-Werror`; `errorprone_max_warnings` caps diagnostics; unknown modes fail configuration. Compile-only nullability annotations (JSpecify) are declared for every module.

Root `analysisReview` runs the advisory `pmdReview` and `cpdReview` from `gradle/code-analysis.gradle`, outside `check` and `build`. PMD uses `config/pmd/trial.xml` over every source set; reports go to `build/reports/pmd/<module>/<sourceSet>.*`. CPD scans production and test sources separately in exact and approximate passes with `cpd_minimum_tokens`; reports go to `build/reports/cpd/`. Findings never fail the build; tool errors do.

Root `modkitCheck` (`gradle/check.gradle`) compiles every source set through `modkitCompile`, then runs each module's `pmdCheckMain` with `config/pmd/check.xml` over its own production sources and `cpdCheck`, approximate CPD over all production sources at `modkit_check_cpd_tokens` (default 75). Reports go to `build/reports/check/`. `./check.ps1` runs Spotless and the comment reflow, then `modkitCheck` with `-Pquality=nullaway`, then `tools/check.py`, which prints only findings missing from `config/check-baseline.json` after `config/check-exclusions.txt` is applied. Rules at PMD priority 1–2, duplicates and compiler warnings block; priority 3 and lower are advisory. Known compiler warnings stay in the baseline when their unit is not recompiled. The log is `.validation/check/check.log`.

## The runner

`dev/change-workflow.md` defines implementation and focused review; `dev/runner-guide.md` explains `change.ps1` for the owner. `change.ps1` defaults to Status; Begin records scope and the diagnostic baseline, Format runs Spotless and the comment reflow, Ready binds reviewed inputs, Analyze runs `modkitCompile` then `analysisReview` in NullAway mode, Assess records diagnostic decisions, and Finish runs `modkitChecks`, `modkitData`, GameTests, `modkitPackage`, `generateDocs`, and `collectJars`. The runner reads the module list from `gradle/platform.properties` and fingerprints sources, resources, documentation, instructions, tools, tests, and every Gradle input, `mod.gradle` included. `gradlews.ps1` is the owner's plain build.

## Version authorities

`gradle/platform.properties` owns the platform's exact versions; `gradle.properties` owns the mod's; `gradle/wrapper/gradle-wrapper.properties` pins Gradle. Plugin resolution uses Fabric Maven, Architectury Maven, Forge Maven, and the Gradle Plugin Portal; every module declares Maven Central, NeoForge adds NeoForged Maven, and the mod's `mod.gradle` files add their own repositories. There is no version catalog, dependency lock, or dependency verification, so the declared versions are not a lock of every transitive artifact.
