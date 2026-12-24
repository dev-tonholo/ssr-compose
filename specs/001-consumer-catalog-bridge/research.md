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

Decision: The bridge plugin's IR step must run before the Compose compiler's. The Gradle plugin passes `-Xcompiler-plugin-order=<bridge>><compose>` itself, and a guard in the bridge plugin stops the build with a clear message if it runs second. Whether the Kotlin toolchain plugin can add the flag itself is still open (T101); in the probe the module set it by hand.

Why: With the wrong order and no guard, the build passes and the program fails at run time with `NoClassDefFoundError`. The guard turns that silent miscompile into a compile error.

Details: [The order of the two compiler plugins is a correctness matter](design/R2-plugin-order.md#the-order-of-the-two-compiler-plugins-is-a-correctness-matter).

## R3. A real enum for a choice list needs a workaround

Decision: a choice list becomes a real `enum class`, as the owner's example shows. The typed FIR API cannot create enum entries, so the plugin adds them through compiler internals. The result has the same bytecode shape as a hand-written enum, and `entries`, `valueOf` and an exhaustive `when` all work.

Checked: all of the above, in the command line compiler and Gradle.

Risk: the workaround uses an unchecked cast and writes into the class's declaration list. It is the part most likely to break in the IDE or in a new Kotlin version. Not checked: any IDE behaviour.

Fallback if it breaks: a class with one constant per choice, created with the typed API. It loses the exhaustive `when` on the server, which a server screen rarely needs, since it gives choices and does not receive them.

## R4. Fragments per source file, one part per module, one manifest per catalog

Decision: The compiler plugin writes one fragment per source file that has marked composables. A cacheable `ssrCatalogPart` step merges them into one part per module, and `ssrCatalogBundle` collects the parts, checks them across modules and writes the manifest with each part's fingerprint.

Why: Under incremental compilation the plugin sees only the recompiled files, so a catalog it writes directly loses components. With fragments plus a merge, the incremental result is byte for byte the same as a clean build.

Alternatives considered: The compiler writes the whole catalog, which the experiment turned down. One catalog file for the whole app, merged in one step, was turned down by the owner because any change would produce the whole file again and no module's result could be cached on its own.

Details: [Fragments per source file, one part per module, one manifest per catalog](design/R4-fragments-and-manifest.md#fragments-per-source-file-one-part-per-module-one-manifest-per-catalog).

## R5. Build-tool plugins on top of the compiler plugin

Decision: Two thin build-tool plugins, one for Gradle and one for the Kotlin toolchain, wrap the compiler plugin. Their shared logic lives in one plain library, `tooling`, so neither build tool gets a feature the other lacks.

Why: The compiler alone is not enough, and the constitution says nothing may work only through Gradle.

Details: [Build-tool plugins on top of the compiler plugin](design/R5-build-tool-plugins.md#build-tool-plugins-on-top-of-the-compiler-plugin).

### The Kotlin toolchain probe (T030)

Decision: The toolchain plugin must build a module's part name from its folder path relative to the project, never from `module.name`. The probe also showed that the toolchain can compile an Android library with both compiler plugins.

Why: The toolchain names a module after its folder alone, so `feature/home` would be `home` and not `feature-home`. One rule on a path gives both build tools the same name when the Gradle project folders follow the Gradle paths.

Details: [The Kotlin toolchain probe (T030)](design/R5-build-tool-plugins.md#the-kotlin-toolchain-probe-t030).

### Open risk for T101

This records an open risk: the T101 toolchain plugin may not be able to add the compiler plugin to a module, which would conflict with the plan's rule that no yaml file holds the literal plugin id. It lists three untried ways out, and the owner decides when T101 starts.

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

Decision: On the app side, the compiler plugin creates one renderer per marked composable, which calls the real composable with decoded values, callbacks and slots. The bundle step writes an index from names to renderers that the consumer library loads once, and a developer can also bind by hand with `ComponentBindings`.

Why: Because a renderer is created per composable, incremental compilation is safe.

Details: [Consumer side: one renderer per marked composable](design/R7-consumer-renderers.md#consumer-side-one-renderer-per-marked-composable).

### Consumer-side renderers (T029)

Decision: The compiler plugin keeps creating one renderer per marked composable, and the gate passes. For now this covers top-level composables with only `String` parameters, while other values, callbacks and slots wait for later tasks.

Why: Tests showed that the renderers compile, call the real composable with the decoded value, and survive an edit to another composable because each has its own facade class.

Details: [Consumer-side renderers (T029)](design/R7-consumer-renderers.md#consumer-side-renderers-t029).

### Hand-written bindings and device values (T052, T053)

Decision: A failed strict read throws `PlacedValueException` outside `SsrScreen`, while inside it T054 (below) replaced the throw with a report and a stand-in. `PlacedComponentScope` is `@Immutable`, and since T125 two scopes are equal when their component name, values, callbacks and given slot names are equal, which replaced comparing the placed components. Device values are read in common code and published to `DeviceValues.current` in a `SideEffect`.

Why: The equality lets a binding be skipped when a new scope is equal, so what it compares must not change after the scope is made. The `SideEffect` lets a reader outside composition see the values after the screen is committed.

Details: [Hand-written bindings and device values (T052, T053)](design/R7-consumer-renderers.md#hand-written-bindings-and-device-values-t052-t053).

### Failed reads during composition (T054)

Decision: Inside `SsrScreen`, a failed read reports the component and returns a stand-in, and the screen is replaced by `ScreenProblem.Mismatch`. A layout gate keeps that content from being drawn in the screen's window, though a `Dialog` or `Popup` can still show the stand-in briefly.

Why: `try/catch` around a composable call does not compile, catching around `setContent` leaves the recomposer inactive, and this runtime has no public error boundary.

Alternatives considered: Catching around `setContent` or `subcompose` avoids a crash but freezes the app. A private recomposer per `SsrScreen` needs Android-only code and a second Compose owner, and failures during measure or in a `LaunchedEffect` would still cause trouble.

Details: [Failed reads during composition (T054)](design/R7-consumer-renderers.md#failed-reads-during-composition-t054).

### Created renderers for every value parameter (T055, #59)

Decision, proposed on 2026-12-24 and waiting for the owner: The compiler plugin adds the renderer to the composable's own file, with a copy of each default, and one small class in a fixed package whose name comes from the component's name. The consumer library loads that class by name, so there is no renderer index ([ADR 0044](../../docs/adr/0044-find-created-renderers-by-class-name.md)).

Why: A renderer in the same file can use a default that calls a private function, one call is enough for 118 optional parameters, and the Kotlin compiler removes the class when its composable is gone. An index would cost two build steps and time at start.

Alternatives considered: One call per set of missing parameters grows with 2 to the power of n, and the Compose compiler's mask form needs a second compiler plugin id. An index resource, an index class in the app module and `ServiceLoader` each need more steps or make every renderer at start.

Details: [Created renderers for every value parameter (T055, #59)](design/T055-consumer-renderers.md#created-renderers-for-every-value-parameter-t055-59).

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

Decision: There is no hard limit on components or parameters, the library is tested at 20,000 components, and the manifest and each part have a size cap of 16 MiB by default. The compiler reads a binary index instead of the JSON and creates bridges only for the components a server module names, with at most 150 functions per class (first set at 500) and 118 parameters per bridge function.

Why: The owner accepted these points after the scale gate measured them. Creating every function of a full catalog was far too slow, and 500 functions at the largest parameter count do not fit in one class.

Alternatives considered: A separate bridge module was not chosen. A name list written by a build step, or scanning only the files the compiler receives, would cause extra rebuilds or recompiles.

Details: [Scale and build performance](design/R16-scale-and-build-performance.md#scale-and-build-performance).

### What the scale gate decided

Decision: Bridges are created only for the components a server module consumes, the index is binary, and SC-016 stays at 2 seconds. Functions are spread over 256 stable classes per catalog, with at most 150 per class (first set at 500) and 118 parameters per bridge, and they are internal to the module.

Why: Measurement showed that 500 functions at the largest parameter count do not fit in one class. Internal functions in classes named after the module do not clash across modules.

Alternatives considered: A separate bridge module was not chosen. A name list from a build step would rebuild the whole module when it changed, and scanning only the received files would recompile every other caller on each edit.

Details: [What the scale gate decided](design/R16-scale-and-build-performance.md#what-the-scale-gate-decided).

### Enum classes of one catalog in two modules

Decision: Each module gets its own enum classes for a catalog's choice lists, in a subpackage of the bridge package named after the module. This replaced the first wording, which also allowed an outer class named after the module (R18, ADR 0010).

Why: It is the only option that cannot fail silently at run time, and it keeps the decision to have no separate bridge module. The cost is that the import depends on the module name.

Alternatives considered: One shared enum per choice list was turned down because different entries fail only at run time. Creating the enums in one shared place partly reverses the no bridge module decision.

Details: [Enum classes of one catalog in two modules](design/R16-scale-and-build-performance.md#enum-classes-of-one-catalog-in-two-modules).

### Who delivers what

This records how T031a was split into three pull requests and what happened to each temporary experiment piece.

Details: [Who delivers what](design/R16-scale-and-build-performance.md#who-delivers-what).

### Measurements

This holds the scale measurements of the real plugin and why SC-016 holds: the timed plugin steps and the edited file compiles, since clean compile time cannot resolve the catalog cost.

Details: [Measurements](design/R16-scale-and-build-performance.md#measurements).

### Named bridges in the real plugin

Decision: On every compile, the plugin scans the module's source folders and received files, and creates internal bridges only for catalog components whose names appear as whole identifiers. Bridge classes are named `Bridge<bucket>_<module>_<hash>Kt`.

Why: The scan can create too many bridges, but it does not miss a name written in a scanned file. The hash keeps module names such as `my-app` and `my_app` apart.

Details: [Named bridges in the real plugin](design/R16-scale-and-build-performance.md#named-bridges-in-the-real-plugin).

### What the experiments showed

This lists what the scale experiments showed, such as that one class cannot hold 20,000 functions, that Kotlin creates every function a plugin declares, and that a change to the index rebuilds the whole module that holds it.

Details: [What the experiments showed](design/R16-scale-and-build-performance.md#what-the-experiments-showed).

### Class file limits of a created bridge

Decision: A bridge class holds at most 150 functions and a bridge has at most 118 parameters, and going over either is a clear compile error. Names, versions and bridge packages are also limited or checked so that class files stay valid.

Why: At 119 wide parameters the compile succeeds but the class fails to load. The function limit comes from the constant pool and leaves room for the constants of later kinds.

Alternatives considered: A limit of 500 functions is reachable only with shared parameter names, and a catalog can hold different names, so it is not safe.

Details: [Class file limits of a created bridge](design/R16-scale-and-build-performance.md#class-file-limits-of-a-created-bridge).

## R17. The catalog is build time only

Decision: the owner said "We don't need the catalog at the runtime, as we will use it only during the build time to generate the types." So the catalog model, its validation, the manifest and part reader and writer and the index live in a JVM library, `catalog-model`, that `tooling` and `compiler-plugin` depend on. `gradle-plugin` and `toolchain-plugin` depend on it too, only for the compiler plugin's id and option names. `core`, `consumer` and `producer` never depend on it. `core` keeps `CatalogVersion` (a label), `ValueKind` (the kinds of values), the two annotations, the handshake, the messages, the connection and `DataValue`. `catalog-model` depends on `core` for `CatalogVersion`, `ValueKind`, `Fingerprint` and the identifier rule, so each has one definition. `ValueKind` is in `core` because the producer needs it at run time to declare and check callback arguments, and `catalog-model` needs it for parameters; one list of kinds serves both, and neither module defines its own.

Rationale: principle II asks for one definition of everything both sides agree on. The catalog format still has one definition, in `catalog-model`. Keeping it in `core` would put its JSON reader and validation in every app and every server at run time, where nothing uses them. The plan records this in Complexity Tracking.

The fingerprint (`Fingerprint.of`, in `core.fingerprint`) first lived in `catalog-model` with the rest and moved to `core` with [#251](https://github.com/dev-tonholo/ssr-compose/issues/251). It is no longer only a build-time step: the producer has to check each font file against its fingerprint at start ([contracts/font-bundle.md](contracts/font-bundle.md)) and to name each font it makes from bytes by it ([ADR 0029](../../docs/adr/0029-one-font-resolver-keyed-by-file-fingerprint.md)), and it may depend on `core` only. `catalog-model` and `tooling` call the same function, so there is one definition. The cost is that every app and server now ships it, and the app does not call it. It adds no dependency: its JVM and Android code each call the platform's `MessageDigest`.

Consequences: the running producer cannot look anything up in a catalog. It checks the session's catalog version against the versions it has screens for (R10), and callback arguments against the kinds and the conversion in the bridge's `Callback` (R8).

Catalog code written in `core` before this decision is moved into `catalog-model` by T113, except `ValueKind`, which stays in `core` and moves from `core/catalog/` to `core/data/`.

## R18. Server bridge kinds, choice enums and ConsumerComponent (T048 design)

Decision: Generated bridges call a map-based `ConsumerComponent` and convert lists with public helpers. Those entry points carry the `@InternalSsrComposeApi` opt-in at warning level, and each bridge opts in itself. Each choice list becomes a per-module `internal enum class` in a subpackage of the bridge package, with at most 2,000 entries. R21 later replaced the plain `Map` parameters with `ImmutableMap`, and R20 replaced the `PlacedNode` code described here.

Why: A separate enum package per module keeps two modules that hold the same catalog from writing the same `.class` path. Converting lists inline in bridge bodies overflowed the class file constant pool, and the entry cap keeps the enum initializer within JVM method limits.

Alternatives considered: Nested enums in a module-named outer class and top-level typealiases were turned down because they bring class name conflicts or collisions. Parallel arrays, inline list mapping and an error-level opt-in were also turned down.

Details: [Server bridge kinds, choice enums and ConsumerComponent (T048 design)](design/T048-server-bridge-kinds.md#server-bridge-kinds-choice-enums-and-consumercomponent-t048-design).

## R19. Text the user reads and the look of the problem message (#196)

Decision: Every text the library writes for the user has a key in a public enum and is read in composition from a replaceable string manager with an English default. The problem message is a public composable with Material-style parameters and defaults. The rule is still that the producer writes its reasons in the app's language, but R22 put that off, so every reason is in English for now.

Why: The app may need languages the library does not ship, and the owner asked that styling never be hardcoded.

Alternatives considered: Android string resources and Compose Multiplatform resources were turned down, as was writing the text in the session. One style object was replaced by the owner's choice of separate style parameters.

Details: [Text the user reads and the look of the problem message (#196)](design/R19-problem-message.md#text-the-user-reads-and-the-look-of-the-problem-message-196).

### What the user reads today

This part lists the library's user-facing strings as they were on 2026-11-19, each with its new key, and the literals that stay because no user reads them.

Details: [What the user reads today](design/R19-problem-message.md#what-the-user-reads-today).

### Probes

This part records throwaway probes run on 2026-11-19 on replacing a text through a manager and on an empty enum, and what was not checked.

Details: [Probes](design/R19-problem-message.md#probes).

## R20. Server-rendered content (#194)

Decision: The producer renders, measures and arranges every screen with Compose foundation and sends a positioned document, and an app component is only a hole in it, measured on the device. This replaced the model where a screen was a list of the app's catalog components. Later text also replaced Skia text measuring with the layoutlib text engine, and lets a pending screen show once the device confirms it.

Why: The owner turned down the list model because it is server-driven rendering, which the project must not be.

Alternatives considered: The library's own layout composables measured by the consumer, fixed or catalog-declared sizes for app components, and a tagged `ScreenContent` that kept a component list. Contract version 2 was also turned down.

Details: [Server-rendered content (#194)](design/R20-server-rendered-content.md#server-rendered-content-194).

### The principle I gate

Decision: The design passes the principle I gate: the producer owns arrangement and runs the composable logic, and a screen with no app component renders with an empty catalog. The consumer only places nodes at the boxes it is given, and the one behaviour it runs is the local switcher.

Why: Nothing may make the app's catalog the only content or give the consumer a layout decision.

Details: [The principle I gate](design/R20-server-rendered-content.md#the-principle-i-gate).

### Impact on T048, spec 001's tasks and the feature order

Decision: T048's remaining bridge work does not change, since only the body of `ConsumerComponent` changes, inside `producer`. R18's `PlacedNode`, `ScreenApplier` and `PlacedNodeContent` are replaced, and `tasks.md` gained new tasks and edits for this design.

Why: Bridges call `ConsumerComponent` with the same parameters.

Details: [Impact on T048, spec 001's tasks and the feature order](design/R20-server-rendered-content.md#impact-on-t048-spec-001s-tasks-and-the-feature-order).

### Owner decisions of the second round

Decision: The owner settled that Roboto is bundled as the default font, app fonts travel in their own pinned bundle, and the switcher is accepted. A font version change is sent with `FontVersionChanged`, the device sends its sp to dp curve, and the compiler plugin rewrites `BasicText` so the producer can convert text sizes.

Why: Android 14 and later scale text non-linearly, and a scene `Density` with the curve does not reach layout. No public way was found to remap the default font.

Details: [Owner decisions of the second round](design/R20-server-rendered-content.md#owner-decisions-of-the-second-round).

### Scenes and threads

Decision: The producer runs every scene of a process on one scene thread, guarded by a process lock, with a watchdog that reports a task that holds the thread too long. The owner accepted this on 2026-12-21 (ADR 0021). The watchdog is not built yet (#486). Scale beyond one core comes from running more producer processes.

Why: Compose UI keeps process-wide state with no lock, so scenes built on several threads at once corrupt it.

Alternatives considered: A lock with scenes on each session's thread, a thread pool behind one lock, class loader lanes, warming the cache with no lock, and composing on a producer-owned recomposer, which public API does not allow.

Details: [Scenes and threads](design/R20-scenes-and-threads.md#scenes-and-threads).

### A state written while a composition is open (#414)

Decision: The producer tracks objects written during a scene step and applies a no-op write after the step, so Compose composes that screen again. After a composition step it does so for each object read after its write, and after a layout step for every object another thread wrote, with no read check. This replaces the owner's first choice of comparing snapshot ids, a change the text marks for the owner to confirm.

Why: Compose drops a change to a state that no composition has read yet, and a snapshot id does not say which objects changed.

Alternatives considered: Bumping a root state or `key()`, internal invalidate calls, sending notifications only between steps, and touching every written object in every step with no read check.

Details: [A state written while a composition is open (#414)](design/R20-scenes-and-threads.md#a-state-written-while-a-composition-is-open-414).

### Text gate (T123)

Decision: The text gate that compared server text sizes with recorded device sizes was dropped: its device half was built, and the producer half and the comparison never were. The owner first chose device measuring instead, and server text is now measured by the layoutlib text engine, with a replay test and device tests.

Why: The first run, desktop Skia against the device's recorded rows, missed the gate's rule in 10 of 60 texts.

Details: [Text gate (T123)](design/T123-text-gate.md#text-gate-t123).

### Text measured on the device (#194)

Decision: Having the device measure server text and report sizes is only fallback D and is not to be built unless the owner chooses it; only its slice M0 was approved and built. It was replaced by measuring on the producer with layoutlib's text classes (L2b); its ellipsis fix still holds.

Why: The owner chose L2b, which gets Android's text sizes on the server.

Details: [Text measured on the device (#194)](design/R20-text-measured-on-the-device.md#text-measured-on-the-device-194).

### Text laid out by layoutlib (#194)

Decision: Running the whole scene in layoutlib (L1) is a recorded alternative and is not built. The owner chose L2b, the desktop scene with text from layoutlib, which replaced the earlier L2; the ellipsis line limit fix holds in every design.

Why: On the reference Linux laptop, desktop Compose laid out without drawing built and updated screens much faster than layoutlib.

Alternatives considered: L1, L2 and the device-measured design D.

Details: [Text laid out by layoutlib (#194)](design/R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194).

### An engine of our own on Compose foundation (#194)

Decision: Do not build our own rendering engine or Android text stack: keep desktop Compose behind an internal compat seam with a layout-only scene, and take text measurements from layoutlib's framework text classes (L2b). The later L2b-3 design replaced the plan to keep `BasicText` laid out by Skia inside a measure hook.

Why: A host of our own for foundation would mean forking Compose UI. L2b reuses Android's text code and, on Linux, updates and builds screens faster than L1.

Alternatives considered: Our own `Paragraph` on Skia, Minikin through JNI and text layout written from scratch were turned down. L1 stays an alternative and device measuring the fallback.

Details: [An engine of our own on Compose foundation (#194)](design/R20-text-engine-on-foundation.md#an-engine-of-our-own-on-compose-foundation-194).

### L2b-3, server text measured by the layoutlib engine (#194)

Decision: The producer measures server text with layoutlib, through the `TextEngine` of `producer-text-layoutlib`, and unpacks the layoutlib runtime from the server's classpath, so it starts only on Linux x86-64 and macOS arm64. A server-screen text with `onTextLayout` is refused for now (ADR 0038), which replaced the owner's first decision to support it.

Why: Desktop Skia and Android measure text differently, so the title "Sample home" got a box 1 px too narrow and "home" was cut off on the tablet. For `onTextLayout`, no public API can build a result with the engine's numbers, and the owner ruled out reflection.

Alternatives considered: Keeping `BasicText` inside a `Layout` that forces the engine's size, and finding the engine with `ServiceLoader`, were rejected. For `onTextLayout`, a reflection wrapper was rejected, and a reflection-free registry swap was not built because it made some other text builds in the process fail.

Details: [L2b-3, server text measured by the layoutlib engine](design/R20-text-engine-l2b-3.md#l2b-3-server-text-measured-by-the-layoutlib-engine-194).

### Waking and fonts for live sessions (#241, #242)

Decision: A live session renders only when its own screen signals a change: its recomposer, its scene's layout or draw, a semantics change, or a state its last read used. Each screen scene has its own font resolver ([ADR 0043](../../docs/adr/0043-each-screen-scene-has-its-own-font-resolver.md)), which replaced one resolver for all sessions, and L2b-3 later replaced the planned `AnnotatedString` node for `String` text.

Why: One change rendered every session, and a screen could miss a change it read while placing, in semantics or in the reader. One shared resolver let a session measure with a font that another session had loaded, on Linux.

Alternatives considered: Waking on `onLayoutChange`, and a process-wide apply observer that filters by what each scene read, were rejected.

Details: [Waking and fonts for live sessions](design/R20-waking-and-fonts.md#waking-and-fonts-for-live-sessions-241-242).

### T124 part B, the switch-over (#194)

Decision: `ProducerMessage.Screen` carries the positioned `ScreenDocument`, `SsrScreen` draws it with `DrawnDocument`, missing bindings are keyed by node id, and `ScreenContent` is deleted. The session wiring moved to T051, and the rule that a pending document is never shown was later changed to let a confirmed one be shown.

Why: This removes the last path by which the consumer arranged content on its own. The session wiring could not be part of this task because the producer had no session yet.

Details: [T124 part B, the switch-over](design/T124-switch-over.md#t124-part-b-the-switch-over-194).

### T125, app components as holes (#194)

Decision: `ConsumerComponent` is a hole in the producer's layout: the device measures each app component under the producer's constraints, reports it, and the producer places it. A pending document is now shown once the device confirms it, and a layout that asks for a component's intrinsic size is refused, with that mark decided after the whole render instead of inside a measure.

Why: A reported size holds only under the constraints it was measured with, so using it as an intrinsic size can lock a layout at a wrong size. Deciding the mark inside a measure depended on how often and in what order Compose measured the hole.

Alternatives considered: Showing an update at once in the old box, ignoring every report for an older revision, and composing slot content only once its space is reported were rejected. Reporting intrinsic sizes from the device is left to #280.

Details: [T125, app components as holes](design/T125-app-components.md#t125-app-components-as-holes-194).

### One frame in flight and a confirmed show (#344, #346)

Decision: The consumer handles one `Screen` at a time and acknowledges it with `ScreenApplied`, and the producer keeps at most one frame of the open screen unacknowledged and renders only when it may send. The consumer shows a pending document once it is confirmed, and the producer then sends no second document.

Why: Without the window, a 1,000-row screen with fast updates ran the phone out of memory in three runs of three. An update that changed no size also cost a round trip and a second full document.

Alternatives considered: Limits on the transport's queues, a timeout that sends without an acknowledgement, a larger window and a producer that guesses sizes were among those rejected.

Details: [One frame in flight and a confirmed show](design/R20-one-frame-in-flight.md#one-frame-in-flight-and-a-confirmed-show-344-346).

#### Measuring a pending document when it arrives (#346)

Decision: The consumer composes and measures a pending document when it arrives, lets the effects of the measured components start, and shows it at once when the measurement confirms it.

Why: A pending document took three frames on the Moto G6, 56 ms from apply to draw at the median. This path takes one frame for most updates: 115 of 119 on the Moto G6, 24.9 ms at the median ([measurements.md](measurements.md#pending-document-measured-on-arrival-moto-g6-346)).

Alternatives considered: Deciding with two `yield()` calls or fewer, putting the new document straight into the live screen, composing both copies in one frame, and skipping the measure when nothing changed.

Details: [Measuring a pending document when it arrives (#346)](design/R20-measuring-on-arrival.md#measuring-a-pending-document-when-it-arrives-346).

#### Reconciling and working by change (#343)

Decision: The consumer reconciles each received document against the held one off the main thread, so unchanged subtrees stay the held objects, and main-thread work per document touches only changed, left, asked and unsettled ids. One unsettled set per screen replaced the set each collector kept, and ownership and placement read only the draw path.

Why: A per-document step must not walk the whole document on the main thread, and a size difference must be sent again for each revision until the node matches.

Details: [Reconciling and working by change (#343)](design/R20-working-by-change.md#reconciling-and-working-by-change-343).

##### T149 (#459): the confirmed form is prepared off the main thread

Decision: The reconciler builds the confirmed form in the decoding context, only for a pending `Screen` with asked components, and `PendingDocument` holds it until `confirm` publishes it. This replaced building it on the main thread inside `SessionDocuments.confirm`.

Why: That build walked the whole tree on the main thread, took up to 41.85 ms in the captured spans on `nodes-1000`, and broke [invariant 12](design/R20-working-by-change.md#invariants-continued).

Details: [T149 (#459): the confirmed form is prepared off the main thread](design/R20-working-by-change.md#t149-459-the-confirmed-form-is-prepared-off-the-main-thread).

#### Placing only near the viewport (T141, #343)

Decision: A child of a `Scroll` is placed only while its box is within one viewport of the visible part, and every child is still composed and measured (ADR 0041). A scroll inside the slot of an app component still places every child.

Why: Each update of a 1,000-row screen held the Moto G6 main thread about 1.5 s while the consumer composed, measured, placed and drew all 2,001 children, and a probe showed that accessibility services already get only the rows on screen.

Alternatives considered: A lazy layout was rejected because it disposes app components, and fixed composed groups because an insert shifts later children into other groups. Layers for far children, extra collection semantics and drawing only near children were also rejected.

Details: [Placing only near the viewport (T141, #343)](design/T141-placing-near-the-viewport.md#placing-only-near-the-viewport-t141-343).

#### Stable layout when nothing moves (T150, #343)

Decision: `PlacedNodes` keeps one remembered measure policy that reads two geometry states, one while measuring and one while placing. The screen root becomes a `Modifier.Node` that only places again for a new revision, and `completingOnDraw` stays new per revision.

Why: A new measure lambda and layout modifier on each revision measured 2,000 children again when nothing moved, while the per-revision draw is what lets every revision be acknowledged.

Alternatives considered: A policy remembered under a geometry key, or each child carrying its box as parent data, would measure all children again on a mere move.

Details: [Stable layout when nothing moves (T150, #343)](design/T150-stable-layout.md#stable-layout-when-nothing-moves-t150-343).

#### A short child loop (T152, #343)

Decision: `PlacedLayout` keeps one snapshot state per child, and the keyed child loop runs only when an id is added, removed or moved, or the drawing changes.

Why: One text change on a 1,000-row screen walked all 2,001 children, and every child must stay in its parent's key group to keep its state.

Alternatives considered: Chunks anchored on ids or keyed by position can lose row state, a lazy layout disposes app components, and waiting for `ScreenPatch` would not remove the loop.

Details: [A short child loop (T152, #343)](design/T152-short-child-loop.md#a-short-child-loop-t152-343).

#### Pooled layers for scroll rows (T151, #343)

Decision: The outermost scroll of a screen draws each near row in a layer of its own, taken from a pool of at most 480 layers. A row keeps its layer while it is near, and a layer changes rows only in a placement pass. Nested scrolls and slots get no row layers.

Why: Without them, one changed row made the scroll record every near row again. With one layer per row and no pool, Compose UI 1.13.0 kept a layer for every row ever shown, and memory failed its limit on the Moto G6.

Alternatives considered: One pool for the whole screen, layers only on changed rows, one layer per group of rows, and clearing the Compose field by reflection.

Details: [Pooled layers for scroll rows (T151, #343)](design/T151-pooled-row-layers.md#pooled-layers-for-scroll-rows-t151-343).

#### Drawing interface for the child lambda (#444)

Decision: An internal `NodeDrawing` interface replaces the composable lambda that draws each child, in both the document and slot render paths.

Why: Compose tracked the lambda and searched its list of callers once per row, so the cost of an update grew with the square of the row count.

Details: [Drawing interface for the child lambda (#444)](design/R20-child-lambda-drawing.md#drawing-interface-for-the-child-lambda-444).

### Sending only what changed (T143, T144, #345)

Decision: An update will be a `ScreenPatch` from the last revision the device answered with `shown = true`, or a whole `Screen` when there is no such revision, when a patch would write more than half of the nodes, or when it breaks a size limit. A device that cannot use a patch answers `PatchNotApplied` and gets the whole `Screen`. Not built.

Why: Decoding a whole 1,000-row screen took 225.7 ms at the median on the Moto G6, over the 50 ms of SC-020.

Alternatives considered: A binary codec or compression with whole screens, changed rows as whole subtrees, a hash of the document and a patch from a revision that was not shown were among those rejected.

Details: [Sending only what changed (#345, T143 and T144)](design/R20-sending-only-what-changed.md#sending-only-what-changed-345-t143-and-t144).

### Probes

The numbers P1, P2 and so on name probes, which are throwaway experiments, source reads and measurement runs that check what the design assumes, each recorded with what was run or read.

Details: [Probes](design/R20-probes.md#probes).

### Device checkpoint for story 1 (T148, #374)

Story 1 (T148) was accepted on the landed revision `0b5e3750` on a Pixel 7 Pro, with layout, scroll, server update and a TalkBack walk passing. This replaced the first checkpoint on `399508eb`, which was not accepted because Section 20 was cut off and no accessibility navigation was recorded ([device check](measurements.md#t148-result-on-the-landed-revision)).

### #340 slice 1 device verification (PR #453)

The #340 slice 1 viewport checks passed on the first head, where the full device suite was still NO-GO on four baseline failures, and they passed again after the viewport and retry repairs, last with a GO on the Moto G5 for parent `8bb40aa` and child `38df324` ([device check](measurements.md#340-slice-1-device-verification-pr-453)).

### #340 slice 1 first-open viewport repair (PR #453)

Decision: The first open of a screen now waits for, or opens with, the real space when the host is sized by `IntrinsicSize`, when a lookahead pass plans a size the real pass does not give, and when a new screen replaces a collapsed one. The repair follows the design in plan.md, with the loading size the owner approved.

Why: A review of PR #453 reproduced all three cases as wrong: no connection at all, an open at 400 dp while the real height was 0, and an open at the old 200 dp.

Details: [#340 slice 1 first-open viewport repair](design/R20-first-open-viewport.md#340-slice-1-first-open-viewport-repair-pr-453).

### Guardrails proposed for the rules

Decision: Rule 14 of the architecture rules says the core is server-side rendering: the producer arranges every screen and the consumer places each node where it was put. The owner approved this wording and it was applied, with a `Column` and `Row` check that leaves out the problem message. ADR 0041 later changed the rule: a child of a scroll is now placed only near the viewport, except in a scroll inside the slot of an app component.

Why: The old rule still allowed the top-to-bottom fallback and named `ScreenContent`.

Details: [Guardrails proposed for the rules](design/R20-server-rendered-content.md#guardrails-proposed-for-the-rules).

## R21. Immutable collections for UI inputs (#294)

Decision: Every composable parameter and UI state in `producer` and `consumer`, the core types they read, and `ConsumerComponent` with its generated calls move to immutable collections. This is a breaking change that the owner chose in full (ADR 0033).

Details: [Immutable collections for UI inputs (#294)](design/R21-immutable-collections.md#immutable-collections-for-ui-inputs-294).

### What changes

Decision: The listed collections in `core`, `producer` and `consumer` become `ImmutableList` or `ImmutableMap`, and signatures never show a `Persistent*` type. Overrides of Compose interfaces, `ScaledBasicText.inlineContent`, types no composable takes or holds, and the `*ListValue` helper inputs stay plain.

Why: `ScaledBasicText` keeps `BasicText`'s `Map` because the compiler plugin rewrites each `BasicText` call into it with the same arguments.

Details: [What changes](design/R21-immutable-collections.md#what-changes).

### The dependency

Decision: Add `kotlinx-collections-immutable` 0.5.2 as `api` and pin `compose-runtime-annotation` to the AndroidX runtime that Compose Multiplatform resolves, with a Dependabot ignore. Maps must keep insertion order, so hash map factories are not used.

Why: Public signatures show the library, a newer annotation pin would silently raise the runtime, and map order is on the wire.

Details: [The dependency](design/R21-immutable-collections.md#the-dependency).

### Serialization

Decision: Two internal serializers that delegate to the list and map serializers are applied with `@file:UseSerializers`, so the wire format does not change.

Why: The file-level form also covers nested type arguments, which a property-level annotation does not.

Alternatives considered: A contextual serializer fails at run time if a registration is missing, and a surrogate would be a second set of wire classes.

Details: [Serialization](design/R21-immutable-collections.md#serialization).

### The compiler plugin

Decision: The generated bridge body builds its maps with `persistentMapOf`, and `ParameterKindMapper` accepts `ImmutableList<T>` wherever it accepts `List<T>`.

Why: `ConsumerComponent` takes `ImmutableMap`, and the maps must keep parameter order.

Details: [The compiler plugin](design/R21-immutable-collections.md#the-compiler-plugin).

### Public API

Decision: `ConsumerComponent` takes `ImmutableMap`s, `list` and `listOrNull` return `ImmutableList<DataValue>`, and bridge list parameters are `ImmutableList`. ADR 0033 records the library choice, its Alpha exception and the `@Immutable` mark in core.

Details: [Public API](design/R21-immutable-collections.md#public-api).

### Slices and order

Decision: The work lands in six tests-first slices: dependency and serializers, producer API and plugin, core document types, core messages and producer state, consumer composables, and last a `verifyComposeStability` gate.

Why: The order avoids editing files while T125 slices 5, 7 and 10 part B are open, and the core slices never land while slices 6 and 11 are open.

Details: [Slices and order](design/R21-immutable-collections.md#slices-and-order).

### Rule text

Decision: The owner approved rule 8 of `.ai/rules/ui-compose.md`: composable parameters and UI state use immutable collections, with exceptions for Compose interface overrides and `ScaledBasicText`. Its checks are a `git grep` over core and `verifyComposeStability`, which R21 slice F has still to add.

Details: [Rule text](design/R21-immutable-collections.md#rule-text).

## R22. The producer, its builder and the session (T051, #55)

Decision: `Producer { }` builds an immutable screen registry, and one coroutine per connection owns all session state and is the only sender (ADR 0032). Two later changes replaced parts of it: the observer became `Producer.events` (ADR 0034), and the caller now closes the connection while `serve` propagates transport failures (ADR 0035).

Alternatives considered: Reader and writer coroutines sharing state under a lock, or a session on the scene thread or the caller's dispatcher, were rejected. Also rejected were replacing a screen before the old one closes, adding limits and observer members slice by slice, and loading font bundles in T051.

Details: [The producer, its builder and the session (T051, #55)](design/T051-producer-and-session.md#the-producer-its-builder-and-the-session-t051-55).
