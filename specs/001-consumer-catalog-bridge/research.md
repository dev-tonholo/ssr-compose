# Research: Consumer Catalog and Bridge

Decisions for the plan, each with its reason and what was turned down. Facts are marked as checked or not checked, as the constitution's principle VII asks.

Two experiments were run on 2026-11-15 before any design, on Kotlin 2.4.21, Compose runtime 1.12.2, Gradle 9.8.2 and JDK 25 with a JVM 17 target. Their code is in `.superpowers/spikes/k2-bridge/` and `.superpowers/spikes/k2-catalog/`, which git ignores. They are throwaway and nothing depends on them.

A third experiment, T025, ran on 2026-11-16 inside the real modules. Its results are in R1, R2, R8, R8a and R9. A fourth, T026, ran the same day in the same modules. Its result is in R8b. A fifth, T029, ran on 2026-11-17 in the same modules. Its result is in R7.

The design was revised on 2026-11-15 by three owner decisions: the catalog is a bundle split per module, screens are written per catalog version, and the catalog is build time only. The experiments used a single catalog file. What they proved still holds for each part and for each bridge, and what the bundle adds is marked as not checked below.

## R1. The compiler creates each bridge from a held catalog

Decision: on the server side, the compiler plugin creates one bridge per held catalog, in the package the server developer names for that catalog. Each bridge is a set of top-level declarations: one `@Composable` function for each component the module names (R16) and one `enum class` per choice list. FIR declares them and IR gives them bodies. Each body is one call to a public function of the producer library, and passes the catalog version of its bridge as a constant. The compiler plugin reads the catalog through its index (R16), never the catalog's JSON.

Checked by experiment, from a single catalog file:

- FIR declares the enum and the composable functions from a file, and IR fills the bodies.
- The Compose compiler treats the created functions like hand-written ones. Their compiled signatures match a hand-written twin, and they compose in a real composition on a plain JVM with slot nesting and a working callback.
- Code in the same module calls them with a normal import and no extra step. Another module sees them through the first module's metadata.
- A wrong name, a missing parameter, and a `String` given where a choice is expected each fail to compile with the ordinary Kotlin error at the caller's line.
- Editing one source file recompiles only that file and causes no clash with the created declarations.

Checked by T025 on 2026-11-16, inside the real modules, on Kotlin 2.4.21 and Compose runtime 1.12.2, from a one-component index in a text format of its own. The second pull request of T031a replaced that format with the binary index of R16:

- The plugin creates the function from the index and gives it a body that is one call to `ConsumerComponent` with the catalog version as a constant. The bytecode of the created function holds the constant `"1"`, the component name and the parameter names, and the Compose compiler gave it the signature `Greeting(String, RemoteAction1<String>, String, Function2<Composer, Integer, Unit>, Composer, int, int)`.
- A compile with `mode=producer` and two `catalog` options composes the created function in a real composition. The 5 composition tests in `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/producer/BridgeCompositionTest.kt` pass. They ran in the producer module's tests until the binary index replaced the text format.
- Recomposition through a created bridge works. One of those tests changes a state that the bridge call reads, sends the snapshot apply notification and one frame, and the placed node then holds the new text (`Updated` where it held `Welcome`). When the node took its values only when it was created, that test failed.
- Two bridges with the same component name in two packages of one module compile side by side. Each has its own facade class, `<package>.__GENERATED__CALLABLES__Kt`, and each placed node carries the version of its own bridge (`"1"` and `"2"`). The two components had different parameters, and giving the first bridge the second one's parameter fails with `No parameter with name 'badge' found.`
- Each catalog needs its own generation key that carries its version. The IR step reads the key of a created function to pick the catalog and the version. When the IR step used the first catalog for every function, the two-bridge tests failed.
- A test that only compiles is not enough. A caller that leaves out an optional parameter compiled while the function would still throw at run time (see R8a). The compile tests in `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/producer/BridgeExperimentTest.kt` (7 tests) cover the compile errors, and `BridgeCompositionTest.kt` covers what runs.

The real plugin creates its declarations from the binary index since the second pull request of T031a, and each function's file name comes from the class rule in [R16](#r16-scale-and-build-performance).

The real plugin creates a declaration only when the code of the module names it. [R16](design/R16-scale-and-build-performance.md#named-bridges-in-the-real-plugin) has how and what proves it.

Alternatives considered: a source generator that writes Kotlin files. Turned down by the owner: the compiler creates the definitions.

## R2. The order of the two compiler plugins is a correctness matter

Details: [The order of the two compiler plugins is a correctness matter](design/R2-plugin-order.md#the-order-of-the-two-compiler-plugins-is-a-correctness-matter).

## R3. A real enum for a choice list needs a workaround

Decision: a choice list becomes a real `enum class`, as the owner's example shows. The typed FIR API cannot create enum entries, so the plugin adds them through compiler internals. The result has the same bytecode shape as a hand-written enum, and `entries`, `valueOf` and an exhaustive `when` all work.

Checked: all of the above, in the command line compiler and Gradle.

Risk: the workaround uses an unchecked cast and writes into the class's declaration list. It is the part most likely to break in the IDE or in a new Kotlin version. Not checked: any IDE behaviour.

Fallback if it breaks: a class with one constant per choice, created with the typed API. It loses the exhaustive `when` on the server, which a server screen rarely needs, since it gives choices and does not receive them.

## R4. Fragments per source file, one part per module, one manifest per catalog

Details: [Fragments per source file, one part per module, one manifest per catalog](design/R4-fragments-and-manifest.md#fragments-per-source-file-one-part-per-module-one-manifest-per-catalog).

## R5. Build-tool plugins on top of the compiler plugin

Details: [Build-tool plugins on top of the compiler plugin](design/R5-build-tool-plugins.md#build-tool-plugins-on-top-of-the-compiler-plugin).

### The Kotlin toolchain probe (T030)

Details: [The Kotlin toolchain probe (T030)](design/R5-build-tool-plugins.md#the-kotlin-toolchain-probe-t030).

### Open risk for T101

Details: [Open risk for T101](design/R5-build-tool-plugins.md#open-risk-for-t101).

## R6. Fetching at sync

Decision: an `ssrCatalogSync` step works on each catalog location, which is the address of a manifest (a web address or a file path):

1. Fetch the manifest, refuse it before reading if it is over the size cap, and validate it. Every part's `file` must be its `name` followed by `.part.json`, the `file` values must be unique, and none may be empty, a dot or `manifest.json`. That keeps every file a plain file name, with no path separator, no `..` and no scheme.
2. Fetch only the parts whose fingerprint is not already saved for that version, each from the manifest's location with its `file` name, each refused before reading if it is over the size cap.
3. Check each part against its fingerprint in the manifest, validate it, and check across parts.
4. Save the manifest and the parts in `ssr/catalogs/<version>/`, and write the location and the manifest's fingerprint to the lock file.

If any check fails, or the manifest loads but one part cannot be fetched, nothing of that catalog is saved and the saved copy, if any, is kept. Since a catalog is saved whole and a changed manifest waits for `--update`, fetching only the missing parts happens on `--update` and after a saved part file was removed by hand. Builds read only the saved copies. When the manifest at a location no longer matches the lock file, the step reports it and changes nothing unless asked.

Decision: `gradle-plugin` depends on JetBrains `org.jetbrains.gradle.plugin.idea-ext` (`1.4.1`, from the Gradle Plugin Portal) and applies it to the root project when `producer { }` is configured, wiring `ssrCatalogSync` into `idea.project.settings.taskTriggers.afterSync` with no extra user plugin step. A developer can also run `ssrCatalogSync` directly.

Known limits of this wiring:

- `gradle-idea-ext` is published only on the Gradle Plugin Portal and not on Maven Central, so the server's plugin repositories (`pluginManagement { repositories { ... } }`) must include `gradlePluginPortal()`. A plugin's own dependencies resolve from `pluginManagement`, not from `dependencyResolutionManagement`.
- `idea-ext` project settings live on the root project, so a subproject with `producer { }` reaches into `project.rootProject`, which Gradle's Isolated Projects mode forbids (unverified against this repo's `build-logic`; noted for T047).
- A user who applies a different `idea-ext` version next to ours is not checked. The plugin applies its own `1.4.1` on the root project and warns when it cannot find the trigger API; a version clash is left to T047.
- Android Studio running `idea-ext` task triggers is unverified: the `idea-ext` wiki (https://github.com/JetBrains/gradle-idea-ext-plugin/wiki) names only IntelliJ IDEA, and AGP's sync-time source generation is for Android projects rather than a plain Kotlin JVM server.
- Gradle 9 has no built-in public IDE sync hook (checked against Gradle 9 documentation and the Gradle forum thread https://discuss.gradle.org/t/how-to-trigger-a-task-during-idea-sync/48253, not an official Gradle 9 sync API page).

Checked by `SyncHookTest` in `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/SyncHookTest.kt` on Gradle 9.9.1:

- A single-project server with `producer { }` and no `idea-ext` in its build script exports `taskPath` equal to `ssrCatalogSync` in `TaskTriggersConfig.toMap()["afterSync"]`, and running `:ssrCatalogSync` succeeds.
- A multi-module server where only `:server` sets `producer { }` exports `taskPath` equal to `ssrCatalogSync` with `projectPath` pointing to `:server` on the root project's `afterSync` triggers, and running `:server:ssrCatalogSync` succeeds.
- A consumer project (`consumer { }`) leaves `afterSync` empty.
- Running `:inspectSyncTriggers` and `:ssrCatalogSync` twice with `--configuration-cache` succeeds on both runs, confirming configuration-cache compatibility for `ssrCatalogSync` and reading the trigger map.

Alternatives checked and rejected or kept as manual fallback:

- `prepareKotlinBuildScriptModel` (exposed in Gradle's Tooling API javadoc as `KotlinDslModelsParameters.PREPARATION_TASK_NAME`): not documented as a user sync hook (https://docs.gradle.org/current/javadoc/org/gradle/tooling/model/kotlin/dsl/KotlinDslModelsParameters.html); the Gradle forum thread https://discuss.gradle.org/t/how-to-trigger-a-task-during-idea-sync/48253 calls the Kotlin DSL sync task an implementation detail of the IDE's Gradle support that can change at any time.
- `idea.sync.active` system property set by IntelliJ-based IDEs during sync: undocumented, shown only as a workaround on the Gradle forum (https://discuss.gradle.org/t/how-to-trigger-a-task-during-idea-sync/48253), and acts as a sync detector rather than a task hook.
- Per-user "Execute After Sync" in the Gradle tool window (Tasks Activation): needs no dependency and works as a zero-dependency manual fallback, but is stored in `.idea/workspace.xml` and is not shared with the team.

Still needs a person in IntelliJ IDEA and in Android Studio separately (TestKit does not launch an IDE's Gradle importer):

1. Open a Kotlin JVM server project (single-module or multi-module where `:server` applies `alias(libs.plugins.ssrcompose)` and `ssrCompose { producer { catalog(...) { ... } } }`, with `gradlePluginPortal()` in `pluginManagement` repositories and no `idea-ext` in the build script).
2. Run Gradle sync in IntelliJ IDEA (click "Reload All Gradle Projects" in the Gradle tool window) and separately in Android Studio (click "Sync Project with Gradle Files"), noting the exact IDE name and version.
3. Right-click `:ssrCatalogSync` (or `:server:ssrCatalogSync`) in the Gradle tool window and select "Tasks Activation" (or inspect `.idea/workspace.xml` under `<component name="ExternalProjectsManager">` for `AFTER_SYNC`) to confirm `ssrCatalogSync` appears under "After Sync".
4. Confirm in the Sync / Build output window that `ssrCatalogSync stand-in executed` prints automatically when sync finishes.
5. Remove the `producer { }` block and re-sync, then separately remove the trigger in Tasks Activation and re-sync, and check whether `.idea/workspace.xml` keeps a stale activation entry (reported on the Gradle forum at https://discuss.gradle.org/t/how-to-trigger-a-task-during-idea-sync/48253).
6. Record the IDE name, version, and pass/fail result for both IntelliJ IDEA and Android Studio here in R6.

Safety: only `https` addresses and file paths are accepted by default. Part file names are checked before any part is fetched. Names in a catalog are validated before anything is created from them. The size cap is 16 MiB per file by default, and configurable.

## R7. Consumer side: one renderer per marked composable

Details: [Consumer side: one renderer per marked composable](design/R7-consumer-renderers.md#consumer-side-one-renderer-per-marked-composable).

### Consumer-side renderers (T029)

Details: [Consumer-side renderers (T029)](design/R7-consumer-renderers.md#consumer-side-renderers-t029).

### Hand-written bindings and device values (T052, T053)

Details: [Hand-written bindings and device values (T052, T053)](design/R7-consumer-renderers.md#hand-written-bindings-and-device-values-t052-t053).

### Failed reads during composition (T054)

Details: [Failed reads during composition (T054)](design/R7-consumer-renderers.md#failed-reads-during-composition-t054).

## R8. Callbacks on the server follow the function type pattern

Decision: a callback parameter of a bridge function has one of the types `RemoteAction0`, `RemoteAction1<A>`, `RemoteAction2<A, B>`, `RemoteAction3<A, B, C>` or `RemoteAction4<A, B, C, D>`, in the producer library. The number matches the arguments of the app's callback, as Kotlin's own `Function0`, `Function1` and so on do. Each is a function interface, so a server developer passes a lambda.

This is the owner's proposal. Two points were agreed with it:

- There is no result type. The app's callback is an ordinary function that returns at once, so it cannot wait for the server. A result from the server, if ever needed, is a different thing and gets its own type then.
- The pattern stops at four arguments. A marked composable with a longer callback is a build error in the app. Raising the limit later breaks nobody.

In the catalog a callback lists its `arguments`, the same field a slot uses.

The bridge also gives the producer, for each callback, a `Callback` with two things: the kinds of its arguments as core's `ValueKind`, the same type the catalog uses, and a conversion from the received values to the lambda's typed arguments (a choice entry to its enum, a whole number to `Int` or `Long`, a decimal to `Float` or `Double`, a list to a typed list). The producer checks the number and kinds first, then runs the conversion. A failure in either step, such as an unknown choice entry or a number that does not fit, is a refused trigger reported through `onTriggerRefused`, never a failed action. The running producer holds no catalog, so this declaration is the only thing it checks against. Only the bridge knows a choice list's entries, since the enum is generated from the catalog, so the entry check belongs in the conversion.

Checked by T025 on 2026-11-16, for `RemoteAction1<String>` only:

- FIR can create a parameter of this type. The caller passes a lambda, `onSelect = { selected -> ... }`, it converts to the function interface, and the type of `selected` is inferred as `String`.
- The Compose compiler keeps the type: the compiled signature holds `RemoteAction1` as a plain parameter type, and a required one gets the usual `checkNotNullParameter`.
- The placed node holds the action, and running it with `"clicked"` runs the caller's lambda with that text.
- The experiment's `ConsumerComponent` took the actions as an array of `RemoteAction1<String>`. That was a stand-in. T048 replaced the T025 `ConsumerComponent` signature with the map-based entry point of [R18](#r18-server-bridge-kinds-choice-enums-and-consumercomponent-t048-design), and T065 replaces its transitional `actions` map with `Callback`. `PlacedNode` in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/` is a stand-in too, for T077. T049 and T050 kept it and built `ScreenApplier` and the live composition on it.

An optional callback parameter is not supported yet. A probe made while the T025 text index still accepted an optional action showed that a caller that left the optional action out placed the actions `{onSelect=..., onCancel=null}`: the bridge passes the `null` on, and `ConsumerComponent` took a non-null array, so `null` did not mean "not given" as R8a says. The plugin refuses an optional callback with a compile error that names the component and the parameter (`BridgeCatalogRefusalTest`). T065 and T066 reopen it.

Not checked: `RemoteAction0` and `RemoteAction2` to `RemoteAction4`, `Callback` and its conversion (T060, T065 and T066 settle them).

## R8a. Optional and nullable parameters

Decision: the catalog says if a parameter can be left out, never what its default is, because only the app knows. In the bridge, a parameter that can be left out is nullable with `null` as its default, and `null` means "not given": nothing is sent and the app's own default applies. A value or choice parameter whose type is nullable in the app is marked `nullable` in the catalog and stays nullable in the bridge.

Checked by T025 on 2026-11-16, for a nullable optional text and a nullable optional slot, both with `null` as the default:

- Both are created, callers can leave them out, and the result compiles and composes. A node placed with them left out holds only the required value and has no slot node.
- A text that has a default in the app and a type that is not nullable, such as `title: String = "Welcome"`, takes the same shape in the bridge. `BridgeCompositionTest` proves that a call that leaves it out sends no value. The app does not use its own default yet: a created renderer calls `placed.text` for every parameter, so it throws when the value is absent. T055 changes that.
- The default value of a created parameter is not `null` by itself. FIR gives it a placeholder, and a caller that leaves the parameter out gets `java.lang.Throwable: Stub for declaration generated by Plugin[BridgeKey(catalogVersion=1)]` at run time. The compile still succeeds. All 5 composition tests failed with that message until the IR step set each optional parameter's default to `null`.
- Because of that, a compile-only test cannot guard defaults. A test for them has to run the created function.
- The nullable slot type is `ComposableFunction0<Unit>?` with the `@Composable` type attribute. Removing the attribute changed no test result, so the experiment does not show whether it is needed, and T048 decides. A slot created as a plain `() -> Unit` with the attribute also passes all the tests. A plain `() -> Unit` without the attribute fails the caller that puts a bridge call in the trailing lambda: `GreetingAllParametersCaller.fixture.kt:14:9 @Composable invocations can only happen from the context of a @Composable function`.

Not checked: a required parameter whose type is nullable in the app, sent as an explicit nothing; nullable types in the catalog (the catalog experiment rejected them, by its own choice).

## R8b. Slots that pass arguments

Decision: such a slot is described in the catalog and cannot be filled until remote composables exist. An optional one gets no bridge parameter. A component with a required one cannot be placed: its bridge function is created so the name resolves, every call and every reference to it is a compile error that names the composable and the slot and says that slots with arguments are not supported yet, and the function throws the same message if it is ever composed.

Consequence for the first samples: the owner's `PaymentSection` and `CameraScanner` examples both have a required slot with arguments, so the samples of this feature use components with values, callbacks and slots without arguments.

Checked by T026 on 2026-11-17, in the compile tests of `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/producer/UnplaceableComponentTest.kt` and the run test of `UnplaceableBridgeRunTimeTest.kt`, on Kotlin 2.4.21:

- The error is reported by a FIR checker of this plugin, `fir/UnplaceableBridgeCheckers.kt`, registered with `FirAdditionalCheckersExtension`. It checks function calls and callable references, and reports `BridgeDiagnostics.UNPLACEABLE_COMPONENT`, a diagnostic of this plugin in `diagnostic/BridgeDiagnostics.kt`. The message is only the chosen text: `The composable 'PaymentSection' cannot be placed from the server: its required slot 'methodPicker' receives arguments, and slots with arguments are not supported yet.` The tests assert that an error line ends with that whole text, and a run with the message cut to the last words fails 5 of the 10 tests in `UnplaceableComponentTest` and the run time test.
- The compiler does not use `@Deprecated` or any compiler-owned error for this, so no compiler words come before the text.
- The bridge function carries `@UnplaceableBridge(message)`, an annotation of the producer library with binary retention, put there by `fir/UnplaceableBridgeMarker.kt`. The checker reads the message from that annotation. It reads it the same way from the function created in the same module and from the compiled bridge of another module, so the checker has no list of components of its own.
- In the module that creates the bridge, these fail with the message: a call with a trailing lambda, a reference `::PaymentSection`, and a call with wrong arguments. The bridge name still resolves, with no unresolved reference, and a placeable component in the same catalog is not affected.
- A module that depends on the bridge module gets the same error for a call and for a reference when the plugin runs there with `mode=check`. A call to a placeable bridge from that module compiles.
- `mode=check` is a third value of `CompilerPluginMode`, next to `consumer` and `producer`, chosen by the owner. In it the plugin registers only the checker and creates no bridge. The command line gives it the same parsing and the same error text as the other two, and an unknown mode lists `check`. In `mode=producer`, the checker runs in every compilation, with or without a catalog, and only bridge creation needs a catalog: a caller compiled with `mode=producer` and no catalog still gets the error when calling an unplaceable bridge from another module, and a caller compiled with `mode=producer` and its own catalog gets the error for the other module's unplaceable bridge while its own bridges still resolve. The Gradle plugin never picks `check` yet: its `ssrCompose` block resolves only consumer or producer, and T047 adds the choice for modules that create no bridge.
- A module that runs no plugin is not stopped: the same caller, compiled with only the Compose compiler against the bridge module's output, compiles. That is the limit of a compile time check.
- The run time backstop: the body of an unplaceable bridge function is `error(message)` with the same text, made in `ir/BridgeBodyGenerator.kt`. A caller compiled without this plugin was run through a composition, and the exception it threw had that message as its root cause. The test calls the caller by reflection from a class loader over the two outputs.

Limits and not checked:

- `FirAdditionalCheckersExtension`, the checker base class, `getAnnotationWithResolvedArgumentsByClassId` and the diagnostic factories are public and compile without a warning, but the Kotlin documentation for FIR plugins (`docs/fir/fir-plugins.md`) only describes the extension point, and compiler plugins have no stability promise. Check them at each Kotlin upgrade.
- Whether `@Suppress` turns this error off: not checked. The owner chose not to try it.
- Not checked: whether the IDE shows the error; any Kotlin version other than 2.4.21; the removal of `mode=check`, which T047 decides. [R16](design/R16-scale-and-build-performance.md#named-bridges-in-the-real-plugin) found that created bridges no longer need it. The compile time the checker adds is measured in R16.
- The plugin refuses an optional slot with arguments with a compile error, so such a slot, which gets no bridge parameter, is not made yet. A component with two required slots with arguments names only the first. T076 does both.
- The plugin's `SlotOfText` kind is a required slot whose content receives one text, created as `ComposableFunction1<String, Unit>`. T076 builds the type from the arguments in the catalog.

## R8c. Where a part comes from in a project with variants

Decision: a part belongs to one compilation. Each Android variant has a catalog version, the project's by default, and the check compares the variant's bundle with the saved bundle of its version. A flavor with different marked composables sets its own version. The compiler plugin writes fragments in a folder per compilation. A marked `expect` and `actual` pair is one component.

Checked by experiment (T027), in a Kotlin Multiplatform module with an Android target and two product flavors, `free` and `paid`, on AGP 9.5.1 and Kotlin 2.4.21:

- Product flavors next to the Kotlin Multiplatform plugin only work with `android.builtInKotlin=false` and `android.newDsl=false` in `gradle.properties`. Without them AGP stops at configuration: "The 'com.android.library' (or 'com.android.application') plugin is not compatible with the 'org.jetbrains.kotlin.multiplatform' plugin since AGP 9.0", and it names these two flags as a way to "temporarily bypass this issue". With the flags AGP and Kotlin both print deprecation warnings, and AGP says the flags go away in version 10. The test fixture sets them. A real project that wants variants in a Kotlin Multiplatform module has to do the same until that changes.
- The fragments folders seen, one per variant compilation: `build/ssr/fragments/android/freeDebug` and `build/ssr/fragments/android/paidDebug`. A scratch probe, not a test, also saw `android/freeDebugUnitTest`, so test compilations get their own folders. The part step must read only the folder of the variant's own compilation. That rule is not built yet. `KmpAndroidFragmentsTest` asserts the two full paths, target segment included.
- The free folder holds `Home`, `Shared`, `Panel` and `FreeBanner`, and the paid folder holds `Home`, `Shared`, `Panel` and `PaidBanner`. A composable in `commonMain` appears in every variant's folder, as expected, because every variant compiles it.
- A marked `expect` and `actual` pair is one component in the part (R4). The `actual` must be marked too, or the compile fails (T044).
- An edit to one file leaves the part equal to a clean build's part (R4).

Probed and not covered by a test:

- The AGP plugin this repository uses, `com.android.kotlin.multiplatform.library`, has one variant only: target `android`, compilations `main` and `hostTest`, folder `ssr/fragments/android/main`. It cannot have flavors. A marked `expect` and `actual` pair compiled with it, next to a JVM target.
- A plain `com.android.library` module with product flavors and no Kotlin Multiplatform plugin runs the plugin for each variant too, with compilations `freeDebug` and `paidDebug`. Its target name is empty, so the folder has no target segment: `ssr/fragments/freeDebug`.

Not checked: the per-variant catalog version in the build setup (T092), the check of a variant's bundle against the saved bundle of its version, and what the build does when two variants share a version but have different marked composables.

## R9. One bridge per held catalog

Decision: the server project holds one saved bundle per catalog version, in `ssr/catalogs/<version>/`. Every held catalog gets its own bridge, in a package the server developer names for it in the build setup. There is no single catalog that the only bridge is created from. A composable removed in a newer catalog still exists in the bridges of the older catalogs that have it.

Rationale: versions have no order, so "newest" cannot be worked out, and the owner chose screens per catalog version (R10), which needs every version's composables to be callable. Two bridges with the same names cannot share a package, so each gets its own.

The owner decided on 2026-11-18 that there is no separate bridge module. Each server module that calls bridges holds the catalogs it needs and creates the bridges it names. A full rebuild of that module when one of its catalogs is updated is accepted. This replaces the earlier rule that bridges are created in one module and other modules depend on it.

The owner also decided that created bridge functions are internal to the module that creates them, in classes named after that module, and that the plugin finds the names a module uses by scanning the module's source folders. [R16](#r16-scale-and-build-performance) has the evidence and what is not checked yet.

Checked by T025 on 2026-11-16: two packages with the same component name in one module, created from two held catalogs (versions `1` and `2`), compile side by side and compose. Each bridge passes its own version, and a call that mixes the parameters of the two fails to compile. See R1 for the details.

The compile time and memory of 10 held catalogs of 20,000 components each are measured on the real plugin in R16. Two modules with different module names that create the same bridge compile, load on one classpath, and each runs its own bridge (`TwoModuleBridgeTest`).

Alternatives considered: one bridge from one chosen catalog, with screens adapted automatically to older catalogs. Turned down by the owner on 2026-11-15, in favour of versioned screens.

## R10. Screens per catalog version, and the guard

Decision: a server developer registers screens per catalog version:

```kotlin
val producer = Producer {
    catalog(version = "1") { screen(name = "home") { HomeScreenV1() } }
    catalog(version = "2") { screen(name = "home") { HomeScreenV2() } }
}
```

The producer serves a catalog version while screens are registered for it. An app of any other catalog version is refused at the introduction with the kind "catalog version not known or no longer supported". An app that asks for a name with no screen for its version is told the screen cannot be shown, and its session stays accepted. A server developer stops serving a version by removing its registration. `Producer` fails at once when a version or a screen name in one version is registered twice.

The guard keeps the promise that an app never receives a component its catalog does not have. Every placed component carries the catalog version its bridge was created with, as a constant in the bridge function's body. Before a screen is sent, the producer compares that version with the session's. On a mismatch it does not send the screen, tells the app the screen cannot be shown, and calls the observer with the composable, the screen and both versions. The version stays inside the producer and is not part of the message on the wire.

Consequences:

- Screens for two versions repeat their layout, because the two bridges are different functions. State and logic can be shared as plain Kotlin. This is a known cost, stated in the spec and in the user documentation.
- `LocalConsumer.current` keeps `device`, `app` and `catalogVersion`. There is nothing to ask about a composable at run time, since a screen only uses the bridge of its own version.
- The running producer holds no catalog. Callback arguments are checked against the kinds in the bridge's `Callback` and turned into the lambda's types by its conversion (R8).

Not checked: the implementation.

Alternatives considered: one bridge, automatic adaptation of a screen to an older catalog, replacements for missing composables and a run-time `has` check. Turned down by the owner on 2026-11-15: "the server would choose when to stop serving each version".

## R10a. A callback whose lambda fails

Decision: the producer runs a callback's lambda so that what it writes to the screen's state is kept only when it finishes. If it throws, those writes are thrown away, the screen is not recomposed, the session carries on, and the observer is told. The Compose runtime's snapshots allow this: the lambda runs in a snapshot that is applied on success and dropped on failure.

Not checked: that a dropped snapshot leaves the live composition untouched in every case, for example when the lambda also changed something outside snapshot state. A test in the callbacks story settles the first part. The second is a documented limit: only snapshot state is protected.

## R10b. Callbacks that arrive too often

Decision: a limit per session, 100 per second by default and configurable through the producer's limits. Callbacks over the limit are dropped and reported, and the session carries on.

## R11. Modules and targets

| Module | Kind | Targets | Depends on |
|---|---|---|---|
| `core` | Kotlin Multiplatform library | `jvm`, `android` | nothing in this repo |
| `catalog-model` | Kotlin JVM library, build time only | JVM | `core` (`CatalogVersion`, `ValueKind`, `Fingerprint` and the identifier rule) |
| `consumer` | Kotlin Multiplatform library | `android` | `core` |
| `producer` | Kotlin JVM library | JVM | `core` |
| `compiler-plugin` | Kotlin JVM | JVM | `catalog-model` |
| `tooling` | Kotlin JVM library | JVM | `catalog-model` |
| `gradle-plugin` | Gradle plugin | JVM | `tooling`, `catalog-model` (plugin id and option names) |
| `toolchain-plugin` | Kotlin toolchain plugin | JVM | `tooling`, `catalog-model` (plugin id and option names) |
| `contract-tests` | test-only | `android` host tests | `core`, `consumer`, `producer` |
| `samples/app` | its own build | Android | `consumer` and the Gradle plugin, from the root build included as a build |
| `samples/server` | its own build | JVM | `producer` and the Gradle plugin, from the root build included as a build |

The two samples are separate builds on purpose. The spec's success criterion says the sample server must build with none of the sample app's code available, sharing only the catalog.

The owner confirmed earlier that `core` has a JVM target and an Android target, and `minSdk` 23.

Checked by building (T005, 2026-11-15, Gradle 9.8.2, JDK 25 with a Java 17 target): the module shape above builds as planned. `./gradlew clean build --no-build-cache --rerun-tasks` and `./gradlew build` both exit 0 for `build-logic` and all seven modules. What the build showed:

- `core` is a Kotlin Multiplatform library with `jvm` and `android` targets, using the `com.android.kotlin.multiplatform.library` plugin. It compiles for both.
- `consumer` has only the `android` target, and Compose (runtime, foundation and UI 1.12.2) compiles in `commonMain`. A trivial `@Composable` that calls `BasicText` is in it to prove this.
- `producer`, `compiler-plugin`, `tooling` and `gradle-plugin` are plain Kotlin JVM modules. `compiler-plugin` has `kotlin-compiler-embeddable` as `compileOnly`. `gradle-plugin` passes `validatePlugins`.
- `contract-tests` is an Android-only Kotlin Multiplatform module with no main code. Its host tests live in the `androidHostTest` source set and run with `./gradlew :contract-tests:testAndroidHostTest`, which `check` and `build` also run. It depends on `consumer` (Android library) and `producer` (plain JVM library) without trouble. The test result file shows `tests="1" skipped="0" failures="0" errors="0"`.
- In AGP 9.5.1, the Android block inside `kotlin { }` is `android { }`. The older `androidLibrary { }` block still works but is deprecated. `withHostTest { }` inside it is what creates the `androidHostTest` source set. It is enabled in the `kmp-library` convention, so `consumer` and `core` also get host test tasks. Without it, Kotlin warns that `commonTest` is not connected to any compilation in `consumer`.
- The Java 17 target holds on this JDK 25 machine. `file` on `ProducerModule.class`, `ConsumerModule.class` (Android output), and `CoreModule.class` (both the `jvm` and `android` outputs) printed "version 61.0" each.
- A throwaway test in `tooling/src/test` and one in `core/src/jvmTest`, deleted afterwards, each ran under `./gradlew :tooling:test :core:jvmTest` with `tests="1" failures="0"`. So the JUnit Platform branch and the Kotlin Multiplatform `jvm` target of the `testing` convention both run tests.
- Kotlin `internal` is not visible across modules, so T003's "one trivial internal class" and T004's "a class from `consumer` and a class from `producer`" cannot both hold. `ConsumerModule` and `ProducerModule` are public. The other four trivial classes are internal.
- `CompilerPluginRegistrar` and `CompilerConfiguration.Internals` need an opt-in in `kotlin-compiler-embeddable` 2.4.21, so the trivial class in `compiler-plugin` uses `FqName` instead.
- `detekt` is in the `check` chain with its default rules and no config file (T006 adds that). It runs and passes on the four JVM modules. It reports `NO-SOURCE` for `core`, `consumer` and `contract-tests`, although `core` and `consumer` have Kotlin files in `commonMain`. The cause was not looked into. T006 has to make detekt read the Kotlin Multiplatform source folders.
- Type-safe project accessors (`projects.core`) print "Type-safe project accessors is an incubating feature." The build log also shows one Gradle deprecation, `Configuration.setVisible(boolean)`, while Gradle configures `:compiler-plugin`. What triggers it was not traced.

Checked for T022 on 2026-11-16, with Gradle 9.9.1 and JDK 25. `./gradlew :core:build :catalog-model:build detekt --rerun-tasks` exits 0 with 54 tasks executed, so the build and detekt pass for every target of `core` (`jvm` and `android`) and for `catalog-model`. The dependency reports come from `./gradlew :core:dependencies :consumer:dependencies :producer:dependencies`, which exits 0. The runtime classpath of `core` for its Android target (`androidRuntimeClasspath`) and for its JVM target (`jvmRuntimeClasspath`) holds only `kotlinx-coroutines-core` 1.11.0, `kotlin-stdlib` 2.4.21 and `kotlinx-serialization-json` 1.13.0 with its core module. It has no Android, Ktor, Netty, WebSocket or OkHttp artifact. `consumer` and `producer` reach `core` as `project ':core'`, and no line of any of the three reports names `catalog-model`, Ktor, Netty, WebSocket, OkHttp or the plugin's own group. `producer` also brings in Compose runtime 1.12.2, as T003 planned. That is not a failure, because the rule covers `core` and the `catalog-model` link only.

## R12. Versions

Checked against Maven metadata on 2026-11-15: Kotlin 2.4.21 (2.5.0 is a release candidate), Android Gradle Plugin 9.5.1, Compose Multiplatform 1.12.2, kotlinx.serialization 1.13.0, kotlinx.coroutines 1.11.0. Checked by experiment: `dev.zacsweers.kctfork:core:0.14.0` works with Kotlin 2.4.21 and the Compose compiler. The Kotlin toolchain on the owner's machine is 0.13.0.

Checked again for T001 on 2026-11-15, by downloading each `maven-metadata.xml` and searching it for the exact version. The commands were `curl -s https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-compiler-embeddable/maven-metadata.xml` and the same for `org/jetbrains/compose/compose-gradle-plugin`, `dev/zacsweers/kctfork/core`, `org/jetbrains/kotlinx/kotlinx-serialization-json`, `org/jetbrains/kotlinx/kotlinx-coroutines-core`, `app/cash/turbine/turbine`, `io/ktor/ktor-server-core` and `dev/detekt/detekt-gradle-plugin`. The Android Gradle Plugin came from `curl -s https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml`, followed by `grep -c "<version>9.5.1</version>"`, which printed 1. Every pinned version is in its metadata file: Kotlin 2.4.21 (`kotlin-compiler-embeddable`, latest tag is 2.5.0-RC), Android Gradle Plugin 9.5.1, `compose-gradle-plugin` 1.12.2, `kotlinx-serialization-json` 1.13.0, `kotlinx-coroutines-core` 1.11.0, `dev.zacsweers.kctfork:core` 0.14.0, Turbine 1.2.1 (latest), Ktor 3.6.1 (latest), detekt Gradle plugin 2.0.0-alpha.6 (latest). No version had to change. The buildconfig plugin `com.github.gmazzo.buildconfig` was checked with `curl -s https://plugins.gradle.org/m2/com/github/gmazzo/buildconfig/com.github.gmazzo.buildconfig.gradle.plugin/maven-metadata.xml`: 6.1.2 is the latest release, and it is the version in the catalog.

The metadata check does not prove every artifact exists, so `./gradlew build` resolved what the modules use: Compose runtime, foundation and UI 1.12.2 (`consumer`), `kotlinx-serialization-json` 1.13.0 (`core`), `kotlin-compiler-embeddable` 2.4.21 (`compiler-plugin`), `kotlin-test`, `kotlin-test-junit`, `kotlinx-coroutines-test` and Turbine (the host test classpath of `contract-tests`), and the detekt plugin. The kctfork and Ktor entries are in the catalog but no module uses them yet, so for those only the metadata check was done.

All versions, including the JVM target 17, `minSdk` 23 and `compileSdk` 37, are in `gradle/libs.versions.toml`. The convention plugins are Plugin classes that read them through the generated catalog accessors, and the modules apply them with `alias(libs.plugins.ssrcompose.conventions.<concern>)`, so a `grep -rnE` for the six version numbers over `build-logic`, the seven modules, `gradle/`, and the root build files finds them only in `gradle/libs.versions.toml`. The Gradle wrapper version (9.9.1) is in `gradle/wrapper/gradle-wrapper.properties`, as Gradle requires.

Rechecked on 2026-11-15 for the latest stable release of every entry in the catalog, not only that it exists. Stable means no alpha, beta, release candidate or snapshot. The sources are the `maven-metadata.xml` files of Maven Central, Google Maven and the Gradle plugin portal, the release pages of the projects, and `https://services.gradle.org/versions/current` for Gradle.

| Entry | In the catalog | Latest stable | Source | Note |
|---|---|---|---|---|
| Gradle wrapper | 9.9.1 (was 9.8.2) | 9.9.1 | https://services.gradle.org/versions/current | updated |
| Kotlin: the plugins, `kotlin-compiler-embeddable`, `kotlin-test`, `kotlin-test-junit` | 2.4.21 | 2.4.21 | Maven Central, https://github.com/JetBrains/kotlin/releases | 2.5.0 is only a release candidate. The Compose compiler plugin follows Kotlin. |
| Android Gradle Plugin | 9.5.1 | 9.5.1 | https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml | 9.6.0 is only an alpha. 9.5 needs Gradle 9.6.0 or newer, JDK 17 and supports API level 37 (https://developer.android.com/build/releases/agp-9-5-0-release-notes), which fits Gradle 9.9.1 and `compileSdk` 37. |
| Compose Multiplatform (runtime, foundation, UI) | 1.12.2 | 1.12.2 | Maven Central, https://github.com/JetBrains/compose-multiplatform/releases | 1.13.0 is only a beta. |
| kotlinx.serialization | 1.13.0 | 1.13.0 | Maven Central | |
| kotlinx.coroutines (core, test) | 1.11.0 | 1.11.0 | Maven Central | |
| kctfork (`kotlin-compile-testing`) | 0.14.0 | 0.14.0 | Maven Central, https://github.com/ZacSweers/kotlin-compile-testing/releases | Its notes say it was built for Kotlin 2.4.20. It works with 2.4.21, as the experiment above found. |
| Turbine | 1.2.1 | 1.2.1 | Maven Central | |
| detekt Gradle plugin | 2.0.0-alpha.6 | none: no stable 2.x exists | Maven Central, https://github.com/detekt/detekt/releases | alpha.6 is the newest release of the 2.0 line. Every release of `dev.detekt` so far is an alpha. |
| gradle-idea-ext (`org.jetbrains.gradle.plugin.idea-ext`) | 1.4.1 | 1.4.1 | https://plugins.gradle.org/m2/gradle/plugin/org/jetbrains/gradle/plugin/idea-ext/gradle-idea-ext/maven-metadata.xml | Published only on the Gradle Plugin Portal. |
| buildconfig plugin | 6.1.2 | 6.1.2 | https://plugins.gradle.org/m2/com/github/gmazzo/buildconfig/com.github.gmazzo.buildconfig.gradle.plugin/maven-metadata.xml | |
| Ktor (six artifacts, samples only) | 3.6.1 | 3.6.1 | Maven Central | |

Nothing but the Gradle wrapper had to move, so the set stays compatible and no entry held another back. `./gradlew build`, `./gradlew detekt` and `./gradlew :contract-tests:check` pass on Gradle 9.9.1, and the dependency reports of `core`, `consumer` and `producer` are identical to the ones on 9.8.2. `./gradlew build --warning-mode all` shows no new warning: the same two as before, the incubating type-safe project accessors and the `Configuration.setVisible(boolean)` deprecation while Gradle configures `:compiler-plugin`.

Compiler plugin APIs for top-level generation are marked experimental in Kotlin, so each new Kotlin version needs the plugin's tests to pass before it is supported.

Checked: the version of the buildconfig Gradle plugin (`com.github.gmazzo.buildconfig`) is 6.1.2, the latest release on the Gradle plugin portal and the version the owner's thunderbird repository uses. T001 added it to the catalog.

## R13. The editor

Developers must turn off `kotlin.k2.only.bundled.compiler.plugins.enabled` in the IDE registry to see created declarations, as the owner said. It is a documented setup step.

The owner tried named bridges in IntelliJ IDEA 2026.3, and [R16](design/R16-scale-and-build-performance.md#named-bridges-in-the-real-plugin) has the results. Not checked in the IDE: the enum workaround (R3) and a catalog change while the plugin is loaded. Known risks from reading the code: the index is read once per plugin load, so a catalog change is not seen until reload, and created declarations have no source to navigate to.

## R14. What carries over from the earlier draft

Still valid, and designed the same way: the handshake values and their validation limits, a neutral data model so no wire encoding is baked into the contract, a replaceable codec and connection with no transport in the libraries, one live composition per session with one global write observer shared by the process (the Compose runtime still keeps one apply observer per session, see below), an observer for reporting, and a load test for the bounds.

The cost of a state write grows with the number of live sessions. Each session has its own Recomposer, and the Compose runtime registers one apply observer in each. A write to state that a composition read is added to every Recomposer, and each one wakes. Measured on the first version of this change, before the snapshot waiter moved to its own dispatcher, so the numbers describe that code with one writer and every other screen idle, one write awaited until its new content arrived: 0.6 ms at 100 screens, 3.9 ms at 1,000, 5.2 ms at 3,000 and 5.9 ms at 6,000. No CPU was measured and 10,000 screens were not run. Inferred, not measured: this is fine at a low write rate. Inferred, not measured: the ceiling of 100 callbacks per second per session in R10b allows up to 1,000,000 writes per second at 10,000 sessions, which this design cannot serve. No realistic write rate is stated yet, so the design is not proven for 10,000 sessions. T059 and T103 now drive writes at a stated rate and report latency and CPU, so the load tests decide. The fallback, if they show trouble, is a few shared Recomposers, one per dispatcher thread, with the failure of one screen caught per screen so it does not stop its neighbours.

Validation limits, all configurable: introduction frame at most 8 KB; density above 0 and at most 10; screen width and height 1 to 100,000 pixels; language tag at most 35 characters; app version, variant and flavor at most 64 characters each with no control characters, and catalog version the folder label rule of [contracts/catalog-bundle.md](contracts/catalog-bundle.md#manifest-fields); callback arguments at most 1 megabyte in total; callbacks at most 100 per second per session. On the build side: a manifest and each part at most 16 MiB, checked before reading; part names at most 64 characters, lowercase letters, digits and hyphens, and never a Windows device name.

## R15. Decisions that become ADRs

- The compiler creates one bridge per held catalog, with the plugin order rule (R1, R2, R9).
- The catalog is a bundle: fragments per source file, a part per module and a manifest (R4).
- Build-tool plugins over one shared tooling library (R5).
- Catalogs are fetched at sync and pinned (R6).
- Module layout and targets, with the build-time `catalog-model` library (R11, R17).
- Screens per catalog version, and the guard (R10).
- Text the user reads (R19), in [ADR 0011](../../docs/adr/0011-replaceable-text-through-a-string-manager.md), and the look of the problem message (R19), in [ADR 0012](../../docs/adr/0012-problem-message-style-parameters.md).

## R16. Scale and build performance

Details: [Scale and build performance](design/R16-scale-and-build-performance.md#scale-and-build-performance).

### What the scale gate decided

Details: [What the scale gate decided](design/R16-scale-and-build-performance.md#what-the-scale-gate-decided).

### Enum classes of one catalog in two modules

Details: [Enum classes of one catalog in two modules](design/R16-scale-and-build-performance.md#enum-classes-of-one-catalog-in-two-modules).

### Who delivers what

Details: [Who delivers what](design/R16-scale-and-build-performance.md#who-delivers-what).

### Measurements

Details: [Measurements](design/R16-scale-and-build-performance.md#measurements).

### Named bridges in the real plugin

Details: [Named bridges in the real plugin](design/R16-scale-and-build-performance.md#named-bridges-in-the-real-plugin).

### What the experiments showed

Details: [What the experiments showed](design/R16-scale-and-build-performance.md#what-the-experiments-showed).

### Class file limits of a created bridge

Details: [Class file limits of a created bridge](design/R16-scale-and-build-performance.md#class-file-limits-of-a-created-bridge).

## R17. The catalog is build time only

Decision: the owner said "We don't need the catalog at the runtime, as we will use it only during the build time to generate the types." So the catalog model, its validation, the manifest and part reader and writer and the index live in a JVM library, `catalog-model`, that `tooling` and `compiler-plugin` depend on. `gradle-plugin` and `toolchain-plugin` depend on it too, only for the compiler plugin's id and option names. `core`, `consumer` and `producer` never depend on it. `core` keeps `CatalogVersion` (a label), `ValueKind` (the kinds of values), the two annotations, the handshake, the messages, the connection and `DataValue`. `catalog-model` depends on `core` for `CatalogVersion`, `ValueKind`, `Fingerprint` and the identifier rule, so each has one definition. `ValueKind` is in `core` because the producer needs it at run time to declare and check callback arguments, and `catalog-model` needs it for parameters; one list of kinds serves both, and neither module defines its own.

Rationale: principle II asks for one definition of everything both sides agree on. The catalog format still has one definition, in `catalog-model`. Keeping it in `core` would put its JSON reader and validation in every app and every server at run time, where nothing uses them. The plan records this in Complexity Tracking.

The fingerprint (`Fingerprint.of`, in `core.fingerprint`) first lived in `catalog-model` with the rest and moved to `core` with [#251](https://github.com/dev-tonholo/ssr-compose/issues/251). It is no longer only a build-time step: the producer has to check each font file against its fingerprint at start ([contracts/font-bundle.md](contracts/font-bundle.md)) and to name each font it makes from bytes by it ([ADR 0029](../../docs/adr/0029-one-font-resolver-keyed-by-file-fingerprint.md)), and it may depend on `core` only. `catalog-model` and `tooling` call the same function, so there is one definition. The cost is that every app and server now ships it, and the app does not call it. It adds no dependency: its JVM and Android code each call the platform's `MessageDigest`.

Consequences: the running producer cannot look anything up in a catalog. It checks the session's catalog version against the versions it has screens for (R10), and callback arguments against the kinds and the conversion in the bridge's `Callback` (R8).

Catalog code written in `core` before this decision is moved into `catalog-model` by T113, except `ValueKind`, which stays in `core` and moves from `core/catalog/` to `core/data/`.

## R18. Server bridge kinds, choice enums and ConsumerComponent (T048 design)

Details: [Server bridge kinds, choice enums and ConsumerComponent (T048 design)](design/T048-server-bridge-kinds.md#server-bridge-kinds-choice-enums-and-consumercomponent-t048-design).

## R19. Text the user reads and the look of the problem message (#196)

Details: [Text the user reads and the look of the problem message (#196)](design/R19-problem-message.md#text-the-user-reads-and-the-look-of-the-problem-message-196).

### What the user reads today

Details: [What the user reads today](design/R19-problem-message.md#what-the-user-reads-today).

### Probes

Details: [Probes](design/R19-problem-message.md#probes).

## R20. Server-rendered content (#194)

Details: [Server-rendered content (#194)](design/R20-server-rendered-content.md#server-rendered-content-194).

### The principle I gate

Details: [The principle I gate](design/R20-server-rendered-content.md#the-principle-i-gate).

### Impact on T048, spec 001's tasks and the feature order

Details: [Impact on T048, spec 001's tasks and the feature order](design/R20-server-rendered-content.md#impact-on-t048-spec-001s-tasks-and-the-feature-order).

### Owner decisions of the second round

Details: [Owner decisions of the second round](design/R20-server-rendered-content.md#owner-decisions-of-the-second-round).

### Scenes and threads

Details: [Scenes and threads](design/R20-scenes-and-threads.md#scenes-and-threads).

### A state written while a composition is open (#414)

Details: [A state written while a composition is open (#414)](design/R20-scenes-and-threads.md#a-state-written-while-a-composition-is-open-414).

### Text gate (T123)

Details: [Text gate (T123)](design/T123-text-gate.md#text-gate-t123).

### Text measured on the device (#194)

Details: [Text measured on the device (#194)](design/R20-text-measured-on-the-device.md#text-measured-on-the-device-194).

### Text laid out by layoutlib (#194)

Details: [Text laid out by layoutlib (#194)](design/R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194).

### An engine of our own on Compose foundation (#194)

Details: [An engine of our own on Compose foundation (#194)](design/R20-text-engine-on-foundation.md#an-engine-of-our-own-on-compose-foundation-194).

### L2b-3, server text measured by the layoutlib engine (#194)

Details: [L2b-3, server text measured by the layoutlib engine (#194)](design/R20-text-engine-l2b-3.md#l2b-3-server-text-measured-by-the-layoutlib-engine-194).

### Waking and fonts for live sessions (#241, #242)

Details: [Waking and fonts for live sessions (#241, #242)](design/R20-waking-and-fonts.md#waking-and-fonts-for-live-sessions-241-242).

### T124 part B, the switch-over (#194)

Details: [T124 part B, the switch-over (#194)](design/T124-switch-over.md#t124-part-b-the-switch-over-194).

### T125, app components as holes (#194)

Details: [T125, app components as holes (#194)](design/T125-app-components.md#t125-app-components-as-holes-194).

### One frame in flight and a confirmed show (#344, #346)

Details: [One frame in flight and a confirmed show (#344, #346)](design/R20-one-frame-in-flight.md#one-frame-in-flight-and-a-confirmed-show-344-346).

#### Reconciling and working by change (#343)

Details: [Reconciling and working by change (#343)](design/R20-working-by-change.md#reconciling-and-working-by-change-343).

##### T149 (#459): the confirmed form is prepared off the main thread

Details: [T149 (#459): the confirmed form is prepared off the main thread](design/R20-working-by-change.md#t149-459-the-confirmed-form-is-prepared-off-the-main-thread).

#### Placing only near the viewport (T141, #343)

Details: [Placing only near the viewport (T141, #343)](design/T141-placing-near-the-viewport.md#placing-only-near-the-viewport-t141-343).

#### Stable layout when nothing moves (T150, #343)

Details: [Stable layout when nothing moves (T150, #343)](design/T150-stable-layout.md#stable-layout-when-nothing-moves-t150-343).

#### A layer per scroll row (T151, #343)

Details: [A layer per scroll row (T151, #343)](design/T151-layer-per-row.md#a-layer-per-scroll-row-t151-343).

#### A short child loop (T152, #343)

Details: [A short child loop (T152, #343)](design/T152-short-child-loop.md#a-short-child-loop-t152-343).

#### Drawing interface for the child lambda (#444)

Details: [Drawing interface for the child lambda (#444)](design/R20-child-lambda-drawing.md#drawing-interface-for-the-child-lambda-444).

### Probes

Details: [Probes](design/R20-probes.md#probes).

### Device checkpoint for story 1 (T148, #374)

Result: not accepted yet. The fixture and the server screen work on the emulator and the tablet, and the server's text update shows without reopening the screen on both. Scrolling is shown on the emulator only. On the emulator the last box, Section 20, is cut off at the bottom of the screen, so full content visibility is not passed. The accessibility criterion is still open, because no navigation with an accessibility service was recorded. T148 stays open.

Revision: `399508eb4efc13d2276c3ff93b7e58bd9044bffe` (origin/main). The fixture and the server screen came in with [#393](https://github.com/dev-tonholo/ssr-compose/pull/393), squash commit `aca2d35f` on main.

Devices:

- An Android 16 emulator (medium_phone image). It covered the fixture, the text and boxes, a scroll that showed Sections 9 to 20 with Section 20 cut off, and the live update.
- A Samsung SM-P615 tablet on Android 16 (API 36). UI Automator dumps of the sample window show server updates 3, 13, 15 and 19 while the app stayed open. The section positions did not change across those dumps. The swipe inputs sent to the tablet are not written down in the evidence folder, so why the list did not move is not known.
- A Moto G6. TalkBack was on for part of the run.

The evidence is in `.crew/qa-t148`, a local QA artifacts directory that is not part of the repository. The file names below are from that directory.

Criteria, from T148 and [quickstart step 1a](quickstart.md#1a-story-1-the-server-renders-a-screen):

| Criterion | State | Evidence |
|---|---|---|
| The `emptyCatalog` fixture and the matching `server-only` screen | Met | #393 is merged. The flavor opens `server-only` with empty bindings. |
| Server text and boxes show | Met on the emulator and the tablet | `story-1-after-wait.png` shows "Server update 9" and Sections 1 to 12 in bordered boxes. `p615-uia/dump-1.xml` has "Server update 3" and Sections 1 to 10. |
| Scroll to the remaining content, in order | Partly met on the emulator. Full content visibility not passed. | `story-1-scroll-1.png` shows Sections 9 to 20 in order, and Section 20 is cut off at the bottom edge of the 1080 by 2400 screenshot. `story-1-scroll-end.png` is the same frame as `story-1-scroll-1.png`, so the second scroll did not move the list. In `layout-flat.txt`, the Section 20 text is at [84,2295][305,2351]. With the fixture's 16 dp padding and 64 dp minimum box height, the box bottom is about 2421 px and the list content about 2463 px, which is 63 px below the 2400 px screen. That equals the height of the status bar window in `layout-top-a.txt`. This matches the Viewport limit in [docs/limitations.md](../../docs/limitations.md#viewport) (issue #340), and the fixture hits it because `MainActivity` applies `safeDrawingPadding()`. That is a likely cause, not something this run proved. On the tablet, `dump-3-scrolled.xml` and `dump-4-scrolled.xml` show Section 1 at the same bounds as `dump-1.xml`, [48,134][160,166], while the container reports scrollable true. The Moto G6 run did not capture a scroll. |
| The server's text update shows without reopening the screen | Met on the emulator and the tablet | The tablet dumps show updates 3, 13, 15 and 19 in one open activity. The emulator shows all four updates in its files: 2 in `story-1-first.png`, 9 in `story-1-after-wait.png`, 36 in `layout-top-a.txt` and 39 in `layout-top-b.txt`. |
| An accessibility service can read the text | Open | Quoted from [spec.md](spec.md), User Story 1, scenario 4: "When the user navigates it with an accessibility service, Then the service can read that text." See the next part. |

Two kinds of accessibility evidence were captured. Navigation with a service was not recorded.

- OS accessibility node evidence. This is what the accessibility tree gives a service. On the tablet, the UI Automator dumps list the server text as nodes. On the emulator, `layout-top-a.txt` lists "Server update 36", and `layout-flat.txt` lists Sections 8 to 20. This shows the text is in the tree. It does not show that a service moved onto it or read it.
- TalkBack on the Moto G6. TalkBack was on, and the screenshot `moto/talkback-on.png` shows the focus highlight on the server-rendered text "Server update 14". No navigation sequence was captured, and `talkback-focus-1.txt` lists the windows only, not the focused node. The speech logs at 19:34:05 and 19:34:10 do not identify that screenshot or the words spoken.
- TalkBack on the tablet. TalkBack was on in the accessibility dump. The focus highlight in `talkback-focus.png` is on the volume panel at the right edge, not on the server text. The audio logs do not establish whether any speech was audible.
- The emulator. No accessibility service was enabled or installed, so the emulator is not evidence for this criterion.

The secure settings read `accessibility_enabled` 0 before and after each run on the tablet and the Moto G6.

Commands and exit codes:

- Emulator, from the run report: `./gradlew ... :producer-text-layoutlib:publish` exit 0, `./gradlew -p samples/app ... assembleEmptyCatalogDebug` exit 0, `adb reverse tcp:8788 tcp:8788` exit 0, `android run ... --activity=dev.tonholo.ssrcompose.samples.app.MainActivity` exit 0, `android screen capture` exit 0, `android input tap 'text=Wait'` exit 0, which closed a "System UI isn't responding" dialog that covered the app on first launch (`story-1-first.png`) and did not return during the run, `android input scroll --dir=down` exit 0, `android layout --flat` exit 0, `adb logcat -d -s SsrSession:D` exit 0 with no lines, `settings get secure enabled_accessibility_services` exit 0 with `null`, and `pm query-services` exit 0 with no service found.
- Tablet and Moto G6: the evidence folder has no exit codes for their `adb`, `android` and `settings` commands. They were not run again for this record.
- The tablet and Moto G6 server logs record Gradle's `run` task failing with exit 143 (killed) after the server was stopped. The emulator's server log records no exit code.

Proposed disposition: keep T148 unchecked. Full content visibility is not passed, because Section 20 is cut off on the emulator. The owner needs to decide whether that cut-off is accepted under issue #340 or fixed first. The accessibility criterion needs evidence that an accessibility service navigated to the server text and read it, such as a focus sequence that lands on the text and the text the service reports for that node. Audio is not required. Tree dumps show that the text exists, but not that a service navigated to it.

#### Candidate TalkBack runs (#340 slice 1, 2026-12-19)

These runs are candidate evidence on [PR #453](https://github.com/dev-tonholo/ssr-compose/pull/453), a draft that is not merged, and they keep the run above as it was recorded. The T148 acceptance evidence is present on this candidate: focus order, the text of each focused node, and bounds that match the screenshots. T148 stays unchecked until a landed revision carries it. Both runs used the app and the server at `7808901686882f4976b8ce07bbf21822e5a15285`, on base `6a9c01d3`, with the `emptyCatalog` debug APK not rebuilt (SHA-256 `829021ab32025c3323960c6e2ab2f664d26c3e52ad3d4ec3dcb3578428d91f91`), on a Samsung SM-P615 with API 36, gesture navigation, dark theme and TalkBack 17.2.0.1032531236. TalkBack moved only with a temporary virtual touchscreen from the QA script `walk.py`, because `adb shell input swipe` and Alt+Right did not move focus. This departs from the project rule to use `android input` for gestures.

- First run: TalkBack focused the server text, then each box from Section 1 to Section 20 in order, and then the server text again, and the list scrolled on its own both ways. From TalkBack's focus outline, not a layout dump, Section 20's text top was 1056 px and its box bottom 1152 px, which is 1200 px minus the 48 px bottom inset. At each end of the list, one more swipe kept focus and moved the list 20 px, and the next wrapped to Section 11 at the end and Section 10 at the start. The wrap was not compared with main, so it is neither a defect nor cleared.
- Node text follow-up: a small standalone observer app, built with no Gradle and no repo sources (SHA-256 `5d0404babd592fd4ccb20c4845cd33f7410892013f28899d17e19cf51ad8da95`), read each accessibility focus event of the sample app through UiAutomation. It got 41 reports from one connection and 40 swipes: report 1 was the ticker, "Server update 6", at connect, reports 2 to 21 were Sections 1 to 20 from 20 next swipes, reports 22 to 40 were Sections 19 to 1 from 19 previous swipes, and report 41 was the ticker, "Server update 42", from one last previous swipe. Each swipe gave one event with its node focused, none skipped or repeated. The text is the focused node's own text, since each event's text list was empty. The event bounds match the focus outline in the screenshots, with Section 20 at [48,1076][175,1108] and the last ticker at [24,66][227,98].
- Limits: the text is what Android reports for the focused node, read by a second client, not TalkBack's own output. No TalkBack speech or audio was recorded, so audible speech is not shown. Report 1 has no paired screenshot, and the follow-up did not repeat the wrap at the ends. The accessibility stream was at volume 1 of 15, not muted, and was not verified silent. TalkBack was turned off after each run, `accessibility_enabled` read 0 before and after, and the secure settings were the same before and after the follow-up.

Receipts are under `.crew/340-slice1/qa/`. The first run is in `374-accessibility/`, with `09-walk-start.png`, `walk/forward-sheet.png`, `walk/forward-30.png` (Section 20 fully visible) and `walk/backward-sheet.png`. The follow-up is in `374-service-text/`, with `report.md`, `observer-output.txt`, `walk-forward.txt`, `walk-backward.txt`, `accessibility-state.txt`, `before-secure.txt`, `after-secure.txt`, `walk/forward-sheet.png`, `walk/backward-sheet.png`, `walk/forward-20.png` and `walk/backward-20.png`.

### #340 slice 1 device verification (PR #453)

This record is older evidence, taken on or before 2026-12-19, on head `7808901686882f4976b8ce07bbf21822e5a15285` over base `6a9c01d3628df9e9876a08bf02cb615314f74ea5`, before the [repair below](design/R20-first-open-viewport.md#340-slice-1-first-open-viewport-repair-pr-453), so it does not accept the repaired head. The viewport checks passed on all three devices. The raw full consumer device suite is NO-GO under the QA rules: 2 tests failed on each of two devices, and all four are baseline failures that also fail on the base, separate from the slice 1 regression assessment and not counted as passing. Code re-review round 2 passed on this head with no device run (`.crew/340-slice1/re-review/report.md`). This record does not say the PR is merged or fully checked.

Host counts on the head with `--rerun`, each with 0 failures and 0 skipped: `:consumer:jvmTest` 445, `:consumer:testAndroidHostTest` 418, `:contract-tests:jvmTest` 6 and `:contract-tests:testAndroidHostTest` 24. On the Moto G5 and the Pixel 7 Pro, `SsrScreenViewportDeviceTest` passed 1 of 1, and the full consumer device suite ran 96 with 94 passed, 2 failed and 0 skipped. `am instrument` exits 0 even with failures and writes no result XML, so the counts come from its output. Each failure reruns alone with `adb -s <serial> shell am instrument -w -r -e class <class>#<method> dev.tonholo.ssrcompose.consumer.test/androidx.test.runner.AndroidJUnitRunner`, and each failed the same way on the head and on the base:

| Device | Test | Issue | Failure |
|---|---|---|---|
| Moto G5 | `SsrScreenProblemTest`, failed read in a dialog | [#189](https://github.com/dev-tonholo/ssr-compose/issues/189) | line 183, expected true |
| Moto G5 | `SsrScreenProblemTest`, failed read in a popup | [#189](https://github.com/dev-tonholo/ssr-compose/issues/189) | line 198, expected 1, was 0 |
| Pixel 7 Pro | `ScrollAccessibilityTest`, a thousand rows | [#451](https://github.com/dev-tonholo/ssr-compose/issues/451) | rows 995 to 999 expected, 994 to 999 got |
| Pixel 7 Pro | `ScreenProblemMessageTest`, more space than the message | [#452](https://github.com/dev-tonholo/ssr-compose/issues/452) | 320.0 dp expected, 319.99997 dp got |

| Device | Model and API | Screen | Navigation | Top and bottom inset (px) | Theme |
|---|---|---|---|---|---|
| Moto G5 | API 27 | 1080 x 1920 | three-button | 72 and 144 | light |
| Pixel 7 Pro | API 37 | 1440 x 3120 | gesture | 144 and 71 | light |
| SM-P615 tablet | API 36 | 2000 x 1200, landscape | gesture | 42 and 48 | dark |

The sent viewport is read from `OpenScreen` through a local relay, `wire_relay.py`, into `wire.log`, because the sample server does not log it, and no source was edited to log it. Each cold start force-stops first, with no touch or rotation, and is timed until server text appears in a layout dump, so it includes dump time. Every cold start passed.

| Device, screen | Sent (dp) | Expected height from layout (px) | Cold launches | Time (s) |
|---|---|---|---|---|
| Moto G5, `server-only` | 360 x 568 | 1704 = 1776 - 72 | 5, plus 1 fresh install | 3.67 to 3.74 |
| Moto G5, `home` | 360 x 520 | 1560 = 1776 - 216 | 6, the first a fresh install | 3.94 to 4.17 |
| Pixel 7 Pro, `server-only` | 484.03 x 976.47 | 2905 = 3049 - 144 | 6, the first a fresh install | 1.51 to 3.28 |
| Pixel 7 Pro, `home` | 484.03 x 928.40 | 2762 = 3049 - 287 | 6, the first a fresh install | 1.51 to 1.59 |
| Tablet, `home`, dark | 1333.33 x 692 | 1038 = 1152 - 114 | 5, no fresh install | 3.17 to 4.56 |

Section 20 at the end of `server-only` sits above the bottom inset. On the Moto G5 the scroll bounds are [0,72][1080,1776] and the text top is 1584 px, the bottom of the bounds minus 64 dp. On the Pixel 7 Pro they are [0,144][1440,3049] and the text top is 2859 px, against an expected 2858.6 px. That check ran once per device, and per launch the sent size and the scroll bounds match in the saved cold dumps. On `home`, in light theme on both phones and in dark theme on the tablet, the switch row, the app panel and the ticker show, the last text sits above the bottom inset, and nothing needs scrolling.

Not run: accessibility service navigation on these devices, which has its own record above; live resize and keyboard growth, the accepted slice 1 limit; dark theme on the three-button device; `server-only` on the tablet; the contract-tests device tests; and any emulator. Two observations outside #340 were not compared with base: in dark theme the tablet sample keeps a light background, so the white status bar icons do not show (`live/tab-home-dark-cold5.png`), and the Moto G5 `home` panel title reads "From th..." (`live/g5-home-cold5.png`). A running `android layout` helper set `accessibility_enabled` to 1, so it was stopped, and the tablet and the Pixel read 0 afterwards. The Pixel's value before the run was not recorded.

Receipts are under `.crew/340-slice1/qa/`: `report.md`; `g5-viewport-test.txt` and `p7-viewport-test.txt`; `g5-suite.txt` and `p7-suite.txt`; `g5-rerun-head.txt`, `g5-rerun-base.txt`, `p7-rerun-head.txt` and `p7-rerun-base.txt`; `wire.log`; `server.log`; `driver-output.txt`; `drive.py` and `wire_relay.py`; `build-*.txt`; and screenshots and layout dumps in `live/`, such as `live/g5-empty-end.png`, `live/p7-empty-end.png` and `live/g5-home-server-cold1.png`. Hashes: sample `emptyCatalog` debug `829021ab32025c3323960c6e2ab2f664d26c3e52ad3d4ec3dcb3578428d91f91`; sample current debug `b6908547b79d64a892af685ea70b2f5d711ab8dee83a23ba882a1de824d1a6b6`; consumer device test on head `392d5d54144327e15187913c4d0fe9497a791b4c7ce1a980719e5dab7238364e`; consumer device test on base `4292bf2359d1e0fca3be195763a6b1bcfb25d9fb6ce01ae43f56aa5bfc209543`.

### #340 slice 1 first-open viewport repair (PR #453)

Details: [#340 slice 1 first-open viewport repair (PR #453)](design/R20-first-open-viewport.md#340-slice-1-first-open-viewport-repair-pr-453).

#### Repaired build device checks (2026-12-19)

Focused device QA passed on `c98f941fb9358e30a7daf829a58d76ac7aa150c1`. `SsrScreenViewportDeviceTest` ran and passed one test each on the Moto G5 (API 27) and Pixel 7 Pro (API 37). Both phones passed all 12 cold starts across `server-only` and `home` within 10 seconds. Live updates appeared without reopening the screen, and every `OpenScreen` viewport matched its earlier device and screen value. Section 20 and its border were fully visible above the bottom inset on both phones. The full device suites were not repeated on this revision. The four earlier baseline failures remain tracked in #189, #451 and #452.

The SM-P615 (API 36) returned 41 reports of text from the nodes TalkBack focused. Focus moved from the ticker through Sections 1 to 20 and back to the ticker, with one report for each of the 40 swipes after the initial focus. Reported bounds matched the screenshot outlines. The observer read the node text through Android accessibility, and speech was not recorded. The tablet's `server-only` viewport was 1333.3334 x 740 dp. The run used the `emptyCatalog` APK with SHA-256 `26a218cabb6150eae942337ba1e2367a7aa2949b22394a8f67e8d0ec12619729`. All three devices were restored and released.

Receipts are under `.crew/340-slice1/qa-repair-final/`, including `report.md`, `wire.log`, both viewport test outputs, `observer-output.txt`, the phone screenshots in `live/` and the tablet focus sequence in `walk/`. T148 has passing evidence on this candidate and stays unchecked until the landed revision is reconciled.

#### Retry repair device check (2026-12-19)

The Moto G5 (API 27) passed focused QA on `f3729a174a5fe38a894102e7350f94a011792c0a`, stacked on `f308eb031de45ddcb2570373c5fce07693bebb86`. `SsrScreenViewportDeviceTest` passed one test. Three cold opens each sent `360 x 568 dp` for `server-only` and `360 x 520 dp` for `home`. The ticker updated in the same session and Section 20 stayed above the bottom inset.

In a disposable fixture using the reviewed consumer and producer, retry after a 64 dp problem sent one `OpenScreen` at the parent-constrained `300 x 400 dp`. Reconnect after a server restart sent one open at the same size. Retrying while collapsed to 0 dp kept the last usable `300 x 400 dp` viewport. The late-response races are covered by the committed JVM regressions. The device run covered the viewport and retry scenarios above. The earlier TalkBack result remains recorded separately, and T148 stays open until the landed revision is reconciled.

Receipts, including the exact APK pins, wire logs and screenshots, are in the local archive at `.crew/archives/spec-0001-2026-12-19/fix-340-measure-screen-viewport/qa-retry-final/`.

The three device records above are older evidence, from 2026-12-19 or earlier, on the Moto G5, the Pixel 7 Pro and the SM-P615, each on the revision it names. All three predate the fix `fix(consumer): keep a retry made for a newer problem` (`6197042`) and the rewritten `SsrScreenViewportDeviceTest`, so none of them ran the retry epoch fix or the current test. With the fix, a retry request carries the count of answers its problem was made for, so a retry for a newer problem is kept and a second tap for one problem is not. The current `SsrScreenViewportDeviceTest` is the padded-viewport test rewritten to control its outer size and density. The record below covers the current pair.

#### Current stack device check (2026-12-20)

The Moto G5 passed physical QA with verdict GO on parent `8bb40aa298fe53fec17f3cafbb1dcf14b678c708` and child `38df324013d9c42ab391161a24d59293c96ee730`. The APKs were built on Linux, and the sample and retry servers ran on Linux behind an SSH tunnel and wire relays. The device was a Moto G5 (`0032283486`, API 27, `1080x1920`, density `480` / `3.0`) with `accessibility_enabled=0` and `window_animation_scale=1.0`. Its crash log was empty, and it was cleaned up and released.

- `SsrScreenViewportDeviceTest`, run with `am instrument`, passed 1 of 1 in 2.52 s.
- Sample `emptyCatalog`: 3 of 3 cold opens sent `360.0 x 568.0 dp`, in 6.64 s, 4.32 s and 4.02 s. The `ScrollView` was `[0,72][1080,1776]`, and `Section 20` was `[96,1584][350,1647]`, above the bottom inset.
- Sample `current` (`home`): 3 of 3 cold opens sent `360.0 x 520.0 dp`, in 4.08 s, 4.08 s and 3.89 s. The switch row was `[0,72][1080,216]`, `"Sample home"` was `[48,264][488,349]`, and the live ticker advanced from `0` to `7`.

In a disposable retry fixture with a `300 x 400 dp` parent and a `64 dp` Problem:

- Accepted-session retry (`retry-once`): the first `OpenScreen` on `conn=1` sent `300.0 x 400.0`. `Unavailable` measured `900x192 px` (`300.00x64.00 dp`). A single retry `OpenScreen` on the same `conn=1` sent `300.0 x 400.0`, and the screen recovered on `conn=1 attempt=2 run=1` at `900x1200 px`.
- Reconnect after a server restart (`reconnect-ok`, run 1 to run 2 through `SSRCOMPOSE_QA_RUN_ID=2`): `ConnectionEnded` measured `900x192 px` (`300.00x64.00 dp`). Retry measured the loading layout (`0x1200 px`) before opening `seq=2`. A single `OpenScreen` on `conn=3` sent `300.0 x 400.0`, and the screen rendered `Server run #2`.
- Collapsed fallback (`retry-once`): the host collapsed to `300 x 0 dp` (`900x0 px`) during `Unavailable`. The external Retry sent a single `OpenScreen` on `conn=4` that kept the last usable `300.0 x 400.0`. Expanding the host restored `900x1200 px`.

The double-tap and newer-error scheduler races stay covered by the committed JVM tests, because the disposable fixture recovers on attempt 2 or run 2. Rebasing onto `main` at `30ca2e4` and folding the commits left every `#453` and `#454` Kotlin file byte-identical to `8bb40aa` and `38df324` when the Moto G5 ran. After that run, `#453` also added the one-line stale-retry guard (`answers != documents.answers`) with its JVM regression test, and `#454` expanded the intrinsic-width JVM test to cover `IntrinsicSize.Min`. `#453` also made the error UI's retry in `SsrScreen` do nothing once a screen has replaced the problem, with a JVM regression test. The first guard narrows when a stale retry is taken in `ConsumerSession.answerRetries`; the committed JVM regression tests cover both guards, not that earlier device run, and none of these changes alters viewport geometry. No Gradle command ran on the Mac during this QA run. The earlier TalkBack evidence on the SM-P615 (API 36) stays recorded separately above. T148 stays open until verification on a landed revision, and #340 stays open for slice 2, the live viewport resize.

APK SHA-256 values:

- `consumer-androidTest-38df324.apk`: `3b6b5defe1a4933ec24179b083a28f9d8e672f55fe6947233e56affe9882fcfb`
- `sample-sample-app-current-debug.apk`: `cfd62f1851ec14c27cee70349b722043fe5fdd16fbc58140fe94285d6fde9c57`
- `sample-sample-app-emptyCatalog-debug.apk`: `4594b87976adce3fb89a3fc47b1b0f8c40bb333259879cab6374c592bf8d1f4b`
- `qa-retry-app-38df324.apk`: `1e9dce22b74bb50fa799d4fd226f6f85ac1eaec762212b0ae6b7a37811e9734e`

The local receipt is `.crew/340-repair-physical-qa/report.md`.

#### T148 result on the landed revision

Result: accepted. T148 is ticked in [tasks.md](tasks.md).

Revision: `0b5e3750`, on `main`. Device class: a Pixel 7 Pro running Android. The raw screenshots are not kept in the repository. The local receipt is `.crew/374-talkback/QA-REPORT.md`, with these captures in `.crew/374-talkback/shots/`:

- `fwd-01-server-update.png` and `fwd-02-section-1.png`: the first screen, server text and boxes.
- `fwd-15-section-14-after-scroll.png`: the list after it scrolled.
- `fwd-21-section-20-last.png`: Section 20, its whole box above the bottom inset.
- `update-a-server-update-3.png` and `update-b-server-update-13.png`: the server-driven update on the same node.

An earlier layout check on the #461 head `438a1ab6` is in `.crew/461-phone-final/QA-REPORT.md` (`t148-end.png`, `t148-end-layout.json`: the Section 20 box ends 48 px above the navigation bar).

What passed:

- Layout: the server text and boxes show as designed.
- Scroll: the list scrolls to the remaining content, and TalkBack scrolls it down to Section 20.
- Server update: the server-driven text update shows without reopening the screen.
- Accessibility: a TalkBack walk read the server update and Sections 1 to 20 in visual order, with no skips and no repeats. The accessibility tree read matched the text on screen.

One limit: TalkBack does not announce a text update by itself. The new value is read when focus returns to the node.

The earlier notes in this section stay as they were recorded.

### Guardrails proposed for the rules

Details: [Guardrails proposed for the rules](design/R20-server-rendered-content.md#guardrails-proposed-for-the-rules).

## R21. Immutable collections for UI inputs (#294)

The owner chose the full scope on 2026-11-30. Every composable parameter and UI state in `producer` and `consumer` changes. So do core's types those composables read, and `ConsumerComponent` with the calls the compiler plugin generates. This is a breaking change. [ADR 0033](../../docs/adr/0033-ui-inputs-use-immutable-collections.md) records the choices.

Checked on 2026-11-30:

- Maven Central's latest release of `org.jetbrains.kotlinx:kotlinx-collections-immutable` is 0.5.2, from August 2026. The project README marks it Alpha.
- `org.jetbrains.compose.runtime:runtime:1.12.2` depends on `androidx.compose.runtime:runtime:1.12.1`.
- `androidx.compose.runtime:runtime-annotation:1.12.1` publishes `jvm` and `android` variants.

Not checked, and slice A proves both:

- that the Compose compiler reads `@Immutable` on a class from a module it did not compile;
- that `@file:UseSerializers` reaches type arguments nested inside a property's type.

### What changes

Every collection below becomes `ImmutableList` or `ImmutableMap`. Signatures never show a `Persistent*` type.

- In `core`:
  - `DocumentNode`: `Box.children`, `Scroll.children`, `Switcher.variants` (an `ImmutableList<ImmutableList<DocumentNode>>`), and `Component.values`, `callbacks` and `slots`.
  - `SlotContent.nodes` and `Measurement.slots`.
  - In `ConsumerMessage`: `ComponentMeasured.components` and `Trigger.arguments`.
  - `DataValue.ListValue.items`.
  - The types marked `@Immutable`:
    - `DocumentNode` and each of its cases;
    - `SlotContent`, `SlotSpace`, `ScreenDocument` and `Measurement`;
    - `DataValue` and each of its cases.
- In `producer`:
  - `ConsumerComponent` and `HoleLayout`: `values`, `actions` and `slots`.
  - What `withoutOmitted` returns.
  - `HoleInfo.values` and `HoleInfo.actions`, and `ComponentHole.slots`.
  - `RemoteAction1` gets `@Stable`. It is a callback, like a lambda.
- In `consumer`:
  - `PlacedNodes(nodes)`, `MeasuringDocument(components)` and the map inside `ComponentBindings`.
  - What `PlacedComponentScope.list` and `listOrNull` return.
  - The `onReport` lambdas, which follow `ComponentMeasured`.
  - Any collection that slice 10 part B (#278) puts in `ComponentSlots`, `ComponentCall` or `SlotContentBox`.

These stay plain:

- Overrides of Compose's own interfaces, such as `MeasurePolicy.measure(measurables: List<Measurable>, ...)`.
- `ScaledBasicText.inlineContent`. The compiler plugin rewrites each `BasicText` call into `ScaledBasicText` with the same arguments, so it keeps `BasicText`'s `Map`.
- What no composable takes or holds:
  - the reader, `ScreenRead`, `ComponentInput` and `HoleCall`;
  - `ReportLimiter` and `LimitedReport`;
  - the compiler plugin and `catalog-model`;
  - core's font, handshake and label types;
  - test code.
- The input of the `*ListValue` helpers. They are plain functions, and an `ImmutableList` is a `List`.

Core's `PlacedComponent` is left as it is. R20 slice 10 deletes it, and in slice 10 part B's workspace no code outside `core` uses it any more. If it is still there when slice C starts, slice C deletes it, so the rule's check does not find its maps.

### The dependency

- The catalog gets two entries:
  - `kotlinx-collections-immutable = "0.5.2"`, for `org.jetbrains.kotlinx:kotlinx-collections-immutable`;
  - `compose-runtime-annotation = "1.12.1"`, for `androidx.compose.runtime:runtime-annotation`.
- `core` declares both as `api` in `commonMain`.
- `producer` and `consumer` (`commonMain`) declare `kotlinx-collections-immutable` as `api`, because their own public signatures show it.
- The annotation version is the AndroidX runtime that `compose-multiplatform` resolves to, and a person moves it with `compose-multiplatform`. A pin older than that runtime loses in `producer` and `consumer`. A newer pin wins, and through AndroidX's atomic group it raises the runtime there with no warning, as [ADR 0027](../../docs/adr/0027-compose-decides-the-versions-of-libraries-tied-to-it.md) found for Skiko. So slice A adds a Dependabot `ignore` entry for `androidx.compose.runtime:runtime-annotation`. The `kotlin-and-compose` group alone does not stop it from moving ahead of `compose-multiplatform`.
- The library is Alpha. ADR 0033 records the exception to rule 6 of the add-dependency skill.
- 0.5.x names: build with the factories `persistentListOf`, `persistentMapOf`, `toImmutableList()` and `toImmutableMap()`. Copy with the participial methods, `adding` and `putting`, never the deprecated `add` and `put`.
- Maps keep insertion order. Use `persistentMapOf` and `toImmutableMap()`, never `persistentHashMapOf` or `toPersistentHashMap()`. Order is on the wire, and `ConsumerComponent` promises "each map keeps its parameters in the order given".

### Serialization

The wire format does not change.

- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/data/internal/` gets two internal serializers, beside `Base64ByteArraySerializer`:
  - `ImmutableListSerializer<T>(element: KSerializer<T>)` delegates to `ListSerializer(element)` and decodes with `toImmutableList()`.
  - `ImmutableMapSerializer<K, V>(key: KSerializer<K>, value: KSerializer<V>)` delegates to `MapSerializer(key, value)` and decodes with `toImmutableMap()`.
  - Each uses its delegate's descriptor, so the JSON is exactly what `List` and `Map` give today.
- They are applied with `@file:UseSerializers(ImmutableListSerializer::class, ImmutableMapSerializer::class)` at the top of each file that holds one: `DocumentNode.kt`, `SlotContent.kt`, `Measurement.kt`, `DataValue.kt` and `ConsumerMessage.kt`. The file-level form also covers type arguments, such as `ImmutableList<ImmutableList<DocumentNode>>` and `ImmutableMap<String, SlotContent>`. A property-level `@Serializable(with = ...)` does not.
- Turned down:
  - A contextual serializer, which needs `@Contextual` on each use and registration in every `Json`. A missing registration fails at run time.
  - A surrogate, which is a second set of wire classes. These classes already are the wire types.
  - Rule 13 of code-style allows a custom serializer where the default cannot express the type. Here it cannot.
- Defaults become `persistentListOf()` and `persistentMapOf()`. They equal the empty collections, so an omitted default stays omitted.
- Decoding copies each collection once. The caps (10,000 measurements, 10,000 slot spaces, 2 to 16 variants) are still checked in each `init`.
- Kotlin code that builds these types passes `persistentListOf(...)` or calls `.toImmutableList()`. There is no secondary constructor that takes a `List`.

### The compiler plugin

The bridge body passes `ImmutableMap`s that keep parameter order.

- `ProducerNames` gets `persistentMapOf` in `kotlinx.collections.immutable`, in place of `mapOf` and `emptyMap`.
- `BridgeBodyGenerator.mapCall` calls the vararg overload `persistentMapOf(vararg pairs: Pair<K, V>)` with the same `Pair` array as today. For no entries it calls the overload with no parameters.
- The call's type is the function's `PersistentMap<String, V>`, which `ConsumerComponent`'s `ImmutableMap` takes.
- The lookup fails as the `ConsumerComponent` one does: "The library function kotlinx.collections.immutable.persistentMapOf is not on the classpath".
- The bytecode has the same shape as `mapOf`: one vararg array of pairs. So `MethodSizeTest` and `BridgeLimitsTest` should pass unchanged. Not checked; slice B runs them.
- `CompileTestSupport` puts the library on the compile classpath.
- Tests:
  - A bridge with three or more values passes a map whose keys come in parameter order. Pick names whose hash order differs. Break: `persistentHashMapOf`.
  - A bridge with no values passes an empty map.
  - With the library off the classpath, compilation fails with the message above.
  - `BridgeCompositionRunner` and `TwoModuleBridgeTest` keep passing.
- `ParameterKindMapper` takes `ImmutableList<T>` wherever it takes `List<T>`, with the same kind and the same refusals (nullable element, nested list). Tests: `ImmutableList<String>` maps to `ListOf(Text)`, and `ImmutableList<ImmutableList<String>>` is refused as a nested list. Break: accept only `List`.
- When list bridging and list rendering are built:
  - bridge list parameters are `ImmutableList<String>`, `ImmutableList<Long>`, `ImmutableList<Double>`, `ImmutableList<Boolean>` or `ImmutableList<ChoiceEnum>`;
  - the renderer passes `placed.list(name)` mapped with `toImmutableList()` to an `ImmutableList` parameter.

### Public API

- `contracts/producer-api.md`:
  - `ConsumerComponent` takes `ImmutableMap`s, defaulting to `persistentMapOf()`.
  - The example bridge takes `tags: ImmutableList<String>?` and builds its maps with `persistentMapOf`.
  - Bridge list parameters are `ImmutableList`.
  - The `*ListValue` helpers still take a `List` and give a `DataValue.ListValue` that holds an `ImmutableList`.
- `contracts/consumer-api.md`:
  - `list` and `listOrNull` return `ImmutableList<DataValue>`.
  - A marked composable can take a list parameter as `ImmutableList<T>`, which is stable, or as `List<T>`.
- `DataValue.ListValue.items` is public core API with no opt-in. ADR 0033 covers it.
- An ADR is needed: ADR 0033, for the library choice (add-dependency step 9), the Alpha exception, and the `@Immutable` mark in core.

### Slices and order

Sizes follow the table in `.ai/agents/engineering-manager.md`. Each slice is tests first, with compile and detekt on every commit.

The T125 slices in flight touch these files:

- slice 5 (#273): `LiveScreen`, `internal/measuring/` (which writes `ComponentHole` slot constraints) and `ScreenReader`;
- slice 7 (#275): `ScreenReader`, `ScreenRead`, `ComponentGuard` and `LiveScreen`;
- slice 10 part B (#278): the consumer's `document`, `measure` and `read` packages, `PlacedComponentScope`, `SsrScreen` and two compiler plugin fixtures.

Slices 6 and 11 come later and handle `Measurement` and `ComponentMeasured`.

1. Slice A, the dependency, the serializers and the reports, small. Now.
   - The two catalog entries, and `core`'s `api` declarations.
   - The compose convention writes the Compose compiler reports to `build/compose-reports`. Nothing fails on them yet. The report attaches today's unstable parameters of `producer` and `consumer`, the baseline for slice F.
   - `@Immutable` on `DocumentNode.Text` alone, since every field of it is already immutable. The consumer's report shows `DocumentText`'s `node` as stable, which proves the mark crosses modules. Break: remove the mark, and it is unstable.
   - The two serializers, with tests:
     - each encodes the same JSON as the plain serializer for the same data (break: write a map as a list of pairs);
     - each decodes in the JSON's order (break: `toPersistentHashMap()`);
     - a test `@Serializable` class, in a file with `@file:UseSerializers`, holds an `ImmutableList<ImmutableList<Int>>` and an `ImmutableMap<String, ImmutableList<String>>`, and round trips (break: drop the file annotation, and it does not compile).
   - Only `core`, the catalog and the compose convention change, so nothing conflicts. Slice C uses the serializers.
2. Slice B, the producer API and the compiler plugin, medium. After A and after slice 7 merges.
   - `ConsumerComponent`, `HoleLayout`, `withoutOmitted`, `HoleInfo`, and `RemoteAction1`'s `@Stable`.
   - `producer` declares the library `api`.
   - The compiler plugin changes and tests above.
   - Tests: a hand-written `ConsumerComponent` call with `persistentMapOf` reads its values in order, and the existing `ConsumerComponentTest`, `HoleLayoutTest` and `HoleCallTest` pass. The producer's report shows `ConsumerComponent`'s `actions` and `slots` as stable. `values` stays unstable until slice C marks `DataValue`.
   - Slice 7 adds three lines to `ConsumerComponentTest`, which slice B edits, so B waits for 7. Slices 5 and 10 part B do not change these files once they are rebased on main.
   - It leaves `ComponentHole` to slice D, because slice 5 writes it.
3. Slice C, core's document and value types, medium.
   - `DocumentNode`, `SlotContent`, `ScreenDocument` and `DataValue.ListValue`: their collections, `@file:UseSerializers`, and `@Immutable` on them, on `SlotSpace` and on `DataValue`. `DataValue` comes in this slice because `Component` holds it, so no marked type holds a plain collection at any point.
   - The `*ListValue` helpers, and every Kotlin site that builds these types, in `producer` (the reader), `consumer`, `contract-tests` and the compiler plugin fixtures. Core's `PlacedComponent` goes, if it is still there.
   - The wire stays the same: the existing codec, document and contract tests pass with no expected JSON edited. The report shows `git diff --stat` on the test fixtures and resources. Break: a serializer that writes a map as an array fails them.
   - The producer's report shows all of `ConsumerComponent`'s parameters as stable.
   - It changes the reader that slices 5 and 7 change, and the consumer files of slice 10 part B. So it starts after those three merge, and before slices 6 and 11 start, or after they merge. Never while they are open.
4. Slice D, core's measurement and message types, and the producer state, medium. Right after C, in the same window.
   - `Measurement`, `ComponentMeasured` and `Trigger`, with `@Immutable` on `Measurement`.
   - The `Measurement.copy` in `ReportLimiter`.
   - `ComponentHole.slots` and the measuring code that writes it.
   - The consumer's `onReport` types.
5. Slice E, the consumer composables and reads, small. After D.
   - `PlacedNodes`, `MeasuringDocument`, `ComponentBindings`, `list` and `listOrNull`.
   - Any collection that slice 10 part B added.
   - Test: a binding reads `placed.list(name)` into a child composable that takes an `ImmutableList`, and a text of the same component into another child. A new document changes only the text. The binding runs again, and the list child is skipped. Break: return a `List`, and the list child runs again.
6. Slice F, the gate, small. Last.
   - `verifyComposeStability` joins `check`. It fails on an `unstable` parameter in the reports of `producer` and `consumer` that is not on its allow list.
   - The allow list starts as slice A's baseline, less what slices B to E fixed. It holds `ScaledBasicText`'s `inlineContent` and any unstable state holder outside #294, each with its reason. A state holder on that list gets an issue of its own.
   - Tests in `build-logic` over sample reports: a composable with a `List` parameter fails, and an allowed entry passes. Break: an empty allow list makes `producer` fail.
   - If the baseline shows many state holders, F is medium.

So A can land now, and B after slice 7 merges. C and D wait for slices 5, 7 and 10 part B to merge, and land before slice 6 and slice 11 start. E and F follow.

### Rule text

The owner approved this text on 2026-11-30, and `.ai/rules/ui-compose.md` carries it word for word as rule 8. Rules 1 to 7 stay as they are.

- Rule 8: "Composable parameters and UI state use `ImmutableList`, `ImmutableMap` or `ImmutableSet` from kotlinx-collections-immutable, never `List`, `Map`, `Set` or `Collection`. Signatures show `Immutable*`, never `Persistent*`. Build them with `persistentListOf`, `persistentMapOf`, `persistentSetOf`, `toImmutableList()` or `toImmutableMap()`. Use the factories that keep insertion order, never `persistentHashMapOf`, `persistentHashSetOf` or `toPersistentHashMap()`. Copy with the 0.5 names (`adding`, `putting`), not the deprecated ones. The same holds for every collection in a `@Serializable` type of core's `data`, `document` and `message` packages. Core marks each of those types that a composable takes `@Immutable`, and only when all its fields are immutable. Two exceptions: overrides of Compose's own interfaces, such as `MeasurePolicy.measure`, and `ScaledBasicText`, which keeps `BasicText`'s parameters so the compiler plugin can rewrite `BasicText` into it."
- Check: "`./gradlew check` runs `verifyComposeStability`, which fails on an unstable composable parameter in `producer` or `consumer`. `git grep -n -E 'val [a-zA-Z]+: (List|Map|Set)<' -- core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/data core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message` finds nothing."
- Required skills table: add "Choosing parameter and state types | `compose-stability-diagnostics`".

## R22. The producer, its builder and the session (T051, #55)

Written on 2026-11-29 in design mode, on `docs/55/producer-session-design`, and updated on 2026-12-05 for current `main` and the owner's decisions. It designs T051 of [tasks.md](tasks.md): `Producer` and its builder, the screen registry, `ProducerLimits`, `ProducerObserver`, and the session's accept, open, not registered, replace and close paths of [the session state table](data-model.md#session-producer). It applies [ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md) (one scene thread), [ADR 0028](../../docs/adr/0028-live-session-wakes-on-its-own-scene-invalidations.md) (a live screen wakes on its own changes) and [ADR 0031](../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md) with [T125's design](design/T125-app-components.md#t125-app-components-as-holes-194). The one new architecture choice, how a session runs and who owns its state, is [ADR 0032](../../docs/adr/0032-one-coroutine-owns-each-producer-session.md), accepted on 2026-12-05. This stack lands before the immutable collection slices of [R21](#r21-immutable-collections-for-ui-inputs-294), on `Map` and `List`.

### R22: who builds each case

The session's `when` over `ConsumerMessage` and over the open screen's events is exhaustive, so each case needs a behaviour on the day T051 lands, also when the task that owns it lands later.

| Case | Built by | What T051's session does until then |
|---|---|---|
| `Introduce` in the first frame | T051 slice 1 (decision) and slice 2 (answer); T088 adds the frame limit and the field rules of R14; T089 adds codecs for more contract versions | |
| `Introduce` in a later frame | `core` | `decodeConsumerMessage` rejects it, so it is an unreadable frame (below) |
| `OpenScreen` | T051 slice 3; its rate limit is decided later | handled with no rate limit |
| `ViewportChanged` | #340 slice 2 (live resize, [plan.md](plan.md#viewport-on-first-open-and-on-resize-340)), ahead of T097 and T128 | ignored until then |
| `ComponentMeasured` | T125 slice 11 part A | ignored |
| `Trigger` | T067 | ignored; the session goes on |
| `DeviceChanged` | T097 and T125 slice 11 part B | ignored; until part B the producer ignores rotation, theme and font scale changes mid session |
| `FontVersionChanged` | T128 and T125 slice 11 part B | ignored |
| `Switched` | T127 | ignored |
| A frame that cannot be decoded after acceptance, which includes a `ComponentMeasured` or `ViewportChanged` that fails its checks, since `core` checks them while decoding | T051 slice 4 | dropped with no call; the session goes on |
| `ScreenFrame.Sent` | T051 slice 3 (`pending` is already on `main` from T125 slice 5) | |
| `ScreenFrame.NotSendable` | T051 slice 3 | |
| `ScreenFrame.OtherCatalog` | T051 slice 3 (already on `main` from T125 slice 7) | |
| The screen's flow fails, because its composition or an effect throws | T051 slice 3; T090 adds T084's tests | |

Rows of the state table: a valid introduction, every refusal, open, not registered, the not sendable and too large paths, the screen's code failing and the connection ending are T051's (slices 1 to 3). Font version changes are T128's (with T125 slice 11 part B), device changes T097's (with T125 slice 11 part B), the viewport #340 slice 2's, the measuring rows T125 slice 11 part A's, `Switched` T127's and triggers T067's.

### R22: principle I gate

1. The producer arranges every screen. The session sends only what `LiveScreen` read: the scene wraps every screen in the producer's root `Box` (`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/ScreenScene.kt` line 54), and the reader turns its semantics tree into positioned nodes (`internal/reader/ScreenReader.kt` line 33). The session reads one thing from a document, its encoded size. It filters no node kind, sizes nothing and places nothing.
2. A screen with no app component renders. The registry takes any composable for a name, and the producer holds no catalog, so an app with an empty catalog is admitted on its catalog version like any other. Slice 3's first test registers R20 example 1, written with foundation and no bridge, and expects `Screen(revision = 1, pending = false)` with example 1's nodes.
3. Nothing makes the catalog the only content. No type here names app components. The guard and the caps stay T125's.
4. Composable logic runs on the producer. The session provides `LocalConsumer`, and a state change sends a new revision (slice 3).

### R22: 1. Boundaries

| Package of `producer` | Owns | Must not know |
|---|---|---|
| `dev.tonholo.ssrcompose.producer` (public) | `Producer` and its factory, `ProducerBuilder`, `CatalogScope`, `ProducerDsl`, `ProducerLimits`, `ProducerObserver`, `ConsumerFonts`, one file each | |
| `internal/registry` | `ScreenRegistry` (catalog version to screen name to content) and `Registration` (the registry, the contract versions and the held font versions), immutable once built | connections, sessions |
| `internal/admission` | `Admission`, which decides from the first frame, `AdmissionResult`, and `ProducerCodecs`, the library's codec per contract version. T088's validator and T089's codec registry go here | Compose, sessions |
| `internal/reason` | `ReasonTexts`: the user text for a refusal kind or an unavailable screen, in English | connections, sessions |
| `internal/session` | `ProducerSession` (one connection: admission, then the conversation), `Conversation` (the accepted part: its loop and its state), `OpenedScreen` (one open screen: its job and its events), `ScreenEvent`, `ScreenEvents.kt` (one event to one message and observer call), `ScreenOpening.kt` (the `OpenScreen` handler) and `TriggerBudget`. T125's `ReportLimiter` and `LimitedReport` are already here | Compose internals; it uses only `LiveScreen`'s API and `LocalConsumer` |
| `internal/runtime` | `SkikoRuntime`, the check at start | |
| `internal` root, `scene`, `reader`, `compat` | unchanged, except slice 7's resize | sessions, codecs, connections |

Later tasks add a file each to `internal/session` (T125 slice 11 part A `Measurements.kt`, T067 `Triggers.kt`, T097 `DeviceChanges.kt`, T127 `Switches.kt`, T128 `FontChanges.kt`) and one branch to `Conversation`'s `when`, so no two of them rewrite the same function. In `core`, `RefusalKind` gains `FontVersionNotSupported` (slice 1); nothing else in `core` changes.

### R22: 2. Interfaces and contracts

Public, in `dev.tonholo.ssrcompose.producer`. [producer-api.md](contracts/producer-api.md) holds the contract; this is the shape slice 2 builds:

```kotlin
public interface Producer {
    public suspend fun serve(connection: Connection)
}

public fun Producer(configure: ProducerBuilder.() -> Unit): Producer

@ProducerDsl
public class ProducerBuilder internal constructor() {
    public var supportedContractVersions: Set<ContractVersion>
    public var limits: ProducerLimits
    public var observer: ProducerObserver
    public fun catalog(version: String, screens: CatalogScope.() -> Unit)
}

@ProducerDsl
public class CatalogScope internal constructor() {
    public fun screen(name: String, content: @Composable () -> Unit)
}

@DslMarker
public annotation class ProducerDsl

public class ProducerLimits(
    public val callbacksPerSecond: Int = 100,
    public val measuringRounds: Int = 4,
    public val measurementsPerSecond: Int = 30,
    public val documentBytes: Int = 8_388_608,
)
```

- `Producer` is an interface, so a server developer's own tests can fake it; the factory returns an internal implementation.
- `catalog(version)` turns the label into a `CatalogVersion`, whose check throws for a bad label, so `Producer { }` fails at once and names it. A version twice, a screen name twice in one version, an empty `supportedContractVersions` or one with a version the library has no codec for throws `IllegalArgumentException` naming it. A `catalog` block with no screen serves nothing and is not an error ([data-model.md](data-model.md#registration-producer)).
- `ProducerLimits` is a plain class, not a data class, so adding a member later breaks no caller's `copy` or destructuring. Each value is at least 1, except `measuringRounds`, which is at least 0; otherwise `IllegalArgumentException` names it. `sceneTaskLimit` is added by R20 slice 3a, as that slice says, and T088 adds its limits; neither is T051's.
- `ProducerObserver` has every member [producer-api.md](contracts/producer-api.md#events) lists, `onMessageRefused` included, each with an empty default body, except `onSceneThreadHeld`, which R20 slice 3a adds. The builder's default is an internal observer that does nothing.
- `serve` runs one session and returns when it ends: after a refusal, or when the connection ends. It always closes the connection before it returns. It rethrows its own cancellation, and a failure that is not the connection's, such as an observer that throws ([ADR 0032](../../docs/adr/0032-one-coroutine-owns-each-producer-session.md)).
- A thin font handle lands before T128: `fonts: ConsumerFonts` on `Consumer` with only the bundled Roboto as its default family, so server code can write `BasicText` using `LocalConsumer.current.fonts` before bundle loading exists. `family(name)` fails clearly for any name while no bundle is held. Bundle loading and `FontVersionChanged` stay in T128.

Internal:

- `Registration(screens: ScreenRegistry, contractVersions: Set<ContractVersion>, fontVersions: Set<FontBundleVersion>)`. `fontVersions` is empty until T128 fills it.
- `Admission(registration, codecs: Map<ContractVersion, MessageCodec>)` with `admit(firstFrame: ByteArray): AdmissionResult`, either `Admitted(introduction, codec)` or `Refusal(kind: RefusalKind, introduction: Introduction?)`, `introduction` null when the frame was not decoded. The checks, in order: the prefix can be read (else `IntroductionNotValid`); its version is in the set (else `ContractVersionTooOld` when below the set's highest, gaps included, and `ContractVersionTooNew` above it); the frame decodes with that version's codec, which also checks the prefix against the version inside (else `IntroductionNotValid`); the catalog version has a screen (else `CatalogVersionNotSupported`); the font version is null or held (else `FontVersionNotSupported`).
- `ProducerEnvironment(codecs, sessionContext: CoroutineContext = Dispatchers.Default, timeSource: TimeSource = TimeSource.Monotonic, checkSkiko: () -> Unit = SkikoRuntime::check)`, which the public factory fills with defaults and tests replace.
- `TriggerBudget(perSecond: Int, timeSource: TimeSource)` with `tryTake(): Boolean`: a one-second window that starts at the first take after the last one ended, counted on arrival, with no timer.
- `OpenedScreen(name, scope)` holds the job that collects one `LiveScreen` and the channel of its events; `close()` cancels the job and waits for it.
- `ScreenEvent`: `Frame(frame: ScreenFrame)` or `Stopped(cause: Throwable)`.
- `ReasonTexts` with `refusal(kind): String` and `screenUnavailable(): String`, English only for now. Its English texts, approved in PR 2: "This app is too old for the server. Please update the app." (too old), "This app is newer than the server. Please try again later." (too new), "This version of the app is no longer supported. Please update the app." (catalog version and font version), "The server could not read this app's request. Please try again." (introduction not valid) and "This screen cannot be shown right now." (every `ScreenUnavailable`). None carries a name, a version or a value from the app ([messages.md](contracts/messages.md#rules) rule 7).
- `SkikoRuntime.check()` calls `org.jetbrains.skiko.Library.load()`. On `LibraryLoadException`, which the loader throws with "Cannot find ... proper native dependency missing." when no runtime jar is on the class path (`LibraryLoader.kt` in `skiko-awt` 0.150.2, read, not run), it throws `IllegalStateException` that names `org.jetbrains.skiko:skiko-awt-runtime-<hostId>`, with `hostId` from Skiko's public `org.jetbrains.skiko.hostId`, and keeps the cause.
- `LiveScreen` is built per open screen with: the registered content wrapped in `CompositionLocalProvider(LocalConsumer provides consumer)`; `sceneSetup(viewport, consumer.device)`; `scaledTextScene = { ScaledTextScene(curve = consumer.device.fontScaleCurve, fontScale = consumer.device.fontScale) }`, which reads the device as state, so T097's change recomposes text; `catalogVersion = sessionVersion`; and the session's one `Revisions`. One `Consumer` per session, made from the introduction, holding `fonts`.

Messages and contract: no message changes, and the contract stays version 1. `Screen.fontVersion` is null until T128. `RefusalKind.FontVersionNotSupported` is the "font version not supported" that [data-model.md](data-model.md#answer) already lists; `RefusalKind` in code has four entries today.

### R22: 3. Data flow

1. `serve(connection)` switches to the session context, `Dispatchers.Default` by default, and opens a `coroutineScope`, so every coroutine of the session is a child of the caller's and none is stored ([ADR 0032](../../docs/adr/0032-one-coroutine-owns-each-producer-session.md)). Incoming frames go through `connection.incoming.buffer(Channel.RENDEZVOUS).produceIn(scope)`.
2. Admission. With no first frame, the connection ended: `serve` closes it and returns. Otherwise `Admission.admit` decides. A refusal sends `Refused(kind, reason)` in English, calls `onRefused(kind, introduction)`, closes the connection and returns. Acceptance sends `Accepted(contractVersion)` before anything else.
3. The conversation is one loop in one coroutine that owns all of the session's state. It selects over the next incoming frame and the open screen's next event, and handles one at a time. It is the only code that calls `connection.send`, so messages leave in the order the session decided them.
4. `OpenScreen(name, viewport)`. The open screen, if any, is closed first: its job is cancelled and joined, so its scene is closed on the scene thread and none of its frames can follow. Then the name is looked up for the session's catalog version. With no screen, the session sends `ScreenUnavailable(name, reason)`, calls `onScreenNotRegistered(name, catalogVersion)` and stays accepted. With one, it starts an `OpenedScreen`: `liveScreen.frames().map(ScreenEvent::Frame).catch { emit(ScreenEvent.Stopped(it)) }.buffer(Channel.CONFLATED).produceIn(screenScope)`. `catch` lets no screen failure reach the session's scope, and it does not catch the cancellation that closes the screen: `catchImpl` rethrows a cancellation cause of the collecting coroutine (`flow/operators/Errors.kt` of kotlinx-coroutines-core 1.11.0, read, not run).
5. A screen event:
   - `Frame(Sent)`: encode `Screen(name, revision, pending, fontVersion, document)`. When the frame is larger than `documentBytes`, close the screen, send `ScreenUnavailable` and call `onScreenNotSendable(name, "a document larger than <documentBytes> bytes")`; otherwise send it.
   - `Frame(NotSendable)`: close the screen, send `ScreenUnavailable`, call `onScreenNotSendable(name, reason.description)`. The state goes back to Accepted, as the state table says.
   - `Frame(OtherCatalog)`: close the screen, send `ScreenUnavailable`, call `onComponentFromOtherCatalog(component, name, sessionVersion, bridge)`.
   - `Stopped(cause)`: the scene is already closed; send `ScreenUnavailable`, call `onScreenStopped(name, cause)`.
6. A frame that cannot be decoded after acceptance takes one unit of the `TriggerBudget` (`callbacksPerSecond`, the trigger limit of rule 7b). With a unit, the session calls `onMessageRefused(openScreenName, "a frame that cannot be decoded")`; without one, it drops the frame with no call. Either way the session goes on and nothing is laid out. T067, T127 and T128 take units from the same budget for `Trigger`, `Switched` and `FontVersionChanged`.
7. The end. When incoming ends, or a send throws, the connection has ended: the open screen is closed, the connection closed with `NonCancellable`, and `serve` returns. On cancellation, or on any other failure, the same cleanup runs and `serve` rethrows.

Every failure path:

| Failure | What the app gets | Observer | The session after it |
|---|---|---|---|
| The connection ends before the first frame | nothing | nothing | over |
| The first frame cannot be read, or holds no `Introduce` | `Refused(IntroductionNotValid)`, English | `onRefused(kind, null)` | over |
| The contract version is not in the set | `Refused(ContractVersionTooOld or TooNew)`, English | `onRefused(kind, null)` | over |
| The catalog version has no screen, or the font version is not held | `Refused(CatalogVersionNotSupported or FontVersionNotSupported)`, English for now | `onRefused(kind, introduction)` | over |
| The name has no screen for the catalog version | `ScreenUnavailable` | `onScreenNotRegistered` | accepted |
| The screen's composition or an effect throws | `ScreenUnavailable` | `onScreenStopped` | accepted |
| The screen holds what a document cannot express | `ScreenUnavailable` | `onScreenNotSendable` | accepted, screen closed |
| The document is larger than `documentBytes` | `ScreenUnavailable` | `onScreenNotSendable` | accepted, screen closed |
| A frame cannot be decoded after acceptance | nothing | `onMessageRefused`, at most `callbacksPerSecond` a second | goes on |
| A send throws, or incoming ends or fails | nothing more | nothing | over, `serve` returns |
| The caller cancels `serve` | nothing more | nothing | over, `serve` rethrows |
| An observer method throws | nothing more | | over, `serve` rethrows it |

### R22: 4. Constraints and numbers

Threads. The session runs on `Dispatchers.Default` (injectable), off the caller's dispatcher, so encoding an 8 MiB document never blocks a server's event loop, and off the scene thread, as ADR 0021 asks for encoding and sending. Scenes stay on `ssr-compose-scene`. The session adds no thread.

What is shared, and who owns it:

| State | Owner | Read or written by | Why it is safe |
|---|---|---|---|
| `Registration` and its screens | `Producer` | every session, read only | immutable after `Producer { }` |
| Phase, introduction, codec, open screen, `TriggerBudget`, font version | the session's conversation coroutine | that coroutine only | confined |
| `Consumer.device` | the session | written by the conversation (T097), read in composition on the scene thread | snapshot state |
| `Revisions` | the session | the open screen's `LiveScreen` on the scene thread | atomic, and only one screen of a session is open, since replace joins the old one before it starts the new one |
| The open screen's event channel | `OpenedScreen` | written on the scene thread side by `LiveScreen`, read by the conversation | a conflated channel |
| `LiveScreen`'s report inbox and future viewport inbox (T125 slice 11 part A, slice 7 here) | `LiveScreen` | written by the conversation, read on the scene thread | `LiveScreen`'s own rule: callable from any thread |
| `ProducerObserver` | the server developer | every session at once, on `Dispatchers.Default`, and R20 slice 3a's watchdog | the observer must be thread safe and must not block; its KDoc says so |
| The scene thread, scene lock, `SnapshotNotifier` | unchanged | | ADR 0021 and ADR 0028 |

Back pressure and bounded queues:

- Incoming: a rendezvous channel. At most one frame waits in the session and one is handled, so a flood slows the transport and holds no memory in the session. Each frame is decoded whole until T088's frame limit; until then its size is the transport's.
- Outgoing: one writer. A slow transport holds the conversation in `send`; meanwhile `LiveScreen` and the event channel keep only the latest frame, so the app gets the newest document, never a backlog. At most one frame waits as a `ScreenDocument` and one encoded frame is in flight, the latter at most `documentBytes` once checked. The check runs after encoding, so it bounds what is sent, not what is encoded; the reader's caps (10,000 components, T125) and the scene's size bound the encode.
- Screens: at most one per session, open or being created, since `OpenScreen` joins the old screen before it starts the new one. A session that sends `OpenScreen` for registered names in a loop waits for the scene thread each time, so its tasks queue behind every other session's instead of filling the queue; but that is a fair share, not a bound, and many such sessions still fill the scene thread.
- `OpenScreen` itself has no rate limit for now (decided later). A loop of `OpenScreen` for names with no screen never waits for the scene thread: each one sends a `ScreenUnavailable` and calls `onScreenNotRegistered`, as fast as the app sends them, bounded only by the transport.
- Observer calls: refusals once per session; `onMessageRefused` at most `callbacksPerSecond` a second per session; `onScreenNotRegistered` once per `OpenScreen`; the rest at most once per screen event.
- Timers: none while a session is idle. `TriggerBudget` reads its time source on arrival. `ReportLimiter` needs a timer only while it holds merged reports.

At the bounds of SC-005, SC-011 and T129, 10,000 open sessions:

- Memory: each open screen costs about 2,778 KB of heap and native memory (P47, at 3,000 sessions), about 27 GB at 10,000, which T129 measures. The session itself adds three coroutines and two channels, not measured; T129's load test reports it as part of the per-session figure.
- Scene thread: a new 50-row screen costs 6.2 to 7.0 ms of CPU (P17), about 45 opens a second per process; a burst above that waits, and T129 measures the time to first screen at a stated arrival rate.
- Rates per session: incoming triggers and unreadable frames at most `callbacksPerSecond` acted on (100), reports at most `measurementsPerSecond` (30, T125), outgoing documents at most about 62 a second for a screen that keeps asking for frames, fewer when the transport is slow.
- A closing session waits for its scene to close on the scene thread. While a composition blocks it, every closing session of the process waits too; the connection is closed only after that. The watchdog of R20 slice 3a reports the blocking screen.

### R22: 5. Invariants

1. `Accepted` or `Refused` is the first message, and nothing follows `Refused`. Test: `ProducerSessionTest`, accepted and refused cases.
2. A session's messages leave in the order it decided them, from one writer. Check: `connection.send` is called only in `Conversation` and `ProducerSession` (`git grep -n "connection.send" -- producer/src/main` lists only those two files).
3. After `OpenScreen`, no frame of the earlier screen is sent, and revisions keep rising across screens. Test: a screen that changes every frame is replaced; every `Screen` after the replacement names the new screen and has a higher revision than any before it.
4. Replacing a screen disposes the old composition before the new one sends a frame. Test: the old screen's `DisposableEffect` has run before the first `Screen` of the new one arrives.
5. A failing, not sendable or too large screen never ends the session. Tests: one each, then an `OpenScreen` that gets a `Screen`.
6. A session never reads another's state (security rule 5). Test: two sessions of different catalog versions open the same name at once and each gets its own version's screen and its own `LocalConsumer`.
7. Every scene step stays on the scene thread and encoding never runs there. Test: a codec that records its thread through `ProducerEnvironment` never sees `ssr-compose-scene`; R20 invariant 12 keeps the scene side.
8. A screen with no app component is sent not pending at its first revision (principle I). Test: example 1 through a producer with no bridge.
9. `serve` always closes the connection. Tests: after a refusal, after the app ends, after cancellation and after an observer throws, the other end's `incoming` completes.
10. No public signature names a marked `core` type. Check: `PublicSignatureMarkerTest` passes with the new public types.
11. Reasons carry no internal details. Test: every `Refused` and `ScreenUnavailable` reason equals one of the `ReasonTexts` entries.

### R22: 6. Risks and edge cases

- A connection that never sends a first frame holds three coroutines and no scene, forever. T051 sets no timeout; the transport's idle timeout covers it today. A follow-up for T088: an introduction timeout in `ProducerLimits`.
- An observer that blocks holds a `Dispatchers.Default` worker. With 10,000 sessions and a few cores, a slow logger slows every session. Documented on `ProducerObserver`.
- `NotSendable` followed quickly by a sendable frame: the session sees only the latest, through the conflated channel, and sends it. A screen not sendable only between two reads is not refused. This matches what the app can see.
- A screen whose composition blocks: every session waiting to open, replace or close a screen waits. Scale comes from more processes (ADR 0021).
- An `OpenScreen` for the screen already open (the consumer's retry) replaces it: remembered state starts again. That is what "replaces the open screen" in [messages.md](contracts/messages.md#consumer-to-producer) says.
- A screen name from the app is untrusted: it is only a map key, echoed in `ScreenUnavailable` to the same app, and passed to `onScreenNotRegistered`. The observer's KDoc says its values come from the app (security rule 8).
- `produceIn` of a plain flow uses a buffer of 64 (`Channel.BUFFERED`) unless a buffer is set before it: `asChannelFlow` gives such a flow `Channel.OPTIONAL_CHANNEL`, and `produceCapacity` turns that into `Channel.BUFFERED` (`flow/internal/ChannelFlow.kt` of kotlinx-coroutines-core 1.11.0, read, not run). So slice 3's code sets the rendezvous buffer before `produceIn`.

### R22: 7. Rejected alternatives

In [ADR 0032](../../docs/adr/0032-one-coroutine-owns-each-producer-session.md): a reader and a writer coroutine sharing state under a lock, the session on the scene thread, and the session on the caller's dispatcher. Also rejected: replacing a screen without waiting for the old one to close (a session sending `OpenScreen` in a loop could hold many scenes, and a late frame of the old screen could break rising revisions); building `ProducerLimits` and `ProducerObserver` member by member in the slices that use them (rule 11 makes each a public API change; one reviewed change in slice 2 is smaller); and loading font bundles in T051 ("R22: for the engineering-manager").

### R22: 8. Slices

Each is tests first, one mechanism, compile and detekt on every commit, the affected tests while building and the full suite before the push. Sizes from the table in `.ai/agents/engineering-manager.md`. JVM test names are `given X, when Y, then Z` in backticks, each test seen failing, and each with its own break.

1. Registry, admission and the new refusal kind, small. `RefusalKind.FontVersionNotSupported` in `core`; `internal/registry` and `internal/admission`. Tests in `AdmissionTest`: contract 1 with a served catalog and no font version is admitted with the JSON codec; the set `{1, 3}` and a frame prefixed 2 gives too old with no introduction (break: compare with the lowest version); the set `{1}` and prefix 2 gives too new; a frame shorter than 4 bytes, a prefix that differs from the version inside, and a first frame holding `OpenScreen` give introduction not valid; a catalog version with no screen gives catalog version not supported with the introduction; an unheld font version gives font version not supported, and no font version is admitted. `HandshakeTypesTest` lists five kinds.
2. Public API and the accept path, medium. The public types of section 2 (except `ConsumerFonts`, which lands in its own thin slice of T128), `ProducerEnvironment`, `ReasonTexts` with its English texts only, `ProducerSession` up to acceptance, and a conversation that reads frames and ignores each message until the connection ends; a frame it cannot decode is dropped with no call until slice 4. Tests: T118's `ProducerRegistrationTest`; in `ProducerSessionTest` over `InMemoryConnection`, `Accepted(1)` comes first; each refusal sends `Refused` with its kind and its English text from `ReasonTexts`, word for word (invariant 11 for refusals), calls `onRefused` and closes the connection; a frame that is not JSON after acceptance sends nothing and ends nothing; `serve` returns when the app closes and when the connection ends before any frame; `Trigger`, `DeviceChanged`, `Switched`, `FontVersionChanged` and `ComponentMeasured` after acceptance send nothing and end nothing; cancelling `serve` closes the connection; an observer that throws in `onRefused` makes `serve` throw it, with the connection closed; each `ProducerLimits` value below its minimum throws naming it. A public API change, so its own pull request.
3. Screens in the session, complex: concurrency, and the path of every screen. `Conversation`'s loop, `OpenedScreen`, `ScreenEvent`, `ScreenEvents.kt`, `ScreenOpening.kt`. Tests in `ProducerSessionScreenTest`: example 1 with no bridge arrives as `Screen(revision = 1, pending = false)` (invariant 8); a name with no screen gets `ScreenUnavailable` and `onScreenNotRegistered`, and a later `OpenScreen` works; invariants 3 and 4; `LocalConsumer.current` gives the introduction's `device`, `app`, `catalogVersion` and `fonts`; a state change sends a higher revision; a screen with one hand-written `ConsumerComponent` is sent with `pending = true`; a composition that throws at once, and an effect that throws later, give `ScreenUnavailable` and `onScreenStopped`, and the session goes on; a `LazyColumn` gives `ScreenUnavailable`, `onScreenNotSendable` and a disposed composition; `documentBytes = 100` gives `ScreenUnavailable` and `onScreenNotSendable`; with a connection whose `send` is held, five changes end in one `Screen` with the last state once it is released; the app closing and `serve` being cancelled each dispose the open composition and close the connection; every `ScreenUnavailable` reason is `ReasonTexts.screenUnavailable()` (invariant 11 for screens); invariants 6 and 7. Break per test. Can be split into open/replace/close first and failure/not-sendable paths second.
4. Unreadable frames and the trigger budget, small. `TriggerBudget` and step 6, using option A of rule 5a (every frame is decoded and the budget bounds reports). Tests: `TriggerBudgetTest` with a `TestTimeSource`, 100 takes in a window pass, the 101st does not, and after one second they pass again (break: never reset); in `ProducerSessionTest`, a frame that is not JSON calls `onMessageRefused` with the open screen's name and a fixed reason, and a later `OpenScreen` works; 101 such frames in one second give 100 calls; a `ComponentMeasured` with 10,001 measurements is refused the same way.
5. Reasons in the app's language, deferred. English only for now; builder-provided languages are left for later.
6. The Skiko check at start, small. `SkikoRuntime` and the call in the factory. Tests: a check that throws `LibraryLoadException` makes `Producer { }` throw `IllegalStateException` naming `skiko-awt-runtime-` and keeping the cause (break: swallow it); the real check passes with the test runtime.
7. The scene follows the viewport, deferred (#340 slice 2, ahead of T097 and T128). `SceneHost.resize(setup)` in the compat seam, `LiveScreen.resize(setup)` callable from any thread and applied on the scene thread before the next render, and the `ViewportChanged` route. First test, in `SceneHostConformanceTest`: a resized host lays a `fillMaxSize` box out at the new size and keeps a remembered counter. It is unproven: `CanvasLayersComposeScene` has `var size`, `var density` and `var layoutDirection` (read in the 1.12.2 sources), but `SkikoSceneHost` freezes its `WindowInfo` and `SceneSetup` today. If that test cannot pass, stop and report. Then in `ProducerSessionTest`, `ViewportChanged` sends a revision with the new root size and state kept.
8. The `OpenScreen` limit, deferred (decided later). Until then `OpenScreen` has no rate limit.

Thin font handle (small, part of T128 before screen slices): `ConsumerFonts` with only the bundled Roboto as its default family, and `fonts` on `Consumer`. Tests: a text in `LocalConsumer.current.fonts`' default family is read with no `family`; `family(name)` fails clearly for any name while no bundle is held.

Samples (T056 and T057, scoped): use a hand-written bridge in `dev.tonholo.ssrcompose.samples.server.bridge.v1` and hand-written bindings, with no catalog step yet.

Order: 1, 2, thin font handle, 3 (and 4, 6), then T125 slice 11 part A. Slices 5, 7 and 8 are deferred.

### R22: 9. Validation checklist

1. The public types match section 2 and [producer-api.md](contracts/producer-api.md); `Producer` is an interface with an internal implementation.
2. `Producer { }` fails at once for each registration rule, each limit below its minimum, and a missing Skiko runtime, each naming what is wrong.
3. Admission follows the order of section 2, and each refusal kind has a test.
4. `serve` runs in a `coroutineScope` under the session context, stores no scope, and closes the connection on every path (invariant 9).
5. Only the conversation sends after acceptance (invariant 2), and incoming is a rendezvous channel.
6. Replacing or closing a screen cancels and joins it before anything else happens (invariants 3 and 4).
7. Every row of "R22: who builds each case" behaves as stated, with a test for each T051 row.
8. Each failure path of section 3 has its test.
9. The observer is called only from the session's own coroutine (`ProducerSession` and `Conversation`), never on the scene thread, and its KDoc states the thread safety, no blocking, and untrusted values.
10. No timer runs for an idle session.
11. Reasons come only from `ReasonTexts` (invariant 11).
12. `PublicSignatureMarkerTest` passes.
13. The principle I gate holds: the session reads only a document's size, and example 1 with no bridge is sent not pending.
14. Security rules 3 to 8 are answered as in "R22: security".
15. `OpenScreen` has no rate limit until its limit is decided later, as section 4 says.

### R22: the seam with T125

`ScreenFrame.Sent.pending`, `ScreenFrame.OtherCatalog`, `LiveScreen`'s `catalogVersion`, `measuringObserver` and `measuringRounds`, and `ReportLimiter` are all on `main`.

T125 slice 11 is split into two parts:

- Part A (now, after T051's screen slices): routes `ComponentMeasured` through `ReportLimiter` into `LiveScreen.measured`, calls `ReportLimiter.showing(components)` before each frame and `ReportLimiter.dropViewport()` on each `OpenScreen`, reads `measuringRounds` and `measurementsPerSecond` from `ProducerLimits`, and wires the session's `MeasuringObserver` over a channel of 64 to the conversation so `onLayoutNotSettled` and `onMessageRefused` run off the scene thread.
- Part B (later, with T097 and T128): routes `DeviceChanged` and `FontVersionChanged` through `ReportLimiter` and `LiveScreen.contextChanged()`. The viewport is not in part B. #340 slice 2 routes `ViewportChanged` to `LiveScreen.resize(setup)` and ships ahead of T097 and T128, per [plan.md](plan.md#viewport-on-first-open-and-on-resize-340). Until part B, the producer ignores rotation, theme and font scale changes mid session.

### R22: security

Each rule of [the security rules](../../.ai/rules/security.md): 1 and 2, the transport's, unchanged; 3, the consumer's, unchanged; 4, admission refuses a contract version the producer cannot read before decoding; 5, invariant 6, and all session state is confined to its conversation; 6, T067's; 7, the introduction is checked by `core` while decoding and by T088's rules, a screen name is only a map key, and nothing from the app sizes anything before `core`'s checks pass; 8, the producer logs nothing, and the observer's KDoc says its values come from the app; 9 and 10, nothing here.

### R22: owner decisions

All accepted on 2026-12-05:

1. ADR 0032 (one coroutine owns each producer session): accepted.
2. Thin font handle first: `fonts` (`ConsumerFonts`) on `Consumer` with only the bundled Roboto; bundle loading stays in T128, and T051's sentence about loading moves there.
3. T125 slice 11 split: part A (reports, `ReportLimiter`, observer) now; part B with T097, T128 and the viewport resize. Until part B the producer ignores rotation, theme and font scale changes mid session. Superseded for the viewport on 2026-12-19 by the #340 split in [plan.md](plan.md#viewport-on-first-open-and-on-resize-340): live resize is #340 slice 2, not part B, and ships ahead of T097 and T128. Part B still holds `DeviceChanged` and `FontVersionChanged`.
4. Immutable collections: this stack lands before R21's immutable collection slices, on `Map` and `List`.
5. Samples: hand-written bridge in `dev.tonholo.ssrcompose.samples.server.bridge.v1` and hand-written bindings, with no catalog step yet.
6. Open points:
   - Refusal reasons: English only for now (the texts in section 2 are approved in PR 2); builder-provided languages are deferred.
   - Rule 5a, "dropped without being decoded": option A, every frame is decoded and the budget bounds the reports, not the decodes (needed for slice 4 / PR 10 only).
   - `OpenScreen` rate limit: decided later; until then it is the one path with no rate limit.

2026-12-06: The observer became `Producer.events: Flow<ProducerEvent>` under [ADR 0034](../../docs/adr/0034-producer-reports-events-through-a-flow.md).

### R22: for the engineering-manager

These change `tasks.md`, outside the system-architect's scope:

- T051: point to this section and ADR 0032; list slices 1 to 4 and 6 (slices 5, 7 and 8 deferred); move the loading of font bundles to T128 (T051 keeps the unknown font version refusal against the held versions, which are none until T128, and the Skiko check); note English-only reasons for now and no `OpenScreen` rate limit yet; update paths to `internal/registry/ScreenRegistry.kt` and `internal/session/`. The same path update applies to T067, T088, T089, T090 and T097 (`internal/session/` or `internal/admission/`).
- T125: split slice 11 into part A (now: `ComponentMeasured`, `ReportLimiter`, `MeasuringObserver`) and part B (with T097 and T128). The viewport resize is #340 slice 2, see owner decision 3.
- T128: add the thin font handle (`Consumer.fonts` with only the bundled Roboto) before the rest of T128; keep bundle loading and `FontVersionChanged` in T128.
- T056 and T057: note the scoped demo path using a hand-written bridge in `dev.tonholo.ssrcompose.samples.server.bridge.v1` and hand-written bindings, with no catalog step yet.
- T130: mark as done on `main` (`TextCallRewriter.kt` is registered in `SsrCompilerPluginRegistrar.kt`).

### R22: not proven

- That a live scene can be resized with state kept (slice 7's first test).
- That `Library.load()` throws `LibraryLoadException` with no runtime jar, and that `producer` can compile against `org.jetbrains.skiko` without a new dependency line (Skiko reaches it through Compose UI; read, not built).
- That detekt's `FunctionNaming` accepts the `Producer` factory function; if it does not, the worker asks before changing the detekt config.
- The memory a session adds beyond its scene, which T129 measures.

Connection ownership moved to the caller on 2026-12-06. `Connection` is `AutoCloseable`; callers close it with `use`, and `serve` never closes it ([ADR 0035](../../docs/adr/0035-the-caller-owns-and-closes-a-connection.md)). As history, R22's data flow step 7 and failure table said a send failure ended the session and `serve` returned normally; T051 propagates transport failures from `serve`.
