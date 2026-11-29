<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — build orientation

`build-env/` mirrors the active inputs listed below at their repository-relative paths. Gradle reads the active files. Keep the snapshot synchronized; orientation entries contain only fixed headers and headings. Exclude caches, output, IDE/run state, dependencies, mod sources/resources, GameTest fixtures, manifests, and release notes. The wrapper JAR is the sole binary.

## Snapshot contents

Each copy sits at `build-env/` followed by its active path.

| Kind | Active paths |
| --- | --- |
| Gradle build | `settings.gradle`, `build.gradle`, `gradle.properties`, `gradle/code-analysis.gradle`, `common/build.gradle`, `fabric/build.gradle`, `fabric/gradle.properties`, `forge/build.gradle`, `forge/gradle.properties`, `neoforge/build.gradle`, `neoforge/gradle.properties` |
| Gradle wrapper | `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.properties`, `gradle/wrapper/gradle-wrapper.jar` |
| Agent instructions | `CLAUDE.md`, `AGENTS.md`, `code-review.md`, `code-conventions.md`, `code-review-decisions.md`, `platform-notes.md` |
| Analysis rules | `config/pmd/trial.xml` |
| Build runner | `change.ps1`, `gradlews.ps1`, `tools/validation.ps1`, `tests/validation-runner.tests.ps1`, `.claude/skills/change/SKILL.md`, `change-workflow.md`, `runner-guide.md`, `.copier-answers.yml` |
| Git settings | `.gitignore`, `.gitattributes` |
| Orientation outlines | `orientation-player.md`, `orientation-code.md`, `orientation-build.md` |

## Build shape

The project is a Groovy-DSL Gradle build with `common`, `fabric`, `forge`, and `neoforge` subprojects; `settings.gradle` includes the loaders listed in `enabled_platforms`. The root build applies Architectury Loom and the Architectury plugin to each subproject and establishes shared Minecraft mappings and Java settings. The build declares no Maven publication; the modules expose no stable public API and nothing consumes them through Maven. `common` is transformed for Fabric, Forge, and NeoForge; each loader module bundles its transformed common output with Shadow and then remaps the resulting production JAR. Every module declares `withSourcesJar()`; each loader's `sourcesJar` also includes common's main source files directly, because the production JAR bundles common. Every artifact's base name carries the loader and Minecraft version, `somestacks-<loader>-<minecraft>`. Architectury is build-time only; no loader depends on Architectury API at runtime.

`common` has no resource expansion. Each loader expands its own metadata (`fabric.mod.json`, `META-INF/mods.toml`, `META-INF/neoforge.mods.toml`) from the root `sharedModProperties` (including the homepage and derived source and issue-tracker URLs) plus its loader-specific ranges, and expands its GameTest mod's metadata separately.

Fabric uses Loom's current Mixin remapping path without the legacy annotation processor. Forge and NeoForge use their loader-specific Loom setup. Forge includes `net.minecraftforge:eventbus-validator:7.0.6` as the annotation processor for production and GameTests and enables `eventbus.api.strictRuntimeChecks` in its development runs for EventBus 7 registration checks.

The common module declares Fabric Loader as compile-only to resolve Minecraft's environment annotations; it is not bundled or added as a runtime requirement for Forge or NeoForge.

Each loader module compiles against common through the `common` configuration. Fabric also places it on its runtime and development classpaths; Forge and NeoForge runs receive common only through their `loom.mods` source sets, because a second copy would split its packages across two modules. Fabric declares Common Protection API 1.0.0 as a non-transitive `modImplementation` dependency nested through Loom's `include`, so the remapped production jar bundles it, and its metadata requires it. Placement, growth, neighboring-stack interaction, and removal consult claim mods that implement its providers.

Each loader calls `configureGameTests` for shared scenarios, the Base64 empty structure, generated resources and `gametestJavadoc`, then registers `somestacks_gametest`, `runClientGameTests` and `runGameTestServer`. `/ssclienttest` checks main/off-hand block-use callbacks aimed at a stack with Shift and Stack Modifier released, then item-capture ownership, special geometry, GUI bounds and prepared grid submission after inventory changes. Forge/NeoForge set `enableGameTest`, register `Consumer<GameTestHelper>` functions with native `DeferredRegister`, and map each function to one wrapper and `test_instance` JSON for structure, environment and timeout. Tests use `minecraft:default` except the isolated gallery-budget environment. Fabric uses its own `GameTest` annotation, installs a test Common Protection API provider, writes a report and clears its disposable world before each run. Common and Forge/NeoForge test packs use `min_format`/`max_format` `[94, 1]` (data format 94.1) without legacy `pack_format`; Fabric supplies test data through its development mod. Third-party resource packs use format 75. Client rendering uses render-state submission; NeoForge automation uses transactional resource capabilities; loaders use registered key categories and Fabric `ResourceLoader`.

On Windows, `gradlew.bat` is the normal entry point; `gradlew` is the POSIX launcher. The wrapper selects the Gradle distribution, while the launcher selects its host JVM from the machine's Java configuration. Use Java 21 for the Gradle host JVM, including IntelliJ's Gradle JVM setting, and select the Gradle wrapper in IntelliJ. The root build declares a Java 21 toolchain, which Gradle applies by convention to compilation, Javadoc, and Gradle-launched Java executions; that toolchain does not select the host JVM.

Each subproject has the Java plugin's standard production-source `javadoc` task. The root `generateDocs` task derives its loader list from `enabled_platforms`, depends on every module's `javadoc` and each loader's `gametestJavadoc`, and synchronizes their HTML output into the committed `docs/javadoc/<module>/` and `docs/javadoc/<loader>-gametest/` trees; separate sections are required because loader modules contain classes with overlapping fully qualified names. Generated documentation is intentionally excluded from `build-env/`. The build does not produce Javadoc JARs.

The root `collectJars` task copies each enabled loader's already-built production jar (`<archivesName>-<version>.jar` in its `build/libs`, not the dev, dev-shadow, or sources jars) into `../jars`, the directory shared by all version checkouts, for installing into a local launcher. It builds nothing and skips jars that have not been built; it overwrites same-named jars and leaves other versions' jars alone.

Spotless formats the Java sources of every module and source set: `spotlessApply` runs google-java-format in AOSP style over code and javadoc, reorders imports, trims trailing whitespace, ends files with a newline, and skips `// spotless:off` / `// spotless:on` regions. `spotlessCheck` is not attached to `check`.

`clean` empties `build/`; root `cleanDev` empties every project's `build/` and `run/`, deleting worlds, logs, and configs. Both retain the directories and Dropbox marks set by `../dropbox-ignore.ps1`. `../cleandevs.ps1` runs the release checkouts listed in the workspace's Copier answers.

Analysis covers all source sets. `-Pquality=compiler` enables javac lint; `errorprone` adds Error Prone; `nullaway` also checks `com.github.crittscott.somestacks` with non-null defaults, existing `javax.annotation.Nullable`, restrictive dependency annotations and checked JetBrains predicate contracts. Analysis compilation uses JDK 21 and `--release 21`; ordinary builds and game runs use Java 21. Findings remain warnings, rewriting is off, and checker dependencies are not bundled. Mode changes invalidate compilation; unknown modes fail configuration.

Root `analysisReview` runs advisory `pmdReview` and `cpdReview` from `gradle/code-analysis.gradle`, outside `check` and `build`. PMD analyzes every source set with its classpath, shared GameTests in each loader context, seven rules in `config/pmd/trial.xml`, and default metric thresholds. It may compile dependencies but launches no game. HTML/XML and count/timing/source summaries go to `build/reports/pmd/<module>/<sourceSet>.*`. CPD scans physical production and test/GameTest sources separately, once each, in exact and identifier/literal-ignoring passes; reports go to `build/reports/cpd/`. Both use Java 21 and rerun on explicit review. Findings are advisory; tool, processing and configuration errors fail.

The modkit v7 template recorded in `.copier-answers.yml` owns the runner, workflow, fixture tests and `/change` skill; change them in modkit. `change-workflow.md` governs implementation in this checkout. `change.ps1` defaults to Status; Begin records scope, ownership and initial inputs; Format runs Spotless and comment reflow; Ready binds the source review; Analyze runs `build compileGametestJava` then `analysisReview`; Assess records diagnostic decisions and merges the scoped baseline; Finish runs GameTests, docs and jar collection. Validation uses NullAway mode, stops at stage failure, and retains full logs with bounded summaries under ignored `.validation/`. Input edits invalidate receipts; retries need reasons. Runner fixtures use fake Gradle. `gradlews.ps1` is the owner's plain build; the owner play-tests in MultiMC.

## Exact build versions

| Component | Exact version or coordinate | Build role |
| --- | --- | --- |
| Gradle | `9.5.1` (`gradle-9.5.1-bin.zip`) | Wrapper-selected build engine |
| Architectury Loom | `1.17.493` | Minecraft development, mappings, runs, transforms, and remapping |
| Architectury Gradle plugin | `3.5.170` | Common/Fabric/Forge/NeoForge project organization |
| GradleUp Shadow plugin | `9.4.3` | Bundles transformed common output into loader JARs |
| Error Prone Gradle plugin | `5.2.0` | Optional compiler integration |
| Error Prone core and annotations | `2.53.0` | Advisory compiler checks and compile-only contracts |
| NullAway | `0.14.4` | Optional nullability checker |
| PMD and CPD | `7.24.0` | Advisory analysis; CPD starts at `100` tokens |
| Analysis compiler level | `21`, `--release 21` | Compiler analysis only |
| Java toolchain level | `21` | Compilation, Javadoc, and Java execution |
| Minecraft | `1.21.11` | Compile and runtime target |
| Mojang mappings | Official mappings for `1.21.11` | Base mapping layer; no separate mapping version is declared |
| Parchment mappings | `org.parchmentmc.data:parchment-1.21.11:2025.12.20@zip` | Layer over the official mappings |
| Forge | `net.minecraftforge:forge:1.21.11-61.1.5` | Exact Forge compile and development-run baseline |
| NeoForge | `net.neoforged:neoforge:21.11.48` | Exact NeoForge compile and development-run baseline |
| Fabric Loader | `net.fabricmc:fabric-loader:0.19.5` | Fabric loader dependency |
| Fabric API | `net.fabricmc.fabric-api:fabric-api:0.141.6+1.21.11` | Fabric runtime and development API |
| Common Protection API | `eu.pb4:common-protection-api:1.0.0` | Required Fabric protection-query API, bundled through `include` |
| Forge EventBus validator | `net.minecraftforge:eventbus-validator:7.0.6` | Annotation processor for Forge production and GameTest sources |
| NightConfig core and TOML | `com.electronwill.night-config:core:3.6.7`, `com.electronwill.night-config:toml:3.6.7` | Common compile-only; Fabric bundles and relocates |
| JSR 305 annotations | `com.google.code.findbugs:jsr305:3.0.2` | Compile-only nullability annotations, declared once for every module |
| Spotless Gradle plugin | `8.12.0` | Runs the source formatter |
| google-java-format | `2.0.0`, AOSP style | Java source and javadoc formatting; runs in the Gradle host JVM |

The Java setting is exact only at the language/toolchain-major level. The repository does not pin a JDK vendor, distribution, or patch release, and it does not pin the host JVM that runs Gradle.

Published version references: [Forge 1.21.11 downloads](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.21.11.html), [NeoForge Maven metadata](https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml), [Fabric API Maven metadata](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml), and [Parchment 1.21.11 Maven metadata](https://maven.parchmentmc.org/org/parchmentmc/data/parchment-1.21.11/maven-metadata.xml).

## Artifact and runtime version declarations

These values do not select build tools, but they are versioned inputs consumed by resource expansion and are relevant when reproducing the produced artifacts.

| Subject | Declaration |
| --- | --- |
| Some Stacks artifact | `0.8.3` |
| Fabric, Forge, and NeoForge GameTest support mods | the Some Stacks artifact version |
| Minecraft compatibility | exactly `1.21.11`; Forge and NeoForge syntax `[1.21.11]`, Fabric syntax `1.21.11` |
| Forge compatibility | `[61.1.5,62)` |
| Forge JavaFML loader compatibility | `[61,62)` |
| NeoForge compatibility | `[21.11.48,21.12)` |
| NeoForge JavaFML loader compatibility | `[1,)` |
| Fabric Loader compatibility | `>=0.19.5` |
| Common Protection API runtime declaration | `>=1.0.0`; compilation uses `1.0.0` |
| Fabric API runtime declaration | `>=0.141.6+1.21.11`; compilation uses `0.141.6+1.21.11` |

## Resolution and version authorities

`gradle.properties` is the authority for the Minecraft, mapping, loader, API, compatibility, integration, formatter, and mod versions. `gradle.properties` also pins the Gradle plugins, analysis tools, and JSR 305; `settings.gradle` resolves the plugins, `forge/build.gradle` pins the EventBus validator, and `gradle/wrapper/gradle-wrapper.properties` pins Gradle itself. The loader scripts consume the root properties for the game and loader dependencies.

Plugin resolution uses Fabric Maven, Architectury Maven, Forge Maven, and the Gradle Plugin Portal. Every module declares Parchment Maven; the Fabric module also declares Nucleoid Maven (for the Common Protection API), and the NeoForge module also declares NeoForge Maven; Loom supplies its standard Minecraft repositories. Common and Fabric also declare Maven Central for NightConfig. There is no Gradle version catalog, dependency-lock state, dependency-verification metadata, exact JDK distribution, or wrapper-distribution checksum in the repository. The versions above do not lock transitive artifacts resolved by Gradle and Loom.

Fabric bundles NightConfig core and TOML 3.6.7 in its Shadow artifact and relocates their packages under Some Stacks. Common code has compile-only TOML dependencies; Forge and NeoForge provide NightConfig. No additional config mod is required.
