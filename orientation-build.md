<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — build orientation

`build-env/` mirrors the active inputs listed below at their repository-relative paths. Gradle reads the active files. Keep the snapshot synchronized; orientation entries contain only fixed headers and headings. Exclude caches, output, IDE/run state, dependencies, mod sources/resources, GameTest fixtures, manifests, and release notes. The wrapper JAR is the sole binary.

## Snapshot contents

Each copy sits at `build-env/` followed by its active path.

| Kind | Active paths |
| --- | --- |
| Gradle build | `settings.gradle`, `build.gradle`, `gradle.properties`, `gradle/code-analysis.gradle`, `common/build.gradle`, `fabric/build.gradle`, `fabric/gradle.properties`, `forge/build.gradle`, `forge/gradle.properties` |
| Gradle wrapper | `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.properties`, `gradle/wrapper/gradle-wrapper.jar` |
| Agent instructions | `CLAUDE.md`, `AGENTS.md`, `code-review.md`, `code-conventions.md`, `code-review-decisions.md`, `platform-notes.md` |
| Analysis rules | `config/pmd/trial.xml` |
| Build runner | `change.ps1`, `gradlews.ps1`, `tools/validation.ps1`, `tests/validation-runner.tests.ps1`, `.claude/skills/change/SKILL.md`, `change-workflow.md`, `runner-guide.md`, `.copier-answers.yml` |
| Git settings | `.gitignore`, `.gitattributes` |
| Orientation outlines | `orientation-player.md`, `orientation-code.md`, `orientation-build.md` |

## Build shape

The project is a Groovy-DSL Gradle build with `common`, `fabric`, and `forge` subprojects; `settings.gradle` includes the loaders listed in `enabled_platforms`. The root build applies Architectury Loom and the Architectury plugin to each subproject and establishes shared Minecraft mappings and Java settings. The build declares no Maven publication; the modules expose no stable public API and nothing consumes them through Maven. `common` is transformed for Fabric and Forge; each loader module bundles its transformed common output with Shadow and then remaps the resulting production JAR. Every module declares `withSourcesJar()`; each loader's `sourcesJar` also includes common's main source files directly, because the production JAR bundles common. Every artifact's base name carries the loader and Minecraft version, `somestacks-<loader>-<minecraft>`. Architectury is build-time only; no loader depends on Architectury API at runtime.

`common` has no resource expansion. Each loader expands its own metadata (`fabric.mod.json`, `META-INF/mods.toml`) from the root `sharedModProperties` (including the homepage and derived source and issue-tracker URLs) plus its loader-specific ranges, and expands its GameTest mod's metadata separately.

Fabric uses Loom's current Mixin remapping path without the legacy annotation processor. Forge uses its loader-specific Loom setup.

The common module declares Fabric Loader as compile-only to resolve Minecraft's environment annotations; it is not bundled or added as a runtime requirement for Forge.

Each loader module compiles against common through the `common` configuration. Fabric also places it on its runtime and development classpaths; Forge runs receive common only through their `loom.mods` source sets, because a second copy would split its packages across two modules. Fabric declares three optional claim integrations as compile-only dependencies: FTB Chunks and Open Parties and Claims through `modCompileOnly`, and Common Protection API through non-transitive `modCompileOnly`; `-PwithCommonProtectionApi=true` adds Common Protection API to development runtime through `modRuntimeOnly`. Fabric metadata suggests all three without requiring or bundling them. Fabric placement consults each installed integration (`CommonProtectionQueries`, `FtbChunksProtection`, `OpacProtection`) before placing a block; neighboring-stack deposits also consult Fabric block-use callbacks.

Both loaders call `configureGameTests` for shared scenarios in `common/src/gametest/java`, generated resources, and `gametestJavadoc`. `generateGameTestStructures` decodes `common/src/gametest/fixtures/somestacks_empty.nbt.b64` into generated `data/somestacks/structures/`. Each loader registers `somestacks_gametest`, `runClientGameTests`, and `runGameTestServer`. The client smoke command `/ssclienttest` checks main/off-hand block use while aimed at a stack with Shift and the Stack Modifier released. Forge enables the `somestacks` namespace. Fabric sets its GameTest/report properties and clears its disposable world before each run. Its build serializes holder entrypoints, selecting absence checks by default or provider checks with `-PwithCommonProtectionApi=true`.

On Windows, `gradlew.bat` is the normal entry point; `gradlew` is the POSIX launcher. The wrapper selects the Gradle distribution, while the launcher selects its host JVM from the machine's Java configuration. Use Java 21 or newer for the Gradle host JVM, because google-java-format runs in it, including IntelliJ's Gradle JVM setting, and select the Gradle wrapper in IntelliJ. The root build declares a Java 17 toolchain, which Gradle applies by convention to compilation, Javadoc, and Gradle-launched Java executions; that toolchain does not select the host JVM.

Each subproject has the Java plugin's standard production-source `javadoc` task. The root `generateDocs` task derives its loader list from `enabled_platforms`, depends on every module's `javadoc` and each loader's `gametestJavadoc`, and synchronizes their HTML output into the committed `docs/javadoc/<module>/` and `docs/javadoc/<loader>-gametest/` trees; separate sections are required because loader modules contain classes with overlapping fully qualified names. Generated documentation is intentionally excluded from `build-env/`. The build does not produce Javadoc JARs.

The root `collectJars` task copies each enabled loader's already-built production jar (`<archivesName>-<version>.jar` in its `build/libs`, not the dev-shadow or sources jars) into `../jars`, the directory shared by all version checkouts, for installing into a local launcher. It builds nothing and skips jars that have not been built; it overwrites same-named jars and leaves other versions' jars alone.

The root project applies Spotless to the Java sources under `common/src`, `fabric/src`, and `forge/src`, every source set included. It formats code and javadoc with google-java-format in AOSP style (4-space indent), reorders imports, trims trailing whitespace, ends files with a newline, and honors `// spotless:off` / `// spotless:on`. `spotlessApply` rewrites the files; `spotlessCheck` reports unformatted files but is not attached to `check`, so formatting never fails a build.

`clean` empties `build/`; root `cleanDev` empties every project's `build/` and `run/`, deleting worlds, logs, and configs. Both retain the directories and Dropbox marks set by `../dropbox-ignore.ps1`. `../cleandevs.ps1` runs the release checkouts listed in the workspace's Copier answers.

Analysis covers all source sets. `-Pquality=compiler` enables javac lint on Java 17; `-Pquality=errorprone` adds Error Prone defaults; `-Pquality=nullaway` also adds NullAway. Checker modes use JDK 21 with `--release 17`; ordinary builds and game runs use Java 17. Checks are advisory, with no `-Werror` or rewriting. Local exceptions follow `code-conventions.md`; unknown modes fail configuration.

Checker modes add Error Prone's processor and compile-only contracts; NullAway mode adds its processor. Existing loader-specific Mixin configuration is retained; tests are marked as test code. Mode changes invalidate compilation; `errorprone_max_warnings` caps diagnostics. Checker dependencies are not bundled.

NullAway checks `com.github.crittscott.somestacks` with non-null defaults and existing `javax.annotation.Nullable`. It honors dependency nullability and verifies JetBrains predicate `@Contract` annotations with `CheckContracts`; unannotated APIs remain optimistic. JSpecify mode is off.

Root `analysisReview` runs standalone advisory `pmdReview`/`cpdReview` from `gradle/code-analysis.gradle`, outside `check`/`build`. PMD uses Gradle's `Pmd` task, `config/pmd/trial.xml`, each source set's compile classpath/output, and Java 17; dependencies may compile, but no game launches. Shared GameTests retain each loader context. HTML/XML and count/timing/source summaries go to `build/reports/pmd/<module>/<sourceSet>.*`; empty sets skip. Seven rules use default metric thresholds. Findings are advisory; XML processing/configuration errors fail. Type-resolution diagnostics remain in the log.

CPD scans physical module `src/main/java` files once, separately from `src/test/java`/`src/gametest/java`. Exact and approximate passes use `cpd_minimum_tokens`; approximate ignores identifiers/literals. Java 17 runs CPD without compilation. XML/text reports with counts, timing, options, and sources go to `build/reports/cpd/<production|tests>-<exact|approximate>.*`. Findings do not fail; tool errors do. Explicit reviews rerun. Tool dependencies stay in analysis-only configurations.

`change-workflow.md` defines autonomous batched implementation and focused review in 1.20.1. These runner files and `change-workflow.md` come from the modkit template named in `.copier-answers.yml`; change them there. `gradlews.ps1` is the owner's plain build. `change.ps1` defaults to Status; Begin records scope/ownership and the diagnostic baseline Assess merges, Format runs Spotless and comment reflow, Ready binds formatted reviewed inputs, Analyze runs `build compileGametestJava` then `analysisReview`, listing new diagnostics, Assess records diagnostic decisions, and Finish runs GameTests, docs and jars. All stages use NullAway mode, stop at failure, and keep full logs with bounded console summaries. Retries require reasons; clean is explicit. `tools/validation.ps1` owns fingerprints (`Get-ValidationSnapshot`), diagnostic extraction (`Get-ValidationDiagnostics`) and sequencing (`Invoke-ValidationStages`). Receipts/history live in ignored `.validation/`; source edits invalidate review and verification. Finish reuses stages passed since the last Analyze. The runner's fixture suite uses fake Gradle. The owner play-tests in-game.


## Exact build versions

| Component | Exact version or coordinate | Build role |
| --- | --- | --- |
| Gradle | `9.5.1` (`gradle-9.5.1-bin.zip`) | Wrapper-selected build engine |
| Architectury Loom | `1.17.493` | Minecraft development, mappings, runs, transforms, and remapping |
| Architectury Gradle plugin | `3.5.170` | Common/Fabric/Forge project organization |
| GradleUp Shadow plugin | `9.4.3` | Bundles transformed common output into loader JARs |
| Error Prone Gradle plugin | `5.2.0` | Optional compiler integration |
| Error Prone core and annotations | `2.53.0` | Default analysis checks and compile-only library contracts |
| NullAway | `0.14.4` | Optional nullability checker on the processor path |
| PMD and CPD | `7.24.0` | Advisory analysis tools; CPD starts at `100` tokens |
| Error Prone compiler level | `21`, `--release 17` | Analysis compilation only; Minecraft runs on Java 17 |
| Java toolchain level | `17` | Compilation, Javadoc, and Java execution |
| Minecraft | `1.20.1` | Compile and runtime target |
| Mojang mappings | Official mappings for `1.20.1` | Base mapping layer; no separate mapping version is declared |
| Parchment mappings | `org.parchmentmc.data:parchment-1.20.1:2023.09.03@zip` | Layer over the official mappings |
| Forge | `net.minecraftforge:forge:1.20.1-47.4.10` | Exact Forge compile and development-run baseline |
| Fabric Loader | `net.fabricmc:fabric-loader:0.19.3` | Fabric loader dependency |
| Fabric API | `net.fabricmc.fabric-api:fabric-api:0.92.7+1.20.1` | Fabric runtime and development API |
| FTB Chunks | `dev.ftb.mods:ftb-chunks-fabric:2001.3.8` | Optional Fabric claim API; compile-only |
| Open Parties and Claims | `maven.modrinth:open-parties-and-claims:fabric-1.20.1-0.29.2` | Optional Fabric claim API; compile-only |
| Common Protection API | `eu.pb4:common-protection-api:1.0.0` | Optional Fabric protection-query API; development runtime only with `-PwithCommonProtectionApi=true` |
| NightConfig core and TOML | `com.electronwill.night-config:core:3.6.7`, `com.electronwill.night-config:toml:3.6.7` | Fabric only; bundled and relocated |
| JSR 305 annotations | `com.google.code.findbugs:jsr305:3.0.2` | Compile-only nullability annotations, declared once for every module |
| Spotless Gradle plugin | `8.12.0` | Runs the source formatter |
| google-java-format | `2.0.0`, AOSP style | Java source and javadoc formatting; runs in the Gradle host JVM |

JDK vendors and patch releases are not pinned; Gradle core plugins use the wrapper-selected Gradle version.

## Artifact and runtime version declarations

These values do not select build tools, but they are versioned inputs consumed by resource expansion and are relevant when reproducing the produced artifacts.

| Subject | Declaration |
| --- | --- |
| Some Stacks artifact | `0.8.3` |
| Fabric and Forge GameTest support mods | the Some Stacks artifact version |
| Minecraft compatibility | exactly `1.20.1`; Forge syntax `[1.20.1]`, Fabric syntax `1.20.1` |
| Forge compatibility | `[47.4.10,48)` |
| Forge JavaFML loader compatibility | `[47,48)` |
| Fabric Loader compatibility | `>=0.19.3` |
| Java compatibility (Fabric metadata) | `>=17` |
| Common Protection API suggested version | `>=1.0.0`; compilation uses `1.0.0` |
| FTB Chunks and Open Parties and Claims suggested versions | any (`*`) |
| Fabric API runtime declaration | `>=0.92.7+1.20.1`; compilation uses `0.92.7+1.20.1` |

## Resolution and version authorities

`gradle.properties` owns the target, dependency, plugin, analysis-tool, formatter, and mod versions, Java levels, warning cap, and CPD token threshold. `settings.gradle` resolves plugin versions through `pluginManagement`; `gradle/wrapper/gradle-wrapper.properties` pins Gradle itself. The loader scripts consume the root properties rather than restating dependency versions.

Plugin repositories are Fabric, Architectury, Forge, and the Gradle Plugin Portal. Modules use Parchment Maven; Fabric adds FTB, group-restricted Modrinth, Nucleoid, and Maven Central. Analysis tools use Maven Central. Loom supplies Minecraft repositories. There are no dependency locks, verification metadata, version catalog, exact JDK pin, or wrapper checksum; transitive artifacts are not locked.

Fabric bundles NightConfig core and TOML 3.6.7 in its Shadow artifact and relocates their packages under Some Stacks. Only Fabric code uses NightConfig; Forge's server config goes through `ForgeConfigSpec`. No additional config mod is required.
