CHANGES REQUESTED

Review of `feat/82/optional-slot-with-values`, head `b4822856bbb8d6c20bf58829022ad574b5ede5b4`, base `b9eaa4677082ce5a68320fbf16d16bafac973672`. One medium finding blocks. The rest of the delivery does what the item brief asks.

## Findings

### 1. Medium: a required slot type can overflow the class file

Where: `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer/BridgeParameterMapping.kt:48-52`, and the limit in `BridgeLimits.kt:16`.

Case: one component with 80 required slots that each pass 19 lists of text. It is within 118 parameters and 22 arguments. A file that only names it, in a comment or a string, stops the compile with `INTERNAL_ERROR` and `java.lang.IllegalArgumentException: UTF8 string too large`, thrown from `MethodWriter.<init>` in ASM. The error names no composable and no slot. The likely cause is the generic signature of the created method, which spells every argument type of every slot.

On the base this component got the clear "cannot get a bridge" refusal, because only one text was supported (read in the base code, not run). `research.md` R16 and `BridgeLimits` promise that going over a limit is a clear compile error, and that a component inside the limits compiles.

Proof, with `CompileTestSupport.compileSource` and a catalog of one component:

| Slot arguments, all `ListOf(Text)` | Slots | Result |
|---|---|---|
| 12 | 100 | OK |
| 12 | 118 | internal error |
| 17, 18, 19 | 60 | OK |
| 17, 18, 19 | 118 | internal error |
| 19 | 70 | OK |
| 19 | 80, 90 | internal error |
| 20 | 118 | OK |

`ListOf(Decimal)` behaves the same. Plain texts were OK up to 19 arguments and 118 slots. 20 arguments and more are smaller, likely because Compose turns the type into `FunctionN`. So a test with 22 arguments only does not see this.

This is an extreme shape. It is medium because the failure is an internal compiler error that stops the whole server build.

Suggested fix: bound what the created signature holds, for example the total number of slot arguments of one component, and refuse above it with the existing "cannot get a bridge" kind of error. Measure the bound, and add the widest shape to `BridgeLimitsTest.SHAPES` and `WIDEST_SHAPES` (lists, 19 arguments). A new error text is outside what the item brief allows, so this needs a decision.

### 2. Minor: the parameter limit sentence is now wrong

`docs/limitations.md:147` says "a single app component can have at most 118 parameters". On the head a component with a title and 200 optional slots with values compiles (the delivery's own test). The limit now counts bridge parameters. Suggested text: "a bridge function can have at most 118 parameters, and an optional slot with arguments does not count".

### 3. Nits

- `BridgeSlotsTest.kt:108` is 125 characters. `common.md` asks for at most 120 with the line. detekt does not check tests.
- `BridgeParameterMapping.kt:45`: `slotWithArguments(arguments)` has no argument name (`code-style.md` rule 4).
- `producer-api.md:89` still says created bridges take "slots", without saying that a required slot with a choice or with more than 22 arguments gets none. Lines 97 to 99 say it correctly.
- `research.md:207` says the bridge function of a component with a required slot with arguments "is created". Line 228 says that with a choice or with more arguments it is not.
- `spec.md:265` (FR-036): for a required slot with a choice or more than 22 arguments, the build fails with the "cannot get a bridge" text, not with "receives arguments". This is as before. No change asked.

## Points to look at first

1. All cases ran as throwaway tests. A component with only an optional slot with values: `Only()` compiles and `Only(row = {})` is "No parameter with name 'row' found". One between two required parameters: by position `Mid("a", 1L)` and by name compile, and `Mid("a", {}, 1L)` fails with type and count errors. Optional plus required: the only error names the required slot. A list of numbers, a decimal and a flag: typed `val` assignments in the lambda give only the placing error. 22 arguments: only the placing error. 23 arguments: the refusal. 23 optional arguments: compiles. Two components, one refused: naming only the good one compiles, and naming both gives the refusal of the bad one. One effect to know, by Kotlin's rules and not run: when the skipped slot is the last one in the app, a trailing lambda on the server goes to the slot before it.
2. No other reader counts the skipped slot. `UnplaceableComponent` and `BridgeBodyGenerator` read `BridgeComponent.parameters`, which no longer has it. `gradle-plugin` reads no parameters. The class function limit and the package checks use names only. The compile inputs hold the whole index.
3. The user gets no hint. The created function has no KDoc, and naming the slot gives only Kotlin's "No parameter with name 'header' found". `docs/limitations.md` and `producer-api.md` say the slot is left out, so this is not a finding.
4. A required slot with values next to a refused parameter (a choice, or an optional callback with no argument): one plugin error, which names only the refused parameter. No bridge is created, so Kotlin adds "Unresolved reference" and "Cannot infer type" errors, as for any refused component.
5. The changed sentences are true on the head, except that "gets its bridge function with the type built from them" fails for the shape of finding 1. Opposite or stale sentences: finding 2 and the two document nits. `data-model.md:35`, `catalog-bundle.md:93` and `tasks.md` T076 are still right. T076 stays open.
6. No `!!`, no wildcard import, no comment that explains how. `toBridgeMapping`, `madeOrRefused` and `MappedComponent` read well at their call sites.

## Check

1. Item brief: every line is done. Nothing outside the scope changed. One place decides made, skipped or refused. `UnplaceableComponentTest` and `UnplaceableBridgeRunTimeTest` are unchanged.
2. Readers of the changed code: see points 1, 2 and 4.
3. Probes: written, run and removed. The work branch is unchanged.
4. New tests: each of the 8 fails when its code is broken. `./gradlew :compiler-plugin:test --tests '*BridgeSlotsTest' --configuration-cache` exit 1 for each:

| Break | Failed |
|---|---|
| Refuse an optional slot with arguments | it compiles, no such parameter, sends no slot, parameter limit |
| Create the optional parameter | the same four |
| Add `header` to the map of slots | sends no slot |
| Count every catalog parameter | parameter limit |
| Support one text only | two values, 22 arguments |
| Limit of 21 | 22 arguments |
| Limit of 23 | 23 arguments |
| Build a type for a choice | passes a choice |

5. `c20a552` alone: `:compiler-plugin:test :compiler-plugin:detekt` exit 0. The head is covered by the full check.
6. Commits are one line each with no trailer.
7. Documents: findings above.

The worker's claim about the consumer side holds: `canGenerateRenderer` accepts only `String` parameters, so no renderer is created for a component with a slot.

## Commands on the head

Maven Central was not reachable from this machine, so an init script outside the repository put the Google mirror first, also in the TestKit home (`gradle-plugin/build/tmp/functionalTest/work/.gradle-test-kit`).

| Command | Exit |
|---|---|
| `./gradlew build --continue --configuration-cache` | 1 |
| `./gradlew :gradle-plugin:functionalTest --configuration-cache`, again with the script in the TestKit home | 0, 66 tests, 0 failures |
| `./gradlew -p build-logic test` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The exit 1 of the build has two causes. One is the known `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache, when unpacked, then the error names the home and property", which fails as root. The other is `:gradle-plugin:functionalTest`, 66 of 66 failed: my first init script was not in the TestKit home, so the nested builds could not resolve plugins. That is my setup, not the delivery, and the second run passed. No device checks were run.

Failed in the first run:

- AndroidFontVersionTest: given an application with no fonts block, when it is built, then its APK holds no font version; given an application that declares fonts, when it is built, then its APK holds the font version; given an application with fonts, when its tasks are listed, then each variant has its version task; given a multiplatform Android library with fonts, when it is built, then its AAR holds the font version; given an Android library that declares fonts, when it is built, then its AAR holds the font version; given an application with fonts and a producer block, when it is built, then it has no font version; given the same application in two folders, when the second writes its version, then it is from the cache
- FontAppTasksTest: given two files swapped between weights with the same version, when checked, then it fails; given declared fonts and no saved bundle, when checked, then it fails and says to run ssrFontDump; given an app with no fonts block, when the font steps run, then each does nothing; given a changed weight with the same file and version, when checked, then it fails naming the new file; given the same app in two folders, when the second bundles its fonts, then the bundle comes from the cache; given an app module, when check is planned, then it runs ssrFontCheck and never ssrFontDump; given declared fonts, when dumped then checked, then the bundle is saved and the check passes
- FontServerTasksTest: given built font resources and then no held bundle, when resources are processed, then none are left; given the same server in two folders, when the second copies fonts, then they come from the cache; given a saved bundle and a republished one, when synced with update, then the saved bundle is replaced; given a server module, when check is planned, then it runs ssrFontVerify and never ssrFontSync; given a server with no font bundle, when the font steps run, then each does nothing; given a synced bundle, when resources are processed, then it is where the producer loads it; given a held font bundle, when it is synced and verified, then it is saved, pinned and verified; given a saved font file that is a link, when resources are processed, then the build fails naming the link; given a tampered saved font file, when ssrFontVerify runs, then the build fails naming the file
- FontServerWithoutJavaPluginTest: given a multiplatform server with a held bundle, when built, then it warns that resources are not wired
- KmpAndroidFragmentsTest: given an edit to a flavor file, when compiled again, then only its fragment is written again; given two flavors, when each variant is compiled, then each has its own fragments folder; given an edit to a common file, when the variant is compiled again, then the part equals a clean build; given a marked expect and actual pair, when a variant is compiled, then its part holds it once
- NamedBridgeIncrementalTest: given two callers of a component, when one is removed, then the classes match a clean build; given a file with the last call, when an edit removes it, then the classes match a clean build; given no call to a component, when the first call is added, then the classes match a clean build; given a bridge called by one file, when another file is edited, then the classes match a clean build; given the last call to a component, when it is removed, then the classes match a clean build; given a file without a call, when an edit adds the first call, then the classes match a clean build
- NamedBridgeSourcesTest: given a file the source set excludes, when it mentions a component, then no bridge is created; given a file the compile task excludes, when it mentions a component, then no bridge is created; given a bridge called only from a generated folder, when another file is edited, then the bridge stays; given an excluded file, when its mention is removed, then the classes match a clean build
- NamedBridgeToolchainTest: given a bridge called only from KSP output, when another file is edited, then the bridge stays
- SsrComposeBuildCacheTest: given a mention only in an excluded file, when another folder compiles, then the cached classes are clean; given the same project in two folders, when the second compiles, then it takes the compile from the cache; given named bridges in two folders, when the second compiles, then its bridge comes from the cache
- SsrComposeCompileInputsTest: given no held catalog, when the compile inputs are read, then no source folder is passed; given a compiled catalog, when only its version changes, then the compile runs again; given a compiled catalog, when nothing changes, then the compile is up to date; given a compiled catalog, when the content of its index changes, then the compile runs again; given a compiled catalog, when only its bridge package changes, then the compile runs again; given a consumer block, when the compile inputs are read, then no input holds a path of the project; given a held catalog, when the compile inputs are read, then folders are passed and no input holds a path
- SsrComposeModuleNameInputsTest: given a nested module with no name set, when built in two folders, then its path gives the name; given a module name with a comma, when the module is built, then the error names the option and the value; given a set module name, when main and test compile, then both get it; given a built module, when its bridge module name changes, then it is compiled again
- SsrComposePluginTest: given the plugin, when the compiler plugin classpath is read, then it holds the compiler plugin; given only this plugin and no dependency, when a marked function is compiled, then it builds; given a consumer block, when the compiler options are read, then they carry the mode and fragments folder; given the plugin, when the compiler arguments are read, then it runs before the Compose compiler; given two catalog blocks, when the compiler options are read, then each catalog is an option in order; given the plugin, when the implementation dependencies are read, then core has the plugin version; given no block, when the setup is read, then the build fails and names both blocks
- SyncHookTest: given a producer block, when ssrCatalogSync runs, then the build succeeds; given a producer block, when sync triggers are inspected, then afterSync exports both syncs; given a consumer block, when sync triggers are inspected, then afterSync is empty; given a producer block, when sync and trigger inspection run twice with config cache, then both succeed; given idea-ext without trigger API, when the build runs, then the output holds the warning; given a multi-module server, when root sync triggers are inspected, then afterSync exports server syncs
