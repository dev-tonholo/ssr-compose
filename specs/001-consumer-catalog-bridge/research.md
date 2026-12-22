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

Written on 2026-12-09 in design mode, against `origin/main` at a5764073. It records two owner decisions of 2026-12-09 on the update pipeline, in [ADR 0039](../../docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md). The rules themselves are in [contracts/messages.md](contracts/messages.md#rules), rules 3b, 3f, 13 and 14, and are not repeated here. Slices 0 to 3 (T131 to T134) are on main.

#### The decision

- Decision: the consumer handles one `Screen` at a time and acknowledges it with `ScreenApplied(revision, shown)`. The producer keeps at most `FRAMES_IN_FLIGHT` frames of the open screen unacknowledged, 1 today, and renders only when it may send. The consumer shows a pending document once it is confirmed, and the producer then sends no second document.
- Rationale, the window: without it the 1,000-row screen at 100 ms ticks ran the phone out of memory in three runs of three, and with it the app lived in three of three (P62, [#344](https://github.com/dev-tonholo/ssr-compose/issues/344)).
- Rationale, the confirm rule: an update that changes no size pays a round trip and a second full document today, about 330 ms of 375 ms on the small home screen ([#346](https://github.com/dev-tonholo/ssr-compose/issues/346)). The document already says what the producer laid out, so the device can tell that its own measurement equals it.
- Alternatives considered are under "Rejected alternatives" below.

#### Why today's code fails

Read from the code at a5764073, and matched by P62's baseline runs:

- The producer's send returns as soon as the transport takes the frame, so nothing slows it.
- The consumer applies a frame and at once takes the next. A pending document replaces the one before it and drops the reports waiting for that one.
- The collector sends at the start of the next frame. When frames arrive faster than the device finishes one frame of work, every report names an old revision and is dropped. So no document is ever shown, and frames pile up in the app's memory.

#### Boundaries

- `core` owns `ScreenApplied` and the one definition of a document's confirmed form (every component `measured = true`). It knows nothing of windows or of when a frame is done.
- `producer` owns the window and its constant, render on demand, and the check of `shown = true` against its own reports. The scene thread still decides everything about frames ([ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)). It never learns which tree on the device measured.
- `consumer` owns when a frame is done and whether a pending document is confirmed. It still chooses no position, size or order.
- No public API changes. `ScreenApplied` carries the internal opt-in marker like every other message ([ADR 0014](../../docs/adr/0014-one-opt-in-marker-for-internal-api.md)), and `FRAMES_IN_FLIGHT` is internal to `producer`.

#### What P62 ran, and what it did not

- It ran the window: one unacknowledged frame, the consumer taking the next frame only after the one before was handled, and `ScreenApplied` on the wire.
- It sent the shown acknowledgement at the start of the frame after the first draw of that revision. Rule 13 is worded to match.
- It had safety timeouts of 30 seconds on the app and 60 on the server. None fired in any run. The rule has no timeout.
- It did not run the confirm rule. Every pending frame was acknowledged with `shown = false`, so P62 did not exercise rule 3f or the producer's check of `shown = true` (both sides were later built and verified in unit, desktop UI, and contract tests, not yet run on a device).
- It did not run a window above 1.

#### Invariants

Each is a test to write before the code. The numbers are this section's own.

1. The consumer never holds more than one `Screen` it is not done with. It is done with a pending one at the start of the frame after the one that measured it, whatever was measured. Check: consumer session tests where three frames offered at once are taken one by one, a pending document that measures nothing is acknowledged after one frame, a document replaced by a problem is acknowledged with `shown = false` and the next frame is taken, so a later server fix replaces the problem, and no frame is taken while the frame clock does not tick.
2. The producer never has more than `FRAMES_IN_FLIGHT` unacknowledged `Screen` messages of the open screen, and does not render while the window is full. Check: `LiveScreen` tests with a scene that counts renders. Given a frame out and ten state writes, then no render and no frame. When it is acknowledged, then one render and one frame with the latest state. An acknowledgement for another revision is ignored. A new `OpenScreen` starts with an empty window. Reports are applied while the window is full. A screen with no app component and empty bindings is acknowledged and followed by the next frame (rule 15 of [the architecture rules](../../.ai/rules/architecture.md)). And a contract test: the real pair, with a server tick faster than a slow fake frame clock, never has two frames waiting.
3. A `shown = true` that does not match what the producer holds is answered by a corrected `Screen`, the next one the producer sends. No time bound is promised for when the device draws it. Check: `LiveScreen` with a model device that says shown and reports another size, and one that says shown and reports nothing. Each gets a corrected `Screen`.
4. A device that holds a pending document is never left without a next `Screen` once the producer holds a report for every component. Check: an equal report with `shown = false` gets the `Screen` that is not pending, with the report before and after the acknowledgement; and the contract test of examples 1 to 3 passes with a consumer that never confirms.
5. A pending document is shown only when confirmed, and only after its report left (R20 invariant 8). Check: one pixel of difference in a size, a slot space or a slot name keeps the old screen.
6. A confirmed update sends one document. Check: the frames of a `LiveScreen` with a model device, and of the real pair for one tick of the home screen.
7. The report of a confirmed document reaches the producer. Check: after a confirmed show, the producer's record of each asked component is measured.
8. Under the round limit, every shown component's box is still the device's measurement of what the document shows ([ADR 0031](../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md)). Check: the contract test of examples 1 to 3.

#### Principle I and security

- Principle I: the device decides when a document the producer laid out is shown. It chooses no position, size or order, and R20 invariant 1's greps stay. A screen with no app component is never pending and is acknowledged like any other (invariant 2).
- [The security rules](../../.ai/rules/security.md), rules 5 to 7: `ScreenApplied` is untrusted. It sizes nothing, is checked in constant time against the session's own unacknowledged frames, makes room at most once per `Screen` sent, and never ends the session. One that matches nothing is ignored with no report, so a flood of them costs decodes and no observer call. Rule 8: nothing of it is logged at a level that ships.
- A device that lies with `shown = true` can only make its own screen show a box it did not measure, and the producer's check sends it a corrected `Screen`.

#### Numbers

P62, Moto G6, medians of three runs with the lowest and highest in brackets. "Never shown" is the share of server changes that never appeared in a drawn frame.

| Screen and ticks | Window | Shown updates per second | Change to drawn, median ms | Never shown % | Alive at the end |
|---|---|---|---|---|---|
| home, 100 ms | off | 7.22 (6.77 to 7.51) | 87 (82 to 117) | 27.5 | 3 of 3 |
| home, 100 ms | on | 6.18 (5.86 to 7.03) | 158 (71 to 175) | 37.9 | 3 of 3 |
| home, 100 ms, 150 ms added each way | off | 0 | none drawn | 100 | 3 of 3 |
| home, 100 ms, 150 ms added each way | on | 1.55 (1.52 to 1.55) | 941 (941 to 994) | 84.5 | 3 of 3 |
| 1,000 rows, 100 ms | off | 0 | none drawn | 100 | 0 of 3, out of memory after about 100 s |
| 1,000 rows, 100 ms | on | 0.33 (0.31 to 0.36) | 4,106 (3,231 to 4,755) | 96.7 | 3 of 3 |
| 1,000 rows, 1 s | off | 0.49 (0.47 to 0.50) | 3,053 (3,011 to 3,333) | 52.4 | 3 of 3 |
| 1,000 rows, 1 s | on | 0.33 (0.30 to 0.40) | 3,809 (3,095 to 3,902) | 66.7 | 3 of 3 |

- The cost of the window on good Wi-Fi is about one round trip per update: 87 ms to 158 ms on the home screen.
- The window alone does not make the large screen fast. Each update still holds the main thread 0.72 to 0.83 seconds ([#343](https://github.com/dev-tonholo/ssr-compose/issues/343)), so 0.33 updates per second is what the device can draw.
- The window-off and window-on groups ran about an hour apart and were not interleaved, on one phone. Part of a small difference can be drift.

#### Rejected alternatives

- Limits on the transport's queues as the mechanism. The transport is the app's (principle V, architecture rule 9).
- The device keeps only the newest frame it received. It must decode each frame to know what it is, and the producer keeps working for frames nobody draws.
- An acknowledgement sent when the frame is taken, not when it is drawn. One more frame can queue behind a busy device, and the main thread gets no gap between frames.
- A timeout that sends without an acknowledgement. It brings the pile-up back for a device that is stuck, and an app in the background must not be sent frames.
- A larger window now. The producer could build a frame on sizes the device is about to correct. The constant stays so a probe can try it.
- A producer rule that guesses a size will not change. It is not exact, and ADR 0031 turned down showing a box nobody measured.
- A "settled" message from the producer in place of the device's own decision. It keeps the round trip, which is the cost to remove.
- Spreading the first off-screen measuring over several frames, dropped by the owner on 2026-12-09 after P63. With a budget of 4 or 8 ms per frame the first screen came about 1.2 to 7.2 times later (500 panels: 4.8 s to about 12.2 s; 500 tickers: 1.3 s to 8.2 or 9.3 s). The longest frame while measuring 500 panels went from 1,013 ms to 844 or 903 ms. The frame that then shows every component at once stayed at 1.5 to 1.7 s in every setting, and spreading does not touch it.

#### Open problems

- The show frame. The first frame that composes and draws every component of a large screen takes about 0.6 s at 200 panels and 1.5 to 1.7 s at 500 on the Moto G6 (P63). No fix is designed here.
- Applying an update on the main thread ([#343](https://github.com/dev-tonholo/ssr-compose/issues/343)): 0.72 to 0.83 s per update of the 1,000-row screen. This and the show frame are where the next effort goes.
- The producer still reads the whole semantics tree for every frame ([#345](https://github.com/dev-tonholo/ssr-compose/issues/345)).

#### Not proven

- The confirm rule on a device, and how long a confirmed show takes from the pending frame to the frame drawn.
- Server CPU per update once one document is sent in place of two.
- A window above 1.
- Everything on a second device. P62 and P63 ran on the Moto G6 only.

#### For the engineering-manager

spec.md and tasks.md are outside the system-architect's scope, so these are proposed only:

- spec.md has no requirement for update rate, bounded memory or update smoothness, and principle VII asks for a named upper bound for update rate. The system-architect's report of 2026-12-09 holds draft success criteria.
- The work splits into five slices, in this order: the consumer handles one frame at a time; `ScreenApplied` in `core` with both sides passing it on; the producer's window and render on demand; the producer's side of a confirmed show; the consumer confirms and shows. The first three end the crash. Each slice gets its tasks in [tasks.md](tasks.md) when the work is planned, with the invariants above as its tests.

#### Reconciling and working by change (#343)

Recorded from the 2026-12-09 update pipeline design for [#343](https://github.com/dev-tonholo/ssr-compose/issues/343) (slices 4, 5, 6a and 6b; tasks T135 to T138).

##### Terms

Frame, handled, and confirmed are defined in [contracts/messages.md](contracts/messages.md#rules) (rules 3f, 13 and 14) and in [One frame in flight and a confirmed show](#one-frame-in-flight-and-a-confirmed-show-344-346) above.

- Held document: the latest document the consumer received for the open screen, shown or held aside.
- Asked component: a `Component` node with `measured = false`.
- Unsettled: a component whose measurement differs from its node in the held document, whether or not a report for it was sent.
- Draw path: the nodes the screen draws for a document: every child of a box or scroll, the `selected` variant of each switcher, and every slot of a component. A component in a variant that is not `selected` is off the draw path.

##### Rules and boundaries

1. Identity. The consumer reconciles every received document against the held one, off the main thread. A node whose own fields and whole subtree equal the held node with the same id is replaced by the held object. A child list or a slot content whose nodes are all held objects is replaced by the held one. The result carries, besides the document: its nodes and components by id, the component and slot that hold each component, the asked ids in document order, the draw position of each component on the draw path (absent for a component off it), whether it can be measured at the device's density, its confirmed form (under the Boundaries subsection of [One frame in flight and a confirmed show](#one-frame-in-flight-and-a-confirmed-show-344-346) and [rule 3f](contracts/messages.md#rules)), and what changed since the held document: the changed or new nodes and the components that left.
2. Nothing heavy per document. No remembered object under `ShownScreen` or `PendingScreen` is rebuilt per document unless building it costs the same whatever the size of the document. A measure policy is remembered on the node it reads.
3. Work by change. Every main-thread step that runs once per document touches only changed, left, asked and unsettled ids. The shown collector lives as long as the screen.
4. One unsettled set per screen. The unsettled ids live in one set that `ScreenContent` remembers with the shown sizes and the density, beside them in `ScreenRendering`. The shown collector and every pending collector read and write that same set; no collector keeps its own. A collector adds an id when its measurement differs from its node in that collector's document, and removes it when the two match or when that document has no node for it. The shown collector also removes the left ids in `show`. The set is relative to the held document, as the term says, so it survives each pending collector and needs no shown screen.
5. Two indexes, two kinds of caller. The collectors and the measurable check read the full indexes (`nodesById`, `componentsById`, `askedIds`), as their walks did before slice 6a, since they compare and report and a component off the draw path has no size. Ownership and placement read the draw path, as the `drawnChildren` walk did: a component off it is owned by neither tree, and the off-screen list keeps draw order. The draw path follows the document's `selected` only. The device's local choice of a variant ([ADR 0018](../../docs/adr/0018-local-switcher-for-interactions-without-a-round-trip.md), T127, not built) is device state by switcher id, not document content, so the reconciler never sees it; ADR 0018 and the producer refuse an app component inside a variant, so that choice never changes which components are drawn. If a later decision lets components sit in variants, that decision must make the device's choice an input of ownership, owned by the screen that holds the choice, and this rule changes with it. A changed `selected` changes the switcher node, but the components under it stay held objects, so a component that enters or leaves the draw path is not a changed id; ownership still sees it because it is decided per latest document from the draw positions.

Boundaries:

- `core` owns the confirmed form (`withEveryComponentMeasured`) and knows nothing of reconciling.
- `consumer`, package `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document`: `DocumentReconciler` and `AppliedDocument` (new, plain Kotlin, no Compose runtime). They know documents only. They know nothing of sessions, measuring or the wire.
- `consumer`, package `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session`: the session decides when a frame is taken, when it is handled, and what is sent. It calls the reconciler in the decoding context. It never reads a node's content.
- `consumer`, packages `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure` and `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen`: decide confirmed or not, from the owners and the sizes they already hold. They do not know about acknowledgements.
- Reconciling with [ADR 0040](../../docs/adr/0040-the-consumer-session-is-main-thread-only.md): the session state stays main-thread-only; the reconciler runs in the decoding context on an immutable `AppliedDocument` handed to it as a value, and only the result is published on the main thread.

##### Invariants (continued)

9. Reconciling changes nothing a reader can see: the reconciled document equals the decoded one. Test: slice 4 (T135), random documents and the three probe screens.
10. An unchanged subtree is the held object. Test: slice 4 (T135), `===` on every node outside the changed path.
11. An update that changes one node recomposes that node and its ancestors only, and measures no other component. Test: slice 5 (T136), counted with fakes the composables already call.
12. No step that runs once per document walks the document on the main thread. Test: slices 6a and 6b (T137, T138), a document whose child lists count their own iteration, applied with one changed node.
13. A component whose size differs from its node is sent again for every new revision until the node matches, also when the difference was first seen during a pending revision and the next revision is pending too. Test: slice 6a (T137), a report the model producer ignores; slice 6b (T138), two pending revisions in a row, the first one's collector seeing a live size change of a shown component, the second one still holding the old size as measured.
14. Ownership and placement see only the draw path. A component in a variant that is not `selected` is owned by neither tree and never composed off screen. Test: slice 6b (T138), an asked component under an inactive variant, and a measured one under an inactive variant whose id is composed on the shown screen.
15. The off-screen list is in draw order, the order the `drawnChildren` walk gave. Test: slice 6b (T138), the review's case: off-screen measured P whose slot holds shown-owned S with asked T, then asked U, gives P, T, U.

##### Slices

###### T135 (#375): Slice 4, the reconciler (rule 1), about 700 lines, consumer, plain Kotlin

Touches: principle I (the reconciler changes no position, size or order: invariant 9), principle II (`withEveryComponentMeasured` is in `core`), principle VIII (all internal), and the stability rule of [ADR 0033](../../docs/adr/0033-ui-inputs-use-immutable-collections.md).

- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/AppliedDocument.kt`, new, a plain class compared by identity: `document`, `nodesById`, `componentsById`, `slotParents` (for a component inside a slot: the component and the slot name that hold it), `askedIds`, `measurable` (the density it was checked at and the result), `confirmed` (the same document in its confirmed form under the Boundaries subsection of [One frame in flight and a confirmed show](#one-frame-in-flight-and-a-confirmed-show-344-346) and [rule 3f](contracts/messages.md#rules), or itself when nothing is asked; [T149](#t149-459-the-confirmed-form-is-prepared-off-the-main-thread) moved it into the reconciler's result and `PendingDocument`, so `AppliedDocument` has no such field). T138 adds `drawOrder` (rule 5); this slice's pull request does not change for it.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/DocumentChanges.kt`, new: `changedNodes`, `changedComponentIds`, `leftComponentIds`, and `plus` to join two steps.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/DocumentReconciler.kt`, new: `reconcile(held: AppliedDocument?, received: ScreenDocument, density: Float)` returns the applied document and its changes. It builds each node with reconciled children, and returns the held node when the two are equal. Equal child lists and slot contents are replaced by the held ones, so `ComponentSlots.update`, which compares slot contents by identity, writes nothing for them (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ComponentSlots.kt`). The measurable check runs on changed nodes only when the held document passed at the same density. `canMeasure` in `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/MeasurableDocument.kt` becomes internal for it.
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/MeasuredDocument.kt`, new: `ScreenDocument.withEveryComponentMeasured()`, the one definition of the confirmed form.

Tests: invariants 9 and 10. A moved node keeps its child list object. A changed leaf gives new objects on its path only. A component that left is in the left ids. An asked component is in the asked ids, in document order. Slot and switcher children are reconciled, and an unchanged slot content is the held object. No held document gives every node as changed. The confirmed form equals the document with every component measured and shares every other node. A density change checks every node. Break: return the held node without comparing, and invariant 9 fails.

###### T136 (#376): Slice 5, the apply path uses it (rule 2), about 750 lines, consumer

Touches: principle I and architecture rule 14 (still one exhaustive `when` over the node kinds, nothing arranged), principle VI (looked at on a device), the Compose rules and [ADR 0033](../../docs/adr/0033-ui-inputs-use-immutable-collections.md).

- `ConsumerSession.Conversation.decode` reconciles in the decoding context against the held document (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt`).
- `SessionState.Showing` and `PendingDocument` hold an `AppliedDocument` and the `DocumentChanges` since the last shown document, or since the held one for a pending document. `SessionDocuments` joins the changes of pending steps until a document is shown (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/SessionDocuments.kt`).
- `ShownScreen` (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreen.kt`): `rememberIsMeasurable` reads `applied.measurable` when the density matches and checks on the spot only when it does not. ShownScreen applies `placedOnlyWithoutProblems(problems, applied)` and `completingOnDraw(drawn)`, plain modifier extensions built from plain values on each recomposition. `MeasuredComponent` (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuredComponent.kt`) remembers its policy on the node and the sizes.
- `AppliedDocument` and `DocumentChanges` get the `@Immutable` marks required by [ADR 0033](../../docs/adr/0033-ui-inputs-use-immutable-collections.md) as part of #294, when core's document types move to immutable collections.

Tests: invariant 11 on 1,000 rows. Scroll position and a fake binding's state survive an update. A pending update still recomposes no shown binding. Count with fakes the composables already call: the binding for components, the fonts for texts. If a text cannot be counted through its fonts, stop and ask before adding a hook to production code. Device check: the `rows` screen updates with no visible freeze. Run the Moto G6 check below after this slice. Break: recreate the shown tree on each revision, and the count test fails.

###### T137 (#377): Slice 6a, the collector and the per-document helpers work by change (rule 3), about 650 lines, consumer

Touches: FR-076 and ADR 0031 (a difference is still reported, case 3 kept by the unsettled set). Consumer only. No wire, no public API.

- `MeasureCollector` (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasureCollector.kt`): built from the density, the sources and `send`, with no document. `show(revision, applied, changes)` takes the component index from `applied`, forgets `lastSent` for the changed, asked and left ids, and queues changed, asked and unsettled ids to be checked. It keeps `unsettled`: an id is added when its measurement differs from its node and removed when it matches or leaves. T138 moves this set out of the collector into the screen (rule 4); this slice's pull request does not change for it. `collect` flushes the queued and the measured-again ids at the next frame. No replay of every measured id. `indexComponents` and `MeasureSources.replayIds` (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasureSources.kt`) are removed for the shown side.
- `rememberShownCollector`: one collector per `sources` and density. A `SideEffect` calls `show` (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuringDocument.kt`).
- `StateLedComponents` (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/StateLedComponents.kt`): `retain(document)` becomes `forget(leftIds)` and `clear()`. `SessionDocuments.replace` passes the left ids since the last shown document (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/SessionDocuments.kt`).

Tests: invariants 12 and 13. A component that measures again is still compared and sent. A state-led mark is dropped when its id leaves. A report dropped by a new document is sent again for it (two-trees invariant 10). The two-trees collector tests pass unchanged. Break: drop the unsettled set, and invariant 13 fails.

###### T138 (#378): Slice 6b, the component owners work by change (rule 3), about 450 lines, consumer

Touches: the two-trees rules 1 to 4 as merged (same answers, same tests), FR-076 and ADR 0031 (invariant 13 across pending revisions). Consumer only. No wire, no public API.

- `AppliedDocument` gets `drawOrder`, a map from each component id on the draw path to its position in draw order (rule 5). The reconciler builds it in `indexNodes` from its pre-order, which carries whether each entry is on the draw path: a variant's children are on it only when the variant is the switcher's `selected` one and the switcher is on it. The pre-order of the reconciler is the order of the old `drawnChildrenWithSlots` walk for the components on the draw path. No extra walk; off the main thread (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ReconcileResultAssembly.kt`, `DocumentReconciler.kt`, `AppliedDocument.kt`).
- `ShownComponents` holds the shown `AppliedDocument` in place of the document (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/ComponentOwners.kt`).
- `ComponentOwners` takes the latest `AppliedDocument`. Its answers stay: `measuresOffScreen`, `shownNode`, `composedShownNode`, `isStateLed`, `ownerOf`, `offScreenComponents`. Inside, the owner of an id is decided when asked and kept: an id absent from the latest `drawOrder` is off screen and never in `offScreenComponents` (invariant 14); otherwise the shown screen owns it when it has the component composed and either the id is state-led, or the latest node is the shown object, or the two inputs are equal and the node does not ask for a fresh slot space. `offScreenComponents` is built from `askedIds`: each asked id on the draw path that the off-screen tree owns, plus each off-screen parent up the `slotParents` chain, with the same placements as today, then sorted by `drawOrder` (invariant 15). The sort costs the retained entries only. No walk of either document.
- The screen's unsettled set (rule 4): a small class in `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure`, remembered in `ScreenContent` with the shown sizes and the density and carried by `ScreenRendering`. `MeasureCollector` takes it in both constructors and keeps no set of its own. The `CollectorHolder`, the `onCollector` callback and the `shownUnsettledIds` parameter go (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreen.kt`, `PendingScreen.kt`).
- `PendingScreen.rememberOwners` passes the applied documents (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingScreen.kt`). The pending collector takes the pending document's `changes`. Its first flush checks, against the pending document: the asked ids, the changed component ids of that pending step, the ids its own sizes measured, every id in the screen's unsettled set, and the ids the shown and pending sizes queued since. It replays no shown size that is in none of these. The changed ids cover a shown size that matched the old node and differs from a changed, unasked pending node. The step's changes are enough, not the changes joined since the shown document: under [ADR 0039](../../docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md) the producer sends the next revision only after this one is acknowledged, and a pending revision is acknowledged after its first flush, so every pending step is checked once and what differed is kept in the set. If `FRAMES_IN_FLIGHT` ever goes above 1, the first flush must take the joined changes instead.

Tests: invariants 12 to 15 for a pending document. `ComponentOwnersTest`, `PendingOwnershipTest`, `PendingCompositionTest` and `MeasuringDocumentTest` pass with only their construction changed. Given 1,000 composed components and one asked, then one input is built. Two pending revisions in a row: shown A matches; the first pending collector sees A's live size change and sends it; the second pending document still says A's old size, measured; its collector sends A again (invariant 13). A changed, unasked pending node whose shown size no longer matches it is sent in the first flush. The collector tests drain the fixture's changed queues before collecting, so each candidate list is what makes its test pass. The reconciler: a component in an inactive variant has no `drawOrder` and switching `selected` moves it in. Break: start each pending collector with an empty set of its own and the two-revision test fails; decide every composed id up front and the count test fails; drop the `drawOrder` check and invariant 14's test fails; drop the sort and invariant 15's test fails.

##### T149 (#459): the confirmed form is prepared off the main thread

Recorded on 2026-12-19 by the system-architect against main at 683103dd, for [#459](https://github.com/dev-tonholo/ssr-compose/issues/459) under #343. The owner approved this design before it was written down. It moves existing work to another thread and changes no behaviour: no threshold, wire format, public API, layout or product change, and no ADR. A material change to it goes back to the owner before code.

###### Why T149

The release checkpoint of [#372](https://github.com/dev-tonholo/ssr-compose/issues/372#issuecomment-7878422031) still fails SC-017. Its trace triage ([#343](https://github.com/dev-tonholo/ssr-compose/issues/343#issuecomment-7878555117)) found that `SessionDocuments.confirm` builds the confirmed form on the main thread: `AppliedDocument.asConfirmed` runs `withEveryComponentMeasured` over the whole tree, then walks the result again to rebuild `nodesById` and `componentsById`. The main-thread spans captured before the lifecycle recorder filled were 11.32 to 16.52 ms on `rows-1000` and 22.67 to 41.85 ms on `nodes-1000`. That breaks invariant 12, and rule 1 already lists the confirmed form among what the reconciler's result carries; T135's text named a `confirmed` value, while the code builds it on demand in `confirm`. T149 brings the code back to rule 1 and invariant 12. It does not optimize the build itself. The extra frame work the trace showed was diagnosed after the device run, in [the frames section of measurements.md](measurements.md#frames-over-33-ms).

###### Design

1. Who builds it. The reconciler builds the confirmed form from the immutable `AppliedDocument` it just assembled, inside the same `withContext(decodingContext)` call of `ConsumerSession.Conversation.decode`, and its result carries it (rule 1). It uses the existing helper `ScreenDocument.withEveryComponentMeasured()` in `core` and the index rebuild `asConfirmed` runs today, so the code stays the same and only the thread and the time change. The session passes only whether the `Screen` is pending and reads no node content.
2. When. Only for a `Screen` with `pending = true` and a non-empty `askedIds`. A pending document with nothing asked uses its `applied` object as its confirmed form, with nothing allocated. A `Screen` with `pending = false` gets none, since it is shown at once and never confirmed (rule 3f).
3. Where it lives. `PendingDocument` takes it from the result and keeps it as a value next to `applied`. `AppliedDocument` gets no field for it, so neither a shown document nor the held document that the next reconcile reads refers to a second form, and the confirmed form refers back to nothing.
4. Publication. `SessionDocuments.confirm` keeps its conditions and their order: the revision is pending and unanswered, `reports.awaitSent(since = pendingQueueMark)` is true, and the same check passes again after the wait. Only then does it write `SessionState.Showing` with the confirmed form of the `PendingDocument` that passed the check. The changes it publishes, `stateLed.components.forget`, the report clearing and the acknowledgement of rule 13 stay as they are.
5. Retry and cancellation. When `documents.held` changed during the call, the `decode` loop reconciles again and builds the confirmed form again with it. A discarded or cancelled call publishes neither.

###### Ownership

`core` keeps the one definition of the confirmed form. `consumer/internal/document` builds it as a plain function of immutable values and knows nothing of sessions or threads. `consumer/internal/session` decides that one is needed, asks for it in the decoding context, holds it in `PendingDocument` and publishes it on the main thread. The session state stays main-thread-only ([ADR 0040](../../docs/adr/0040-the-consumer-session-is-main-thread-only.md)) and is written only by `holdAside`, `replace` and `confirm`; T149 adds no coroutine, dispatcher, lock, flow, snapshot state or effect. `consumer/internal/measure` and `consumer/internal/screen` still decide rule 3f from the pending `applied` and never see the confirmed form. The producer owns layout ([ADR 0031](../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md)); the confirmed form changes `measured` only.

###### Invariants of T149

Numbers continue those of T141.

22. Parity. After a confirm, the shown document is the pending one with `measured = true` on every component and `askedIds` empty. Every node, child list and slot content off the paths from an asked component to the root is the same object as in the pending document. Ids, positions, sizes, slot names and `space`, child and slot order, `slotParents`, `drawOrder`, `scrollIndexes` and `measurable` are the pending document's, and `nodesById` and `componentsById` hold the confirmed nodes under the same keys in the same order. The published changes are those today's code publishes.
23. Nothing extra. A pending document with nothing asked publishes its own `applied` object, and a document that is not pending gets no confirmed form.
24. No walk on the main thread. Promoting a pending document reads none of its child lists on the main thread (invariant 12).
25. One lifecycle. A confirmed form is published only after the pending document's reports left and while its revision is still pending and unanswered (rules 3b, 3f and 13). A pending document that is declined, replaced by a mismatch or another problem, superseded by a newer `Screen`, dropped by a retry or reconnect, or whose session or confirm is cancelled, publishes nothing, and its confirmed form goes with its `PendingDocument`.
26. Bounded retention. A session retains at most one confirmed form: the one `PendingDocument` holds (rule 13 with `FRAMES_IN_FLIGHT = 1`), reachable only through it. A declined pending document stays held until the next `Screen` replaces it, so its form can coexist briefly with the next form still being prepared in the decoding context. When the held document changes during a reconcile, the retry discards the build it made and builds again, so one build is thrown away. Nothing caches or queues confirmed forms. The type holds the retention rule; the device run measures what the two overlaps cost.
27. Reuse continues. The next `Screen` reconciles against the shown confirmed form as today: unchanged subtrees stay the held objects (invariant 10) and unchanged scrolls keep their `ScrollIndex`.

###### Cost, as assumptions

These were written before any device run. The device checks below measured them, and their results are in [measurements.md](measurements.md#t149-confirmed-form-off-the-main-thread-moto-g6-459).

- Main thread: the confirm loses both walks and keeps its state writes and `forget(leftIds)`, which grow with what changed. Recomposition after the show does not change, because the nodes on asked paths are new objects, as today.
- Off the main thread: every pending document with an asked component pays the build, including one that is then declined, mismatched or superseded and that pays nothing today. An accepted frame moves the cost and a declined frame adds it. The cost is assumed close to today's main-thread span for the same document. Whether it competes with the main thread for CPU on the Moto G6 is not proven. It counts towards the 50 ms of SC-020. A retry after the held document changed discards one build and pays for a second, which is a cost to measure, not one this section bounds.
- Memory: the confirmed form (two index maps of the document's size, plus new nodes and lists on the asked paths) now lives from decode until it is promoted or dropped, where today it lives from the confirm on. The garbage of one build is the same as today's confirm. A declined pending document keeps its form until the next `Screen` replaces it, so for a short time that form and the next one being prepared are both alive. The assumption is the same heap peak within noise under the same workload, and more allocation in total when frames are declined. Both the overlap and the discarded build are costs to measure, and no ceiling is claimed beyond SC-018's.
- If paired data shows that the preparation breaks SC-020, or that heap or garbage collection gets worse, stop and escalate. Do not change a threshold, skip the build for some documents or add a cache.

###### Tests first for T149

Behaviour tests in `consumer/src/commonTest`, through `ConsumerSession`, `SessionDocuments` and the reconciler's result, never through a private function name ([the testing rules](../../.ai/rules/testing.md)). Run `./gradlew :consumer:jvmTest` and `./gradlew :contract-tests:jvmTest` while building.

1. Red on main: no walk at promotion (invariant 24). A first `Screen` that is pending, with an asked component and an unchanged `Box` whose children are a list that counts its reads, as `FakeCountingChildren` in `ShownCollectorChangesTest` does. Decode and hold it aside, then record the reads. Report its measurement and call `confirmPending` before the frame is handled, as `PendingScreen` does. Then the revision is shown and the read count did not grow. Today it grows.
2. Red on main: prepared before promotion. For a pending `Screen`, the confirmed form is present once the frame is held aside, and the shown `applied` after the confirm is that same object.
3. Green before and after: shape and identity (invariants 22 and 23). A pending document with an asked component in a slot, under a scroll and next to a switcher: the shown document equals the pending one with every component measured, with `assertSame` on unchanged subtrees, child lists and slot contents, and the same ids, slot names, slot spaces, order, `drawOrder` and `scrollIndexes`. A pending document with nothing asked shows its own `applied` object, and a `Screen` that is not pending shows its reconciled object.
4. Green before and after: report, then promote, and decline (invariant 25). The tests in `ConsumerSessionConfirmedShowTest` pass with only their construction changed. New ones: a pending revision superseded by a newer pending `Screen` before its confirm publishes nothing, and the newer one's form is shown when it confirms. A retry during the report wait publishes nothing. A session cancelled while it decodes a pending frame changes no state.
5. Green before and after: reuse (invariant 27). After a confirm, a `Screen` that changes one leaf keeps every other subtree as the shown confirmed object.

The two confirmed-form tests in `DocumentReconcilerTest` change only how they get the form. Break checks: build the form in `confirm` again and test 1 fails. Publish the pending `applied` and test 3 fails on `measured`. Build a form when nothing is asked and test 3 fails on sameness. Publish before `awaitSent` and the report-first test fails. Keep a superseded document's form and the supersede test fails. Before the pull request, run `./gradlew build` and `./gradlew check --configuration-cache`.

###### Device validation checklist, Moto G6 (Android 9, 60 Hz)

This is QA's checklist, and it is also the list the system-architect checks the delivery against.

1. Same build and procedure as the #372 checkpoint: signed `currentRelease`, speed-compiled. T149's head is paired with its base on main, built on the same day with the same server build and run in ABBA order, with every APK SHA-256 recorded for both APKs, and the SHA-256 and source revision of the server artifact that served both legs.
2. Same fixture and rate on both sides. The pinned comparison workloads are the 1-second ticker cases `rows-1000` and `nodes-1000` (the top ticker changes once per second, above unchanged content) and `home-100`, the home screen at 100 ms ticks, as a no-regression row. They compare the head with its base. They are not SC-017's single-row qualification, which stays open under T145.
3. Coverage. Each leg's recorders cover its whole scored window with no dropped event. Each leg has more than zero pending documents, `ComponentMeasured` reports, confirmed shows and `ScreenApplied(shown = true)`, because a leg with no confirm says nothing about T149.
4. Confirm window. The main-thread span of each confirmed revision, from the resume of the confirm to the state write, on both sides of the same run. On the head it should not grow from `rows-1000` to `nodes-1000`.
5. Preparation cost. The off-main span of each build, the decode, reconcile and build total against SC-020's 50 ms, and the number of declined or superseded pending revisions with what their builds cost.
6. Memory. `heapPeakMb`, `heapEndMb`, `gcCount` and `gcMillis` for the same workload on both sides, reported as the difference. SC-018's 16 MB limit is a gate only where SC-018's own workload ran.
7. Visible progress. Shown updates per second, `changeP50` and `changeP95`, frames over 16.7 ms and 33 ms, and SC-017's main thread median and p95 per update, reported against the unchanged 8, 16 and 33 ms limits. Report the comparison of the pinned workloads unchanged. Whether SC-017's actual single-row qualification passes is decided under T145, not here.
8. Pending work. At most one frame waiting (rule 13), never more than one pending document, and no crash or ANR.
9. Visual parity. The head draws the confirmed shows the same as the base, with no slot or geometry difference.
10. Tooling. If the confirm or the build has no trace section, QA adds one with a throwaway patch applied to both sides and records the patch's SHA-256, as the tracer patch in [measurements.md](measurements.md) was recorded.

Criteria stay as written. The upper rate of the spec is one server change of an open screen every 16 ms, and SC-017 to SC-021 hold at any rate up to it; the 1-second cases do not replace that. SC-020's 50 ms is for decoding and preparing one update of a 1,000-row screen, off the main thread, and T149's build is part of that preparation.

###### Result

The paired run and the garbage collection run are recorded in [measurements.md](measurements.md#t149-confirmed-form-off-the-main-thread-moto-g6-459), with the revisions and the limits. It has figures for item 4 (the confirm), item 5 (the preparation of accepted builds), item 6 (peak heap, and GC time and count over 20 runs), item 7 (updates shown per second and frames over 33 ms) and item 9 (visual parity on two of the three screens). Item 5 is only partly answered by those runs, because no declined or superseded revision fell inside a scored window of the pre-rebase paired run (which keeps its `INCOMPLETE` status). A later run on the rebased code, on a screen where every update is declined, measured the cost of dropped builds, with the time to the shown correction; see [Declined updates](measurements.md#declined-updates). Item 7 leaves out frames over 16.7 ms, frame p50 and p95 and main thread running time per update, and item 6 leaves out end heap for the paired run. Item 8 has the most frames waiting but, in the pre-rebase runs, not the number of pending documents; the declined-update run recorded the pending documents alive at once (1 in every run). The paired run is `INCOMPLETE` by the rules below. The runs measured the commits before the rebase on #453 and #454. None of it says SC-017 to SC-021 pass.

When data is incomplete, the run is `INCOMPLETE` with the reason, not a pass. Check for: a recorder that filled or dropped events, a missing or unpaired control leg, zero confirms or reports, updates left out for garbage collection or cut at a trace edge, background load on the phone, and APK or server builds that differ from those recorded. A shorter confirm window is a result of this slice only. SC-017 to SC-021 stay open until their own thresholds pass in their own runs.

##### Device check after T136

Run the Moto G6 harness in [samples/scripts/run-update-matrix.sh](../../samples/scripts/run-update-matrix.sh) after T136 and record the pass lines below.

| Case | Line |
|---|---|
| `rows`, 1 s ticks, still | frames over 16.7 ms no more than the same screen with no ticks, no frame over 33 ms, main thread per update 8 ms median and 16 ms p95 |
| `rows`, 1 s ticks, scrolling | janky frames within 2 points of the case above |
| `rows` and `nodes`, 100 ms ticks, 10 minutes | no crash, at least 3 updates shown per second, at most 1 frame waiting, heap peak within 16 MB of the 1 s case. The window alone gave no crash and 0.33 updates per second on `rows` for 5 minutes (probe A), so the rate waits for slices 4 to 6b |
| `home`, 1 s ticks | change to drawn under 100 ms median, one frame per update |
| Server, 1 session, `rows`, 1 s | CPU per shown update at or under today's 115 to 122 ms, reported |

The lines for slices not yet merged are reported, not gated.

Result after T138 (2026-12-16, Moto G6, Android 9, main df9b212b against the T136 to T138 stack at c4ec2e6a, same harness): no line passes, and the stack is no slower than main. `rows` with 1 s ticks, still: 106 of 182 frames over 16.7 ms (main 134 of 178), worst frame 845 ms (main 878 ms). Scrolling: 69% janky frames (main 80%). 100 ms ticks: 0.37 and 0.15 updates shown per second on `rows` and `nodes` (main 0.36 and 0.16); `nodes` heap peak 45 MB above the 1 s case. `home`: 77 ms change to drawn, 3.93 frames per update. Server CPU 154 ms per shown update (main 156 ms). A trace of one `rows` update frame: 787 ms on the main thread, of which 677 ms is Compose frame callbacks and recomposition and 110 ms drawing, so collecting measurements is not the cost. Garbage collection took about 11 s of each 60 s run on both. A Compose performance audit of recomposition and of the placement code follows (#372).

Device check after T140 (2026-12-16, Moto G6, Android 9, main e55fc7a6 against T140 aefd25a2, rerun on 71342e1d, `samples/scripts/run-update-matrix.sh`, cases `home-1000`, `rows-1000`, `rows-0`, 3 runs): messages received per shown update dropped from 120/61 to 60/60 on `home-1000` and from about 2.6 to 1.0 on `rows-1000`. `home-1000` `changeP50` improved from 80.5 to 66.7 ms. On `rows-1000`, `frameP95` dropped from 755 to 637 ms, `gcMillis` from 11759 to 8656, and `heapPeak` from 62.6 to 52.0 MB, while frames over 16 ms rose from 107 to 166 because 53 updates are drawn instead of 36 while each still takes about 1.5 s (#343, T141). The first run of the T140 build (aefd25a2) lost the sample server with no error in its log, most likely stopped with the QA tool's killed background job; two clean runs (9 of 9 and 6 of 6) passed.

#### Placing only near the viewport (T141, #343)

Recorded on 2026-12-16 by the system-architect for [#381](https://github.com/dev-tonholo/ssr-compose/issues/381). It builds on rule 7 of the 2026-12-09 update pipeline design (round 2: compose everything, place only what is near), which the owner held until the accessibility and scroll checks of that design's section 14, probe 5, pass. It assumes #420 (the `component` lambda in `ShownScreen`) and #421 (`ShownScreen` recomposing twice) are merged; it does not redo them.

##### Why

On the 1,000-row screen each update holds the Moto G6's main thread about 1.5 s. The device audit of 2026-12-16 (`.crew/perf-audit-2026-12-16.md`, hotspot 1) puts about 95% of a captured update frame in `PlacedNodes` and `DrawnNode`, which compose, measure, place and draw all 2,001 children of the root `Scroll` on every update. It also counts 110 ms of drawing per update frame. #420 removes the part where every `component(node)` call runs again. What is left after #420 is the loop over 2,001 children, the measure and place passes over them, and drawing them all.

##### The checks T141 was held for

The checks are steps 0 to 7 of probe 5 in the round 3 design (`.crew/reviews/update-pipeline-pack/DESIGN.md`, section 14). P65 to P67 below ran on 2026-12-16. What each step stands at:

| Step | What it checks | State |
|---|---|---|
| 0 | The same check on main first | Ran for step 2, in P65 (mode "all placed") |
| 1 | TalkBack walk by hand, both ways, and continuous reading to the end | Ran on the Moto G6, GO. Not to the end of 1,000 rows (see "Device checks, before merge") |
| 2 | The nodes an accessibility service gets, and the scroll container's actions | Ran, P65. Passes |
| 3 | Focus and the keyboard in a component four viewports away | Ran on the Pixel Tablet emulator. Far fields are not reached; accepted as a limit (#442) |
| 4 | An open popup in a component four viewports away | Ran on the Pixel Tablet emulator. Same as main |
| 5 | What `onPlaced` and `onGloballyPositioned` receive in a far component | Ran on the Pixel Tablet emulator. They stop while the component is far |
| 6 | Remembered state of a component far away and back | Passed in probe C (2026-12-09); kept as invariant 16 below |
| 7 | The scroll line, with `dumpsys gfxinfo framestats` split into UI and render thread | Ran on the Moto G6 and traced. Accepted at merge, with recomposition left to #444 |

Steps 1, 3, 4, 5 and 7, and a second device if the owner allows one, are merge gates for T141, not design gates. The design below is built so that they can be run on the worker's branch.

##### Probes P65 to P68

Run on 2026-12-16 on the Moto G6 (serial 0048569855, Android 9) as throwaway `androidDeviceTest` classes in `consumer`, debuggable build, `./gradlew :consumer:connectedAndroidDeviceTest` with the class filter. Each probe drew 300 (P65, P67) or 2,001 (P66) `BasicText` rows in one `Layout` inside a `verticalScroll`, in two modes: every child placed (today), and a child placed only when its box meets the viewport grown by one viewport on each side (T141). Every child was composed and measured in both modes. The probe files were deleted after the run.

- P65, what Android accessibility gets. The probe asked the `AndroidComposeView`'s `AccessibilityNodeProvider` for each row's node, as a service does, and performed `ACTION_SCROLL_FORWARD` on the scroll container, as TalkBack does, until row 250 was on screen. In both modes: at the top the provider gave the 10 rows on screen and no other row; the container was scrollable with the actions focus, scroll forward and scroll down; 25 scroll steps reached row 250; at row 250 and at the end it again gave exactly the 10 rows on screen. The two modes gave the same nodes at every position. The reason is in Compose UI 1.13.0's `getAllUncoveredSemanticsNodesToIntObjectMap` (`SemanticsOwner.kt`): a node whose clipped bounds do not meet the visible window is left out, and so is a node that is not placed. Today a row scrolled out of view is already missing for every accessibility service, as in a lazy list. Not placing it changes nothing a service sees. The provider answers with accessibility off, so the probe needed no setting change.
- P66, what an update and a scroll step do (2,001 rows, row 0 changed per update, 30 rounds, medians). A round with no change took 16.7 ms, the harness floor. An update took 150 ms with every row placed and 67 ms placed near; with the children also split into composed groups of 64 it took 50 ms. One row recomposed per update in every mode. A scroll step of 150 px placed 2,001 children today and 71 placed near. Debuggable build: read the ratios, never the 8 ms and 16 ms lines. The update gain comes from drawing: a changed row makes the scroll content record its draw again, and that draw has every placed child in it.
- P67, scroll to a far node by its position. `performScrollTo` on row 250 from the top reached it with every row placed (offset 28,920 px) and did nothing when placed near (offset 0, no error). A node that has never been placed has no position to scroll to. This is the one difference found, and it is not one an accessibility service has, since it never sees far rows (P65).
- P68, a horizontal scroll in right to left. Run on the JVM, not on the device, as a throwaway `jvmTest` in `consumer` with `ImageComposeScene` (Compose Multiplatform 1.13.0), deleted after. A 100 px `horizontalScroll` over a 1,000 px `Layout` whose children were placed with `place` at x 0, 450 and 900, under `LocalLayoutDirection` left to right and right to left. Left to right at offset 0: root x 0, 450 and 900. Right to left at offset 0: root x -900, -450 and 0, so document x 900 to 1,000 shows. Right to left at offset 900: root x 0, 450 and 900. Item 9 uses this.

##### The design

1. Near means within one viewport. A child of a `Scroll` is placed while its own box, in the scroll's own axis, meets the band from one viewport before the visible part to one viewport after it: from `offset - viewport` to `offset + 2 × viewport`, in px, both ends open. `offset` is `ScrollState.value` and `viewport` is `ScrollState.viewportSize`. The margin is the named constant `NEAR_VIEWPORTS = 1`. A horizontal scroll works the same along x, with one change for right to left (item 9). A scroll inside a scroll has its own band over its own children; when the outer one does not place it, none of its children draw. The scroll position comes from the `ScrollState` that `Modifier.scrolling` already remembers in `DrawnNode`; T141 remembers it beside the node and hands the same object to the window. `verticalScroll` writes `viewportSize` in its measure, before it places the content, so the band is right on the first frame (P65 placed rows 0 to 19 first).
2. How the band follows the scroll. `PlacedNodes` reads the offset and the viewport only in its placement block. A scroll then runs that block again and nothing else: no recomposition and no measure (the deferred read of the compose-state-deferred-reads skill). A row that enters the band is placed at its document box in that same pass, so it is drawn in the frame where it first shows.
3. What happens outside the band. Every child is composed and measured, as today. A child outside the band is not placed. Nothing is disposed, so remembered state, running effects and open sessions inside app components are kept (SC-007, and the project rule that developers pick their own state handling). Not composing far children (a lazy layout) stays rejected: it disposes app components.
4. Semantics. Not placing a child takes it out of what Android accessibility services get, and P65 shows those children are already out today, because they are clipped. So T141 needs no semantics of its own: no collection info, no `scrollToIndex`, no fake nodes. Text stays real `BasicText` that TalkBack reads when it is on screen (FR-082). The scroll container keeps the `ScrollBy` action, scroll range and scroll forward and back actions that `verticalScroll` gives it, which is how TalkBack reaches off-screen rows in both modes. Placed children are placed in document order, so their order among each other, which Compose uses for drawing and for the semantics tree (z-index, then placement order), is the producer's order as today. Children that are not placed sort after the placed ones in Compose's own semantics tree (seen in P65's raw dump); that tree is what Compose UI tests read, not what services get.
5. Scroll to a far node. An accessibility service scrolls with the container's actions (P65). `performScrollTo`, which scrolls to a node by its layout position, cannot reach a child that was never placed (P67). Focus moving into a far node does not reach it: step 3 of the device checks found that key navigation does not reach a focusable more than about one viewport away and nothing scrolls to it, while it does once the user scrolls near (see "Device checks, before merge"). `BringIntoViewRequester` works from the same position and was not checked. Tests reach a far row with the container's `ScrollBy` action, by the row's document box, the path TalkBack uses. What this means for an app component's own focus and bring-into-view requests is owner decision 2.
6. Measurement and FR-076. The window decides placing only. Every child is still measured by `measurePlacedNodes`, and a component measures and records its size in its own measure policy (`MeasuredComponent`, `sizes?.componentMeasured`), not when placed. Compose still measures a child that is not placed when its parent measures it in its measure block, so a far component whose own size changes is measured again and reported (invariant 13). Ownership, `drawOrder` and the draw path do not change: a scroll child outside the band is still on the draw path, owned by the shown tree. Rule 3f keeps finding a measurement for every component the document shows.
7. Finding the children in the band. A new `ScrollIndex`, built by the reconciler off the main thread for each `Scroll` node it builds (and held, as the same object, for an unchanged one), holds the start and end of each child's own box along the scroll axis in two `FloatArray`s (dp), and whether both runs never go down (`ordered`). The common list, a column or a row, is ordered. The placement block converts the band to dp, widened by one px on each side for rounding, finds the first child whose end is past the band's start by binary search, and places children from there while their start is before the band's end, in document order. When `ordered` is false it checks every child once, which is correct and O(n). The final test, for each candidate, uses the same `roundToPx` numbers the child is placed with.
8. Shapes. `ScrollWindow.kt` (new, internal, plain class, `internal/document`): the `ScrollState`, the orientation and the `ScrollIndex`, with one function that places the children of the band through a `Placeable.PlacementScope`. `DrawnNode`'s `Scroll` branch calls one small function, `ScrolledNodes`, so the `when` branch holds no `if`. `PlacedNodes` takes `window: ScrollWindow? = null` as a plain parameter; null places every child as today, which keeps `Box`, `Switcher` and slot content as they are. No `Modifier.Node` is needed: the work is in the placement block of the layout that already exists. No `State` is passed to a composable or a modifier, and nothing is remembered through a factory. The indexes reach `ScrolledNodes` through a `ScrollIndexes` holder that `DrawnNode` takes as a plain parameter, see what the build found below.
9. Right to left. The document's `x` is always from the left edge of the scroll's content, in both directions; the producer lays out in the device's direction and reads positions from the left. `horizontalScroll` in a right-to-left layout places its content with `placeRelativeWithLayer`, so the content is mirrored: at offset 0 the right end shows. P68 checked it: a 100 px viewport over 1,000 px of content in right to left, children placed at document x 0, 450 and 900 with `place`, at offset 0 showed document x 900 to 1,000 (the child at 900 was at root x 0, the one at 0 at root x -900); at offset 900 it showed x 0 to 100. Left to right gave the opposite. So for a horizontal scroll in a right-to-left layout the visible part, in document coordinates, starts at `contentWidth - viewport - offset`, and the band runs from one viewport before that start to one viewport after its end. `contentWidth` is the content layout's own width in px, the one the placement block already has. The layout direction is read where the window is placed (`MeasureScope.layoutDirection` in the placement block), so it costs no state read. A vertical scroll does not change.
10. Content drawn outside a child's box. The band is tested against each child's own box only (owner decision 6). The scroll container clips to its bounds, so content a child draws outside its box matters only when a far child draws into the visible part. With a one-viewport margin that needs drawing that reaches more than a full viewport past the child's box. In practice that happens only when a developer lets content escape its box on purpose, by more than one viewport: `Modifier.wrapContentHeight(unbounded = true)` or `wrapContentWidth(unbounded = true)` and their variations, `requiredHeight`, `requiredWidth` or `requiredSize` larger than the parent allows, or an `offset` or `graphicsLayer` move. Shadows and glyphs that stick out a few pixels are always inside the band. Such content is not shown while its child is outside the band. That is a documented limit, which T141's pull request writes into [docs/limitations.md](../../docs/limitations.md), next to "Scroll containers and lazy lists" and the far-child limits of decision 2, and into [contracts/consumer-api.md](contracts/consumer-api.md).

##### Invariants

Numbers continue the list of "Reconciling and working by change (#343)".

16. No component is disposed by scrolling. Test: a fake binding's remembered counter and its composition count after scrolling ten viewports away and back.
17. A scroll child is placed exactly when its own box meets the band, and then at its document box. Test: 1,000 rows at the top, in the middle and at the end, `isPlaced` and unclipped bounds per row; a row whose box ends exactly at the band's start, and one that starts exactly at its end, are not placed.
18. A scroll changes placement only: a scroll step recomposes nothing and measures nothing. Test: counted with the fakes the composables already call (fonts for text, the binding for components).
19. What an accessibility service gets does not change. Test: the P65 walk as a kept device test, against the document's own rows: the provider gives exactly the rows on screen at the top, the middle and the end, and repeated scroll forward actions reach the last row.
20. Every component the document shows is measured and reported, placed or not. Test: FR-076 with a component outside the band (below).
21. Placed children keep the producer's order. Test: after scrolling down and back, the placed rows appear in Compose's semantics tree in document order.

Invariant 1 changes its wording (ADR 0041, accepted on 2026-12-16): "every node is placed by the one internal positioned layout at its `x` and `y`, except a child of a scroll whose own box is more than one viewport from what is visible, which is not placed, and a scroll inside the slot of an app component places every child". The consumer still chooses no position, size or order. Invariant 7 does not change. Invariant 8 and rules 3b, 3f and 13 do not change: the window does not change what is measured, reported, confirmed or acknowledged, and the first draw of a revision, which `HandledEffect` waits for, still happens.

##### Tests first, for the worker

Behaviour tests in `consumer/src/androidDeviceTest`, given, when, then, with the existing `DrawnTestDocument` and `ScreenRobot` helpers. Pure Kotlin tests for `ScrollIndex` in `consumer/src/commonTest`.

- Given a 1,000-row scroll document with ten rows per viewport, when it is shown, then every row is in Compose's semantics tree and only rows 0 to 19 are placed.
- Given the same, when the container's `ScrollBy` action moves it 500 rows, then rows 490 to 519 are placed at their document boxes and rows 0 to 19 are not.
- Given a horizontal scroll, the same two along x.
- Given a horizontal scroll of 1,000 px content in a 100 px viewport in a right-to-left layout, when it is shown at offset 0, then the children at document x 900 to 1,000 are placed and drawn on screen, and the child at x 0 is not placed. When it is scrolled to the far end, then the child at x 0 is placed and on screen, and the one at x 900 is not.
- Given scroll content that fits its viewport, then every child is placed.
- Given children out of order (a later child above an earlier one), then each is placed exactly when its box meets the band.
- Given the 1,000 rows, when a scroll step is taken, then no text and no binding recomposes (invariant 18).
- Accessibility (invariant 19): through the view's `AccessibilityNodeProvider`, at the top, at row 500 and at the end, the nodes with text are exactly the rows on screen and each is visible to the user; the container has scroll forward; scroll forward repeated reaches row 999 and reads its text.
- Scroll to an off-window row: from the top, the container's `ScrollBy` by row 900's document y; then row 900 is displayed and its text is read. Not `performScrollTo` (P67).
- FR-076 off the band: a fake binding at row 900 whose remembered state changes its size sends `ComponentMeasured` with the new size for the shown revision; a pending document that asks for a component at row 900 is confirmed and shown with no scroll (rules 3b and 3f).
- State (invariant 16): a binding at row 90 with a remembered counter keeps it after ten viewports away and back, and is composed once.
- Order (invariant 21).
- `ScrollIndex`: built for new and changed scrolls, the held object for an unchanged one; `ordered` for a column, not for a shuffled list; the band bounds at both edges.

Break each: place by index instead of by box and the out-of-order test fails; take the band from the offset as it is in right to left and the right-to-left test fails; read the offset in composition and invariant 18's count fails; dispose far children and invariant 16 fails; skip measuring far children and the FR-076 test fails; place candidates in band order instead of document order and invariant 21 fails.

Existing tests: `DocumentScrollTest` (its far text is inside the band after the scroll), `SsrScreenSizeTest` (scrolls to the end first) and `DrawnDocumentPlacementTest` (a `Box`, no window) keep passing unchanged. A test that reads the bounds of a scroll child more than one viewport from what is visible, without scrolling first, would change; none exists today.

##### Device checks, before merge

On the Moto G6 with the release-like build of `samples/scripts/run-update-matrix.sh`. The "before" is main with #420 and #421 merged, on the same day, not the audit's numbers.

- `rows-1000`, 1 s ticks, still: main thread per update (median and p95), frames over 16.7 ms and over 33 ms, garbage collections. Reported against the line of 8 ms median and 16 ms p95.
- `rows-0`, scripted scroll: janky percent and p95, with `dumpsys gfxinfo framestats` split into UI and render thread (step 7). Line: janky under 10%, p95 under 16.7 ms.
- `rows-1000`, 1 s ticks, scrolling: janky within 2 points of the case above.
- TalkBack by hand (step 1) on 150 and 1,000 rows, against main row for row. The owner turns TalkBack on, or allows it, and it is put back after.
- Steps 3, 4 and 5 with the `rows-panel` fixture (text field, popup, placement log at row 90), plus the Tab key from the last focusable on screen to one three viewports down, against main.
- The same once on a current Android (the SM-P615, if the owner allows it).

Results of steps 3, 4 and 5, 2026-12-16. They ran on the Pixel Tablet emulator (Android 15, 2560 by 1600, hardware keyboard), not on a phone, with the `rows-panel-0` fixture, on `main` (64bda48f) and on this branch (56521c87, before the stack was split, with the same code). The touch and soft keyboard behaviour of a phone was not covered. A touch swipe closes the popup on both builds as a tap outside it, so the mouse wheel was used to scroll in the popup check.

- Step 3, keyboard focus. The fields are multi-line, so Tab inside a field types a tab on both builds, and focus was moved from the popup button. On `main`, DPAD_DOWN and Tab from the top reach the field at row 60 and the list scrolls to it. On this branch focus stays on the popup button or goes back to the top, the field at row 60 is never reached and nothing scrolls. After the user scrolls row 60 near (three wheel steps), Tab reaches it where it is on the screen. The path is then different from `main`: there Tab goes to the field at row 3 and the list jumps back to the top, and here that field is far, so Tab goes to the field at row 60.
- Step 4, popup. The popup at row 8 was opened, the screen was scrolled down past one viewport and further, and then back. It is the same on both builds. The popup stays open, moves with its button, is off the screen while the button is far, and is back under row 8 when the screen is scrolled back.
- Step 5, placement callbacks of row 90 (log tag `RowsPanelPlacement`). On `main` they run from the start and never stop, down to 3,000 px above the screen. On this branch there are none at the start. They start when row 90 comes within one viewport below the screen, stop at about one viewport above the screen, and start again on the way back at about the same place.
- No crash or ANR on either build.
- `BringIntoViewRequester` and scroll by position were not checked.
- Step 1, TalkBack walk, on the Moto G6 (Android 9), the stack's code at 6aeab2e6 against `main` 63fbd2f9, on the static 1,000-row screen `rows-0`, GO ([#436 comment](https://github.com/dev-tonholo/ssr-compose/pull/436#issuecomment-7789503940)). On this branch focus went through the rows in order up to row 85 (154 steps), each row as two stops, with no row repeated or out of order, and TalkBack scrolled on its own past the last visible row. `main` did the same up to row 113 (160 steps). Both builds skip the same four rows after each page scroll (rows 26 to 29 and 57 to 60), so this branch does not cause it (#440). Not covered: the walk to the end of 1,000 rows and the spoken words (the phone was muted; focus was read from screenshots).
- Step 7, update time, on the Moto G6 with the same release-like build, against `main`. The first run showed scroll frames over 16 ms up 40% and some updates not shown while scrolling, so it was traced. The trace showed that this branch saves about 75 ms of layout and draw per update and that the frames are faster. More frames fit in the same scroll, so the count over 16 ms went up while their share stayed the same or got better. The median change time was 8% lower, within noise. The missing updates did not happen again. On both builds the main cost is recomposition, about 450 to 510 ms per update, which this branch does not change. The owner accepted the result and merged the stack (#435 to #438); the recomposition cost is tracked in #444.

T145's acceptance runs follow these.

##### Release checkpoints, SC-017 and SC-019

The release checkpoints ran on the Moto G6 on 2026-12-20 UTC, from
`683103dd`, at one change per second. On the 1,000-row screen the changing
value is the top ticker above 1,000 rows that do not change. That `rows-1000`
ticker case is a diagnostic: its recorded frames go past the 33 ms limit for
that workload. The one-row mutation SC-017 asks for was not measured in these
runs, so SC-017 has no result from them, and #343 stays open. SC-019 showed unchanged-size ticks from one
document over real Wi-Fi, and missed its draw latency limit, so #346 stays
open. No tick that changed a size was scored. The figures and limits are in
[the SC-017 and SC-019 measurements](measurements.md#sc-017-and-sc-019-release-checkpoints-moto-g6).
T145 stays open. SC-018, SC-021 and the 16 ms rate are not covered.

The one-row mutation was measured later on 2026-12-20 on the same device, with
`single-row-1000` from `0e0c60cc` (library code then equal to main `af0dccb4`),
at one change per second. The consumer change of #453 came after that build and
was not measured. SC-017 median and 95th percentile of main thread time and
the frame limit are NO-GO, and growth with screen size is INCOMPLETE.
`single-row-100` is unmeasured. The figures, counts, limits and caveats are in
[the single-row result](measurements.md#sc-017-single-row-result-moto-g6).

##### Slices

One slice, about 450 lines with tests, consumer only, no wire and no public API: `ScrollIndex` in the reconciler (`DocumentReconciler.kt`, `ReconcileResultAssembly.kt`, `AppliedDocument.kt`), `ScrollWindow.kt`, `DrawnDocument.kt` and `PlacedNodes.kt`, plus the kept accessibility device test. The ADR draft and the rule wording land with it. No split is needed. If the device run after it still misses the update line, the next step is a trace of what is left, not a second slice designed here (owner decision 4).

##### What the build found (T141)

- The behaviour tests run on the desktop scene in `consumer/src/jvmTest` (`ScrollWindowTest`, `FarComponentMeasuredTest`), because they must be watched failing and the build machine has no device. The P65 walk is kept as `ScrollAccessibilityTest` in `androidDeviceTest`; it compiles and has not been run on a device.
- The container's `ScrollBy` action animates, so a test that calls it must draw frames whose time moves forward before it reads the placed rows.
- A scroll inside the slot of an app component has no `ScrollIndex` and places every child, as before. `MeasuredTree` draws slot nodes with no view of the shown document, and handing it the indexes would make a new tree for every document. It costs speed only, nothing a user sees.
- The indexes do not reach `DrawnNode` as a map. The reconciler builds a new map of indexes for every document, and a map that is new each time makes every `DrawnNode` run again, rows that did not change included, because each parameter is compared by identity when it is not stable. A 1,000 row screen ran all its row nodes for a one text change. `ShownScreen` remembers one `ScrollIndexes` holder for the life of the screen and passes that same instance down `DrawnNode`, so it never makes a row run. The holder keeps one snapshot state for each scroll, `ShownScreen` writes the new revision's indexes to it before the document is drawn, and only `ScrolledNodes` reads the index of its own scroll in composition, so a changed index runs that scroll's `ScrolledNodes` and no other node. A `CompositionLocal` was tried first and rejected: it is a hidden parameter, a parameter works here, and every scroll that read it ran again when one index changed. `ScrollUpdateRecompositionTest` counts that the work of a one row update does not grow with the number of rows, and that a change to one of two scrolls leaves the other alone.
- A stateful `Modifier.Node` for the window was weighed against the holder and not built. The node would still need the holder for the lookup, because the scroll's own index must reach it without a map parameter, and a layout modifier node cannot place the children of the layout inside it, so the `PlacedNodes` layout would still take the window. An index changes only when its scroll node does, and then `ScrolledNodes` runs again because its `node` parameter changed, so the node would save no recomposition and no measure; it would add an element, a node and their equality. The holder's write stays in composition on purpose: a snapshot write in composition is applied with that composition, and it comes before every read of it. A `SideEffect` write ran `ScrolledNodes` again for each changed scroll (10 named composables per update instead of 8 in `ScrollUpdateRecompositionTest`) and drew one pass with the old index.
- Counting recompositions with the fakes cannot see an offset read in composition, because `DrawnNode` skips each child whatever its parent does, as long as nothing it is given changes, and the holder it is given is the same instance every revision. The invariant 18 test also counts the recomposer's changes during a scroll step.
- The reconciler holds the same `ScrollIndex` for a scroll node that is the same object as the held one. A scroll that changed in any way gets a new index.

##### Cost

- Per scroll step: the placement block of the scroll's content only. A binary search and a loop over the children in the band (about 3 viewports, near 100 rows on the Moto G6), no allocation: the band is two numbers, the index is two primitive arrays read by position, and the loop is by index. A row entering the band records its own draw once.
- Per update that changes the scroll's child list: the composition loop over every child stays (each child skips by instance). P66 put it at about a third of what is left after placing near, in a debuggable build. Every child is measured again from its cache, which is one call each. Placing and drawing touch the band only.
- Off the main thread, per changed scroll: two `FloatArray`s of the child count (16 KB for 2,001 children) and one pass to fill them.
- Nothing per frame when nothing scrolls.

##### Rejected alternatives

- A lazy layout. It bounds composition too, but disposes app components far from the viewport. Rejected in round 2 for that reason; unchanged.
- Composing the children in fixed groups (P66's "chunked"). It cut a further quarter of the update time in P66, but `key` only moves a group inside one parent group, so a child inserted near the top shifts every later child into another group and disposes every component below it. It would need groups anchored on node ids, which is research, not this slice.
- Placing far children with their own layer to make a redraw cheap. Still one draw call per child per redraw, and 2,001 render nodes.
- Collection info and `scrollToIndex` on the scroll. Services do not need them (P65), and they would make TalkBack announce a list structure the producer never declared, against "node order is the producer's semantics order".
- Placing every child but drawing only near ones. A child cannot skip its own draw without reading the scroll offset in every child, which turns one read into thousands.

##### Owner decisions

Decisions 1, 2, 3, 5 and 6 were decided by the owner on 2026-12-16. Decision 4 was decided on 2026-12-19 as option (d), see the drawing interface section below.

1. Build T141 now. P65 shows that services get the same nodes and the same scroll actions as main, so the semantics risk that held it is gone. Options: (a) build it now, tests first, and gate the merge on steps 1, 3, 4, 5 and 7; (b) keep it held until those steps pass on a throwaway. Recommended: (a). Owner, 2026-12-16: (a), build it test first, with the merge gated on hand checks 1, 3, 4, 5 and 7.
2. The limits of a far child that has never been placed: code that scrolls to it by position does nothing (P67), keyboard focus search does not reach it more than about one viewport away (step 3), and bring-into-view requests were not checked, and its placement callbacks stop while it is far. Options: (a) accept them as documented limits; (b) a wider band, which moves the limit and costs drawing; (c) do not build T141. Recommended: (a). Owner, 2026-12-16: (a). T141's pull request writes them into [docs/limitations.md](../../docs/limitations.md), next to "Scroll containers and lazy lists", and into [contracts/consumer-api.md](contracts/consumer-api.md), with what steps 3 to 5 find.
3. Band size. Options: one viewport each side (recommended, the round 2 direction and what P65 to P67 ran); half a viewport (less drawing, rows placed later); two viewports. Owner, 2026-12-16: one viewport each side.
4. If the `rows` update line is still missed after T141, #420 and #421: (a) accept and record what is left; (b) research groups anchored on node ids, which keep components across moves; (c) stop composing far children that hold no app component, which reopens the disposal question for nested scroll state; (d) remove the tracked child lambda from document and slot rendering, with an internal drawing interface (#444). Recommended at the time: decide from the trace of the device run, (a) or (b). Owner, 2026-12-19: (d). The owner approved it on #444, with the Moto G6 as the performance gate.
5. ADR 0041 (draft, proposed): it changes the wording of architecture rule 14 and invariant 1 so that "placed where the producer put it" also says "only while near". Owner, 2026-12-16: review ADR 0041 and this section before any code (pull request #430).
6. Content drawn outside a scroll child's box (item 10). Options: (a) test the band against the child's box joined with its descendants' boxes; (b) test the child's own box only; (c) keep a child placed while any drawn pixel meets the band, which needs draw bounds the consumer can only get by drawing. Owner, 2026-12-16: (b), own box only. The scroll container clips to its bounds, so overflow matters only when a far child draws into the visible part, and with a one-viewport margin that needs drawing that reaches more than a full viewport past the child's box. That happens only when a developer lets content escape its box on purpose (unbounded `wrapContentHeight` or `wrapContentWidth`, a `required` size larger than the parent allows, an `offset` or `graphicsLayer` move) by more than one viewport. Shadows and glyphs that stick out a few pixels are always inside the band. The limit goes into docs/limitations.md and contracts/consumer-api.md in T141's pull request, with those of decision 2.

#### Stable layout when nothing moves (T150, #343)

Recorded on 2026-12-20 by the system-architect against main at `3c9e1204`, for SC-017 under [#343](https://github.com/dev-tonholo/ssr-compose/issues/343). This is a design for the owner to approve before a worker starts. It changes no wire format, public API, threshold or product behaviour, and needs no ADR. It covers the measure policy of `PlacedNodes` and the layout modifier at the screen root only. The per-row layers, the child loop and the session work are out of it; what it leaves open for them is listed at the end.

Skills used: `system-architecture`, `recomposition-and-invalidation`, `composition-phases-and-remember`, `deferring-state-reads` (installed in place of `compose-state-deferred-reads`) and `migrating-to-modifier-node`.

##### Why

The #372 diagnosis (causes A and B, experiments E1 to E3, kept outside the repo) found that one text change on `single-row-1000` measures the root, its box and the scroll again: 2,000 child `measure()` calls and 122 `place()` calls to move nothing. Two things ask for it, both known from the code and from the experiments:

- Cause A. `PlacedNodes` passes `Layout` a new measure lambda on each recomposition, because it captures `nodes`, `width`, `height` and `window`. A new policy instance makes Compose measure the node again. Every ancestor of a changed node recomposes with a new child list, so every ancestor measures again. This breaks rule 2 of [Reconciling and working by change](#reconciling-and-working-by-change-343): "A measure policy is remembered on the node it reads."
- Cause B. `placedOnlyWithoutProblems(problems, applied)` is a new `Modifier.layout` lambda for each revision, because `applied` changes. A changed layout modifier makes Compose measure the root again.

A throwaway that fixed both took the Moto G6 median from 46.2 to 26.8 ms and the measure and layout slice from 20.1 to 0.2 ms. It is not a design: it never measures again when geometry changes, and its first root modifier completed a first-draw signal that nothing waited for, which would stall acknowledgements.

##### Options

1. Two geometry states read in their own phase (recommended). `PlacedNodes` keeps one remembered policy object. In composition it compares the new children with the geometry it holds, and writes a snapshot state only when geometry changed: the sizes state, and the places state with it, when a size or the count changed, and the places state alone when only a position or the window changed. The policy reads the sizes state while it measures and the places state while it places. Compose then measures again only after a size change, places again only after a move, and does neither when nothing moved.
2. A policy remembered under a geometry key. `remember(key) { MeasurePolicy { ... } }`, where the key's `equals` compares the same geometry. It is shorter and holds no state, but any change of the key gives a new policy, so a move measures all children again as a resize does. It loses on moves, for example a producer animating an offset, which would cost the full 2,000 calls per frame.
3. Each child carries its own box as parent data. A `ParentDataModifierNode` on every drawn child holds its x, y, width and height, and one shared policy reads `measurable.parentData`. It is the Compose idiom for `Box` alignment, but a parent data change makes Compose measure the parent again, so a move measures every child as option 2 does. It also adds one modifier node per child (2,001 on `single-row-1000`) and has to pass a modifier through `NodeDrawing` and `DrawnNode`. It loses on cost, size and on moves.

Option 1 is recommended. It is the only one where a move places and measures nothing else, and it touches one function.

##### The design: `PlacedNodes`

`PlacedNodes` remembers one `PlacedLayout`, an internal class in `PlacedNodes.kt` that implements `MeasurePolicy`. It holds two snapshot states of geometry, `measured` and `placed`, each an immutable value of the boxes of the children (their x, y, width and height as plain numbers, not the nodes), `width`, `height` and `window` of the last write, and since [T152](#a-short-child-loop-t152-343) a third one with the child slots. Each recomposition calls `update(nodes, width, height, window)` before `Layout`, the way `rememberUpdatedState` writes in composition. Neither geometry state is read in composition, so writing them cannot recompose anything.

`update` writes:

- both states when the held value is absent, or when `width`, `height`, the number of children, or any child's `width` or `height` differ;
- only `placed` when those are the same but any child's `x` or `y` differs, or the window changed: it appeared, went away, or has a different `ScrollState` or orientation;
- nothing otherwise. When the root size and child count match, `update` first compares each child's `width` and `height` against the held boxes. If every size matches, it compares each child's `x` and `y`. Each comparison stops at its first mismatch. With unchanged geometry, both passes visit every child and read numeric fields, including for reused children.

The window's `ScrollIndex` is not compared: it is built from the children's boxes in the scroll's orientation, so it differs only when a box does, and then the new one is written with them. A new `ScrollWindow` object per recomposition, as `ScrolledNodes` builds today, therefore costs nothing, and `DrawnDocument.kt` does not change.

`measure` reads `measured` for the child constraints and the layout size. The placement block reads `placed` for each child's position and the window, and `placeNear` keeps reading the scroll offset and viewport there (ADR 0041, invariant 18). A read in the measure part makes a write measure again; a read in the placement block makes a write place again only. This is how Compose observes reads in layout, known from the code: the scroll offset already relies on it. The states use `neverEqualPolicy`, since `update` decides what changed. The states hold no node, so the content and subtrees of an earlier document are not kept alive by a same-size update.

Children that are reordered at the same geometry write nothing: the node is measured again because Compose does it itself, `LayoutNode.move` calls `invalidateMeasurements` (Compose UI 1.13.0). The policy relies on that and does not compare ids.

Writing the states in composition, and not in a plain field as the throwaway did, keeps a discarded composition from leaving its values behind: the write belongs to the composition's snapshot and is applied with it.

`measurePlacedNodes` keeps its signature for its existing tests. The child loop and `NodeBox` do not change.

##### What measures and what only places

| Change | `PlacedNodes` that holds it | Its ancestors |
|---|---|---|
| Text changes, same size | nothing (the text measures itself, at fixed constraints) | nothing |
| A node moves | places again, measures nothing | nothing |
| A node changes size | measures and places again | nothing, unless the producer also changed their boxes |
| A child is added, removed or reordered | measures and places again (the count differs, or Compose measures a node whose children are added, removed or moved) | nothing, unless their boxes changed |
| Scroll position changes | places again only, as today (ADR 0041) | nothing |
| Near-viewport window changes with a new document | places again when a child moved, measures again when a child changed size; a new `ScrollIndex` with the same boxes does nothing | nothing |
| An app component reports a new size | nothing: the report goes to the producer (rule 14, ADR 0031), and the new box arrives in a later document as a size change | nothing |
| Pending off-screen tree | the same rules for the `PlacedNodes` inside slots it draws; `offScreenMeasuringPolicy` is already one constant; a new pending tree measures on its first composition as every new node does | nothing |
| A slot's content changes | the `PlacedNodes` inside `SlotContentBox` follows the rules above; `SlotContentBox` keeps its own policy, which measures its one child again and reports constraints when its content object changes, as today | nothing |
| A screen replaced in the same place | a root of another kind is a new group and a new `PlacedLayout`; the same kind with other sizes measures again; the same boxes measure nothing, which is right because nothing moved | nothing |

Constraint, density and layout direction changes make Compose measure again on its own, whatever the policy.

##### The design: the screen root

`placedOnlyWithoutProblems` becomes a `Modifier.Node`: a `data class` element supplies `problems` and `applied` to the node, and the node implements `LayoutModifierNode` with `shouldAutoInvalidate = false`. The element's `update` method stores the new values in a snapshot-backed gate. The node measures its child with the incoming constraints, as today, and reads that gate in its placement block to place only when `problems.firstComponent(applied)` is null. Both the lookahead and normal placement passes read the gate, so a new revision places the root again in each pass and measures nothing. A problem reported later in the same revision still hides the document: `PlacedProblems` writes a snapshot map that the placement block reads, as today. The call in `ShownScreen` does not change, and `rememberPlacedProblems` already returns one object for the life of the screen.

The T150 release checkpoint measured revision 3a21616d on the Moto G6, where the update method called `invalidatePlacement()` explicitly. That checkpoint did not measure the snapshot-backed gate mechanism. See [T150 release checkpoint](measurements.md#t150-release-checkpoint-moto-g6).

`completingOnDraw(firstDraw)` stays as it is, new for each revision, on purpose. Its element changes once per revision, which makes Compose draw the root once more and nothing else, and that draw completes the revision's `CompletableDeferred`. This is what makes every revision draw: a revision that changes only a text inside the scroll's own layer, or only a node outside the near window, would otherwise draw nothing at the root, its `HandledEffect` would wait for ever, and the producer would stop sending (ADR 0039, rule 13). Known from the code: `drawWithContent` is a draw-only node, so its update asks for a draw, not a measure. Proven on JVM by probe E12 below. `complete` runs once per deferred, and the deferred is keyed on the revision, so a draw completes no later revision early and no revision twice. A revision whose document is hidden by a problem is not placed and so not drawn, as today; its mismatch report answers it.

`HandledEffect.kt` and `SsrScreen.kt` do not change.

##### Probe E12

On 2026-12-20, on the diagnosis base `af0dccb4` with the #372 throwaway patch: E1's stable policy, a root layout modifier remembered once that reads `applied` from a holder, and `completingOnDraw(firstDraw)` left per revision. The real `SsrScreen` on Compose desktop, row 1's text changed at the same size, first frame of the update:

| Counter | 10 rows | 100 rows | 1,000 rows | 4,000 rows |
|---|---|---|---|---|
| root, box and scroll measure | 0 | 0 | 0 | 0 |
| child `measure()` and `place()` calls | 0 | 0 | 0 | 0 |
| text measure | 1 | 1 | 1 | 1 |
| root first-draw record | 1 | 1 | 1 | 1 |

The second frame shows 0 for all of them. So a draw-only modifier changed per revision draws the root once and measures nothing. The probe's holder was a plain field, so the root also placed 0 times; the design places it once per revision, one `place()` call, not measured. The probe did not change geometry; the tests below prove that part. Not committed.

##### Invariants

Numbers continue those of T149 (#459, invariants 22 to 27); if T149 is not merged first, they still follow T141's 21 with a gap.

28. A revision that moves and resizes nothing measures and places no `PlacedNodes` and does not measure the root. Test: tests 1 and 9.
29. Every geometry change reaches the screen in the frame that composes it: a moved node is at its new position, a resized node has its new size, an added, removed or reordered child is where the document puts it. Test: tests 2 to 5.
30. A move only places: the `PlacedNodes` that holds it is not measured again. Test: test 2.
31. Every shown revision completes its first draw exactly once and is reported handled exactly once, also when the change is inside a scroll or outside the near window. Test: tests 7 and 8.
32. A component with a problem keeps the document off the screen in the frame that composed it, and the next revision without a problem is placed again. Test: test 6.

Invariants 1, 10, 16 to 21 and rules 3b, 3f and 13 do not change. Rule 14 holds: the policy places only what the document says.

##### Tests first, for the worker

JVM behaviour tests in `consumer/src/jvmTest`, given, when, then, with the existing harnesses (`DrawnDocumentPlacementTest`, `ScrollUpdateRecompositionTest`, `PlacedOnlyWithoutProblemsTest`, `HandledEffectTest`, `acceptedHarness` and `deliverScreen`). Positions and sizes are read from Compose's semantics or layout coordinates, never from `PlacedLayout`'s fields.

"Measured again" is observed from outside, with a counting `Modifier.layout` that the test puts on the modifier of the `PlacedNodes`, `DrawnDocument` or `SsrScreen` it checks. A layout modifier runs whenever its node is measured or placed, whatever the reason, which is how the diagnosis counted the root (E0, E2). That counts what Compose does to the node, not how the code is written: a change that keeps the behaviour keeps the counts.

1. Given 1,000 rows in a scroll that sits in a box, when one visible row's text changes at the same size, then the box and the scroll are each measured 0 times and placed 0 times in that frame, and the changed row draws the new text while the next row's pixels stay. Break: build the policy per recomposition again (cause A), for the scroll or for the box alone.
2. Given a box of three children, when the middle one moves by 10 dp, then it is at its new position, and the box is placed once and measured 0 times. Break: drop the `placed` write (the throwaway's bug, the child stays put), or read positions in the measure part (measured once).
3. Given the same, when the middle one grows by 10 dp, then it has its new size and position. Break: compare positions only, or drop the `measured` write.
4. Given the same, when a child is added in the middle, one is removed, and two of the same size swap places and ids, then each is at its document box. No break a test can catch: a swap keeps every slot's geometry, and Compose measures a node whose children are added, removed or moved on its own.
5. Given a 1,000-row scroll, when a new document moves rows, with the content size changed (rows shifted down and back up) and with it fixed (rows rotated across the near band), then the rows near the viewport are placed at their new boxes, and the band follows the new `ScrollIndex`. When it then scrolls, the band still follows (invariants 17 and 18 hold). Break: keep the old window after a geometry change, or in the placement-only branch.
6. Given a shown document with a component whose binding reports a problem, then the document is not placed in that frame; when the next revision drops that component, then the document is placed again in the frame that composes it, and the root was measured 0 times for it. Break: an element that does not place again when `applied` changes (stays hidden), or one that keeps the layout lambda per revision (measured once).
7. Given a shown screen, when three revisions arrive one at a time, each changing only one text inside the scroll, then `onHandled` is called once per revision with `shown = true` and never twice. The order after the first draw is `HandledEffectTest`'s. Break: make `completingOnDraw` stable, as the throwaway's first version did (the second revision never reports).
8. Given a shown 1,000-row scroll at the top, when a revision changes only row 900's text, outside the near window, then it is reported handled once. Break: the same as test 7; this one fails even when the text's own draw would complete a signal.
9. Given the 1,000 rows, when a revision changes only the `measured` flag of a component (a confirmed show), then the root is measured 0 times (one test on `DrawnDocument`) and the revision is reported handled once (one test on `ScreenContent`). Break: compare whole nodes instead of geometry.

Existing tests keep passing unchanged: `DrawnDocumentPlacementTest`, `DocumentScrollTest`, `ScrollUpdateRecompositionTest`, `PlacedOnlyWithoutProblemsTest`, `PlacedReadProblemsTest`, `HandledEffectTest`, `SsrScreenSizeTest`, the slot and pending tests, and the device tests of T141. Run `./gradlew --no-daemon :consumer:jvmTest` while building, and `./gradlew build` and `./gradlew check --configuration-cache` before the pull request.

##### Files to change

- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/PlacedNodes.kt`: `PlacedLayout` and its use in `PlacedNodes`.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PlacedOnlyWithoutProblems.kt`: the element and the node, same function signature.
- New tests next to the existing ones above.

All internal. No change to `DrawnDocument.kt`, `ScrollWindow.kt`, `SsrScreen.kt`, `HandledEffect.kt`, `core`, the producer or the wire.

##### Phone check that accepts it

On the Moto G6 with the build and procedure of the #372 checkpoint: signed `currentRelease`, speed-compiled, head and its base on main built the same day with the same server build, run in ABBA order, every APK SHA-256 and the server revision recorded. Workloads: `single-row-1000` from `test/372/single-row-workload` (the server screen and script are on that branch, not on main), and `rows-1000` and `home-100` from `samples/scripts/run-update-matrix.sh`.

Accept when, on `single-row-1000`, the main-thread `AndroidOwner:measureAndLayout` time per update drops from about 20 ms to under 2 ms, the median per update drops by at least 15 ms against the paired base, and on every workload each revision is reported handled once (`ScreenApplied(shown = true)` count equals the shown revisions), at most one frame waits, and the screens look the same. `rows-1000` and `home-100` must not get worse beyond the run's own spread between the two A legs.

Reject on: any revision without its `shown = true` acknowledgement or a stall in shown updates per second; `measureAndLayout` on `single-row-1000` still above 5 ms per update; a visual difference, such as a row left at its old place; a crash or ANR. This check says nothing about whether SC-017 passes; that stays with T145, with the row layers and the child loop still to come.

Result: GO on 2026-12-20, recorded in [measurements.md](measurements.md#t150-release-checkpoint-moto-g6).

##### What T149 and this design touch in common

No source file: T149 changes the reconciler, `ConsumerSession`, `PendingDocument` and `SessionDocuments`, and this design changes `PlacedNodes.kt` and `PlacedOnlyWithoutProblems.kt`. They meet at three points:

- T149's confirmed show publishes the pending revision's prepared `applied`, whose geometry equals what the pending document said. It is that revision's first show, so `completingOnDraw` is renewed and its first draw completes it, as today. With this design the show measures nothing that did not change size (test 9), and the acknowledgement path T149 checked does not change.
- Both rely on invariant 10 and on T149's invariant 27: unchanged subtrees and unchanged scrolls' `ScrollIndex` stay the held objects.
- The docs: both add a line after T145 in `tasks.md` and continue the invariant numbers, so whichever merges second resolves one line. T149's device runs measured `rows-1000` before this design; the paired run here must pair against the main that holds T149, if it is merged by then.

##### Left open for the next designs

- Per-row layers (cause D) and the child loop (cause E) are not touched. A row layer would change what the root's per-revision draw re-records; today it re-records only the root's direct children that have no layer of their own.
- When `update` runs on unchanged geometry, the size and position checks above each read the full child list. A chunked child loop could hold geometry per chunk. This design leaves that decision open.
- A real size change still measures every child of that `PlacedNodes` (2,000 calls on `single-row-1000`), as today.
- The session's main-thread time outside any slice is not touched.

##### Owner decisions

1. Option 1, two geometry states, over option 2's single keyed policy. Recommended: option 1, because a move then costs one placement instead of a full measure.
2. Keep `completingOnDraw` new per revision as the way every revision draws, instead of a forced draw invalidation from a node. Recommended: keep it; it is one draw of the root per revision and is already how the code works.
3. No ADR. Recommended: none, since this is no library or architecture choice and rule 2 already asks for a remembered policy.

##### Assumed, not proven

- That Compose measures a node again when its children are moved by `key`. The policy relies on it and compares no ids: `LayoutNode.move` calls `invalidateMeasurements` in Compose UI 1.13.0, read from its source, not proven by a test.
- That the root's one placement per revision costs nothing measurable.
- That the phone result of option 1 matches the throwaway's, since both stop the same measure work. Only the phone check proves it.

#### A layer per scroll row (T151, #343)

Recorded on 2026-12-20 by the system-architect on `perf/343/row-layers-and-loop`, from T150's design commit `9325deb4`, for SC-017 under [#343](https://github.com/dev-tonholo/ssr-compose/issues/343). This is a design for the owner to approve before a worker starts. It changes no wire format, public API, threshold or product behaviour, and needs no ADR. It builds on [T150](#stable-layout-when-nothing-moves-t150-343) and does not depend on [T152](#a-short-child-loop-t152-343).

Skills used: `system-architecture`, `compose-recomposition-performance` (not installed; `recomposition-and-invalidation` and `deferring-state-reads` used in its place), `optimizing-lazy-layouts`, `slot-table-and-groups` and `rafaeltonholo-skills:design-behavior-tests`.

##### Why

Cause D of the #372 diagnosis (`.crew/372-single-row-diagnosis/REPORT.md`, outside the repo). A scroll draws into its own graphics layer, because `verticalScroll` and `horizontalScroll` clip. No child of the scroll has a layer of its own. So when one text inside the scroll asks to be drawn again, the scroll's layer records all its placed children again: 122 node boxes on `single-row-1000` (61 texts and 61 ticker components), with T141 capping it at the band. Experiment E4 put `graphicsLayer {}` on every `NodeBox` and took that to 1 node box and 1 text; putting it back restored 122.

The Moto G6 arm of the same change, on top of the layout throwaway, took the median main-thread time per update from 26.8 to 21.4 ms (5.6 ms, larger than the spread between runs), with 0 of 236 frames over 33 ms. One unscored scroll run per build showed no harm: frames over 33 ms went from 62% to 47%. Memory for the layers was not measured. The arm was a throwaway, not a design.

##### Options

1. A layer on each child of a scroll (recommended). `ScrolledNodes` gives each child it places one shared, parameterless `Modifier.graphicsLayer()`. A change inside a row then records that row only; the scroll's layer keeps its list of child layers and records nothing. Rows of a box that is not a scroll get no layer.
2. A layer on every `NodeBox`, that is every text and app component, as E4 did. It covers screens without a scroll too, but a row that is a decorated box with ten texts gets ten layers and its own background still lives in the scroll's layer, so a change of the row's decoration records every placed row again. Layer count grows with leaves, not with rows.
3. A layer on every node a `PlacedNodes` places, boxes included. Covers everything, but nests layers inside layers for no gain: inside a row, the row's layer already bounds the record. Most layers of all options.
4. No layer: keep the 5.6 ms. SC-017 cannot be met with it, since the median is already 5.1 ms over with all three throwaways (13.1 ms against 8 ms).

Option 1 is recommended. On today's sample workloads (`single-row-1000`, `rows-1000`, `nodes-1000`) every scroll child is a leaf, because Compose leaves `Column` and `Row` out of the semantics tree, so options 1 and 2 give the same layers there and the phone arm measured both. Option 1 adds the fewest layers on documents with decorated rows, and it keeps a row's decoration change to one row.

T141 turned down "placing far children with their own layer to make a redraw cheap" (2,001 render nodes, still one draw call per child). This is a different case: a far child is not placed, and Compose creates a layer modifier's layer only when its node is placed (`placeWithLayer`), so only the children in the band get a layer while they are placed. Whether Compose releases a layer when its node stops being placed was not read from the 1.13 sources (no sources jar on this machine), so the phone check below measures memory after a full scroll.

##### The design

- `NodeDrawing.Draw` changes from `Draw(node)` to `Draw(node: DocumentNode, modifier: Modifier)`, with no default for `modifier`. The implementation passes `modifier` to `DrawnNode` (document path, `DrawnChildren`) or to `SlotHost.SlotNode` and from there to `DrawnNode` (slot path, `SlotChildren` and `MeasuredTree`). `DrawnNode` already puts its `modifier` first in every branch, so the layer wraps the node's decoration, semantics and scroll modifiers.
- `PlacedNodes` gets `childModifier: Modifier = Modifier` and passes it to every `Draw` call. `ScrolledNodes` passes one file-level constant, `ScrollRowLayer = Modifier.graphicsLayer()`. The element is the same object on every call, so no row recomposes or updates its modifier because of it.
- The layer takes the defaults: no clip, alpha 1, no shadow, `CompositingStrategy.Auto`. So no offscreen buffer is made, content a row draws outside its box still shows (owner decision 6 of T141 holds), and a placement move does not record the row again, it moves the layer.
- A scroll inside the slot of an app component also passes through `ScrolledNodes`, so its children get the layer too, although it places every child (ADR 0041). Its children are bounded by the slot.
- The root and every box that is not a scroll do not change. T150's per-revision draw of the root records the root's direct children that have no layer of their own; the scroll already has one, so with or without row layers that draw does not record any row.

Files: `NodeDrawing.kt`, `PlacedNodes.kt`, `DrawnDocument.kt`, `SlotContentBox.kt`, `SlotHost.kt` and `MeasuredTree.kt` in `consumer` internals, and the existing test drawings that implement `NodeDrawing`. No public API, `core`, producer or wire change.

##### Invariants

Numbers continue after T150's 32.

33. A change inside one placed child of a scroll records that child only: no other placed child of the scroll is drawn again in that frame. Test: test 1.
34. A row's layer changes no pixel: content a row draws outside its own box still shows while the row is placed, and every row is drawn at its document box after a move and after scrolling away and back. Tests: tests 2 and 3.
35. Every shown revision completes its first draw once and is reported handled once, also when its only change is inside a row's layer. T150's invariant 31, now with layers. Tests: T150's tests 7 and 8, which keep passing unchanged.
36. A far child that was never placed has no layer. Not tested on JVM (Compose gives no public count of layers); checked by the memory limit of the phone check.

Invariants 1, 10, 16 to 21 and 28 to 32 and rules 3b, 3f, 13 and 14 do not change. The layer is a drawing detail; it moves and sizes nothing.

##### Tests first, for the worker

JVM behaviour tests in `consumer/src/jvmTest`, given, when, then, with the existing harnesses (`acceptedHarness`, `deliverScreen`, the scroll tests). Draws are counted from outside, with a test app component whose binding counts its `drawBehind` calls, as the sample ticker did in the diagnosis. Pixels are read from the scene's image.

1. Given 1,000 rows in a scroll, each a text and a counting component, shown at the top, when one revision changes row 1's text at the same size, then the text shows the new value and no counting component is drawn in that frame. Break: drop `childModifier` from the `Draw` call in `PlacedNodes` (61 draws).
2. Given a scroll whose first row is a component that draws a red bar 8 dp below its own box, then the pixel 4 dp below the box is red, before and after a revision that changes another row. Break: the layer with `clip = true`, or `Modifier.clipToBounds()` in its place.
3. Given 1,000 text rows in a scroll, when it scrolls three viewports down and back, and a revision then moves row 2 down by 10 dp, then every row near the viewport is drawn at its document box (semantics bounds) and row 2's text pixels are at its new place. Break: a placement that keeps a layer's old offset, for example `placeWithLayer` called once per child and not on each placement.

Existing tests keep passing unchanged: T150's tests 7 and 8, `DrawnDocumentPlacementTest`, `DocumentScrollTest`, `ScrollUpdateRecompositionTest`, `HandledEffectTest`, the slot and pending tests, the #444 slot state and bindings tests, and T141's device tests. `ScrollAccessibilityTest` must give the same result as main on the device it is run on (#451 is a known shared failure). Run `./gradlew --no-daemon :consumer:jvmTest` while building, and `./gradlew build` and `./gradlew check --configuration-cache` before the pull request.

##### Phone check that accepts it

On the Moto G6 with T150's procedure: signed `currentRelease`, speed-compiled, head and its base (main with T150, or T150's branch if not merged) built the same day with the same server build, ABBA order, every APK SHA-256 and the server revision recorded. Workloads: `single-row-1000` from `test/372/single-row-workload`, and `rows-1000` and `home-100` from `samples/scripts/run-update-matrix.sh`, plus one scripted scroll of `rows-1000` from top to bottom and back (the same `android input` swipes on both legs).

Accept when all of these hold:

- On `single-row-1000`, `AndroidOwner:draw` per update drops by at least 4 ms against the paired base, and the median main-thread time per update drops by at least 3 ms.
- On the scroll run, frames over 33 ms are no worse than the base beyond the spread between its two A legs.
- After the scroll run, total PSS from `dumpsys meminfo` is at most 4 MB above the base's after the same run.
- On every workload each revision is reported handled once (`ScreenApplied(shown = true)` count equals the shown revisions), at most one frame waits, and the screens look the same, including a row's shadow or glyph overflow.
- `rows-1000` and `home-100` medians and the first show of `rows-1000` are no worse beyond the run's A-leg spread.

Reject on any of: `AndroidOwner:draw` on `single-row-1000` down by less than 2 ms; PSS more than 8 MB above the base after the scroll run (half of SC-018's 16 MB); a scroll run worse than the A-leg spread; a missing `shown = true` acknowledgement; a visual difference; a crash or ANR. Between the accept and reject limits the result goes to the owner with the numbers. This check says nothing about whether SC-017 passes; T145 keeps it.

##### Owner decisions

1. Option 1, a layer on each scroll child, over option 2's layer per text and component. Recommended: option 1, fewest layers, and a row's decoration change stays in that row.
2. The memory limits: accept at most 4 MB of PSS over the base after a full scroll of `rows-1000`, reject above 8 MB. Recommended: these numbers, since SC-018 allows 16 MB for the whole ten-minute run and the layers should not take half of it.
3. No ADR. Recommended: none. It is an internal drawing choice, no library or architecture choice, and it does not reopen T141's rejected option, which was about far children that are not placed.

##### Assumed, not proven

- That Compose releases a row's layer when the row leaves the band, or keeps few enough that memory stays inside the limit. Only the phone check's memory run shows it.
- That the phone result of option 1 matches the E4 arm. On today's workloads the layers are the same; on documents with decorated rows it was not measured.
- That a layer per row does not slow the first show of a full screen, about 122 layers recorded at once. The phone check compares it.

#### A short child loop (T152, #343)

Recorded on 2026-12-20 by the system-architect on `perf/343/row-layers-and-loop`, from T150's design commit `9325deb4`, for SC-017 under [#343](https://github.com/dev-tonholo/ssr-compose/issues/343). This is a design for the owner to approve before a worker starts. It changes no wire format, public API, threshold or product behaviour, and needs no ADR. It builds on T150's `PlacedLayout` and `update`, in the same file, so it starts after T150 merges. It does not depend on T151.

Skills used: as T151.

##### Why

Cause E of the #372 diagnosis. Every `PlacedNodes` whose child list is a new list recomposes and runs `nodes.fastForEach { node -> key(node.id) { drawing.Draw(node = node) } }` over all its children. Each step opens a key group and skips `Draw`, since the node is the held object (invariant 10). On `single-row-1000` that is 2,001 steps to change one text, and it grows with the rows (8,001 at 4,000 rows) while the change stays at one row. This breaks rule 3 of [Reconciling and working by change](#reconciling-and-working-by-change-343), "every main-thread step that runs once per document touches only changed, left, asked and unsettled ids", for composition.

Experiment E9 composed the children in chunks of 64 that skip as a whole and took the loop to 65 steps. The Moto G6 arm took the median from 21.4 to 13.1 ms (8.3 ms). The throwaway's chunks were keyed by position, so an insert or a removal in the middle shifts every later child into another chunk's group, and Compose cannot move a group to another parent: those rows would lose their remembered state. It is not a design.

##### Options

1. A state per child, and the loop only when the ids change (recommended). `PlacedNodes` keeps, next to T150's geometry, one `ChildSlot` per child holding a snapshot state of its node. When the ids are the same, `update` writes the new node into each slot whose node is not the same object, and the loop does not run: it lives in its own skippable composable whose inputs did not change. Each child's own scope reads its slot and recomposes alone. When an id is added, removed or moved, the loop runs as today, keyed by id. A one-row update composes one row per level and walks no groups for the others.
2. Chunks anchored on node ids. Chunk groups keyed by the id of their first child, with membership kept as children come and go. A child that moves to another chunk still changes its parent group and loses its state, unless membership stays by id and composition order differs from document order, which then needs a separate order for measuring, `zIndex` for drawing and pointer input, and a check of accessibility order. Still about n/64 + 64 steps per update. More code, more risk, less gain than option 1.
3. Chunks by position, as E9. Loses the state of rows after an insert or removal in the middle. Rejected on correctness.
4. Compose only the children near the viewport, as a lazy layout does. Rejected by ADR 0041 (option 3): it disposes far app components and would make the library decide how apps keep state.
5. Leave the loop and wait for `ScreenPatch` (T143, T144). A patch still gives the scroll a new child list, so the loop still runs; and those tasks are gated on SC-020.

Option 1 is recommended. Children never leave their parent group, so state keeping is exactly today's, and the work per update is the changed rows only.

##### The design

`PlacedLayout` (T150) also holds the children's slots:

- `slots`: a snapshot state of an immutable list of `ChildSlot`, one per child, in document order. `ChildSlot` is an internal class with the child's `id` and `node`, a snapshot state of `DocumentNode` with `referentialEqualityPolicy`.
- T150 currently makes two numeric passes over the children in `update`: sizes first, then positions when sizes match (see [T150](#stable-layout-when-nothing-moves-t150-343)). Those passes stay, for every child. `update(nodes, width, height, window)` compares the new children with the held slots in a walk of its own, `updateSlots`, which checks the ids by position and then each node by reference:
  - Same count and the same id at every position: for each position whose node is not the same object as the slot's, write the slot's `node`. Write `slots` nothing.
  - Otherwise: build a new slot list in document order, reusing the held slot of every id that stays (and writing its `node` when it changed), with a new slot for each new id, and write `slots`.
- The children are drawn by a new private composable `PlacedChildren(layout: PlacedLayout, drawing: NodeDrawing)`, called as the `Layout` content. It reads `layout.slots` itself: `Layout` is inline, so a read at the call would belong to `PlacedNodes` and compose it a second time for every add, remove or move. It runs `layout.slots.fastForEach { slot -> key(slot.id) { PlacedChild(slot, drawing) } }`. It runs again only when the slot list or `drawing` changes, so not for an update that changes no id.
- `PlacedChild(slot, drawing)` reads `slot.node` and calls `drawing.Draw(node)`. Its scope is the only one that reads that slot, so a write recomposes this child only.

The writes happen in composition, before `Layout` runs its content, like T150's geometry writes. Each written state is read by a scope later in the same composition, the slot list by `PlacedChildren` and each slot by its `PlacedChild`, so Compose recomposes those scopes in the same pass: the runtime records an invalidation of a scope that lies after the composer's current position as an imminent one (`tryImminentInvalidation` in the composer of runtime 1.13.0), and a skipped group still recomposes the invalidated scopes inside it. Test 2 proves it: the changed row must show in the same frame, before the revision is reported handled. Writing in composition, as T150 does, means the next `update` compares with what is held.

The measurables stay in document order, because the slot list is in document order and is rebuilt when an id moves, so `measurePlacedNodes` still pairs measurable `i` with child `i`. T150's geometry rules do not change.

What is left O(n) per update of a list: `update`'s walks. `updateSlots` compares each child with its slot by reference, about 2,000 checks on `single-row-1000`, with no groups or composition, and T150's two numeric passes over sizes and positions run next to it. Driving `update` from the reconciler's changed ids instead would make `PlacedNodes` know the reconciler's output; this design does not.

What runs per change:

| Change | Loop steps in that `PlacedNodes` | Child scopes recomposed |
|---|---|---|
| One child's content changes, same id | 0 | that child |
| Several children change, same ids | 0 | those children |
| A child is added, removed or reordered | all children, keyed by id | changed and new children |
| `drawing` changes (fonts, bindings, scroll indexes) | all children | all children, as today |
| Nothing changes | 0 (the `PlacedNodes` itself is not recomposed) | none |

`childModifier` is left out here; T151 adds it when it merges. Files: `PlacedNodes.kt` and new tests. All internal; no change to `DrawnDocument.kt` beyond T151, `core`, the producer or the wire.

##### Invariants

Numbers continue after T151's 36.

37. An update that adds, removes and moves no child of a `PlacedNodes` calls `Draw` only for the children whose node changed: none for the others. Test: tests 1 and 6.
38. A changed child shows its new content in the frame that composes the revision, before that revision is reported handled. Test: tests 2 and 7.
39. A child keeps its remembered state across updates, inserts, removals and moves inside its parent, as today. Test: test 3 and the #444 slot state test.
40. Each child is drawn by the current `drawing`; a new `drawing` reaches every child in the frame that composes it. Test: test 4 and the #444 bindings test.
41. The children are composed, measured and placed in document order, at their document boxes, after any change of ids. Test: test 3 and T150's test 4.

Invariants 1, 10, 16 to 21 and 28 to 36 and rules 3b, 3f, 13 and 14 do not change. Every child is still composed and measured (ADR 0041, FR-076), so every app component is still measured and reported.

##### Tests first, for the worker

JVM behaviour tests in `consumer/src/jvmTest`, given, when, then. `Draw` calls are counted from outside with a test `NodeDrawing` whose `Draw` is `@NonSkippableComposable` and counts each call, so a count is the number of times `PlacedNodes` asked for a child, whatever the code inside looks like.

1. Given a `PlacedNodes` of 1,000 children with the counting drawing, when the list is replaced by one where child 1 is a new object with the same id and box, then `Draw` is called once, and child 1 shows its new text. Break: run the loop in `PlacedNodes`'s own scope, as before T152 (1,000 calls).
2. Given a shown 1,000-row screen, when a revision changes row 1's text, then the text does not read the new value before, and does by the time `onHandled` reports the revision. Break: write the slots in a `SideEffect` (the row recomposes a frame later and the acknowledgement claims a frame that did not show it).
3. Given 1,000 rows, each with a component whose binding remembers a counter that the test writes to, when revisions insert a row at position 3, then remove the row at 5, then swap the rows at 7 and 8, then the first rows are at their document boxes, in document order, and every row that stayed keeps its counter. Break: a new slot list that does not reuse slots by id and a loop keyed by position (state moves to the wrong row), or no write of `slots` (the new row is missing).
4. Given a `PlacedNodes` of 1,000 texts, when the `NodeDrawing` changes and no node does, then every child is drawn by the new one. Break: hold `drawing` in the remembered layout instead of passing it to `PlacedChildren` (the loop is skipped and the old drawing stays).
5. Given rows that are boxes of two texts, when one text changes, then `Draw` is called only for its box and for the text, and the text shows. Break: compare ids only and not the node object (the box row is not written and its text stays old).
6. Given a `PlacedNodes` of 1,000 children, when an equal new list arrives, then none is drawn again. Break: run the loop in `PlacedNodes`'s own scope (1,000 calls).
7. Given a shown screen, when a revision inserts a row and changes another, then both show when it is handled. The screen has 1,000 rows and the change to the other row is its text. Break: keep a slot by id without writing its new node while the slot list is rebuilt (the changed row keeps its old text).

Existing tests keep passing unchanged: T150's tests 1 to 9, T151's tests, `FarComponentMeasuredTest`, `ShownStateTest`, the #444 slot state and bindings tests, `DrawnDocumentPlacementTest`, `ScrollUpdateRecompositionTest`, the slot and pending tests. Run `./gradlew --no-daemon :consumer:jvmTest` while building, and `./gradlew build` and `./gradlew check --configuration-cache` before the pull request.

##### Phone check that accepts it

As T151's procedure, the base being main with T150 (and T151 if merged first). Workloads: `single-row-1000`, `rows-1000`, `home-100`, and the scroll run.

Accept when all of these hold:

- On `single-row-1000`, `Compose:recompose` per update drops by at least 5 ms against the paired base, and the median main-thread time per update drops by at least 5 ms.
- On every workload each revision is reported handled once, at most one frame waits, and the screens look the same, with the changed row's new text in the frame of its acknowledgement (trace: the text measure lies in the frame before `ScreenApplied(shown = true)` is sent).
- `rows-1000`, `home-100` and the scroll run are no worse than the base beyond the A-leg spread.

Reject on any of: `Compose:recompose` on `single-row-1000` down by less than 3 ms; any acknowledged revision whose new text appears in a later frame; an app component that loses its state; a missing acknowledgement; a visual difference; a crash or ANR.

No sample workload adds or removes a row per update. That path runs today's loop plus the slot list rebuild, and its cost is checked by test 3's behaviour only. If the owner wants it timed, T145's matrix needs a workload that inserts one row per update.

With T150, T151 and T152 together the throwaways reached a median of 13.1 ms and p95 of 14.6 ms, against SC-017's 8 and 16 ms. About 6.2 ms per update lies outside every trace slice and none of the three designs touches it. So these three are not expected to pass SC-017's median alone. T145 keeps SC-017, and the next step after them is to find the outside-slice time.

##### Owner decisions

1. Option 1, a state per child, over option 2's chunks anchored on ids. Recommended: option 1, no change to how state is kept, and a one-row update walks no other row.
2. Keep `update`'s reference walk over the children instead of driving the slots from the reconciler's changed ids. Recommended: keep it; it is microseconds of reference checks and keeps `PlacedNodes` free of the reconciler's output. Revisit only if the phone trace shows it.
3. Do not time the insert and remove path on the phone for this task. Recommended: agree, since today's loop runs there unchanged; add an insert workload to T145 only if the owner wants it.
4. No ADR. Recommended: none. It is internal, no library or architecture choice, and it keeps every child in its parent's group, so the state rule (open question #183) does not change. Option 2 would have needed one.

##### Assumed, not proven

- That a slot written in composition recomposes its child in the same pass on Compose 1.13, Android and desktop. Known from the runtime's code; test 2 proves it on desktop and the phone check on Android.
- That 2,000 reference checks in `update` cost well under 1 ms on the Moto G6.
- That the phone result of option 1 is at least the E9 arm's, since it walks fewer groups (none, against 65).
- That the extra memory is small: one slot and one state object per child, about 150 KB for 2,001 children, not measured.

#### Drawing interface for the child lambda (#444)

[#444](https://github.com/dev-tonholo/ssr-compose/issues/444) found that the composable lambda which draws each child is tracked by Compose's `ComposableLambda`. On every update, Compose searches the list of tracked callers once per row, and the list is emptied on each update, so one update costs a search that grows with the square of the row count. The owner chose option (d) of decision 4 on 2026-12-19. The approved fix replaces that lambda with an internal drawing interface in both render paths. Only `consumer` internals change: no public API, wire format, producer change or ADR.

##### The approved interface

- A new internal interface `NodeDrawing` with one composable function, `Draw(node)`. A class instance is not wrapped in the tracked lambda, so there is no list to search.
- Document path: `PlacedNodes` and `ScrolledNodes` take a `NodeDrawing` instead of a composable lambda. `DrawnNode` remembers one `DrawnChildren` holder (fonts, component and the scroll indexes), so an unchanged row does not run again.
- Slot path: `SlotContentBox` takes a `NodeDrawing`, and `slotComposable` remembers one `SlotChildren` holder for the host.
- Both callers change in the same commit, because they share the parameter.
- The `ScrollIndexes` holder that `ShownScreen` remembers, from T141, stays as it is.

##### What must stay true

| Behaviour | Check | State |
|---|---|---|
| Keys and slot state: nodes are keyed by `node.id`, and slot content keeps its state when rows move | New slot state test. It fails when `key(node.id)` is removed | Passes on the host, consumer JVM tests on `perf/444/child-drawing` |
| Rows are drawn by the app's current bindings | Bindings change test. It fails when the holder is remembered without its keys | Passes on the host, consumer JVM tests on `perf/444/child-drawing` |
| Layout: placement comes from the document, with the same scroll window | `PlacedNodesTest`, `ScrollWindowTest`, `ScrollWindowDensityTest` | Passes on the host, consumer JVM tests on `perf/444/child-drawing` |
| Every child, far ones too, is composed and measured | `FarComponentMeasuredTest` | Passes on the host, consumer JVM tests on `perf/444/child-drawing` |
| Scroll offset is kept across an update (`rememberScrollState` is not touched) | `ShownStateTest`, and a device check: the offset does not move across 5 updates | `ShownStateTest` passes on the host on `perf/444/child-drawing`; Moto G6 held check passed on the head: row 500 kept its bounds across 60 updates |
| Accessibility tree and scroll actions do not change | `ScrollAccessibilityTest` on an emulator | Compiles on `perf/444/child-drawing`; physical Pixel 7 Pro run: `ScrollAccessibilityTest` passed 4 of 5 on both the head and main, with the same fifth test failing (#451). No emulator run |

##### Prototype benchmark on the Moto G6 (done)

This is the three-arm experiment from the #444 design. It used one APK built from commit `399508eb` plus a throwaway patch, which was reverted afterwards. The arms were `main`, `tracked` (new lambda each composition, tracking on) and `untracked` (the same, tracking off). The workload was `rows-1000` with still content, on a Moto G6 (Android 9).

| Arm | Untraced GC-free frame median (ms) | Frames |
|---|---|---|
| `main` | 356.0 | 6 |
| `tracked` | 366.3 | 6 |
| `untracked` | 19.4 | 6 |

- Caller scopes were about 2,000, 2,000 and 0. Row bodies per traced update were about 2,000 in each arm.
- The traced last bucket over the second was 3.73 for `main`, 3.52 for `tracked` and 1.00 for `untracked`. The per-row cost went from rising to flat.
- The app's own recorder, whole run: `changeP50` was 746.5 and 758.0 ms on `main` and 403.6 and 410.6 ms on `untracked`. `frameP95` fell from about 538 ms to about 135 ms. GC time did not change.
- This proves the cause on this screen and device. It does not test the production code.

Limits of the prototype:

- The Mac was under load during the untraced runs (1-minute load up to 20), and during the traced captures (up to 188). The two untraced arms of each pair agree.
- One round, one device.
- The production candidate was not run on the device.
- The slot path, first composition and the `component` lambda in `ShownScreen` were not measured on the device.

##### As-shipped benchmark (T145, open)

The as-shipped code ran these checks on 2026-12-19. Candidate `447fcbae` against main `6a9c01d3`, with neither side containing #340. The Moto G6 (Android 9) is the gate. Numbers, commands, failed attempts and raw file paths are in [measurements.md](measurements.md).

Outcome: the #444 gate is GO on its assigned scope. T145 and SC-017 (8 ms) stay open. No speed claim is made for a large slot or for first composition.

- Moto G6, `rows-1000`, scored from a trace with the trace callback off: GC-free median 10.7 ms over 12 updates, against a limit of 21.3 ms. Main is 357.1 ms over 9 updates, inside its control band. Pass. About half the updates on each side had GC and were left out, and the matrix `changeP50` on `rows-1000` is still 403.9 ms on the head (773.0 ms on main). So 10.7 ms is not a speed claim for every update.
- Moto G6, traced: child bodies per update are 2 on the head, on both rows and nodes. Main has 2002 on rows and 5051 on nodes. Pass.
- Update matrix, 3 runs per case, 9 per side, all six still and scroll rows for `frameP95` and `changeP50`: the worst relative change is +2.2% (`changeP50`, `home-1000` scroll), under the 10% limit. Pass.
- Scroll to row 500: its bounds stayed the same across 60 received updates, and the top ticker was newer after scrolling back. Head only. Pass.
- Visual, night mode on, Moto G6: `rows-1000`, `rows-panel-0` and `home-1000` with the panel open match main, apart from the ticker and the clock. The sample app draws a light window, so this is not a dark theme check.
- Visual, night mode off, Pixel 7 Pro: the same three views match main, apart from the clock and the ticker. A short gap at 5 seconds after a panel tap appeared once in three opens on each side. Main has it too, so it is a shared observation. No equal rate or duration is claimed.
- Visual, dark fixture, Moto G6: both scrolled documents and the open slot passed paired visual QA with the same QA-only palette. See [the dark-theme captures and limits](measurements.md#paired-dark-theme-check).
- Device test classes, physical Pixel 7 Pro, not an emulator: 9 of 10 pass on the head and on main. Both fail the same way: `ScrollAccessibilityTest` sees Row 994 at the end of the list. Tracked in #451. The functional report `.crew/qa-444-functional/REPORT.md` reads NO-GO because of this failure. Main shows the same failure, so the failure does not separate the two. This is not a clean device suite.

Not verified: SC-017 (8 ms, and the 16 ms and 33 ms limits), SC-018 to SC-021 (update backlog, crashes, memory, the 100 ms home screen rate, the measuring round trip, server CPU), T145, a large slot, first composition, and the `component` lambda in `ShownScreen`. The runs used bench builds (`assembleCurrentBench`), and the spec asks for release builds on the reference device.

The Moto G5 is an extra low-end target only. Its results would add to the G6 results and would not replace them. No G5 run has been done yet.

##### SC-020 release checkpoint (T145, open)

The Moto G6 ran the locally signed `currentRelease` build from `683103dd` with scratch-only timing on December 20, 2026 UTC. SC-020 failed its timing limit, and the measured work stayed off the main thread. Decode dominated the cost. See [the release measurements and evidence](measurements.md#sc-020-release-checkpoint-moto-g6). T145 stays open for the remaining criteria, including SC-017 and SC-019 before the ScreenPatch decision.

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

This record is older evidence, taken on or before 2026-12-19, on head `7808901686882f4976b8ce07bbf21822e5a15285` over base `6a9c01d3628df9e9876a08bf02cb615314f74ea5`, before the [repair below](#340-slice-1-first-open-viewport-repair-pr-453), so it does not accept the repaired head. The viewport checks passed on all three devices. The raw full consumer device suite is NO-GO under the QA rules: 2 tests failed on each of two devices, and all four are baseline failures that also fail on the base, separate from the slice 1 regression assessment and not counted as passing. Code re-review round 2 passed on this head with no device run (`.crew/340-slice1/re-review/report.md`). This record does not say the PR is merged or fully checked.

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

The review of PR #453 found three cases that head `d2b22859` got wrong, and each was reproduced on that head in a test that reads only the wire and the host's size. A host sized by `IntrinsicSize.Min` or `IntrinsicSize.Max` made 0 connections. A lookahead pass that planned 400 dp opened the screen at 400 dp while the real height was 0. A new screen, catalog version or app that replaced one at 200 dp in the same place and collapsed opened at the old 200 dp. The repair follows the design in [plan.md](plan.md#viewport-on-first-open-and-on-resize-340), with the loading size the owner approved on 2026-12-19, and all three now wait for, or open with, the real space. Collapsed parents, the four "intrinsic query, then no room" cases, the retry that keeps the last usable space and a replacement with an unchanged space behave as before. The two cap tests now state 100,000 dp themselves.

Six mutations, one at a time, each failed only the tests that guard it: dropping the real-measure guard (2 failed), sharing one space across sessions (3), removing the intrinsic floor (5), using the window for an actual 0 (13), a cap of 99,999 dp (2), and keeping the floor after something shows (2). The red and green runs, the mutations and the gates are in `.crew/453-viewport-repair/report.md` and its `logs/`.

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
