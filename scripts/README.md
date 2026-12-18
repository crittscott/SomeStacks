# Check scripts

The mechanical checks of `docs/process.md` §3. They run on every unit's output from stage 1 on, before review, and `build.py` runs them first.

```powershell
Set-Location D:\Dropbox\Vault\code\minecraft\intellijprojects\SomeStacks\universal; python scripts/check.py              # every check
Set-Location D:\Dropbox\Vault\code\minecraft\intellijprojects\SomeStacks\universal; python scripts/check.py deps static  # only these
```

- Exit code 0: every check passed. 1: a check failed. 2: a document could not be read, or an unknown check was named.
- Output: one line per failure, `file:line: rule: message`, then one summary line per check. DS-5's reports follow the failures; they never fail.
- `--review` also prints the notes: call sites whose allowed callers the table gives only in words, the classes counted against each static-field allowance, every class's line count, and the like. Review reads them.
- `--tables` prints what the scripts read from each table and line of the documents, and marks the cells they read only in part. Stage 1's review compares this once with the tables (process.md §3).
- `--update-protocol` records the protocol fingerprint (see `protocol` below).
- `--self-test` builds throwaway trees in the system's temporary directory, checks that a clean tree and an empty tree pass and that one violation for each check is caught, and deletes them.
- Python 3, standard library only. No compiler is used: Java is read as text (see "What the Java reader can't see").

## Where the lists come from

Every list is read from the document that holds it (principles DO-3), each time the scripts run: `docs/architecture.md` §2.1 (root package, loaders), §2.2 and §2.3 (packages, governing classes, public classes, message classes, DS-5 reasons), §2.4 (shims, client shims, shim chains), §2.5 (loader concepts, loader shims), §3 (allowed dependencies, users, libraries, cycle-check order), §6 (static fields, the scope table), §9.1 (call list), §9.4 (events the mod posts); `docs/principles.md` VO-5 and DS-5. A changed table changes the check. If a table can't be found, the scripts stop with exit code 2.

The scripts hold only what no table gives: the Java package of each library and claim mod, the vanilla and loader names of the ADRs' search lines (each cited to its survey entry in `checklib/checks.py`), and the abbreviations searched for besides VO-5's own.

## The checks

| Check | Rules | Reads | What fails |
| --- | --- | --- | --- |
| `deps` | DS-6, DS-9, ADR-1 §11, ADR-5 §8 and §12, ADR-3 §13, ADR-4 §12, ADR-9 §17 | §3 | An import (or fully qualified name) that the §3 table does not allow; a cycle between core packages; the table allowing an import that is not earlier in its own cycle-check order. Also: client code (any package with a `client` segment, and `com.mojang.blaze3d`) outside a `client/java` root; the core or a core shim naming a loader class; a shim importing the core or a shim it does not extend; a library (night-config, Gson) outside its packages; a loader naming another loader's tree; the "users of" rows (`network`, `ClientSide`, `Protection`; `GestureTable` only through `Gesture`); "Only `Protection` calls `ClaimMod`, `mayInteract`, `mayUseItemAt`". |
| `tree` | ADR-1 §8 and §11, ADR-2 §12, DS-1, DS-8, DS-9, §2.4 | §2.1 to §2.5 | Java under `version/`, or outside `core/`, `shim/`, `loader/`; a file not under `java/` or `client/java/`; a package that doesn't match its directory or its tree; a class outside `core/` declaring a core package; a client package outside a client root or the reverse; a core package or subpackage not in §2.2 or §2.3; a shim not in §2.4; a loader concept not in §2.2 or §2.5, or a class directly in a loader's tree root; a class name in both the core and a shim; a class in both `shared/` and a variant; variants of one shim that differ in classes or in non-private, non-override methods (name and number of parameters). |
| `public` | DS-2, ADR-9 §4.1 | §2.2, §2.3 | A public top-level core class that is not the governing class or listed in "Public besides the governing class". Where the cell names a class only in words ("the slot position"), that many extra public classes are allowed and listed as notes for review. |
| `size` | DS-5 | principles DS-5, §2.2 bullets | Never fails. Reports each class over 200 lines (non-blank, non-comment, imports and package line excluded) and each package (per variant, with `shared/`) over 8 classes, saying whether `architecture.md` gives a DS-5 reason. |
| `abbrev` | VO-5 | principles VO-5 | A declared name (type, method, field, parameter, variable) containing an abbreviation: those VO-5 names (`Pkt`, `Idx`, `BER`, `BE`), and the list `ABBREVIATIONS` in `checks.py`. VO-5's allowed words are never flagged. Overrides keep Minecraft's names and are not searched. |
| `stacktype` | AR-5 | §2.2 `stacktype` row | Outside `stacktype` and `client/appearance`: `instanceof` a stack type, `X.class` of a type class, `switch` on a stack type, `==`, `!=`, `equals` or `case` with a `StackType` constant (read from `StackType`'s own static fields). |
| `static` | AR-13, AR-11, ADR-9 §17 | §6 | A static mutable field (not final, or final of a collection, array or `Atomic…` type) that is not a registration object, where the §6 table gives its class or package no place, or more than the table counts; a static field holding a `Scope` outside `Scope`; client code passing a server object (the table's "Found from" types for the server, level and connection scopes, variables of those types, `getServer`, `getSingleplayerServer`) to a `Scope` call. |
| `calls` | RV-4, AR-1, AR-3, AR-18, ADR-2 §12, ADR-9 §17 | §9.1 | A call of a §9.1 name outside the packages its "Allowed callers" cell names, where every clause of the cell can be read; any call of a name whose cell says "none" (`setChanged`). The row of overrides (`canBeReplaced` with a fluid, `isPathfindable`, `rotate`, `mirror`): an `@Override` outside the named class and shim, or in more than one class. Rows with prose callers list their call sites as notes. |
| `adr2` | ADR-2 §12 | §2.2 | `Contents` (the governing class of `contents`) with a field that is not final, or a non-private method returning an array, an array field, an element of one, or an `ItemStack` field. |
| `adr3` | ADR-3 §13 | §3, §9.4 | Place, break and click events (§9.4's calls: `new …Event(`, `….invoker(`, `onBlockPlace(`) sent from more than one class in one loader; a claim mod's package named (import, qualified name or string) outside a sub-package of a loader's `protection` shim, or two claim mods in one. |
| `adr4` | ADR-4 §12 | §2.2 | Loader code naming a torch (`…TORCH…`), a mode (the public `…Mode` class), a stack-type class or a `StackType` constant. |
| `adr5` | ADR-5 §12 | §2.2 | Loader code naming a message class (those §2.2 marks "a `Message`"). |
| `adr6` | ADR-6 §12 | §2.4 | A string equal to a saved key (a literal key in a `put…`, `get…`, `contains`, `remove`… call in `saving` or the shims whose row cites ADR-6) anywhere else; `DataFixers`, `getDataFixer`, `getFixerUpper` outside the shim whose row says "data fixer". |
| `adr7` | ADR-7 §8 | §2.4 | `getModel`, `updateForTopItem`, `getItemModelResolver`, `blockModelResolver`, `BlockModelResolver` outside the shim whose row says "resolving". Uses of that shim are listed for review. |
| `adr8` | ADR-8 §10 | §2.2 | A Java file write or rename (`Files.write…`, `move`, `copy`, `newOutputStream`, `FileOutputStream`, `renameTo`…) outside the class §2.2 describes as writing and renaming files (`SafeFile`); `ForgeConfigSpec`, `ModConfigSpec`, `registerConfig` anywhere. |
| `adr9` | ADR-9 §17, §11.5 | — | A call of `admit…`/`admiss…` outside `stacktype` and `pile` (calls in `pile` are listed for review: they must be the deposit operation); `getBlockPathType`, `getAdjacentBlockPathType`, `LandPathTypeRegistry` anywhere. |
| `protocol` | ADR-5 §7 | `scripts/protocol.txt` | The files `protocol.txt` lists changed since the recorded fingerprint. Then either raise `version`, or add a `reason` line, and run `--update-protocol`; it refuses when neither was done. Once `constant` names the core constant, its value must equal `version`. |

The ADRs' "Script" and "Search" lines are covered as follows: ADR-1 §11 by `tree` and `deps`; ADR-2 §12 by `tree`, `calls` and `adr2`; ADR-3 §13 by `deps` and `adr3`; ADR-4 §12 by `deps` and `adr4`; ADR-5 §12 by `protocol`, `deps` and `adr5`; ADR-6 §12 by `adr6`; ADR-7 §8 by `adr7`; ADR-8 §10 by `adr8`; ADR-9 §17 by `deps`, `public`, `static`, `calls` and `adr9`.

## Cells read only in part

`--tables` lists them. Today: the public cells of `contents` and `pile` (classes named only in words); the Forge loader-shim row "each concept with a Forge listener" (read as: any loader concept); the "every package" row (read as `scope` for every package, but shims follow ADR-1 §6 and import no core package); the prose limits on `command`'s use of `Protection` and on `GestureTable`'s callers; and the allowed callers of `gameEvent`, the drops, `playSound` and the triggers, whose call sites are notes, not failures.

## What the Java reader can't see

- Types. A call is found by its method name, so `setBlock(` is a call of §9.1's `setBlock` whatever its receiver; a method of the mod with the same name as a listed vanilla method is counted too.
- Names reached without an import or a fully qualified name in the code: classes of the same package, inherited members, static imports used without their class.
- Generated code, reflection, and names built from strings.
- Members of anonymous classes are not read as members. Nested classes are read, but only top-level classes are checked by `public` and `size`.
- Whether a static final field of an unlisted type is mutable: only collections, arrays, `Atomic…` and similar types are treated as mutable.
- Fully qualified names are recognised only when they start with `net`, `com`, `org`, `dev`, `eu`, `xaero`, `io`, `java` or `javax`.
