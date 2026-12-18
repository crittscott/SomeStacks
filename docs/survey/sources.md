# Platform sources inventory (Librarian, batch 001 Part A, 2026-12-15)

Sources live in `../../../../SomeGooglyEyes/othersource/platform-<version>/`; each directory has a `SOURCES.md` naming jars, exact versions and how each was obtained. Compiled versions come from each checkout's `gradle/platform.properties`; the Fabric API module list comes from the nested jars in the compiled `fabric-api` umbrella jar.

## Table: version by loader

Fabric API, Fabric Loader and the integrations exist only for Fabric (Loader and API are compiled for the Fabric module); "patched MC" is the count of loader-patched Minecraft source files kept in `minecraft-patched/` (files that mention the loader).

| Version | Loaders built | Minecraft (vanilla, Fabric side) | Fabric loader | Fabric API | Forge | NeoForge | Integrations | Rendering mods |
|---|---|---|---|---|---|---|---|---|
| 1.20.1 | fabric, forge | present (4786 java) | Fabric Loader 0.16.14 present | 53/53 modules of 0.92.11+1.20.1 present | Forge 47.4.10: 666 java, 662 patches; patched MC 1511 | not built | common-protection-api, ftb-chunks-fabric, open-parties-and-claims-fabric | missing (none compiled) |
| 1.21.1 | fabric, forge, neoforge | present (5363 java) | Fabric Loader 0.16.14 present | 49/49 modules of 0.116.17+1.21.1 present | Forge 52.1.2: 682 java, 642 patches; patched MC 1577 | NeoForge 21.1.249: 953 java, 764 patches; patched MC 1635 | common-protection-api, ftb-chunks-fabric | missing (none compiled) |
| 1.21.4 | fabric, forge, neoforge | present (5744 java) | Fabric Loader 0.16.14 present | 47/47 modules of 0.119.4+1.21.4 present | Forge 54.1.18: 685 java, 622 patches; patched MC 1844 | NeoForge 21.4.158: 957 java, 769 patches; patched MC 1892 | common-protection-api | missing (none compiled) |
| 1.21.8 | fabric, forge, neoforge | present (6105 java) | Fabric Loader 0.16.14 present | 42/42 modules of 0.136.1+1.21.8 present | Forge 58.1.0: 684 java, 628 patches; patched MC 2003 | NeoForge 21.8.57: 1039 java, 807 patches; patched MC 2045 | common-protection-api | missing (none compiled) |
| 1.21.11 | fabric, forge, neoforge | present (6622 java) | Fabric Loader 0.18.1 present | 43/43 modules of 0.141.6+1.21.11 present | Forge 61.1.5: 662 java, 632 patches; patched MC 2237 | NeoForge 21.11.48: 1126 java, 831 patches; patched MC 2286 | common-protection-api | missing (none compiled) |
| 26.1 | fabric, neoforge | present (6882 java) | Fabric Loader 0.18.4 present | 42/42 modules of 0.145.1+26.1 present | not built | NeoForge 26.1.0.19-beta: 1112 java, 838 patches; patched MC 2420 | common-protection-api | missing (none compiled) |
| 26.1.1 | fabric, neoforge | present (6882 java) | Fabric Loader 0.18.4 present | 42/42 modules of 0.145.4+26.1.1 present | not built | NeoForge 26.1.1.15-beta: 1118 java, 845 patches; patched MC 2423 | common-protection-api | missing (none compiled) |
| 26.1.2 | fabric, neoforge | present (6882 java) | Fabric Loader 0.19.3 present | 43/43 modules of 0.155.3+26.1.2 present | not built | NeoForge 26.1.2.112: 1138 java, 863 patches; patched MC 2436 | common-protection-api | missing (none compiled) |
| 26.2 | fabric, neoforge | present (7055 java) | Fabric Loader 0.19.3 present | 44/44 modules of 0.161.0+26.2 present | not built | NeoForge 26.2.0.57: 1150 java, 876 patches; patched MC 2324 | common-protection-api | missing (none compiled) |
| 26.3 | fabric, neoforge | present (7301 java) | Fabric Loader 0.19.5 present | 44/44 modules of 0.163.0+26.3 present | not built | NeoForge 26.3.0.76: 1128 java, 887 patches; patched MC 2373 | common-protection-api | missing (none compiled) |

All Minecraft, loader and Fabric API entries are real Java with method bodies (largest files and `BlockEntity.java` spot-checked in every version). 26.1 to 26.3 build no Forge module; `platform.properties` still lists `forge_version` there, and the cache holds Forge 26.x source jars (62.0.9, 63.0.2, 64.1.0, 65.1.0, 66.1.0), which were not extracted.

## Declared minimum against compiled version

Fabric Loader and Fabric API: the declared minimum equals the compiled version in every checkout (no `fabric_loader_minimum` or `fabric_api_minimum` override exists). Forge and NeoForge, where the declared range's lower bound differs from the compiled version:

| Version | Declared range vs compiled |
|---|---|
| 1.20.1 | Forge [47.4.10,48) vs 47.4.10 |
| 1.21.1 | Forge [52.0.0,53) vs 52.1.2; NeoForge [21.1.100,22) vs 21.1.249 |
| 1.21.4 | Forge [54.1.14,55) vs 54.1.18; NeoForge [21.4.158,22) vs 21.4.158 |
| 1.21.8 | Forge [58.1.0,59) vs 58.1.0; NeoForge [21.8.57,21.9) vs 21.8.57 |
| 1.21.11 | Forge [61.1.5,62) vs 61.1.5; NeoForge [21.11.48,21.12) vs 21.11.48 |
| 26.1 | NeoForge [26.1.0.19-beta,26.1.1) vs 26.1.0.19-beta |
| 26.1.1 | NeoForge [26.1.1.15-beta,26.1.2) vs 26.1.1.15-beta |
| 26.1.2 | NeoForge [26.1.2.109,26.1.3) vs 26.1.2.112 |
| 26.2 | NeoForge [26.2.0.57,26.2.1) vs 26.2.0.57 |
| 26.3 | NeoForge [26.3.0.76,26.3.1) vs 26.3.0.76 |

Differences: Forge 1.21.1 (52.0.0 declared, 52.1.2 compiled), Forge 1.21.4 (54.1.14, 54.1.18), NeoForge 1.21.1 (21.1.100, 21.1.249), NeoForge 26.1.2 (26.1.2.109, 26.1.2.112). Sources exist only for the compiled builds; a declared lower build is a different release, so a platform question answered from the sources holds for the compiled build and is unchecked on the lower bound.

## Names (A3)

- `minecraft/` and every `*/minecraft-patched/`: Mojang class, method and field names in every version. Parameter names are Parchment's in 1.20.1 to 1.21.11 and Mojang's own in 26.1 to 26.3 (the game is unobfuscated; there is no Parchment layer). Comparing 1.21.11 with 26.1 is therefore mechanical for classes, methods and fields, not for parameter names (for example `placer` against `by` in `Block.setPlacedBy`); Vineflower also writes `final` on parameters in the 26.x vanilla output but not in the loader-patched output.
- **Not Mojang, 1.20.1 and 1.21.1 Forge `patches/*.patch`**: SRG member names (`m_123_`, `f_123_`) with Mojang class names (653 of 662 patch files in 1.20.1, 636 of 642 in 1.21.1). Patches for Forge 1.21.4, 1.21.8, 1.21.11 and every NeoForge patch set are in Mojang names. The patched Minecraft sources in `forge/minecraft-patched/` are Mojang names in all versions.
- **Not Mojang, Forge loader sources `forge/net/`** (every Forge version, 1.20.1 to 1.21.11): Forge's published sources call Minecraft members by SRG names in many files (for example `RenderType.m_110506_()`): 338 of 666 files in 1.20.1, 356 of 682 in 1.21.1, 346 of 685 in 1.21.4, 338 of 684 in 1.21.8, 320 of 662 in 1.21.11. NeoForge sources (`neoforge/net/`) are Mojang-named in all versions.
- **Partly not Mojang, `fabric-api/` in 1.20.1 to 1.21.11**: Loom's remapped sources, Mojang names for most references, with intermediary tokens (`class_123`, `method_123`, `field_123`, `comp_123`) left where the remapper could not resolve a reference: in 48 files (1.20.1), 60 (1.21.1), 77 (1.21.4), 82 (1.21.8), 102 (1.21.11). 26.x modules are upstream sources written against Mojang names (one file each mentions an intermediary token).
- Fabric Loader and the integrations have no Minecraft-name issue of note. Yarn-named sources are not extracted anywhere.

## Added for batch 006 (2026-12-16)

Found in the local Gradle and Loom caches and extracted or decompiled; nothing was downloaded. This supersedes the table's integrations column for 1.20.1 and 1.21.1.

- 1.20.1: `integrations/ftb-chunks-full/` (FTB Chunks 2001.3.8 Fabric, decompiled, with its common module), `integrations/architectury-fabric/` and `integrations/architectury-forge/` (9.2.14), `forge-eventbus/` (6.0.5).
- 1.21.1: `integrations/ftb-chunks-neoforge/` (FTB Chunks 2101.1.21 NeoForge, decompiled, with its common module), `integrations/architectury-fabric/` (13.0.8, intermediary Minecraft names), `integrations/architectury-neoforge/` (13.0.8), `forge-eventbus/` (6.2.33), `neoforge-bus/` (8.0.5).
- 1.21.11: `forge-eventbus/` (7.0.6).
- Later claim-mod versions, and Open Parties and Claims' Forge and NeoForge code, were read on GitHub; `protection.md` names the branches and commits.

## Missing, with reason and what would supply it

Note, 2026-12-15: rendering mods are no longer wanted (principles owner decision 13), so their absence below is not a gap.

- **Rendering mods (Sodium, Embeddium, Iris, Indium and similar), all versions.** No checkout compiles against one, and no source or binary of them is in the Gradle, Loom or ForgeGradle caches. Batch 001 B19 needs them. Supply: the owner decides which versions (Sodium for Fabric and NeoForge; Embeddium for Forge 1.20.1), then either adds them as dependencies in a checkout (an edit to a version directory, outside the Librarian's limits) or says the Librarian may fetch their source from the projects' repositories (a download outside the Gradle tasks).
- **FTB Library 2101.1.34 and FTB Teams 2101.1.9 (1.21.1)**, the dependencies FTB Chunks 2101.1.21 builds on: only binary jars cached, no source jars. Supply: a source-resolution run for the `common` module (the Librarian's init script targets only the Fabric module) or a decompile of the cached jars; neither was done because the claim API classes of FTB Chunks itself are present.
- **Integrated protection mods other than common-protection-api, 1.21.4 to 26.3.** The checkouts for these versions compile against only common-protection-api (1.0.0 for 1.21.4 to 1.21.11, 2.0.0 for 26.x). The 1.20.1 directory has FTB Chunks and Open Parties and Claims; 1.21.1 has FTB Chunks; no checkout compiles Open Parties and Claims after 1.20.1, and none compiles an integrated mod for Forge or NeoForge. If the redo integrates against more mods than the checkouts do, their sources are not here. Supply: the owner names the mods and versions.
- **Forge 26.1 to 26.3**: not built by the checkouts (see above). Sources for Forge 62.0.9 to 66.1.0 are cached but not extracted; extraction would be quick if the redo needs them.
- **Fabric Loader, Forge and NeoForge at the declared lower bounds** (list above): not compiled, so not extracted.
- Sources whose decompile was not compared against an original: all Minecraft and loader-patched sources are Vineflower output (Loom), not Mojang's source; line numbers and formatting follow the decompiler.

## How the sources were obtained

Already in caches: Forge and NeoForge loader sources and Fabric Loader sources (Gradle module cache, exact compiled versions), Fabric API modules for 1.20.1 to 1.21.11 (Loom remapped sources in each checkout's `.gradle/loom-cache`), and vanilla 1.20.1. Generated by `gradlew --no-daemon <task>` in each checkout: `:fabric:genSources` for vanilla Minecraft (1.21.1 to 26.3), `:forge:genSources` and `:neoforge:genSources` for the loader-patched Minecraft (1.20.1 to 1.21.11 Forge, 1.21.1 to 26.3 NeoForge). Fetched through Gradle's own source resolution with an init script outside the checkout (`:fabric:librarianFetchSources`): all 26.x Fabric API modules and common-protection-api 2.0.0 (not cached anywhere before).
