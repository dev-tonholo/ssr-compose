# Scale and build performance

Details of [R16](../research.md#r16-scale-and-build-performance).

Decision: there is no hard limit on components or parameters. The library is tested at 20,000 components with about 80,000 parameters, with the mix real apps have (most components with 2 to 4 parameters, a few with 15 or more). The owner measured three real apps with 621, 751 and 1,085 composables, the last one an MVP. The reader and writer are protected by a size cap on the manifest and on each part, 16 MiB each by default ([`SizeCap`](../../../catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/bundle/SizeCap.kt)), checked before parsing or past the cap on stream read. Measured on JetBrains Runtime 25.0.4 with its default garbage collector, a 16 MiB worst-shape part read passes at 288 MiB of heap and fails at 272 MiB (the verification task gives it 320 MiB), a 16 MiB worst-shape manifest read passes at 144 MiB, a 16 MiB part write passes at 72 MiB, and a 16 MiB stream read through `SizeCap.read` passes at 40 MiB and fails at 32 MiB. A caller with less heap sets a smaller cap.

The compiler never parses the catalog's JSON. A cacheable build step, `ssrCatalogIndex`, turns each saved catalog into an index that the compiler plugin reads. The index is internal and is never shared between builds or committed. Its format is binary, chosen by the owner on 2026-11-18 from the measurements below. The compiler plugin reads an index of at most 256 MiB. The index step uses the same cap, `CatalogIndexReader.DEFAULT_SIZE_CAP`, and fails with a clear error instead of writing an index the compiler would refuse.

Build performance targets, with the 20,000 component catalog:

- A build with nothing changed does no catalog work.
- A change in one app module produces again only that module's part and the manifest.
- Build outputs hold no absolute path and no timestamp, so the build cache works across machines.
- The catalog adds at most 2 seconds to a clean compile of a server module that calls 20 of its composables. The owner kept this figure on 2026-11-18.

## What the scale gate decided

T031a ran on 2026-11-17 and 2026-11-18. The owner decided these points on 2026-11-18:

- Bridges are created only for the components a server module consumes. SC-016 stays at 2 seconds.
- A full rebuild of the module that holds a catalog, when that catalog is updated, is accepted. There is no separate bridge module (R9).
- The index format is binary.
- Bridge functions are spread over several classes, and each component has a stable class. The rule is a fixed 256 classes per catalog. A component's class comes from the SHA-256 of its name encoded as UTF-8: read the first 4 bytes of the hash as a big endian signed 32-bit integer, then take `Math.floorMod(value, 256)`, which is always 0 to 255. Adding or removing a component moves no other component. A class is created only for a bucket that holds a named component. One class holds at most 150 functions, and a bridge over that limit is a clear compile error. The owner first set 500. Measurement lowered it to 150, because 500 functions at the largest parameter count do not fit in one class ([Class file limits of a created bridge](#class-file-limits-of-a-created-bridge)).
- The catalog has no limit on parameters, but the JVM allows at most 255 parameter units per method, and the Compose compiler's extra parameters use some of them. A created bridge has at most 118 parameters. A component with more is a clear compile error that names the component, and tests cover the largest count that compiles and one parameter more.
- The plugin finds the names a module uses by scanning the module's source folders on every compile. The build passes the folders as an internal compiler option. A name list written by a build step was turned down, because it would be a compile input and a change to a compile input rebuilds the whole module. Scanning only the files the compiler receives was turned down, because each edit then recompiles every other file that calls a bridge.
- Created bridge functions are internal to the module that creates them, in classes named after that module. Two modules with different module names that create the same bridge function then do not clash, and a module cannot expose a created bridge function to another module. This decision covers functions only. Enum classes are open, as the next section says.

## Enum classes of one catalog in two modules

Each bridge will also have one enum class per choice list. An enum's JVM name is its package and its name, so internal visibility and class names per module do not separate two copies.

The owner chose on 2026-11-18: each module gets its own enums, in a package or an outer class named after the module. The real plugin creates no enums yet. T048 builds this option and proves it on created enums. The full T048 design, including the subpackage choice, test reuse, import shape, module name rules, value kind mapping, `ConsumerComponent` signature and JVM limit probes, is in [R18](T048-server-bridge-kinds.md#server-bridge-kinds-choice-enums-and-consumercomponent-t048-design) and [ADR 0010](../../../docs/adr/0010-per-module-choice-enums-in-bridge-subpackage.md).

The evidence comes from hand-written enums in a throwaway multi-project Gradle build, Kotlin 2.4.21 and Gradle 9.9.1, on 2026-11-18. It is not committed:

- Identical entries do not give identical bytes. `Tone.class` differs between two modules only by the module name in its Kotlin metadata. With the same module name forced on both, the SHA-256 of the two files is the same.
- With identical entries, a classpath that holds both modules runs, and a module that depends on the other and declares its own copy compiles and runs.
- A merged jar depends on its duplicate strategy. `DuplicatesStrategy.FAIL` stops the build. `EXCLUDE` and `INCLUDE` build a jar that runs.
- With different entries, every compile passes. The first copy on the classpath wins, and the other module fails at run time with `NoSuchFieldError: Class app.bridge.Tone does not have member field 'app.bridge.Tone Third'`.

Per-module enums are the only option that cannot fail silently at run time, and they keep the decision that there is no separate bridge module. The cost is that the import depends on the module name. Keeping one enum per choice list was turned down because of the run time failure above. Creating the enums in one shared place was turned down because it partly reverses the decision that there is no separate bridge module.

## Who delivers what

T031a is delivered in three pull requests, and T031a is ticked with the third.

1. The first holds the experiments and this record. It changes no production code.
2. The second delivers T116 and T117 (the binary index reader and writer, and the index step), deletes the T025 format and adds the class rule of T048 to the real plugin.
3. The third delivered the rest of T048 that T031a needs: creating only the named bridges, the source folder scan, internal bridge functions and class names per module. The limits and the unsupported parameter errors now apply only to components the module names. The real plugin creates no enums yet. The owner chose the enum option from a test of hand-written enums. This pull request also measured the real plugin again and ticked T031a. T048 stays open for the value, choice and list parameters it still owes, and its work on choice parameters builds the chosen enum option and proves it on created enums.

The first pull request added temporary pieces. The second removed the T025 index text and the candidate index formats. The third removed the pieces that were left, as this table says:

| Temporary piece | Pull request | What happens to it |
|---|---|---|
| `ExperimentBridgeRegistrar.kt` and `SourceScanBridgePlugin.kt` | Third | Deleted, the real plugin replaces them |
| `compiler-plugin/src/namedOnlyProbe/`, the `namedOnlyProbeJar` task and the `namedOnlyProbe` configuration in `compiler-plugin/build.gradle.kts` | Third | Deleted |
| The `namedOnlyProbe` and `namedOnlyProbeClasspath` configurations and the probe jar wiring of `functionalScaleTest` in `gradle-plugin/build.gradle.kts` | Third | Deleted |
| `NamedOnlyProbeFixture.kt`, `NamedOnlyIncrementalProbeTest.kt` and `TwoModuleBridgeTest.kt` | Third | The first two are replaced by `NamedBridgeFixture.kt` and `NamedBridgeIncrementalTest.kt`, and `TwoModuleBridgeTest.kt` is rewritten. All three run the real plugin |
| `BridgeModulesFixture.kt` and the two bridge module tests in `CatalogRebuildScopeTest.kt` | Third | Deleted, because the owner did not choose a separate bridge module |
| The prototype cases in `BridgeScaleScenario.kt` and `CompileCase.kt` | Third | Moved to the real plugin, so the scale numbers measure it |

## Measurements

The numbers in the tables below measure the real plugin, unless a row says otherwise. Each compile runs in process with kotlin-compile-testing on a warm JVM and targets JVM 17, so a cold Gradle compile will differ. T115 measures the finished build.

The compile numbers use `ParameterPalette.BridgeExperiment`: a text, a callback of one text and a plain slot. They hold no number, flag, choice or list parameter, and no enum class is created, so later kinds can cost more. The index format numbers use the full mix of parameters.

Machine: Apple M3 Pro, 12 cores, 36 GiB of memory, macOS 26.6.2, JetBrains Runtime 25.0.4, Gradle 9.9.1, Kotlin 2.4.21. The test heap was 2 GiB for `tooling` and 12 GiB for `compiler-plugin`. Other work was running on the machine. During the `:compiler-plugin:scaleTest` run of 2026-11-18 that the tables below come from, the one minute load average was between 8.1 and 31.4, with a mean of 17.4 over 52 samples taken every 20 seconds.

Memory method: allocated memory is `ThreadMXBean.getThreadAllocatedBytes` on the measuring thread. Peak heap is the sum of the peak usage of each heap pool, reset after a garbage collection right before the run. Pools peak at different times, so the sum can be higher than the real peak.

Commands:

```sh
./gradlew :tooling:scaleTest --configuration-cache
./gradlew :compiler-plugin:scaleTest --configuration-cache
./gradlew :gradle-plugin:functionalScaleTest
```

`check` runs none of them.

The catalog has 20,000 components and about 80,000 parameters over 50 parts. In the `:tooling:scaleTest` run of 2026-11-17, reading and validating its bundle took a median of 176 ms (174 to 178 ms over 7 runs after 5 warmups) and allocated 211 MiB. The bundle holds 12,191,891 bytes, and its largest file holds 422,345 bytes, against the cap of 16 MiB.

Index formats, as the median of 7 runs after 5 warmups. The Lines row is history: that format was deleted, and only revision `a4d606a` can reproduce it. The Binary row is the production reader and writer, measured on 2026-11-18.

| Format | Size in bytes | Build from the bundle | Open and read 20 components | Open and read all components |
|---|---|---|---|---|
| Lines (text, parsed in full on open) | 3,121,146 | 191 ms (187 to 197), 256 MiB | 27.2 ms (26.8 to 27.4), 51 MiB | 27.8 ms (26.8 to 28.5), 51 MiB |
| Binary (string table and offsets, parameters decoded on demand) | 1,315,978 | 180.3 ms (177.5 to 187.2), 227 MiB | 3.2 ms (2.7 to 3.5), 10.4 MiB | 10.2 ms (9.7 to 11.0), 22.2 MiB |

Compiling a server module that calls 20 components. Each case was measured in rotation: 5 warmup rounds of every case, then 12 counted rounds, each starting with the next case. The time is the median of the 12 rounds. The test first checks that exactly the 20 called bridges exist.

| Case | Time | Range | Allocated | Peak heap |
|---|---|---|---|---|
| No catalog, 20 hand-written stand-ins | 107.5 ms | 87.1 to 125.8 ms | 116 MiB | 165 MiB |
| Catalog of only the 20 called components | 126.9 ms | 114.6 to 161.9 ms | 130 MiB | 171 MiB |
| One full catalog | 135.4 ms | 120.7 to 172.9 ms | 142 MiB | 162 MiB |
| Ten full catalogs | 469.2 ms | 444.9 to 571.8 ms | 462 MiB | 346 MiB |

These compiles give the compiler one file and pass no source folder, so they hold almost no scan cost. Against the stand-ins, one full catalog adds about 28 ms and 26 MiB of allocation, and ten full catalogs add about 362 ms and 346 MiB. These are differences of medians from one run, so they are rough. [What holds SC-016](#what-holds-sc-016) uses the large module below, which does scan.

A server module of 3,000 source files of 40 functions each. A clean compile gives the compiler every file. An edited file gives the compiler one file and still scans the whole source folder. The clean cases were measured in rotation, as the median of 6 rounds after 2 warmup rounds. The edited file cases were measured in rotation too, as the median of 7 rounds after 3 warmup rounds.

| Case | Time | Range | Allocated |
|---|---|---|---|
| Clean, stand-ins | 24,464 ms | 19,937 to 33,121 ms | 28,058 MiB |
| Clean, one full catalog | 25,125 ms | 20,955 to 26,863 ms | 28,304 MiB |
| Clean, ten full catalogs | 23,589 ms | 20,880 to 30,285 ms | 28,623 MiB |
| One edited file, stand-ins | 114.8 ms | 101.2 to 177.9 ms | 115 MiB |
| One edited file, one full catalog | 310.9 ms | 275.8 to 352.6 ms | 332 MiB |
| One edited file, ten full catalogs | 752.9 ms | 715.1 to 834.0 ms | 651 MiB |

Scanning the 3,000 files alone takes a median of 114.9 ms (112.1 to 116.8 ms) with the names of one catalog and 115.3 ms (112.4 to 149.2 ms) with 200,000 names, and allocates 190 MiB in both. The scan keeps nothing between compiles, so the Kotlin daemon holds no state from it.

### Clean compile time cannot resolve the catalog cost

Clean wall clock time on this machine cannot resolve the cost of the catalog, in either direction, so it neither proves nor disproves the 2 second limit.

The first reading ran the clean cases in a fixed order and showed about 3.9 s added for one catalog (20,606 ms against 16,663 ms) and about 2.4 s for ten. Ten catalogs cannot cost less than one, so the cases moved to rotation, where no case always follows the same one. Rotation did not settle it. The independent review ran the comparison four more times, and this table adds the run of the tables above. Each cell is the time added against the stand-ins:

| Run | One full catalog | Ten full catalogs |
|---|---|---|
| Review, rotation, machine busy | +1,147 ms | -5,303 ms |
| Review, the old fixed order | +684 ms | -262 ms |
| Review, the order reversed | +2,596 ms | +12,417 ms |
| Review, rotation again | -608 ms | +83 ms |
| The tables above, rotation | +661 ms | -875 ms |

### What holds SC-016

The plugin's own work is timed directly, inside the clean compile of the 3,000 file module. `PluginStepScaleTest` runs the production steps through a test-only registrar and adds up the time and the allocation of each step on the compiling thread. Production code holds no timing code, and no test asserts on a time. Work nested in a step counts in that step too, so a total can be too high. The harness does not install the refusal checks, which run only when a module names a component that cannot get a bridge. The measured module names none, so they would not have run here. For a module with refused components, the totals leave that work out and are a lower bound for it. Each cell is the median of 6 rounds, with the range in brackets:

| Step | One full catalog | Allocated | Ten full catalogs | Allocated |
|---|---|---|---|---|
| Read the indexes | 5.8 ms (4.0 to 12.0) | 11.3 MiB | 45.2 ms (42.3 to 94.0) | 105.3 MiB |
| Scan the sources | 484.0 ms (151.2 to 792.6) | 190.5 MiB | 450.2 ms (147.6 to 773.9) | 190.5 MiB |
| Decode the named components | 0.5 ms (0.4 to 4.3) | 0.0 MiB | 3.5 ms (2.0 to 5.6) | 0.5 MiB |
| Declare the bridges | 0.3 ms (0.2 to 0.4) | 0.2 MiB | 0.6 ms (0.5 to 1.0) | 1.5 MiB |
| Create the bridge bodies | 82.5 ms (33.6 to 276.8) | 8.2 MiB | 45.1 ms (28.9 to 120.9) | 9.0 MiB |
| Check calls and references | 45.6 ms (40.3 to 56.5) | 14.9 MiB | 44.0 ms (43.0 to 44.7) | 14.9 MiB |
| Total of each round | 596.8 ms (342.6 to 1,138.9) | 225.0 MiB | 608.3 ms (291.1 to 1,039.5) | 321.6 MiB |

The steps do not hold the work the compiler does afterwards on the created functions, such as the Compose compiler and code generation. The edited file rows do, because that compile holds little else. They add 196 ms for one catalog and 638 ms for ten in the tables above, and 173 ms and 521 ms in the run of the independent review. Allocation does not depend on the load of the machine. A clean compile allocates 246 MiB more with one catalog and 566 MiB more with ten, on about 28,058 MiB. The review measured 251 MiB and 572 MiB on about 27,800 MiB.

SC-016 holds on these numbers. Adding the slowest round of the steps to the edited file row gives about 1,335 ms for one catalog and 1,678 ms for ten, and that sum counts the scan twice. The numbers come from a warm JVM in process on a busy machine. The scan took longer inside the compile than alone, and the reason was not looked into. A cold Gradle compile is not measured here, and T115 measures it.

The check of bridge calls (`mode=check`) on a module with 10,000 calls and no bridge took a median of 473.1 ms (453.8 to 524.5 ms) against 468.1 ms (435.4 to 630.7 ms) without the plugin, and allocated 592 MiB against 591 MiB. The ranges overlap.

The next two rows are history. A test prototype created every function of the catalog on 2026-11-17, with JVM target 1.8 and the T025 index. The real plugin cannot create every function, so nothing can reproduce them. They are the reason the owner chose named-only creation.

| Case | Time | Range | Allocated | Peak heap |
|---|---|---|---|---|
| One full catalog, every function created (prototype) | 20,519 ms | 20,304 to 21,778 ms | 16,172 MiB | 2,173 MiB |
| Ten full catalogs, every function created (prototype) | 258,427 ms | 242,133 to 442,571 ms | 160,781 MiB | 14,936 MiB (above the 12 GiB heap limit, so an overestimate) |

## Named bridges in the real plugin

The build passes the source folders of a compilation to the compiler plugin as the internal option `sourceFolder`. They come from `KotlinCompilation.allKotlinSourceSets` and the `kotlin.srcDirs` of each source set. The option is not a compile input, so it adds no absolute path to the build cache key.

A compile task can leave out files of those folders, for example with `kotlin.exclude`. Right before the compile runs, the build lists those files, and the scan skips them, so a bridge never depends on a file the compile task does not track. The internal option `excludedSources` holds the path of that list, and the list is not a compile input. A file the compiler receives always counts, whatever the list says, so an old list cannot hide it.

The plugin scans those folders and the files the compiler receives on every compile, and keeps only the catalog components whose names appear as whole identifiers. Only those components are decoded and checked against the limits. The scan reads readable regular `.kt` and `.kts` files and follows folder links. A path it cannot read counts as holding no name, and it reads a file the compiler receives inside a source folder only once. It can create too many bridges, but it does not miss a name written in a scanned file. `NamedBridgeCreationTest` covers aliased imports, star imports, fully qualified calls, callable references, backticked names and two held catalogs.

A name can match by accident, in a comment, a string or an unrelated class. If that component cannot be created because of an unsupported parameter, the parameter limit or the class limit, the plugin declares nothing for it. Code that only mentions the name compiles, and a user class or function with the same name does not clash, even in the bridge package. An import of the component, and a call or callable reference that Kotlin cannot resolve, fail with the error that names the component. Kotlin prints its own `Unresolved reference` error next to it.

A mention counts toward the class limit, because the scan cannot tell a mention from a call. When more than 150 named components fall in one class, none of them gets a bridge, and a real use of any of them fails the build with the class limit error, even if some of the names are only mentions. A build that only mentions them passes. The owner accepted this limit on 2026-11-18. It is rare: the fullest class of the 20,000 component catalog holds 96 components, so a module of that catalog stays under the limit even if it names every component.

Created functions are internal. A public inline function cannot call one, and Kotlin reports `Public-API inline function cannot access non-public-API function`. An internal inline function can. A test compilation creates its own bridges, in its own classes, next to those of main.

A bridge class is named `Bridge<bucket>_<module>_<hash>Kt`. `<module>` is the module name with every character outside `A-Z`, `a-z`, `0-9` and `_` replaced by `_`, cut to 64 characters. `<hash>` is the first 8 bytes of the SHA-256 of the module name in hexadecimal, so `my-app` and `my_app` differ. The longest class file name is 99 bytes, within the 255 bytes file systems allow. The name holds no path. Gradle builds the module name from project names, so it is the same on every machine that uses the same root project name.

An incremental build keeps every class file equal to a clean build when a first call is added or a last call is removed, by adding or deleting a file and by editing an existing file, when one of two callers is removed, and when an unrelated file is edited (`NamedBridgeIncrementalTest`). After the last call to a component is removed, `META-INF/<module>.kotlin_module` still lists the deleted bridge class until the next clean build. The owner accepted this on 2026-11-18. Only a test compilation was tried as a reader of that file, and it passed.

Generated sources are scanned. A task-generated folder and the output of a real KSP processor (KSP 2.3.14, a test dependency only) both create the bridges they call, and the bridge stays when another file is edited. In Kotlin Multiplatform, a jvm compilation scans `commonMain` and `jvmMain`, and a bridge that both call is declared once. A shared metadata compilation with a `js` target passes when common code mentions a component. Gradle prints `KMP Dependencies Resolution Failure` for that target, because `core` publishes no `js` variant, and the compile still succeeds.

`mode=check` is no longer needed for bridges created by this plugin, which is the question T047 asks. Another module cannot reach an internal bridge, because Kotlin refuses the call (`TwoModuleBridgeTest`), and a test compilation of a server module runs `mode=producer` itself. The mode stays until T047 decides.

The owner tested the IDE on IntelliJ IDEA 2026.3 (IU-263.7307.200) on 2026-11-18. Command line builds are not affected by any of these results:

- A component named for the first time stays unresolved until a Gradle sync. Reopening the file does not help. The IDE keeps the plugin's registered extensions until the Kotlin facet changes (`KtCompilerPluginsCache`), and the scan runs at registration.
- After a sync, a bridge removed from the code still resolves until the next sync.
- A name that is not in the catalog stays red, which is correct.
- Completion offers a declared bridge under a star import of the bridge package. It does not offer it without that import, and auto-import does not offer it. JetBrains tracks these as KTIJ-27574 and KTIJ-29912.
- Quick Documentation is empty for a bridge, and the IDE symbol search does not find it.

A probe on the same IDE and date tried a possible follow-up, with a throwaway copy of the plugin that is not part of this pull request. The copy declared every catalog component when the compiler configuration had no module name, which is how IntelliJ's `KtCompilerPluginsCache` configures a plugin. The catalog held 20,003 components:

- Components resolved with no Gradle sync, under a star import and under explicit imports.
- A name not in the catalog stayed red, and a wrong argument gave the normal parameter errors.
- Completion offered bridges under a star import of the bridge package, with no noticeable lag according to the owner. The lag was not measured.
- Loading the catalog in the IDE took 28 to 156 ms.
- A command line compile of the same code still created only the 5 named bridges.
- Hover and auto-import were not changed by this.
- The missing module name is an observed behaviour of IntelliJ, not a documented contract.

This pull request does not include that behaviour. T119 and #182 track it as a follow-up.

## What the experiments showed

- In the prototype, 20,000 components could not compile with every function in one class. The compile failed with `Class too large`. The real plugin spreads the functions it creates over 256 classes by the class rule.
- Kotlin 2.4.21 creates every top-level function a plugin declares (`FrontendFilesForPluginsGenerationPipelinePhase`), so the only way to create fewer is to declare fewer names.
- With 256 classes and the calculation above, the fullest class holds 96 of the 20,000 components.
- A change to the index alone rebuilds the whole module that holds it. Gradle prints `The input changes require a full rebuild for incremental task`. A source edit in the same module stays incremental: Gradle prints no such line, and the class of a file that was not edited is not written again (`CatalogRebuildScopeTest`).
- In the prototype, with a separate bridge module, a change to a component nobody calls recompiled no class of the calling module. The owner did not choose this layout, and its tests are deleted.
- When a change does not touch a component the caller uses, the caller's class files stay byte for byte the same (`BridgeScaleTest`).
- Two modules with different module names that create one bridge write classes with different names, and a module without its own bridge cannot call the bridge of another (`TwoModuleBridgeTest`).

## Class file limits of a created bridge

The second pull request measured every limit of the class file format in [chapter 4 of the JVM specification, Java SE 17](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-4.html#jvms-4.11), the project's JVM target. Kotlin 2.4.21 and the Compose compiler of that version wrote the classes, for JVM target 17, and `BridgeLimitsTest` checks that every class file has version 61. The compile tests used JVM target 1.8, class file version 52, until the review of this pull request. Moving to 17 changed no number in the "Real plugin" column, no function or parameter boundary and no method size below. The limits live in `BridgeLimits.kt`.

Where the numbers come from:

- The "Real plugin" column comes from the committed test `given the widest class at the function limit` in `BridgeLimitsTest`, which prints one `SCALE` line per shape. Run it with `./gradlew :compiler-plugin:scaleTest --tests "*widest class*"`.
- `BridgeLimitsTest` also proves 118 parameters load, 119 optional `Long` parameters fail to load, 150 functions compile in one class and 151 are a clear compile error.
- These numbers come from probes that are not committed, and no committed test repeats them: the whole "Hand-written twin" column, the function boundaries of 178 and 177, the stops at 120 required wide and 222 one-slot parameters, the 255 character name runs, the tries with 12 lists in each slot, the length of the widest signature, and the table of method bytes per parameter shape. All of them were measured on JVM target 17.

The real plugin was measured at its largest classes: 150 functions of 118 parameters with a different 64 character name each, in eight shapes, each with `sourceInformation` off and on. A catalog cannot hold a longer name. The widest constant pool comes from required slots with 10 lists of flags and `sourceInformation=true`. The longest method comes from optional texts and `sourceInformation=true`. The plugin cannot create `Long` or `Double` yet, so a hand-written `@Composable` twin of the worst shape was measured too: 150 functions of 118 optional `Long` parameters, and the same with `Double`, with different 255 character function and parameter names. Each function calls one composable per parameter. `Long` and `Double` gave the same numbers, on JVM target 1.8 and on 17. An earlier probe of the twin, whose exact source was not kept, reported 55,266 constant pool entries and 11,569 code bytes. Those two numbers could not be reproduced, so the table holds the numbers of the source described here.

| Limit | JVM maximum | Real plugin | Hand-written twin | How it stays safe |
|---|---|---|---|---|
| Constant pool entries per class | 65,534, because `constant_pool_count` is at most 65,535 and counts one extra slot ([section 4.1](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-4.html#jvms-4.1)) | 55,541 | 37,544 | At most 150 functions per class. The widest shape uses 85% of the pool |
| Methods per class, with synthetic methods | 65,535 | 300 | 302 | Each function adds one restart lambda. No `$default` method is created |
| Fields per class | 65,535 | 0 | 0 | The plugin creates no field |
| Direct superinterfaces | 65,535 | 0 | 0 | The plugin adds none |
| `max_locals` | 65,535 | 266 | 265 | Follows the parameter limit |
| `max_stack` | 65,535 | 135 | 253 | Follows the parameter limit |
| Parameter units per method | 255 | 136 | 254 | At most 118 parameters. The widest method is the synthetic restart lambda |
| `code_length` per method | 65,535, with a ceiling of 32,767 here | 12,434 | 10,519 | The ceiling is half the limit, because tools can add code later |
| Bytes of one `CONSTANT_Utf8_info` | 65,535 | 65,535 | 65,534 | The longest entry is a chunk of Kotlin metadata, which the compiler splits. Names are capped below |
| Array dimensions | 255 | 0 | 0 | No created signature has an array type |

A metadata entry of exactly 65,535 bytes is safe. The length field of `CONSTANT_Utf8_info` is two bytes, so [section 4.4.7 of the JVM specification](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-4.html#jvms-4.4.7) allows 65,535 bytes. More metadata cannot make one entry longer: `bytesToStrings` in `utfEncoding.kt` of Kotlin 2.4.21 starts a new string once the current one reaches 65,534 bytes, and one more character adds at most 2 bytes. For all eight shapes, the committed test prints the longest entry of the class next to the longest chunk of its `@Metadata` `d1` value, checks that the JVM loads the class, and checks that a second compile resolves a created function from that metadata.

The parameter limit comes from the worst shape. All optional `Long` or `Double` parameters compile and load at 118. At 119 the compile succeeds and the class fails to load with `ClassFormatError: Too many arguments in method signature`, so the limit has to be a compile error. Required wide parameters stop at 120, and one-slot kinds, which are all the plugin creates today, stop at 222.

The limit of 10 arguments for one slot comes from the generic signature of a bridge function. It is one text of the class file, which can have at most 65,535 bytes, and it spells the type of every argument of every slot. With 12 lists of texts in each slot, 100 required slots compile and 118 fail. With the limit, the widest signature, 118 required slots with 10 lists of flags each, has 59,522 bytes.

The function limit comes from the constant pool. At 118 optional text parameters with a different 64 character name in every function and `sourceInformation` off, 178 functions compile and load, and 179 fail with `Class too large`. Required slots with a text argument and `sourceInformation=true` use 55,509 of the 65,534 entries at 150 functions. That shape compiles and loads at 177 functions and fails with `Class too large` at 178. Shared parameter names reach 500, but a catalog can hold different names, so 500 is not safe. The limit is 150, which leaves room for the extra constants of the kinds T048 adds. 150 functions also pass with 255 character names on the wide twin.

Largest method of one created bridge, in bytes after the Compose compiler has run. These are older measurements. For the largest method today, see `code_length` in the table above.

| Parameter shape | 1 parameter | 118 parameters | Bytes per parameter |
|---|---|---|---|
| Optional text | 204 | 9,581 | 80.1 |
| Required text | 179 | 7,078 | 59.0 |
| Required callback of one text | 196 | 9,530 | 79.8 |
| Optional slot | 204 | 9,582 | 80.1 |
| Required slot | 179 | 7,080 | 59.0 |
| Required slot with one text argument, which only throws | 99 | 1,260 | 9.9 |
| A mix of the first four | 204 | 8,831 | 73.7 |

Names and text stay inside the limits by design:

- A component, parameter or choice list name has at most 64 characters, so at most 192 bytes. A longer name in an index is a clear compile error, tested at 65,535 and 65,536 bytes of multibyte text.
- A catalog version has at most 64 characters. A longer version option is a clear compile error.
- A bridge package has at most 255 bytes, which also keeps each of its folders within the 255 bytes most file systems allow for one file name. A longer package is a clear compile error.
- A bridge package is made of Kotlin identifiers separated by dots. A segment may be a hard keyword, as in `in.acme.bridge`, and a caller imports it with backticks. Anything else is a clear compile error that names the catalog version.
- A bridge package cannot be `java` or sit inside it, because the JVM refuses to define those classes. No segment can be a Windows device name (`CON`, `PRN`, `AUX`, `NUL`, `COM1` to `COM9`, `LPT1` to `LPT9`) in any case, because Windows cannot create that folder. Each is a clear compile error.
- Each held catalog needs its own bridge package, because the function limit is counted per class. Packages are compared without regard to case, because `app.bridge` and `app.Bridge` write the same class files on a case-insensitive disk. The comparison folds through upper case and then lower case, so `app.σ` and `app.ς` also clash. Two catalogs in one package are a clear compile error that names both versions and each spelling of the package.
- The version inside an index must match the version of its catalog option. A difference is a clear compile error that names both.
- A created class file name is at most 99 bytes, whatever the component or the module is called ([Named bridges in the real plugin](#named-bridges-in-the-real-plugin)).
- The longest renderer class file, `__SsrCompose_<Name>Renderer__Kt.class`, has 223 bytes for a name of 64 three-byte characters.

T048 must measure these again when it adds a kind, and before it adds enums:

- Both limits, because a new kind can add slots and constants.
- The method size per parameter of each new kind, against the ceiling of 32,767 bytes.
- Array dimensions, for list parameters.
- For enums: a choice list becomes an enum class, and its static initializer is one method, so a long choice list can reach the `code_length` limit and the constant pool limit.

Not checked:

- Enum classes created by the plugin. The option is chosen from hand-written enums, and T048 proves it on created enums.
- A created bridge with a `Long` or `Double` parameter. The plugin cannot create one yet, so the wide numbers above come from a hand-written twin, and T048 measures the real bridge.
- Any IDE other than IntelliJ IDEA 2026.3 (IU-263.7307.200).
- A file that stopped being excluded in the IDE. Only a Gradle compile rewrites the list of excluded files, so the IDE can keep skipping that file until the next compile. This comes from reading the code and was not tried in the IDE.
- Two modules with the same module name on one classpath. They write the same bridge class name for a component, so one class hides the other.
- Any reader of `META-INF/<module>.kotlin_module` other than a test compilation, while the file still lists a deleted bridge class.
- Source files added directly to a compile task and not to a source set. A clean compile sees them, because the compiler receives them, but an incremental compile that does not recompile them does not scan them.
- A server module with an Android target. The bridge body needs the producer library, which runs on a plain JVM only.
- A cold Gradle compile, a shared remote build cache and the finished build, which T114 and T115 measure.
