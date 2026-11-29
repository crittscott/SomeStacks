<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — build orientation

`build-env/` mirrors the active inputs listed below at their repository-relative paths. Gradle reads the active files. Keep the snapshot synchronized; orientation entries contain only fixed headers and headings. Exclude caches, output, IDE/run state, dependencies, mod sources/resources, GameTest fixtures, manifests, and release notes. The wrapper JAR is the sole binary.

## Snapshot contents

Each copy sits at `build-env/` followed by its active path.

| Kind | Active paths |
| --- | --- |
| Gradle build | `settings.gradle`, `build.gradle`, `gradle.properties`, `gradle/code-analysis.gradle`, `common/build.gradle`, `fabric/build.gradle`, `fabric/gradle.properties`, `neoforge/build.gradle`, `neoforge/gradle.properties` |
| Gradle wrapper | `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.properties`, `gradle/wrapper/gradle-wrapper.jar` |
| Agent instructions | `CLAUDE.md`, `AGENTS.md`, `code-review.md`, `code-conventions.md`, `code-review-decisions.md`, `platform-notes.md` |
| Analysis rules | `config/pmd/trial.xml` |
| Build runner | `change.ps1`, `gradlews.ps1`, `tools/validation.ps1`, `tests/validation-runner.tests.ps1`, `.claude/skills/change/SKILL.md`, `change-workflow.md`, `runner-guide.md`, `.copier-answers.yml` |
| Git settings | `.gitignore`, `.gitattributes` |
| Orientation outlines | `orientation-player.md`, `orientation-code.md`, `orientation-build.md` |

## Build shape

The project is a Groovy-DSL Gradle build with `common`, `fabric`, and `neoforge` subprojects; `settings.gradle` includes the loaders listed in `enabled_platforms`. The root build applies Architectury Loom's no-remap plugin (`dev.architectury.loom-no-remap`) and the Architectury plugin to each subproject and establishes the shared Minecraft dependency and Java settings. Minecraft 26.1.2 is not obfuscated, so the build declares no mappings and performs no remapping; sources compile directly against Mojang's names. The build declares no Maven publication; the modules expose no stable public API and nothing consumes them through Maven. `common` is transformed for Fabric and NeoForge; each loader module bundles its transformed common output with Shadow, and the shadow JAR (no classifier) is the production artifact, while the plain `jar` task's output carries the `dev` classifier. Each loader's sources JAR also includes common's main source files directly into itself, so its sources match the bundled production classes. Every artifact's base name carries the loader and Minecraft version, `somestacks-<loader>-<minecraft>`. Architectury is build-time only; no loader depends on Architectury API at runtime. Fabric declares and includes Common Protection API through Loom's native nested-library configuration for provider-based destination authorization; `loom.nestJars` also attaches those libraries to the production Shadow task.

`common` has no resource expansion. Each loader expands its own metadata (`fabric.mod.json`, `META-INF/neoforge.mods.toml`) from the root `sharedModProperties` (including the homepage and derived source and issue-tracker URLs) plus its loader-specific ranges, and expands its GameTest mod's metadata separately.

The common module declares Fabric Loader as compile-only to resolve Minecraft's environment annotations; it is not bundled or added as a runtime requirement for NeoForge.

Each loader module compiles against common through the `common` configuration, which depends on the plain `:common` project. Fabric also places it on its runtime and development classpaths; NeoForge runs receive common only through their `loom.mods` source sets, because a second copy would split its packages across two modules.

Fabric and NeoForge each call the root `configureGameTests` helper, which creates a `gametest` source set over the shared scenarios in `common/src/gametest/java`, registers `generateGameTestStructures` to decode the checked-in `common/src/gametest/fixtures/somestacks_empty.nbt.b64` into the source set's generated resources, and registers `gametestJavadoc`. Each loader maps that source set to a separate `somestacks_gametest` development mod and provides `runClientGameTests` for the local `/ssclienttest` callback smoke command. The same source set is wired into a `runGameTestServer` run: NeoForge uses its native GameTest server launch template and sets `neoforge.enableGameTest` in both test runs; Fabric passes `-Dfabric-api.gametest` with a report file and clears its development GameTest world before each run. Fabric uses its own `GameTest` annotation on ordinary entrypoint objects listed in its GameTest metadata. NeoForge registers `Consumer<GameTestHelper>` functions through its native `DeferredRegister` API, with checked-in `data/somestacks/test_instance` JSON files supplying each function's structure, environment, and timeout. The shared empty structure keeps its `somestacks:somestacks_empty` identifier and the tests use `minecraft:default`, except the gallery-budget test, which uses the empty `somestacks_gametest:gallery_budget` environment so it runs in its own batch. The shared GameTest resources also carry the `somestacks_gametest:placed_storage_stack` advancement fixture. The common pack, which carries both assets and data, and the NeoForge GameTest pack declare `min_format`/`max_format` `[101, 1]`, the 26.1.2 data-pack format 101.1; third-party resource packs for this target use format 84. Fabric packages its test data through the development mod, with no separate test pack declaration.

On Windows, `gradlew.bat` is the normal entry point; `gradlew` is the POSIX launcher. The wrapper selects the Gradle distribution, while the launcher selects its host JVM from the machine's Java configuration. Use Java 25 for the Gradle host JVM, including IntelliJ's Gradle JVM setting, and select the Gradle wrapper in IntelliJ. The root build declares a Java 25 toolchain, which Gradle applies by convention to compilation, Javadoc, and Gradle-launched Java executions; that toolchain does not select the host JVM.

Each subproject has the Java plugin's standard production-source `javadoc` task. The root `generateDocs` task derives its loader list from `enabled_platforms`, depends on every module's `javadoc` and each loader's `gametestJavadoc`, and synchronizes their HTML output into the committed `docs/javadoc/<module>/` and `docs/javadoc/<loader>-gametest/` trees; separate sections are required because loader modules contain classes with overlapping fully qualified names. Generated documentation is intentionally excluded from `build-env/`. The build does not produce Javadoc JARs.

The root `collectJars` task copies each enabled loader's already-built production jar (`<archivesName>-<version>.jar` in its `build/libs`, not the dev or sources jars) into `../jars`, the directory shared by all version checkouts, for installing into a local launcher. It builds nothing and skips jars that have not been built; it overwrites same-named jars and leaves other versions' jars alone.

The root project applies Spotless to the Java sources under `common/src`, `fabric/src`, and `neoforge/src`, every source set included. It formats code and javadoc with google-java-format in AOSP style (4-space indent), reorders imports, trims trailing whitespace, ends files with a newline, and honors `// spotless:off` / `// spotless:on`. `spotlessApply` rewrites the files; `spotlessCheck` reports unformatted files but is not attached to `check`, so formatting never fails a build.

`clean` empties `build/`; root `cleanDev` empties every project's `build/` and `run/`, deleting worlds, logs, and configs. Both retain the directories and Dropbox marks set by `../dropbox-ignore.ps1`. `../cleandevs.ps1` runs the release checkouts listed in the workspace's Copier answers.

Analysis covers all source sets. `-Pquality=compiler` enables javac lint; `errorprone` adds Error Prone; `nullaway` also checks `com.github.crittscott.somestacks` with non-null defaults, existing `javax.annotation.Nullable`, restrictive dependency annotations and checked JetBrains predicate contracts. Analysis compilation uses JDK 25 and `--release 25`; ordinary builds and game runs use Java 25. Findings remain warnings, rewriting is off, and checker dependencies are not bundled. Mode changes invalidate compilation; unknown modes fail configuration.

Root `analysisReview` runs advisory `pmdReview` and `cpdReview` from `gradle/code-analysis.gradle`, outside `check` and `build`. PMD analyzes every source set with its classpath, shared GameTests in each loader context, seven rules in `config/pmd/trial.xml`, and default metric thresholds. It may compile dependencies but launches no game. HTML/XML and count/timing/source summaries go to `build/reports/pmd/<module>/<sourceSet>.*`. CPD scans physical production and test/GameTest sources separately, once each, in exact and identifier/literal-ignoring passes; reports go to `build/reports/cpd/`. Both use Java 25 and rerun on explicit review. Findings are advisory; tool, processing and configuration errors fail.

The modkit v7 template recorded in `.copier-answers.yml` owns the runner, workflow, fixture tests and `/change` skill; change them in modkit. `change-workflow.md` governs implementation in this checkout. `change.ps1` defaults to Status; Begin records scope, ownership and initial inputs; Format runs Spotless and comment reflow; Ready binds the source review; Analyze runs `build compileGametestJava` then `analysisReview`; Assess records diagnostic decisions and merges the scoped baseline; Finish runs GameTests, docs and jar collection. Validation uses NullAway mode, stops at stage failure, and retains full logs with bounded summaries under ignored `.validation/`. Input edits invalidate receipts; retries need reasons. Runner fixtures use fake Gradle. `gradlews.ps1` is the owner's plain build; the owner play-tests in MultiMC.

## Exact build versions

| Component | Exact version or coordinate | Build role |
| --- | --- | --- |
| Gradle | `9.5.1` (`gradle-9.5.1-bin.zip`) | Wrapper-selected build engine |
| Architectury Loom (no-remap) | `1.17.493` | Minecraft development, runs, and platform transforms without remapping |
| Architectury Gradle plugin | `3.5.170` | Common/Fabric/NeoForge project organization |
| GradleUp Shadow plugin | `9.4.3` | Bundles transformed common output into loader JARs |
| Error Prone Gradle plugin | `5.2.0` | Optional compiler integration |
| Error Prone core and annotations | `2.53.0` | Advisory compiler checks and compile-only contracts |
| NullAway | `0.14.4` | Optional nullability checker |
| PMD and CPD | `7.24.0` | Advisory analysis; CPD starts at `100` tokens |
| Analysis compiler level | `25`, `--release 25` | Compiler analysis only |
| Java toolchain level | `25` | Compilation, Javadoc, and Java execution |
| Minecraft | `com.mojang:minecraft:26.1.2` | Compile and runtime target; unobfuscated, no mappings |
| NeoForge | `net.neoforged:neoforge:26.1.2.109` | Exact NeoForge compile and development-run baseline |
| Fabric Loader | `net.fabricmc:fabric-loader:0.19.5` | Fabric loader dependency |
| Fabric API | `net.fabricmc.fabric-api:fabric-api:0.145.4+26.1.2` | Fabric runtime and development API |
| Common Protection API | `eu.pb4:common-protection-api:2.0.0` | Fabric compile/runtime dependency, included library |
| NightConfig core and TOML | `com.electronwill.night-config:core:3.6.7`, `com.electronwill.night-config:toml:3.6.7` | Common compile-only; Fabric bundles and relocates |
| JSR 305 annotations | `com.google.code.findbugs:jsr305:3.0.2` | Compile-only nullability annotations, declared once for every module |
| Spotless Gradle plugin | `8.12.0` | Runs the source formatter |
| google-java-format | `2.0.0`, AOSP style | Java source and javadoc formatting; runs in the Gradle host JVM |

The Java setting is exact only at the language/toolchain-major level. The repository does not pin a JDK vendor, distribution, or patch release, and it does not pin the host JVM that runs Gradle. Gradle core plugins such as `base` and `java` use Gradle `9.5.1` and therefore have no separate declared version.

Published version references: [NeoForge Maven metadata](https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml) and [Fabric API Maven metadata](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml). Artifact publication does not establish successful Gradle resolution or runtime compatibility.

## Artifact and runtime version declarations

These values do not select build tools, but they are versioned inputs consumed by resource expansion and are relevant when reproducing the produced artifacts.

| Subject | Declaration |
| --- | --- |
| Some Stacks artifact | `0.8.3` |
| Fabric and NeoForge GameTest support mods | the Some Stacks artifact version |
| Minecraft compatibility | exactly `26.1.2`; NeoForge syntax `[26.1.2]`, Fabric syntax `26.1.2` |
| NeoForge compatibility | `[26.1.2.109,26.1.3)` |
| NeoForge JavaFML loader compatibility | `[1,)` |
| Fabric Loader compatibility | `>=0.19.5` |
| Fabric API runtime declaration | `>=0.145.4+26.1.2`; compilation uses `0.145.4+26.1.2` |
| Common Protection API runtime declaration | `>=2.0.0`; compilation uses `2.0.0` |

## Resolution and version authorities

`gradle.properties` is the authority for the Minecraft, loader, API, compatibility, formatter, and mod versions. `gradle.properties` also pins the Gradle plugins, analysis tools, and JSR 305; `settings.gradle` resolves the plugins, and `gradle/wrapper/gradle-wrapper.properties` pins Gradle itself. The loader scripts consume the root properties for the game and loader dependencies.

Plugin resolution uses Fabric Maven, Architectury Maven, NeoForge Maven, and the Gradle Plugin Portal. The Fabric module declares Nucleoid Maven for Common Protection API. The NeoForge module also declares NeoForge Maven for dependencies; Loom supplies its standard Minecraft and Fabric repositories. Common and Fabric also declare Maven Central for NightConfig. There is no Gradle version catalog, dependency-lock state, dependency-verification metadata, exact JDK distribution, or wrapper-distribution checksum in the repository. The versions above do not lock transitive artifacts resolved by Gradle and Loom.

Fabric bundles NightConfig core and TOML 3.6.7 in its Shadow artifact and relocates their packages under Some Stacks. Common code has compile-only TOML dependencies; NeoForge provides NightConfig. No additional config mod is required.
