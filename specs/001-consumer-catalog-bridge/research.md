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

The real plugin creates a declaration only when the code of the module names it. [R16](#named-bridges-in-the-real-plugin) has how and what proves it.

Alternatives considered: a source generator that writes Kotlin files. Turned down by the owner: the compiler creates the definitions.

## R2. The order of the two compiler plugins is a correctness matter

Decision: the bridge plugin's IR step must run before the Compose compiler's. The build-tool plugins pass `-Xcompiler-plugin-order=<bridge>><compose>` themselves, and the bridge plugin keeps a guard that stops the build with a clear message if it runs second.

Checked by experiment:

- With the right order it works. With the wrong order and no guard, the build passes and the program fails at run time with `NoClassDefFoundError: androidx/compose/runtime/internal/ComposableFunction0`. That is a silent miscompile.
- The order flag controls this in Gradle, both ways.
- The guard turns the wrong order into a compile error.
- The compile-testing library hides every plugin behind one ID, so the flag cannot be tested there. Only list order counts in those tests.

Checked in the Kotlin toolchain probe (T030, run on 2026-11-16 with Kotlin toolchain 0.14.0 and Kotlin 2.4.21; the setup and `<probe>` are explained in [R5](#the-kotlin-toolchain-probe-t030)):

- The toolchain has no setting for plugin order. Its documentation page on compiler plugins and the output of `<probe> show settings` list none.
- The toolchain builds the compiler arguments itself. For the `app` module (`mode=producer`), the run's `build/logs/<run>/debug.log` has a `Kotlin compiler args:` line. This one is from the run `amper_2026-11-16_18-51-37_90046-53686_build`. These are the plugin parts of it, with long paths shortened:

```
-Xplugin=<cache>/kotlin-compose-compiler-plugin-embeddable-2.4.21.jar,~/.m2/repository/dev/tonholo/ssrcompose/compiler-plugin/unspecified/compiler-plugin-unspecified.jar,~/.m2/repository/dev/tonholo/ssrcompose/catalog-model/unspecified/catalog-model-unspecified.jar,<stdlib, annotations and serialization-json jars>,~/.m2/repository/dev/tonholo/ssrcompose/core-jvm/unspecified/core-jvm-unspecified.jar,<serialization-core and coroutines jars>
-P plugin:androidx.compose.compiler.plugins.kotlin:generateFunctionKeyMetaAnnotations=true,plugin:androidx.compose.compiler.plugins.kotlin:sourceInformation=true,plugin:dev.tonholo.ssrcompose:mode=producer
-Xcompiler-plugin-order=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin
-verbose
```

- In that one `-Xplugin=` argument the Compose compiler is first and this plugin is second. The module's `freeCompilerArgs` come after the plugin arguments, so a flag written there reaches the compiler as written. The module file of `app` in [R5](#the-kotlin-toolchain-probe-t030) passes the order flag that way.
- The compiler reads the flag and knows both plugin ids. With the flag twice, once each way, the build fails:

```
$ <probe> build
ERROR: Compiler plugin 'androidx.compose.compiler.plugins.kotlin' is part of an constraint cycle: PluginOrderConstraint(before=dev.tonholo.ssrcompose, after=androidx.compose.compiler.plugins.kotlin, rawArgument=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin), PluginOrderConstraint(before=androidx.compose.compiler.plugins.kotlin, after=dev.tonholo.ssrcompose, rawArgument=androidx.compose.compiler.plugins.kotlin>dev.tonholo.ssrcompose)

ERROR: Task ':app:compileJvm' failed: Kotlin compilation failed with 1 errors (see above)
```

- The same flag with an id that no plugin has, `no.such.plugin>androidx.compose.compiler.plugins.kotlin`, builds without a message. A misspelled plugin id in the flag is not caught, so the flag text needs its own check.
- The Android library module passes the same flag with `mode: consumer`, and the toolchain gives it the same kind of `-Xplugin=`, `-P` and order arguments.

Checked by T025 on 2026-11-16:

- With the Compose registrar listed before the bridge registrar and no guard, the compile test failed because the build exited with `OK`. That is the silent miscompile again.
- The guard reports the problem through the compiler's diagnostic reporter (`pluginContext.diagnosticReporter`) with a diagnostic that the plugin owns, so it is a normal compile error and not an internal error with a stack trace. The plugin id comes from the generated constant. T029 reworded the opening from `The bridge plugin` so the shared guard covers consumer renderers too: `The SSR Compose compiler plugin 'dev.tonholo.ssrcompose' must run before the Compose compiler plugin. Pass -Xcompiler-plugin-order=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin`
- The guard fires when a created function already has a `$composer` parameter, which only happens when the Compose compiler ran first.
- In a real Gradle compile of the producer's test sources, `-Xcompiler-plugin-order=<bridge>><compose>` passes and `-Xcompiler-plugin-order=<compose>><bridge>` fails with the message above, so the flag is honored both ways. With no flag the same compile also passed, as in the spike. That is the order of the plugin classpath, so it is not proof.
- The flag was added with `compilerOptions.freeCompilerArgs` in the producer's `build.gradle.kts`.

Checked in the Kotlin toolchain probe with the IR step (T030 follow-up, run on 2026-12-19 on Linux from base commit `683103dd2eb2d71dda4dc09155c0a7ba9a1a0b0b`). This rerun is separate from the 2026-11-16 probe above (which used Kotlin 2.4.21, Compose 1.12.1 and `unspecified` artifacts).

Pinned versions and checksums for the 2026-12-19 rerun:

- Wrapper script `samples/toolchain-probe/kotlin`: SHA-256 `855436c4b4222f57c561e7bfe2f7f223bd72710d0f52a101883434ecbf05b089`
- Toolchain distribution in wrapper: `kotlin_cli_version=0.14.0`, `kotlin_cli_sha256=69112cebc1fdb14c92a213244182d0834896e71b3d9411b8e8c18540da2884a6`
- Bootstrapped runtime JRE: `25.38.109`; compile JDK downloaded by toolchain: `25.0.5.1+2`
- Kotlin compiler: `2.5.0`
- Compose compiler plugin artifact: `org.jetbrains.kotlin:kotlin-compose-compiler-plugin-embeddable:2.5.0`
- Compose Multiplatform on `app`: `1.13.0` (toolchain default `1.12.1` was overridden with a warning because `foundation:1.13.0` was added)
- Compose resources dependency observed in debug logs: `org.jetbrains.compose.components:components-resources-desktop:1.12.1` on `app`, and `components-resources-android:1.12.1` on `android-lib`
- Compose runtime on `android-lib`: `1.12.1` (toolchain default)
- Project artifacts: `0.1.0-SNAPSHOT`

Reproducing the disposable Maven local repository and probe from `683103dd`:

1. Create `<disposable-m2>` (for example `.crew/33-toolchain-order/m2`) and publish the required modules directly to it without modifying global `~/.m2`:

```
./gradlew -Dmaven.repo.local="<disposable-m2>" :core:publishToMavenLocal :catalog-model:publishToMavenLocal :compiler-plugin:publishToMavenLocal :producer:publishToMavenLocal :producer-text-layoutlib:publishToMavenLocal --configuration-cache
```

Observed Gradle result: `BUILD SUCCESSFUL in 2s` (`69 actionable tasks: 57 executed, 12 from cache`).

2. Copy `samples/toolchain-probe/` to a disposable directory `<probe>`. Fresh publication into `<disposable-m2>` is the primary recipe. As a setup observation, when duplicating an existing disposable Maven repo in a separate reviewer workspace, `cp -a` worked while plain `cp -r` failed checksum resolution for one copy (no cause claimed).

3. In `<probe>/app/src/main.kt`, call `BasicText(text = "toolchain probe")` inside `@ProducerComposable @Composable fun Greeting()` so `TextRewriteIrExtension` runs (`compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer/text/TextCallRewriter.kt`):

```kotlin
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.annotation.ProducerComposable

@ProducerComposable
@Composable
fun Greeting() {
    BasicText(text = "toolchain probe")
}

fun main() {
    println("toolchain probe")
}
```

4. Start `<probe>/app/module.yaml` with `producer:0.1.0-SNAPSHOT` and `foundation:1.13.0` added, and the reversed order flag:

```yaml
product: jvm/app

repositories:
  - mavenLocal

dependencies:
  - dev.tonholo.ssrcompose:core:0.1.0-SNAPSHOT
  - dev.tonholo.ssrcompose:producer:0.1.0-SNAPSHOT
  - org.jetbrains.compose.foundation:foundation:1.13.0

settings:
  kotlin:
    version: 2.5.0
    freeCompilerArgs:
      - -Xcompiler-plugin-order=androidx.compose.compiler.plugins.kotlin>dev.tonholo.ssrcompose
    compilerPlugins:
      - id: dev.tonholo.ssrcompose
        dependency: dev.tonholo.ssrcompose:compiler-plugin:0.1.0-SNAPSHOT
        options:
          mode: producer
  compose:
    enabled: true
```

5. Run each case using the same `<disposable-m2>` override for the toolchain via `KOTLIN_CLI_JAVA_OPTIONS`. In Kotlin CLI `0.14.0`, `--project-dir="<probe>"` must follow `build`; placing it before `build` fails with `Error: no such option --project-dir.`.

```
env KOTLIN_CLI_BOOTSTRAP_CACHE_DIR="<probe>/build/kotlin-cli" \
  KOTLIN_CLI_JAVA_OPTIONS="-Dmaven.repo.local=<disposable-m2>" \
  "<probe>/kotlin" --shared-cache-dir="<probe>/build/shared-cache" \
  build -m app --project-dir="<probe>"
```

Changes between cases in `<probe>/app/module.yaml`:

- Reversed order (control): keep `freeCompilerArgs: [-Xcompiler-plugin-order=androidx.compose.compiler.plugins.kotlin>dev.tonholo.ssrcompose]`.
- Intended order: change `freeCompilerArgs` to `-Xcompiler-plugin-order=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin`.
- Default order (`kotlin` before `compose`): delete the `freeCompilerArgs` block and clear `<probe>/build/artifacts/CompiledJvmArtifact/appjvm/kotlin-output` before running.
- Default order (`compose` before `kotlin`): with `freeCompilerArgs` still removed, move the `compose:` block above `kotlin:` under `settings:` to check whether YAML key order changes the outcome.
- Android library (`android-lib`, `mode: consumer`): leave the checked-in `samples/toolchain-probe/android-lib/module.yaml` and `samples/toolchain-probe/android-lib/src/Greeting.kt` as-is (no edits) and run with the same wrapper, caches, and `<disposable-m2>` override:

```
env KOTLIN_CLI_BOOTSTRAP_CACHE_DIR="<probe>/build/kotlin-cli" \
  KOTLIN_CLI_JAVA_OPTIONS="-Dmaven.repo.local=<disposable-m2>" \
  "<probe>/kotlin" --shared-cache-dir="<probe>/build/shared-cache" \
  build -m android-lib --project-dir="<probe>"
```

  Android SDK prerequisite: platform `android-37.0` (`<android-sdk>/platforms/android-37.0/android.jar`) available via `ANDROID_HOME` or `ANDROID_SDK_ROOT` (the worker Linux log `05-android-lib/debug.log` showed `android-37.0/android.jar`). Unlike the 2026-11-16 macOS run (Kotlin `2.4.21`, `unspecified` artifacts via `publish-probe.init.gradle.kts` in global `~/.m2`), this 2026-12-19 Linux run used Kotlin `2.5.0` and `0.1.0-SNAPSHOT` artifacts published directly by `PublishingConventionPlugin` into `<disposable-m2>`. Because `android-lib` runs with `mode: consumer`, it does not register `TextRewriteIrExtension`, so this build checks compilation only and not IR plugin ordering.

Observed results and evidence provenance:

- Worker run (2026-12-19): saved logs under `.crew/33-toolchain-order/logs/` (`01-reversed/debug.log` through `05-android-lib/debug.log`), plus `javap` output from the intended-order build.
- First independent review (`ctx_c916d6057ec6`): reran only the explicit intended-order and reversed-order `app` cases; assessed the other cases from the saved worker debug logs.
- Second independent review (`ctx_a6717d21c02a`): rebuilt the documented artifact inputs into a disposable Maven repository and reran all four `app` cases plus `android-lib` (exit 0).

In the table below, `PLUGIN_ORDER` refers to the diagnostic factory name `PluginOrderDiagnostics.PLUGIN_ORDER` in `compiler-plugin` source; it is not printed literally in the error line.

| Case | `freeCompilerArgs` | `settings` key order | `-Xplugin=` order | Exit | Verification source | Observed result |
|---|---|---|---|---|---|---|
| Reversed order (control) | `androidx.compose.compiler.plugins.kotlin>dev.tonholo.ssrcompose` | `kotlin`, then `compose` | Compose first, `compiler-plugin` second | 1 | Worker (`01-reversed/debug.log`), reviewer `ctx_c916d6057ec6`, reviewer `ctx_a6717d21c02a` | Failed in `:app:compileJvm` with the `PLUGIN_ORDER` message below |
| Intended order | `dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin` | `kotlin`, then `compose` | Compose first, `compiler-plugin` second | 0 | Worker (`02-intended/debug.log`), reviewer `ctx_c916d6057ec6`, reviewer `ctx_a6717d21c02a` | Built cleanly; `javap -c -p MainKt.class` shows `ScaledBasicText-RWo7tUw` |
| Default order (no flag) | none | `kotlin`, then `compose` | Compose first, `compiler-plugin` second | 1 | Worker (`03-default/debug.log`) and reviewer `ctx_a6717d21c02a` | Failed in `:app:compileJvm` with the `PLUGIN_ORDER` message below |
| Default order (compose key first) | none | `compose`, then `kotlin` | Compose first, `compiler-plugin` second | 1 | Worker (`04-default-compose-first/debug.log`) and reviewer `ctx_a6717d21c02a` | Failed in `:app:compileJvm` with the `PLUGIN_ORDER` message below; YAML key order did not change the outcome |
| `android-lib` (`mode: consumer`) | `dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin` | `kotlin`, then `compose` | Compose first, `compiler-plugin` second | 0 | Worker (`05-android-lib/debug.log`) and reviewer `ctx_a6717d21c02a` | `Compilation successful for 'android-lib' [android]`; worker built `build/tasks/_android-lib_aarAndroidDebug/android-lib-jvm.aar` (2183 bytes) with `SsrPluginOptions(mode=Consumer, ...)` |

Concise receipts:

- Reversed order, default order, and compose-first default order all emitted the `PluginOrderDiagnostics.PLUGIN_ORDER` message:

```
ERROR: The SSR Compose compiler plugin 'dev.tonholo.ssrcompose' must run before the Compose compiler plugin. Pass -Xcompiler-plugin-order=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin
ERROR: Task ':app:compileJvm' failed: Kotlin compilation failed with 1 errors (see above)
```

- Intended order bytecode check (`javap -c -p <probe>/build/artifacts/CompiledJvmArtifact/appjvm/kotlin-output/MainKt.class`):

```
68: invokestatic  #55                 // Method dev/tonholo/ssrcompose/producer/ScaledBasicTextKt."ScaledBasicText-RWo7tUw":(Ljava/lang/String;Landroidx/compose/ui/Modifier;Landroidx/compose/ui/text/TextStyle;Lkotlin/jvm/functions/Function1;IZIILandroidx/compose/ui/graphics/ColorProducer;Landroidx/compose/foundation/text/TextAutoSize;Landroidx/compose/runtime/Composer;II)V
```

- In all five worker debug logs, the `-Xplugin=` compiler argument listed `kotlin-compose-compiler-plugin-embeddable-2.5.0.jar` before `compiler-plugin-0.1.0-SNAPSHOT.jar`. In both default-order logs, no `-Xcompiler-plugin-order=` flag appeared on the compiler command line (only inside the error message text). No Android IR-order subprocess trace was checked (consumer mode does not register `TextRewriteIrExtension`).
- So on Kotlin toolchain `0.14.0` with Kotlin `2.5.0`, in the JVM app producer-mode probe only, omitting `-Xcompiler-plugin-order` fails with the `PLUGIN_ORDER` diagnostic message, reversing the flag fails with that message, and passing `-Xcompiler-plugin-order=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin` passes and rewrites `BasicText` to `ScaledBasicText`. The checked-in Android consumer-mode fixture (`android-lib`) compiled successfully with the intended flag present, and it did not exercise producer IR ordering. The omitted and reversed cases were not run on it.

Not checked: adding the flag from a `KotlinCompilerPluginSupportPlugin` (T025 passed it from a plain `build.gradle.kts`), and that the Android Gradle Plugin keeps it. Also not checked: that the toolchain plugin of T101 can add the flag itself (see [Open risk for T101](#open-risk-for-t101) in R5), an Android IR-order subprocess trace, and the internal Kotlin toolchain source code that builds the `-Xplugin=` list.

## R3. A real enum for a choice list needs a workaround

Decision: a choice list becomes a real `enum class`, as the owner's example shows. The typed FIR API cannot create enum entries, so the plugin adds them through compiler internals. The result has the same bytecode shape as a hand-written enum, and `entries`, `valueOf` and an exhaustive `when` all work.

Checked: all of the above, in the command line compiler and Gradle.

Risk: the workaround uses an unchecked cast and writes into the class's declaration list. It is the part most likely to break in the IDE or in a new Kotlin version. Not checked: any IDE behaviour.

Fallback if it breaks: a class with one constant per choice, created with the typed API. It loses the exhaustive `when` on the server, which a server screen rarely needs, since it gives choices and does not receive them.

## R4. Fragments per source file, one part per module, one manifest per catalog

Decision: on the app side, the compiler plugin writes one small fragment file per source file that has marked composables. A cacheable step in each module, `ssrCatalogPart`, merges that module's fragments into the module's part. A step in the module that sets the catalog version, `ssrCatalogBundle`, collects the parts of the modules it depends on, checks across parts that every component name is unique and that a choice list used by two parts is the same in both, and writes the manifest with each part's fingerprint. Duplicate names inside a module are caught when the part is made, and across modules when the bundle is made, naming both places.

A part's name comes from the module's path (`:feature:home` gives `feature-home`, and the root module gives `root`; the full rule is in [contracts/catalog-bundle.md](contracts/catalog-bundle.md)) and can be set by the developer. Two modules whose parts would get the same name fail the bundle step.

Checked by experiment, for one module:

- A FIR checker finds `@ConsumerComposable` functions and reads every parameter kind the spec lists, including slots with arguments and callbacks with data. With the Compose compiler present, FIR shows a slot as a composable function type, and a plain lambda as a function type.
- An unsupported parameter fails the build at the parameter's line and column, with the composable, the parameter and the reason. A marked function that is not `@Composable` also fails.
- A modifier parameter is left out.
- Under incremental compilation the plugin sees only the recompiled files, and one build can run several rounds. A catalog written directly by the plugin loses components.
- With fragments plus a merge, the merged result after incremental builds is byte for byte the same as after a clean build. Removing the annotation deletes the fragment. A renamed or deleted file leaves an old fragment that the merge ignores because its source is gone.
- Two clean builds give identical bytes.
- The compiler catches a duplicate name only on a full build. The merge catches it always and names both.

Checked by experiment (T027, `KmpAndroidFragmentsTest`), for a Kotlin Multiplatform module with an Android target and two product flavors:

- The plugin runs once for each Android variant compilation, so each variant gets its own folder of fragments (R8c lists the paths). The free variant's folder holds the free composable and not the paid one, and the other way round.
- The checker sees both the `expect` file and the `actual` file of a marked pair in an Android compilation. The fragment writer leaves out a marked `expect` and writes the marked `actual`, so the pair counts once and the merge rule stays as it is: a name used twice fails. Without that rule the part held `Shared` twice and the merge failed with "A part must not repeat a component name".
- For a file that only one flavor has, the second compile after an edit was incremental. It wrote again only that file's fragment, and the module's part equalled the part of a clean build, byte for byte. A test compares the bytes after the edit with the bytes of a clean build in another folder, and checks that the part changed and still holds the untouched files' components. The edits in the Gradle tests only add a parameter. Removing the marker or deleting a file is covered only by the compile tests, which are not incremental, and by the gap about deleted source files below (#152).
- For an edit to a file in `commonMain`, every fragment of the variant was written again, so the compilation was not incremental. The Kotlin log of an incremental compile shows `enableUnsafeIncrementalCompilationForMultiplatform=false`, which is probably the reason, but that is not confirmed. The part still equals the part of a clean build.
- The `expect` file and the `actual` file can have the same name in the same package, `Panel.kt` in `commonMain` and in `androidMain`, which is a common layout. Both then have the same fragment source and share one fragment file. The part held that pair once, and it would have held it once even without the rule that leaves out the `expect`. The pair with two file names, `Shared.kt` and `SharedActual.kt`, held the component twice without that rule, so the fixture has both pairs. Inside one compilation the result does not depend on which of the two files the compiler checks first: the writer does not let the `expect` file, which has no component, remove the fragment the `actual` file wrote in the same compilation. `FragmentWriterTest` covers that order.
- `compileKotlinMetadata` and `compileCommonMainKotlinMetadata` were skipped in every project tried, an Android-only module and an Android plus JVM module, so the plugin never saw them and no `metadata` folder appeared. With a native or JavaScript target they would run, and that is not checked.

Found by the experiment and left for later tasks:

- The fragments folder is not an output of the compile task. Deleting it and building again left the compile up to date and wrote no fragments. `ssrCatalogPart` must tell a missing folder from a module with no marked composables, and a compile taken from the build cache has the same gap. This is filed as #151: T047 registers the folder as an output of the compile task, and T114 proves it.
- A fragment names its source by the folders of its package and its file name, such as `fixture/kmp/Home.kt`, because a path of the machine would break the relative path rule for the inputs of `ssrCatalogPart` and the cache. The cost is that the part step cannot see from the name alone that a source file is gone. It needs the module's source file list, or the compiler plugin needs one more option. This is filed as #152, with T045 as the owner, T047 wiring it and T033 testing it.
- Settled by T044: the checker and the fragment writer describe text, whole number, decimal number, yes or no, choice and list parameters. A default makes `required` false, and a nullable type sets `nullable`, also through a type alias. An enum from another module is read through its entries, and a fragment holds the choice lists its components use. A modifier parameter is left out. Each of these fails the compile at the line and column of the parameter, with the composable, the parameter and the reason: a type the catalog cannot describe, an enum with no entries, an enum with an entry that is not a plain Kotlin identifier, a list inside a list, a list with nullable elements, a parameter name the catalog cannot hold, and two different enums with the same name in one file. A function name the catalog cannot hold and a marked function that is not `@Composable`, a member, an extension or generic function fail at the function.
- T044 moved the checks for a marked function that is not `@Composable`, a member, an extension, a function with context parameters, a generic function and a private function from `RendererComposableChecker` to the consumer checker (`MarkableFunction` and `ConsumerErrors`), so they are one rule, found in every consumer compilation. `RendererComposableChecker` keeps only the overload clash. The generic message now ends `Only top-level composables without type parameters can be marked.`, and the extension message ends `Only top-level composables without an extension receiver or type parameters can be marked.`
- Still open after T044: callbacks (T064) and slots (T075). Two enums with the same name in two files of one module are each fine in their own fragment, so the part step (T045) must refuse the pair when their entries differ.
- The writer leaves out every marked `expect`. A marked `expect` whose `actual` has no marker fails the compile at the `actual` (T044). A marked pair and an unmarked pair both compile. A default written on the `expect` makes the parameter of the pair optional, because an `actual` cannot declare one.
- The same-source rule above holds inside one compilation only. In an incremental compile that rechecks the `expect` file and not the `actual` file, the writer removes the fragment the `actual` file wrote earlier, and the part loses the component. `FragmentWriterTest` shows it with two writers. A commonMain edit forces a full recompile today, which hides it, and no Gradle test runs it. Only the part step can decide this, because it sees every source file. It is part of #152.
- Two different files with the same package and the same name that both hold marked composables write one fragment, and the last one wins without a message. A clash of the class both files would make on the JVM makes this rare on Android. Two file names that differ only by case, `Home.kt` and `home.kt` in one package, also share a fragment file on a file system that ignores case.
- A fragment's source and file name follow rules (`data-model.md`). A file with no marked composable never needs a fragment, so a file name that breaks the rules, such as `Odd..Name.kt`, builds. A marked file with such a name fails the compile with a message that names the file. Both are tested.

Not checked: one module collecting the parts of the modules it depends on (T105 settles it); the build cache and the configuration cache for the part and bundle steps (T114 settles them); and the state of fragments after a failed incremental build.

Checked by experiment (T028, `SlotAnnotationTest`), for reading slot type annotations in the consumer checker:

- `SlotParameterMapper` detects `@Composable () -> Unit` parameters using `FirValueParameter.returnTypeRef.coneType`, checking `isSomeFunctionType(session)`, a single `Unit` type argument, and `Composable` in the type's annotation class IDs.
- Annotation class IDs are read by walking the typealias chain in a loop: starting from the slot's `coneType`, each step reads `customAnnotations` (via `toAnnotationClassId(session)`), then follows `attributes.abbreviatedType` to its `FirTypeAliasSymbol`, reads `resolvedAnnotationsWithClassIds`, and continues with `resolvedExpandedTypeRef.coneType` until no typealias remains.
- Direct slot types with `@ConsumerComposable`, `@ProducerComposable`, or neither produced `consumer`, `producer`, and `any` in the written fragment's `accepts` field.
- Typealias slot types worked for all three placements (annotation on the typealias right-hand side, annotation on the `typealias` declaration itself, and annotation at the parameter use site) and across nested typealias chains, including conflicts split across chain levels.
- A slot type carrying both `@ConsumerComposable` and `@ProducerComposable` fails compilation with `ConflictingSlotAnnotations`, naming the composable and the slot and stating that a slot accepts consumer composables, producer composables or either, not both. This is the owner's decision because each annotation means only that side.
- Nullable slot types (`(@Composable () -> Unit)?`) are rejected by `isSlot` and fail the build with `UnsupportedParameter` until T075.
- Marked composables or parameters whose name is not a plain Kotlin identifier of at most 64 characters (such as backtick-escaped names) fail compilation with `UnsupportedName` before any model descriptor is constructed, instead of throwing from the catalog model.
- Not checked: slots with parameters (`@Composable (A) -> Unit`). T044 now reports `UnsupportedParameter` and `ConflictingSlotAnnotations` at the slot parameter, and `SlotAnnotationTest` pins the location.

Alternatives considered: the compiler writes the whole catalog. Turned down by the experiment. One catalog file for the whole app, merged in one step: turned down by the owner, because one change in any module would produce the whole file again and no module's result could be cached on its own.

## R5. Build-tool plugins on top of the compiler plugin

Decision: the compiler plugin cannot do everything, so two thin build-tool plugins wrap it, one for Gradle and one for the Kotlin toolchain. Their shared logic lives in one plain library, `tooling`, so neither build tool gets a feature the other lacks. They do these things:

- Apply the compiler plugin with its options and the plugin order.
- Make each module's part, collect the parts into a bundle, and check the bundle against the saved one of the same version.
- Fetch, validate, save and pin catalogs for a server project.
- Turn each saved catalog into an index, and declare each index as a compile input. Checked, for a single catalog file: without a declared input, editing the catalog leaves the build stale.
- Declare every input and output with relative paths and no timestamps, so the build cache works across machines.

How the build is set up, as the owner asked on the root build pull request and as the owner's thunderbird repository does for its baseline profile plugins and its pii-safe compiler plugin:

- Convention plugins in `build-logic` are Plugin classes registered in the `gradlePlugin` block, with ids `dev.tonholo.ssrcompose.conventions.<concern>`. Each id is listed in the version catalog with no version and applied with `alias(libs.plugins...)`. No precompiled script plugin, and no plugin id written as a string in a module build file.
- The compiler plugin id lives in one place, the `ssrcompose.compiler.plugin.id` property of the root `gradle.properties`, set to `dev.tonholo.ssrcompose`. The buildconfig Gradle plugin generates one constant from it, in `catalog-model`, next to the option names, as pii-safe generates its constant from `tfa.piisafe.compiler.plugin.id`. `compiler-plugin`, `gradle-plugin` and `toolchain-plugin` all read that one constant. It is not a constant in `core`, and no literal compiler plugin id appears in the toolchain plugin's yaml files or anywhere else. pii-safe generates its constant in the compiler plugin and reads the property again in its Gradle plugin; one constant in `catalog-model` keeps one home for the id even for the toolchain plugin, which is not built by Gradle and cannot run buildconfig itself.
- The option names are written once, in `catalog-model`, which `compiler-plugin` and both build-tool plugins can see without `core`. T113 creates them and the generated id. pii-safe keeps them in its annotations module; here the annotations are in `core`, which must not hold them, so `catalog-model` takes that place.
- The Gradle plugin is one `KotlinCompilerPluginSupportPlugin` class. In `applyToCompilation` it adds `core` (the annotations) to the compile classpath of each compilation, at the plugin's own version, as pii-safe adds its annotations module, so a developer applies one plugin and nothing else.
- Compile tests use kotlin-compile-testing with sources in `*.fixture.kt` files under `src/test/resources/fixtures`. The folder is a test source folder so the IDE reads the fixtures, and the fixtures are excluded from test compilation.
- The samples apply the Gradle plugin with `alias(libs.plugins.ssrcompose)`, from T056 and T057 on; T007 creates the sample builds before the plugin exists.

Rationale: R2 and R4 show the compiler alone is not enough, and the constitution says nothing may work only through Gradle. The owner's ktgd project already has this shape: a compiler plugin, a Gradle plugin and a toolchain plugin with its tasks in a `plugin.yaml`.

Found by T027, for T024 (not fixed here): in a plain `com.android.library` module, with AGP 9.5.1's built-in Kotlin and no Kotlin Gradle plugin applied, the compile failed in the compiler plugin:

```
e: java.lang.NoSuchFieldError: Class org.jetbrains.kotlin.config.CompilerConfigurationKey does not have member field 'org.jetbrains.kotlin.config.CompilerConfigurationKey$Companion Companion'
	at dev.tonholo.ssrcompose.compiler.SsrConfigurationKeys.<clinit>(SsrConfigurationKeys.kt:10)
	at dev.tonholo.ssrcompose.compiler.SsrCommandLineProcessor.processOption(SsrCommandLineProcessor.kt:45)
```

It went away when `org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21` was added to the build script classpath of the module. The compiler plugin is built against Kotlin 2.4.21, so the likely cause is that the built-in Kotlin ran an older compiler. Which version it used is not checked.

This adds two artifacts and two libraries (`tooling`, and `catalog-model` from R17) to the constitution's four deliverables. It is recorded in the plan's Complexity Tracking.

### The Kotlin toolchain probe (T030)

The probe is `samples/toolchain-probe/`. It was run on 2026-11-16 with Kotlin toolchain 0.14.0 on macOS, JDK from Android Studio, and the Android SDK that is already on the machine. The probe is a throwaway experiment and nothing depends on it.

How the toolchain was obtained:

- `samples/toolchain-probe/kotlin` is the toolchain's own wrapper script for version 0.14.0. It was downloaded from `https://packages.jetbrains.team/maven/p/amper/amper/org/jetbrains/kotlin/kotlin-cli/0.14.0/kotlin-cli-0.14.0-wrapper`. Its SHA-256 is `855436c4b4222f57c561e7bfe2f7f223bd72710d0f52a101883434ecbf05b089`, the same as the published `kotlin-cli-0.14.0-wrapper.sha256`.
- The wrapper is a shell script, so the probe runs on macOS and Linux only. The toolchain's documentation also names a Windows script, `kotlin.bat`. It is not in the probe and was not run.
- On the first run the wrapper downloads the distribution (`kotlin-cli-0.14.0`) and a Zulu JRE 25 into `KOTLIN_CLI_BOOTSTRAP_CACHE_DIR`. By default that is `~/Library/Caches/JetBrains/Kotlin/cli`.
- The probe keeps both caches inside its own git-ignored `build/` folder. In the commands below, `<probe>` stands for this line:

```
env KOTLIN_CLI_BOOTSTRAP_CACHE_DIR="$PWD/samples/toolchain-probe/build/kotlin-cli" samples/toolchain-probe/kotlin --shared-cache-dir="$PWD/samples/toolchain-probe/build/shared-cache"
```

- Each command also ends with `--project-dir=samples/toolchain-probe`, which is left out of the examples to keep them short.

How the toolchain found the artifacts on 2026-11-16 (historical; for the current 2026-12-19 publication recipe using `PublishingConventionPlugin` and `-Dmaven.repo.local`, see [R2](#r2-the-order-of-the-two-compiler-plugins-is-a-correctness-matter)):

- At that time, `./gradlew publishToMavenLocal` did not publish everything. It published `core`, `core-jvm`, `core-android`, `core-testing` and its two variants, `consumer` and `consumer-android`, and the Gradle plugin with its marker. It did not publish `compiler-plugin`, `catalog-model`, `producer` or `tooling`. Those modules applied `maven-publish` but declared no publication, so the task had nothing to write. Every artifact was published at the version `unspecified`.
- That November probe worked around this with an init script, `samples/toolchain-probe/publish-probe.init.gradle.kts`, that added one `java` publication to `:compiler-plugin` and `:catalog-model`. No build file of the repository changed:

```
$ ./gradlew --init-script samples/toolchain-probe/publish-probe.init.gradle.kts :compiler-plugin:publishToMavenLocal :catalog-model:publishToMavenLocal
> Task :catalog-model:publishProbePublicationToMavenLocal
> Task :catalog-model:publishToMavenLocal
> Task :compiler-plugin:publishProbePublicationToMavenLocal
> Task :compiler-plugin:publishToMavenLocal
BUILD SUCCESSFUL in 5s
```

- All of it lands in `~/.m2/repository/dev/tonholo/ssrcompose/` (1040 KB once both publications had run).
- The toolchain does not look in `~/.m2` unless the module asks. Without a `repositories` entry the build fails:

```
$ <probe> build
ERROR: Unable to resolve dependency dev.tonholo.ssrcompose:compiler-plugin:unspecified
         Unable to download checksums of file compiler-plugin-unspecified.pom
         Unable to download checksums of file compiler-plugin-unspecified.module
       Repositories used for resolution:
         - https://repo1.maven.org/maven2
         - https://maven.google.com

ERROR: Task ':app:downloadCompilerPluginsMain' failed: Unable to resolve dependencies for dev.tonholo.ssrcompose:compiler-plugin:unspecified, see the errors above.
```

- With `repositories: [mavenLocal]` in the module's `module.yaml` the build passes. The plugin is given as `dependency: dev.tonholo.ssrcompose:compiler-plugin:unspecified` in `settings.kotlin.compilerPlugins`, and the toolchain uses the jars straight from `~/.m2`. This is the module file of `app`:

```yaml
product: jvm/app

repositories:
  - mavenLocal

dependencies:
  - dev.tonholo.ssrcompose:core:unspecified

settings:
  kotlin:
    version: 2.4.21
    freeCompilerArgs:
      - -Xcompiler-plugin-order=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin
    compilerPlugins:
      - id: dev.tonholo.ssrcompose
        dependency: dev.tonholo.ssrcompose:compiler-plugin:unspecified
        options:
          mode: producer
  compose:
    enabled: true
```

- The toolchain follows the plugin's own dependencies. The compiler plugin's classpath held `catalog-model` and, through it, `core-jvm` (see the `-Xplugin=` line in R2). It reads the Gradle module metadata that `publishToMavenLocal` wrote, so `core` as a normal dependency gives `core-jvm` to the JVM module and `core-android` (an AAR) to the Android library.
- The `repositories` entry is written in each module file in the probe. Putting it in one shared place was not tried.

Where the compiler plugin runs, and the proof:

- Build command and result, with the Compose compiler on in the same module:

```
$ <probe> build
✓ Compilation successful for 'app' [jvm]
✓ Compilation successful for 'android-lib' [android]
Build successful
```

- The compiler plugin's own message is written to the run log, not to the console. The toolchain only prints the compiler's warnings and errors. This is the line in `samples/toolchain-probe/build/logs/<run>/info.log`:

```
00:04.643 INFO  :app:compileJvm           KotlinBuildToolsApiKt     SSR Compose compiler plugin received SsrPluginOptions(mode=Producer, fragmentsDir=null, catalogs=[])
00:18.074 INFO  :android-lib:compileAndroidDebug KotlinBuildToolsApiKt     SSR Compose compiler plugin received SsrPluginOptions(mode=Consumer, fragmentsDir=null, catalogs=[])
```

- A control run shows the options reach the plugin. With `mode: bogus` in `app/module.yaml` the plugin refuses it with its own text:

```
$ <probe> build
ERROR: Unknown mode 'bogus'. Use one of: consumer, producer

ERROR: Task ':app:compileJvm' failed: Kotlin compilation failed with 1 errors (see above)
```

Defaults of the toolchain that differ from this repository:

- Kotlin: modules that do not set `settings.kotlin.version` use 2.4.20, and the probe pins 2.4.21 as the repository does.
- Java: `jvm.release` is 25, from the JDK it finds. This repository targets 17.
- Compose: 1.12.1, and this repository uses 1.12.2.

Whether the toolchain can build an Android library:

- Yes, as a compile, with both plugins. The probe module is `android-lib`. There is no `android/lib` product type; the documented product types are listed on `https://kotlin-toolchain.org/latest/user-guide/product-types/overview/`. The library is a Kotlin Multiplatform library with one platform:

```yaml
product:
  type: kmp/lib
  platforms: [android]
```

- The module also sets `settings.android.compileSdk: 37` and `minSdk: 23`.
- `<probe> build` made `build/tasks/_android-lib_aarAndroidDebug/android-lib-jvm.aar`, which holds `AndroidManifest.xml` and `libs/android-lib-jvm.jar`. The jar holds `GreetingKt.class`. Only the debug variant was built.
- The compile used the Android SDK that was already on the machine. The `-classpath` of the compile starts with `<android-sdk>/platforms/android-37.0/android.jar`. The toolchain finds the SDK from `ANDROID_HOME`, then `ANDROID_SDK_ROOT`, then `~/Library/Android/sdk`. No file in the top two levels of that SDK folder changed during the probe.
- The plugin ran in the Android compile (the second line of the log above), and the intended `-Xcompiler-plugin-order` flag was present on its compile. That compile ran in consumer mode, so it did not exercise producer IR ordering (see R2).
- Not checked: the release variant and `kotlin package`, the Gradle distribution that the toolchain installs for Android packaging (`installGradleDistribution`), publishing the AAR, and a Kotlin Multiplatform library with the Android target next to other targets.
- The Complexity Tracking row of the plan that expects the consumer side to work from Gradle only depends on this answer. It stays, narrowed to the items above that are not checked.

How the toolchain names its modules, and the part name rule:

- The module name is the name of the folder that holds `module.yaml`, and nothing else. The module path in `project.yaml` is not part of it, and the root module takes the name of the project folder. `<probe> show modules` on the probe:

```
╭────────────────────────┬──────────────────┬───────────────────╮
│ Name                   │ Type             │ Short description │
├────────────────────────┼──────────────────┼───────────────────┤
│ android-lib            │ kmp/lib          │                   │
├────────────────────────┼──────────────────┼───────────────────┤
│ app                    │ jvm/app          │                   │
├────────────────────────┼──────────────────┼───────────────────┤
│ featureHome            │ jvm/lib          │                   │
├────────────────────────┼──────────────────┼───────────────────┤
│ feature_cart           │ jvm/lib          │                   │
├────────────────────────┼──────────────────┼───────────────────┤
│ home                   │ jvm/lib          │                   │
├────────────────────────┼──────────────────┼───────────────────┤
│ module-location-plugin │ jvm/amper-plugin │                   │
├────────────────────────┼──────────────────┼───────────────────┤
│ toolchain-probe        │ jvm/lib          │                   │
╰────────────────────────┴──────────────────┴───────────────────╯
```

- The module in `feature/home` is named `home`, and the root module is named `toolchain-probe`, after the folder `samples/toolchain-probe`. A part name made from the module name would be `home` and `toolchain-probe`, which is not what the rule gives for `:feature:home` and `:`.
- Folder names must be unique in the project. Two modules in `feature/home` and `settings/home` fail the build:

```
$ <probe> show modules
ERROR: Module name 'home' is not unique, it's declared in:
.../samples/toolchain-probe/feature/home/module.yaml
.../samples/toolchain-probe/settings/home/module.yaml
```

- A toolchain plugin can read the path. The probe's `module-location-plugin` task gets `${module.name}`, `${module.rootDir}` (the absolute path of the module folder) and `${project.rootDir}` (the absolute path of the project folder) from its `plugin.yaml`, and prints the module folder relative to the project folder:

```
$ <probe> do printLocation
[home][printLocation@module-location-plugin] moduleName=home relativePath='feature/home'
[feature_cart][printLocation@module-location-plugin] moduleName=feature_cart relativePath='feature_cart'
[toolchain-probe][printLocation@module-location-plugin] moduleName=toolchain-probe relativePath=''
[featureHome][printLocation@module-location-plugin] moduleName=featureHome relativePath='featureHome'
printLocation successful
```

- The part name rule can be applied to that relative path, with an empty path meaning the root module. Three of the probe's modules give the same results as rows of the contract's table, and `feature_cart` is an extra example that has no row there:

| Module folder in the probe, relative to the project folder | Part name by the rule | Row of the contract's table |
|---|---|---|
| `feature/home` | `feature-home` | `:feature:home` gives `feature-home` |
| `featureHome` | `featurehome` | `:featureHome` gives `featurehome` |
| empty (the root module) | `root` | `:` gives `root` |
| `feature_cart` | `feature-cart` | none, an extra example of an underscore in a folder name |

- A Windows path separator is a backslash. Under the rule it is one more run of characters other than `a` to `z` and `0` to `9`, so it would give a hyphen like `/` does. That was not run.

- So the toolchain plugin must build the part name from the relative folder path, never from `module.name`. One rule on a path gives both build tools the same name when the Gradle project folders follow the Gradle paths.
- Two cases make the names differ. A Gradle project whose folder is not its path gives the Gradle name from the path and the toolchain name from the folder. And a project that uses both build tools cannot have two folders with the same name, because the toolchain refuses it and Gradle does not.

Not checked: the toolchain plugin itself, the build cache for the toolchain's tasks, and the toolchain's IDE support.

### Open risk for T101

The toolchain plugin of T101 may not be able to add the compiler plugin to a module. If it cannot, this conflicts with [plan.md](plan.md), which says no literal compiler plugin id appears in any yaml file, the toolchain plugin's included. The probe only proved that a module can name the plugin itself, with its literal id, in `settings.kotlin.compilerPlugins`.

What the documentation says, checked on 2026-11-16:

- The page about compiler plugins says: "At the moment, they can't publish plugins because the Kotlin Toolchain doesn't support plugin publication yet, so this low-level API is the only way you, as an end user, can configure compiler plugins."
- The plugin quick start says: "It is not yet possible to use references (${...}) in module.yaml files or access the module configuration tree from plugin.yaml." The references page lists `module.settings.**` as readable by a plugin, so the two pages do not agree.
- Plugins documented so far contribute tasks, commands, checks and generated sources and resources. No page says a plugin can add a compiler plugin, its options or the order flag to a module.
- The page on publishing libraries (`https://kotlin-toolchain.org/latest/user-guide/publishing/libraries/`) was checked too. It covers publishing libraries, including to the local Maven repository with `kotlin publish mavenLocal`, and says the feature is in preview. It says nothing about publishing toolchain plugins, or about a plugin adding a compiler plugin to a module. Our compiler plugin is already used as a plain Maven dependency, as the probe proved, so this page does not block T030.

The three ways out, none of them tried:

- Write the literal id, the dependency, the options and the order flag in each module's `module.yaml`, as the probe does. This breaks the plan's rule, and every module carries the same block.
- Put that block in one module template that each module applies with `apply:`. The literal id then sits in one yaml file instead of many, which still breaks the plan's rule, and the template must then be kept in step with the id in `catalog-model` by hand or by a check.
- Wait until the toolchain lets a plugin add a compiler plugin to a module, or lets a plugin be published.

The owner decides which one when T101 starts.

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

In consumer mode, the FIR call checker rejects `PlacedComponentScope.choice` and the top-level `choiceOrNull` when their resolved enum has no entries. It reports at the call site with the enum and API name. Explicit, inferred and aliased enum types are covered, along with one-entry enums. See [the consumer API contract](contracts/consumer-api.md#reading-values) for calls whose enum is supplied through a type parameter and for runtime behavior.

Decision: on the app side, the compiler plugin creates, for each marked composable, a small renderer that takes a placed component and calls the real composable with decoded values, callbacks that send a trigger, and slots that render their content. Because it is created per composable, incremental compilation is safe. The part step writes each module's entries of name to renderer, and the bundle step writes the app's renderer index as a resource, which the consumer library loads once. The renderer index is not the catalog: it maps names to the app's own code and holds no descriptors. The renderer outputs are not part of the catalog, and they follow the same per-module rule as the parts: a change in one module produces again only that module's renderer entries, and the app's renderer index is written again with the manifest. Where they are written is settled by T055 and not checked yet.

A developer can do the same by hand with `ComponentBindings`.

### Consumer-side renderers (T029)

Decision: works for top-level marked composables with no extension receiver and no context parameters whose regular parameters are all `String`, with one marked composable per name in a package. Creating one renderer per marked composable in the compiler plugin is kept, and the gate passes. Other value kinds, defaults and the renderer index wait for T055, callbacks for T064, and slots for T075.

Checked on 2026-11-17 in `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/consumer/RendererExperimentTest.kt` (11 tests), on Kotlin 2.4.21 and Compose runtime 1.12.2:

- Proof 1 (it compiles): compiling two marked composables with a text parameter each, `Greeting(title: String)` and `Banner(headline: String)`, together with a caller under `mode=consumer` creates `GreetingRenderer(placed: PlacedComponentScope)` and `BannerRenderer(placed: PlacedComponentScope)` in the composables' package, the Compose compiler transforms both and their calls, and the compilation exits with `OK`. Returning an empty set from `RendererDeclarationGenerator.getTopLevelCallableIds` makes 6 of the 11 tests fail; the compile and composition tests fail on the exit-code assertion (`expected: <OK> but was: <COMPILATION_ERROR>`) with `Unresolved reference 'GreetingRenderer'` and `Unresolved reference 'BannerRenderer'` in the compiler messages.
- Proof 2 (calling it calls the real composable with the decoded value): composing `GreetingRenderer` in a real `Composition` with a `PlacedComponentScope` over `DataValue.Text("Welcome aboard")` under `"title"` calls `Greeting` and records `"greeting:Welcome aboard"`. Leaving the generated body empty in `RendererBodyGenerator` still compiles and makes the 3 composition tests fail on the output assertion (`expected: <greeting:Welcome aboard> but was: <null>` and `expected: <updated-banner:Spring Sale> but was: <null>`).
- Proof 3 (editing one file does not break another file's renderer): `Greeting` and `Banner` are compiled together, then an edited `Banner` is compiled alone with the first compilation's output folder on the classpath, and the caller is compiled and run over the edited output followed by the first output. `BannerRenderer` runs the edited `Banner` (`"updated-banner:Spring Sale"`) and `GreetingRenderer` from the first output still resolves and runs `Greeting` (`"greeting:Welcome aboard"`). Giving each created function its own `containingFileName` (`__SsrCompose_GreetingRenderer__.kt` and `__SsrCompose_BannerRenderer__.kt`) puts each renderer in its own facade class (`__SsrCompose_GreetingRenderer__Kt.class` and `__SsrCompose_BannerRenderer__Kt.class`). Without `containingFileName`, both share `__GENERATED__CALLABLES__Kt.class`, the second compile overwrites that class with only `BannerRenderer`, and this test fails on the caller's exit-code assertion (`expected: <OK> but was: <COMPILATION_ERROR>`) with `Unresolved reference 'GreetingRenderer'`.
- Target pinning, overloads, extension receivers and context parameters: a marked `Greeting(title: String)` next to an unmarked `Greeting(count: Int)` in the same package compiles and composes `Greeting(title: String)` (`"greeting:Welcome aboard"`), because `RendererKey` carries the regular parameter names and `ClassId` types and `RendererBodyGenerator` resolves only `@ConsumerComposable` functions with regular parameters only matching the full `RendererKey`. `RendererDeclarationGenerator` stays side-effect free and skips overloaded marked names, extension functions, functions with context parameters, generic functions and private functions, while `RendererComposableChecker` (`compiler/consumer/renderer/fir/checker/`) reports `RendererDiagnostics.INVALID_MARKED_COMPOSABLE` at each overloaded declaration's `source`. T044 later moved the extension, context parameter, generic and private checks to the consumer checker, which reports them whether or not `fragmentsDir` is set (see R4). Two marked `Greeting` overloads in the same package fail at both declarations (`6:1` and `11:1`) with `The marked composable 'Greeting' is declared more than once in package 'fixtures.consumer.renderer'. Marked composables in the same package cannot be overloaded.` A marked extension composable `fun String.Tag(title: String)` and a marked composable with context parameters `context(prefix: String) fun Tag(title: String)` each fail at their declaration (`6:1`) naming `Tag` and stating the rule for marked composables (the wording changed in T044, see R4), instead of crashing Compose IR lowering with `Unexpected null argument for composable call`. A marked composable with type parameters, such as `fun <T> Tag(title: String)`, gets no renderer and fails at its declaration (`6:1`) with `The marked composable 'Tag' has type parameters. Only top-level composables without type parameters can be marked.` (the T029 wording was `Only non-generic composables can be marked.`), because the generated call supplies no type arguments. A `private` marked composable gets no renderer and fails at its declaration (`6:1`) with `The marked composable 'Tag' is private. Only internal or public composables can be marked.`; before this check it compiled to an internal compiler error in IR lowering (`SyntheticAccessorTransformer`), because the renderer lives in its own file and cannot call a private function.
- Parameter filtering: `RendererDeclarationGenerator` creates a renderer only when every regular parameter of the marked composable is `kotlin.String`, whether or not `fragmentsDir` is set. Marked composables with an `Int` parameter (`Counter(count: Int)`) or a `@Composable () -> Unit` slot (`Section(content: @Composable () -> Unit)`) get no renderer, and a caller that names `CounterRenderer` or `SectionRenderer` fails to compile with `Unresolved reference 'CounterRenderer'` or `Unresolved reference 'SectionRenderer'`.
- Synthetic file name vs user file name: compiling a user source file named `GreetingRenderer.kt` in the same package as the marked `Greeting` composable succeeds because the created renderer sits in `__SsrCompose_GreetingRenderer__.kt`. Using `GreetingRenderer.kt` as `containingFileName` makes that test fail with `Duplicate JVM class name 'fixtures/consumer/renderer/GreetingRendererKt'`.
- Plugin order guard: when `ComposePluginRegistrar` runs before `SsrCompilerPluginRegistrar` in consumer mode, `PluginOrderGuard` in `compiler/ir/` detects the `$composer` parameter on the created renderer (`RendererKey`) and reports `PluginOrderDiagnostics.PLUGIN_ORDER`. Bypassing `PluginOrderGuard.reportIfViolated` in `RendererIrGenerationExtension` makes the compilation crash with `IrGenerationExtensionException: The marked composable fixtures/consumer/renderer/Greeting with parameters [RendererParameter(name=title, type=kotlin/String)] was not found in the module` at `RendererBodyGenerator.targetComposable`, because the Compose compiler has already added `$composer` and `$changed` to `Greeting`.

FIR and IR APIs used:

- FIR (`compiler/consumer/renderer/fir/RendererDeclarationGenerator.kt`, `fir/checker/RendererCheckersExtension.kt`, `fir/checker/RendererComposableChecker.kt` and `diagnostic/RendererDiagnostics.kt`): `FirDeclarationGenerationExtension` (side-effect free, cached once per `FirSession` in a `lazy` map and not overriding `hasPackage`, which FIR calls during `IMPORTS` before annotation predicates resolve), `FirDeclarationPredicateRegistrar` with `LookupPredicate.create { annotated(SsrNames.consumerComposable.asSingleFqName()) }` and `session.predicateBasedProvider.getSymbolsByPredicate`, `session.getRegularClassSymbolByClassId` to check that `PlacedComponentScope` is on the compilation classpath (so consumer compilations that only have `core`, such as the fragment tests, skip renderer creation), `receiverParameterSymbol`, `contextParameterSymbols` and `valueParameterSymbols` with `resolvedReturnType.isString` and `resolvedReturnType.classId` to filter eligible composables and pin parameter types, `createTopLevelFunction` with `RendererKey(composable, parameters)` and `containingFileName = "__SsrCompose_<Composable>Renderer__.kt"`, `buildComposableAnnotation()` (`SsrNames.composable`) shared with the producer bridge generator in `compiler/fir/ComposableAnnotation.kt`, and `FirAdditionalCheckersExtension` with `FirDeclarationChecker<FirNamedFunction>` (`MppCheckerKind.Platform`) using `session.firProvider.symbolProvider.getTopLevelFunctionSymbols` (rather than `predicateBasedProvider`, which in a `Platform` checker records a predicate lookup on `androidMain` `actual` files without `commonMain` `expect` files and breaks incremental flavor recompilation with `ACTUAL_WITHOUT_EXPECT` in `KmpAndroidFragmentsTest`) to report `RendererDiagnostics.INVALID_MARKED_COMPOSABLE` at `declaration.source`.
- IR (`compiler/consumer/renderer/ir/RendererIrGenerationExtension.kt` and `RendererBodyGenerator.kt`): `IrGenerationExtension`, `PluginOrderGuard.reportIfViolated` and `PluginOrderDiagnostics` in `compiler/ir/` shared with the producer IR extension, `IrElementTransformerVoid`, `hasAnnotation(classId = SsrNames.consumerComposable)` and `classOrNull` to index only `@ConsumerComposable` functions with regular parameters only by their full `RendererKey`, `IrPluginContext.finderForBuiltins().findFunctions` to look up `PlacedComponentScope.text`, and `DeclarationIrBuilder` (`irBlockBody`, `irCall`, `irGet`, `irString`) to call the target `IrSimpleFunctionSymbol` of the current `IrModuleFragment` with `placed.text(parameterName)` for each regular value parameter (`IrParameterKind.Regular`).

Not checked:

- True Gradle incremental compilation of a consumer module that calls or packages created renderers (settled by T055 in `ConsumerRendererIncrementalTest`). `kotlin-compile-testing` compiles all given sources in one shot, so the third test simulates an incremental step by compiling only the edited file in a second `KotlinCompilation` with the first compilation's output folder on the classpath. It proves that per-composable facade classes do not overwrite each other and that `predicateBasedProvider` only creates renderers for the sources of the current compilation, not for compiled classes on the classpath. It does not check Gradle's incremental compiler state or stale class removal when a marked composable is renamed or deleted.
- Running a created renderer against the real `:consumer` Android library (settled by T055 in `contract-tests`, `ConsumerRendererContractTest`). `PlacedComponentScope` in `:consumer` has an `internal` constructor and `:consumer` is an Android-only Kotlin Multiplatform module, so the JVM compile test in `:compiler-plugin` uses a small stand-in `PlacedComponentScope` in `PlacedComponentScopeStandIn.fixture.kt`. The stand-in throws `IllegalStateException` from `checkNotNull` and does not model strict-read failures (`PlacedValueException`), which are left to the contract test in T055.
- A user function with the same signature as a created renderer, `fun <Composable>Renderer(placed: PlacedComponentScope)`, in the composable's package (settled by T055). The synthetic file name `__SsrCompose_<Composable>Renderer__.kt` avoids a JVM facade class clash with a user file named `<Composable>Renderer.kt`, while a user function with the same name and parameter type still fails with `Conflicting overloads` until T055 settles the renderer callable naming and index.
- The duplicate check sees only the current compilation's module sources, so a marked name split between `commonMain` and `androidMain` is likely not caught (not run).
- Two modules that each mark `Greeting` in the same package `p` both create `p.__SsrCompose_GreetingRenderer__Kt`, so they clash on an app classpath and the first one wins (settled by T055 with the renderer naming and index).
- Optional parameters that fall back to the composable's own default when absent, nullable parameters, whole numbers, decimal numbers, flags, choices, lists, modifier parameters, callbacks, slots, and the renderer index resource (T055, T064 and T075).

### Hand-written bindings and device values (T052, T053)

Checked on 2026-11-17.

- A strict read fails for an absent value, a `None` value, a value of another kind and an unknown choice entry. All four failures are a `PlacedValueException`. The contract did not name a type for the first, second and fourth, so they use the same one as the third.
- `PlacedComponentScope` is `@Immutable` and equal when its placed components are equal. A test recomposes a screen with a new but equal scope and sees the binding skipped, and sees it run again when the component changes.
- `@Immutable` is a promise the types do not enforce: `PlacedComponent` holds `Map` and `List` interfaces and `DataValue.Bytes` wraps a `ByteArray`. A scope over a map that is changed in place would be skipped with stale values, so the scope documents that the placed component must not change after it is made. Decoded messages are new objects, so this holds.
- The equality walks the whole placed component, slots included, for each equal but new scope on every recomposition of its parent. The codec refuses JSON nesting deeper than 128 levels and a slot takes 3, so slots nest about 40 deep at most. Nothing caps the components on a screen. The owner's three apps have 621 to 1,085 composables in the whole app, so a screen is expected to have hundreds. The cost is about components times depth field comparisons, 40,000 for 1,000 components at depth 40. T054 measured a whole screen, see "Failed reads during composition". If it proves too slow, a later task can compare each decoded component once when a `Screen` arrives and reuse the old scope for an equal one, so later comparisons stop at the identity check.
- Every device value is read in common code, so nothing was put in `consumer/src/androidMain/`. Density comes from `LocalDensity`, the window size from `LocalWindowInfo.containerSize`, the theme from `isSystemInDarkTheme()` and the language from `Locale.current`.
- The values are published to `DeviceValues.current` in a `SideEffect`, so a reader outside composition, such as T098, sees them after the screen is committed.
- Tested: each value, and a change of density, window size and theme followed by a recomposition. The theme and language tests live in `consumer/src/androidHostTest/`, because `isSystemInDarkTheme()` reads Android's `LocalConfiguration` on Android and the test must provide one. The host tests return default values for Android stubs, set in the kmp-library convention plugin for every KMP module, because Compose's runtime calls them.
- A `DeviceContext` that fails its checks (a font scale above 4, or a font scale curve that breaks a rule) throws while `rememberDeviceValues` builds it during composition, and the app crashes. This can happen today: an app can wrap `SsrScreen` in its own `LocalDensity` with any `fontScale`. It is a known gap until T054, which turns it into a `ScreenProblem`, never a crash in composition (FR-037).
- Not tested: a change of language during a session. `Locale.current` is not state, so it is read again only when something else recomposes the function. A locale change should reach the screen because Android sends a configuration change and `isSystemInDarkTheme()` reads the configuration, but that was not run on a device.
- Not tested: the window size on a real device before the first layout, which may be zero. The producer accepts 1 to 100,000, so the session waits for a positive size before it introduces the app.

### Failed reads during composition (T054)

Decision: inside `SsrScreen`, a failed read reports the component and returns a stand-in. The screen is replaced by `ScreenProblem.Mismatch` for the topmost failed component. A layout gate keeps content with a reported problem from being drawn in the screen's window in the frame that composed it.

What the runtime does, tested on `androidx.compose.runtime` 1.12.1, the version Compose Multiplatform 1.12.2 resolves to on Android:

- `try/catch` around a composable call does not compile: "Try catch is not supported around composable function invocations."
- A failure in a first composition can be caught around `setContent`, but `Recomposer.processCompositionError` records it and `deriveStateLocked` moves the recomposer to `Inactive`. Other compositions on that recomposer stop updating, and a later failure resurfaces as the first one.
- `SubcomposeLayout` reaches the same code through the parent's `composeInitial`. This path was read in the source and not run.
- This runtime has no public error boundary.

Rejected options:

- Catching around `setContent` or `subcompose` keeps the app from crashing but freezes it.
- A private recomposer for each `SsrScreen` isolates the failure in a test with a no-op applier, and app composition locals can be forwarded. Hosting real UI on it needs `ComposeView` inside `AndroidView`, so Android-only code and a second Compose owner. Reads during measure, such as in a lazy list, would still escape, and a failing `LaunchedEffect` shuts the private recomposer down.

Where the gate holds, tested on the `medium_phone` emulator in 3 of 3 runs each, with counts of placements and draws of the stand-in:

- A read that fails on a later recomposition, and a failed read in a lazy list item: 0 placements and 0 draws.
- A failed read in a lazy list item scrolled into view after the first frame: 1 placement and 0 draws. The item is composed and placed during the list's layout. With the gate turned off it is still 0 draws in 3 of 3 runs, because the screen is replaced by the problem before the item is first drawn. When the problem is shown 500 ms later, the stand-in is drawn once without the gate and never with it, in one run each. A readable item scrolled into view is drawn. Device tests assert both.
- A failed read in a `Dialog`: 2 placements and 2 draws. In a `Popup`: 1 placement and 1 draw. Both are drawn in their own window, which the gate in the screen's window does not reach. So content in a `Dialog` or `Popup` of a failing binding can show the stand-in briefly, until the problem replaces the screen (2 draws measured in a `Dialog`, 1 in a `Popup`). #189 will remove it by composing a new screen paused and applying it only when no read failed. Device tests assert the measured counts, so a change in either direction fails them.

Measured on the `medium_phone` emulator in two debug runs each. A plain `Column` composes every component.

- A binding that captures nothing: 5,000 placed components first showed in 1.75 s and 2.32 s, and a new `Screen` with one changed component showed in 302 ms and 394 ms.
- A binding that captures a value: the same screen first showed in 1.97 s and 2.12 s. Three updates of one component showed in 502, 403 and 387 ms, then 585, 593 and 425 ms. The binding body ran 5,000 times, then once more per update.
- A host test counts 10,001 binding compositions for 10,000 components and one change.

In the host test harness, a capturing binding runs its body once more on the first update after the first composition, and never again. The extra run comes from the host test harness, not from ssr-compose: a plain named composable that reads `currentRecomposeScope` shows it too, with no ssr-compose code, while a lambda that captures nothing does not. It did not happen on the emulator.

Fixed bug: the session went on running on the decoding thread when the composition's effect dispatcher does not dispatch, and then changed state that composition reads from a background thread. It showed as a device test crash, `ArrayIndexOutOfBoundsException` in `SlotWriter.moveSlotGapTo` while the test activity's composition was disposed. `createComposeRule` runs composition effects on an `UnconfinedTestDispatcher`, so an app's own UI tests of `SsrScreen` would hit it too. In a plain `ComposeView`, whose effects run on the Android main dispatcher, the session took 0 of 41 frames off the main thread without the fix, in 3 of 3 runs. `SsrScreen` now runs the session on `Dispatchers.Main.immediate` in every effect context.

- Before the fix: `SsrScreenProblemTest` crashed in 12 of 300 runs, and a plain Compose test class of the same size in 0 of 300.
- After the fix: 0 of 300.
- A device test checks that the session takes every frame on the main thread. Before the fix it failed in 3 of 3 runs, with 8 to 10 of 21 frames taken off the main thread.
- The exact runtime path from the background change to the slot table was not traced.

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
- Not checked: whether the IDE shows the error; any Kotlin version other than 2.4.21; the removal of `mode=check`, which T047 decides. [R16](#named-bridges-in-the-real-plugin) found that created bridges no longer need it. The compile time the checker adds is measured in R16.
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

The owner tried named bridges in IntelliJ IDEA 2026.3, and [R16](#named-bridges-in-the-real-plugin) has the results. Not checked in the IDE: the enum workaround (R3) and a catalog change while the plugin is loaded. Known risks from reading the code: the index is read once per plugin load, so a catalog change is not seen until reload, and created declarations have no source to navigate to.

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

Decision: there is no hard limit on components or parameters. The library is tested at 20,000 components with about 80,000 parameters, with the mix real apps have (most components with 2 to 4 parameters, a few with 15 or more). The owner measured three real apps with 621, 751 and 1,085 composables, the last one an MVP. The reader and writer are protected by a size cap on the manifest and on each part, 16 MiB each by default ([`SizeCap`](../../catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/bundle/SizeCap.kt)), checked before parsing or past the cap on stream read. Measured on JetBrains Runtime 25.0.4 with its default garbage collector, a 16 MiB worst-shape part read passes at 288 MiB of heap and fails at 272 MiB (the verification task gives it 320 MiB), a 16 MiB worst-shape manifest read passes at 144 MiB, a 16 MiB part write passes at 72 MiB, and a 16 MiB stream read through `SizeCap.read` passes at 40 MiB and fails at 32 MiB. A caller with less heap sets a smaller cap.

The compiler never parses the catalog's JSON. A cacheable build step, `ssrCatalogIndex`, turns each saved catalog into an index that the compiler plugin reads. The index is internal and is never shared between builds or committed. Its format is binary, chosen by the owner on 2026-11-18 from the measurements below. The compiler plugin reads an index of at most 256 MiB. The index step uses the same cap, `CatalogIndexReader.DEFAULT_SIZE_CAP`, and fails with a clear error instead of writing an index the compiler would refuse.

Build performance targets, with the 20,000 component catalog:

- A build with nothing changed does no catalog work.
- A change in one app module produces again only that module's part and the manifest.
- Build outputs hold no absolute path and no timestamp, so the build cache works across machines.
- The catalog adds at most 2 seconds to a clean compile of a server module that calls 20 of its composables. The owner kept this figure on 2026-11-18.

### What the scale gate decided

T031a ran on 2026-11-17 and 2026-11-18. The owner decided these points on 2026-11-18:

- Bridges are created only for the components a server module consumes. SC-016 stays at 2 seconds.
- A full rebuild of the module that holds a catalog, when that catalog is updated, is accepted. There is no separate bridge module (R9).
- The index format is binary.
- Bridge functions are spread over several classes, and each component has a stable class. The rule is a fixed 256 classes per catalog. A component's class comes from the SHA-256 of its name encoded as UTF-8: read the first 4 bytes of the hash as a big endian signed 32-bit integer, then take `Math.floorMod(value, 256)`, which is always 0 to 255. Adding or removing a component moves no other component. A class is created only for a bucket that holds a named component. One class holds at most 150 functions, and a bridge over that limit is a clear compile error. The owner first set 500. Measurement lowered it to 150, because 500 functions at the largest parameter count do not fit in one class ([Class file limits of a created bridge](#class-file-limits-of-a-created-bridge)).
- The catalog has no limit on parameters, but the JVM allows at most 255 parameter units per method, and the Compose compiler's extra parameters use some of them. A created bridge has at most 118 parameters. A component with more is a clear compile error that names the component, and tests cover the largest count that compiles and one parameter more.
- The plugin finds the names a module uses by scanning the module's source folders on every compile. The build passes the folders as an internal compiler option. A name list written by a build step was turned down, because it would be a compile input and a change to a compile input rebuilds the whole module. Scanning only the files the compiler receives was turned down, because each edit then recompiles every other file that calls a bridge.
- Created bridge functions are internal to the module that creates them, in classes named after that module. Two modules with different module names that create the same bridge function then do not clash, and a module cannot expose a created bridge function to another module. This decision covers functions only. Enum classes are open, as the next section says.

### Enum classes of one catalog in two modules

Each bridge will also have one enum class per choice list. An enum's JVM name is its package and its name, so internal visibility and class names per module do not separate two copies.

The owner chose on 2026-11-18: each module gets its own enums, in a package or an outer class named after the module. The real plugin creates no enums yet. T048 builds this option and proves it on created enums. The full T048 design, including the subpackage choice, test reuse, import shape, module name rules, value kind mapping, `ConsumerComponent` signature and JVM limit probes, is in [R18](#r18-server-bridge-kinds-choice-enums-and-consumercomponent-t048-design) and [ADR 0010](../../docs/adr/0010-per-module-choice-enums-in-bridge-subpackage.md).

The evidence comes from hand-written enums in a throwaway multi-project Gradle build, Kotlin 2.4.21 and Gradle 9.9.1, on 2026-11-18. It is not committed:

- Identical entries do not give identical bytes. `Tone.class` differs between two modules only by the module name in its Kotlin metadata. With the same module name forced on both, the SHA-256 of the two files is the same.
- With identical entries, a classpath that holds both modules runs, and a module that depends on the other and declares its own copy compiles and runs.
- A merged jar depends on its duplicate strategy. `DuplicatesStrategy.FAIL` stops the build. `EXCLUDE` and `INCLUDE` build a jar that runs.
- With different entries, every compile passes. The first copy on the classpath wins, and the other module fails at run time with `NoSuchFieldError: Class app.bridge.Tone does not have member field 'app.bridge.Tone Third'`.

Per-module enums are the only option that cannot fail silently at run time, and they keep the decision that there is no separate bridge module. The cost is that the import depends on the module name. Keeping one enum per choice list was turned down because of the run time failure above. Creating the enums in one shared place was turned down because it partly reverses the decision that there is no separate bridge module.

### Who delivers what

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

### Measurements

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

#### Clean compile time cannot resolve the catalog cost

Clean wall clock time on this machine cannot resolve the cost of the catalog, in either direction, so it neither proves nor disproves the 2 second limit.

The first reading ran the clean cases in a fixed order and showed about 3.9 s added for one catalog (20,606 ms against 16,663 ms) and about 2.4 s for ten. Ten catalogs cannot cost less than one, so the cases moved to rotation, where no case always follows the same one. Rotation did not settle it. The independent review ran the comparison four more times, and this table adds the run of the tables above. Each cell is the time added against the stand-ins:

| Run | One full catalog | Ten full catalogs |
|---|---|---|
| Review, rotation, machine busy | +1,147 ms | -5,303 ms |
| Review, the old fixed order | +684 ms | -262 ms |
| Review, the order reversed | +2,596 ms | +12,417 ms |
| Review, rotation again | -608 ms | +83 ms |
| The tables above, rotation | +661 ms | -875 ms |

#### What holds SC-016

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

### Named bridges in the real plugin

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

### What the experiments showed

- In the prototype, 20,000 components could not compile with every function in one class. The compile failed with `Class too large`. The real plugin spreads the functions it creates over 256 classes by the class rule.
- Kotlin 2.4.21 creates every top-level function a plugin declares (`FrontendFilesForPluginsGenerationPipelinePhase`), so the only way to create fewer is to declare fewer names.
- With 256 classes and the calculation above, the fullest class holds 96 of the 20,000 components.
- A change to the index alone rebuilds the whole module that holds it. Gradle prints `The input changes require a full rebuild for incremental task`. A source edit in the same module stays incremental: Gradle prints no such line, and the class of a file that was not edited is not written again (`CatalogRebuildScopeTest`).
- In the prototype, with a separate bridge module, a change to a component nobody calls recompiled no class of the calling module. The owner did not choose this layout, and its tests are deleted.
- When a change does not touch a component the caller uses, the caller's class files stay byte for byte the same (`BridgeScaleTest`).
- Two modules with different module names that create one bridge write classes with different names, and a module without its own bridge cannot call the bridge of another (`TwoModuleBridgeTest`).

### Class file limits of a created bridge

The second pull request measured every limit of the class file format in [chapter 4 of the JVM specification, Java SE 17](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-4.html#jvms-4.11), the project's JVM target. Kotlin 2.4.21 and the Compose compiler of that version wrote the classes, for JVM target 17, and `BridgeLimitsTest` checks that every class file has version 61. The compile tests used JVM target 1.8, class file version 52, until the review of this pull request. Moving to 17 changed no number in the "Real plugin" column, no function or parameter boundary and no method size below. The limits live in `BridgeLimits.kt`.

Where the numbers come from:

- The "Real plugin" column comes from the committed test `given the widest class at the function limit` in `BridgeLimitsTest`, which prints one `SCALE` line per shape. Run it with `./gradlew :compiler-plugin:scaleTest --tests "*widest class*"`.
- `BridgeLimitsTest` also proves 118 parameters load, 119 optional `Long` parameters fail to load, 150 functions compile in one class and 151 are a clear compile error.
- These numbers come from probes that are not committed, and no committed test repeats them: the whole "Hand-written twin" column, the function boundaries of 178 and 177, the stops at 120 required wide and 222 one-slot parameters, the 255 character name runs, and the table of method bytes per parameter shape. All of them were measured on JVM target 17.

The real plugin was measured at its largest classes: 150 functions of 118 parameters with a different 64 character name each, in seven shapes, each with `sourceInformation` off and on. A catalog cannot hold a longer name. The widest constant pool comes from required slots with a text argument and `sourceInformation=true`. The longest method comes from required actions and `sourceInformation=true`. The plugin cannot create `Long` or `Double` yet, so a hand-written `@Composable` twin of the worst shape was measured too: 150 functions of 118 optional `Long` parameters, and the same with `Double`, with different 255 character function and parameter names. Each function calls one composable per parameter. `Long` and `Double` gave the same numbers, on JVM target 1.8 and on 17. An earlier probe of the twin, whose exact source was not kept, reported 55,266 constant pool entries and 11,569 code bytes. Those two numbers could not be reproduced, so the table holds the numbers of the source described here.

| Limit | JVM maximum | Real plugin | Hand-written twin | How it stays safe |
|---|---|---|---|---|
| Constant pool entries per class | 65,534, because `constant_pool_count` is at most 65,535 and counts one extra slot ([section 4.1](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-4.html#jvms-4.1)) | 55,509 | 37,544 | At most 150 functions per class. The widest shape uses 85% of the pool |
| Methods per class, with synthetic methods | 65,535 | 300 | 302 | Each function adds one restart lambda. No `$default` method is created |
| Fields per class | 65,535 | 0 | 0 | The plugin creates no field |
| Direct superinterfaces | 65,535 | 0 | 0 | The plugin adds none |
| `max_locals` | 65,535 | 148 | 265 | Follows the parameter limit |
| `max_stack` | 65,535 | 135 | 253 | Follows the parameter limit |
| Parameter units per method | 255 | 136 | 254 | At most 118 parameters. The widest method is the synthetic restart lambda |
| `code_length` per method | 65,535, with a ceiling of 32,767 here | 9,772 | 10,519 | The ceiling is half the limit, because tools can add code later |
| Bytes of one `CONSTANT_Utf8_info` | 65,535 | 65,535 | 65,534 | The longest entry is a chunk of Kotlin metadata, which the compiler splits. Names are capped below |
| Array dimensions | 255 | 0 | 0 | No created signature has an array type |

A metadata entry of exactly 65,535 bytes is safe. The length field of `CONSTANT_Utf8_info` is two bytes, so [section 4.4.7 of the JVM specification](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-4.html#jvms-4.4.7) allows 65,535 bytes. More metadata cannot make one entry longer: `bytesToStrings` in `utfEncoding.kt` of Kotlin 2.4.21 starts a new string once the current one reaches 65,534 bytes, and one more character adds at most 2 bytes. For all seven shapes, the committed test prints the longest entry of the class next to the longest chunk of its `@Metadata` `d1` value, checks that the JVM loads the class, and checks that a second compile resolves a created function from that metadata.

The parameter limit comes from the worst shape. All optional `Long` or `Double` parameters compile and load at 118. At 119 the compile succeeds and the class fails to load with `ClassFormatError: Too many arguments in method signature`, so the limit has to be a compile error. Required wide parameters stop at 120, and one-slot kinds, which are all the plugin creates today, stop at 222.

The function limit comes from the constant pool. At 118 optional text parameters with a different 64 character name in every function and `sourceInformation` off, 178 functions compile and load, and 179 fail with `Class too large`. The widest shape, required slots with a text argument and `sourceInformation=true`, uses 55,509 of the 65,534 entries at 150 functions. It compiles and loads at 177 functions and fails with `Class too large` at 178. Shared parameter names reach 500, but a catalog can hold different names, so 500 is not safe. The limit is 150, which leaves room for the extra constants of the kinds T048 adds. 150 functions also pass with 255 character names on the wide twin.

Largest method of one created bridge, in bytes after the Compose compiler has run:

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

## R17. The catalog is build time only

Decision: the owner said "We don't need the catalog at the runtime, as we will use it only during the build time to generate the types." So the catalog model, its validation, the manifest and part reader and writer and the index live in a JVM library, `catalog-model`, that `tooling` and `compiler-plugin` depend on. `gradle-plugin` and `toolchain-plugin` depend on it too, only for the compiler plugin's id and option names. `core`, `consumer` and `producer` never depend on it. `core` keeps `CatalogVersion` (a label), `ValueKind` (the kinds of values), the two annotations, the handshake, the messages, the connection and `DataValue`. `catalog-model` depends on `core` for `CatalogVersion`, `ValueKind`, `Fingerprint` and the identifier rule, so each has one definition. `ValueKind` is in `core` because the producer needs it at run time to declare and check callback arguments, and `catalog-model` needs it for parameters; one list of kinds serves both, and neither module defines its own.

Rationale: principle II asks for one definition of everything both sides agree on. The catalog format still has one definition, in `catalog-model`. Keeping it in `core` would put its JSON reader and validation in every app and every server at run time, where nothing uses them. The plan records this in Complexity Tracking.

The fingerprint (`Fingerprint.of`, in `core.fingerprint`) first lived in `catalog-model` with the rest and moved to `core` with [#251](https://github.com/dev-tonholo/ssr-compose/issues/251). It is no longer only a build-time step: the producer has to check each font file against its fingerprint at start ([contracts/font-bundle.md](contracts/font-bundle.md)) and to name each font it makes from bytes by it ([ADR 0029](../../docs/adr/0029-one-font-resolver-keyed-by-file-fingerprint.md)), and it may depend on `core` only. `catalog-model` and `tooling` call the same function, so there is one definition. The cost is that every app and server now ships it, and the app does not call it. It adds no dependency: its JVM and Android code each call the platform's `MessageDigest`.

Consequences: the running producer cannot look anything up in a catalog. It checks the session's catalog version against the versions it has screens for (R10), and callback arguments against the kinds and the conversion in the bridge's `Callback` (R8).

Catalog code written in `core` before this decision is moved into `catalog-model` by T113, except `ValueKind`, which stays in `core` and moves from `core/catalog/` to `core/data/`.

## R18. Server bridge kinds, choice enums and ConsumerComponent (T048 design)

Complete design for T048 (issue #52), settled on 2026-11-19 and approved by the owner on 2026-11-19 with the `@InternalSsrComposeApi` opt-in annotation for generated-code entry points. It covers value, choice and list bridge parameters, per-module choice enums, the final `ConsumerComponent` contract, the opt-in boundary, and JVM 17 class file limits. The architecture decision for enum placement lives in [ADR 0010](../../docs/adr/0010-per-module-choice-enums-in-bridge-subpackage.md) (Accepted).

### 1. Boundaries

- `core`: unchanged. `DataValue`, `ValueKind`, `CatalogVersion` and `PlacedComponent` already provide the exact runtime model.
- `consumer` and `compiler-plugin/.../compiler/consumer/`: unchanged. T048 does not touch either path, so it stays isolated from open PR #190 and parallel consumer-checker work.
- `catalog-model`: adds one compiler plugin option constant, `BRIDGE_MODULE = "bridgeModule"`, in `options/CompilerPluginOptions.kt`. Catalog bundle format v1 and binary index format v1 do not change.
- `producer`: owns `ConsumerComponent`, its internal `PlacedNode.Component` and `PlacedNodeContent` mapping, five small public list-conversion helpers (`textListValue`, `wholeListValue`, `decimalListValue`, `flagListValue`, `choiceListValue`), and the `@InternalSsrComposeApi` opt-in annotation marking compiler-bridge entry points. `producer` knows nothing about `catalog-model` or generated enum classes (`choiceListValue` accepts `List<Enum<*>>`). T050 owns `LocalConsumer` and keeps T025's array `ConsumerComponent` unchanged on purpose; T048 Slice 1 replaces that stand-in entry point cleanly after T050 merges, without touching `LocalConsumer.kt`.
- `compiler-plugin/.../compiler/producer/`: owns `bridgeModule` option parsing, `BridgeEnumPackageRule`, `BridgeLimits` (including `MAX_CHOICE_ENTRIES = 2_000` and enum package overlap checks), on-demand choice list selection, FIR `internal enum class` generation and friend reuse, FIR/IR mapping for all value, choice and list kinds, and `RefusedBridgeCheckers` for refused choice enums. It does not depend on `producer` in `main` (only in `test`, as today) and emits references only to `core`, `producer` and the Kotlin standard library.
- `gradle-plugin`: adds optional `moduleName: Property<String>` to `ProducerSettings` and passes `bridgeModule` as a normal `SubpluginOption` in `SsrSubpluginOptions` for every producer compilation (`main` and `test` receive the same value). T101 later passes the same `bridgeModule` option from the Kotlin toolchain plugin using the same relative-path rule.

### 2. Interfaces and contracts

#### ConsumerComponent and PlacedNode.Component (`producer`)

The final public signature in [contracts/producer-api.md](contracts/producer-api.md#what-a-bridge-function-is) is:

```kotlin
@Composable
public fun ConsumerComponent(
    catalogVersion: CatalogVersion,
    name: String,
    values: ImmutableMap<String, DataValue?> = persistentMapOf(),
    callbacks: ImmutableMap<String, Callback?> = persistentMapOf(),
    slots: ImmutableMap<String, (@Composable () -> Unit)?> = persistentMapOf(),
)
```

The maps were plain `Map`s with `emptyMap()` defaults until [R21](#r21-immutable-collections-for-ui-inputs-294) (#294, [ADR 0033](../../docs/adr/0033-ui-inputs-use-immutable-collections.md)) made them `ImmutableMap`s, so that the call's parameters are stable. R21's slice B changes the code and the bridge body generator, which builds them with `persistentMapOf`.

Because `Callback` does not exist until T065 (US2), T048 Slice 1 deletes the T025 eight-parameter parallel-array stand-in (`valueNames`/`values: Array<String?>`, `actionNames`/`actions: Array<RemoteAction1<String>>`, `slotNames`/`slots`) with no deprecated overload kept, and introduces the map-based entry point with a transitional `actions` map parameter:

```kotlin
@Composable
public fun ConsumerComponent(
    catalogVersion: CatalogVersion,
    name: String,
    values: ImmutableMap<String, DataValue?> = persistentMapOf(),
    actions: ImmutableMap<String, RemoteAction1<String>?> = persistentMapOf(),
    slots: ImmutableMap<String, (@Composable () -> Unit)?> = persistentMapOf(),
)
```

When T065 and T066 land in US2, `actions: ImmutableMap<String, RemoteAction1<String>?> = persistentMapOf()` is replaced in place by `callbacks: ImmutableMap<String, Callback?> = persistentMapOf()`. Every requirement from T038 holds immediately in US1:

- `catalogVersion` uses `CatalogVersion` (`@JvmInline value class` in `core`), giving type safety and `CatalogVersion` validation with zero runtime allocation overhead.
- Each map keeps insertion order, so callers build it with `persistentMapOf` or `toImmutableMap()`, never a hash map (R21).
- `values` keeps insertion order and drops entries whose value is `null` (an optional parameter not given is absent from `PlacedComponent.values`, FR-062). Entries whose value is `DataValue.None` are kept (a required nullable parameter explicitly given `null` is sent as `DataValue.None`).
- `actions` (and later `callbacks`) drops entries whose value is `null`, so an optional callback not given is absent (FR-062).
- `slots` drops entries whose value is `null`, so an optional slot not given emits no `PlacedNode.Slot` child and is absent from `PlacedComponent.slots` (FR-062).

Matching internal `PlacedNode.Component` in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/PlacedNode.kt`:

- `val name: String`
- `val catalogVersion: CatalogVersion`
- `var values: Map<String, DataValue> = emptyMap()`
- `var actions: Map<String, RemoteAction1<String>> = emptyMap()` (replaced by `callbacks: Map<String, Callback>` in T065/T067)

`PlacedNodeContent.kt` passes `values = values` directly to `PlacedComponent`, removing the T025 `DataValue.Text` wrapper.

#### List conversion helpers (`producer`)

Probe C below proved that inlining `list.map { DataValue.Text(it) }` in bridge bodies crashes compilation (`Class too large`, constant pool overflow above 65,535) at 150 functions of 118 list parameters and reaches 29,565 bytes per method. Five public top-level helpers in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/ListValues.kt` keep both hand-written and generated bridges small and readable:

```kotlin
public fun textListValue(items: List<String>): DataValue.ListValue
public fun wholeListValue(items: List<Long>): DataValue.ListValue
public fun decimalListValue(items: List<Double>): DataValue.ListValue
public fun flagListValue(items: List<Boolean>): DataValue.ListValue
public fun choiceListValue(items: List<Enum<*>>): DataValue.ListValue
```

Distinct names avoid JVM erasure clashes on `List<*>` without `@JvmName`, need no `GETSTATIC` receiver in bytecode, and give unambiguous single-symbol IR lookups.

#### Opt-in annotation for generated-code entry points (`producer`)

Public `producer` declarations that exist only for compiler-generated and hand-written bridges carry `@InternalSsrComposeApi`, declared in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/InternalSsrComposeApi.kt`:

```kotlin
@RequiresOptIn(
    level = RequiresOptIn.Level.WARNING,
    message = "Intended for compiler-generated and hand-written SSR Compose bridges. " +
        "Opt in explicitly with @OptIn(InternalSsrComposeApi::class) if calling by hand.",
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY)
public annotation class InternalSsrComposeApi
```

- Level: `RequiresOptIn.Level.WARNING`. Hand calls without opt-in emit a clear compiler warning (and fail under `-Werror`), keeping hand-written bridges usable (FR-024) while flagging direct use, matching the owner's stated preference.
- What carries `@InternalSsrComposeApi`: `ConsumerComponent`, `textListValue`, `wholeListValue`, `decimalListValue`, `flagListValue`, `choiceListValue`, `UnplaceableBridge` (which `contracts/producer-api.md` already forbids developers from writing), and `Callback` with its value readers when T065 introduces them in US2.
- What does NOT carry `@InternalSsrComposeApi`: `Producer` and its builder, `ProducerLimits`, `ProducerObserver`, `LocalConsumer` and `Consumer`, `RemoteAction0` to `RemoteAction4` (server developers pass lambdas and may name these types in screen helpers), and `InternalSsrComposeApi` itself.
- How the compiler plugin adds the opt-in in FIR and IR: in `BridgeDeclarationGenerator.generateFunctions`, when `session.dependenciesSymbolProvider.getClassLikeSymbolByClassId(ProducerNames.internalSsrComposeApi) != null` (skipping cleanly on compilations without `producer`, such as KMP shared metadata compilations), attach `@OptIn(InternalSsrComposeApi::class)` to each generated bridge `FirNamedFunction` using `buildAnnotation` targeting `ClassId(FqName("kotlin"), Name.identifier("OptIn"))` with `markerClass = [InternalSsrComposeApi::class]` (`buildCollectionLiteral` over `buildGetClassCall` and `buildResolvedQualifier`). Never attach `@InternalSsrComposeApi` itself to a generated bridge, or opt-in would propagate to server callers. `BridgeBodyGenerator` in IR needs no extra annotation because `kotlin.OptIn` has `AnnotationRetention.SOURCE` and is not emitted into `.class` files (zero constant pool slots, zero code bytes).
- How hand-written bridges and tests opt in: hand-written bridges and tests that call `ConsumerComponent`, the list helpers, or `@UnplaceableBridge` directly opt in locally with `@OptIn(InternalSsrComposeApi::class)` on the function or `@file:OptIn(InternalSsrComposeApi::class)` on the test file. Never set a module-wide `compilerOptions.optIn` for `InternalSsrComposeApi` in `compiler-plugin` test compilations or server builds, so tests prove that server callers of generated bridges compile cleanly under `-Werror` with no opt-in of their own.

#### Parameter kind mapping

Each `Parameter.Value(name, kind, required, nullable)` maps to a Kotlin bridge parameter type and a `DataValue?` expression passed inside `values = mapOf(...)` (or `emptyMap()` when a component has zero value parameters):

| Catalog kind | `ValueKind` | Required, not nullable | Required, nullable | Optional (`required = false`) |
|---|---|---|---|---|
| `text` | `Text` | `String` -> `DataValue.Text(p)` | `String?` -> `if (p != null) DataValue.Text(p) else DataValue.None` | `String? = null` -> `if (p != null) DataValue.Text(p) else null` |
| `whole` | `Whole` | `Long` -> `DataValue.WholeNumber(p)` | `Long?` -> `if (p != null) DataValue.WholeNumber(p) else DataValue.None` | `Long? = null` -> `if (p != null) DataValue.WholeNumber(p) else null` |
| `decimal` | `Decimal` | `Double` -> `DataValue.DecimalNumber(p)` | `Double?` -> `if (p != null) DataValue.DecimalNumber(p) else DataValue.None` | `Double? = null` -> `if (p != null) DataValue.DecimalNumber(p) else null` |
| `flag` | `Flag` | `Boolean` -> `DataValue.Flag(p)` | `Boolean?` -> `if (p != null) DataValue.Flag(p) else DataValue.None` | `Boolean? = null` -> `if (p != null) DataValue.Flag(p) else null` |
| `choice` | `Choice(listName)` | `<Enum>` -> `DataValue.Choice(p.name)` | `<Enum>?` -> `if (p != null) DataValue.Choice(p.name) else DataValue.None` | `<Enum>? = null` -> `if (p != null) DataValue.Choice(p.name) else null` |
| `list` of `text` | `ListOf(Text)` | `List<String>` -> `textListValue(p)` | `List<String>?` -> `if (p != null) textListValue(p) else DataValue.None` | `List<String>? = null` -> `if (p != null) textListValue(p) else null` |
| `list` of `whole` | `ListOf(Whole)` | `List<Long>` -> `wholeListValue(p)` | `List<Long>?` -> `if (p != null) wholeListValue(p) else DataValue.None` | `List<Long>? = null` -> `if (p != null) wholeListValue(p) else null` |
| `list` of `decimal` | `ListOf(Decimal)` | `List<Double>` -> `decimalListValue(p)` | `List<Double>?` -> `if (p != null) decimalListValue(p) else DataValue.None` | `List<Double>? = null` -> `if (p != null) decimalListValue(p) else null` |
| `list` of `flag` | `ListOf(Flag)` | `List<Boolean>` -> `flagListValue(p)` | `List<Boolean>?` -> `if (p != null) flagListValue(p) else DataValue.None` | `List<Boolean>? = null` -> `if (p != null) flagListValue(p) else null` |
| `list` of `choice` | `ListOf(Choice(listName))` | `List<<Enum>>` -> `choiceListValue(p)` | `List<<Enum>>?` -> `if (p != null) choiceListValue(p) else DataValue.None` | `List<<Enum>>? = null` -> `if (p != null) choiceListValue(p) else null` |

Notes on this mapping:

- Catalog format v1 collapses `Int` and `Long` into `whole`, and `Float` and `Double` into `decimal`, with no bit-width field. Bridges therefore use `Long` and `Double`, matching `DataValue.WholeNumber`, `DataValue.DecimalNumber`, `PlacedComponentScope.whole` and `PlacedComponentScope.decimal`. Callers with `Int` or `Float` state pass `.toLong()` or `.toDouble()`, or use `mutableLongStateOf` and `mutableDoubleStateOf`.
- List elements have no nullability flag in `ValueKind.ListOf`, so list element types in bridges are always non-null.
- For a parameter that is both optional and nullable (`required = false, nullable = true`), `null` means omitted and the app's default applies, as [contracts/producer-api.md](contracts/producer-api.md#what-a-bridge-gives-the-producer-for-one-callback) already documents.
- In IR, when `p` is nullable (`Long?`, `Double?`, `Boolean?`, `String?`, `<Enum>?`, `List<T>?`), the non-null branch of `irIfNull` applies `IrTypeOperator.IMPLICIT_NOTNULL` to `irGet(p)` with the non-null `IrType`, so the JVM backend unboxes primitive wrappers (`Long?` -> `long`, `Double?` -> `double`, `Boolean?` -> `boolean`) cleanly. The whole `if` expression goes into a temporary before `mapOf`, for optional and required nullable values alike (see class file size in section 4).
- Existing T025 slot and action support stays as is until T066 and T076. The `@Composable` type attribute on `ComposableFunction0<Unit>?` (R8a open question) is kept so K2 Compose checkers treat generated slot parameters identically to hand-written `(@Composable () -> Unit)?`.

#### Enum design, module name rule and compiler option

- Location and visibility: each choice list `<ChoiceName>` in a held catalog becomes a top-level `internal enum class <ChoiceName>` in the subpackage `<bridgePackage>.<moduleSegment>`, with `ClassId(FqName("$bridgePackage.$moduleSegment"), Name.identifier(choiceName))`. Its entries have `Visibilities.Public` and `EffectiveVisibility.Internal`; `values()`, `valueOf(String)` and `entries` inherit `EffectiveVisibility.Internal` from `owner.resolvedStatus` via `EnumClassUtils.kt`; its primary constructor is `Visibilities.Private`.
- Import shape: a server developer imports bridge functions from `<bridgePackage>` and choice enums from `<bridgePackage>.<moduleSegment>`, identically in `main` and `test`:

```kotlin
import com.example.app.bridge.v3.Greeting
import com.example.app.bridge.v3.server.Style

@Composable
fun CheckoutScreen() {
    Greeting(title = "Order 42", style = Style.titleLarge)
}
```

- Separation across catalogs in one module: each held catalog has a distinct `bridgePackage` (case-insensitive check in `BridgeLimits.sharedPackageProblems`), so catalog `"2"` (`com.example.app.bridge.v2.server.Style`) and catalog `"3"` (`com.example.app.bridge.v3.server.Style`) live in different packages and can be imported together with Kotlin import aliases. `BridgeLimits` also rejects any configuration where one catalog's `<bridgePackage>.<moduleSegment>` equals another catalog's `bridgePackage` or `<bridgePackage>.<moduleSegment>` (case-insensitively).
- Separation across modules: two modules `:checkout` and `:billing` holding the same catalog write `.../checkout/Style.class` and `.../billing/Style.class`, with zero `.class` path overlap even when their catalogs define different entries for `Style`.
- Derivation of `<moduleSegment>` and `bridgeModule` option: `catalog-model` defines `CompilerPluginOptions.BRIDGE_MODULE = "bridgeModule"`. `gradle-plugin` adds optional `moduleName: Property<String>` to `ProducerSettings` (`ssrCompose { producer { moduleName = "..." } }`). When unset, `gradle-plugin` derives it from `project.path` (and T101 derives it from the toolchain relative module folder path), never from `project.name` or `CommonConfigurationKeys.MODULE_NAME` (whose Gradle value is `"$group:$projectName"` in Kotlin 2.4.21, `klibUtils.kt`, and adds `_test` in test compilations). Normalization rule: lowercase with `Locale.ROOT`, replace every run of characters outside ASCII `a`..`z` and `0`..`9` with one `_`, trim leading and trailing `_`, and map an empty result (`:` root) to `"root"`. When bare `kotlinc` or compile tests omit `bridgeModule`, the compiler plugin normalizes `CommonConfigurationKeys.MODULE_NAME` with the same rule. `BridgeLimits` validates the resulting segment: 1 to 64 ASCII characters (`a`..`z`, `0`..`9`, `_`), starts with `a`..`z`, not a Kotlin hard keyword, and not a Windows device name (`con`, `prn`, `aux`, `nul`, `com1`..`com9`, `lpt1`..`lpt9`). An invalid segment fails compilation with a clear message telling the developer how to set `producer { moduleName = "..." }`. `bridgeModule` is passed as a normal `SubpluginOption` (no machine path, build-cache safe, invalidates compilation when changed).
- Sharing between `main` and `test`: both `main` and `test` of one module receive the exact same `bridgeModule` value (from `project.path` or `producer { moduleName }`), while keeping different `CommonConfigurationKeys.MODULE_NAME` values (`checkout` vs `checkout_test`) so `BridgeClassRule` keeps bridge function facade classes separate. In `BridgeDeclarationGenerator`, before declaring `enumClassId`, the plugin checks `val existing = session.dependenciesSymbolProvider.getClassLikeSymbolByClassId(enumClassId)`:
  1. `existing != null` and `existing.moduleData` is in `session.moduleData.friendDependencies` or `session.moduleData.allDependsOnDependencies`: skip declaring `enumClassId` and reuse the existing friend enum. `test` calls both `main`'s screens and `test`'s direct bridges with one `Style` type and writes no duplicate `Style.class`.
  2. `existing == null`: declare `internal enum class` in this compilation. If only `test` uses a choice list `Tone` that `main` never used, `test` declares `Tone` in the same subpackage.
  3. `existing != null` and `existing.moduleData` is NOT in `friendDependencies` or `allDependsOnDependencies`: another non-friend module on the classpath already defines `<bridgePackage>.<moduleSegment>.<ChoiceName>`. Do not shadow it; record a collision error naming the choice list, package and `producer { moduleName = "..." }`, reported by a FIR checker when referenced or when any bridge using it is called.
- Which choice lists and entries are created: a choice list is selected for creation only when a created named component uses it (in a `Choice` or `ListOf(Choice)` parameter) OR when `SourceNameScan` finds its name in the module's source files (added to the single `HashSet<String>` of scanned names with zero extra file reads). For every selected choice list, ALL entries are created in catalog declaration order. Unused choice lists are skipped, preserving SC-016.

### 3. Data flow

1. Configuration (`gradle-plugin` -> `SsrCommandLineProcessor` -> `BridgeRequest`): `SsrSubpluginOptions` resolves `bridgeModule` once per project (same for `main` and `test`), passes it as `SubpluginOption`, and keeps `sourceFolder` and `excludedSources` as `InternalSubpluginOption`. `BridgeRequest` carries `catalogs`, `sourceRoots`, `excludedSources`, `moduleName` (compilation name for `BridgeClassRule`) and `bridgeModule` (enum subpackage segment).
2. Load and validate (`BridgeCatalogLoader` -> `NamedBridgeComponents`): validate catalog options, shared `bridgePackage`s, `bridgeModule` syntax, and enum-package overlap with other catalogs' `bridgePackage`s. Any option or unreadable-index problem reports a compiler `ERROR` and registers no bridge extensions.
3. Single-pass source scan (`SourceNameScan`): collect `allComponentNames + allChoiceNames` across held indexes and scan source roots once.
4. On-demand decode and refusal (`NamedBridgeComponents`): for each held catalog, decode only named components. Collect choice lists used by those components plus choice lists named directly in source. Check `MAX_PARAMETERS` (118), `MAX_FUNCTIONS_PER_CLASS` (150), supported parameter kinds, and `MAX_CHOICE_ENTRIES` (2,000). A component that uses a choice list over 2,000 entries is refused with a clear message naming component, parameter, choice list and limit; an oversized choice list is not declared and its refusal is stored in `BridgeCatalog.enumRefusals`. Unused oversized choice lists produce no error.
5. FIR declaration (`BridgeDeclarationGenerator`): `hasPackage` matches `catalog.enumPackage.startsWith(packageFqName)` (which covers `bridgePackage` and all prefixes). `getTopLevelClassIds` returns only selected choice lists not already present in `friendDependencies`/`allDependsOnDependencies` and not colliding with non-friend classpath classes. `generateTopLevelClassLikeDeclaration` creates each `internal enum class` with all `FirEnumEntry` declarations (R3 workaround). `generateFunctions` creates each `internal` `@Composable` bridge function with `BridgeParameter.coneType()`, `hasDefaultValue = !parameter.isRequired`, and `@OptIn(InternalSsrComposeApi::class)` when `InternalSsrComposeApi` is on the classpath.
6. FIR refusal checks (`RefusedBridgeCheckers` and collision check): imports, calls, references or type qualifiers targeting a refused component or a refused/colliding choice enum report `BridgeDiagnostics.UNPLACEABLE_COMPONENT` (or a dedicated refusal diagnostic) with the refusal reason. Mentions in comments or strings stay silent.
7. IR generation (`BridgeIrGenerationExtension` -> `BridgeBodyGenerator`): `PluginOrderGuard` runs first (if Compose ran first, report `PLUGIN_ORDER` and stop). `visitConstructor` and `visitEnumEntry` populate generated enum constructors and entry initializers. `visitSimpleFunction` sets optional parameter defaults to `null` and emits either `error(unplaceableMessage)` or `ConsumerComponent(catalogVersion = CatalogVersion(key.catalogVersion), name = component.name, values = ..., actions = ..., slots = ...)`.
8. Runtime (`ConsumerComponent` -> `PlacedNode` -> `PlacedNodeContent`): `ConsumerComponent` strips `null` entries from `values`, `actions` and `slots` while preserving `DataValue.None` and insertion order, updates `PlacedNode.Component`, and `toPlacedComponent()` emits `PlacedComponent(name, values, slots)` directly.

### 4. Constraints and non-functional requirements

All numbers below were measured on 2026-11-19 on macOS, JetBrains Runtime 25.0.4, Kotlin 2.4.21, Compose compiler 2.4.21, Compose runtime 1.12.1 (from `1.12.2` Multiplatform), JVM target 17 (`majorVersion = 61`), using throwaway probes outside tracked files (`probe_limits.py`, `probe_limits2.py`, `probe_plugin.py`, `probe_150.py`, `probe_optin.py`).

#### Opt-in annotation probe (Probe D)

Probed on Kotlin 2.4.21 + Compose 2.4.21 with both `RequiresOptIn.Level.WARNING` and `RequiresOptIn.Level.ERROR` on `ConsumerComponent`, `textListValue` and `UnplaceableBridge`:

- Hand-written caller without `@OptIn`: produced 3 warnings at `Level.WARNING` (exit 0 without `-Werror`, exit 1 with `-Werror`) and 3 errors at `Level.ERROR` (exit 1 without `-Werror`), one each on `@UnplaceableBridge`, `ConsumerComponent` and `textListValue`.
- Hand-written caller with `@OptIn(InternalSsrComposeApi::class)`: compiled with exit 0 under `-Werror` at both levels.
- Server caller calling a generated bridge function under `-Werror` with no opt-in of its own: compiled with exit 0 at both levels, both when the plugin attached `@OptIn(InternalSsrComposeApi::class)` in FIR (`addOptIn = true`) and when it did not (`addOptIn = false`). On Kotlin 2.4.21, FIR opt-in checkers run on user source files and do not check plugin-generated IR bodies or synthetic plugin files; attaching `@OptIn(InternalSsrComposeApi::class)` in FIR still keeps the FIR declaration properly opted-in (including for `@UnplaceableBridge`) and guards against future compiler or IDE checkers inspecting generated FIR declarations.
- Bytecode check (`javap -v` on `Bridge0_serverKt.class`): `kotlin/OptIn` is absent from the `.class` file (`AnnotationRetention.SOURCE`), while `UnplaceableBridge` is present (`AnnotationRetention.BINARY`), confirming zero constant pool slots and zero bytecode cost from `@OptIn`.

#### Enum static initializer and constant pool limits (Probes A1, A1b and B)

Each enum entry beyond index 127 adds 16 bytes to `<clinit>`, 8 bytes to `$values` and 4 constant pool entries (measured with 64-character distinct entry names):

| Entries | Constant pool (max 65,535) | Fields (max 65,535) | `<clinit>` bytes (ceiling 32,767 / max 65,535) | `$values` bytes | Result |
|---|---|---|---|---|---|
| 100 (hand-written) | 478 | 102 | 1,513 | 702 | Compiles |
| 1,000 (hand-written) | 4,078 | 1,002 | 15,885 | 7,875 | Compiles |
| 2,000 (hand-written) | 8,078 | 2,002 | 31,885 | 15,875 | Compiles |
| 2,000 (plugin-generated, Probe B) | 8,078 | 2,002 | 31,885 | 15,875 | Compiles and loads (`entries.size == 2000`) |
| 2,055 (hand-written) | 8,298 | 2,057 | 32,765 | 16,315 | Last count within 32,767 ceiling |
| 2,056 (hand-written) | 8,302 | 2,058 | 32,781 | 16,323 | Exceeds 32,767 ceiling |
| 4,103 (hand-written) | 16,490 | 4,105 | 65,533 | 32,699 | Last count within JVM 65,535 limit |
| 4,104 (hand-written) | - | - | > 65,535 | - | Compiler crash (`Error generating class file`) |

`<clinit>` `code_length` is the binding JVM limit, not the constant pool (which is at 12.3% at 2,000 entries). Setting `BridgeLimits.MAX_CHOICE_ENTRIES = 2_000` gives 882 bytes of margin below our 32,767 ceiling and 33,650 bytes below the JVM hard limit.

#### Bridge method and 150x118 class limits with new kinds (Probes A2 and C)

Measured with `ConsumerComponent(CatalogVersion("1"), name, values = mapOf(...))`, 150 functions per class, 118 parameters per function, distinct 64-character parameter names and `sourceInformation=true`:

| Shape (150 functions x 118 parameters) | Constant pool (max 65,535) | Methods | Max `code_length` (ceiling 32,767) | Max `parameterUnits` (max 255) | `arrayDimensions` | `max_locals` | Longest UTF-8 |
|---|---|---|---|---|---|---|---|
| Required `Long` | 55,709 | 300 | 7,228 | 250 | 0 | 262 | 65,535 |
| Required nullable `Long?` (`DataValue.None`) | 55,723 | 300 | 9,119 | 132 | 0 | 144 | 65,535 |
| Optional `Long? = null` | 55,730 | 300 | 11,684 | 136 | 0 | 148 | 65,534 |
| Required `Choice` | 55,728 | 300 | 8,971 | 132 | 0 | 144 | 65,535 |
| Optional `Choice? = null` | 55,736 | 300 | 13,930 | 136 | 0 | 148 | 65,534 |
| Required `List<Choice>` (helper) | 55,732 | 300 | 9,887 | 132 | 0 | 144 | 65,535 |
| Optional `List<Choice>? = null` (helper) | 55,734 | 300 | 13,242 | 136 | 0 | 148 | 65,534 |
| Optional `List<String>? = null` (helper) | 55,733 | 300 | 13,242 | 136 | 0 | 148 | 65,534 |
| Optional `List<String>? = null` (inline `.map`) | > 65,535 | - | 29,565 (1 fn) | 136 | 0 | 282 | - (crashes at 150 fns) |

Probe A2 also compared `mapOf(...)` against parallel `arrayOf(names), arrayOf(values)` at 118 parameters: `mapOf` was 217 to 460 bytes smaller per method across every shape (`req_Long` 7,134 vs 7,594; `opt_Long` 11,596 vs 11,813; `opt_ListText_helper` 13,153 vs 13,373). `Double` matched `Long` identically (`req_Double` 250 units, `opt_Double` 136 units), and `Boolean` used 132/136 units. These byte counts were measured with inline branches. With temporaries, T048 Slice 1 measured the whole class of one 118-parameter bridge at 94 KB with `mapOf`, against 89 KB for the T025 arrays.

- Both `MAX_PARAMETERS = 118` and `MAX_FUNCTIONS_PER_CLASS = 150` hold for the constant pool and `code_length` of every new kind when list helpers are used. The optional and required nullable rows above were measured with inline branches. Class file size for the new kinds is unproven until recheck item 2.
- Class file size: every value whose expression branches, optional or required nullable, of every kind, goes into a temporary before the `mapOf(...)` call. A branch evaluated inside the `mapOf` arguments, with the vararg array on the operand stack, makes the JVM write a full stack map frame that lists every local, once per branch. Measured by T048 Slice 1 on 2026-11-19 with `javap` on one bridge of 118 optional text parameters: 187 KB with the branches inline (356 full frames), 94 KB with temporaries (122 full frames), and 89 KB for the T025 array body on `80d61eed`. At 150 functions the inline form wrote a 26.7 MB class (27.9 MB with source information), which the compiler cannot read back: IntelliJ's file loader refuses files over about 20 MB with `FileTooBigException`. Probes A2 and C did not measure the class file size.
- `arrayDimensions` is 0 for all `List<T>` parameters because `List<T>` erases to `java.util.List`.
- SC-016 (2 seconds on 20,000 components): adding choice list names to the single `SourceNameScan` pass adds no file I/O, and decoding only used choice lists creates only the enums the module references. Trade-off: full re-verification on the real plugin runs in `:compiler-plugin:scaleTest`.
- Build cache relocatability: `bridgeModule` holds only a normalized identifier (no paths or timestamps).

#### Recheck plan T048 must execute on the real plugin

1. Extend `BridgeLimitsTest.SHAPES` (unit tests, 118 parameters) with required, optional and required-nullable `Whole`, `Decimal`, `Flag`, `Choice`, `ListOf(Text)` and `ListOf(Choice)`, asserting JVM major version 61, class load, `codeLength <= 32_767`, `parameterUnits <= 255` and `arrayDimensions == 0`.
2. Extend `BridgeLimitsTest.WIDEST_SHAPES` (`scaleTest`, 150 functions x 118 parameters, `sourceInformation` false and true) with required `Whole`, required nullable `Whole`, optional `Choice`, optional `ListOf(Choice)` and mixed new kinds, asserting all JVM limits and `assertMetadataReadsBack`, and record the real plugin numbers in R16. Measure the class file size next to the constant pool and `code_length`: the read-back compile fails above about 20 MB.
3. Add enum limit tests in `BridgeLimitsTest`: 2,000 entries with 64-character names compiles, loads and stays within `<clinit> <= 32_767` and `constantPoolCount <= 65_535`; 2,001 entries fails cleanly when used and passes when unused or only in comments; 64 three-byte character choice name fits in 255 byte file name; invalid `bridgeModule` values and enum-package overlaps fail cleanly.
4. Re-run `:compiler-plugin:scaleTest` and update R16's real plugin numbers and "Not checked" list.

### 5. Invariants

- Every bridge function and choice enum created for a server module is `internal`; another module without `friendPaths` cannot call the bridge or reference the enum (`TwoModuleBridgeTest`).
- Two server modules with distinct `bridgeModule` values holding the same catalog and `bridgePackage`, even with different entries for one choice list, write disjoint `.class` paths and run together on one classpath without `NoSuchFieldError` (`TwoModuleBridgeTest`).
- `main` and `test` of one module share one `Class<*>` for every choice enum compiled in `main`, and `test` writes no duplicate `.class` file for it (`NamedBridgeCreationTest` and Gradle TestKit test).
- Every created choice enum contains all entries of its choice list in exact catalog declaration order (`BridgeGenerationTest`).
- A required nullable parameter passed `null` produces `DataValue.None` in `PlacedComponent.values`; an omitted or `null` optional parameter (value, choice, list, action/callback, slot) is absent from `PlacedComponent` (`ConsumerComponentTest`, `BridgeCompositionTest`).
- Created bridge code references only `core`, `producer` and Kotlin stdlib types, never `catalog-model` or `consumer` (`BridgeGenerationTest` and Gradle dependency check).
- Server screens calling generated bridges compile cleanly under `-Werror` with no opt-in, while hand calls to `ConsumerComponent`, list helpers or `@UnplaceableBridge` emit an opt-in warning unless annotated with `@OptIn(InternalSsrComposeApi::class)` (`InternalSsrComposeApiTest`).
- Every generated class file targets JVM 17 (version 61) and stays within `constant_pool_count <= 65_535`, `code_length <= 32_767`, `parameterUnits <= 255`, `arrayDimensions == 0`, a class file size below 10 MB (half the read-back limit of about 20 MB), and 255 byte path segments (`BridgeLimitsTest` and `scaleTest`).
- No change in `core`, `consumer`, or `compiler-plugin/.../compiler/consumer/` (`git diff --stat`).

### 6. Risks and edge cases

- Gradle incremental compilation when `main` begins using an enum previously generated only by `test`: Probe B proved fresh `K2JVMCompiler` compilations reuse `main`'s enum and emit no `Style.class` in `test`, but Gradle's incremental compiler deleting a previously written `test/classes/.../Style.class` is unproven. T048 must add a Gradle TestKit incremental test covering that transition.
- Two independent modules whose paths normalize to the same `<moduleSegment>` (`:my-app` and `:my_app`): if one depends on the other, the non-friend classpath collision check catches it at compile time; if neither depends on the other and both land on one runtime classpath, they share the same enum `.class` path (same known limit as R16 line 972 for bridge functions). Setting `producer { moduleName = "..." }` resolves it.
- Public screen signatures referencing generated enums: a `public` screen `@Composable fun HomeScreen()` can use `Style` in its body, while a function exposing `Style` in its signature (parameter or return type) must be `internal`, enforced by Kotlin. This is desirable because per-module enums must not leak across module boundaries.
- IDE behavior with generated enums (R3 workaround): unproven in IntelliJ IDEA 2026.3. T106 tracks manual IDE verification; R3 documents the typed-API class-with-constants fallback if a future Kotlin release or IDE breaks `FirEnumEntry` generation.
- `ConsumerComponent` binary compatibility with T050: T050 intentionally keeps T025's array `ConsumerComponent`. T048 Slice 1 must land after T050 (or rebase on T050) and update `ConsumerComponentTest`, `BridgeCompositionTest` and `TwoModuleBridgeTest` in the same slice so every commit builds cleanly.
- Choice list name matching a component name in the same catalog: safe because bridge functions live in `<bridgePackage>` and choice enums live in `<bridgePackage>.<moduleSegment>`.
- `Long` and `Double` narrowing on the consumer side: catalog format v1 does not record `Int` vs `Long` or `Float` vs `Double`. Consumer renderers (T055) and hand-written bindings read `Long`/`Double` from `PlacedComponentScope` and check range when converting to `Int`/`Float`.

### 7. Rejected alternatives

- Nested enums in a module-named outer class (`<bridgePackage>.<ModuleOuter>.<ChoiceName>`): turned down in [ADR 0010](../../docs/adr/0010-per-module-choice-enums-in-bridge-subpackage.md) due to `main`/`test` `NestHost` conflict, 255 byte `<Outer>$<Choice>.class` contention, outer class constant pool limit, PascalCase component name collisions, and untested nested FIR enum generation.
- Top-level `internal typealias <ChoiceName>` in `<bridgePackage>`: turned down in [ADR 0010](../../docs/adr/0010-per-module-choice-enums-in-bridge-subpackage.md) after reading Kotlin 2.4.21 `FrontendFilesForPluginsGenerationPipelinePhase.kt`, which emits `<bridgePackage>/<ChoiceName>Kt.class` for top-level typealiases and reintroduces the cross-module `.class` collision.
- Deriving the enum package from `CommonConfigurationKeys.MODULE_NAME`: turned down in [ADR 0010](../../docs/adr/0010-per-module-choice-enums-in-bridge-subpackage.md) after reading Kotlin Gradle plugin `klibUtils.kt`, which sets `-module-name` to `"$group:$projectName"` and appends `_test` in tests.
- Creating only the enum entries a module mentions in source: turned down because it breaks `main`/`test` sharing when `test` uses another entry, breaks `entries`/`values()`/`valueOf`/exhaustive `when` and ordinals, causes ABI churn on every new entry use, and saves negligible compile time.
- Keeping T025's parallel arrays (`valueNames`/`values`) on `ConsumerComponent`: turned down because Probe A2 measured `mapOf(...)` 217 to 460 bytes smaller per 118-parameter bridge method with inline branches (with temporaries the whole class is 5% larger than with the arrays, see section 4), avoids parallel-array misalignment bugs in hand-written bridges, and matches [contracts/producer-api.md](contracts/producer-api.md).
- Inlining `list.map { DataValue.<Kind>(it) }` in bridge bodies: turned down because Probe C proved it overflows the 65,535 constant pool limit at 150 functions x 118 parameters (`Error generating class file`) and consumes 29,565 / 32,767 bytes per method.
- Generating `Int`/`Long` or `Float`/`Double` overloads per whole/decimal parameter: turned down because $k$ parameters produce $2^k$ overloads, immediately breaking the 150-function class limit.
- `RequiresOptIn.Level.ERROR` on `InternalSsrComposeApi`: turned down in favour of `Level.WARNING` to match the owner's stated warning behavior (`1ccz50n1`) and keep hand-written bridges gentle without `-Werror`; tightening to `ERROR` later is a one-line change if needed.
- Global `compilerOptions.optIn` in `compiler-plugin` tests or server modules: turned down because it would mask accidental opt-in propagation from generated bridges to server callers.

### 8. Slices and delivery plan

Each slice delivers one mechanism, is test-first, buildable, and reviewable alone:

1. Producer `ConsumerComponent` map API, `PlacedNode` with `DataValue` and `CatalogVersion`, `ListValues` helpers, and `@InternalSsrComposeApi` opt-in annotation on `ConsumerComponent`, the five list helpers and `UnplaceableBridge`, plus `@OptIn(InternalSsrComposeApi::class)` on generated bridge functions in FIR (`producer` + update existing `BridgeDeclarationGenerator`, `BridgeBodyGenerator` and `BridgeCompositionTest` so the build stays green). Covers required-nullable `DataValue.None` vs absent `null` for values, actions and slots (T038, FR-062).
2. Scalar value kinds (`Whole` -> `Long`, `Decimal` -> `Double`, `Flag` -> `Boolean`) plus required-nullable support for all scalar kinds (`Text`, `Whole`, `Decimal`, `Flag`) in `BridgeParameterMapping`, `BridgeDeclarationGenerator` and `BridgeBodyGenerator`, with compile, composition and refusal tests.
3. List value kinds (`ListOf` of `Text`, `Whole`, `Decimal`, `Flag`, including required-nullable and optional) wired through `ListValues` helpers, with compile and composition tests.
4. `bridgeModule` compiler option (`catalog-model`, `gradle-plugin` `ProducerSettings.moduleName` + `SsrSubpluginOptions`, `SsrCommandLineProcessor`, `BridgeEnumPackageRule`, `BridgeLimits` validation and overlap check), with unit and Gradle TestKit tests.
5. Per-module `internal enum class` generation in `<bridgePackage>.<moduleSegment>` for `Choice` and `ListOf(Choice)` parameters (all entries in declaration order, on-demand selection via `SourceNameScan` + used components, `MAX_CHOICE_ENTRIES = 2_000` refusal + `RefusedBridgeCheckers`, IR constructor/entry/value conversion), with compile, composition, exhaustive `when`, `entries`/`valueOf` and two-module isolation tests.
6. `main` and `test` friend enum reuse (`session.dependenciesSymbolProvider` against `friendDependencies` / `allDependsOnDependencies`) and non-friend classpath collision refusal, with compile tests and Gradle TestKit incremental tests (including the `test`-only -> `main`-also transition).
7. JVM 17 limit recheck and scale verification (`BridgeLimitsTest`, `scaleTest`, `BridgeGenerationTest` of T036), recording final real-plugin numbers in R16. It adds the class file size check to `BridgeLimitsTest`. Until then only the `scaleTest` read-back compile guards the size, and it fails only above about 20 MB.

Approved by the owner on 2026-11-19 to ship as four pull requests in this order:

1. PR 1: `ConsumerComponent` map API, list helpers and `@InternalSsrComposeApi` opt-in annotation (Slice 1). Starts after T050 merges.
2. PR 2: scalar and list kinds (Slices 2 and 3).
3. PR 3: `bridgeModule` option, per-module choice enums, and `main` and `test` reuse (Slices 4, 5 and 6).
4. PR 4: JVM limit recheck and scale numbers (Slice 7).

### 9. Validation checklist

Numbered points checked in validate mode against the T048 delivery:

1. `ConsumerComponent` in `producer` has the map-based signature (`catalogVersion: CatalogVersion`, `name: String`, `values: Map<String, DataValue?> = emptyMap()`, `actions: Map<String, RemoteAction1<String>?> = emptyMap()`, `slots: Map<String, (@Composable () -> Unit)?> = emptyMap()`); T025's parallel-array entry point is deleted.
2. `PlacedNode.Component` holds `catalogVersion: CatalogVersion` and `values: Map<String, DataValue>`, and `PlacedNodeContent.toPlacedComponent()` passes `values` directly without wrapping in `DataValue.Text`.
3. Passing `null` to a required nullable parameter puts `DataValue.None` into `PlacedComponent.values`; omitting or passing `null` to an optional parameter (value, choice, list, action, slot) leaves it absent from `PlacedComponent` (FR-062, T038).
4. `producer` provides public `textListValue`, `wholeListValue`, `decimalListValue`, `flagListValue` and `choiceListValue`, and `BridgeBodyGenerator` calls them instead of inlining `list.map`.
5. `producer` defines `@InternalSsrComposeApi` with `@RequiresOptIn(level = RequiresOptIn.Level.WARNING)` and `AnnotationRetention.BINARY`, applied to `ConsumerComponent`, all five list helpers and `UnplaceableBridge` (and NOT to `Producer`, `ProducerLimits`, `ProducerObserver`, `LocalConsumer`, `Consumer` or `RemoteAction*`).
6. `BridgeDeclarationGenerator` attaches `@OptIn(InternalSsrComposeApi::class)` (never `@InternalSsrComposeApi` itself) to generated bridge functions when `InternalSsrComposeApi` is on the classpath; server callers of generated bridges compile cleanly under `-Werror` with no opt-in, while hand calls to `ConsumerComponent`, a list helper or `@UnplaceableBridge` warn without `@OptIn` and compile cleanly under `-Werror` with `@OptIn(InternalSsrComposeApi::class)`. Hand-written tests opt in locally rather than via global `compilerOptions.optIn`.
7. Every `Parameter.Value` kind (`Text`, `Whole`, `Decimal`, `Flag`, `Choice`, `ListOf` of each) maps to the exact Kotlin type and `DataValue` expression in section 2, including required, required-nullable, optional and optional-nullable, and rejects wrong types, wrong names and missing required parameters at compile time (SC-004).
8. `CompilerPluginOptions.BRIDGE_MODULE` exists in `catalog-model`; `gradle-plugin` exposes optional `ProducerSettings.moduleName`, derives the default from `project.path` (`:` -> `"root"`, lowercase non-alnum runs to `_`, trimmed), and passes the same `bridgeModule` `SubpluginOption` to `main` and `test` with no machine paths.
9. `BridgeLimits` validates `bridgeModule` (1 to 64 ASCII `a-z0-9_`, starts with `a-z`, not a Kotlin hard keyword, not a Windows device name) and rejects any catalog enum package overlapping another catalog's `bridgePackage` or enum package (case-insensitively).
10. Choice enums are created as top-level `internal enum class <ChoiceName>` in `<bridgePackage>.<moduleSegment>` with all entries in catalog declaration order; `entries`, `values()`, `valueOf` and exhaustive `when` work; external non-friend modules fail to access them.
11. Choice lists are created on demand (only when used by a created named component or named in `SourceNameScan`); unused choice lists, including ones over 2,000 entries, do not fail the build.
12. Two modules holding the same catalog and `bridgePackage` with different entries for one choice list produce disjoint `.class` paths and run together on one classpath without `NoSuchFieldError`.
13. Two catalogs in one module with different `bridgePackage`s keep same-named choice enums apart and compile side by side.
14. A `test` compilation with `main` in `friendPaths` reuses `main`'s compiled enum (same `Class<*>`, no duplicate `.class` in `test`), still creates extra enums that only `test` uses in the same subpackage, and a Gradle TestKit test covers the incremental transition when `main` starts using an enum that only `test` used; a non-friend classpath collision reports a clear compile error naming `producer { moduleName }`.
15. `BridgeLimits.MAX_CHOICE_ENTRIES = 2_000` is enforced: 2,000 entries with 64-character names compiles, loads and stays within `<clinit> <= 32_767`; 2,001 entries fails cleanly when used and passes when unused or only mentioned in comments.
16. `BridgeLimitsTest` and `scaleTest` prove 118 parameters, 150 functions per class (`constant_pool_count <= 65_535`), `code_length <= 32_767`, `parameterUnits <= 255`, `arrayDimensions == 0`, a class file size below 10 MB and JVM version 61 on the real plugin for the new kinds, and R16 is updated with the measured numbers.
17. Created code references no class outside `core`, `producer` and Kotlin stdlib; `git diff` touches nothing in `core`, `consumer`, or `compiler-plugin/.../compiler/consumer/`.

## R19. Text the user reads and the look of the problem message (#196)

Status: approved by the owner on 2026-11-19, with two changes: the problem message takes Material's shape of several style parameters instead of one style object, and the producer writes its reasons in the language the app sent, with English as the fallback. Both changes are written into this section. Decision records: [ADR 0011](../../docs/adr/0011-replaceable-text-through-a-string-manager.md) for the text and [ADR 0012](../../docs/adr/0012-problem-message-style-parameters.md) for the look. Contract: [consumer-api.md](contracts/consumer-api.md#text-the-user-reads).

Decision: every text the library writes for the user has a key in a public enum, `SsrComposeStringResource`. Composition reads the text from a `SsrComposeStringResourceManager` held in a `CompositionLocal`, whose default is the library's English manager. The session never writes user text: `ScreenProblem` carries what happened, and the text is chosen in composition. The default problem message becomes the public `ScreenProblemMessage` composable. It takes several style parameters, each defaulting to a value of `ScreenProblemMessageDefaults`, the way Material components and their `Defaults` objects work. The two colours are grouped in `ScreenProblemMessageColors`. The producer writes the `reason` of `Refused` and `ScreenUnavailable` in the language the app sent in the handshake, with English as the fallback.

The owner's words: "For the text, we must have something that can be changed by the consumer app. The reasoning is because the consumer app may provide localization for other languages that we don't provide." And: "For the styling, we should follow the same approach the material components follows: style parameters in the composable, Defaults object with our defaults. We don't need to follow that exact rule, and we can have a better one that fits best with our library, but we must not hardcode these things."

The owner's review on 2026-11-19 approved the two new `ScreenProblem` cases, the four keys, the manager in a `CompositionLocal` with the English default and partial replacement with fallback, and plurals waiting for the first plural text. It changed the style shape to Material's, and settled that the producer writes reasons in the app's language.

This changes code from PR #190, which was merged on 2026-11-19. No version of `consumer` has been released, so no app breaks.

### What the user reads today

Every string literal in `consumer/src/commonMain` was read on 2026-11-19 (`consumer/src/androidMain` does not exist). Four are written for the user:

| Text | Where | When the user sees it | Key |
|---|---|---|---|
| "Try again" | `internal/screen/DefaultScreenProblem.kt` | the retry button of every problem | `ScreenProblemRetry` |
| "This screen cannot be shown right now." | `internal/screen/DefaultScreenProblem.kt` | `ScreenProblem.Mismatch` | `ScreenProblemMismatch` |
| "The connection to the server ended. Please try again." | `internal/session/ConsumerSession.kt` | the connection fails or ends | `ScreenProblemConnectionEnded` |
| "The app could not read the answer from the server." | `internal/session/ConsumerSession.kt` | a frame cannot be decoded, a `Screen` or `ScreenUnavailable` arrives before `Accepted`, `Accepted` names another contract version, or a shown document has a size Compose cannot measure at the device density | `ScreenProblemAnswerUnreadable` |

None of the four needs a plural or an argument. FR-059 forbids internal details in user text, and FR-037 forbids a developer placeholder, so no key may take the component name of a `Mismatch` or any kind name as an argument.

The other literals stay as they are, because no user reads them:

- `PlacedValueException` messages in `internal/read/PlacedValueProblems.kt` and the kind names in `internal/read/KindName.kt` are for the developer. Inside `SsrScreen` a failed read reports instead of throwing (R7).
- `SEND_CANCELLED` in `ConsumerSession.kt` is the message of an internal exception. The session turns it into the end of the conversation, and the user sees `ScreenProblemConnectionEnded`.
- The `require` message in `ComponentBindings.kt` is for the developer who binds a name twice.
- `TEXT_STAND_IN` in `PlacedComponentScope.kt` is an empty stand-in that is never drawn (R7).

The `reason` of `ScreenProblem.Refused` and `ScreenProblem.Unavailable` is written by the producer, in the language the app sent in the handshake (`DeviceContext.language`, principle IV), and in the latest language after a `DeviceChanged`. When the language is missing, not valid, or the producer has no text in it, the reason is in English. This is [messages.md](contracts/messages.md) rule 7 and [producer-api.md](contracts/producer-api.md#setting-up), and T051 builds it. This design changes no producer code. The app shows reasons as given; the manager does not translate them. An app that wants its own words for a refusal can still map `Refused.kind` in its own `unavailable` composable. `Unavailable` has no kind, so an app can only replace its reason with one text of its own for every case.

### 1. Boundaries

- `consumer` owns the keys, the manager interface, the English text, the `CompositionLocal`, `ScreenProblemMessage` and its style. All of it lives in `consumer/src/commonMain`. Nothing needs Android.
- `core` is not touched. `producer` is not touched by this design: the rule that it writes reasons in the app's language is in the contracts, and T051 builds it.
- The session (`internal/session/`) owns what happened and must not know any user text or any key. Composition owns which words and which look.
- `ScreenProblemMessage` draws one message and one retry button inside the space its `modifier` gives it. It arranges nothing of the server's screen, so the library still owns no screen arrangement in its public API.
- No Material dependency. `consumer` depends on Compose runtime, foundation and ui only (`consumer/build.gradle.kts`), and the style uses their types: `Color`, `TextStyle`, `Dp` and `PaddingValues`.

### 2. Interfaces and contracts

The signatures are in [consumer-api.md](contracts/consumer-api.md#text-the-user-reads). In short:

- `ScreenProblem` gains two cases, `ConnectionEnded` and `AnswerUnreadable`, both `data object`. `Refused` and `Unavailable` now carry only the producer's reasons. An unreadable answer is no longer a `Refused` with the kind `IntroductionNotValid`, because the app did not send an invalid introduction and the producer did not refuse.
- `SsrComposeStringResource` is an enum with the four keys above.
- `SsrComposeStringResourceManager` has one `@Composable` lookup, `stringResource(resource, vararg arguments: Any): String`. Its shape matches `androidx.compose.ui.res.stringResource(id, vararg formatArgs)`, so an Android app can forward a key to its own `R.string` with one line per key.
- `LocalSsrComposeStringResourceManager` is a `staticCompositionLocalOf` whose default is the internal English manager. An app that never provides one sees the English text of today.
- An app that replaces only some keys reads the current manager before it provides its own, and falls back to it. The probe below runs exactly this.
- `ScreenProblemMessage(problem, retry, modifier, colors, textStyle, contentPadding, spacing, maxContentWidth, retryContentPadding, retryBorderWidth)` is public. Each style parameter defaults to a value of `ScreenProblemMessageDefaults`. `SsrScreen`'s default `unavailable` calls it with `Modifier.fillMaxSize()` and the defaults.
- The model is Material 3's `Button`, read in `material3-android-1.4.0-sources.jar`: `colors: ButtonColors = ButtonDefaults.buttonColors()` and `contentPadding: PaddingValues = ButtonDefaults.ContentPadding`. `ButtonColors` is a plain class, not a `data class`, with a public constructor and a `copy` in which `Color.Unspecified` keeps the old value. `buttonColors()` is `@Composable` because it reads the theme, and `ContentPadding` is a plain value.
- Grouped: the background and the content colour, in `ScreenProblemMessageColors(containerColor, contentColor)`. They change together with the theme and must be chosen as a readable pair, and their default reads `isSystemInDarkTheme()`, so it is a `@Composable` function, `ScreenProblemMessageDefaults.colors(containerColor, contentColor)`, whose parameters default to `Color.Unspecified`, meaning the theme's default. The class follows `ButtonColors`: `@Immutable`, public constructor, `copy` with the same `Color.Unspecified` rule, and hand-written `equals` and `hashCode`.
- Not grouped: the text style, the padding, the gap, the maximum width, and the retry button's padding and border width. None of them depends on the theme, so each is a plain value in `ScreenProblemMessageDefaults` (`MessageTextStyle`, `ContentPadding`, `Spacing`, `MaxContentWidth`, `RetryContentPadding`, `RetryBorderWidth`), like `ButtonDefaults.ContentPadding`. The retry border takes its colour from `contentColor`, so it is a width and not a `BorderStroke`, which would hold a second colour.
- `contentColor` colours the text and the retry border and replaces the colour of `textStyle`, as Material's content colour does.
- Files and packages, one public type per file and one package per component, as the owner's entry wds2m4d5 ("Compose UI: previews, ImageVector icons, own theme object, package per component") asks: `SsrComposeStringResource` and `SsrComposeStringResourceManager` (with `LocalSsrComposeStringResourceManager` in the same file) in `dev.tonholo.ssrcompose.consumer.text`; the English manager, `EnglishStringResourceManager`, in `dev.tonholo.ssrcompose.consumer.internal.text`; `ScreenProblemMessage`, `ScreenProblemMessageColors` and `ScreenProblemMessageDefaults` in `dev.tonholo.ssrcompose.consumer.problem`. `ScreenProblem` stays in `dev.tonholo.ssrcompose.consumer`, where `SsrScreen` names it.
- An app's own `unavailable` composable must handle the two new cases. For them it can show its own text, or the library's through `LocalSsrComposeStringResourceManager.current`. The contract has the example.

Plurals: no text needs one today. The contract fixes the signature for when the first one appears: an enum `SsrComposePluralResource` and `@Composable fun pluralResource(resource: SsrComposePluralResource, quantity: Int, vararg arguments: Any): String`. `quantity` picks the plural form and is not added to `arguments` by itself, which matches `pluralStringResource(id, count, vararg formatArgs)` on Android. Shipping it now would mean an enum with no entries. A `when` over such an enum does not compile without an `else` branch (probe below), so every app's manager would need dead code. The owner chose on 2026-11-19 to wait for the first plural text and to add the lookup then, with a default body.

Compatibility: adding a key to an enum is a source break for an app whose manager has an exhaustive `when` with no `else`. That is on purpose: the build tells the app that a new text needs a translation. An app that does not want this writes `else -> fallback.stringResource(...)`. Adding the plural lookup later as a new interface member with a default body that uses the English manager should keep existing managers compiling. Whether it also keeps them binary compatible on the JVM was not checked.

### 3. Data flow

1. The session ends a conversation or hears from the producer, and publishes `SessionState.Problem(problem)` with a `ScreenProblem` that holds no library text.
2. `SsrScreen` calls `unavailable(problem, retry)` in composition.
3. The default `unavailable` calls `ScreenProblemMessage`, which reads `LocalSsrComposeStringResourceManager.current`.
4. For `ConnectionEnded`, `AnswerUnreadable` and `Mismatch` it asks the manager for the matching key. For `Refused` and `Unavailable` it shows the producer's `reason` as it is. It always asks for `ScreenProblemRetry`.
5. It draws with its style parameters.

The retry rules do not change. A retry after `Refused`, `ConnectionEnded` or `AnswerUnreadable` introduces the app again, because the conversation has ended. A retry after `Unavailable` or `Mismatch` asks for the screen again.

Failure: a manager that throws, during composition, stops the app's recomposer (R7), and a `try/catch` cannot wrap a composable call. The library cannot guard against it. The manager's documentation says it must return a text for every key and must not throw.

A language change: a manager that reads Android resources through `stringResource` reads the configuration, so it gives the new text on the next composition. The English manager does not change. A producer `reason` stays in the language it was written in until the producer sends another message. Not run on a device.

### 4. Constraints and non-functional requirements

- Cost: `ScreenProblemMessage` does two lookups per composition, and only while a problem shows. There is one message per `SsrScreen`. No lookup runs while a screen is shown, so a screen of thousands of components (R7) pays nothing.
- Reliability: the default works with no setup. An app that does not localize keeps today's English text and look.
- Maintainability: each English text has one definition, in the internal English manager. `ConsumerSession` holds no user text.
- Trade-off: a key enum and a `vararg` lookup give up type-checked arguments. No key has arguments, and the shape matches Android, so an Android app writes the least code. Typed arguments were turned down below.

### 5. Invariants

1. With no manager provided, every key shows its English text of today, word for word. A common host test reads each key through the default manager and compares it with a fixed table.
2. Every key is used by `ScreenProblemMessage`. A device test shows every library-written problem with a manager that returns a marked text for each key, and checks that `SsrComposeStringResource.entries` were all shown.
3. `ConsumerSession` holds no user text. Check: `grep -n 'const val' consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt` lists only `MIN_WINDOW_PX` and `SEND_CANCELLED`.
4. The only English user text in `consumer/src/commonMain` is in `internal/text/EnglishStringResourceManager.kt`. Check: `grep -rn '"' consumer/src/commonMain` finds no text for the user in any other file. The reviewer sorts the hits with the list above.
5. No Material dependency. Check: `grep -n material consumer/build.gradle.kts` finds nothing.
6. All of it is in common code. Check: `grep -rn 'android\.' --include='*.kt' consumer/src/commonMain` finds nothing (ui-compose rule 1).
7. The default colours are readable in light and in dark theme. The device test that measures the luminance range inside the text and the retry label runs for both themes.
8. The default look is unchanged. The device test that checks the insets and the gap of today's message still passes against `ScreenProblemMessage` with its defaults.

### 6. Risks and edge cases

- An app's manager that misses a key fails its own build when it has no `else`, and shows the fallback when it has one. No runtime path shows a key name.
- A manager that throws crashes composition. Handled by documentation only (see Data flow).
- `isSystemInDarkTheme()` reads the system theme. An app with its own theme switch passes its own `colors`. The defaults never guess the app's theme.
- An app that changes only `containerColor` can end with unreadable text. That is the app's choice; the defaults pair both colours.
- The producer refuses an introduction it cannot read before it knows a language, and may have no text in the app's language. Both give an English reason (messages.md rule 7). The app can map `Refused.kind`. `RefusalKind` has four entries today (`core/handshake/RefusalKind.kt`).
- Input size: four keys, one message per `SsrScreen`. Nothing grows with the screen.

### 7. Rejected alternatives

- Android string resources, which an app overrides and translates by resource merging. It works on Android only, so common code would need an `expect`/`actual` for every text, and the session would need a `Context` to write its reasons. An override is matched by name with no compile check, so a typo falls back to English in silence. A probe on 2026-11-19 put `consumer/src/androidMain/res/values/strings.xml` in the module and built `:consumer:bundleAndroidMainAar`: the build passed and the AAR held only `R.txt` (empty), `AndroidManifest.xml`, `classes.jar` and the AAR metadata, so the Android library target in this build packages no resources unless the build is changed. An Android app keeps the good part of this option: its manager can return its own `R.string` texts, which it translates as usual.
- Compose Multiplatform resources. They are not in `gradle/libs.versions.toml`, they would add a dependency, and they generate a `Res` class owned by the library, with no documented way for an app to replace a library's text. The owner's need is languages the library does not ship. Read in the Compose Multiplatform documentation, not run.
- Writing the text in the session with a manager that is not composable. The session runs outside composition, so Android's `stringResource` cannot be used there, and the text would stay in the old language after a change.
- Keeping `reason: String` and filling it in `SsrScreen` from the manager before the session starts. The public API would not change, but the app could not tell a connection that ended from a producer's reason, and the text would freeze.
- A `ProblemReason` type in place of `reason: String`, with one case for producer text and one per library key. It answers the brief's "key and arguments" question in its general form, but every app that reads `reason` would have to resolve it, and two new `ScreenProblem` cases say the same with less code. No library text takes an argument.
- One interface member per text, with typed arguments, in place of a key enum. It checks arguments at compile time, but an app must implement every member, a new text breaks every app with no `else` to fall back on, and it moves away from the owner's sketch for a gain no key needs yet.
- One style object, `ScreenProblemMessageStyle`, filled by `ScreenProblemMessageDefaults.style(...)`, as the first version of this design proposed. It kept the composable at four parameters and every field in one factory. The owner chose Material's shape instead on 2026-11-19.
- A style `CompositionLocal` alone, or style parameters on `SsrScreen`. The first hides the look from the call site, and the second mixes the problem message into the screen's API.
- A slot for the retry button. Not asked for. It can come later without breaking the style parameters.
- An opt-in annotation for the new API. The types are plain Compose types and our own, none of them alpha or experimental (rule 9), and the whole library is unreleased. An opt-in would add an annotation to every app's call for no stated risk.

### 8. Slices

Each slice holds one new mechanism, is its own public API change (rule 11), and is built tests first.

1. Problems that hold no text. Add `ScreenProblem.ConnectionEnded` and `ScreenProblem.AnswerUnreadable`. The session publishes them in place of `Unavailable(CONNECTION_ENDED)` and `Refused(IntroductionNotValid, UNREADABLE_MESSAGE)`, and loses both constants. `DefaultScreenProblem` maps them to the same English text for now. Tests first: the `ConsumerSessionTest` cases that assert `Refused` for an unreadable frame, an early `Screen` or `ScreenUnavailable` and another contract version expect `AnswerUnreadable`, and those that assert `Unavailable` for a failed or ended connection expect `ConnectionEnded`. A `DefaultScreenProblemTest` case shows both with today's English text. The session still ends the conversation for an unreadable answer, as [messages.md](contracts/messages.md) rule 10 asks; only the `ScreenProblem` it shows changes. T085 in `tasks.md` says an undecodable message "is treated as a refusal" and that the default message says why; the engineering-manager updates it to name `AnswerUnreadable`.
2. Replaceable text. Add `SsrComposeStringResource`, `SsrComposeStringResourceManager`, the internal English manager and `LocalSsrComposeStringResourceManager`. `DefaultScreenProblem` reads its four texts through the local. Tests first: invariant 1 in `commonTest` with `composeOnce`; invariant 2 as a device test; and an `SsrScreen` device test in which an app's manager, provided above `SsrScreen`, shows its own text when the connection ends.
3. Styleable problem message. Move `DefaultScreenProblem` to the public `ScreenProblemMessage` in `consumer/problem/`, add `ScreenProblemMessageColors` and `ScreenProblemMessageDefaults`, and call it from `SsrScreen`'s default `unavailable`. Tests first: a device test passes `colors` with a container and a content colour that the defaults never use and finds both in the captured image, and passes a `contentPadding` and a `spacing` and measures them; invariants 7 and 8 run against the defaults; a common host test checks `ScreenProblemMessageColors` equality and that `copy` with `Color.Unspecified` keeps the old colour. `ScreenProblemMessage` gets one `@PreviewLightDark` preview in `ScreenProblemMessage.kt`, the same file as the composable. The owner's entry wds2m4d5 says: "the preview lives in the same file as the composable it previews, never in a separate previews file."
4. Plurals, only when the first plural text is specified. Add `SsrComposePluralResource` and `pluralResource` with the signature above. Tests first: a manager that records `quantity` and returns a marked text for 0, 1 and 2, and the English text of each form.

### 9. Validation checklist

1. `ScreenProblem` has exactly the cases `Refused`, `Unavailable`, `ConnectionEnded`, `AnswerUnreadable` and `Mismatch`, as in the contract.
2. `ConsumerSession` holds no user text (invariant 3), and publishes `ConnectionEnded` and `AnswerUnreadable` in the cases of slice 1.
3. `SsrComposeStringResource` has the four keys, with the English text of the table, word for word (invariant 1).
4. `SsrComposeStringResourceManager` has one `@Composable` lookup with the signature of the contract, and no plural lookup yet.
5. `LocalSsrComposeStringResourceManager` is a `staticCompositionLocalOf` whose default is the English manager, and the English manager is internal.
6. `ScreenProblemMessage` reads every text through the local, shows producer reasons as they are, and its test proves that an app's manager replaces each key (invariant 2).
7. An `SsrScreen` device test proves that a manager provided above `SsrScreen` reaches the default `unavailable`.
8. `ScreenProblemMessage` takes the parameters of the contract in its order, each style parameter defaulting to `ScreenProblemMessageDefaults`, applies `modifier` to its root, and `SsrScreen`'s default `unavailable` calls it with `Modifier.fillMaxSize()`.
9. `ScreenProblemMessageColors` is `@Immutable`, not a `data class`, with a public constructor, `copy`, `equals` and `hashCode`. `ScreenProblemMessageDefaults.colors()` and the plain values give today's look.
10. A device test proves that an app's colours, padding and gap reach the composable, and the default look is unchanged and readable in both themes (invariants 7 and 8).
11. No Material dependency and nothing Android in common code (invariants 5 and 6).
12. Public in `consumer` are only the types the contract lists under "What is public".
13. A rendering slice names the device and has screenshots in light and dark theme (ui-compose rule 7).

### Probes

Run on 2026-11-19 in this workspace with throwaway files that were deleted afterwards. `git status --short` was empty after each.

- An app's manager replaces a text. A `commonTest` file defined a key enum, a manager interface with a `@Composable` `vararg` lookup, an internal English manager, a `staticCompositionLocalOf` with it as the default, and an app manager that replaces one key and falls back to the manager it read before providing itself. Composed with `composeOnce`, it read "Try again" with no provider, then "Tentar de novo" and the English mismatch text inside the provider. `./gradlew :consumer:testAndroidHostTest --tests dev.tonholo.ssrcompose.consumer.probe.ProbeTest` exited 0 with `tests="1"` and `failures="0"`.
- An empty enum. `internal enum class ProbeEmpty` with `when (value) {}` failed `:consumer:compileAndroidMain` with `'when' expression must be exhaustive. Add an 'else' branch.` (`NO_ELSE_IN_WHEN`), and detekt reported `EmptyWhenBlock`.
- Android resources: see the first rejected alternative.

Not checked:

- Binary compatibility of an app's compiled manager after the plural lookup is added with a default body. Needs two builds of an app against two versions of `consumer`; not run.
- A language change during a session on a device.
- Why detekt's `LongParameterList` does not report `SsrScreen`'s seven parameters. A probe with a seven-parameter function and a seven-parameter composable in `commonMain` was not reported either, though the default limit is 5 (`allowedFunctionParameters: 5` in detekt 2.0.0-alpha.6's default config). A ten-parameter composable with defaults, the shape of `ScreenProblemMessage`, was not reported either: `./gradlew :consumer:detekt` exited 0 on 2026-11-19. The style choice does not rest on detekt.

## R20. Server-rendered content (#194)

Design for #194, written on 2026-11-20 in design mode. It replaces the content model of Feature 1, where a screen was an ordered list of the app's catalog components shown top to bottom. The owner turned that model down on 2026-11-20 because it is server-driven rendering: "THIS PROJECT IS NOT SERVER-DRIVEN RENDERING, NON-NEGOTIABLE." From this version on, the producer renders and arranges every screen itself, and an app component is only a hole inside server-rendered content.

The owner chose these on 2026-11-20, through the engineering-manager:

- The producer measures and places what a screen shows, with the density, size and font scale the device sent: "The server knows this information and can use it to properly measure the components."
- Server developers write normal Compose UI foundation on the producer, read through public semantics and inspector API, and the producer sends a positioned document ([ADR 0015](../../docs/adr/0015-producer-renders-with-compose-ui-foundation.md)).
- App components are measured on the device, which reports their size back ([ADR 0016](../../docs/adr/0016-app-components-measured-on-the-device.md)).
- The font scale joins the handshake. The app's fonts reach the producer in this item, in a separate pinned font bundle with its own version, and the catalog stays build time only ([ADR 0017](../../docs/adr/0017-app-fonts-travel-in-a-pinned-font-bundle.md)).
- Text in the default family is measured and drawn with Roboto, bundled in both the producer and the consumer, never with the system font; a text with no family is refused ([ADR 0020](../../docs/adr/0020-bundle-roboto-as-the-default-font.md)).
- The layout direction in the device context, the viewport in `OpenScreen` and `ViewportChanged` join contract version 1.
- A minimal local state node lands now, as the switcher designed here ([ADR 0018](../../docs/adr/0018-local-switcher-for-interactions-without-a-round-trip.md)).
- The contract stays at version 1, with the content model replaced inside it ([ADR 0019](../../docs/adr/0019-contract-version-1-carries-the-document.md)).
- The producer wraps every screen in its own `Box`.
- `LazyColumn` is not supported in this version. Server content scrolls with `verticalScroll`.
- The block on required slots that accept only producer content lifts in T076. The consumer-only restriction stays unchecked, as FR-011 says.
- One opt-in marker in `core` holds ([ADR 0014](../../docs/adr/0014-one-opt-in-marker-for-internal-api.md)).

### The principle I gate

1. Who owns what a screen shows and how it is arranged? The producer. The screen is a Compose function that runs in the producer's composition, and Compose UI foundation measures and places it with the device's values ([Probes](#probes-1), P4 and P5). The document carries the position and size of every node it holds, relative to its parent (section 2). The consumer places each node at the box it was given and decides nothing about order, size or position. The only sizes the device decides are the sizes of the app's own components, and the producer places those too, after the device reports them ([ADR 0016](../../docs/adr/0016-app-components-measured-on-the-device.md)).
2. Can a screen with no app components render, also in an app with an empty catalog? Yes. A document is made of `Box`, `Text`, `Scroll` and `Switcher` nodes with no `Component` node at all (example 1 in section 2). The consumer renders it with `ComponentBindings {}`. Slice 4 proves it with a test of a screen with no app component and empty bindings, and T055 keeps the empty renderer index test.
3. Does any line of the contract, data model, ADR or research make the app's catalog the only content, or give the consumer a layout decision? No. The `Components` list and the top-to-bottom fallback are removed (section 2, "What happens to the list of components"). [messages.md](contracts/messages.md#screen-content), [data-model.md](data-model.md#screen) and [spec.md](spec.md) FR-034 now say the producer places every node. The consumer never arranges nodes without a box from the producer, also inside slots: a slot's content is a positioned document too, laid out by the producer in the space the app's component gives that slot.
4. Does composable logic run on the producer, with the consumer showing the result without that code? Yes. State, effects, conditions and loops are ordinary Compose code in the producer's composition. Probe P4 recomposed a screen from 1 to 3 rows when a state changed and laid the rows out at 0, 33 and 66 px. The consumer gets only the document. The one piece of behaviour the consumer runs is the switcher of [ADR 0018](../../docs/adr/0018-local-switcher-for-interactions-without-a-round-trip.md), and every variant it can show was composed and measured by the producer.

### 1. Boundaries

- `core` owns the wire model: the screen document and its nodes, in a new package `dev.tonholo.ssrcompose.core.document`, the new messages, and the new handshake fields. It checks a document when it decodes one. It also owns the font bundle format, in `dev.tonholo.ssrcompose.core.font`, since the build tooling and the running producer both read it. It knows nothing about Compose.
- `producer` owns rendering: it hosts each open screen in an `ImageComposeScene` of Compose UI desktop, reads the result into a document, assigns action IDs, runs the measuring rounds of app components, loads fonts, and keeps the guard. It does not know the consumer's renderer. Its new dependencies are Compose UI, foundation and Skiko, all JVM. A server adds the Skiko runtime jar of the OS it runs on.
- `consumer` owns drawing: it places each node at its box with one internal positioned layout, draws text, decorations, scroll containers and switchers with Compose foundation, measures app components and reports them, and resolves font families by name. It never arranges nodes on its own.
- `tooling` and `gradle-plugin` own the font bundle steps: declaring the fonts, bundling, checking, saving, fetching, pinning, verifying and putting them in the server's resources ([contracts/build-tooling.md](contracts/build-tooling.md#fonts)). `catalog-model` does not change for fonts.
- `compiler-plugin` keeps the bridges as they are: bridges still call `ConsumerComponent` with the same parameters. It gains one IR step, in `producer` and `check` mode, that rewrites each call to foundation's `BasicText` into the producer's `ScaledBasicText` (section 2, "Text sizes and the font scale curve").

### 2. Interfaces and contracts

#### The document

A `Screen` message carries a `ScreenDocument`. Its root is the `Box` the producer wraps around every screen, with the size of the viewport.

Every node has an `id`, an `x` and `y` from the top-left corner of its parent in dp, and a `width` and `height` in dp. `x` is always from the left edge, in either layout direction. `x` and `y` can be negative, where Compose placed a node past its parent's top or left edge, for example with an `offset` or a centered child larger than its parent; the producer sends what Compose laid out and the consumer places it there, so the consumer never refuses a position the producer can send. Positions are bounded to 100,000 dp either way, and sizes are never negative. Ids are unique in a document and stay the same while the node lives on the producer, since they are the producer's semantics ids.

| Node | Fields | Drawn as |
|---|---|---|
| `Box` | `decoration` (background color, border width and color, shape), `click`, `semantics`, `children` | a `Box` of that size with that decoration, holding its children |
| `Text` | `text`, `style` (`family`, `size` in sp, `weight`, `italic`, `color`, `lineHeight` in sp, `align`), `maxLines`, `overflow` (`Clip` or `Ellipsis`), `click`, `semantics` | `BasicText` inside that box |
| `Scroll` | `orientation` (`Vertical` or `Horizontal`), `contentWidth`, `contentHeight`, `children` | a box that scrolls its content on the device, with no round trip |
| `Switcher` | `selected`, `largestWidth`, `largestHeight`, `variants` (2 to 16 lists of nodes) | the chosen variant; the box is the size of `selected`; the device keeps its choice by node id |
| `Component` | `name`, `values`, `callbacks`, `slots`, `minWidth`, `minHeight` (0 by default), `maxWidth`, `maxHeight` (null when unbounded), `measured` (true by default) | the app's own composable, measured within the minimum and maximum size and placed at `x`, `y` |

`width` and `height` of a `Component` are the size the device last reported, kept within its minimum and maximum, or its minimum before it reported one; `measured` is false while the producer holds no report for what the component shows now ([ADR 0031](../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md)). A slot is a `SlotContent`: its own `width`, `height` and `nodes`, positioned from the slot's top-left corner, laid out by the producer in `space`, the space the device reported for that slot, null when it reported none.

`click` is one of:

- `Remote`: `action` (an action ID), `label`, `role`. A tap sends `Trigger` with no arguments, the same message app callbacks use.
- `Local`: `switcher` (a node id) and `variant`. A tap shows that variant at once and sends `Switched`. The rule, chosen by the owner on 2026-11-20 ([ADR 0018](../../docs/adr/0018-local-switcher-for-interactions-without-a-round-trip.md)): A `Switcher` node's box is the size of its `selected` variant, the one the producer laid the screen out with, and `largestWidth` and `largestHeight` give the size of its largest variant. A tap on a `Local` click shows the chosen variant at once, in a fixed box of the largest variant's size anchored at the switcher's top-left corner and drawn above the nodes after it, and sends `Switched(switcher, variant)`. The producer makes that variant the selected one, lays the screen out again and sends a new revision in which the switcher's box and the content around it are placed for that variant. Until that revision arrives, a larger variant can cover the content below it and a smaller one leaves a gap: the device moves nothing on its own. The device keeps its choice by switcher id across updates, also when a revision still names the older selected variant.

`semantics` holds `description`, `heading` and `role`, read from the producer's semantics. Colors are written `"#AARRGGBB"`. A shape is `Rectangle` or `Rounded` with four corner radii in dp.

What is left for later: images, gradients and other brushes, shadows, custom drawing (`Canvas`, `drawBehind`), lazy lists, text with several styles (`AnnotatedString`), text fields, animations, interactions with no round trip other than the switcher and scrolling, app theme tokens, and sending only what changed. The producer refuses what it can see and cannot send: an image, a brush background, a shape other than a rectangle or rounded corners, a font family not in the session's font bundle, a weight or italic its font family has no file for (section "Fonts"), a text the compiler plugin did not rewrite or whose size was changed after it, such as Material's `Text`, a text from a module compiled without the plugin or `autoSize` (section "Text sizes and the font scale curve"), a lazy list, a text with several styles, more than 10,000 app components (rule 5a of messages.md), or an app component inside a switcher variant (a variant the device does not show is never measured, so its screen would stay pending). Slice 3 adds two shapes the document cannot hold yet: a text or a scroll container with its own background or border (`TextWithDecoration`, `ScrollWithDecoration`), and a background and a border with different boxes or shapes, or two of either (`DecorationsApart`); a follow-up issue decides whether to split them into nodes. Slice 3 also stops a screen for what the reader cannot read without losing something: a node with several scroll modifiers (`SeveralScrolls`), a text that scrolls on its own (`TextWithScroll`), a text whose semantics give no text layout (`NoTextLayout`), a text in a weight or italic the bundled Roboto has no file for (`UnavailableFontFace`), a text style the document cannot hold, such as its own background color, a stretch or skew, an outline, a shadow or letter spacing (`UnsupportedTextStyle`), and a size, position or number the document cannot hold, such as a negative border width (`OutOfBounds`). `UnavailableFontFace` does not carry the family, the weight and the italic yet, which R20 point 9 says the report names. `NotSendableReason` has to carry data for that, and T128, which tests the faces, adds it; T051 wires `onScreenNotSendable` into the session ("T124 part B, the switch-over (#194)"). Each one stops the screen with `ScreenUnavailable` and a report that names the screen and the reason. Custom drawing has no semantics, so the producer cannot see it, and it is lost without a report. The server developer documentation says so.

#### Example 1: a screen with no app component

```json
{"type":"Screen","screen":"home","revision":1,"pending":false,"content":{"root":{"type":"Box","id":1,"x":0.0,"y":0.0,"width":411.4,"height":843.4,"children":[
  {"type":"Box","id":3,"x":16.0,"y":16.0,"width":379.4,"height":96.0,"decoration":{"background":"#FF6200EE","shape":{"type":"Rounded","topStart":12.0,"topEnd":12.0,"bottomEnd":12.0,"bottomStart":12.0}},"click":{"type":"Remote","action":"a1","label":"Add one","role":"Button"},"children":[
    {"type":"Text","id":4,"x":16.0,"y":16.0,"width":200.0,"height":24.0,"text":"Tapped 2 times","style":{"size":16.0,"weight":500,"color":"#FFFFFFFF"}}
  ]},
  {"type":"Text","id":5,"x":16.0,"y":128.0,"width":379.4,"height":40.0,"text":"Served by the producer","style":{"size":14.0,"weight":400,"color":"#DE000000"},"maxLines":2,"overflow":"Ellipsis"}
]}}}
```

Each box is where its node draws: the card's box is its background's, inside the screen's 16 dp padding, and the text inside it is placed from the card's top-left corner (section 4). Slice 3's `ExampleOneReaderTest` reads this screen, written with foundation, into these nodes without the click, at density 5 so that 411.4 dp is a whole number of pixels.

#### Example 2: a screen with one app component

The first `Screen` is pending, since the device has not measured the `Card` yet. The consumer composes and measures it but does not show it, and answers:

```json
{"type":"ComponentMeasured","revision":1,"components":[{"id":7,"width":379.4,"height":120.0,"slots":{}}]}
```

The producer lays the screen out again with that size and sends:

```json
{"type":"Screen","screen":"home","revision":2,"pending":false,"content":{"root":{"type":"Box","id":1,"x":0.0,"y":0.0,"width":411.4,"height":843.4,"children":[
  {"type":"Component","id":7,"x":16.0,"y":16.0,"width":379.4,"height":120.0,"maxWidth":379.4,"maxHeight":null,"name":"Greeting","values":{"title":{"type":"Text","value":"Hi"}}},
  {"type":"Text","id":8,"x":16.0,"y":152.0,"width":379.4,"height":20.0,"text":"Below the app's card","style":{"size":14.0,"weight":400,"color":"#FF000000"}}
]}}}
```

#### Example 3: a slot holding server content

The device reported the `Section` at 379.4 by 160 dp and gave its `content` slot 347.4 dp of width with no height bound. The producer laid the slot's server content out in that space, which the slot's `space` repeats, and that content holds another app component. Since T125, a `Component` also carries `minWidth`, `minHeight` and `measured`, and a slot its `space`, each left off the wire at its default ("T125, app components as holes (#194)", [ADR 0031](../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md)):

```json
{"type":"ComponentMeasured","revision":4,"components":[{"id":9,"width":379.4,"height":160.0,"slots":{"content":{"maxWidth":347.4,"maxHeight":null}}},{"id":12,"width":120.0,"height":40.0,"slots":{}}]}
{"type":"Component","id":9,"x":16.0,"y":16.0,"width":379.4,"height":160.0,"maxWidth":379.4,"maxHeight":null,"name":"Section","values":{"title":{"type":"Text","value":"Today"}},"slots":{"content":{"width":347.4,"height":64.0,"space":{"maxWidth":347.4,"maxHeight":null},"nodes":[
  {"type":"Text","id":11,"x":0.0,"y":0.0,"width":347.4,"height":20.0,"text":"Rendered by the server, inside the app's Section","style":{"size":14.0,"weight":400,"color":"#FF000000"}},
  {"type":"Component","id":12,"x":0.0,"y":24.0,"width":120.0,"height":40.0,"maxWidth":347.4,"maxHeight":null,"name":"PayButton","callbacks":{"onClick":"a2"}}
]}}}
```

#### What happens to the list of components

`ScreenContent`, its top-to-bottom list, `PlacedComponent` as a separate wire type, and `PlacedComponent.slots` as a list of components are removed. `ProvisionalScreenContent` and the loop in `PlacedComponents.kt` are deleted. Nothing on the wire or in the consumer can show a screen as a list of app components any more: the only way content reaches the device is a positioned document. FR-034 is rewritten to match.

#### Messages

Consumer to producer:

- `Introduce`: `device` gains `fontScale` (above 0, at most 4), `fontScaleCurve` and `layoutDirection` (`Ltr` or `Rtl`), and the introduction gains `fontVersion`, absent when the app declares no font. The producer measures text with the font scale curve and the session's font bundle, and lays out with the direction. `RefusalKind` gains "font version not supported".
- `fontScaleCurve` is the device's own sp to dp curve, chosen by the owner on 2026-11-20 after the T123 emulator run showed that Android 14 and later scale text non-linearly: at font scale 1.3 on API 36, 12 sp became 15.6 dp, but 16 sp became 20.2 dp and 24 sp 26.4 dp, where a linear scale gives 20.8 and 31.2. A single `fontScale` on the producer would break the text gate. The consumer converts a fixed list of sizes, 8, 10, 12, 14, 18, 20, 24, 30 and 100 sp (the points of Android's own tables, `FontScaleCurve.SAMPLED_SIZES` in `core`), with its own `Density`, and sends each pair. The producer turns sp into dp with it: linearly between two points, and with the first or last point's dp per sp outside them (`FontScaleCurve.spToDp`). The checks are in [data-model.md](data-model.md#devicecontext). How each text gets its curve size, and when the device draws exactly that, is in "Text sizes and the font scale curve" below and [ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md).
- `OpenScreen`: gains `viewport`, the width and height in dp the app gives `SsrScreen`. An unbounded side is sent as the window's size.
- `ViewportChanged`: `viewport`. Sent when the space the app gives `SsrScreen` changes.
- `ComponentMeasured`: `revision` and a list of `components`, each with `id`, `width`, `height` and, per slot, the `maxWidth` and `maxHeight` the app gave it (null when unbounded). Sent at most 20 times per second, with every component whose size or slot space changed, merging changes in between; at most 10,000 measurements in one message (section 4, Security). T125 makes the 20 per second a cap shared with `ViewportChanged`, adds a cap of 10,000 slot spaces and a minimum to each slot space, and has the device compare with what the document holds ("T125, app components as holes (#194)").
- `DeviceChanged` and `Trigger` keep their shape. A `Trigger` for a `Remote` click has no arguments.
- `FontVersionChanged`: `fontVersion`, absent when the app now declares no font, sent when `SsrScreen`'s fonts change to another version during a session. Chosen by the owner on 2026-11-20. A message of its own, not a field of `DeviceChanged`, since fonts are the app's and `DeviceChanged` has no refusal path. It counts against the trigger limit; over it, the latest version is kept and applied the next second, never dropped.
- `Switched`: `switcher` and `variant`, sent after a local click has already shown the variant. It counts against the trigger limit; over it, the producer keeps the latest variant of each switcher and applies it when the next second starts, so a `Switched` is never lost. A switcher the screen no longer has is ignored, a variant it does not have is refused, and both are reported.

Producer to consumer:

- `Screen`: `screen`, `revision` (rises by one with each `Screen` in a session; T125 lets it skip numbers), `pending`, `fontVersion` (the font version it was laid out with) and `content`. `pending` is true while an app component has no reported size or a slot has no reported space (T125 makes it "no report for what it shows now", "T125, app components as holes (#194)").

#### Producer API

- Server screens are plain Compose UI foundation code: `Column`, `Row`, `Box`, `Spacer`, `BasicText`, `Modifier` and `verticalScroll`, imported from `androidx.compose`. The library defines no layout composables of its own. The compiler plugin rewrites each `BasicText` call into `ScaledBasicText`, public and marked `@InternalSsrComposeApi`, so text follows the device's font scale curve; server code never calls it ([ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md)).
- `LocalSwitcher(variants: Int, initial: Int = 0, modifier: Modifier = Modifier, content: @Composable LocalSwitcherScope.(variant: Int) -> Unit)` and `LocalSwitcherScope.switchTo(variant: Int): Modifier` in `dev.tonholo.ssrcompose.producer`.
- `Consumer` (from `LocalConsumer.current`) gains `fonts: ConsumerFonts`, with `family(name: String): FontFamily`, which fails with a clear message for a name the session's font bundle does not have.
- `ConsumerComponent` keeps its signature. Its body becomes a Compose UI `Layout` that sizes itself to the device's report and carries a semantics property with the component's name, catalog version, values and callbacks, so the reader finds it. Each slot is a child `Layout` measured in the space the device reported for it.
- `ProducerLimits` gains `measuringRounds` (4 by default), `measurementsPerSecond` (30 by default, for `ComponentMeasured` and `ViewportChanged`, apart from the trigger limit) and `documentBytes` (8 MiB by default).
- `ProducerObserver` gains `onScreenNotSendable(screen, reason)` for content the producer cannot send, and `onLayoutNotSettled(screen)` when the measuring rounds run out.
- `ProducerLimits` gains `sceneTaskLimit` (1 second by default) and `ProducerObserver` gains `onSceneThreadHeld(screen, heldFor)`, called once when one task of that screen has held the scene thread longer than the limit ([ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)).
- The font bundles are given to the producer by the build (section "Fonts"), or by hand with `fonts(version) { family(name) { font(bytes, weight, italic) } }` in `Producer { }`.

#### Text sizes and the font scale curve

Proposed change of 2026-11-26: the device measures every server text and reports its sizes, and `ScaledBasicText` becomes the hook that applies them ("Text measured on the device (#194)", [ADR 0025](../../docs/adr/0025-device-measures-server-text.md)). What follows still holds for the producer's first layout; it no longer decides what the device draws.

Decided by the owner on 2026-11-21 ([ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md), which holds the options, the probes and the Compose source lines). The compiler plugin rewrites each call to foundation's `BasicText` in server code into `ScaledBasicText`, the library's copy of that overload, which provides `LocalDensity` with the device's density and `fontScale = curve.spToDp(size) / size` around the text and marks it in its semantics. One `LocalDensity` for the whole screen cannot work, since a node takes one density and each size needs its own factor (probe J of the ADR: 52 px where the curve gives 59). The scene keeps the device's density and font scale. The reader refuses a text with no mark, or whose laid-out size is not the curve's, with `UnscaledText`; `ScaledBasicText` leaves a text with `autoSize` unmarked, since the layout input the reader reads shows the style as written and not the size `autoSize` chose, and writes the sizes as the server wrote them, in sp; the device converts them with its own curve, exact under the conditions the ADR lists.

Test plan for the rewrite, in `compiler-plugin`, tests first, each compiled with the SSR and Compose compiler plugins as `CompileTestSupport` does, with `producer` on the class path:

1. In `producer` mode, a fixture provides the curve through the producer's internal `LocalScaledTextScene` (the producer's classes as a friend path) and calls `BasicText` with a `String` and with an `AnnotatedString`, with positional arguments, with named arguments in another order, with defaults left out, inside another composable, inside a lambda and inside an inline function; run in an `ImageComposeScene` at density 2.5 and font scale 1.3 with the emulator curve, the 16 sp and 24 sp texts are 59 and 77 px high and carry the mark. Break: skip the rewrite and they are 61 and 91 px.
2. The same fixture in `check` mode is rewritten too, and in `consumer` mode it is not: an app's own `BasicText` keeps the device's drawing. Break: rewrite in every mode.
3. A module with no catalog in `producer` mode is rewritten. Break: run the rewrite only where bridges are created.
4. With the SSR plugin registered after the Compose compiler, a fixture with only a `BasicText` call fails with `PLUGIN_ORDER`, not a crash. Break: drop the call-based order check.
5. With no curve provided, a rewritten call draws like plain `BasicText` and has no mark, so previews and a server developer's own Compose tests keep working. A function reference `::BasicText` that leaves arguments out is adapted into a call by the compiler, so its call is rewritten and marked; one that names every parameter crashes the Compose compiler on Kotlin 2.4.21 with or without this plugin. A producer test shows the reader refuses a function reference in code the plugin did not compile with `UnscaledText`.
6. The overload matcher, as a unit: a callee whose parameter types match no `ScaledBasicText` overload gives the "not supported yet" compile error naming the overload. Break: fall back to leaving the call.
7. In `producer`, a test reads each `ScaledBasicText` overload and each visible `BasicText` overload with `kotlin-metadata-jvm` and asserts the same parameter names, types, order and defaults, so a Compose upgrade that changes `BasicText` fails the build. Break: add a parameter to one copy.
8. The rewrite joins `PluginStepScaleTest` and `LargeModuleScaleTest`, inside SC-016's 2 seconds.

Producer tests for the copy and the reader, tests first: `ScaledBasicText` at 16 and 24 sp is 59 and 77 px high at density 2.5 and font scale 1.3 with the emulator curve, and its document says 16 and 24 sp; a line height of 24 sp on 16 sp gives two lines of 135 px at font scale 1.3, and at font scale 1.04 is laid out at `curve(24)` per line; a raw `BasicText` gives `UnscaledText` at font scale 1 and 1.3, also in a `LiveScreen`; `ScaledBasicText` under a `LocalDensity` the server code changed gives `UnscaledText`, since the size is compared in pixels at the scene's density, and the line height rule follows the scene's font scale and not that override; the document's line height is the mark's, also at font scale 1.04; `ScaledBasicText` with `autoSize` gives `UnscaledText` because it is left unmarked, and a hand-marked text laid out off the curve gives `UnscaledText` from the size check; a text with inline content gives `SeveralStyles`; a device change recomposes the text with the new curve and the new font scale.

#### Consumer API

- `SsrScreen` gains `fonts: ConsumerFonts`: the app's font version and families, by hand for now, with a default that holds neither. The build creates it from the declared fonts later (T055).
- `PlacedComponentScope.slot(name): @Composable () -> Unit` (T078) draws the slot's positioned content and reports the space the app gave it.
- `ComponentBindings {}` with no binding is a valid argument.

#### Fonts

The app's fonts travel in a font bundle of their own, with its own version, separate from the catalog ([ADR 0017](../../docs/adr/0017-app-fonts-travel-in-a-pinned-font-bundle.md)). The format is in [contracts/font-bundle.md](contracts/font-bundle.md), and the build steps in [contracts/build-tooling.md](contracts/build-tooling.md#fonts).

1. What is in it: `fonts.json` (format, `version`, and one entry per file with family, weight, italic, file name and SHA-256 fingerprint) and the font files, at `<family>/<weight>-<normal or italic>.<ttf or otf>`. Roboto is not in it.
2. How it is built: the app developer declares a font version and the families with their files in the module that sets `catalogVersion`. `ssrFontBundle` writes the bundle. `ssrFontVersion<Variant>`, one per Android variant, writes the font version into a generated resource for the consumer. `ssrFontCheck`, part of the build, fails when the declared fonts differ from the saved bundle of that version, so a changed font needs a new font version. `ssrFontDump` saves it to `ssr/fonts/<version>/`, which is committed and published like a catalog.
3. How its version is pinned and checked on the server: the server project declares each font version it holds with its location. `ssrFontSync` fetches `fonts.json` and the files, checks every fingerprint, saves them in `ssr/fonts/<version>/` and records the fingerprint of `fonts.json` in `ssr/fonts.lock`. `ssrFontVerify`, part of the build, checks the saved files against the lock file and `fonts.json`.
4. How the server loads it: `ssrFontResources`, cacheable, copies every saved bundle into the server's resources under `ssrcompose/fonts/<version>/` with an index of the versions at `ssrcompose/font-versions.json` (`FontVersionsIndex.PATH`). `Producer { }` reads them at start, checks each file's fingerprint again and that Skia's `FontMgr.makeFromData` reads it as a font (probe P11; Compose's own `Font(identity, data)` falls back silently, probe P8), and builds one set of `FontFamily`s per version. Each version has a font resolver of its own ([ADR 0030](../../docs/adr/0030-one-font-resolver-per-font-bundle-version.md#decision)). A missing or unreadable file makes `Producer { }` fail at start and names the version, the family and the file.
5. How the two sides agree at run time: the app sends its font version in `Introduce` (`fontVersion`, absent when it declares no font). The producer refuses an app whose font version it does not hold, with the kind "font version not supported". A session's `LocalConsumer.current.fonts` holds that bundle's families and the default family, the bundled Roboto. When `SsrScreen`'s fonts change to another version during a session, the consumer sends `FontVersionChanged`; the producer switches the session's fonts and lays the screen out again with its state kept when it holds that version, and otherwise answers `Refused` with "font version not supported", which ends the session. Each `Screen` names the font version it was laid out with, and the consumer draws each document with the fonts of that version, keeping the older fonts until a `Screen` with the new version arrives, so it never draws with fonts the producer did not measure.
6. On the producer, the reader maps each text's `FontFamily` back to its family name by the identity of its loaded fonts (probe P11). A family that is not from the session's bundle, and not the default, stops the screen with `ScreenUnavailable`. A text in the bundled Roboto family writes no `family`.
7. On the consumer, `SsrScreen`'s `fonts` holds the same families, from the app's own resources. A `family` it does not have is a mismatch, like a component with no binding: `ScreenProblem.Mismatch`, whose `component` then holds the family's name.
8. The default font is Roboto, carried by both the producer and the consumer ([ADR 0020](../../docs/adr/0020-bundle-roboto-as-the-default-font.md)). A text in a document with no `family` is drawn with it, never with the device's system font. The producer cannot make `FontFamily.Default` resolve to Roboto, so server code names a family: the library's default family is the bundled Roboto, reached through `LocalConsumer.current.fonts` (T128 adds `fonts` to `Consumer`; it does not exist yet). A text with no `family`, or with `FontFamily.Default`, stops the screen with `onScreenNotSendable`, which the reader does in T122 part B. A text in the bundled Roboto family writes no `family` in the document, and the consumer draws it with its own Roboto. Slice 3 pins that the bundled Roboto named in a scene measures with the bundled files. On Compose Multiplatform 1.12.2 desktop there is no public way to remap the default: `FontFamily.Resolver` is a sealed interface, `FontFamilyResolverImpl`, `SkiaFontLoader`, `PlatformResolveInterceptor` and `FontCache` are Kotlin `internal`, and `BasicText` reads no default text style. Measured on 2026-11-20 on macOS at 16 sp, density 1, for the text "Served by the producer, measured with Roboto": 355 by 19 px with the system font (no family or `FontFamily.Default`), 330 by 19 px with the bundled Roboto named as the family, and between 330 and 331 px as Skia measures the bundled file directly.
9. Weights and italic: Skia and Android pick a missing weight, or fake bold and italic, in different ways, which would move line breaks. So the producer only sends a text whose weight and italic match a file of its family exactly. For the default Roboto those are 400, 500 and 700, and 400 italic ([ADR 0020](../../docs/adr/0020-bundle-roboto-as-the-default-font.md)). Any other weight or italic stops the screen with `onScreenNotSendable`, which names the family, the weight and the italic. The device then draws with that exact file too, so nothing is faked on either side.

### 3. Data flow

1. The consumer waits for a positive window size and a usable space for the screen, then sends `Introduce` with the font scale, the layout direction and its font version, and `OpenScreen` with the viewport. An app whose font version the producer does not hold is refused.
2. The producer creates an `ImageComposeScene` with the viewport in pixels, `Density(density, fontScale)`, the device's straight values (each text gets its curve size from the `ScaledBasicText` the compiler plugin puts in place of `BasicText`, [ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md)), and the scene thread's dispatcher as `coroutineContext`, and sets its content to `Box(Modifier.fillMaxSize()) { screen() }`. The direction is given through `LocalLayoutDirection` at the root of the content, wrapping the root `Box`, and a direction change during a session updates that provided value, not the scene. The reason: on Compose Multiplatform 1.12.2 the `ImageComposeScene` constructor and the `layoutDirection` setter that take a direction are `@ExperimentalComposeUiApi`, and a Row of two 10 dp boxes in an Rtl scene put the second box at x = 0 with the provider and no opt-in. The scene is created, driven, read and closed on the producer's one scene thread, whose dispatcher is also given as `coroutineContext` ([Scenes and threads](#scenes-and-threads), [ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)).
3. After each change it renders the scene, reads the semantics tree into a document (section 4), runs the guard over every `Component`, assigns action IDs to remote clicks, and sends `Screen`. A document over `documentBytes` is not sent: `ScreenUnavailable` and `onScreenNotSendable`.
4. The consumer checks the document while decoding it (section 5, invariant 3). A pending document is composed and measured but not placed; the consumer keeps showing the last document that was not pending, or the loading state before the first one. Each `Component` is measured within its max size, and each slot reports its space. The consumer sends one `ComponentMeasured` with every changed component for the revision it holds, at most 20 times per second, merging changes in between.
5. The producer ignores a `ComponentMeasured` for an older revision (refined by T125: only for a component that changed after the revision it names, [ADR 0031](../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md)). Otherwise it writes the sizes into the holes' state, which lays the scene out again, and goes back to step 3. The document stays pending until every app component has a reported size and every slot a reported space. That takes one round per level of app components nested in slots, since a component inside a slot can only be measured after its parent's slot was laid out; the frame's depth limit (128 JSON levels, at least 4 per slot level) bounds it at 31 levels. Once everything has a reported size, sizes that keep changing stop after `measuringRounds` more rounds for one change: the producer sends the latest reported sizes, not pending, and calls `onLayoutNotSettled`. Every app component then has a reported size, so FR-076 holds.
6. A tap on a remote click sends `Trigger`. The producer runs the node's semantics `OnClick` action through the same path as a callback (T067), and a state change goes back to step 3. A tap on a local click shows the variant at once in a box of the largest variant's size and sends `Switched`; the producer makes it the selected variant, which lays the scene out again, and goes back to step 3, so the content around the switcher moves into place one round trip later. The device keeps its choice by switcher id meanwhile.
7. A device change, a viewport change, or a font scale change updates the scene's size or density and lays it out again. A `FontVersionChanged` for a held version switches the session's fonts and lays it out again. Remembered state is kept in each case. A `FontVersionChanged` for a version the producer does not hold ends the session with `Refused`.
8. Failures: screen code that throws, content the producer cannot send, or a guard failure gives `ScreenUnavailable` and the session stays accepted. A document the consumer cannot decode or check, or one with a size Compose cannot measure at the device density, ends the conversation with `AnswerUnreadable` (rule 10). A missing binding or font family is `ScreenProblem.Mismatch`.

### 4. Constraints and non-functional requirements

- Reading the result: the reader walks `ImageComposeScene.semanticsOwners` and each `SemanticsNode.children` of the unmerged tree, in order. Text, its style and line count come from `SemanticsProperties.Text` and `GetTextLayoutResult`. Background, border and shape come from each `ModifierInfo.modifier` as an `InspectableValue`, with `isDebugInspectorInfoEnabled` set once for the process. Clicks come from `SemanticsActions.OnClick`, scrolling from the `verticalScroll` and `horizontalScroll` inspector values. App components, slots and switchers come from the library's own semantics properties. A node with nothing to draw, no click and no semantics is folded into its parent, and its children's boxes are moved by its offset. None of these needed an opt-in (probe P9).
- The reader takes each node's box from the coordinates of the modifier that makes it a node, read through `layoutInfo.getModifierInfo()`: the first background or border of a decorated box, the `scroll` modifier of a scroll container, and the node's own semantics box for a text (where its lines are laid out) or for a box sent only for a click or semantics. A child's `x` and `y` are measured from the box of the nearest node that is sent, so a folded `Column`, `Row` or padding-only box needs no special case. `layoutInfo.coordinates` with `layoutInfo.width` and `height` is not used. Measured on 2026-11-20 in slice 3 at density 1: `layoutInfo.coordinates` is the node's inner position while `width` and `height` are its outer size, so `Box(Modifier.padding(8.dp).background(Red).padding(4.dp)) { BasicText(...) }` gave a position of (12, 12) with a size of 36 by 40, while the background's own modifier coordinates were (8, 8) with 20 by 24, where it draws; a `BasicText` with `Modifier.background(Red).padding(8.dp)` gave (8, 8) with 28 by 32. `SemanticsNode.boundsInRoot` is not used either: it gave the box inside the padding (probe P11), and it is clipped, so the rows of a `verticalScroll` below its viewport report an empty box. A text with no font size of its own reports `TextUnit.Unspecified`; the reader writes Compose's default text size, 14 sp, which `DefaultTextSizeTest` pins.
- What shows in that tree is observed, not documented: `Column`, `Row`, `Spacer`, a `Box` with only padding and an empty `Box` are not there; text, a background, a border, a click, a scroll container and a lazy list are (probes P5 and P6). Pinning tests (invariant 7) fail the build when a Compose upgrade changes it.
- Cost on the producer: once warm, 22.7 ms and 297 KB of heap per composed screen of 50 text rows (P7); 5.5 ms per frame (P4); on 2026-11-21, a frame of a 50-row screen with one changed text took 2.2 to 2.5 ms of CPU and a new 50-row screen 6.2 to 7.0 ms of CPU and 20 to 22 ms of wall time on one thread (P17); about 430 ms for the first scene of a cold JVM. Skia's native memory was not measured. At the 10,000 sessions bound the heap alone is about 3 GB. Slice 9 is a load test at 10,000 open screens that reports heap, native memory, the time to first screen at a stated arrival rate, and the frames and new screens per second the scene thread holds, against SC-005 (under 1 second) and SC-011.
- Size: the whole document is sent on each change. P3 measured 184 KB of JSON for 1,000 rows in a layout tree shape; a positioned node adds about 40 bytes. A screen of 5,000 nodes is about 1.3 MB, under the 8 MiB `documentBytes` default. Encoding and decoding 1,000 rows took 2.6 ms and comparing two equal copies 0.2 ms (P3). Sending only what changed is later work.
- Nesting: each level of children takes 2 JSON levels and a slot takes 4 (component, `slots`, slot, `nodes`). P1 and P2 measured 2 per layout level and 3 per slot in a tree shape. The semantics tree is flatter than the layout tree, since layout-only nodes are folded. `MAX_NESTING_DEPTH` stays 128, which allows about 60 levels of nodes.
- Latency: a screen with app components needs one round trip before it shows, and one more for each round of slot measuring. SC-005 (under 1 second on a local network) covers it; slice 9 measures it.
- Text: the producer measures with the font files the device draws with ([ADR 0017](../../docs/adr/0017-app-fonts-travel-in-a-pinned-font-bundle.md), [ADR 0020](../../docs/adr/0020-bundle-roboto-as-the-default-font.md)), the device's font scale curve and its density ([ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md)). The consumer draws text in the box it was given with clipping, so a difference left in line breaking clips and does not move other nodes.
- Accessibility: text is real `BasicText`, so TalkBack reads it and the device's text engine draws it. A remote click gets `onClickLabel` and `role`, a node with a description or heading gets them in its semantics, and the order of nodes is the producer's semantics order. App components keep their own semantics.
- Theme and native look: the producer reads the theme from `LocalConsumer.current.device.theme` and writes explicit colors. App components keep the app's theme and look.
- Lazy lists: not supported. The producer lays out all of a `verticalScroll` content. A `LazyColumn` or `LazyRow` stops the screen with `onScreenNotSendable`, since only its visible items are composed (P6: 7 of 1,000).
- Security ([the security rules](../../.ai/rules/security.md)):
  - Rule 3: the consumer checks every document while decoding it (invariant 3), and a broken one ends the conversation without a crash.
  - Rules 6 and 7: `ComponentMeasured`, `ViewportChanged` and the new `DeviceContext` fields are untrusted input. The producer refuses, without laying anything out, a size or space that is negative, not finite, or above 100,000 dp, a font scale outside its range, more than one measurement for one component, and more than 10,000 measurements in one message. 10,000 is far above a real screen (the owner's largest app has 1,085 marked composables in all) and keeps one message near 600 KB at about 60 bytes per measurement; a screen with more app components is not sent, so a first report always fits in one message and FR-076 holds. A measurement for an id that is not an app component of the latest revision is ignored and reported, and never fails the session. `ComponentMeasured` and `ViewportChanged` have their own limit, 30 per second per session by default, apart from the trigger limit, so they never crowd out taps. The consumer sends at most 20 per second, merging changes in between, so a 120 Hz screen or an app component that animates its size stays under it. Over the limit the producer drops nothing: it keeps the latest size of each component and the latest viewport, bounded by the components of the latest revision, and applies them when the next second starts. A measurement that changes no size lays nothing out. With `measuringRounds`, this bounds the layouts one consumer can cause to 30 a second.
  - Fonts: a font file is untrusted input on the server. It is capped at 16 MiB, pinned by its fingerprint in `fonts.json` and by `ssr/fonts.lock`, reviewed when first saved like a catalog, checked again by the producer at start, and parsed only by Skia. On the device, fonts come from the app's own resources. A `fontVersion` in an introduction is untrusted: it is checked like a catalog version and only names a bundle the producer already holds.
  - Rule 8: the producer logs no document, measurement or handshake value at a level that ships.
- Threads: Compose UI keeps process-wide state with no lock, so every scene of the process is created, rendered, read and closed on the producer's one scene thread, `ssr-compose-scene`, and the same thread is the dispatcher the scene gets as its `coroutineContext`, so its effects run there too ([Scenes and threads](#scenes-and-threads), [ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)). One lock for the whole process guards each scene step, so a scene driven from another thread by mistake is still safe. Encoding and sending a document run off the scene thread. A composition that blocks holds the scene thread and every other screen of the process waits, so the documentation tells server developers never to block in composition and to move blocking work into an effect that leaves the scene thread; a watchdog reports a screen that holds the thread longer than `sceneTaskLimit`. A session's loop renders and reads only when its own scene reports a change: its `FrameRecomposer`'s `invalidate`, its scene's `invalidateLayout` or `invalidateDraw`, its semantics listener, or a change to a state its last read read; it sends a frame only when its document or `pending` differs from the last one sent, or when a component has an input that no sent frame has numbered (T125 step 3) ([Waking and fonts for live sessions](#waking-and-fonts-for-live-sessions-241-242), [ADR 0028](../../docs/adr/0028-live-session-wakes-on-its-own-scene-invalidations.md), accepted). In Compose 1.12.2, an `invalidateDraw` call always follows `invalidateLayout` and the calls an added popup makes, so a test through `SceneHost` cannot pin `invalidateLayout` or the popup's call on its own; both are kept. Compose 1.12.2 gives every open scene its own global write observer and apply pump (`FrameRecomposer` calls `GlobalSnapshotManager.register` with each scene's own dispatcher), and the process keeps the shared `SnapshotNotifier` observer as well, so any global write still queues one small task per open scene on the scene thread; under the new rule that task no longer wakes or renders the session. At the 10,000 open screens of T129, one write costs about 10,000 such tasks, and T129 measures it. A screen that keeps asking for frames, such as an animation, renders again every 16 ms with the time of an injectable monotonic clock, since `render()` passes its `nanoTime` to every `withFrameNanos`. An idle screen stays suspended. A screen that keeps asking for frames renders about 62 times per second, and one scene thread is one core: it renders about 400 frames per second of a 50-row screen or builds about 45 new 50-row screens per second (ADR 0021, probe P17), so about 6 or 7 animating screens fill the scene thread and every other screen waits. T129 measures frames per second on one process, and #223 decides a frame budget for animating screens.
- Threads, probe results of 2026-11-20 on macOS, from before ADR 0021: with a single thread executor as the dispatcher and a `LaunchedEffect` that records its thread before and after `yield()`, 29 of 30 scenes ran both on the calling thread, inside the constructor, and 1 of 30 on the executor, and recomposition after a state write and `render()` also ran on the calling thread; passing the dispatcher as `coroutineContext` alone is not enough. Driven from the session thread, composition, the effect before and after `yield()`, and recomposition all ran on it. A state write from another thread leaves `hasInvalidations()` false until `Snapshot.sendApplyNotifications()` runs, then true. Scenes on several threads at once are not safe on Compose UI 1.12.2, since `NodeKindKt.classToKindSetMap` is a process-wide map with no lock.

### 5. Invariants

1. The consumer never arranges nodes on its own. Check: `git grep -n -E 'foundation.layout.(Column|Row)' -- consumer/src/commonMain ':!consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/problem'` finds nothing (the problem message is the app's own UI), and every node is placed by the one internal positioned layout at its `x` and `y`, except a child of a scroll whose own box is more than one viewport from what is visible, which is not placed, and a scroll inside the slot of an app component places every child ([ADR 0041](../../docs/adr/0041-a-scroll-places-only-the-children-near-its-viewport.md)).
2. Nothing on the wire is a bare list of app components. Check: `ScreenDocument.root` is a `DocumentNode.Box`, and `SlotContent.nodes` is a list of `DocumentNode`, any case. A codec test decodes example 3 exactly.
3. The consumer checks a document before drawing it. A negative or non-finite size, a non-finite position or one beyond 100,000 dp either way, a font size or line height not above 0 or above 1,000, `maxLines` below 1, a weight outside 1 to 1,000, a repeated id, a `Local` click to a switcher that is not in the document or a variant it does not have, a `selected` variant the switcher does not have, a largest size smaller than a variant's box, or a switcher with fewer than 2 or more than 16 variants fails decoding with `MessageDecodingException`. Check: one codec test per rule.
4. An app with no `@ConsumerComposable` renders server screens. Check: a consumer test with `ComponentBindings {}` and example 1, and T055's empty index test.
5. Composable logic runs on the producer only. Check: the consumer has no code that runs server code; a producer test changes a state and sees a new `Screen` with a new revision.
6. The guard covers every app component, inside layouts and slots. Check: a producer test with a component of another catalog version inside a slot inside a `Box` gets `ScreenUnavailable`.
7. What the reader sees is pinned. Check: `SemanticsVisibilityTest` in `producer` composes each foundation layout and modifier of section 2 and asserts which nodes appear, so a Compose upgrade that changes it fails.
8. A screen is never shown with an app component that has no reported size, and a pending document is shown only when it is confirmed: every component it marks `measured = false` was measured and reported for that revision, and every app component it shows measures exactly its box and slot spaces ([contracts/messages.md](contracts/messages.md#rules) rule 3f). Changed on 2026-12-09 by [ADR 0039](../../docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md); before it this said "a screen is never shown pending" ([One frame in flight and a confirmed show](#one-frame-in-flight-and-a-confirmed-show-344-346)). Check: a consumer test where a pending first document draws nothing before its report left, and draws once it is confirmed; a consumer test where a pending update with one pixel of difference in a size, a slot space or a slot name keeps the last shown document on screen; a consumer test where a document that is not pending draws at once; a producer test with app components nested three slots deep that stays pending until all are measured, then sends `pending = false`.
9. Each marked `core` type warns when used without an opt-in, and no public signature of `consumer`, `producer` or `core-testing` names one. Check: `InternalSsrComposeApiTest` counts the warnings; and `PublicSignatureMarkerTest` reads the Kotlin metadata of every compiled class of those three modules with `kotlin-metadata-jvm` and walks each public class, constructor, function, property, supertype and type parameter bound, and every type argument inside them, failing on a marked `core` type. It reads metadata, not source lines, so a signature that spans several lines is covered, and it sees `List<ScreenDocument>`, which the Kotlin Gradle plugin's JVM ABI dump does not: probe P12 showed that dump erases type arguments (`generic (Ljava/util/List;)V`), so the ABI dump is not used for this check. The metadata also tells an `internal` declaration from a public one, so an internal use is not flagged.
10. A font the producer measures with is the font the device draws with. Check: tooling tests that a declared font's bytes reach the saved bundle and the server resources unchanged and that `ssrFontCheck` fails on a changed font with the same version; a producer test that a broken font file stops `Producer { }` at start; a producer test that an unknown font version is refused, at the introduction and in a `FontVersionChanged`; a producer test that a `FontVersionChanged` for a held version keeps remembered state and sends a revision naming the new version; a consumer test that a document is drawn with the fonts of the version it names; a producer test that text in the bundled Roboto family is measured with the bundled files, and one that a text with no family gives `onScreenNotSendable`; and a consumer test that an unknown family is a mismatch.
11. The contract version stays 1. Check: `JsonMessageCodec.contractVersion` and messages.md agree.
12. Every scene step runs on the scene thread. Check: a producer test records the thread of scene creation, render, read, close and an effect for two screens and finds only `ssr-compose-scene` (T037); `ScreenScene` keeps the process lock as a guard for a scene driven from another dispatcher.
13. A composition that blocks holds back no thread but the scene thread. Check: a producer test where one composition blocks while twice as many screens as cores change, and a coroutine launched on `Dispatchers.Default` still completes before the composition is released (T037).
14. A screen that holds the scene thread longer than `sceneTaskLimit` is reported once per task. Check: watchdog tests with a manual clock (slice 3a), with no assertion on real time.
15. Every text in a document was laid out at the device's curve size, or the screen is refused. Check: the producer tests of section 2, "Text sizes and the font scale curve": a rewritten text measures 59 and 77 px at 16 and 24 sp with the emulator curve, and a raw `BasicText` and `autoSize` give `UnscaledText` at font scale 1 and 1.3; the compiler plugin tests 1 to 7 of that section.

### 6. Risks and edge cases

- A Compose upgrade changes what the semantics tree holds, or the inspector names. Invariant 7 fails the build; the reader is changed in the same upgrade.
- Custom drawing is invisible to the reader and lost. Documented for server developers; images and brushes are refused, not lost.
- A layer that a custom layout places with `placeWithLayer` has no inspector values. The reader refuses it when it scales or rotates the node, since the transform from the node to the scene's root is then more than a move, but alpha or a clip set inside that layer is not seen and is lost. Known gap.
- Text properties the reader does not refuse yet: `fontFeatureSettings` and `localeList` can move line breaks or where text sits, and the document cannot hold them. A plain refusal would refuse all Material 3 text, since its text styles set `lineHeightStyle` by default, so they need a design. #224 tracks it.
- Text measured on the server can wrap differently on a device, from another text engine (probe P21). Proposed answer: the device measures each server text and reports its sizes ("Text measured on the device (#194)", [ADR 0025](../../docs/adr/0025-device-measures-server-text.md)).
- A component whose size depends on its slot content, and slot content whose size depends on the component, can loop. Once every component has a reported size, `measuringRounds` bounds it at 4 more rounds for one change, and the latest reported sizes are sent.
- A late `ComponentMeasured` after the screen changed. It names an older revision and is ignored; the newer screen asks again. T125 narrows this to components that changed after that revision, so a screen that changes faster than a round trip still settles ("T125, app components as holes (#194)").
- Many sessions: memory at 10,000 open screens is not measured yet. Slice 9 measures it before the feature is called done.
- Skiko's native runtime is per OS. A server without it fails at the first screen; `Producer { }` checks for it at start and fails with a message that names the missing jar.
- `isDebugInspectorInfoEnabled` is a process-wide switch. Any other Compose code in the same server process also builds inspector info, a small cost.
- The consumer's device test environment: every Compose device test fails on the owner's Android 17 phone with `NoSuchMethodException: android.hardware.input.InputManager.getInstance` from Espresso (probe P10). Device work for this design runs on the emulator `emulator-5554`, or since 2026-11-26 on the two devices the owner allowed ("Text gate (T123)", "Where it runs"), with `ANDROID_SERIAL` set on every command and never on any other phone. P10 has not been checked again on the Pixel, so the Pixel is unproven until a device slice runs an existing device test there once. Slice M0 of "Text measured on the device (#194)" and slices 4 and 5 run on these devices.
- An older development build of either side fails at its first `Screen` with `AnswerUnreadable` ([ADR 0019](../../docs/adr/0019-contract-version-1-carries-the-document.md)).
- Text measured by Skia on the server and drawn by Android's text engine on the device, with the same font file, is not compared yet. It was the design's largest risk. The gate planned for it (T123) is dropped: under [ADR 0026](../../docs/adr/0026-producer-measures-text-with-layoutlib.md) the producer measures text with layoutlib's Android text classes, and the replay of recorded device layouts checks it in every build ("Text laid out by layoutlib (#194)").
- A Compose upgrade adds or changes a `BasicText` overload. The rewrite gives a compile error at the call, and the parameter test of `ScaledBasicText` fails the build ([ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md)).
- The plugin runs after the Compose compiler in a module with no bridge. The rewrite's own order check reports `PLUGIN_ORDER`, where a plain rewrite crashed the compile (probe R2 of [ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md)).
- The device's font scale converter stops matching the sampled curve after a Compose upgrade on the consumer. A consumer test compares `FontScaleCurve.spToDp` with the device's `Density.toDp` between and beyond the sampled sizes.
- Every probe ran on macOS arm64. A headless Linux server with `skiko-awt-runtime-linux-x64` is not checked; slice 3 runs the producer tests on Linux in CI.
- A server developer blocks in composition. Every screen of that process waits until it returns, while sessions and the rest of the server keep running. The watchdog reports the screen, the documentation states the rule, and isolation comes from running more producer processes ([ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)).
- A burst of new sessions. One scene thread builds about 45 new 50-row screens per second (P17), so a larger burst waits past SC-005's 1 second. T129 measures the time to first screen at a stated arrival rate; scale comes from more processes.
- State writes at 10,000 scenes. Compose registers one global write observer per open scene's dispatcher, and every scene's recomposer hears a change to any state some composition read, so any global write queues about 10,000 small tasks on the scene thread. Before the wake rule, each of them also woke its session and, for a state some composition read, rendered and read it (#241). With the wake rule of [Waking and fonts for live sessions](#waking-and-fonts-for-live-sessions-241-242) they render nothing: on a Mac, 3.5 to 11.3 ms of scene thread time per change from 100 to 2,000 sessions (P41). T129 measures 10,000.
- A Compose upgrade adds more process-wide state. Confinement to one thread covers it while every scene step stays on that thread (invariant 12).
- Scaling with more processes, and with the rejected class loader lanes, was measured on a loaded machine only (P18, P19). It is not proven on an idle one.
- Not settled here: how an app component keeps its state when it moves inside documents and slots (#183). The consumer keys each node by its id, which is stable while the producer's node lives.
- Until T125, `ConsumerComponent` still emits a node for the old `ScreenApplier`. A scene does not accept it: composing one in a scene throws `IllegalStateException: Invalid applier` (slice 3). So a screen with an app component cannot be hosted in a scene until T125 gives `ConsumerComponent` its `Layout` body and deletes `ScreenApplier`, `PlacedNode` and `PlacedNodeContent`.

### 7. Rejected alternatives

- The library's own layout composables with the consumer measuring, a draw-op document, or reading the internal `LayoutNode` tree: see [ADR 0015](../../docs/adr/0015-producer-renders-with-compose-ui-foundation.md).
- A fixed box for app components, or sizes declared in the catalog: see [ADR 0016](../../docs/adr/0016-app-components-measured-on-the-device.md).
- Fonts inside the catalog, configured by hand on the server, or sent by the consumer: see [ADR 0017](../../docs/adr/0017-app-fonts-travel-in-a-pinned-font-bundle.md). The system font as the default on the device, or no default: see [ADR 0020](../../docs/adr/0020-bundle-roboto-as-the-default-font.md).
- No local interaction now, or a general local state model: see [ADR 0018](../../docs/adr/0018-local-switcher-for-interactions-without-a-round-trip.md).
- Contract version 2: see [ADR 0019](../../docs/adr/0019-contract-version-1-carries-the-document.md).
- A tagged `ScreenContent` with a `Components` case, the design of the turned-down branch `feat/194/content-seam`. It keeps a screen that is only a list of app components arranged by the consumer, which is server-driven rendering.
- A process lock with scenes on each session's thread, a pool of threads behind one lock, composing on a recomposer the producer owns, warming Compose's cache, class loader lanes, and producer processes as a library feature: see [ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md) and [Scenes and threads](#scenes-and-threads).
- A scene `Density` that follows the font scale curve, a single `LocalDensity` for the whole screen, a library text composable that server code calls itself, and drawing text linearly on both sides: see [ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md).
- A scene that does not paint (`CanvasLayersComposeScene`). It is internal or experimental API; `ImageComposeScene` paints pixels nobody reads, at 5.5 ms per frame.

### Impact on T048, spec 001's tasks and the feature order

R18's `PlacedNode`, `ScreenApplier` and `PlacedNodeContent` parts describe code this design replaces; R18 stays as the record of T048.

T048's remaining pull requests (value, choice and list kinds in the compiler plugin) do not change: bridges call `ConsumerComponent` with the same parameters. Only its body changes, in slice 5 here, inside `producer`. Slice 1 moves the marker, which changes `ProducerNames` in `compiler-plugin`; it lands after the open T048 pull request merges, or the later of the two rebases.

Changes to `tasks.md` for the engineering-manager. Applied on 2026-11-20: tasks.md has T120 to T129 for slices 1 to 9 and the text gate, in this order, and every change below.

- New tasks for slices 1 to 9 and the text gate below, placed after T050 and before T054 is called done, since the MVP must show a server-rendered screen. Slice 6 is the exception: it needs the action IDs of T067, so it sits in User Story 2 after T067, and nothing in User Story 1 waits for it.
- T049: the applier and `PlacedNode` are replaced by the scene of slice 3. Mark it superseded by the slice 3 task.
- T054 and T042: drop `ProvisionalScreenContent` and FR-034's top-to-bottom wording; `SsrScreen` draws the document.
- T040 and T038: the session tests gain the viewport, the revision and `ComponentMeasured`.
- T051: `ProducerLimits` gains `measuringRounds`, `measurementsPerSecond` and `documentBytes`; the observer gains `onScreenNotSendable` and `onLayoutNotSettled`; `Producer { }` loads the font bundles and checks the Skiko runtime at start, and refuses an unknown font version.
- T061 and T067: remote clicks on server nodes use the same action IDs and `Trigger` path as callbacks.
- T072 to T074: a slot holds a `SlotContent` laid out by the producer, not a list of app components.
- T076: lift the block on required slots that accept only producer content (FR-011, FR-036).
- T077 and T078: become slice 5's `ConsumerComponent` body and `PlacedComponentScope.slot`.
- T047, T035 and T101: the font bundle steps (`ssrFontBundle`, `ssrFontCheck`, `ssrFontDump`, `ssrFontSync`, `ssrFontVerify`, `ssrFontResources`, and `ssrFontVersion<Variant>` for Android) and `ssr/fonts.lock`, for both build tools.
- T055: the build also creates `ConsumerFonts` from the declared font version and families.
- T051 and T054: the introduction carries the font version, and "font version not supported" joins `RefusalKind` and `ScreenProblem.Refused`.
- Quickstart and samples (T056, T069, T079): sample screens are written with foundation; a sample with no app component.
- Added on 2026-11-21 ([ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md)): T122 builds `ScaledBasicText`, its mark and the reader's `UnscaledText` checks, and keeps the scene's density linear. T130, after T122 and before T123, builds the compiler plugin's rewrite of `BasicText` with its own order check and the "not supported yet" error, for Gradle, with test plan items 1 to 8 of section 2, "Text sizes and the font scale curve"; T101 gives the Kotlin toolchain plugin the same. T123 measures server text written as `BasicText` and rewritten. T124 adds the consumer test that compares `FontScaleCurve.spToDp` with the device's `Density.toDp`. T056 and the server documentation say that server modules apply the plugin with `producer { }` even with no catalog, and that Material's `Text` and text from modules without the plugin are refused.

### 8. Slices

Each slice is tests first, one mechanism, and buildable on every commit. Each named test is written first and seen failing, and each has its own break.

1. One marker in `core` ([ADR 0014](../../docs/adr/0014-one-opt-in-marker-for-internal-api.md)). Test: `InternalSsrComposeApiTest` names each marked `core` type and counts one warning each; it fails because none is marked. Break: unmark one type and the count drops.
2. The document and messages in `core`. Tests: the codec decodes examples 1 to 3 and `ComponentMeasured` exactly and round trips them; one failing decode per rule of invariant 3; `DeviceContext` checks `fontScale`, `fontScaleCurve` and `layoutDirection`, and the curve converts sp to dp; `Introduce` carries `fontVersion`; `FontVersionChanged` and the `fontVersion` of a `Screen` decode; the font bundle reader in `core` accepts the example of contracts/font-bundle.md and rejects a bad file name, a repeated entry and a file over its cap. The new types are added beside the old ones, unused. Break per test: remove one check, or change one serial name.
3. The producer scene and reader. Add Compose UI, foundation and the Skiko test runtime to `producer`. Tests: `SemanticsVisibilityTest` (invariant 7); the reader turns a `Box` with background and border, a text and a `verticalScroll` into example 1's nodes without its click, and a `clickable` node is sent with no `click` until slice 6 (T126); a state change sends a new revision; an image, a brush, a lazy list and an unknown shape each give `onScreenNotSendable`; every scene step runs on the scene thread and a blocked composition holds back no other thread (invariants 12 and 13). Break per test: drop one case from the reader, or drive one scene step from the caller's thread.
3a. The scene watchdog ([ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)), after T051 adds `ProducerLimits` and `ProducerObserver`. Tests, with a manual clock: a task of one screen that passes `sceneTaskLimit` calls `onSceneThreadHeld` once with that screen and the time held; a task under the limit calls nothing; a later long task of the same screen is reported again. Then add `sceneTaskLimit`, `onSceneThreadHeld`, and the scene thread's record of the running task and its screen, read from a coroutine context element the scene's context carries. Break per test: report on every check, or never.
3b. The text rewrite, T130 ([ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md)). Tests: items 1 to 8 of the test plan in section 2, "Text sizes and the font scale curve". Then the IR step, registered by `SsrCompilerPluginRegistrar` in `producer` and `check` mode, its call-based order check and the "not supported yet" error, and the same mode and order in the Kotlin toolchain plugin (T101). Break per test; for the main one, skip the rewrite and the 16 and 24 sp texts are 61 and 91 px.
Text gate, dropped on 2026-11-26 and replaced by "Text measured on the device (#194)", whose slices M0 to M6 take its place; kept as the record of what was planned. After slice 3 and before slice 4. On `emulator-5554` or one of the two devices the owner allowed on 2026-11-26, with `ANDROID_SERIAL` set to it, draw a fixed set of strings (short, long and wrapping, Latin and one other script) at 12, 16 and 24 sp and font scales 1 and 1.3 with one font from a font bundle and with the default Roboto, and compare each one's line count and height with what the producer measured for the same font, density and width. The gate passes when every line count matches and every height is within 1 dp. If it fails, stop and report to the owner, since measuring on the producer would then need text overflow reports from the device. Its first run found the non-linear font scaling of Android 14 and later, so the producer measures with the device's `fontScaleCurve`, not with `fontScale` alone (section 2, "Messages"). A text with a line height in sp also runs at font scale 1.04, the band where the line height has a curve of its own. Server text in the gate is written as `BasicText` and compiled with the plugin, so the rewrite is what is measured ([ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md)). The design, and a first result from replaying the emulator's file that missed the rule in 10 of 60 rows (probe P21), are in "Text gate (T123)".

4. The consumer drawing and the switch-over. Tests: example 1 draws at its boxes with `ComponentBindings {}` (invariant 4); invariant 1's grep. Then `ProducerMessage.Screen` carries `ScreenDocument`, `ScreenContent`, `ProvisionalScreenContent` and the list loop are deleted, in one commit, since the type change breaks every caller at once. Break: place one node at 0, 0 and the bounds test fails.
5. App components as holes. Tests: `ConsumerComponent` reads as a `Component` node with its values; a pending document is not shown (invariant 8); the consumer reports a measured size; the producer lays out again and sends `pending = false`; a slot reports its space and its server content comes back laid out in it (example 3); the guard inside a slot (invariant 6); nested components stay pending until all are measured (invariant 8); `measuringRounds` stops a loop only after every component is measured; a first report with 10,000 components is accepted and one with 10,001 is refused; measurements over 30 per second are merged, not dropped. Break per test.
6. Remote clicks. Tests: a click on a `Box` gets an action ID, and a `Trigger` runs it and sends a new revision. It needs the action IDs of T067, so it is T126 in User Story 2; until then the reader leaves `click` out, and slice 9's contract test runs example 1 without it.
7. The switcher. Tests: every variant is composed and laid out, and `largestWidth` and `largestHeight` are the largest variant's size; a local click shows the variant at once in the largest box, moves no other node on the device, and sends `Switched`; the producer then sends a revision where the switcher's box and the content below match the new variant; the device keeps its choice when a revision still names the old variant; a `Switched` for an unknown switcher is ignored and for an unknown variant refused; `Switched` counts against the trigger limit; a bad switcher reference or a largest size smaller than a variant fails decoding. Break per test.
8. Fonts. Tests in `tooling` and `gradle-plugin` for `ssrFontBundle`, `ssrFontCheck`, `ssrFontDump`, `ssrFontSync`, `ssrFontVerify`, `ssrFontResources` and `ssrFontVersion<Variant>`; producer tests that measure with a loaded font, fail at start on a broken one, refuse an unknown font version at the introduction and in `FontVersionChanged`, switch fonts on a held version with remembered state kept, and measure text in the bundled Roboto family; a producer test that a text with no family or `FontFamily.Default` gives `onScreenNotSendable`; consumer tests that resolve a family, draw no-family text with Roboto and report an unknown family; a producer test that a text at weight 600, or italic at weight 700, in Roboto gives `onScreenNotSendable`. Break per test.
9. Load and device checks. A load test at 10,000 open screens of 50 rows that reports heap, native memory, the time to first screen at a stated arrival rate, the frames and new screens per second the scene thread holds, and the cost of one state write that every screen reads, on a machine whose load average it records; a contract test that runs examples 1 to 3 through the real producer and consumer; a look at each on an emulator or a device whose test libraries work.

### 9. Validation checklist

1. `ScreenDocument.root` is a `Box` node, and `DocumentNode` has exactly the cases `Box`, `Text`, `Scroll`, `Switcher` and `Component`.
2. No type, function or doc names a list of app components as a screen or slot. `ScreenContent` and `ProvisionalScreenContent` do not exist.
3. The codec tests decode examples 1 to 3 and `ComponentMeasured` exactly, and fail each rule of invariant 3 with `MessageDecodingException` only.
4. `DeviceContext` has `fontScale`, `fontScaleCurve` and `layoutDirection`, `Introduce` has `fontVersion`, `FontVersionChanged` exists, `Screen` names its `fontVersion`, `RefusalKind` has "font version not supported", `OpenScreen` has `viewport`, `ViewportChanged` exists, and `Screen` has `revision` and `pending`.
5. The producer hosts each screen in an `ImageComposeScene` with the viewport, density, font scale and direction, wrapped in a root `Box`.
6. The reader uses only public API, with no opt-in, and `SemanticsVisibilityTest` pins what it sees.
7. Unsupported content gives `ScreenUnavailable` and `onScreenNotSendable`.
8. `ConsumerComponent` keeps its signature; its node carries its catalog version; the guard walks every `Component`, in slots too.
9. The consumer places every node with one positioned layout and imports no `Column` or `Row`; a screen with no app component renders with empty bindings.
10. A pending screen is shown only when confirmed (invariant 8 as changed on 2026-12-09), and a pending update that is not confirmed keeps the last shown one; `ComponentMeasured` holds every changed component, is sent at most 20 times per second and merges changes in between; stale revisions are ignored; `measuringRounds` counts only rounds after every component is measured. T125's checklist replaces the last three parts ("T125: 9. Validation checklist").
11. A remote click uses the `Trigger` path; a local click shows the variant at once in the largest box, moves nothing else on the device, and sends `Switched`, after which the producer lays out again.
12. Fonts go from the app's declaration to the font bundle, the saved and pinned copy on the server, the server resources and the producer, with fingerprints checked at each step; the catalog holds no font; a broken font stops the producer at start; text in the bundled Roboto family, which the library's default family is, uses the bundled Roboto on both sides.
13. The marker exists once, in `core`, on the types ADR 0014 lists, and invariant 9's `PublicSignatureMarkerTest` finds no marked type in a public signature, and catches its own fixtures.
14. The load test ran at 10,000 open screens and its numbers are in this section.
15. Principle I gate, again: the producer owns arrangement (points 1, 5 and 9); a screen with no app component renders in an app with an empty catalog (point 9); nothing makes the catalog the only content or gives the consumer a layout decision (points 2 and 9); composable logic runs on the producer only (point 5 and invariant 5).
16. Text measured on the device: slice M0 passed on the device the owner named, and the validation checklist of "Text measured on the device (#194)" holds.
17. The producer refuses out-of-range measurements and viewports without laying out, ignores unknown ids, and merges, without dropping, `ComponentMeasured` and `ViewportChanged` over their own limit, apart from the trigger limit, each with a test.
18. An app component inside a switcher variant gives `onScreenNotSendable`.
19. `./gradlew build detekt --configuration-cache` and `./gradlew check --configuration-cache` pass.
20. Every scene step runs on the scene thread, the process lock stays as a guard, and T037's tests for invariants 12 and 13 pass.
21. The watchdog reports a screen that holds the scene thread past `sceneTaskLimit` once per task, tested with a manual clock, and the server developer documentation says composition never blocks.
22. The load test reports frames and new screens per second on the scene thread and the time to first screen at a stated arrival rate, with the machine's load average.
23. Text follows [ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md): the compiler plugin rewrites `BasicText` in `producer` and `check` mode and never in `consumer` mode, checks its own order, and errors on an unknown overload; `ScaledBasicText` matches each `BasicText` overload; the scene's density is the device's density and font scale; the reader refuses unmarked and wrongly sized text with `UnscaledText` and writes sizes in sp.

### Owner decisions of the second round

Asked through the engineering-manager and answered by the owner on 2026-11-20:

1. The default font: Roboto, bundled in the producer and the consumer; text in the library's default family is measured and drawn with it, never with the system font, and a text with no family is refused ([ADR 0020](../../docs/adr/0020-bundle-roboto-as-the-default-font.md), changed on 2026-11-20 after slice 3 found no public way to remap the default).
2. Font files at run time: a separate pinned font bundle with its own version, not an exception to FR-069, which stays as it was ([ADR 0017](../../docs/adr/0017-app-fonts-travel-in-a-pinned-font-bundle.md)).
3. `layoutDirection` in the device context, the viewport in `OpenScreen` and `ViewportChanged` are accepted in contract version 1.
4. The switcher is accepted as designed ([ADR 0018](../../docs/adr/0018-local-switcher-for-interactions-without-a-round-trip.md)).
5. After the review: switcher sizing is a fixed box sized to the largest variant at once, then `Switched` to the producer, which lays out again and sends a revision where the content around has moved; the device keeps its choice by switcher id; `Switched` is rate limited like triggers (ADR 0018).
6. After the CodeRabbit review: a font version change during a session is sent with `FontVersionChanged`; the producer switches to that bundle and lays out again with state kept, or refuses the session when it does not hold it.
7. After the T123 emulator run: the device sends its own sp to dp curve in `DeviceContext.fontScaleCurve`, and the producer measures text with it, since Android 14 and later scale text non-linearly (section 2, "Messages").
8. On 2026-11-21, after a worker found that a scene `Density` with the curve does not reach layout: the producer converts text sizes itself; the compiler plugin rewrites `BasicText` in server code; the factor is provided through `LocalDensity` around each text; the document keeps sizes in sp and the device converts them natively ([ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md)).

### Scenes and threads

Design for the threads of the producer's scenes, written on 2026-11-21 in design mode after T122 part B found that scenes built on several threads at once corrupt Compose UI ([ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)). The choice among the options below is the owner's; the recommendation is the scene thread with a watchdog.

What Compose UI shares across a process, read in the 1.12.2 sources (P13): the node kind cache `classToKindSetMap` (`NodeKind.kt` line 214), the layer scope, matrix and positional properties in `NodeCoordinator`'s companion object (lines 1649 to 1654) and `reusableGraphicsLayerScope` (`GraphicsLayerModifier.kt` line 825), all with no lock. The scene composes and applies changes in one call of its own recomposer (`FrameRecomposer.skiko.kt` lines 88 and 114), inside `render()`.

| Option | Correct | A composition that blocks | Throughput of one process |
|---|---|---|---|
| Lock, scenes on each session's thread (T122 part B) | Yes, 4 of 4 | Stops every screen, and every `Dispatchers.Default` coroutine of the server (P15) | One thread: 2.3 to 2.5 ms per frame with 12 threads (P17) |
| Lock with a watchdog | Yes | As above, and reported | As above |
| One scene thread, with a watchdog (recommended) | Yes, by confinement | Stops every screen of the process; nothing else waits; reported | One thread: 2.2 to 2.5 ms of CPU per frame, 6.2 to 7.0 ms of CPU and 20 to 22 ms of wall time per new 50-row screen (P17) |
| A pool of scene threads behind one lock | Yes | As the lock | One thread; the others wait |
| Compose on a producer-owned recomposer, apply under the lock | Not possible with public API | | |
| Warm the cache, then no lock | No guarantee: new node classes and the shared layer objects stay unlocked | Stops nothing else | Not measured; 5 of 5 warm runs passed (P14) |
| Class loader lanes, one Compose per lane | Yes, 4 cold lanes with no lock (P18) | Stops the screens of its lane, 1 in N (P18) | 1.6 to 1.7 times with 2 lanes, 1.2 to 1.3 times with 4, on a loaded machine (P18) |
| Several producer processes | Yes | Stops the screens of its process | 2.1 times with 4 processes, on a loaded machine (P19) |

The design:

- `producer/internal/scene` owns one scene thread for the process, `ssr-compose-scene`, a daemon thread started by the first scene, exposed as a `CoroutineDispatcher`. `LiveScreen` uses it as its dispatcher by default, and gives the scene its dispatcher plus a context element naming the screen as `coroutineContext`. Tests still pass their own dispatchers.
- `ScreenScene` keeps `withSceneLock` around create, render, read and close. On the scene thread it is never contended; it keeps a scene driven from another dispatcher correct.
- The scene thread records the task it runs and the screen named in the task's context. A watchdog checks it with an injected clock and calls `ProducerObserver.onSceneThreadHeld(screen, heldFor)` once when one task passes `ProducerLimits.sceneTaskLimit` (1 second by default). It never interrupts the thread: an interrupt reaches only some blocking calls and could land on the next screen's task.
- The snapshot notifier keeps its own dispatcher, off the scene thread, as now.
- The server developer documentation says a composable never blocks, and shows blocking work in a `LaunchedEffect` with `withContext(Dispatchers.IO)`. Probe P16: such an effect that slept 1.5 seconds let another screen show two changes in 21.8 ms.
- Scale and isolation beyond one core come from running more producer processes behind the server's own load balancer. Sessions share nothing, so the library needs nothing for it.

The principle I gate for this change: it moves only where the producer's own work runs. The producer still composes, measures and arranges every screen in its scene (points 1 and 4 of [the gate](#the-principle-i-gate)), the document and the wire do not change, so the consumer gains no layout decision (point 3), and a screen with no app component takes the same path as any other, so the zero-catalog path stays open (point 2). No option above moves layout to the consumer or limits content to the app's catalog.

### A state written while a composition is open (#414)

Written on 2026-12-16 in design mode for #414. The owner chose to detect a write that lands while a screen composes (option 1 of the issue) and to make that screen compose once more. This section says how, with public API only. It changes the owner's choice in one point, for the owner to confirm: the snapshot id compare is replaced by a process-wide apply observer (close to the issue's option 2), because the id says that something was applied, not which objects, and the only public way to make Compose recompose the right scopes needs the objects. Read in the Compose runtime sources 1.13.0 and 1.13.1 (`androidx.compose.runtime:runtime`, the version Compose Multiplatform 1.13.0 resolves); line numbers are from 1.13.0 and match 1.13.1.

#### Why the write is lost

- The `Recomposer`'s apply observer drops a changed object that is a `StateObjectImpl` and was never read by any composition (`Recomposer.kt` 1098, `!it.isReadIn(ReaderKind.Composition)`). The flag is process-wide on the object, set at the moment a composition reads it (`Composition.kt` 1147 to 1183), and never cleared (`StateObjectImpl.kt` 31).
- `SnapshotNotifier` sends apply notifications from `Dispatchers.Default`. When it sends one while a composition is open and before that composition first reads the state, the flag is still clear, the change is dropped, and the composition reads the old value from its snapshot. Nothing is left to wake the screen.
- When the flag is already set, nothing is lost: a change delivered while a composition runs waits in `pendingModifications` and is matched against that composition's reads when it ends (`Composition.kt` 862 to 905, 1014). So the gap is only the first composition read of an object, on a first composition or on a recomposition that reads it for the first time (a new branch, a new lazy item, a popup).
- Layout and draw reads are not affected: they run in the global snapshot and see every applied write, so `SnapshotStateObserver`'s own filter (`SnapshotStateObserver.kt` 649) has no stale window.

#### The decision: tell the Recomposer again, after the step

The fix does not try to invalidate scopes itself. It hands the dropped change to Compose a second time, once the composition's read has set the flag, and Compose's own observers do the rest.

1. `StaleReadTracker` (name to taste, `producer/internal/scene`), one per process. It registers one `Snapshot.registerApplyObserver` the first time it is used, and the scene host uses it before it creates its first `FrameRecomposer`. While a scene step is open, the observer adds every changed object to the step's written set. When no step is open it reads one volatile flag and returns.
2. A scene step has two kinds in `SkikoSceneHost`: composition steps (`setContent` and `frameRecomposer.performFrame`) and layout steps (`scene.measureAndLayout`, where subcompositions such as `BoxWithConstraints` run). Composition steps run inside `Snapshot.observe(readObserver = tracker::onRead)`. `onRead` returns at once when the written set is empty; otherwise, if the object read is in it, it adds the object to the step's stale reads. `Snapshot.observe` merges its observer into the composition's own snapshot, since `TransparentObserverMutableSnapshot` passes `mergeParentObservers = true` to the nested mutable snapshot the `Recomposer` takes (`Snapshot.kt` 482 to 545, 1915 to 1938). Subcompositions created during `measureAndLayout` run inside `Snapshot.withoutReadObservation`, which sets `mergeParentObservers = false` and hides reads from `onRead`. So layout steps (`trackLayoutStep`) run inside `Snapshot.observe(writeObserver = tracker::onOwnWrite)` to record writes made on the scene thread itself (including global writes whose notification `SnapshotNotifier` sends from `Dispatchers.Default`, and nested mutable snapshots applied on the scene thread), and touch every state in `written` that is not in `ownWrites`.
3. After the step, still on the scene thread and with no composition open, the host closes the step. For each stale read it takes `Snapshot.takeMutableSnapshot()`, calls `state.firstStateRecord.writable(state) {}` inside it, applies it and disposes it. `writable` copies the current record into the new snapshot and records the object as modified (`Snapshot.kt` 2454 to 2490, 2594), so `apply()` tells every apply observer that the object changed, with the same value. The flag is now set, so the `Recomposer` keeps the change, and the composition that read the old value is invalidated and composes once more with the new value.
4. If `apply()` fails, another write to that object landed after the composition read it. The `Recomposer` keeps that write's own notification because the flag is set, so the failure is ignored.
5. The snapshot id check from the work in progress is no longer needed: an empty stale set says the same thing, per object.
6. The written set holds strong references only while a step is open and is cleared when it closes. A composition that blocks (the invariant 13 case) keeps every object written meanwhile until it is released; the bound is the objects written during the longest step, which the watchdog already reports past `sceneTaskLimit`.

#### Why it is correct

- One scene thread (ADR 0021) means only one step is open at a time, and the touch in point 3 runs between steps. Its notification is sent inline by `apply()` on the scene thread, with no step open, and a mutable snapshot's apply does not fire the global write observer, so `SnapshotNotifier` does not send it again. A touch can never be caught by a later step and touched again, so there is no loop.
- Order of observers. A read that happens after the `Recomposer` dropped the change but before the tracker saw it would be missed. The tracker's observer is registered before any `Recomposer`'s, and apply observers run in the order they were registered (`Snapshot.kt` 645 appends to a list; 888 to 930 and 2197 iterate it). So the tracker sees each change before the `Recomposer` filters it: a read before that point set the flag in time, and a read after it finds the object in the written set. The second order is inside one read: the nested snapshot's observer calls the composition's observer, which sets the flag, before the tracker's (`mergedReadObserver`, `Snapshot.kt` 2057, called with the composition's observer first from `TransparentObserverMutableSnapshot.takeNestedMutableSnapshot`). This order is how the runtime works, not a documented promise. Step 1 of the worker's plan checks it, and the Compose upgrade check carries it.
- Step boundaries. A change whose notification arrives after the step has closed reaches the `Recomposer` after every read of the step, so the flag is set. A change counted in a step that the composition's snapshot already held gives one extra touch, which is harmless.
- Recompositions are covered the same way as a first composition, because `performFrame` and `measureAndLayout` are steps.

#### Cost per frame

- No write during the step: one volatile read per state read in the step, and the reuse of a transparent snapshot for `Snapshot.observe` (`reusableTransparentSnapshot`).
- Under load the scene thread is nearly always inside a step, so the fast path rarely applies: every applied write in the process is added to the written set (one concurrent set insert per changed object), and every read in the step pays one lookup while the set is not empty.
- A write during a composition step: one set lookup per state read, plus, for each object both written during the step and first read in it, one mutable snapshot, one record copy and one apply. During a layout step (`measureAndLayout`), each foreign write while layout is open gets one touch without a read check; any touched state that no composition reads is dropped by the `Recomposer`'s own `ReaderKind.Composition` filter, so the cost is one extra apply notification per foreign write during layout. In a 100-screen run with 500 state writes across 5 rounds and 50 unrelated writes, this measured 5 touches (0.01 touches per frame), 2 extra recompositions, 0 unrelated touches and 0 extra frames. The touched object's readers recompose once more; `FrameNumbering` drops a frame that did not change.
- An object written during a step that already had its flag set and is read in that step is touched too, since the flag cannot be read with public API. Layout reads in `measureAndLayout` are flagged the same way, although they need no fix.
- A touch reaches every apply observer of the process: every scene that reads the object recomposes (or lays out) once more, not only the stale one. For a state shared by many sessions that is one extra pass per reading session, each time a write to it lands in a step that reads it; at the 10,000 sessions of [Waking and fonts](#waking-and-fonts-for-live-sessions-241-242) it is one extra recomposer loop per reading scene. T129 should measure it; if it shows, the read check can be limited to reads inside composition (the step's `performFrame` and subcompositions) once the worker finds a public way to tell them apart.

#### ADR 0028 and invariant 13

- ADR 0028 holds: the touch is an ordinary change of the object, so only the sessions whose scenes read it wake, as for any write; the cost above is extra waking of those readers, not of other sessions. The tracker does not wake or render a session, so it is not the "process-wide apply observer that filters by what each scene read" that [Waking and fonts](#waking-and-fonts-for-live-sessions-241-242) rejects as a wake rule.
- Invariant 13 holds: `SnapshotNotifier` is unchanged and never waits for the scene thread. The tracker's observer adds to a concurrent set and never blocks.

#### APIs it relies on

All public, non-experimental, the same in 1.13.0 and 1.13.1: `Snapshot.registerApplyObserver`, `Snapshot.observe`, `Snapshot.takeMutableSnapshot`, `MutableSnapshot.apply` with `SnapshotApplyResult`, `StateObject.firstStateRecord` and `StateRecord.writable(state, block)`, the API for writing custom state objects. Runtime behaviour it relies on, unchanged in 1.13.1: the `ReaderKind.Composition` filter, the order of apply observers and the merge of observers into nested snapshots.

#### Limits

- A composition that runs outside the bracketed calls is not covered. If the worker finds one (for example lazy prefetch work queued on the scene thread), the bracket moves to the scene thread's task runner, which covers every task.

#### Not proven

- That the `ReaderKind` filter is the whole cause: step 1 proves it.
- That `setContent`, `performFrame` and `measureAndLayout` compose on the calling thread, which the thread-local bracket needs. `FrameRecomposer.performFrame` runs its queued dispatch inline (`FrameRecomposer.skiko.kt` 145 to 156); the worker's tests confirm it.
- That 1.13.1 is the latest released runtime: only the Gradle cache was checked, not the registry. In 1.13.1 the filter, the observer append, `DerivedState`'s visibility, `writable` and the observer merge in `Snapshot.observe` read the same; `MutableSnapshot.apply` and `mergedReadObserver` were read in 1.13.0 only.
- The cost at 10,000-session scale: 100 screens were measured above; 10,000 sessions await T129.

#### Rejected

- Bumping a root state or calling `key()` at the root: the wrapper and skippable content skip, and `key()` resets `remember` state.
- `Recomposer.invalidate`, `invalidateGroupsWithKey` or another invalidate-all: internal, and the scene's composition is private.
- Candidate a as given, recording every read and invalidating scopes directly: there is no public way to invalidate another scope. Its read recording is kept, cut to reads of written objects.
- Candidate b as given, calling the apply observers with an old set: there is no public call for it. The no-op `writable` in point 3 is the public way to do it.
- Candidate c, sending notifications only between steps: `SnapshotNotifier` stays off the scene thread so that other coroutines keep getting changes while a composition blocks (invariant 13). Pausing it is the issue's rejected option 3. A `withMutableSnapshot` applied on another thread also notifies inline, so moving the notifier would not close the gap anyway.
- Candidate d, a `CompositionLocal` read at the root of each node composable: it recomposes node composables, not the lambda that read the state (in both tests the content lambda reads it), and it recomposes the whole screen.
- Touching every object written during a step, with no read check: correct, but it repeats almost every write while the scene thread is busy.

#### Steps for the worker

1. Prove the cause before building. In a scratch test, read the state in a throwaway composition first; the first failing test must then pass with no fix. Then check that a no-op `writable` in an applied mutable snapshot reaches a `registerApplyObserver` and does not reach a global write observer, and that an observer registered first sees a change before one registered later. If the cause is wrong, stop and report. If only the order of observers fails, use the fallback: record every read of the step in a set and intersect it with the written set when the step closes, which does not depend on either order and costs one set insert per read.
2. Keep the two failing tests from the work in progress; drop `snapshotRefresh` and the snapshot id check from `SkikoSceneHost`.
3. Write the tracker's unit tests: an object written during a step and read after it is touched once; one read before the write, or written outside a step, is not touched; a touch never lands in the written set of the next step.
4. Build `StaleReadTracker` and register it before the first `FrameRecomposer`.
5. Bracket `setContent`, and `performFrame` with `measureAndLayout`, in `SkikoSceneHost`, and touch the stale reads after each step and before `settleStateWrittenWhileLayingOut`.
6. Look for a composition outside those calls (prefetch); if one exists, move the bracket to the scene thread's task runner.
7. Add a test for a lazy item that first reads a state while being measured, then run `SceneThreadTest`, `LiveScreenWakeTest` and the producer suite.

### Text gate (T123)

Dropped on 2026-11-26, not built. After the first result below, the owner chose that the device measures server text and reports its sizes ([ADR 0025](../../docs/adr/0025-device-measures-server-text.md), "Text measured on the device (#194)" below). Nothing under "Boundaries" to "Validation checklist" of this section is to be built; [ADR 0024](../../docs/adr/0024-text-gate-producer-half-in-contract-tests-jvm.md) is rejected. "First result" and "Results" stay as the record of probes P21 and P22.

Designed on 2026-11-26 for the part of T123 that PR #212 did not build: the producer half, the cases T123 still lacks, and the comparison. Where the producer half lives is [ADR 0024](../../docs/adr/0024-text-gate-producer-half-in-contract-tests-jvm.md).

#### First result, before anything is built

Probe P21 replayed the 60 rows the emulator recorded in PR #212 through the real producer, with the real rewrite, and missed the gate's rule in 10 of 60. That is the stop-and-report case of T123, so this design goes to the owner with it. Nothing below changes the tolerance, the case list or producer code to make it pass.

Two causes, both seen in P21's numbers:

- Each line's height differs by about 1 px between Android and Skia, and the difference adds up with each line. Roboto at 24 sp and font scale 1: the device's lines are 73 px each (219 px for 3 lines, 803 px for 11), the producer's 74 px (222 and 814). Open Sans at 16 sp and font scale 1.3 goes the other way: the device has 730 px for 10 lines, the producer 720. At density 2.625 one line is 0.38 dp off, so 3 lines are over 1 dp.
- A line break at the edge of the width. "Καλημέρα κόσμε" in Roboto at 24 sp and font scale 1.3 is 525.9 px wide on the producer, in a box of 525 px, so it wraps to 2 lines where the device kept 1. Any difference in width between two text engines, however small, flips a break for some text.

The 50 rows that pass are within 0.38 dp. Every text size the producer laid out matched the device's: `density * curve.spToDp(size)` equals each row's `fontSizeInPx` to 0.001 px, so the curve and the rewrite are right and the misses come from line metrics and line breaking. P21 ran on macOS; the producer runs on Linux in CI and in production, and the Linux numbers are unproven.

#### Boundaries

- `contract-tests` owns the gate: the case list and file format in `src/textGate/kotlin` (package `dev.tonholo.ssrcompose.contracttests.textgate`), the device half in `src/androidDeviceTest`, and the producer half and the comparison in a new `src/jvmTest`, on a new `jvm()` target (ADR 0024). The JVM tests know the producer only through its public `ScaledBasicText`, reached by the rewrite, and the test fixture below.
- `producer` gains a test fixture, `producer/src/testFixtures/kotlin/dev/tonholo/ssrcompose/producer/textgate/`, not published (the `catalog-model` pattern). It measures one composable in a `ScreenScene` and knows nothing about cases, files or devices.
- `compiler-plugin` is unchanged. It runs on the JVM tests of `contract-tests` in `producer` mode with no catalog.
- `core` gains one function, so the consumer and the device half sample a curve the same way (slice G1).
- `consumer` changes only to call that function. It never learns about the gate.

#### Interfaces

The device file, schema version 2. `TextGateMeasurementFiles.SCHEMA_VERSION` becomes 2 and `decode` refuses version 1, as it refuses any other version. Each `TextGateMeasurement` gains two fields and keeps every other one:

- `lineHeightInSp: Float?`, null when the case sets no line height.
- `fontScaleCurve: FontScaleCurve`, the `core` type, sampled at `FontScaleCurve.SAMPLED_SIZES` with the same `Density(density, fontScale)` the case was drawn with, exactly as the consumer samples it for `DeviceContext`. The producer replays each row with this curve, never with one it derives itself.

The case list. `TextGateCase` gains `lineHeightInSp: Float?`; its id adds `/lh<N>sp` when it is set, so the ids of PR #212's 60 cases stay as they are. `TextGateCases.all` becomes 2 fonts, 5 samples, 3 sizes (12, 16, 24 sp), 3 font scales (1, 1.04, 1.3) and 2 line heights (none, and 1.5 times the size: 18, 24 and 36 sp), 180 cases. Font scale 1.04 is inside the band from 1.03 to 1.05 where Android converts a line height in sp on its own (ADR 0023), and 1 and 1.3 are outside it, so the same text is seen under all three line height rules. The device sets each font scale through `LocalDensity`, as `TextGateRecorder` does today, never through a system setting: Compose's own `FontScaleConverterFactory` in `ui-unit-android` 1.12.1 converts sizes for that `Density`, which `Density(context)` also uses (read in the class files, P22).

One file per device. Each recorded file lives at `contract-tests/src/androidHostTest/resources/textgate/<device key>/text-gate-measurements.json`, and a new `TextGateRecordings` object in `src/textGate` lists the device keys, such as `sm-p615-api36`. The device test writes `TextGateMeasurementFiles.FILE_NAME` as now; the worker puts the file under its key. Two devices never share a file.

`core`: `FontScaleCurve.Companion.sample(spToDp: (sp: Float) -> Float): FontScaleCurve`, which calls `spToDp` at each of `SAMPLED_SIZES`. The consumer's internal `Density.fontScaleCurve()` becomes `FontScaleCurve.sample { sp -> sp.sp.toDp().value }`, and the device half calls the same function.

The producer test fixture, public inside the fixture only:

- `ProducerTextScene(widthPx: Int, density: Float, fontScale: Float, curve: FontScaleCurve)`.
- `measureProducerText(scene: ProducerTextScene, content: @Composable () -> Unit): ProducerTextMeasurement`. It opens a `ScreenScene` with `SceneSetup(widthPx, heightPx, Density(density, fontScale), LayoutDirection.Ltr)`, `Dispatchers.Unconfined` and `ScaledTextScene(curve, fontScale)`, as the producer's own test scenes do, sets the content, renders once, and reads the one text node of the unmerged semantics tree. It fails when there is not exactly one text node. The scene's height is a fixed 10,000 px, far above the tallest case (P21's tallest was 1,316 px).
- `ProducerTextMeasurement(lineCount: Int, heightPx: Int, isMarked: Boolean, isSendable: Boolean)`: the line count and height of the node's `TextLayoutResult`, whether it carries `ScaledTextMark`, and whether `readScreen` with the same density and curve gives a document.
- `producerDefaultFamily(): FontFamily` and `producerRobotoRegularBytes(): ByteArray`, giving the producer's own default family and the bytes of its Regular file.

The build wiring of the JVM tests is in ADR 0024.

#### Data flow

1. On the device (slice G2), the recorder draws each case with foundation `BasicText` inside `LocalDensity(density, fontScale)` and a 200 dp box, with the case's line height, and writes each row with its curve.
2. On the producer (slice G5), the comparison reads every file `TextGateRecordings` names. For each row it builds the font family: Roboto is `producerDefaultFamily()`, the producer's default family, and Open Sans is `Font(identity, data)` from the bytes of `ph-fonts-open-sans` 5.0.4. It measures the row's text with `measureProducerText`, at the row's `widthInPx`, `density`, `fontScale` and `fontScaleCurve`, through a server text composable in `src/jvmTest` that calls `BasicText` inside a box `widthInDp` wide, with the row's weight, size and line height. That `BasicText` call is what the plugin rewrites.
3. It compares every row, then writes a report and then asserts. A failure of any step is a failure of the gate.

#### The comparison

A row passes when the line counts are equal and `abs(producer heightPx - device heightInPx) <= density` (1 dp, in pixels). Before the comparison, each row must also hold all of these, or the gate fails and names the row:

- The font is the same file: the SHA-256 of the bytes the producer used equals the row's `fontSha256`, for Roboto from `producerRobotoRegularBytes()`. Skia must read the bytes as a typeface (`FontMgr.default.makeFromData` not null), since Compose's `Font(identity, data)` falls back to the default font without an error for bytes that are not a font (probe P8). P22 found both fonts are the same bytes on both sides: Roboto `7277cfb8…`, Open Sans `c53aceea…`.
- The curve converts as the device did: `abs(density * curve.spToDp(sizeInSp) - fontSizeInPx) <= 0.01 * density`. At 16 sp this checks the interpolation between the sampled sizes, condition 2 of ADR 0023.
- The rewrite ran: `isMarked` is true.
- A Roboto row is sendable: `isSendable` is true. An Open Sans row is not checked for it, since the reader refuses every family but the bundled Roboto until T128.

No way to pass by comparing nothing:

- `TextGateRecordings.all` is not empty.
- Each file's case ids equal `TextGateCases.all`'s ids, in order, and that list is not empty.
- The number of rows compared equals `TextGateCases.all.size` for each file, counted from the results, not from the input.

The comparison is a pure function, `TextGateComparison` in `src/jvmTest`, from rows and producer measurements to one result per row, so its rule has unit tests with made-up numbers apart from the gate itself.

#### When a case fails

The gate test fails and lists every failing row with both line counts, both heights in px and dp, and the difference. It also writes the whole table, failing or not, to `contract-tests/build/reports/text-gate/<device key>.md`. The worker stops there: no change to the tolerance, the case list, the fonts, the producer or the plugin, and no retry on another device to find one that passes. It reports the table to the engineering-manager, who reports to the owner. R20 says what comes next if the gate fails: measuring on the producer then needs text size reports from the device, a new design.

#### Where it runs

- The device half runs by hand on one device the owner names, with `ANDROID_SERIAL` set to it. It is a recording, not a pass or fail test, and runs again only when the case list, the file format or the Compose version changes.
- The comparison is in `./gradlew :contract-tests:jvmTest`, so `./gradlew build` runs it, locally on macOS and in CI's `Build` job on `ubuntu-latest`, on every pull request. The producer ships on Linux, so the Linux run counts. If macOS and Linux give different results, that is a gate result to report too.
- Devices. On 2026-11-26 the owner allowed two devices besides `emulator-5554`: a Pixel 7 Pro (API 37, density 2.975 from an override) and a Samsung SM-P615 tablet on LineageOS (API 36, density 1.5), with the limits in the brief: set the serial on every command, install only our own test APKs, change no setting, unlock nothing. The curve tables are Compose's own, inside the app (P22), so a second device on the same Compose version adds no curve coverage; it adds another text engine (Android 16 against 17) and another density, and the per-line rounding P21 found depends on density. The tablet is the safer first choice: its API level is the one the emulator ran, and the Pixel's Android 17 failed every Compose device test in probe P10. Unproven: whether the device half runs on either device (no device command could run for this design), and whether P10 still fails on the Pixel. Slice G2 proves both, the Pixel first with one run of the existing device test before any new code.

#### Invariants

1. One case list and one file format, in `contract-tests/src/textGate`. Check: `git grep -n "data class TextGateMeasurement"` finds one file.
2. The gate's server text is rewritten. Check: `TextRewriteWiringTest` (slice G4) and `isMarked` on every row (slice G5).
3. The plugin runs before the Compose compiler on the JVM tests. Check: the rewrite's own `PLUGIN_ORDER` check fails the compile otherwise (P22).
4. Only the gate's server text is rewritten: `producer`'s main and test compilations never get the plugin. Check: `UnscaledTextRefusalTest` in `producer` still passes, since it relies on a raw `BasicText` being refused.
5. The gate never compares zero cases. Check: the three counts under "The comparison", each with a unit test in `TextGateComparisonRuleTest`.
6. The producer test fixture is not published. Check: `./gradlew :producer:publishToMavenLocal` puts no `test-fixtures` jar in `~/.m2`, and `:producer:verifyMavenPublications` passes.
7. The device sets font scale only through `LocalDensity`. Check: `TextGateRecorder` reads no system setting and changes none; review.

#### Risks and edge cases

- The gate fails (P21). Handled by "When a case fails"; the owner decides.
- Linux and macOS differ. Skia reads glyph metrics through a different font backend on each system, which can move both causes of P21 (not checked in Skiko's source). The first CI run of slice G5 shows it.
- A newer text engine on the device. The Pixel on API 37 may differ from API 36. Only a recording there shows it, after P10 is checked.
- Size of the run. P21 opened 120 scenes in one test with no trouble (its time was not measured), and PR #212 drew 60 cases in one device test, so 180 cases stay in one test on each side. The comparison test records its own time in the report so a slow run shows.
- A case near the edge of the width can flip on any change of font, size or engine. The case list is fixed and never tuned to dodge one.
- The device file is stale after a Compose upgrade. The file records `deviceModel` and `sdkInt`; the Compose version is not in it. Slice G2 adds nothing for it; a Compose upgrade re-records by hand, which the testing rules' row should say.

#### Principle I

- The producer owns the arrangement. The gate changes no wire type, no reader rule and no producer code. The producer still lays out every text in its scene with `ScaledBasicText` and sends the box; the device draws in it (rule 14 of the architecture rules).
- A screen with no app component renders. The gate's screen is server text only, compiled in `producer` mode with no catalog, the zero-catalog path of rule 15 and T130 item 3.
- Nothing makes the catalog the only content. The gate holds no app component and no catalog. If it fails, the fallback R20 names keeps the producer measuring and adds a size report from the device, as app components do (ADR 0016); it gives the consumer no layout decision.

#### Slices

Each is tests first, one mechanism, compile and detekt on every commit, the tests the change affects plus its new ones while building, and the full suite once before the push. Sizes from the table in `.ai/agents/engineering-manager.md`.

- G1, small. `FontScaleCurve.sample` in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/handshake/FontScaleCurve.kt`, and the consumer's `ComposeDeviceValues.kt` calls it. Test in `core`: a `spToDp` given as a lambda gives one point per sampled size with its dp. Break: skip one size. The consumer's existing tests cover the call.
- G2, medium, needs a device. The device half, version 2, and its recording: `lineHeightInSp` on the case, font scale 1.04 and the line heights in `TextGateCases`, `lineHeightInSp` and `fontScaleCurve` on the measurement, schema 2, `TextGateRecordings`, the recorder drawing the line height and recording the curve with `FontScaleCurve.sample`, and `RecordedTextGateFileTest` reading every recording. Host tests first in `contract-tests/src/androidHostTest/.../textgate/`. Before any new code, one run of the existing device test on the Pixel settles P10. Then the recording on the device the owner named, with `ANDROID_SERIAL` set, and the new file is committed in the same commit as the code, so every commit is green; PR #212's emulator file is removed in that commit, its numbers kept here under "Results". Copying the file off the device is unproven, and PR #212 does not say how it was done. The connected test task removes the test APK after the run, and the app's external files folder goes with it, where `TextGateDeviceTest` writes today. So the device test writes the file to the folder the instrumentation argument `additionalTestOutputDir` names, which the Android Gradle plugin copies to `contract-tests/build/outputs/connected_android_test_additional_output/` after the run, and the worker takes it from there. If that folder stays empty on AGP 9.5.1's Kotlin Multiplatform library plugin, the worker stops and reports; it does not keep the test APK installed or change any device setting to get the file.
- G3, medium. The producer test fixture: `java-test-fixtures` on `producer`, its two variants left out of the publication, and `ProducerTextScene`, `measureProducerText`, `ProducerTextMeasurement` and the two Roboto functions in `producer/src/testFixtures/kotlin/dev/tonholo/ssrcompose/producer/textgate/`. Tests first in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/textgate/ProducerTextMeasurerTest.kt`: `ScaledBasicText` at 16 sp on the emulator curve at density 2.5 and font scale 1.3 is 1 line, 59 px, marked and sendable; a raw `BasicText`, which `producer` does not rewrite, is not marked and not sendable; two texts fail the measure. Break per test.
- G4, complex. The `jvm()` target of `contract-tests` and the plugin wiring of ADR 0024, with one test, `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/textgate/TextRewriteWiringTest.kt`: a server text written as `BasicText`, measured with the fixture, carries the mark. Break: leave the plugin off the classpath and it is not marked; reverse the order and the compile fails with `PLUGIN_ORDER` (reported, not a test). Complex because it is a new pattern that crosses three modules.
- G5, medium. The comparison in `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/textgate/`: `ServerText.kt` (the `BasicText` composable), `TextGateFonts.kt` (the producer's family per `TextGateFont`, with the SHA-256 and Skia checks), `TextGateComparison.kt` (the pure rule), `TextGateReport.kt` (the table) and `TextGateComparisonTest.kt` (the gate). Tests first: `TextGateComparisonRuleTest` with made-up rows, one per rule: a line count one off fails; a height exactly 1 dp off passes and one pixel more fails; zero recordings, an empty case list, a missing case and a row compared twice each fail; a wrong SHA-256 or bytes Skia cannot read fail. Then the gate runs on the recorded file. If it fails, stop and report as "When a case fails" says.
- G6, trivial, the system-architect in validate mode. Record the numbers under "Results" below.

#### Validation checklist

1. `contract-tests` has a `jvm()` target, and only its `jvmTest` compilation has `:compiler-plugin` on its plugin classpath, with `mode=producer` and the order flag of ADR 0024; `producer` applies no compiler plugin of ours.
2. The plugin id in the wiring comes from the Gradle property `ssrcompose.compiler.plugin.id`.
3. One `TextGateMeasurement`, one `TextGateCases`, both in `contract-tests/src/textGate`.
4. Schema 2 has `lineHeightInSp` and `fontScaleCurve`, and decoding version 1 fails.
5. `TextGateCases.all` holds 180 cases with font scales 1, 1.04 and 1.3, and line heights of none and 1.5 times the size; PR #212's ids are unchanged.
6. The device half and the consumer both sample the curve with `FontScaleCurve.sample`.
7. The recorder sets font scale only through `LocalDensity`.
8. The producer test fixture is not published and is used only by `contract-tests`' JVM tests and `producer`'s own tests.
9. The gate measures through `ScreenScene` with `ScaledTextScene(curve, fontScale)` from each row, never a curve derived on the producer.
10. Every row checks the font's SHA-256, Skia reading the bytes, the curve against `fontSizeInPx`, and the mark; Roboto rows check `isSendable`.
11. The gate cannot pass with zero recordings, zero cases or fewer rows compared than cases, and `TextGateComparisonRuleTest` has a test for each.
12. A failure lists every failing row, and the report file is written before the assertion.
13. No tolerance, case, font or producer change was made after a failing run.
14. `./gradlew build` runs the gate, and CI's `Build` job ran it.
15. The numbers are recorded under "Results", per device and per host system.
16. Principle I: no wire type, reader rule or producer code changed; the gate's screen has no app component and no catalog.

#### Results

| Run | Device file | Producer host | Cases | Missed the rule | Largest height difference |
|---|---|---|---|---|---|
| P21, 2026-11-26 | PR #212's emulator file: `sdk_gphone64_arm64`, API 36, density 2.625, schema 1 | macOS arm64 | 60 | 10 | 30.86 dp (a line break), 4.19 dp from line heights |

The 10 rows that missed, device then producer, as line count and height in px:

| Case | Device | Producer | Difference |
|---|---|---|---|
| `roboto-regular/latin-wrapping/24sp/x1.0` | 3, 219 | 3, 222 | 1.14 dp |
| `roboto-regular/latin-long/24sp/x1.0` | 11, 803 | 11, 814 | 4.19 dp |
| `roboto-regular/greek-short/24sp/x1.3` | 1, 81 | 2, 162 | line count |
| `roboto-regular/greek-long/24sp/x1.0` | 9, 657 | 9, 666 | 3.43 dp |
| `open-sans-regular/latin-wrapping/16sp/x1.3` | 3, 219 | 3, 216 | 1.14 dp |
| `open-sans-regular/latin-wrapping/24sp/x1.0` | 3, 255 | 3, 258 | 1.14 dp |
| `open-sans-regular/latin-long/16sp/x1.3` | 10, 730 | 10, 720 | 3.81 dp |
| `open-sans-regular/latin-long/24sp/x1.0` | 11, 935 | 11, 946 | 4.19 dp |
| `open-sans-regular/greek-long/16sp/x1.3` | 8, 584 | 8, 576 | 3.05 dp |
| `open-sans-regular/greek-long/24sp/x1.0` | 9, 765 | 9, 774 | 3.43 dp |

### Text measured on the device (#194)

Since 2026-11-27 this design is fallback D of "Text laid out by layoutlib (#194)" below and of [ADR 0026](../../docs/adr/0026-producer-measures-text-with-layoutlib.md), which was accepted with option L2b. Its ellipsis fix holds in every option. Nothing in it past slice M0 was approved; do not build it unless the owner chooses D.

Proposed on 2026-11-26. After probe P21 the owner chose that the device reports text sizes back to the producer ([ADR 0025](../../docs/adr/0025-device-measures-server-text.md), which holds the options table). On 2026-11-26, after reading that table, the owner answered "Yes both": yes to option (a), text waits for the device, and yes to running slice M0 on the tablet now. That approves building slice M0 only. Slices A0 and M0b to M6 are not approved yet, and neither are the `textPendingLimit` fallback, the refusal of `onTextLayout` and of `minLines` above 1, whole pixels on the wire for text, and the removal of PR #212's recorder and recorded file. This section is the design. The wire shape below goes into [contracts/messages.md](contracts/messages.md) and [data-model.md](data-model.md) only after approval (slice A0), so it is written in one place until then.

#### Evidence

- P23 to P25 ran the producer side with a fake device: Skia laying the same text out with its font size changed by 3%, 0.5% or -0.5%, so its sizes differ from the producer's own by up to a few pixels, as P21's real ones do (about 1 px per line). After the producer applied the fake device's answers, every text of 13 layouts sat at exactly the box and position the fake device gives it when it lays the layout out on its own: 39 runs of 39 (P25). Every layout settled in 1 or 2 round trips.
- Compose's text rules, read in the 1.12.1 sources: the width a paragraph is laid out at is `maxWidth` when `minWidth == maxWidth`, else the ceiled max intrinsic width kept between `minWidth` and `maxWidth` (`LayoutUtils.kt`, `finalMaxWidth`, lines 38 to 66). `maxHeight` reaches the paragraph (`finalConstraints`, line 34), but on Android it changes the lines only when the overflow is `Ellipsis`, the text is taller than `maxHeight` and `maxLines` is above 1 (`AndroidParagraph.android.kt` line 286); otherwise it only clips the box, and foundation itself lays out again only when `maxHeight` is below the paragraph's height (`ParagraphLayoutCache.kt` line 340).
- A pixel size the device reports survives the document's dp and the device's way back, `Dp.roundToPx()` (`roundToInt`): 0 misses for every pixel from 0 to 1,000,000 at densities 1, 1.5, 2.625, 2.975, 3.5 and 10. `ceil` and `floor` miss up to 80,099 of them (P25).
- Unproven: that on a device, `TextMeasurer` gives the same size and baselines as `BasicText` under the same constraints, and that `BasicText` drawn in a fixed box of that size draws the same lines. On desktop Skia they matched in every case of P23 and P25. Slice M0 proves it on a device before any other slice.

#### Boundaries

- `core` owns the wire: a `measure` request on a pending `Text` node and the `TextMeasured` message, with their checks.
- `producer` owns every decision: which constraints each text is measured with (its Compose layout asks them), what is asked, when a document is pending, what is remembered, and where every node goes. The device's numbers enter only through the measure policy of `ScaledBasicText`.
- `consumer` measures what it is asked, with the same text style it draws with, and reports numbers. It never places, orders or sizes a node on its own.
- `compiler-plugin` is unchanged. Its rewrite is what puts every server `BasicText` through `ScaledBasicText`.

#### What the device measures and reports for one text

The producer asks for a text by width queries. A query is `TextWidthQuery(minWidth: Int, maxWidth: Int?, maxHeight: Int?)` in pixels at the session's density; null is unbounded. `maxHeight` is set only for a text whose overflow is `Ellipsis`, since for `Clip` it does not change the lines; for `Clip` the producer asks with no height and clips the answer itself. `minHeight` is never asked: the producer applies it. A `Text` node of a pending document carries `measure: TextMeasureRequest(widths: List<TextWidthQuery>)`, 1 to 8 queries, only while the producer lacks an answer for it.

For each text with a `measure`, the device lays the text out with `TextMeasurer.measure`, with the node's text, the style built by the same function it draws with, the node's `maxLines` and `overflow`, `softWrap = true`, the screen's layout direction, its own `Density` and font resolver, and reports one `TextMeasurement`:

- `id`, the node's id in that revision;
- `minIntrinsicWidth` and `maxIntrinsicWidth`, the paragraph's intrinsic widths ceiled to whole pixels;
- `height`, `firstBaseline` and `lastBaseline` of the layout with no bounds, the baselines rounded as Compose rounds them for alignment lines;
- `widths`: for each query, `TextWidthMeasurement(query, width, height, firstBaseline, lastBaseline)` under `Constraints(query.minWidth, query.maxWidth ?: Infinity, 0, query.maxHeight ?: Infinity)`.

All numbers are whole pixels. That is a deliberate break from the rest of the wire, which is in dp: Compose measures text in whole pixels on both sides, the producer's queries are pixel constraints, and a dp number turned back into pixels could miss a query by one. The document still carries every box in dp, which round-trips exactly (Evidence).

On the producer, for a query with constraints `c`, in this order:

1. When the text's `maxIntrinsicWidth` `M` is known, `c.maxWidth >= M`, and the query has no `maxHeight` or `maxHeight >= height`, the answer is known without asking: the width is `c.maxWidth` when `c.minWidth == c.maxWidth`, else `max(M, c.minWidth)`, and the height and baselines are the unbounded ones. The text does not wrap at such a width, so this is Compose's own rule (Evidence). It keeps a short label in a row from being asked again each time its row moves.
2. Else an answer for the exact query is used.
3. Else the producer lays the text out with its own Skia measurement for now, records the query, and the document is pending.

The box is the answer's width, and its height kept between `c.minHeight` and `c.maxHeight`; the alignment lines `FirstBaseline` and `LastBaseline` are the answer's baselines. The child `BasicText` is then measured with `Constraints.fixed` at that box, so the reader reads the box from its semantics as today. Intrinsic queries: `maxIntrinsicWidth` and `minIntrinsicWidth` return the device's values once known; `minIntrinsicHeight(w)` and `maxIntrinsicHeight(w)` are the height of the query `TextWidthQuery(0, w, null)`.

What this covers, each in P25 unless marked:

| Case | How |
|---|---|
| Wrapping | A width query at the width the layout gives; the device breaks the lines |
| `maxLines` and `Ellipsis` | Sent on the node, applied by the device's measurement |
| `Ellipsis` cut by a bounded height | `maxHeight` in the query |
| `Clip` in a bounded height | Asked unbounded, clipped by the producer |
| Intrinsic width, `IntrinsicSize.Min` and `Max` | `minIntrinsicWidth` and `maxIntrinsicWidth` |
| Intrinsic height | A width query with no height |
| Weighted rows and columns | The weighted width is a fixed-width query |
| A minimum width above the text's own | Rule 1, `max(M, minWidth)` |
| First and last baseline alignment | The answer's baselines as the box's alignment lines |
| Centred, end and justified text | The device draws the alignment inside the box it measured |
| Two equal texts at different widths | One text key, two queries |
| Text in slot content | Asked once the slot's space is reported; answered in the next round with the component sizes (not probed) |
| Text in a switcher variant the device does not show | Measured: measuring needs no drawing, unlike an app component (not probed) |

What cannot work, and how each is refused, by the reader, with `onScreenNotSendable`:

- `minLines` above 1. `TextMeasurer` has no `minLines`, and foundation applies it outside the paragraph. The mark carries `minLines`; the reader refuses with `UnsupportedTextStyle`.
- `onTextLayout`. The callback gets the producer's own `TextLayoutResult`, whose lines may differ from the device's, so server code that decides on line counts would decide wrongly. The mark records that a callback was given; the reader refuses with the new reason `TextLayoutCallback`.
- A text the layout measures in more than 8 different ways in one revision: the new reason `TextMeasureLimit`. P23 to P25 never asked more than 3.
- More than 10,000 texts that need answers in one revision: `TextMeasureLimit`, like the 10,000 app components of rule 3.
- Already refused and unchanged: several styles and inline content, sizes and line heights in em (#222), `autoSize`, `softWrap = false`, and text not rewritten by the plugin (`UnscaledText`).
- Lost without a report, as now: text drawn by server code with `drawText` and its own `TextMeasurer`.

#### The flow and its cost

1. The producer composes and lays the screen out. Every text resolves its queries from the session's store; a text with an unanswered query gets `measure` in the document, and the `Screen` is `pending`.
2. The consumer never shows a pending document (rule 3b). It measures each requested text and sends one `TextMeasured(revision, texts)`, at the same cadence as `ComponentMeasured`, at most 20 per second with changes merged. A pending document with both app components and texts is answered by one `ComponentMeasured` and one `TextMeasured` in the same round.
3. The producer checks the message, writes the answers into the store, and the texts lay out again with no recomposition. A new revision is sent, pending while any query is still unanswered.

Where asked queries live. Compose skips a text's measure when its constraints did not change, so the producer cannot learn a text's queries from the latest pass alone. The store keeps, per text key, the set of queries asked and not yet answered, across passes. A query leaves that set when it is answered, when the store is dropped, or when no text of the latest revision has its key. The reader writes into a node's `measure` the unanswered queries of its key. A query a later pass no longer needs can still be asked once; it is answered in the same round as the others and costs no extra round. The first valid answer for a key is kept; a later answer for the same key is ignored, so the store only grows.

Round trips, from P25: one before a screen with text is first shown; two when a wrapping text's width depends on a sibling's measured width (4 of 13 layouts: a row of labels before a wrapping text, a row of label and value, a row with `IntrinsicSize.Min` height, and the text that changes by state). On an update, a text whose key and query are already in the store needs no round trip; a new string or a new width needs one, or two in the same layouts, while the last shown screen stays. A screen that waits for app components gets its text answers in the same rounds; a wrapping text whose width depends on a component's reported size needs one more (not probed). Text in slot content adds at most one round per level of slot nesting beyond the component rounds.

Answers are facts about a text, not about a revision. So, unlike `ComponentMeasured`, a `TextMeasured` for an older revision is kept: the producer keeps, for its last 8 revisions, each text node's id with its text key and the queries it asked, and stores every valid answer under the text key. This is what lets a text that changes faster than a round trip settle once it stops.

What stops a loop. Answers only add to the store, and the layout is a fixed function of the store, so a loop ends when a layout asks nothing new. `measuringRounds` (4) bounds the rounds that come after every app component has a size and every text an unbounded measurement. Past it, and when the screen has been pending only for text answers longer than `textPendingLimit` (a new `ProducerLimits` value, 1 second by default), the producer sends the latest revision not pending, with its own Skia sizes for the queries still unanswered, and calls `onLayoutNotSettled(screen)`. The `textPendingLimit` clock starts when the screen goes from shown, or from opened, to pending for text, and stops only when a revision is sent not pending; new pending revisions in between do not restart it, so a text that changes faster than the limit still trips it. The clock is injected, like the watchdog's, so tests use a manual one. A text the producer measured itself can then be clipped by a line or leave space; nothing else moves. App components keep their own rule: a screen is never shown with an app component that has no size.

What is remembered. Per session, a store of answers in snapshot state, so a batch of answers lays the texts out again with no recomposition. One snapshot map wakes every text that reads it, which costs one layout pass per round, the pass the round needs anyway; per-key state is not needed (P23 to P25 used one map).

- The text key: the node's `text`, its `style` without `color` (family, size, weight, italic, line height, alignment), `maxLines` and `overflow`, as the document carries them. The mark computes it in composition, so the measure policy and the reader use the same key.
- A width answer's key: the text key and the query as asked.
- Dropped all at once when the session's font version, density, font scale, layout direction or language changes (`DeviceChanged`, `FontVersionChanged`), since each can change how the device lays text out. A viewport change drops nothing, since queries name their widths.
- One entry is one text's unbounded measurement or one width answer. An entry that a text of the latest revision uses is never evicted; there are at most 10,000 texts with 9 entries each in one revision (the caps below), about 12,500 entries for a 5,000-text screen, about 1.9 MB at about 150 bytes each. The other entries are bounded by `textSizeEntries` (a new `ProducerLimits` value, 4,096 by default) per session and evicted oldest first.
- Never shared between sessions (rule 5 of the security rules), since two devices can lay the same text out differently.

#### Upper bounds

- Thousands of texts. P24's screen of 200 rows (400 texts) settled in 2 rounds with about 2.5 device measurements per text (400 unbounded and 600 width measurements at 3% off). A screen of 5,000 texts asks about 12,500 measurements; at about 60 bytes per text and 100 bytes per width answer in JSON, its `TextMeasured` is about 1 MB. Per message: at most 10,000 texts, 8 widths per text and 20,000 width answers, about 2.6 MB at most. The device's time per measurement is unproven; slice M0 records it on the device and R20 gets the number for 10,000 texts.
- A text that changes many times a second. Each new string is a new key and one device measurement. Faster than a round trip, the screen stays pending for text until `textPendingLimit`, then shows the producer's own size for that text, reported. `TextMeasured` shares the 30 per second limit of `ComponentMeasured` and `ViewportChanged`, merged and never dropped.
- 10,000 open sessions on one scene thread (ADR 0021). Each round re-lays out the screen once: P17 measured 2.3 ms per frame of a 50-row screen against 20 ms per new screen, so each round adds about one frame of work, unmeasured with text answers. The store holds, for a 50-row screen, about 250 entries of about 150 bytes, about 37 KB, about 370 MB for 10,000 sessions, against P7's 297 KB of heap per scene; at its cap, 4,096 entries, about 600 KB per session. These are estimates; T129 measures new screens per second with text rounds and the store's heap.

#### While sizes are missing, and when the device is wrong

- Before the first answer the user sees the loading state; on an update, the last shown screen. A device that never answers sees the screen after `textPendingLimit` with the producer's own text sizes, reported with `onLayoutNotSettled`, unless app components also wait.
- `TextMeasured` is untrusted input (rule 7 of the security rules), checked before it sizes anything. The whole message is refused and reported, laying nothing out, when: a number is negative or above 100,000 dp in pixels at the session's density; `minIntrinsicWidth` is above `maxIntrinsicWidth`; a baseline is negative or `firstBaseline` is above `lastBaseline`; `lastBaseline` is above its `height` in the unbounded measurement or in an answer whose query has no `maxHeight` (with a `maxHeight` the height is clipped and the baselines are not: P26, an `Ellipsis` text in a 20 px box, height 20, first baseline 38.7), or above the unbounded `height` in an answer whose query has one; a width answer is below its query's `minWidth` or above its `maxWidth`; an id or a query appears twice; or a cap of the previous section is passed. An entry for an id that is not a text of one of the last 8 revisions, or a query that id was not asked, is ignored and reported. None of these ends the session.
- A device that lies within those checks only moves its own screen's boxes: the store is per session (rule 5), capped, and the producer still chooses every constraint and position.
- Rule 3 of the security rules: the consumer checks a document's `measure` requests while decoding it (1 to 8 queries, whole pixels, `maxWidth` not below `minWidth`, `maxHeight` only on an `Ellipsis` text); a broken request makes the message unreadable, never a crash.
- Rule 8: neither side logs a text, a query or an answer at a level that ships.
- Rule 4: contract version 1 is not released ([ADR 0019](../../docs/adr/0019-contract-version-1-carries-the-document.md)), so the wire changes in place.

#### Principle I

- The device reports only these numbers per text: `minIntrinsicWidth`, `maxIntrinsicWidth`, and for the unbounded layout and each query the producer asked, `width`, `height`, `firstBaseline` and `lastBaseline`, all measured from the text's own top-left corner. No position, no order, no constraint of its own choosing, nothing about any other node.
- The producer chooses every constraint, by its own Compose layout, and places every node; the consumer still places each node at the box it was sent (rule 14 of the architecture rules). The device's answers are inputs to one text's size, like an app component's size in ADR 0016.
- A screen with no app component still renders, one round trip later. The zero-catalog path is unchanged: text is server content.
- Nothing makes the catalog the only content: no catalog, component or bridge is involved.

#### Requirements

The spec's numbers still hold for a typical screen, unproven for a large one. SC-005 (first screen in under 1 second on a local network) gains one or two round trips of a few milliseconds each on a local network, plus the device's time to measure, unproven until M0, and one layout pass per round. SC-006 (an updated screen in under 300 ms after a tap) gains nothing when the update's texts are remembered, and one or two round trips when it shows new strings. A screen with thousands of new texts could miss both; M0 gives the device's time and T129 the producer's. SC-011 (10,000 sessions) adds the store's heap, estimated under "Upper bounds" and measured by T129. No requirement is known to fail.

#### What happens to merged and planned work

| Work | Keep, change or remove | Why |
|---|---|---|
| The font scale curve in the handshake (merged, T121) | Keep | No longer needed for correctness. It keeps the producer's first layout close: with it, 44 of P21's 60 heights matched the device exactly, so fewer widths need a second round. |
| T124's consumer test comparing `FontScaleCurve.spToDp` with the device's `Density.toDp` (planned) | Remove from T124 | It guarded correctness under ADR 0023; a mismatch now costs rounds, not wrong text. |
| `ScaledBasicText` (merged) | Change | Becomes the hook: it wraps `BasicText` in the measure policy above; its mark gains the text key, `minLines` and whether `onTextLayout` was given. Its per-text density stays for the first layout. |
| The plugin's rewrite (merged, T130) and its order check | Keep, unchanged | It is what puts every server text through the hook. |
| ADR 0023 | Amended by ADR 0025 | Its "When the device draws what the producer measured" no longer carries correctness. |
| The reader's `UnscaledText` and its size check (merged) | Keep | Only a rewritten text can take the device's sizes; the size check keeps the first layout honest. |
| The em refusals (merged, #222) | Keep | The document carries sp only. #222 gets simpler: once the document carries em, the device measures it. |
| Bundled Roboto (ADR 0020) and font bundles (ADR 0017, T128 part A merged, part B planned) | Keep | The device draws with those files, and the producer's first layout uses the same ones. |
| PR #212's device half in `contract-tests` (merged) | Change | Its case list and font loader serve slice M0. Its recorder, file format, recorded file and their host tests lose their only reader and are removed (slice M0b). |
| T123 | Remove | Replaced by slices M0, M2 and M6 below. |
| T124 | Change | Drop the curve test; draw text with the style function the measurement uses; draw each box with `Dp.roundToPx()`, which `Modifier.size` uses. |
| T125 | Keep | Slice M4 extends its pending documents, rounds and limits to text. |
| T128 | Keep | As above. |
| T129 | Change | The load test adds text rounds and the store's heap; its contract test runs with text answers. |
| `measuringRounds` and `measurementsPerSecond` | Keep, extended | They also cover text. |

Merged work that becomes unused: the recorder, file format and recorded file of PR #212, and the font scale curve's role in correctness (the curve itself stays used).

#### What replaces the text gate

The proof that text draws right is three links, each a test:

1. On the device, slice M0: for each case and each constraint, `TextMeasurer` gives the size and baselines `BasicText` gives under the same constraints, and `BasicText` drawn in a fixed box of that size has the same line count and line ends. The device's measurement is its drawing.
2. On the producer, slice M2: with a fake device, after settling, every text's box and position equal the fake device's own layout, P25 as a test. The producer uses the answers exactly.
3. Across the wire, slice M6: with the real producer and consumer sessions and a fake measurement, a shown document's text boxes are the reported answers, and no shown document holds an unanswered text.

#### The text gate and ADR 0024

The gate design ("Text gate (T123)" above) is dropped and ADR 0024 is rejected; neither was accepted or pushed. The P21 and P22 records and the gate's "Results" stay.

#### Slices

Each is tests first, one mechanism, compile and detekt on every commit, the tests the change affects plus the new ones while building, and the full suite once before the push. Sizes from the table in `.ai/agents/engineering-manager.md`.

- M0, medium, needs a device and the owner's device permission. In `contract-tests/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/contracttests/textgate/`, `TextMeasureMatchesDrawDeviceTest` with its own case list, `TextMeasureCases`, built from the existing `TextGateFont` and `TextGateSample` so `TextGateCases` and the recorded file stay as they are until M0b: 12, 16 and 24 sp, font scales 1, 1.04 and 1.3 through `LocalDensity`, no line height and a line height of 1.5 times the size, `maxLines = 2` with `Ellipsis`, and an `Ellipsis` text in a 40 dp and in a 20 dp tall box; constraints unbounded, 0 to 200 dp, fixed 200 dp, and a minimum width above the text's own. It checks link 1 above, and rule 1: at a width at or above the max intrinsic width, the device gives the unbounded height and baselines, and the width rule 1 gives. It also writes the time per `TextMeasurer.measure` to the test output. On the device the owner names, with `ANDROID_SERIAL` set. If it fails, stop and report to the owner: the design rests on it.
- M0b, small. Remove the recorder, the file format, the recorded file and their host tests from `contract-tests`, and rename the package `textgate` to `textmeasure`.
- A0, trivial, the system-architect. Write the approved wire shape into `contracts/messages.md` and `data-model.md`, and `textPendingLimit`, `textSizeEntries` and the new use of `onLayoutNotSettled` into `contracts/producer-api.md`. If M0's time per measurement is above 0.1 ms, so that 10,000 texts take over 1 second on the main thread, A0 also revisits the thread M5 measures on.
- M1, medium. In `core`, package `dev.tonholo.ssrcompose.core.document`: `TextWidthQuery`, `TextMeasureRequest`, `TextMeasurement`, `TextWidthMeasurement`, with their checks in `core.document.internal`, and `measure` on `DocumentNode.Text`; in `core.message`, `ConsumerMessage.TextMeasured` with its caps. Codec tests decode and round trip each, one failing decode per check.
- M2, complex. In `producer`, package `dev.tonholo.ssrcompose.producer.internal.text`: `TextKey`, `TextSizeStore` (snapshot state, the cap and the eviction, dropped on a context change) and the measure policy in `ScaledText`, provided per screen like `LocalScaledTextScene`; the mark gains the key, `minLines` and the callback flag. Tests with a fake answer table: an answer becomes the box and baselines; rule 1; a `Clip` query has no height and an `Ellipsis` one does; intrinsics; an unanswered query is recorded; and P25's ground truth test at 3% and 0.5% off. Complex because it changes how every server text is measured.
- M3, medium. In `producer/internal/reader`: `measure` on each text with unanswered queries, the document pending for text, each revision's id-to-key map, and the refusals `TextLayoutCallback`, `TextMeasureLimit` and `UnsupportedTextStyle` for `minLines`.
- M4, complex, after T125. In the producer's session, where T125 handles `ComponentMeasured`: `TextMeasured` checked as above, stored for the last 8 revisions, merged under the shared limit, the store dropped on a context change, `measuringRounds` counting text, `textPendingLimit` and `textSizeEntries` in `ProducerLimits`. Complex: untrusted input and the scene thread.
- M5, medium, after T124 and T125. In `consumer`, package `dev.tonholo.ssrcompose.consumer.internal.measure`: answer each pending document's requests with `TextMeasurer` and the style function T124 draws with, on the main thread inside the composition of the pending document, where T125 measures app components, behind an internal `TextSizer` interface with a fake for host tests, and send `TextMeasured` with `ComponentMeasured`'s cadence. Host tests: exactly the asked queries and the unbounded measurement are answered; a pending document is not shown; a broken request is unreadable.
- M6, medium. In `contract-tests/src/androidHostTest`: the real producer and consumer sessions over `InMemoryConnection` with a fake `TextSizer`, link 3 above, for R20's examples 1 to 3 and a row of label and wrapping value.
- C0 and C1, medium each: the compat seam and the layout-only scene, as "An engine of our own on Compose foundation (#194)", "The compat seam and the layout-only scene" below says. D keeps the desktop scene, so it needs both: without C1 every live screen holds a 10.1 MB raster surface.
- T129 then measures the load with text rounds.

Order: M0 first, approved on 2026-11-26; the rest waits for the owner's approval; M0b, A0, M1; M2 and M3 after M1, beside T124 and T125; M4 after T125 and M3; M5 after T124, T125 and M1; M6 after M4 and M5; C0, then C1, at any point before T129.

#### Validation checklist

1. M0 passed on the device the owner named, and its time per measurement is recorded here.
2. Every text query is in whole pixels; `maxHeight` is asked only for `Ellipsis`; `minHeight` is never asked.
3. Rule 1 answers a width at or above `maxIntrinsicWidth` without asking, and only when the height fits.
4. A box is the answer's width and its height kept in the constraints; its alignment lines are the answer's baselines; the child `BasicText` is measured at that fixed box.
5. The text key is computed once, in composition, and read by both the measure policy and the reader.
6. A document is pending while any text has `measure`; the consumer never shows it.
7. `TextMeasured` for any of the last 8 revisions is stored by text key; an unknown id or query is ignored and reported.
8. Every check of "When the device is wrong" refuses the whole message without laying anything out, each with a test.
9. The store is per session; entries the latest revision uses are never evicted, the others are capped by `textSizeEntries`; it is dropped on a font version, density, font scale, direction or language change; asked queries persist across passes until answered, dropped or unused; a second answer for a key is ignored.
10. `measuringRounds` and `textPendingLimit` end every loop, send the latest revision with the producer's own sizes for unanswered queries, and call `onLayoutNotSettled`; the `textPendingLimit` clock starts when the screen first goes pending for text, is not restarted by later pending revisions, and is injected.
11. `minLines` above 1, `onTextLayout` and over 8 queries or 10,000 texts are refused with their reasons.
12. The consumer measures with the same style function it draws with, and draws boxes with `roundToPx`.
13. M2's ground truth test and M6's contract test pass.
14. No log at a shipping level holds a text, a query or an answer.
15. Principle I: the device sends no position and no constraint of its own; the producer places every node; a screen with no app component renders.
16. T123 is gone from `tasks.md`, and no file builds the dropped gate.
17. Only `SkikoSceneHost` opts in to `@InternalComposeUiApi`, it passes the `SceneHost` conformance suite, and no live screen holds a raster surface (C0, C1).
18. The file copied from `ImageComposeScene` keeps its "Copyright 2022 The Android Open Source Project" Apache 2.0 header word for word with a line saying it was modified, and the `producer` jar carries `META-INF/LICENSE` and `META-INF/NOTICE`, the `NOTICE` naming the copied file (C1).

### Text laid out by layoutlib (#194)

Decided on 2026-11-27: the owner chose L2b, starting with its proofs ([ADR 0026](../../docs/adr/0026-producer-measures-text-with-layoutlib.md), accepted; "An engine of our own on Compose foundation (#194)" below). This section stays as the design of L1, a recorded alternative, and holds the cost runs both designs share. As first proposed, it compared three designs for exact text and recommended one: L1, the whole scene in layoutlib; L2, the desktop scene with text sizes from layoutlib; and D, "Text measured on the device (#194)" above. The comparison table and the decision are in [ADR 0026](../../docs/adr/0026-producer-measures-text-with-layoutlib.md). This section is the design of L1 and the answers the brief asked for. L2 was later replaced by L2b, the desktop scene with text from layoutlib's framework classes, in "An engine of our own on Compose foundation (#194)" below. Nothing in L1's design is approved; the slices past M0 of the earlier design were never approved either.

#### Evidence

- P32, two replay rounds by another worker on 2026-11-27 (`.crew/reports-layoutlib/`, `report-round2.md`): 360 recorded texts per device (2 fonts, 5 samples, 12, 16 and 24 sp, font scales 1, 1.04 and 1.3, line height none or 1.5 times the size, `maxLines` none or 2 with an ellipsis, 200 dp wide) replayed through layoutlib 16.2.1 with Paparazzi 2.0.0-alpha05 and Compose 1.12.1, layoutlib reporting API 36. API 33 (physical Motorola), 35 (emulator), 36 (emulator and physical tablet) and 37 (emulator and physical Pixel 7 Pro) matched in every check: line count, height, box width, line ends, line widths, line bottoms, baselines and the ellipsis flag. API 30, 31 and 32 (emulators) matched in all but line widths, in 90 Roboto rows, by at most 0.0156 px (computed from the DIFF lines). API 23, 26, 28 (physical Moto G6) and 29 matched in line count and height; Roboto line widths differed by up to 1.50 px on API 26 and 29 and 1.73 px (0.58 dp) on API 28, and 24 to 28 one-line Roboto boxes were 1 px wider in layoutlib; API 23 cut 2 Open Sans ellipsis texts differently, 13 px apart. So every value matched from API 33; every box, line break, height and baseline matched from API 30. API 24, 25, 27 and 34 were not tested, and no older layoutlib release could be run. Linux x86_64 gave values byte for byte equal to macOS, in an x86_64 container on an arm64 Mac under Rosetta; a run on real x86_64 hardware was not reported. Every replay's control, each text 1 sp larger, failed. layoutlib also repeats M0's failure.
- P27 and P28: the ellipsis fix below, on the tablet and in layoutlib.
- P29: what layoutlib costs a server, measured on this Mac. P33: the same probe on the owner's Linux laptop, run by the coordinator; on real x86_64 hardware its font fallback and ellipsis outputs are byte for byte the Mac's (the 360-row replay itself was not run there). P34: the memory step's first reading was wrong and is corrected. P35: desktop Compose on the same screen. See "Server cost".
- P30: a plain `java` command, with no Gradle, no Android Gradle plugin and no JUnit runner, drove layoutlib, rendered screens and read their semantics, also with the SDK's `android.jar` replaced by a 90-line `android.os.Build` class of our own.
- P31: read in the class files: every layoutlib render takes one process-wide lock; desktop and Android Compose define the same class names.

#### The ellipsis fix (M0)

M0 found that a text with `Ellipsis` under a height limit, measured to 2 lines in 48 px, draws 1 line when drawn again in a fixed 48 px box: Android cuts lines by height again against the smaller box (`AndroidParagraph.android.kt` line 286). The fix: when a text's overflow is `Ellipsis`, the document carries as `maxLines` the smaller of the server's `maxLines` and the line count the producer's layout ended with. The device then draws in the fixed box with that line limit, and the height cut does not run again, since the text with that many lines fits the box exactly.

- On the tablet (P27), over M0's 720 cases and 4 constraints: the current fixed box gave 16 mismatches, the same as M0; the line limit gave 0 of 2,880; drawing at the fixed width with no height limit gave 440, so it is rejected. The comparison checked line ends, the ellipsis flag per line, size and both baselines.
- In layoutlib (P28), the same matrix at densities 1.5 and 2.625: 16 mismatches with the current fixed box at each, 0 with the line limit.
- Both checks measured with `TextMeasurer`. That it equals what `BasicText` draws under the same constraints rests on M0, which found 0 differences in 2,880 on the tablet; the drawn side of the fix was not run.
- It holds in every design: in L1 and L2 the reader writes it; in D the producer writes it from the device's answer. The consumer draws `maxLines` as sent, so it needs no change. A device-only test keeps it (slice L1-5).

#### Design L1

Boundaries:

- `producer` composes, lays out and reads every screen with Android Compose inside layoutlib, in a package `dev.tonholo.ssrcompose.producer.internal.layoutlib` that holds the driver: start the bridge once per process, create the render session, attach a `ComposeView` per screen, drive its frames, and hand the semantics roots to the reader. Nothing outside that package names a layoutlib type.
- The reader keeps its walk: Android Compose has the same `SemanticsNode`, `SemanticsProperties`, `ModifierInfo` and `InspectableValue` API the desktop reader uses, and P29 and P30 read 100 text nodes with their bounds from `ViewRootForTest.semanticsOwner` inside layoutlib. Whether every inspector value the reader reads is the same on Android Compose is unproven; slice L1-3 ports the reader's tests first.
- Many live screens in one process, each its own composition updated on its own, is unproven. Every number in "Server cost" comes from one composition per render; Paparazzi disposes a composition after each snapshot, so a second `ComposeView` kept between renders was composed again each time (11 compositions in 11 renders, P29). The driver of slice L1-1 must hold several screens, each a `ComposeView` with its own composition, and render one without rendering the others. Its first test is that rule, with a stop rule: if the time to render one screen grows with the number of screens held, or a held screen is composed again, stop and report, since L1 then needs one process per screen.
- The scene thread of [ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md) stays. layoutlib allows one render at a time per process anyway: every render action takes `Bridge.getLock()`, a static `ReentrantLock`, and sets a static current context (`RenderAction.acquireLock`, P31).
- `consumer` is unchanged. `core` loses `DeviceContext.fontScaleCurve` in its own slice, since Android Compose converts sizes from the font scale itself (P22: `Density(context)` uses Compose's own `FontScaleConverterFactory`).
- `compiler-plugin` loses the rewrite of `BasicText` and its order check, in its own slice, after the scene moved.

Shipping layoutlib without Paparazzi (principle VIII). Paparazzi is alpha and is a JUnit tool: it reads its paths from system properties its Gradle plugin sets, installs a ByteBuddy agent, and writes images. The producer does not depend on it. It drives layoutlib through its own driver over `com.android.tools.layoutlib:layoutlib-api` and the `Bridge` of `com.android.tools.layoutlib:layoutlib`, the API Android Studio itself uses. The pieces of Paparazzi it needs (starting the bridge with fonts, ICU and hyphenation data, building the session parameters, driving frames) are copied under Apache 2.0 with attribution, in that package. Tests may use Paparazzi as a second opinion; no shipped artifact does.

Shipping to a plain JVM server. Android Compose comes as AARs, which a plain JVM build cannot read, and its classes use Android resource classes (`R`) that an Android build generates. P30 ran layoutlib from a plain `java` command with a classpath the Android Gradle plugin had prepared, then took pieces away:

- Without the SDK's `android.jar`, it failed with `NoClassDefFoundError: android/os/Build$VERSION`. layoutlib renames `android.os.Build` to `_Original_Build` and expects its host to supply `Build`; it replaces the other renamed classes itself. With a 90-line `android.os.Build` class of our own in place of `android.jar`, it ran in full. So no SDK file is needed at run time, and the SDK's licence never applies to what we ship.
- Without the generated `R.jar`, it failed in Paparazzi's own setup, which loads the app's `R`. That jar also holds generated `R` classes for every AndroidX library in the closure (43 packages, from `androidx.activity` to `androidx.window.core`); whether Android Compose itself needs them at run time was not separated, so the module generates them.
- Without JUnit, Paparazzi failed: `PaparazziSdk` builds a `PaparazziLogger`, which uses `org.junit.rules.TestRule`. One more reason not to ship it.

So L1 needs a new module, `producer-android-runtime` (Gradle path `:producer-android-runtime`, folder `producer-android-runtime/`), a plain Kotlin JVM module with no Android Gradle plugin. It resolves the Android variants of `androidx.compose.foundation:foundation` and `androidx.compose.ui:ui` at the pinned Compose version with their runtime closure, unpacks each AAR's `classes.jar`, generates each library's `R` class from its `R.txt` with unique ids, adds our `android.os.Build`, and publishes one jar with the AndroidX notices. `producer` depends on it, on `layoutlib`, `layoutlib-api`, `layoutlib-resources` and the `layoutlib-runtime` of each server OS. Gradle and Kotlin toolchain servers consume ordinary Maven jars. Repackaging AndroidX is allowed by Apache 2.0 with its notices. Whether a server built without the Android Gradle plugin can resolve and run all of this is unproven until slice L1-0.

Fonts:

- App font bundles ([ADR 0017](../../docs/adr/0017-app-fonts-travel-in-a-pinned-font-bundle.md)): the producer loads each file into Android Compose with `Font(file)`, as the replay probe did for Open Sans and Roboto, which matched every device file. Fingerprints and the font version rules stay.
- The bundled Roboto ([ADR 0020](../../docs/adr/0020-bundle-roboto-as-the-default-font.md)) stays: a text with no `family` in the document is drawn with the library's Roboto file on the device, so the producer measures that file. layoutlib's own system Roboto gave the same width for "Hello world" in P28 (210 px), but it is Android 16's system font, so `FontFamily.Default` stays refused.
- Fallback: a character the text's font lacks is drawn from layoutlib's own Android 16 fallback fonts (`data/fonts/fonts.xml` and `font_fallback.xml`: Noto Sans for most scripts, Noto Sans CJK, Noto Color Emoji). P28 measured emoji, a flag, Chinese, Japanese, Arabic, Hebrew, Thai and Devanagari with only the bundled Roboto or Open Sans file, and all of them laid out with glyphs of their own width and taller lines for CJK and Arabic. A device draws them from its own system fonts, which match layoutlib's only on AOSP and Google images of the same generation. Fallback text is not proven exact on any device; it is documented, and a later recording adds emoji and CJK cases.

The Android version. L1 needs no version from the device: layoutlib lays out as API 36 for every device. The owner's line is API 30, and the evidence gives two candidates. From API 33 every value matched, line widths included. From API 30 every box, line break, height and baseline matched, and line widths moved by at most 0.0156 px in 90 of 360 rows; by the argument of P21, any width difference can flip a line break for some text near the edge of its box, but none of the 360 did, and a 0.0156 px shift is about 64 times smaller than the shifts that broke lines on older versions. At API 29 and below, boxes were 1 px wider in up to 28 of 360 rows and line widths moved by up to 1.73 px. I recommend X = 29, so the note says the recommended version is above API 29, that is API 30 (Android 11) and later, as the owner set it; the owner may choose X = 32 instead, which only API 33 and later meet in full. The note goes in three places: the public docs page on supported Android versions, the KDoc of `SsrScreen` (the consumer's entry point), and the consumer's README. No runtime warning: neither the app nor its user can act on it, and it would be noise in every log of an older device. The note says: "Text is laid out by the server to match Android 11 (API 30) and later on AOSP and Google Android. On Android 10 (API 29) and older, and on devices whose maker changed the text engine or system fonts, a line can be up to about 1 px longer or shorter than the server measured, so text may be clipped by a pixel or leave a small gap."

Server cost. Two machines: this Mac (P29, macOS M3 Pro, 12 cores, 36 GB, load average about 3 from other work) and the owner's Linux machine (P33), an old Lenovo laptop (Ryzen 7 5800H from 2021, 8 cores and 16 threads, 31 GB, CPU governor `powersave`, on Wi-Fi). The laptop's times are not production numbers. They show how layoutlib behaves on Linux, and they can be compared only with a baseline measured on the same laptop, now measured (see "Same machine: the laptop baseline" below). The desktop column is this Mac, the same screen at the same density 3.0 and 1080 x 2340 px (P35). Warm unless noted.

| What | layoutlib, Mac | layoutlib, Linux laptop | Desktop Compose, Mac |
|---|---|---|---|
| Process startup to the first render ready | about 2 s: the JVM 1.7 to 2.7 s, bridge start 0.4 to 0.8 s, session 0.8 to 1.3 s | the JVM 2.7 s, bridge start 0.57 s, session 1.45 s | no bridge; the JVM 0.25 to 0.28 s before the first scene |
| First screen of a process (50 rows) | 245 to 424 ms | 426 to 432 ms | 351 to 390 ms |
| A new 50-row screen | 9.5 ms median, 15.5 at p90 | 17.5 to 18.2 ms median over three runs | 22.0 ms drawn, 19.3 ms laid out without drawing |
| An update of one screen, one frame | 6.7 ms median, drawing included | 11.1 ms median, drawing included | 3.2 ms drawn, 1.65 ms laid out without drawing |
| Heap per live screen | 722 KB, 1,000 screens in one fresh JVM (P34) | about 650 KB, 13,860 screens held at once (P34) | 765 KB, 1,000 screens in one scene; 788 KB, one scene per screen |
| Resident memory per live screen outside the JVM heap | about 0.2 to 0.4 MB (P34) | not separated: the run's 20 GB heap kept freed memory committed | about 2.2 MB in one scene; 1.7 to 2.7 MB with one layout-only scene per screen; about 12 MB with one `ImageComposeScene` per screen, as the producer holds screens today |
| Process base, nothing open | 355 to 410 MB resident, 53 MB of heap | 416 to 441 MB resident before the first screen | 148 to 173 MB resident, 7 MB of heap |
| New screens per second, one process | 122 | 62.6 | 32.8 per process, two at once |
| New screens per second, several processes, 300 each, 1 GB heap each | 4 x 79 = 315; 8 x 43 = 343 | 2: 106; 4: 141; 8: 141; 12: 136; 16: 136 (in all, from the first render to the last) | not measured |
| A new text measured alone | 0.04 ms median, 0.13 ms at p90 | 0.14 ms median, 0.30 at p90 | not measured |
| Text measuring on 1, 2, 4, 8 threads, in all | 13,250, 12,980, 2,570 and 2,440 per second | 8,367, 12,626, 17,763 and 20,310 per second | not measured |

The Mac's resident numbers include memory macOS's allocator keeps after it is freed, so only the laptop runs settle native memory. The first desktop comparison (P29) used density 2.75 against layoutlib's 3.0; at 3.0 the desktop numbers moved little (22.3 to 22.0 ms per new screen, 4.0 to 3.2 ms per update), and both engines now give the first text node the same bounds, (12, 12, 346, 61).

What the 10,000 session bound (SC-011) implies. The first reading of the memory step was wrong. The step never released the screens of the steps before it: `PaparazziSdk.snapshot` removes its view, but the compositions stay reachable, so each line counted every earlier screen too. Four equal steps of 200 screens on the Mac grew the heap by the same 120 MB each time (P34). Counted that way, the laptop's last step held 13,860 screens in 9.0 GB of heap, about 650 KB each, and 22.5 GB resident, and the Mac's earlier per-screen lines fall to about 700 KB too. One fresh JVM with 1,000 screens on the Mac used 722 KB of heap per screen and only about 0.2 to 0.4 MB per screen outside the committed heap; most of the resident memory was heap the JVM had committed and not given back, as the owner suspected. So 10,000 live 50-row screens need about 7 GB of live heap in layoutlib, plus headroom for the collector, and on these numbers fit in one 31 GB server. Two limits on that. The screens were laid out in one composition, not as 10,000 compositions, so what each composition adds is not counted; L1-1 measures it. And native memory per screen on Linux comes from the baseline run, which measures layoutlib again with one fresh JVM per step and reports committed heap.

Desktop Compose as the producer runs it today needs more memory than either. `ScreenScene` keeps one `ImageComposeScene` per live screen, and each holds a raster surface of the screen's size (`Surface.makeRasterN32Premul(width, height)`, `ImageComposeScene.skiko.kt` line 154), 10.1 MB at 1080 x 2340. On the Mac that measured about 14 MB resident per live screen, so 10,000 sessions would need about 140 GB, whatever the text design (P35). A scene that lays out without drawing drops the surface, but `CanvasLayersComposeScene` and `FrameRecomposer` are `@InternalComposeUiApi`. The owner decided on 2026-11-27 that such internal APIs sit behind one compat seam, and that L2b and D get a layout-only scene as a slice (C1, in "An engine of our own on Compose foundation (#194)"); an issue follows once the owner agrees. This touches T129 and ADR 0021; nothing here changes them.

Throughput. On the laptop one process built 62.6 new screens per second, and four or more processes about 140 in all. From four processes up the container used about 1,570 to 1,600% CPU, all 16 threads, and each process rendered only 300 screens in about 5 s right after starting, so JIT compilation and garbage collection shared the CPU with rendering. With the `powersave` governor and the laptop's power and heat limits, 140 per second is not a steady ceiling. The baseline package adds one process rendering 3,000 screens, in layoutlib and in desktop Compose, to see the warm rate. One process gives about 90 frames a second on the laptop and 150 on the Mac, one at a time, so only a small share of 10,000 screens can update at once, the same limit desktop Compose has under ADR 0021. Text measuring scaled with threads on Linux, from 8,367 to 20,310 texts per second on 8 threads, unlike the Mac, where it fell; the Mac's fall is not explained.

The first Linux run, `.crew/reports-layoutlib/cost/ssrcompose-cost-layoutlib.tar.gz` (SHA-256 `e2a312a6d8b3a711a808c62d1755f983dc4d71399081b4d03dcf9f0c7d0ec3f1`), was run by the coordinator on the laptop with one change: its wait loop checks that the container is running. All 13 steps exited 0 with no out-of-memory kill. The memory step stopped after 6,000 screens on its host memory guard. A layout larger than 16,777,215 px on a side fails (Compose's size limit, seen at 4,000 screens of 1,700 dp in one column), so the probe lays screens out in columns of 1,000.

The baseline on the same laptop. These comparisons need desktop Compose measured on the laptop: a new screen, an update, heap and native memory per live screen, and new screens per second with 1 to 16 processes. Text equality does not: the laptop's font fallback and ellipsis outputs are byte for byte the same as the Mac's (P33). The package is `.crew/reports-layoutlib/cost/ssrcompose-cost-baseline.tar.gz` (SHA-256 `d7195a21e7b060a2c0a45d21f8395b2e346239a98604b2f0284119b797c4e68d`), run with `bash run-baseline.sh`. It builds `ssrcompose-cost-desktop` and `ssrcompose-cost-layoutlib` from `ssrcompose-layoutlib-replay`, runs one container per step named `ssrcompose-cost-baseline-run-<step>` under the same 24 GB cap and 6,000 MB host guard, and records the CPU governor and clock before and after each step. Steps: desktop startup three times; desktop and layoutlib memory with 1,000, 2,000 and 4,000 screens in one scene, one fresh JVM and a 12 GB heap per step; desktop with one layout-only scene per screen at 1,000 to 8,000, stopped by the test's own memory guard; desktop with 100 to 1,500 `ImageComposeScene`s; desktop with 1 to 16 processes; and the two 3,000-screen runs with a 4 GB heap. layoutlib keeps every screen it renders alive, about 0.65 MB each (P34), so its 3,000-screen rate also carries a growing heap and is not a clean warm rate; every earlier layoutlib throughput run held its screens the same way. Skiko's Linux library needs `libGL.so.1` even with no window, so the desktop image installs `libgl1`, and `libfontconfig1` for its fonts (fontconfig alone was not tested), inside the image; a server running today's producer needs at least `libgl1` too. The image built and ran its steps in an x86_64 container on this Mac.

Same machine: the laptop baseline (P38). Run on 2026-11-27 on the owner's laptop with the CPU governor set to `performance` and Lenovo's performance mode on, for both packages; the layoutlib speed steps were run again under the same settings. All steps exited 0 except desktop with 16 processes, killed at the 24 GB cap (16 heaps of 1 GB plus native memory). The laptop is still not a production server; what counts is the comparison on one machine, on Linux, the servers' OS.

| What, the same 50-row screen | layoutlib (L1) | Desktop Compose, drawn (`ImageComposeScene`, today) | Desktop Compose, laid out only (C1) |
|---|---|---|---|
| A new screen, median over 100, three runs | 18.1 to 19.1 ms | 16.8 to 17.3 ms | 7.9 to 8.0 ms |
| An update of one screen, median over 100, three runs | 11.4 to 13.5 ms, drawing included | 9.0 to 9.4 ms | 3.0 to 3.1 ms |
| First screen of a process | 426 to 439 ms after a 2.7 s JVM and 2.0 s of bridge start | 502 to 515 ms after a 0.33 s JVM | not measured |
| 4,000 screens in one composition, per screen | 710 KB heap, 1.8 MB resident | 762 KB heap, 2.7 MB resident (about 1.3 MB outside the committed heap) | not applicable |
| One scene per screen, per screen | not measured: separate compositions are L1-1's first test | 14 to 19 MB resident (785 KB heap); stopped at 500 of 1,500 on the memory guard | 793 KB heap, 3.4 to 3.7 MB resident, about 2.1 to 2.3 MB outside the committed heap; stopped at 6,100 of 8,000 on the memory guard |
| New screens per second, 300 per process | 1: 65; 2: 106; 4: 141; 8: 146; 12: 140; 16: 137 | 1: 61; 2: 109; 4: 170; 8: 201; 12: 205; 16: killed | not measured |
| One process, 3,000 new screens | 61.2 per second (its heap grows with every screen it keeps) | 67.7 per second | not measured |

The coordinator's reading matches the files, with two notes: desktop's peak is 205 new screens per second over the whole run at 12 processes (211 is the sum of each process's own rate), and the desktop process steps drew every screen, so a layout-only desktop process would build more.

Which design wins. On update cost, desktop laid out only wins clearly: 3.1 ms against layoutlib's 11 to 13 ms, about four times cheaper, and it also builds a new screen in 7.9 ms against 18 to 19 ms. layoutlib's numbers include drawing and Paparazzi's frame capture; its `RenderSession.measure()` could cut the drawing, but it is untimed, and on desktop drawing was about two thirds of an update, so even then layoutlib would likely stay slower. On memory per live session the answer is open. In one composition layoutlib uses less (1.8 MB against 2.7 MB per screen), but a server holds one composition per session, and layoutlib was never measured that way. Desktop, one layout-only scene per session, needs about 3.7 MB per session, so 10,000 sessions need about 37 GB plus the process base, more than the laptop's 31 GB. With today's `ImageComposeScene`, 10,000 sessions would need 140 to 190 GB. Note the Mac said the opposite on speed (layoutlib 9.5 ms per new screen against desktop's 22.0 drawn and 19.3 laid out only); desktop runs faster on the Linux laptop than on the Mac and layoutlib slower, which is not explained, and Linux is what servers run, so the laptop decides.

What it means for #227 (C1). C1 is confirmed and pays off on its own: on the same machine, laying out without drawing builds a new screen 2.1 times faster and updates 3 times faster than today's drawn scene, and removes the raster, 10 to 15 MB per live session. It does not reach 10,000 sessions on a 31 GB server by itself: about 2.3 MB of native memory per scene remains. Resident memory also stayed at 21 GB after all 6,100 scenes were closed, which points at the native allocator keeping freed memory rather than at live data. So #227 should measure, beside the conformance suite, where that native memory sits (Skia paragraphs, per-scene caches, the allocator), and try `MALLOC_ARENA_MAX` or another allocator; all of that is unproven.

What it means for SC-011 ("A producer holds 10,000 sessions at once"). The spec names no machine. On these numbers a producer of 50-row screens needs about 40 GB for 10,000 sessions with C1's layout-only scenes, and cannot hold them on any usual server with today's drawn scenes. Under L1 the need is unknown until L1-1 measures separate compositions; if they cost what one composition does, about 18 GB. The owner decided on 2026-11-27 that SC-011 is measured on this laptop ("If it runs well on the worst, it will run good on the best"); "First slices of L2b" below gives the budget per session that follows.

Tests that replace T123. The device recordings are committed under `producer/src/test/resources/text-recordings/`, one JSON file per device in the round 2 format with a schema version. The format is the one the recorder of `.crew/reports-layoutlib/round2/results/worktree-uncommitted-round2.patch` writes and `round2/probe/src/test/kotlin/probe/LayoutlibProbeTest.kt` reads. Exact files: `api36-tablet-physical.json`, `api37-pixel7pro.json`, `api33-motorola-physical.json`, `api35-step2-emulator.json`, `api30-emulator-step2.json`, `api31-emulator-step2.json` and `api32-emulator-step2.json`; and, as fixtures of the documented difference, `api29-emulator.json`, `api28-motog6-physical.json`, `api26-emulator.json` and `api23-emulator.json`, all from `.crew/reports-layoutlib/round2/device-files/`. A JVM test in `producer` replays every row through the producer's own driver, not Paparazzi, and requires equal line count, height, box width, line ends, baselines and ellipsis flag for every file of API 30 and later, line widths equal to 0.001 px for API 33 and later and within 0.02 px for API 30 to 32; each file also runs 1 sp larger and must fail. The API 23 to 29 files are kept as fixtures of the documented difference: their test requires equal line count and height only. The device recorder becomes a committed device test in `contract-tests` that writes its file through `additionalTestOutputDir`. The ellipsis test of P27 stays as a device test. A layoutlib or Compose upgrade re-records on the tablet and the Pixel and must pass the replay.

What happens to merged and planned work under L1:

| Work | Keep, change or remove | Why |
|---|---|---|
| Desktop Compose and Skiko in `producer`, the scene of T122 | Remove, after L1-3 | Android Compose in layoutlib replaces them |
| The reader | Change | The same semantics API on Android Compose; the tests move first |
| `ScaledBasicText` and the plugin's rewrite (ADR 0023, T130) | Remove, in their own slice | Android Compose scales text itself, so nothing needs rewriting; merged work becomes unused |
| The reader's `UnscaledText` and its size check | Remove with the rewrite | There is no mark to check |
| Material `Text`, text from modules without the plugin, `autoSize` | Text from plugin-free modules is allowed. Material `Text` is not yet: it needs Material as one more AAR in `producer-android-runtime`, its default style names no family (refused by ADR 0020) and sets `lineHeightStyle`, which #224 must settle first. `autoSize` stays unsupported: with no mark, the reader has no way to see it (unproven whether `TextLayoutInput` shows it on Android Compose), so it is documented as unsupported until a check exists | The rewrite is no longer needed for sizes, but the other refusals stand |
| `DeviceContext.fontScaleCurve` (T121) | Remove, in its own slice | Android Compose converts sizes from the font scale |
| The em refusals (#222) | Keep | The document carries sp only |
| Bundled Roboto and font bundles (ADR 0017, ADR 0020, T128) | Keep, loaded with Android `Font(file)` | The device draws those files |
| ADR 0015 | Replaced only if L1 is ever chosen, by a new ADR | ADR 0026 was accepted with L2b, under which ADR 0015 stays |
| ADR 0021 | Keep | layoutlib's lock gives the same shape |
| ADR 0023, ADR 0025 | Records of earlier options | |
| T123 | Remove | Replaced by the replay test and the device tests above |
| T124 | Change | Drop the curve comparison test; the rest stands |
| T125 | Keep | App components are still measured on the device |
| T129 | Change | The load test runs on layoutlib, on the Linux server |
| PR #212's recorder and file, M0's device test | Change | The recorder writes the new format; M0's check becomes the ellipsis device test |

Principle I. The producer still composes, measures and arranges every screen, now with Android Compose, and sends a positioned document; the device draws each node in its box and reports no text size. App components keep ADR 0016. Nothing makes the catalog the only content.

Principle III, wording proposed for the owner, replacing "A document MUST be producible on a plain JVM with no Android classes, stubs or emulators":

"A document MUST be produced on a server JVM. The producer MAY run layoutlib, the Android rendering library Android Studio uses for previews, inside its own process, at one pinned version, only while tests that replay layouts recorded on real devices pass for that version. The producer MUST NOT need a real device, an emulator, an Android system image or an Android SDK installation."

And in "Technology and Platform Constraints", replacing "Producer library: runs on a plain JVM server. It MUST NOT need Android.":

"Producer library: runs on a JVM server. It MUST NOT need a device, an emulator or an Android SDK installation; it may embed layoutlib as principle III allows."

Risks:

- Shipping Android jars to plain JVM servers (L1-0 and L1-1b). If it cannot be done without the Android Gradle plugin on the server, L1 and L2 both stop and D is the fallback.
- Many live screens per process (L1-1's first test). If it fails, L1 needs a process per screen and does not reach 10,000 sessions on one server.
- Memory at 10,000 sessions: about 7 GB of live heap in layoutlib for 10,000 screens in one composition, with little native memory on the Mac (P34); what 10,000 separate compositions add is unproven (L1-1), and the laptop baseline settles native memory and the comparison with desktop Compose. Updates cost more than desktop Compose's on the Mac: 6.7 ms against 3.2 ms drawn.
- The producer's Android Compose version and the app's: text was matched with 1.12.1 on both sides only. A different app version is not tested; the docs say to keep them on the same minor version.
- A new Android version may change text before a layoutlib release follows. The replay test on each upgrade catches it.
- Paparazzi's code copied into the driver must follow layoutlib upgrades by hand.

#### Slices

Each is tests first, one mechanism, compile and detekt on every commit, the tests the change affects plus the new ones while building, and the full suite once before the push. Sizes from the table in `.ai/agents/engineering-manager.md`.

- L1-0, medium. The module `producer-android-runtime` as "Shipping to a plain JVM server" says: AAR unpacking, `R` classes from each `R.txt`, our `android.os.Build`, one published jar with notices. Tests: the jar holds `androidx.compose.ui.platform.ComposeView`, an `R` class per AndroidX package of the closure and `android.os.Build`, and loads them in a plain JVM test with no `android.jar`.
- C0, medium, before L1-1. The compat seam `SceneHost`, its conformance suite, and today's `ImageComposeScene` behind it, as "The compat seam and the layout-only scene" below says. It is common to every option.
- L1-1, complex. The driver as `LayoutlibSceneHost`, the second implementation of `SceneHost`, for layoutlib 16.2.1, in `dev.tonholo.ssrcompose.producer.internal.compat.layoutlib`, the only code that names a layoutlib, `layoutlib-api` or `Bridge` type; on `producer-android-runtime` in a plain JVM test with no Paparazzi, JUnit runner aside: bridge start from the runtime and resources jars, the session, one `ComposeView` per screen with its own composition, frames, semantics roots. First test, with its stop rule: several screens held, one rendered, its time does not grow with the number held, and no held screen is composed again. Then: a screen of 50 rows renders and its 100 text nodes are read, and `LayoutlibSceneHost` passes the `SceneHost` conformance suite. Stop and report if the first test fails. Code copied from Paparazzi 2.0.0-alpha05 follows the same rule as slice C1's copy of `ImageComposeScene`: each copied file keeps its own header word for word, which differs by file (for example "Copyright (C) 2019 Square, Inc." in `PaparazziSdk.kt` and "Copyright (C) 2016 The Android Open Source Project" in `internal/Renderer.kt`, both Apache 2.0, read on GitHub), and adds a line saying that it was modified for ssr-compose. The Paparazzi jar carries no licence or NOTICE file, its POM declares Apache 2.0, and `cashapp/paparazzi` has `LICENSE.txt` and no NOTICE at its root, so no third-party notice text is added; the `producer` jar carries `META-INF/LICENSE` and `META-INF/NOTICE`, and our `NOTICE` names the copied files and their origin. The header of each file is checked at the version copied, since files differ.
- L1-1b, small. A sample plain JVM server in `samples/`, built without the Android Gradle plugin, that renders one screen through `producer` and prints its document, run on Linux in CI. Stop and report if it cannot.
- L1-2, medium. The committed recordings and the replay test that replace T123, with the 1 sp control.
- A1, trivial, the system-architect. Contracts and data-model for the removed curve, and the owner's constitution amendment, once L1-0 to L1-2 pass.
- L1-3, complex. The scene on the driver: `ScreenScene` and `LiveScreen` on `LayoutlibSceneHost` through `SceneHost`, the reader's tests moved and passing, desktop Compose, Skiko and the desktop implementation of `SceneHost` removed. The raster surface of `ImageComposeScene` goes with them; L1 needs no slice C1.
- L1-4, medium. Remove the rewrite and its order check from `compiler-plugin`, `ScaledBasicText`, the mark and `UnscaledText`; text from modules without the plugin is allowed; Material `Text` waits for #224.
- L1-4b, small. Remove `DeviceContext.fontScaleCurve` from `core` and `consumer`, a public API change on its own.
- L1-5, small. The ellipsis line limit in the reader, and the device test of P27 (`EllipsisFixDeviceTest`, [PR #446](https://github.com/dev-tonholo/ssr-compose/pull/446)).
- L1-6, small. Fonts loaded with Android `Font(file)` (T128 part B on L1).
- L1-7, small. The supported Android versions note in the docs, the KDoc of `SsrScreen` and the README.
- T129 on the Linux server, with the probe package as its start.

#### Validation checklist

1. A plain JVM server built without the Android Gradle plugin renders a screen on Linux from published jars, with no SDK file at run time; `android.os.Build` comes from `producer-android-runtime`.
1b. Several screens live in one process, each its own composition; rendering one does not compose or render the others.
2. No shipped artifact depends on Paparazzi; no type outside `internal.compat.layoutlib` names a layoutlib type; `LayoutlibSceneHost` is the only implementation of `SceneHost` after L1-3 and passes its conformance suite.
3. The replay test passes for API 30 and later files, with line widths exact from API 33 and within 0.02 px for API 30 to 32, and fails for each 1 sp control.
4. Every render runs on the scene thread; `Bridge.getLock()` is never held across two screens.
5. The reader's tests pass unchanged on Android Compose.
6. An `Ellipsis` text's `maxLines` in the document is the smaller of the server's and the laid-out line count; the device test passes on the tablet.
7. The rewrite, `ScaledBasicText`, `UnscaledText` and `fontScaleCurve` are gone, each in its own slice.
8. App fonts and the bundled Roboto load with Android `Font(file)`; `FontFamily.Default` is refused.
9. The supported Android versions note is in the docs, the KDoc of `SsrScreen` and the README, with the same words.
10. The Linux load run and its desktop baseline on the same machine are recorded here, with memory per live screen and screens per second per process.
11. Principle I: no layout decision moved to the device; app components keep ADR 0016.
12. Principle III is amended by the owner before L1-3 merges.
13. Every file copied from Paparazzi keeps its own copyright and Apache 2.0 header word for word with a line saying it was modified, and the `producer` jar carries `META-INF/LICENSE` and `META-INF/NOTICE`, the `NOTICE` naming the copied files (L1-1).

### An engine of our own on Compose foundation (#194)

Asked on 2026-11-27: what would it take to build our own "layoutlib", a rendering engine of ours that runs the same foundation Compose types, in the way Mosaic runs Compose for terminals, but without writing our own composables? And would recomposition be a problem for L1? This section answers both, with evidence, and compares four ways to get exact text without layoutlib's whole bridge. The owner chose L2b on 2026-11-27, starting with its proofs; the comparison with L1 and D and the decision are in [ADR 0026](../../docs/adr/0026-producer-measures-text-with-layoutlib.md), accepted.

The short answer. An engine of our own that runs foundation is not something we can build next to Compose: foundation's composables emit Compose UI's `LayoutNode`s, and only a Compose UI platform can host them. Two platforms exist that we can use, Android (which layoutlib gives us on a JVM) and Skiko (desktop Compose, the producer's engine today). A third one of ours means forking Compose UI. Mosaic avoids that only because it writes its own nodes, layout and composables, which is what the owner wants to avoid. So "our own engine" comes down to desktop Compose, which we already have, plus a text engine that matches Android. The cheapest exact text engine is the text half of layoutlib (option c below), which matched the device recordings on plain text exactly as L1 did. Building Android's text stack ourselves (options b and d) or imitating it on Skia (option a) costs months and never removes the risk of a mismatch.

#### How Mosaic works

Read at commit 9633426 of `github.com/JakeWharton/mosaic` (P37). `mosaic-runtime` depends only on the Compose runtime (`androidx.compose.runtime`) and `lifecycle-compose` (`mosaic-runtime/build.gradle`); it uses no Compose UI and no foundation.

- The tree is Mosaic's own: `MosaicNodeApplier`, an `AbstractApplier<MosaicNode>` that inserts bottom up (`mosaic.kt` lines 351 to 385), builds a tree of `MosaicNode` (`layout/Node.kt` line 85), each with its own measure policy, modifier layers (`LayoutLayer`, `DrawLayer`, `KeyLayer`), `measureAndPlace` (line 133) and `draw` (line 142).
- Layout and composables are Mosaic's own too: its `Layout` composable (`ui/Layout.kt` line 66) emits a `MosaicNode`, and `Text`, `Row`, `Column` and `Box` are written for it. Text width is a count of terminal cells (`text/TextLayout.kt`), so no font is shaped.
- Recomposition: one `Recomposer` and one `Composition(applier, recomposer)` per Mosaic instance (lines 133 to 136), driven by `runRecomposeAndApplyChanges` (line 276). The host's frame clock calls `withFrameNanos`, which sends a frame to an internal `BroadcastFrameClock`, then lays out or draws only if needed (lines 280 to 308).
- It skips work it does not need: the snapshot reads made during layout and during drawing are recorded separately (lines 173 to 213), and an apply observer marks layout or only drawing as needed from the changed states (lines 253 to 272). `GlobalSnapshotManager` sends apply notifications after global writes (lines 388 to 408).

So Mosaic proves that a host of our own can run the Compose runtime with one composition per screen, update in place and skip drawing. It does not run foundation: `BasicText`, `Row`, `Modifier.padding` and the rest emit `LayoutNode`s, which `MosaicNodeApplier` cannot hold.

#### What foundation needs from a host

Read in the Compose UI 1.12.2 desktop sources (P37):

- `LayoutNode` needs an `Owner`, the object that owns the tree, schedules measuring, holds the focus, semantics, text input and density, and creates the draw layers. `Owner` is `internal interface Owner` (`commonMain/androidx/compose/ui/node/Owner.kt` line 60), and the desktop one, `RootNodeOwner`, is internal too (`skikoMain/.../node/RootNodeOwner.skiko.kt` line 120). No code outside Compose UI can implement it, so a new host means a fork of Compose UI, with every Compose release to merge.
- The only seam for a host is JetBrains' scene API: `ComposeScene` (`skikoMain/.../scene/ComposeScene.skiko.kt` line 76), `CanvasLayersComposeScene`, `PlatformContext` and `FrameRecomposer` (`skikoMain/.../platform/FrameRecomposer.skiko.kt` lines 59 to 60). All are `@InternalComposeUiApi`; `ComposeScene`'s KDoc says it "can be used by third-party users for integrating Compose into other platforms, it does not come with any guarantee of stability". `ImageComposeScene`, the only public one, is built on them: each `render` calls `performFrame`, `measureAndLayout`, `draw` and `makeImageSnapshot` (`ImageComposeScene.skiko.kt` lines 287 to 293).
- Text, graphics and the rest come from the platform's half of `ui-text` and `ui-graphics`: on desktop, Skia through Skiko (`SkiaParagraph`, the Skia canvas); on Android, the framework (`StaticLayout`, `android.graphics`). `Paragraph` is `expect sealed interface Paragraph` (`commonMain/androidx/compose/ui/text/Paragraph.kt` line 54) and every desktop factory returns `SkiaParagraph` (`skikoMain/.../ActualParagraph.skiko.kt` lines 41 to 165), so no outside code can supply its own paragraph without forking `ui-text`. Input and semantics need no engine of ours: the device handles input, and the producer only reads the semantics tree.

So the engine that runs foundation on a JVM without Android is desktop Compose, through its scene API. Our part is the host loop the producer already has (`ScreenScene` and `LiveScreen`) and, for exact text, the measure policy hook of P25: `ScaledBasicText` wraps `BasicText`, so its measure policy can take each text's size from another engine, while `SkiaParagraph` still lays the text out for the semantics tree. The device draws the text itself, so the server needs only the sizes, line count and baselines to be Android's.

Can such an engine skip drawing and only lay out? Yes on desktop: `ComposeScene.measureAndLayout()` (line 190) after `FrameRecomposer.performFrame` runs composition, measuring and placing with no draw and no raster surface. On the Mac, for the same 50-row screen, an update took 1.65 ms laid out only against 3.2 ms drawn, and a new screen 19.3 ms against 22.0 ms (P35). The cost is the internal API. In layoutlib, `RenderSession.measure()` exists and calls `RenderSessionImpl.renderAndBuildResult(false, true)`, which measures and lays out without building an image (read in the bytecode of layoutlib 16.2.1, P37); it was not timed, and whether it runs Compose's frame callbacks first is unproven.

#### Four ways to get Android's text without the whole bridge

All four plug into the same hook: desktop Compose lays the screen out, and `ScaledBasicText`'s measure policy asks the text engine for each text's size, as L2 does. Weeks are my estimates for one engineer, from the size of the code each one carries; none is measured.

| | (a) Our own `Paragraph` on Skia | (b) Minikin from AOSP through JNI | (c) The text half of layoutlib (L2b) | (d) Text layout written from scratch |
|---|---|---|---|---|
| What it is | Reproduce Android's line breaking, line heights and rounding on top of Skia's shaper, in Kotlin | Build AOSP's Minikin, with HarfBuzz and ICU, as a native library per server OS, and port the Java half of `StaticLayout` and Compose's Android text rules | Call the framework's `StaticLayout` and `BoringLayout` from layoutlib's jar and native library, with Compose's Android settings and rules copied from `ui-text-android` | Our own shaping, font fallback, line breaking and metrics |
| Can it replace `Paragraph`? | No: `Paragraph` is sealed; only the measure policy hook | The same hook | The same hook | The same hook |
| Evidence | P21: desktop Skia missed the old rule in 10 of 60 texts; Skia's and Android's HarfBuzz, ICU and font metrics differ in version and rounding | Minikin at AOSP commit 05a978c: 15,372 lines of C++ and Rust, built by Soong, needing HarfBuzz, ICU, `libcutils`, `liblog`, `libbase` headers, a Rust FFI part and a `MinikinFont` from the host (P37) | P36: 90 plain rows per device file matched every check on API 33, 36 and 37, and failed on API 30 and 29 exactly where L1 failed; 0.12 to 0.19 ms median per new text on the Mac | None |
| Weeks, one engineer | 8 to 12 for plain Latin text near Android, with no end date for exact | 10 to 16, then a native build per OS (Linux x86_64 and arm64, macOS arm64 for development) | 3 to 5: the bridge start of L1-1, about 1,500 lines of Compose's Android text rules (`TextLayout.android.kt` 1,173 lines, `LineHeightStyleSpan` 197, the parts of `AndroidParagraph` that set up the layout), the hook and the replay tests | 6 months or more |
| Upkeep | Every Android release that changes text, found only when devices disagree; every Skia release | Every Android release: move Minikin, HarfBuzz and ICU to the matching AOSP tags and rebuild per OS | Every layoutlib release, caught by the replay test; every Compose release, a diff of the copied files | Everything |
| Licences | Ours, and Apache 2.0 for copied Compose rules | Apache 2.0 (Minikin), MIT (HarfBuzz), the ICU licence, and FreeType's if a FreeType `MinikinFont` is used | Apache 2.0 (layoutlib, its runtime, Compose); the runtime carries the ICU licence and its fonts' licences | Ours |
| Risk of never matching exactly | High: the shaper and metrics are not Android's | Low for the engine, medium for the port of the Java half and Compose's rules | Low for plain text (proven), unproven for line height, `maxLines` and ellipsis until the copied rules pass the 360-row replay | Very high |
| What it adds to the producer | Nothing | Native libraries per OS, which we build | layoutlib, its runtime and resources (about 176 MB), our `android.os.Build`; no Android Compose and no AndroidX jars, so no second Compose and no class loader split | Nothing |

What option (c) proved and what it did not. The probe started layoutlib through Paparazzi, built `TextPaint` and `StaticLayout.Builder` with the values `AndroidParagraph` passes (`includePadding` false, fallback line spacing on, simple break strategy, no hyphenation, no justification, first-strong LTR), used Compose's width rule (the ceiled desired width, capped at the box), and, like Compose, `BoringLayout` for a one-line text that fits. With those two rules copied, it matched every check on 90 of each file's 360 rows: the rows with no line height, no `maxLines` and no ellipsis. Before `BoringLayout` was added, 9 one-line Greek rows differed by a fraction of a pixel; with it, none did. It needed Paparazzi's `prepare()`, which opens a render session: with `setup()` alone, `Typeface.createFromFile` failed with `UnsatisfiedLinkError` on `Font$Builder.nInitBuilder`. So the native text classes need more than `Bridge.init`, perhaps a session, perhaps only one call that registers them; that is unproven. Whether the framework text classes may be called outside `Bridge.getLock()` from several threads is unproven too. So (c) is L2 with `AndroidParagraph` rewritten by hand: the same layoutlib jars and natives, without Android Compose, the class loader split and the second Compose runtime, and with about 1,500 lines of copied rules to keep in step with Compose.

#### Recomposition and cost

Recomposition is not the problem in any option. Compose recomposes in place inside a composition: only the scopes that read a changed state run again, and the tree is updated, not rebuilt. Measured: 100 updates of one screen gave 1 composition and 101 recompositions in layoutlib on the Mac and on the laptop, and the same in desktop Compose (P29, P33, P35). What differs is the cost of a frame and how many frames run at once.

| | L1 (layoutlib, whole screen) | (c) L2b, and desktop with any of (a), (b), (d) | D |
|---|---|---|---|
| One composition per screen, updated in place | Yes, one `ComposeView` per screen; whether many stay alive in one process is unproven (L1-1's first test) | Yes, one scene per screen, as today | Yes, as today |
| An update, the same screen, Mac | 6.7 ms with drawing | 3.2 ms drawn, 1.65 ms laid out only, plus each new text: 0.12 to 0.19 ms for (c), unknown for the others | Desktop's, plus a round trip when a text is new |
| A new 50-row screen, Mac | 9.5 ms | 22.0 ms drawn, 19.3 laid out only, plus 100 new texts: about 12 to 19 ms more for (c) when none was seen before | Desktop's, plus 1 or 2 round trips |
| Skip drawing | `RenderSession.measure()` exists, untimed | Yes, through the internal scene API | Yes, through the internal scene API |
| Frames at once in one process | One: every render takes `Bridge.getLock()` | One scene thread (ADR 0021); text calls into layoutlib may run on other threads, unproven | One scene thread |
| Frames per second, from the update time | About 150 frames a second per process on the Mac, 90 on the laptop | About 300 drawn, 600 laid out only, per scene thread on the Mac | The same as desktop |

On the Mac, L1 builds a new screen faster and updates a screen slower. On the Linux laptop, measured on one machine (P38), desktop laid out only is faster at both: 7.9 ms against 18 to 19 ms per new screen and 3.1 ms against 11 to 13 ms per update; the Mac numbers in the table above are kept as the record of that run. With layout only, desktop's update is about four times cheaper than L1's drawn frame on the Mac; L1 with `measure()` might close part of that gap, unmeasured. Memory per live screen in one composition is about the same in heap (722 KB against 765 KB), and much lower in native memory for layoutlib on the Mac (about 0.3 MB against 2.2 MB); the laptop baseline settles both (see "Text laid out by layoutlib (#194)", "Server cost").

#### Principles III and VIII

The owner agreed this wording for principle III for L1: "The producer MAY run layoutlib, the Android rendering library Android Studio uses for previews, inside its own process, at one pinned version, only while tests that replay layouts recorded on real devices pass for that version. The producer MUST NOT need a real device, an emulator, an Android system image or an Android SDK installation."

- (a) and (d) keep principle III as it is: no Android classes run.
- (b) runs Android's text engine, built from AOSP, but no Android classes. The current wording ("no Android classes, stubs or emulators") arguably allows it; the agreed wording for layoutlib does not cover it, so it would need its own sentence for an AOSP native library at one pinned version, under the same replay test.
- (c) runs framework classes from layoutlib, so it needs the agreed amendment, as L1 and L2 do. The agreed wording covers it as it stands.
- Principle VIII: no option puts a third-party type in the public API. (c) and the layout-only desktop scene lean on internal or restricted code: the framework classes of layoutlib, which are not an API meant for servers, and `@InternalComposeUiApi` if the scene skips drawing; `ImageComposeScene` stays public but draws. Under the owner's decision of 2026-11-27, such internal code sits behind the compat seam below, the only code that opts in or names those types. (b) adds a native build we maintain per OS, which VIII asks to justify in writing as extra complexity. L1 replaces desktop Compose with one engine and removes the compiler plugin's rewrite, `ScaledBasicText` and the font scale curve, which is the simpler design; (c) keeps all of them and adds the copied rules.

#### Recommendation

Decided on 2026-11-27 by the owner: L2b, starting with its proofs ([ADR 0026](../../docs/adr/0026-producer-measures-text-with-layoutlib.md), accepted). L1 and D stay recorded alternatives with the conditions below; "First slices of L2b" orders the work. The recommendation as it stood before the decision follows.

Do not build an engine of our own, and do not build Android's text stack ourselves. (a) cannot be exact by construction, (d) is months of work with the same flaw, and (b) rebuilds, per OS, what layoutlib's runtime jar already ships prebuilt and tested by Google.

Restated on 2026-11-27 after the same-machine baseline (P38): L2b is now the leading design, L1 the alternative until L1-1 measures it, and D the fallback.

- L2b leads because on Linux, the servers' OS, the desktop scene laid out without drawing updates a screen about four times cheaper than layoutlib (3.1 ms against 11 to 13 ms) and builds a new one more than twice as fast (7.9 ms against 18 to 19 ms), with the same text as L1 on the rows tested, no Android Compose jars, no second Compose runtime and no class loader split. Its costs: the copied text rules, the internal Compose API behind the compat seam, and the desktop workarounds kept (the compiler plugin's rewrite, `ScaledBasicText`, the font scale curve).
- L1 stays the alternative because it is the simpler design, one engine for the whole screen, and because it may hold a live session in less memory. It wins only if L1-1 shows both that separate compositions stay well under desktop's 3.7 MB per session and that `RenderSession.measure()` brings its update cost close to desktop's.
- D stays the fallback if layoutlib's text classes cannot be shipped to a plain JVM server or started without a render session, since L1 and L2b both need layoutlib.

The proofs that come first, before anything is removed or copied:

1. Done: the baseline on the same laptop (P38).
2. C0 and C1 (#227), needed by L2b and D and good on their own; C1 also measures where the remaining native memory per scene sits.
3. For L2b: start layoutlib's text classes without Paparazzi and find the least that `Typeface.createFromFile` needs (a session or one registration call); call `StaticLayout` from more than one thread outside `Bridge.getLock()` (L2b-1); pass all 360 rows of every file of API 30 and later with the copied line height, `maxLines` and ellipsis rules (L2b-2); start it on Linux from published jars in a plain JVM server (L2b-4). If the text classes cannot start without a session, D is next.
4. For L1, as a time-boxed probe before it can win: L1-1's first test, several screens each in its own composition, with memory per composition and an update through `RenderSession.measure()` timed on the laptop.

#### The compat seam and the layout-only scene

The owner decided on 2026-11-27: every internal Compose API the producer needs (`CanvasLayersComposeScene`, `FrameRecomposer`, `PlatformContext`, all `@InternalComposeUiApi`) sits behind one internal compat seam, the only code that opts in, with one implementation for the pinned Compose version and a conformance test suite every implementation must pass. Several Compose versions at once are out of scope until a spec asks for them. The same applies to a layoutlib driver if L1 is chosen.

The seam is `internal interface SceneHost` in `dev.tonholo.ssrcompose.producer.internal.compat`. It opens a host for a screen's size, density and layout direction on the scene's coroutine context, sets content, runs one frame at a given time, lays out, gives the unmerged semantics roots, says whether work is pending, and closes. `ScreenScene` and `LiveScreen` talk only to `SceneHost`. Each implementation is for one engine at its pinned version, and only its own package names that engine's internal types:

- Under L2b and D: `SkikoSceneHost` for Compose Multiplatform 1.12.2 and Skiko 0.150.2, the only code with `@OptIn(InternalComposeUiApi::class)`. The `producer` module does not opt in for the whole module, and a test of the sources fails if another file names `InternalComposeUiApi`.
- Under L1: `LayoutlibSceneHost` for layoutlib 16.2.1, the only code that names a layoutlib, `layoutlib-api` or `Bridge` type (L1-1). Desktop Compose and its implementation go at L1-3.
- Under L2b, layoutlib's text classes sit behind a second seam of the same kind, `internal interface TextEngine` with `LayoutlibTextEngine` for layoutlib 16.2.1; its conformance suite is the replay of the device recordings.

The conformance suite is an abstract `SceneHostConformanceTest` in the producer's tests; each implementation's test class extends it with a factory. It checks that a 50-row screen composes and lays out and its 100 text nodes are read with their bounds; that an update recomposes in place, with one composition and counted recompositions; that the frame time reaches `withFrameNanos`; that effects run on the given coroutine context; that several hosts stay alive and a frame of one composes nothing in the others; that a host lays out without a raster surface (for `LayoutlibSceneHost`, through `RenderSession.measure()` if it runs Compose's frame, otherwise the test records that the driver draws); and that closing a host frees its composition. A Compose or layoutlib upgrade passes the suite before it merges.

The layout-only scene. Today's producer keeps one `ImageComposeScene` per live screen, and each holds a raster surface of the screen's size: 10.1 MB at 1080 x 2340, about 14 MB resident per screen on the Mac, about 140 GB at 10,000 sessions, whatever text design is chosen (P35). Under L2b and D the desktop scene stays, so they need a scene that lays out without drawing, slice C1; the coordinator opens an issue for it once the owner agrees. Under L1 the surface goes with desktop Compose at L1-3; whether layoutlib keeps an image per session is part of L1-1's tests.

Slices, each tests first, one mechanism, compile and detekt on every commit; sizes from the table in `.ai/agents/engineering-manager.md`.

- C0, medium, in every option. `SceneHost` in `producer.internal.compat`, `SceneHostConformanceTest`, and a first implementation over today's public `ImageComposeScene`, with `ScreenScene` and `LiveScreen` moved onto the seam and no change in behaviour. The source test that only the compat package may name `InternalComposeUiApi` lands here.
- C1, medium, for L2b and D. The layout-only scene: `SkikoSceneHost` moves to `CanvasLayersComposeScene`, `FrameRecomposer` and `PlatformContext`, laying out with `performFrame` and `measureAndLayout` and never drawing. The conformance suite gains the check that no raster surface is created, and a memory test records heap and resident memory per live screen against today's. On the laptop (P38) this scene built a new screen in 7.9 ms against 16.8 ms drawn, updated in 3.1 ms against 9.4 ms, and held 793 KB of heap and about 2.3 MB of native memory per scene against 14 to 19 MB resident with `ImageComposeScene`; the memory test also looks for where that native memory sits and whether the allocator keeps it after a scene closes. The owner approved this design on 2026-11-27 with one addition. The layout-only scene is a modified copy of `ImageComposeScene` from Compose Multiplatform 1.12.2 (`ImageComposeScene.skiko.kt`, header "Copyright 2022 The Android Open Source Project", Apache 2.0), so the copied file keeps that copyright and licence header word for word and adds a line under it saying that it was modified for ssr-compose, as Apache 2.0 section 4 (b) and (c) ask. No NOTICE file comes with the source: `ui-desktop-1.12.2.jar` and its sources jar carry only the Apache 2.0 text at `META-INF/org/jetbrains/compose/ui/ui/LICENSE.txt`, and neither `JetBrains/compose-multiplatform-core` nor `androidx/androidx` has a NOTICE at its root, so section 4 (d) adds no third-party notice text. What our artifact must carry: the Apache 2.0 text, which section 4 (a) asks to give with the work, and today's published jars carry neither `LICENSE` nor `NOTICE` (the build has no step for it), so this slice adds `META-INF/LICENSE` and `META-INF/NOTICE` to the `producer` jar, and the sources jar keeps the copied file's header. Our `NOTICE` also names the copied file and its origin, which section 4 does not require but makes the copy easy to find.
- L2b-1, medium. `TextEngine` and `LayoutlibTextEngine`, in a new module `producer-text-layoutlib` that is not published and that no shipped module depends on yet: layoutlib's text classes started without Paparazzi, with the least they need (a session or one registration call), and called from more than one thread outside `Bridge.getLock()`. Stop and report if either fails; D is then next. Nothing shipped changes, so principle III is not touched yet.
- L2b-2, medium. Compose's Android text rules copied into `LayoutlibTextEngine` (line height, `maxLines`, ellipsis), and the replay of all 360 rows of every file of API 30 and later, with the 1 sp control, as `TextEngine`'s conformance suite. Stop and report if it does not pass; L2 is then the alternative.
- L2b-3, medium. The measure policy of `ScaledBasicText` takes each text's size, line count and baselines from `TextEngine`, and `producer-text-layoutlib` is published with `producer` depending on it. It merges only after principle III's agreed wording is applied, with the owner's go.
- L2b-4, small. L1-1b's sample plain JVM server, built without the Android Gradle plugin, starting `LayoutlibTextEngine` from `producer-text-layoutlib`'s jars on Linux in CI. Stop and report if it cannot start layoutlib there.
- L2b-5, small. The ellipsis line limit in the reader and the device test of P27, as L1-5.
- T129 on the reference laptop.

#### First slices of L2b

Decided on 2026-11-27 by the owner: L2b, starting with its proofs, and SC-011's 10,000 sessions are measured on the old Linux laptop (Lenovo 82QJ, Ryzen 7 5800H, 8 cores and 16 threads, 31 GB): "If it runs well on the worst, it will run good on the best".

What the reference laptop means for memory. It had about 30 GB available before each run (P33, P38). Less the producer's process base, about 0.5 GB for desktop Compose and about 0.4 GB once for layoutlib's text classes (measured with the whole bridge, so an upper bound), about 29 GB remain: at most about 2.8 MB per live session for 10,000 sessions for the 50-row screen of these runs, counted as memory in use after a collection, without headroom for the collector (the owner, 2026-11-27); [T129](tasks.md) measures total memory at 10,000 sessions on the laptop, and the budget question comes back only if it runs out of room there. Today's drawn scene holds 14 to 19 MB per session, so SC-011 cannot pass without C1. C1's layout-only scene holds about 3.7 MB (793 KB of heap and about 2.3 MB of native memory), about 0.9 MB over the budget. So #227 gets a target, not only a direction: at most about 2.8 MB resident per live 50-row session on the laptop, which means finding and cutting the native memory each scene holds (Skia paragraphs, per-scene caches, or the native allocator keeping freed memory: resident memory stayed at 21 GB after all 6,100 scenes closed) and measuring the result on the laptop. If it cannot be cut that far, the owner decides between a lighter scene design and a restated SC-011. T129 measures SC-011 on the laptop with the screen it names.

Order, and what each needs before it can merge. Every slice is tests first, compile and detekt on every commit, the affected tests while building and the full suite before the push.

1. L2b-1. Needs nothing merged first. Merges when layoutlib's text classes start without Paparazzi and answer from several threads; the module stays unpublished and no shipped module depends on it, so principle III is untouched. If it fails, stop: D is next, by the owner's decision.
2. L2b-2. Needs L2b-1 merged. Merges when the replay of all 360 rows of every file of API 30 and later passes with the 1 sp control failing, and every copied file keeps its Compose licence header with a line saying it was modified. If it fails, stop: L2 is the alternative, by the owner's decision.
3. C0, then C1 (#227), in parallel with 1 and 2, since neither needs layoutlib. C0 merges when `SceneHost`, its conformance suite and today's scene behind it pass with no change in behaviour. C1 needs C0 merged, the conformance suite with its no-raster check, the copied `ImageComposeScene` keeping its licence header with a line saying it was modified, and its memory test on the laptop reported against the 2.8 MB budget.
4. The L1-1 probe, time-boxed to one week, in parallel, outside tracked files, never merged. It measures, on the laptop, memory per composition with several screens each in its own composition and an update through `RenderSession.measure()`, and reports to R20. L1 comes back only if it beats L2b on both, by a new decision of the owner.
5. L2b-4. Needs L2b-1 merged. Merges when the sample server starts the text classes on Linux in CI from the module's jars, built without the Android Gradle plugin.
6. The principle III amendment, by the system-architect with the owner's final go, only after L2b-1, L2b-2 and L2b-4 pass: the agreed wording, which allows layoutlib in the producer's process at one pinned version while the replay tests pass.
7. L2b-3. Needs the amendment and L2b-2 merged. Then L2b-5 and T129 on the laptop.

### L2b-3, server text measured by the layoutlib engine (#194)

Written on 2026-12-08 in design mode, against `origin/main` at f94e53fa. It applies [ADR 0026](../../docs/adr/0026-producer-measures-text-with-layoutlib.md) (L2b) to the producer, and records one new decision, how the engine and its native runtime reach a server, in [ADR 0037](../../docs/adr/0037-producer-unpacks-the-layoutlib-runtime-from-its-classpath.md).

Why now. On the tablet (SM-P615, density 1.5) the sample server's title "Sample home" at 24 sp draws as "Sample". Both sides use the same Roboto file (SHA-256 7277cfb8...). Desktop Skia measures the text at about 220.4 px, so the producer sends a box 221 px wide; Android measures 222 px, so "home" wraps onto a second line that the box height cuts off. Probe P58 shows the layoutlib engine gives Android's answer.

#### Where things stand

| Step | State | Evidence |
|---|---|---|
| L2b-1, the engine started without Paparazzi, from several threads | Merged | #236, PR #239 |
| L2b-2, Compose's text rules and the 360-row replay | Merged | #248, PRs #252 and #253 (0705de5d) |
| layoutlib 17.0.4 | Merged, replay passes | PR #305 ran all 37 tests of `producer-text-layoutlib` with no expected value changed; on 2026-12-08 `./gradlew :producer-text-layoutlib:test --offline` passed again with 37 tests and 0 failures, its result taken from Gradle's build cache for these inputs |
| C0 and C1, the layout-only scene | Merged | #227 closed; `SkikoSceneHost` never draws |
| L2b-4, the engine started on Linux from jars in a plain JVM server | Done | #338 closed, PR #360 |
| Principle III amendment | Applied | `.specify/memory/constitution.md` 1.4.0, amended 2026-12-15 |
| Slices C to E | Implemented on main | Slices C, D and E are on main; the ellipsis line limit fix is PR #449, merged 2026-12-19 |

#### Probes

- P58 ran on 2026-12-08 on the owner's Mac (M3 Pro, JDK 25, layoutlib 17.0.4), as a throwaway test in `producer-text-layoutlib`'s test sources, deleted after the run. `LayoutlibTextEngine` laid out "Sample home" in Roboto Regular at 36 px (24 sp at density 1.5, font scale 1), locale `en-US`. At widths 222, 1200 and `Int.MAX_VALUE`: box 222 px wide, 42 px high, one line, both baselines at 33 px. At width 221: two lines, "Sample " and "home", 84 px high. So the engine reproduces Android's 222 px, and a 221 px box reproduces the tablet's cut title.
- P58 also timed 10,000 distinct short texts ("Sample home 0" and up) at 93 ms in all, warm. That is one short text each on a fast Mac, not a design number; P36's 0.12 to 0.19 ms median per new text, over the varied rows, is the one used below.
- P59, read on 2026-12-08: `com.android.tools.layoutlib:layoutlib:17.0.4` is on Google's Maven repository (HTTP 200 for its POM) and not on Maven Central (HTTP 404).
- P60, run on 2026-12-08 with `jq` over the nine files in `producer-text-layoutlib/src/test/resources/text-recordings/`: grouping the rows by file, font, size, font scale and line height, every one of the 3,240 rows has a height equal to the group's one-line height plus its line count less one, times the group's two-line height less its one-line height. 0 rows differ, and every group has a one-line and a two-line row. So on every recorded device a line of one style adds the same height, which is what Compose's `minLines` rule assumes.
- P61 ran on 2026-12-08 on the owner's Mac (M3 Pro, macOS arm64, JDK 25), with Compose UI desktop 1.13.0, Skiko 0.156.1 and layoutlib 17.0.4 in one JVM. It probes `onTextLayout` option 1 (see "onTextLayout") as a throwaway test in `producer-text-layoutlib`'s test sources, with Compose UI, foundation and the macOS Skiko runtime added to that module's test build for the run; both were reverted after it. `./gradlew :producer-text-layoutlib:test --tests '*OnTextLayoutProbeTest*' --offline` ended `BUILD SUCCESSFUL`, exit 0, 1 test, 0 failures. It installed a wrapping backend: `registerSkikoComposeImplementation()`, then `SkikoText` read by reflection (`Class.forName("androidx.compose.ui.text.SkikoText").getField("INSTANCE")`, cast to `PlatformText`), then `PlatformTextRegistry.clear()` and `register` of a `PlatformText` that delegates to `SkikoText`. A thread-local set only while the measure policy builds its `MultiParagraphIntrinsics` routes that text to engine intrinsics and an engine `PlatformParagraph`. The scenes used `SkikoSceneHost`'s calls (`CanvasLayersComposeScene` with a `FrameRecomposer`, laid out, never drawn), not `SkikoSceneHost` itself. Results:
  - Installing from 8 threads at once gave one backend.
  - "Sample home" in Roboto Regular at 24 sp (36 px), density 1.5, `en-US`, in four scenes one after another on one scene thread (221, 222, 221 and 222 px wide): the `TextLayoutResult` handed to the callback equalled `LayoutlibTextEngine.measure` for the same request in size, `lineCount`, `getLineEnd(i, visibleEnd = true)`, `getLineRight`, `getLineBottom`, `firstBaseline` and `lastBaseline`, and `hasVisualOverflow` was false. At 221 px: 221 by 84, 2 lines ending at 6 and 11, baselines 33 and 75. At 222 px: 222 by 42, 1 line ending at 11, baselines 33 and 33.
  - A plain `BasicText` of the same text and style in the same scenes stayed on Skia: 221 by 42, 1 line, `getLineRight(0)` 220.39, at both widths.
  - A `Paragraph` built on another thread while the scene thread was inside an engine measure was Skia's `SkikoParagraph`.
  - `getBoundingBox` called in the callback threw `UnsupportedOperationException` naming the member, out of the scene's measure.
  - Reading a missing class name threw `IllegalStateException` naming it.
  - After install, `registerSkikoComposeImplementation()` threw `IllegalStateException`: "Compose UI text implementation is already registered with a different instance."
  - A second run added the reflection wrapper's guards ([ADR 0038](../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md), option 2) in a probe form: a self-test at install that lays out a sentinel measurement through the public `MultiParagraphIntrinsics` and `MultiParagraph` constructors, and a check after each measure that the wrapper handed out the engine paragraph. Install passed its self-test. Then, with `PlatformTextRegistry.clear()` and `registerSkikoComposeImplementation()` putting plain `SkikoText` back, measuring an engine text and running the self-test each threw `IllegalStateException`. Same command, `BUILD SUCCESSFUL`, exit 0, 1 test, 0 failures; the build edit and test were removed again.
  - Not covered: the path through `Producer { }` and `SkikoSceneHost` itself, Linux, `hasVisualOverflow` true and `maxLines`.
- Probes S1 to S5 ran on 2026-12-08 on the owner's Mac (M3 Pro, 12 CPUs, JDK 25, Compose 1.13.0, Skiko 0.156.1, layoutlib 17.0.4) to test a reflection-free swap of `PlatformTextRegistry` around one text's build ([ADR 0038](../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md)):
  - S1: 10,000 swaps alternating 221 px and 222 px matched the engine value by value (221 by 84, 2 lines; 222 by 42, 1 line), Skia remained intact for `TextMeasurer` (220.39453) and `ImageComposeScene` (300 by 100), and restoring after a throw succeeded.
  - S2: 1,000,000 swaps with 1, 4 and 16 foreign threads produced 0 wrong numbers across about 272,000 foreign builds and 0 guard failures; with `defaultFontRasterizationSettings` delegating under lock, 315 to 672 foreign builds failed with "No Compose UI text implementation is registered" (0.47% to 1.4%, about 7.1 to 9.9 ns exposure per swap).
  - S3: one swapped result cost 167 ns at the median (334 ns p99, 1,458 ns p99.9) and allocated 1,080 bytes (against 5,000 ns and 2,665 bytes for a hot engine measure).
  - S4 and S4b: retrying `register` up to 3 times removed scene-thread throws (0 in 69,107,881 swaps vs 24 in 63,284,522 without retry), while 56% to 70% of foreign `ImageComposeScene` creations failed while swaps ran without pause.
  - S5: paced swaps (100/s and 1,000/s) on an oversubscribed machine (36 busy threads on 12 CPUs) for 10 minutes each had 1,123 of 23,885,045 foreign builds fail at 100/s (0.0047%, 1 in 21,000; 470 ns exposure) and 1,739 of 23,434,390 fail at 1,000/s (0.0074%, 1 in 13,500; 74 ns exposure), with 0 wrong numbers.

- P64 ran on rtonholo-server (Linux x86-64, layoutlib 17.0.4) with bundled Roboto Regular at 36 px and locale `en-US`. The throwaway test was deleted after the run. The bundled font's character map lacks both scripts, and layoutlib's fallback supplies both words. The box width, line count and visible line ends were the same for all three heuristics in each row below. Line rights are in px.

| Text | Box width | Line count | Line ends | `FIRSTSTRONG_LTR` rights | `LTR` rights | `RTL` rights |
|---|---:|---:|---|---|---|---|
| سلام | 64 | 1 | 4 | 64 | 64 | 64 |
| Hello سلام world | 255 | 1 | 16 | 255 | 255 | 255 |
| سلام Hello world | 255 | 1 | 16 | 255 | 255 | 255 |
| שלום | 81 | 1 | 4 | 81 | 80.640625 | 81 |
| Hello שלום world | 272 | 1 | 16 | 271.64062 | 271.64062 | 272 |
| שלום Hello world | 272 | 1 | 16 | 272 | 271.64062 | 272 |
| سلام | 160 | 1 | 4 | 160 | 64 | 160 |
| Hello سلام world | 160 | 2 | 10, 16 | 157, 89 | 157, 89 | 160, 160 |
| سلام Hello world | 160 | 2 | 10, 16 | 160, 160 | 157, 89 | 160, 160 |
| שלום | 160 | 1 | 4 | 160 | 80.640625 | 160 |
| Hello שלום world | 160 | 3 | 5, 10, 16 | 84, 80.640625, 89 | 84, 80.640625, 89 | 160, 160, 160 |
| שלום Hello world | 160 | 3 | 4, 10, 16 | 160, 160, 160 | 80.640625, 84, 89 | 160, 160, 160 |

The first six rows used the rounded-up desired width. The next six used a fixed 160 px box. All six texts were ineligible for `BoringLayout` under all three heuristics.

#### 1. Boundaries

| Module | Owns | Must not know |
|---|---|---|
| `producer-text-layoutlib` | Every name from `android.*`, `com.android.*` and layoutlib; the `TextEngine` seam and its value types; finding and unpacking the native runtime; starting the bridge; Compose's copied Android text rules | Compose UI, `core`'s document and messages, sessions, the device |
| `producer` | When a server text is measured, what request it becomes (from the `TextStyle`, the device's curve, density and language, and the constraints), which fonts a session uses, what the reader refuses | Any Android or layoutlib type. It names only the seam's types and one function, `startLayoutlibTextEngine` |
| `core`, `consumer`, `core-testing` | Unchanged | |

The document, the messages and the contract version (1) do not change. The device keeps drawing each text with `BasicText` in the box it was sent.

layoutlib stays an `implementation` dependency of `producer-text-layoutlib`, so it is not on `producer`'s compile classpath: the compiler stops `producer` from importing an Android class, and a source test checks it too (invariant 1).

#### 2. Interfaces and contracts

In `producer-text-layoutlib`, package `dev.tonholo.ssrcompose.producer.text.layoutlib`:

- `TextEngine`, `TextFont`, `TextRequest`, `TextMeasurement`, `TextOverflow` and `TextLineHeight` keep their shapes and become `public`, each marked `@InternalSsrComposeApi`, the one marker of [ADR 0014](../../docs/adr/0014-one-opt-in-marker-for-internal-api.md). The module gets `api(projects.core)` for the marker. Explicit API mode, which the publishing convention turns on, needs every public declaration to say `public`. `PublicSignatureMarkerTest` still passes: it fails only on a public signature that names a marked `core` type, and these types name none.
- `TextEngine` gains `fun intrinsics(request: TextRequest): TextIntrinsics`.
- New `public class TextIntrinsics(val minWidthPx: Int, val maxWidthPx: Int)`, marked the same way: Compose's ceiling of the paragraph's min and max intrinsic width. The rule is copied from Compose's `LayoutIntrinsics.android.kt` (ui-text-android, the version Compose Multiplatform 1.13.0 resolves to): the max is the boring width when the text is boring, else `Layout.getDesiredWidth`; the min is the widest segment between line break opportunities of `BreakIterator.getLineInstance(locale)`. The copied file keeps its licence header and adds a "Modified for ssr-compose" line, as the other copied files do.
- New `public fun TextEngine.minLinesHeightPx(request: TextRequest, minLines: Int): Int`, marked the same way, in a new file `ComposeMinLines.kt`: the height Compose gives `minLines` lines of the request's style, before any constraint caps it. The rule is copied from foundation's `MinLinesConstrainer.coerceMinLines` (`foundation`, `text/modifiers/MinLinesConstrainer.kt`, 1.13.0, the version Compose Multiplatform 1.13.0 resolves to): measure `"HHHHHHHHHH"` with `maxLines = 1`, then `"HHHHHHHHHH\nHHHHHHHHHH"` with `maxLines = 2`, both as `request.copy(text = ..., widthPx = Int.MAX_VALUE, maxLines = ..., overflow = TextOverflow.Clip)`, so with the request's font, size, line height and locale; then `(one + (two - one) * (minLines - 1))` in 32-bit floats, rounded with Compose's `fastRoundToInt` behaviour (the worker reads it in `ui-util` 1.13.0; if it is not `Math.round` on the JVM, which saturates at `Int.MAX_VALUE`, copy what it is), and raised to at least 0. It needs only `measure`, so it works on `FakeTextEngine` too. It throws `IllegalArgumentException` when `minLines` is below 1. The file keeps Compose's licence header and adds a "Modified for ssr-compose" line.
- New `public fun startLayoutlibTextEngine(home: Path): TextEngine`, marked the same way. `LayoutlibTextEngine` stays `internal`. It finds the runtime on the class path, unpacks it under `home` when it is not there yet, and starts the bridge, as ADR 0037 says. It throws `IllegalStateException` for each failure in "3. Data flow". Calling it again with the same `home` returns an engine on the bridge already started; `LayoutlibBridge.start` already refuses a second runtime folder.
- A build-generated resource `dev/tonholo/ssrcompose/producer/text/layoutlib/layoutlib.properties` with `version=` the catalog's `layoutlib` version, so the error text and the unpacked folder name come from the one version in the catalog.

In `producer`:

- `Producer { }` starts the engine after the Skiko check. Its KDoc becomes `@throws IllegalStateException if the Skiko runtime or the layoutlib text engine cannot start`. The internal overload used by tests also takes `startTextEngine: () -> TextEngine`.
- `internal class TextEngineRuntime(start: () -> TextEngine)` in `internal/runtime/`, shaped like `SkikoRuntime`: one process-wide instance holds a lazy `Result<TextEngine>`, so a failed start is thrown again for every later `Producer { }` and never retried, since layoutlib does not retry a failed start in the same process. Its default `start` is `startLayoutlibTextEngine(home = layoutlibHome())`, where `layoutlibHome()` reads the system property `ssrcompose.layoutlib.home` or falls back to `${user.home}/.ssr-compose/layoutlib`. This file is the only one in `producer` that names `startLayoutlibTextEngine` (invariant 2).
- `ProducerEnvironment` gains `val textLayout: ServerTextLayout`, with no default, so every test says which engine it uses. `TextEngineRuntime` builds the one `ServerTextLayout` of the process, the engine with its `EngineFonts`, once, right after the engine starts; tests build one per test class around a `FakeTextEngine`. It reaches `ScreenScene` through `ProducerSession`, `ScreenOpening` and `LiveScreen`, by constructor. No screen or session loads a font into the engine: a test opens several screens and finds the fake's `loadFont` called 4 times in all.
- `internal class EngineFonts` in `internal/text/`: the engine's `TextFont` for each font file, keyed by the identity every producer font carries (`sha256:` and its fingerprint, [ADR 0030](../../docs/adr/0030-one-font-resolver-per-font-bundle-version.md)). `fun fontFor(family: FontFamily?, weight: FontWeight, style: FontStyle): TextFont?` finds the font of `family` with exactly that weight and style and returns its `TextFont`, or null when the family is not one the fonts were built from, or has no such face. The identity is read from Compose's `PlatformFont.identity`; the worker checks in the Compose 1.13.0 sources that it is public, and if it is not, keys by the `Font` instances of `bundledRobotoFaces()`. L2b-3 builds one `EngineFonts` for the process, from the four bundled Roboto faces in `RobotoFace` order, when the engine starts. T128 adds one per font bundle version, loaded in the same order as that version's resolver. Each file's `TextFont` can be shared by every version: the engine's typeface falls back only to the runtime's own system fonts (`Typeface.CustomFallbackBuilder`, read, not run), never to another loaded font, so the reason ADR 0030 gives for separate resolvers does not apply to the engine. Invariant 9's test proves it.
- `ScaledTextScene` gains `val locale: Locale`. `ScreenOpening` builds it with `Locale.forLanguageTag(device.language)`. The language is untrusted input, already capped at 35 characters by `DeviceContext.isWithinBounds`; `forLanguageTag` never throws and gives `Locale.ROOT` for a tag it cannot read, which the engine then lays out with.
- `internal class ServerTextLayout(engine: TextEngine, fonts: EngineFonts)` in `internal/text/`, provided to the screen by `ScreenScene` through `internal val LocalServerTextLayout`, beside `LocalScaledTextScene`. It turns one text into a `TextRequest`:
  - `sizePx` is `density * curve.spToDp(sizeSp)`, with `sizeSp` from the style or 14 sp when unspecified.
  - For a line height in sp: `px` is `density * curve.spToDp(lineHeightSp)`, `sizePxAsSp` is `curve.dpToSp(sizePx / density)` in 32-bit floats, and `fontScale` is the scene's. `FontScaleCurve.dpToSp` is a new internal extension in `producer`, the inverse interpolation of Compose's `FontScaleConverterTable.convertDpToSp`; `core`'s public API does not change.
  - `widthPx` is the max width when the text wraps or ellipsizes (`softWrap`, or `overflow` `Ellipsis`) and the width is bounded, else `Constraints.Infinity`. The engine already lays out at the smaller of that and the text's desired width, and the policy constrains the result, which gives the width of Compose's `finalMaxWidth` (foundation `LayoutUtils.kt`) for every min width: the max width when min and max are equal, the min width when the text is narrower, the text's own width in between. So one engine call measures a text; the intrinsic query is used only for intrinsic measurements.
  - `locale` from the scene and layout direction for paragraph direction; `maxLines` (using `finalMaxLines`: 1 when `softWrap` is false and `overflow` is `Ellipsis`, else `maxLines`); `overflow` `Clip` or `Ellipsis`, and `Clip` for any other overflow, which the reader refuses.
- `ScaledTextMark` gains what the reader read from `TextLayoutInput`: the server's `style` (including what the check needs for `textDirection`, `lineHeightStyle`, `lineBreak` and `hyphens`), `maxLines`, `overflow`, `softWrap` and `hasSeveralStyles`. It does not carry `minLines`: the reader has no use for it, since `minLines` changes only the box, which the reader reads from the node, and the device draws the text at the top of that box as `BasicText` with `minLines` does. The reader reads these from the mark and no longer calls `GetTextLayoutResult`; `NotSendableReason.NoTextLayout` goes, and a text with text semantics but no mark is refused as `UnscaledText`.
- `ScaledBasicText`, inside a producer screen and with no `autoSize` and no `onTextLayout`, no longer calls `BasicText`. It emits one leaf `Layout` with the text semantics `BasicText` sets (`text`) and the mark, draws nothing, and measures with a remembered `ServerTextMeasurePolicy`:
  - `measure` sends the request to `ServerTextLayout`, keeps the last request and its `TextMeasurement` so the same request is not measured twice, and returns `constraints.constrain(IntSize(widthPx, heightPx))` with `FirstBaseline` and `LastBaseline` from the measurement. For `Ellipsis` when `measurement.heightPx > constraints.maxHeight` and `finalMaxLines > 1`, it counts the lines whose bottom is at or below `constraints.maxHeight` and, if that differs, measures again with `maxLines = max(count, 1)`, keeping the second measurement for the box and the mark's `maxLines`. When `EngineFonts` has no font for the style, it returns `constraints.constrain(IntSize.Zero)`, and the reader refuses the text with the reason it gives today.
  - `minIntrinsicWidth` and `maxIntrinsicWidth` come from `TextEngine.intrinsics`, kept per request; `minIntrinsicHeight` and `maxIntrinsicHeight` for a width are the height measured at that width, raised to the `minLines` height when `minLines` is above 1, as Compose's `ParagraphLayoutCache.intrinsicHeight` does.
  - `minLines` above 1, copied from `ParagraphLayoutCache.layoutWithConstraints`: before it builds the request, the policy replaces the incoming constraints with `Constraints(minWidth = c.minWidth, maxWidth = c.maxWidth, minHeight = minLinesHeightPx(request, minLines).coerceAtMost(c.maxHeight), maxHeight = c.maxHeight)`, and measures and constrains with those. The incoming `minHeight` is dropped, as Compose drops it; a parent that asked for more height then centres the smaller node, as it does on the device. The policy keeps the last `minLines` height with the request it came from, with the text and the width left out, so a text that changes and keeps its style costs no extra engine call. Baselines and line data stay the text's own. With `minLines` 1 the constraints pass unchanged.
  - Before it measures, `ScaledBasicText` checks `minLines` and `maxLines` as `BasicText`'s `validateMinMaxLines` does, with the same messages: both above 0, and `minLines` not above `maxLines`, else `IllegalArgumentException`. `BasicText` threw that before L2b-3, and server code keeps getting it.
  - `onTextLayout`: refused for now ([ADR 0038](../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md)), built in slice G. A server-screen `ScaledBasicText` with `onTextLayout` and no `autoSize` stays on `BasicText` and adds `textLayoutCallbackMark` to its semantics, without writing `scaledTextMark`. The reader refuses the screen with `NotSendableReason.TextLayoutCallback` before the `UnscaledText` check. The callback still fires with Skia's result.
  - Outside a producer screen, or with `autoSize`, `ScaledBasicText` stays `BasicText`, as today.

Every parameter and query of `ScaledBasicText` under L2b-3:

| Input | Under L2b-3 |
|---|---|
| A `String`, or an `AnnotatedString` with no span styles, paragraph styles or inline content | Measured by the engine |
| An `AnnotatedString` with styles or inline content | Refused as `SeveralStyles`, as today; measured as its plain text so layout goes on |
| Font size in sp, or unspecified (14 sp) | Measured with the device's curve |
| Font size or line height in em | Refused, as today |
| Line height in sp | Measured with the copied line height rule (L2b-2) |
| The bundled Roboto, in a weight and style it has a file for | Measured |
| No family, `FontFamily.Default`, another family, a missing face | Refused, as today; laid out as 0 by 0 |
| `maxLines` | Measured |
| `overflow` `Clip` or `Ellipsis` | Measured |
| Any other overflow | Refused as `UnsupportedTextStyle`, as today; measured as `Clip` |
| `softWrap = false` | Refused, as today; measured at an unbounded width |
| `minLines` above 1 | Measured: the box is at least Compose's `minLines` height, from `TextEngine.minLinesHeightPx`; the document does not change |
| `minLines` below 1, or above `maxLines` | `IllegalArgumentException`, as `BasicText` throws |
| `onTextLayout` not null | Stays on `BasicText` with `textLayoutCallbackMark`; the reader refuses the screen as `TextLayoutCallback` before `UnscaledText` ([ADR 0038](../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md)). The callback still fires with Skia's result. With `autoSize` too, keeps `UnscaledText` |
| `autoSize` | `BasicText`, refused as `UnscaledText`, as today |
| `color` (`ColorProducer`) | The reader reads it through a separate semantics property under its snapshot observer for #242's invariant 2 |
| Letter spacing, decoration, brush, shadow, baseline shift, indent, background, transform, outline | Refused, as today; measured without them |
| `textDirection`, `lineHeightStyle`, `lineBreak`, `hyphens` | Refused as `UnsupportedTextStyle` when set away from Compose's default (finding 2) |
| `TextStyle.localeList` | Not used: measured in the device's language, which the device also draws with; whether to refuse it belongs to #224 |
| Empty text | Measured: one line, as Compose lays it out |
| Min and max intrinsic width | From `TextEngine.intrinsics` |
| Min and max intrinsic height | The height measured at the given width, raised to the `minLines` height |
| Right-to-left text or layout | Measured with `TextDirectionHeuristics.LTR` or `RTL` from the layout direction (finding 4, before slice E after probing what it changes); no recording covers it (risks) |

S4 in "Waking and fonts for live sessions" (`ScaledBasicText` for a `String` through the `AnnotatedString` node) is replaced by this: neither node lays out server text in a producer screen any more.

#### 3. Data flow

1. `Producer { }` checks Skiko, then asks `TextEngineRuntime` for the engine. The first call in the process finds the runtime jar, unpacks it if needed, starts the bridge and loads the four Roboto files into `EngineFonts`. A failure throws `IllegalStateException` from `Producer { }`, and every later call throws the same failure without trying again.
2. A session opens a screen. `ScreenScene` provides `LocalScaledTextScene` (curve, font scale, locale), `LocalServerTextLayout` and the font resolver, as today.
3. Composition: `ScaledBasicText` writes the mark and emits its `Layout`.
4. Layout, on the scene thread under the scene lock: the policy builds the request and calls the engine, unless the request equals the last one. A changed curve, font scale, text or style recomposes the node and changes the request.
5. The reader reads the box from the node's coordinates and the text's inputs from the mark, and sends the document as today.

Failures:

| Failure | Where it shows |
|---|---|
| Host not in `layoutlib-hosts.properties` | `Producer { }`: "layoutlib has no runtime for <os> <arch>; the producer runs on Linux x86-64 and macOS arm64" |
| No runtime jar on the class path | `Producer { }`: "Add com.android.tools.layoutlib:layoutlib-runtime:<version>:<classifier> to the runtime classpath" |
| `home` cannot be created or written | `Producer { }`: names the folder and `ssrcompose.layoutlib.home` |
| A jar entry would land outside the unpack folder | `Producer { }`: names the entry |
| `Bridge.init` fails | `Producer { }`: today's `LayoutlibBridge.startFailure` message, with layoutlib's first error |
| A bundled Roboto file does not load | `Producer { }` |
| The engine throws while measuring | The frame throws, and the screen fails through the path that keeps the session alive (a929b597) |

#### 4. Constraints and numbers

- Scale: SC-011's 10,000 sessions on the reference laptop, at most about 2.8 MB per live 50-row session ("First slices of L2b").
- Once per process: layoutlib's text classes, at most about 0.4 GB (measured with the whole bridge, so an upper bound); about 100 MB more jars (layoutlib 63 MB, resources 36 MB) plus the server's runtime jar (82 MB for Linux, 80 MB for macOS arm64); the unpacked runtime on disk, about 148 MB for macOS arm64 (from the jar's listing). The four Roboto files sit in direct buffers once.
- Per live session: one kept request and measurement per text node, estimated at 0.2 to 0.3 KB, so about 25 KB for the 100 texts of a 50-row screen and about 250 MB at 10,000 sessions, about 1% of the budget. Not measured. In return the scene no longer builds a Skia paragraph for server text, which should cut part of C1's 2.3 MB of native memory per scene; not measured either. T129 measures both.
- Time: P36's 0.12 to 0.19 ms median per new text (0.38 to 0.51 ms at p90, on the Mac) puts 12 to 19 ms of engine time on the scene thread for a new 50-row screen of 100 texts, less the Skia paragraph layout it replaces (C1 built a whole new screen in 7.9 ms on the laptop). The net cost is unproven; T129 settles it on the laptop. An update measures only the texts whose request changed.
- If T129 shows the scene thread cannot keep up, the first lever is a process-wide, bounded cache from `TextRequest` to `TextMeasurement` on the scene thread, since sessions of one screen share most texts. It is not part of L2b-3.
- Threads: every measure runs on the one scene thread ([ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)). The engine is safe from several threads and takes no bridge lock (L2b-1's 8-thread test), so the one engine serves every `Producer` in the process. #256 is not touched: server code that measures with `TextMeasurer` still uses Skia, and the reader never sends that.
- Start time: the bridge's text-only start is not measured; L2b-4 logs it on Linux. The first start on a machine also unpacks the runtime.
- Tests: `producer`'s test task does not copy `forkEvery = 1`. `producer-text-layoutlib` needs it for its own tests of a failed start and of the log, which need a fresh process each (38cff07c); `producer`'s tests share one started engine per test JVM.

#### 5. Invariants

| # | Invariant | Check |
|---|---|---|
| 1 | No file in `producer/src/main` imports `android.` or `com.android.` | The compiler (layoutlib is not on `producer`'s compile classpath) and a source test in `producer` |
| 2 | Only `internal/runtime/TextEngineRuntime.kt` names `startLayoutlibTextEngine` | Source test |
| 3 | No sendable text is sized by Skia | A test with `FakeTextEngine`, which answers 123 by 45 px for every request, reads a screen of several texts and finds every text node at the fake's size |
| 4 | The title "Sample home" is one line at 24 sp and density 1.5 | The regression test below |
| 5 | A producer that cannot start its engine fails at creation, and a second creation throws the same failure without starting again | `ProducerStartupTest`, with an injected start that counts its calls |
| 6 | The document and the contract version do not change | The existing codec and contract tests |
| 7 | The replay passes for the pinned layoutlib | `producer-text-layoutlib`'s tests in `./gradlew build` on Linux CI |
| 8 | Every published archive carries the root `LICENSE` and `NOTICE` | `verifyMavenPublications` |
| 9 | A font loaded for another session does not change a text's measure | Measure a text with a code point Roboto lacks, load Open Sans, measure again: equal |
| 10 | A failed engine start in `Producer { }` leaves no half-unpacked runtime that a later process would use | Unpacker test: a folder without its `.complete` marker is never used |

The regression test, `SampleHomeTitleTest` in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/scene/`, runs in `./gradlew :producer:test` with the real `LayoutlibTextEngine`, on the Mac and on Linux CI:

- Name: `given the sample home title at 24 sp on the tablet, when the screen is read, then the title is one line 222 px wide`.
- Arrange: the sample home's column (16 dp padding, 12 dp spacing) holding `ScaledBasicText(text = "Sample home", style = TextStyle(fontFamily = bundledRobotoFamily(), fontSize = 24.sp))`, in the SM-P615's portrait viewport (1200 by 2000 px) at density 1.5, font scale 1, with a straight curve.
- Assert: the title's node is 148 dp wide and 28 dp high (222 by 42 px at density 1.5, P58's one-line box).
- Break: lay the text out with `BasicText` again and the node is 221 px wide and the test fails.

#### 6. Risks and edge cases

- Class path conflicts. The layoutlib jar carries `android.icu` (5,988 classes), `com.android` (4,745) and `com.google` (311) classes. A server with its own copies of some `com.google` classes could clash. L2b-4 builds the sample server (Ktor, Netty) with it; slice C lists the `com/google` packages in the jar for the docs.
- Hosts. Only Linux x86-64 and macOS arm64 have a runtime in the host table, so an Intel Mac, Windows or Linux arm64 cannot create a producer. Adding a host needs its runtime classifier and a replay run on that host.
- Shaded server jars. The runtime's `build.prop` and `data/` merge into the server's jar; the lookup still finds them through the class loader, but another library's `build.prop` at the jar's root would clash. Documented.
- Right-to-left (finding 4). Compose's `TextDirection.Unspecified` resolves to fixed `Ltr` or `Rtl` from the layout direction, not `FIRSTSTRONG_LTR`. They agree when the first strong letter is left-to-right, and differ when a text in a left-to-right layout starts with an Arabic or Hebrew letter: the device lays it out as left-to-right, while the engine's `FIRSTSTRONG_LTR` lays it out as right-to-left. `TextRequest` carries the layout direction and the engine uses `TextDirectionHeuristics.LTR` or `RTL` in both `StaticLayout` and `BoringLayout.isBoring` (before slice E, after probing Arabic and Hebrew words at 36 px); no recording covers right-to-left text yet, and a recording follows L2b-3.
- Ellipsis in a box too low for all lines (finding 1). When overflow is `Ellipsis`, `measurement.heightPx > constraints.maxHeight` and `maxLines > 1`, Android re-measures with `maxLines` lowered to the number of lines whose bottom fits (at least 1). `TextRequest` has no height, so slice E's policy copies this rule and uses `finalMaxLines` for the engine request.
- Four dropped style fields (finding 2). The reader never reads `textDirection`, `lineHeightStyle`, `lineBreak` or `hyphens` today, so the device uses Compose's defaults (`Unspecified` resolved to layout direction, `LineHeightStyle.Default`, `LineBreak.Simple`, `Hyphens.None`). Slice D refuses a text whose style sets any of the four away from Compose's default as `UnsupportedTextStyle` (PR #397).
- Copied rules from Compose 1.12.1 (finding 3). The engine's copied rules (`ComposeLines.kt`, `ComposeLineEnd.kt`, `ComposeLineHeight.kt`) should be diffed against Compose 1.13.0; `lineEndToVisibleEnd` matches, and Android 1.13.0's single-line line height shortcut does not apply because the consumer always passes `softWrap = true`.
- Line break style (finding 5). The device sets `LINE_BREAK_STYLE_NORMAL` and `LINE_BREAK_WORD_STYLE_NONE`, while the engine sets neither. The Latin replay passes; Japanese and Chinese text may differ (unproven).
- Intrinsic widths. The copied rule is Compose's, but no recording holds intrinsic widths, so equality with the device is unproven. Slice B tests the rule's behaviour; a recording follows.
- `minLines`. No recording draws a text with `minLines`, and the recorder of the 360 cases was never committed (`text-recordings/README.md`). The rule only adds line heights of the text's own style, and P60 shows that on all nine recordings each line of a style adds the same height. So slice B's replay checks the rule against device numbers already recorded: for every row, `minLinesHeightPx(row's request, minLines = row's line count)` equals the row's recorded height. That test will check that the height the rule gives for n lines is the height the device gives n real lines; P60 compared only recorded numbers, and the engine side has not run. What stays unproven is that the device's `BasicText` with `minLines` uses that rule, which is read from Compose's source, not run. A direct recording follows L2b-3, as for intrinsic widths and right-to-left: a recorder test committed in `contract-tests` that draws `BasicText` with `minLines`, 72 rows (Roboto and Open Sans, 12, 16 and 24 sp, font scale 1, 1.04 and 1.3, no line height or 1.5 times the size, `minLines` 2 and 5, on "Hello world" in a 200 dp box), recorded on the SM-P615 tablet, the device of the regression test. It blocks neither slice D, where `BasicText` still measures and honours `minLines`, nor slice E.
- Rounding. The document carries dp, the px box over the density; the device rounds with `Dp.roundToPx()`. 222 / 1.5 = 148 dp gives 222 px again.
- `--enable-native-access`. On JDK 24 and later, layoutlib's native calls print a warning without `--enable-native-access=ALL-UNNAMED`; a later JDK may refuse them. The docs and the sample server add the flag.
- Google's repository. Every server build needs `google()` (P59). The Kotlin toolchain needs it listed too; unproven until T101 and T102.
- Pre-existing Skia numbers in tests. Tests that pin Skia's pixels change to Android's: `ScaledBasicTextSizeTest` (59 and 77 px from ADR 0023's Skia probes; the "no producer screen" case stays Skia, since it is `BasicText`), `ScaledBasicTextLineHeightTest`, `DefaultTextSizeTest`, `BundledRobotoInSceneTest`, `testing/TextProbes.kt`, `testing/TextWidths.kt`, `ExampleOneReaderTest` and `contract-tests`' `FirstScreenContractTest`, and any other the first run of slice E finds. A new expected value comes from a device recording where one has the case, otherwise the test asserts the behaviour (for example one line, or the same height as one line of the same style) rather than a copied number.

#### Principles and security

- Principle I holds: the producer still composes, measures and arranges every screen and sends a positioned document; the device draws each text in its box and reports no text size.
- Principle III changes only by the amendment below, and slices C to E wait for it.
- Principle VIII: no public API of `producer` changes. The seam is public in `producer-text-layoutlib` only for `producer`, behind ADR 0014's marker. The runtime folder is a system property, as Skiko's is, not a builder option.
- Security: the producer loads native libraries from the unpacked folder, so whoever can write to `ssrcompose.layoutlib.home` can run code in the producer. The default sits in the server user's home; the docs say to keep the folder writable only by that user. Unpacking refuses an entry that would leave its folder. The device's `language` is untrusted and only becomes a `Locale` through `Locale.forLanguageTag`.

#### onTextLayout

The owner decided that server-screen `ScaledBasicText` must support `onTextLayout`. The callback's type is fixed: `(TextLayoutResult) -> Unit`, from `BasicText`'s signature, which the compiler plugin keeps when it rewrites the call, and server lambdas call `TextLayoutResult`'s members. Read in the Compose 1.13.0 sources (`ui-text-desktop`, `ui-skiko-desktop`, `ui-desktop`), not run:

- `TextLayoutResult` is a final class with a public constructor `(layoutInput, multiParagraph, size)`. Every member about lines, offsets and baselines reads `multiParagraph`; `didOverflowHeight` is `multiParagraph.didExceedMaxLines || size.height < multiParagraph.height`.
- `MultiParagraph` is final and builds its paragraphs only from a `MultiParagraphIntrinsics`, which builds each `ParagraphIntrinsics`, and then each `Paragraph`, through `PlatformTextRegistry.requireCurrent()`.
- `PlatformTextRegistry` (`@InternalComposeUiApi`) holds one implementation for the whole process and refuses a second, different one. Compose's scene start-up registers `SkikoText`, an `internal object` of `ui-skiko`, through `registerSkikoComposeImplementation()` (called in the companion `init` of `SkikoSceneHost`, `SkikoSceneHost.kt` line 134, on the producer's path; and in Compose's `ImageComposeScene` constructor, `application`, `ComposeContainer` and `runComposeUiTest`). `PlatformParagraph` (`@InternalComposeUiApi`) is an interface another module can implement.

So no public API builds a `TextLayoutResult` that answers with the engine's numbers, or one whose other members fail loudly. Every way left bends an owner rule.

What the engine can vouch for, whatever the choice:

| `TextLayoutResult` member | From the engine |
|---|---|
| `size`, `lineCount`, `getLineEnd(i, visibleEnd = true)`, `getLineRight`, `getLineBottom`, `isLineEllipsized` (only the last line ellipsizes), `firstBaseline`, `lastBaseline` | Exact, from today's `TextMeasurement`, and proven by the replay |
| `getLineStart`, `getLineEnd(i, visibleEnd = false)`, `getLineTop`, `getLineLeft`, `getLineBaseline`, `getLineForOffset`, `getLineForVerticalPosition`, `didOverflowWidth`, `didOverflowHeight`, `hasVisualOverflow` | Exact once `TextMeasurement` also carries line starts, ends, tops, lefts and baselines from the same layout; not recorded, so not proven |
| `layoutInput`, `placeholderRects` (empty: inline content is refused) | Exact: they are the inputs |
| `getHorizontalPosition`, `getOffsetForPosition`, `getBoundingBox`, `getCursorRect`, `getWordBoundary`, `getParagraphDirection`, `getBidiRunDirection`, `getPathForRange`, and `multiParagraph` used directly (including `paint`) | Not from a `TextMeasurement`; under the fail-loudly rule each throws `UnsupportedOperationException` naming the member |

When it fires, whatever the choice: on the scene thread inside `measure`, once for each new kept measurement (a new request, or constraints that change the box), never twice for the same one, as Compose calls it for each new layout. A state it writes wakes the screen under [ADR 0028](../../docs/adr/0028-live-session-wakes-on-its-own-scene-invalidations.md).

Final decision (2026-12-08): the owner ruled "No reflection at all", rejecting the reflection wrapper, and accepted [ADR 0038](../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md) to refuse `onTextLayout` for now (slice G). Probes S1 to S5 showed that a reflection-free swap of `PlatformTextRegistry` works and is cheap (167 ns median), with 0 wrong numbers, but because `PlatformTextRegistry` cannot be swapped atomically, foreign text builds failed at 1 in 13,500 to 21,000 on a loaded machine (S5) and 56% to 70% of foreign `ImageComposeScene` creations failed while swaps ran without pause (S4b). The swap design and probes S1 to S5 stay on file, and two feature requests to JetBrains are drafted for the owner to file (paragraphs without the global registry, and an atomic replace on `PlatformTextRegistry`).

#### 7. Rejected alternatives

- Keep `BasicText` and wrap it in a `Layout` that forces the engine's size. Skia would still lay every text out, costing time and native memory per scene; `onTextLayout` would get Skia's lines; and the child's Skia baselines would merge with the engine's.
- Put `TextEngine` in `producer` and find the implementation with `ServiceLoader`. It avoids a public seam, but it is a service locator, and a missing jar would show up at the first text, not at creation.
- The other choices about the runtime are in ADR 0037.

#### 8. Slices

Each slice is tests first with given, when, then names, one mechanism, compile and detekt on every commit, and under 1,200 changed lines. Sizes from the engineering-manager's table.

Before the amendment. These change only `producer-text-layoutlib`, which stays unpublished, and the sample server, which is not shipped, as L2b-1 and L2b-2 did. The owner approved merging A, B and B2 before the amendment.

- A, medium, about 600 lines. The public seam and the runtime from the class path in `producer-text-layoutlib`: the seam's types become `public` with `@InternalSsrComposeApi` and the module gets `api(projects.core)` (a public function cannot return an internal type, and L2b-4 calls the seam from another build); `startLayoutlibTextEngine(home)`, the lookup, the unpacker, the generated `layoutlib.properties`, the failure messages. The module is still not published. Tests: given the runtime jar on the class path and an empty home, when started, then it measures a tablet row; given two unpackers into one home at once, then one folder is used and both succeed (the unpacker is tested with a small jar the test writes, without the bridge); given no runtime on the class path, then the message names the coordinate; given a home that cannot be written, then the message names the folder and the property; given an entry with `../`, then it is refused; given a folder with no `.complete` marker, then it is not used. Build: the test class path gets the host's runtime jar, and `testEngine()` moves to the new function; `forkEvery = 1` stays.
- B, medium, about 350 lines. `TextEngine.intrinsics` and `TextIntrinsics`, with the copied rule, its header and a `NOTICE` line. Tests: for every tablet row, the max intrinsic width equals the box width laid out at an unbounded width; the min intrinsic width of "Sample home" is below its max and at least the box width of "Sample" laid out alone; laid out at its min intrinsic width, no line of a row ends inside a word.
- B2, small, about 200 lines. `TextEngine.minLinesHeightPx` in `ComposeMinLines.kt`, with its header. Tests: given every row of every recording, when `minLinesHeightPx` is asked for the row's line count, then it equals the row's recorded height (P60); given `minLines` 1, then it equals the one-line height of "HHHHHHHHHH"; given `minLines` `Int.MAX_VALUE`, then it is `Int.MAX_VALUE` and does not overflow; given `minLines` 0, then `IllegalArgumentException`.
- L2b-4, small, its own item and a merge gate. Needs A. `samples/server` starts the engine with `startLayoutlibTextEngine` from its class path on Linux in CI's `samples` job, built without the Android Gradle plugin, logs the start time, and a test asserts that "Sample home" at 36 px is 222 px wide. The sample opts in with a local `@OptIn(InternalSsrComposeApi::class)`, since ADR 0014 bars samples from opting in module-wide. ADR 0026 requires the Linux sample to start from published jars, so the L2b-4 sample test must resolve `producer-text-layoutlib` and its dependency metadata from a local publication before the gate passes; an included build alone does not satisfy it. Use `samples/toolchain-probe/publish-probe.init.gradle.kts` as the reference for local publication.

After the amendment:

- C, medium, about 700 lines. Publish and start. `producer-text-layoutlib` applies `ssrcompose.conventions.publishing`; the root `NOTICE` names each copied file in it (`LayoutlibBridge.kt` from Paparazzi; the Compose rules in `ComposeLineHeight.kt`, `ComposeLineEnd.kt`, `ComposeLines.kt`, `LineHeightStyleSpan.kt` and slices B and B2's two files); `layoutlib-resources` is dropped if the module's tests pass without it, else kept. `producer` gets `implementation(projects.producerTextLayoutlib)`; `Producer { }` starts the engine; `ProducerEnvironment.textLayout`; the build changes below. Tests first: invariants 1, 2 and 5. No text is measured differently yet.
- D, implemented. The reader reads text inputs from `ScaledTextMark` and size from the node. It refuses unmarked text as `UnscaledText` and removes `NoTextLayout`. `BasicText` still measures and handles `minLines` and `onTextLayout`. Tests cover unmarked text, a one-line text with a three-line box, and the producer source boundary for `GetTextLayoutResult`. A separate commit in D adds the four paragraph style refusals from finding 2.
- Before slice E, implemented. `TextRequest` carries the layout direction and the engine uses fixed LTR or RTL in `StaticLayout` and `BoringLayout.isBoring` (finding 4, P64).
- E, implemented. The measure policy: `EngineFonts`, `ServerTextLayout`, `FontScaleCurve.dpToSp`, the width rule, `ScaledTextScene.locale`, `ScaledBasicText`'s `Layout` with its intrinsics, `minLines`, `finalMaxLines` for the engine request, and Android's ellipsis rule for a box too low for all lines (re-measure with `maxLines = max(count, 1)` when `Ellipsis` overflows `maxHeight` and `finalMaxLines > 1`). `TextRequest.layoutDirection` has no `Ltr` default and every caller passes it explicitly. Tests cover the regression test (`SampleHomeTitleTest`), invariants 3 and 9, `IntrinsicSize.Min`, curve change, RTL `LayoutDirection`, ellipsis re-measure, `minLines`, and the Skia-pinned tests moved to Android's values and behaviour assertions (while `onTextLayout` and plain `BasicText` stay on `BasicText` and Skia until slice G).
- G, implemented ([ADR 0038](../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md)). A text with `onTextLayout` and no `autoSize` stays on `BasicText` and adds `textLayoutCallbackMark` (without `scaledTextMark`); the reader refuses it with internal `NotSendableReason.TextLayoutCallback` before the `UnscaledText` check; a text with both `autoSize` and `onTextLayout` keeps `UnscaledText`. Tests first with the real engine:
  - Given "Sample home" in Roboto at 24 sp, density 1.5, with `onTextLayout`, in a 221 px and in a 222 px screen, when each screen is read, then it is not sendable with reason `TextLayoutCallback`, the callback fired once per layout, and its result equals a Skia reference taken in the same run.
  - Given the same text without the callback at 222 px, then it is sent, 222 by 42 px, one line (`SampleHomeTitleTest`).
  - Given a text with `autoSize` and `onTextLayout`, then the reason is `UnscaledText`.
  - Given a text with `onTextLayout` outside a producer screen, then it is plain `BasicText` with no mark.

Then L2b-5 and T129.

Build changes for the worker (no build edit was made in this design):

- `producer-text-layoutlib/build.gradle.kts`: the publishing convention (slice C); `api(projects.core)` (slice A); the generated `layoutlib.properties` from `libs.versions.layoutlib` (slice A); `testRuntimeOnly(variantOf(libs.layoutlib.runtime) { classifier(<host>) })` (slice A).
- `producer/build.gradle.kts`: `implementation(projects.producerTextLayoutlib)`; `testRuntimeOnly` of the runtime for `mac-arm` and `linux`, as for Skiko; `jvmArgs("--enable-native-access=ALL-UNNAMED")` and `systemProperty("ssrcompose.layoutlib.home", <build folder>)` on every `Test` task, including the two that run alone and `scaleTest`.
- `contract-tests/build.gradle.kts`: `jvmTest` carries `producer`, so it gets the same runtime jars, flag and property. `androidHostTest` also carries `producer`, for `PublicSignatureMarkerTest`, which loads every class under `dev.tonholo.ssrcompose.producer` without initializing it, so it now also loads `producer-text-layoutlib`'s classes. That source set excludes `layoutlib` and `layoutlib-resources`, so its Android classes come from the host test. It keeps `layoutlib-api` because the scanner needs `ILayoutLog` to load the adapter classes and the API jar contains no `android.*` classes. The seam names no marked `core` type. `androidDeviceTest` does not carry `producer` and does not change.
- `samples/server/build.gradle.kts`: `runtimeOnly` of the `linux` and `mac-arm` runtime jars, `applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")`, and the flag on its tests. Its `settings.gradle.kts` already lists `google()`.
- `.github/workflows/pull_request.yml`: nothing new; the `build` and `samples` jobs already run on Ubuntu, and the first run unpacks the runtime into the build folder.
- Root `NOTICE`: the lines named in slice C. `verifyMavenPublications` compares it byte for byte with each archive, so it changes in the same commit as the publishing.
- Docs: the producer's setup says to add `google()`, the runtime jar for the server's OS and the JVM flag.

#### 9. Validation checklist

1. `producer` imports no Android or layoutlib type, and only `TextEngineRuntime.kt` names `startLayoutlibTextEngine` (invariants 1 and 2).
2. `Producer { }` fails with `IllegalStateException` when the engine cannot start, and never retries (invariant 5).
3. The runtime is found on the class path and unpacked under `ssrcompose.layoutlib.home` or `~/.ssr-compose/layoutlib`, atomically, with the `.complete` marker and the `../` guard (ADR 0037).
4. Every row of the table in "2. Interfaces and contracts" behaves as it says.
5. No sendable text is sized by Skia (invariant 3), and `ScaledBasicText` calls `BasicText` only outside a producer screen, with `autoSize`, or with `onTextLayout` (refused as `TextLayoutCallback`, or `UnscaledText` when combined with `autoSize`).
6. The regression test exists, runs with the real engine and passes on Linux CI.
7. Intrinsic widths come from `TextEngine.intrinsics`, and `minLines` above 1 raises the box and the intrinsic height to `TextEngine.minLinesHeightPx`, capped by the max height only in `measure`.
8. `EngineFonts` keys by font identity, is built once per process with the engine, and invariant 9's test passes.
9. `producer-text-layoutlib` is published as `dev.tonholo.ssrcompose:producer-text-layoutlib`, its archives carry `LICENSE` and `NOTICE`, and `NOTICE` names every copied file.
10. The document, the messages and the contract version are unchanged.
11. No slice that adds `producer`'s dependency or publishes the module merged before the amendment.
12. Under [ADR 0038](../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md), no file in `producer` names `PlatformText`, `PlatformTextRegistry`, `PlatformParagraph` or `SkikoText`, no main file in `producer` or `producer-text-layoutlib` uses reflection, `SkikoSceneHost` is unchanged, slice G refuses `onTextLayout` with `TextLayoutCallback` before `UnscaledText`, slice E applies Android's ellipsis rule and `finalMaxLines`, the reader refuses the four dropped style fields as `UnsupportedTextStyle`, and the engine takes its paragraph direction from the layout direction.

#### Merge gates

| Gate | State on 2026-12-19 |
|---|---|
| L2b-1 merged | Done |
| L2b-2 merged, replay passing on the pinned layoutlib | Done, and passing on 17.0.4 |
| L2b-4 passes | Done, #338 closed in PR #360 |
| Principle III amendment applied with the owner's go | Applied in constitution 1.4.0 on 2026-12-15 |
| Slices A, B and B2, before the amendment | Approved by the owner on 2026-12-08 |
| ADR 0037 accepted | Accepted by the owner on 2026-12-08 |
| Slices C to E | Implemented on main. The ellipsis line limit fix is PR #449, merged 2026-12-19 |
| `onTextLayout` option 1 and S1 to S5 probes | Done: P61, S1 to S5 recorded |
| ADR 0038 accepted | Done: accepted on 2026-12-08 |
| Slice G | Implemented on main (ADR 0038) |

The amendment, word for word from this file's proposal ("Text laid out by layoutlib (#194)"), for the owner's go after L2b-4 passes. In principle III, replacing "A document MUST be producible on a plain JVM with no Android classes, stubs or emulators":

"A document MUST be produced on a server JVM. The producer MAY run layoutlib, the Android rendering library Android Studio uses for previews, inside its own process, at one pinned version, only while tests that replay layouts recorded on real devices pass for that version. The producer MUST NOT need a real device, an emulator, an Android system image or an Android SDK installation."

And in "Technology and Platform Constraints", replacing "Producer library: runs on a plain JVM server. It MUST NOT need Android.":

"Producer library: runs on a JVM server. It MUST NOT need a device, an emulator or an Android SDK installation; it may embed layoutlib as principle III allows."

The governance rules make this a MINOR change, since it widens a principle: version 1.3.0 becomes 1.4.0, with "Last Amended" set to the day it is applied and a short reason. The owner's agreement recorded in "An engine of our own on Compose foundation (#194)" quotes only the second and third sentences of the first replacement; the first sentence, "A document MUST be produced on a server JVM.", was proposed with them, so the owner's go should name the whole text.

#### Decisions by the owner (2026-12-08)

1. Principle III amendment: the owner approved the exact wording above, to be applied only once L2b-4 ([#338](https://github.com/dev-tonholo/ssr-compose/issues/338)) passes.
2. Slices A, B and B2: the owner approved merging slices A, B and B2 before the amendment (B keeps `TextEngine.intrinsics`; B2 adds `minLinesHeightPx` and its tests).
3. `minLines` above 1 and `onTextLayout`: the owner decided that server-screen `ScaledBasicText` must support `minLines` above 1 (`minLines` is designed above in slices B2 and E). For `onTextLayout`, probe option 1 first (engine paragraphs through a wrapping Compose text backend, which needs reflection into the internal `SkikoText`), and fall back to option 4 (refusing `onTextLayout`) if the probe fails; slice E still waits on the probe's result.
4. Hosts: the owner confirmed that the producer starts only on Linux x86-64 and macOS arm64.
5. [ADR 0037](../../docs/adr/0037-producer-unpacks-the-layoutlib-runtime-from-its-classpath.md): accepted by the owner on 2026-12-08.
6. `onTextLayout` refused for now (2026-12-08): the owner ruled "No reflection at all", rejecting the reflection wrapper, and accepted [ADR 0038](../../docs/adr/0038-server-text-refuses-ontextlayout-for-now.md) (slice G). A server-screen `ScaledBasicText` with `onTextLayout` and no `autoSize` stays on `BasicText`, carries `textLayoutCallbackMark`, and is refused by the reader with internal `NotSendableReason.TextLayoutCallback` before `UnscaledText`; the callback still fires with Skia's result, and the swap is not built. Reconsider as the project progresses (for example if JetBrains adds a public way to build paragraphs without `PlatformTextRegistry`).
7. Ellipsis in a box too low (2026-12-08): slice E copies Android's ellipsis rule for a box too low for all lines.
8. Four style fields refused (2026-12-08): the reader refuses `textDirection`, `lineHeightStyle`, `lineBreak` and `hyphens` when set away from Compose's default, as `UnsupportedTextStyle`.
9. Engine paragraph direction (2026-12-08): the engine takes its paragraph direction from the layout direction, after a probe of what it changes for Arabic and Hebrew text.
10. JetBrains feature requests (2026-12-08): two feature requests to JetBrains are drafted for the owner to file (not filed by the crew).

### Waking and fonts for live sessions (#241, #242)

The owner's go on 2026-11-27: design #241 and #242 together and evaluate one font resolver for all sessions. Decisions accepted by the owner on 2026-11-27: [ADR 0028](../../docs/adr/0028-live-session-wakes-on-its-own-scene-invalidations.md) for the wake rule and [ADR 0029](../../docs/adr/0029-one-font-resolver-keyed-by-file-fingerprint.md) for fonts. Probes P39 to P46 ran in a scratch copy of `feat/227/memory-scale-test` (7ac55b61), which holds #227 C1's layout-only scene and #246's scale test. Every number below is from this Mac (M3 Pro) unless it says laptop. Slices S1 to S3 of "8. Slices", the wake rule, and S5, the font resolvers, are built; S4 and S6 are not, so what follows about the `AnnotatedString` node is still design.

Later that day the S5 worker found that one resolver for all sessions lets a session measure with a font another one loaded, on Linux (P48), and the owner replaced ADR 0029 with [ADR 0030](../../docs/adr/0030-one-font-resolver-per-font-bundle-version.md): one resolver per font bundle version. The figures below for "one font resolver" shared one among all sessions, as sessions with no font bundle still do.

#### Why one change renders every session (#241)

Three steps, each read in the Compose 1.12.2 sources and confirmed by P39's counts, as `LiveScreen` was before slice S1:

1. Each `FrameRecomposer` registers its own trampoline dispatcher with `GlobalSnapshotManager`, which keys registrations by dispatcher, so every open scene has its own global write observer and apply pump. Any global write dispatches one pump task to every scene, and `WakingDispatcher` woke each session's loop for it, queued behind the pump task.
2. The first pump that runs applies the change on the scene thread. Every scene's `Recomposer` hears it: its apply observer (`Recomposer.kt` lines 1053 to 1069) keeps any changed state that any composition of the process has read, since `isReadIn(ReaderKind.Composition)` is a flag on the state, not per recomposer. Each recomposer counts it as pending work and queues its loop on its scene's frame queue, behind every wake already queued.
3. Each woken loop checked `hasPendingWork()` before its recomposer's loop ran. The recomposer's pending changes and its queued loop made it true, so the session rendered and read every text again. Then the recomposer's loop found no composition of its scene affected (`recordComposerModifications`, line 618) and asked for no frame.

P39, 20 sessions each showing its own state and a 21st that changes a state only it reads: 20 of 20 rendered one frame each. The terms true at those checks were the recomposer's pending work (21) and the frame queue (22); a frame request 0 times, layout 0. Opening 20 sessions cost 10.0 frames per session, N/2, because each new session's first composition is such a change for every session already open.

The 2026-11-21 measurement in "Constraints and non-functional requirements" ("one or two dispatches per idle scene, no render") wrote a state no composition read, so step 2 never happened and no session rendered (P39: 0 of 20). A `withMutableSnapshot` from a test body shows no fan-out either (P39: 0 of 20): it applies on the test thread, so each recomposer's loop is queued before the wakes and drains first. A test of #241 must use a plain write or an effect's write.

The reader then lays out every text again on each read: it needs only each text's `layoutInput`, and the only way to it, `GetTextLayoutResult`, builds a new `MultiParagraph` for a `String` text (`ParagraphLayoutCache.slowCreateTextLayoutResultOrNull`). P42: a read of the 50-row screen takes 1.22 ms and makes 100 `Paragraph`, 100 `ParagraphBuilder`, 300 `Paint` and 100 `Font` native objects, freed only when the JVM collects. With foundation's `AnnotatedString` node, whose action copies the layout it already has, a read takes 0.20 ms and makes none.

#### Why a screen misses a change it reads while placing (#242)

The scene passes `frameRecomposer::runOnComposeThread` as each window's snapshot observer executor (`CanvasLayersComposeScene.skiko.kt` line 123), which runs inline on the scene thread. A state read only while placing or in a layer is watched by that window's observer, not by the recomposer. When another screen's effect writes it in `Snapshot.withMutableSnapshot`, the write is in a child snapshot, so no global write observer fires; the apply runs inline on the scene thread, and the window asks its scene for a layout through `invokeInvalidationCallbacks`. Before slice S1 the host ignored that callback (`invalidateLayout` was not set, and `invalidateDraw` only set the redraw flag), so nothing woke the screen. A plain write reached it only through #241's fan-out. P39: 0 of 5 for a placement read and 0 of 5 for a layer read.

Two more misses of the same kind (P40), each 0 of 3 when another screen's effect writes in a mutable snapshot:

- A state read only in `Modifier.semantics { }`, such as the content description the reader sends. Its change reaches the scene host only through `SemanticsOwnerListener.onSemanticsChange` (`RootNodeOwner.skiko.kt` line 674), which the host ignored before slice S2, and it sets none of Compose's pending terms. A plain write showed it 2 of 3 times, only by the fan-out's timing. The reader's observer (S3) sees such a state too, but not on every read: inspecting a `Modifier.semantics` element runs its block (`SemanticsModifier.kt` lines 118 to 141), and the element keeps what it got (`ModifierNodeElement.kt`, `inspectorValues`). So only the first read to inspect an element watches the state, and the next read drops it. S2's signal is what covers the changes after that, and every change to a state that a custom `SemanticsModifierNode` reads, since inspection does not run its `applySemantics` (P50).
- A text color read through a `ColorProducer`. Only drawing and the reader read it, nothing draws, and before slice S3 nothing watched the reader. 0 of 3 for a plain write too, under the dispatch wake and under a rule of scene callbacks alone.

#### 1. Boundaries

- `SkikoSceneHost`, the compat seam: turns Compose's callbacks into one signal, `onInvalidated`, and owns the flags behind `hasPendingWork()`. It knows nothing of sessions, channels or the reader.
- `ScreenScene`: passes `onInvalidated` through and provides the session's font resolver around the screen.
- `LiveScreen`: owns the wake rule, the session's conflated wake channel and one `WatchedReads`, which keeps a `SnapshotStateObserver` around the reader. It knows no Compose internals. `WakingDispatcher` is gone.
- The reader: unchanged.
- `ScaledBasicText` for a `String`: lays out through foundation's `AnnotatedString` node, as foundation does itself whenever `onTextLayout` is set (`BasicText.kt` line 134).
- Fonts (`producer/internal/font`): the `FontFamily.Resolver`s, one per font bundle version and one shared by the sessions with no font bundle, each loading all its fonts when it is created ([ADR 0030](../../docs/adr/0030-one-font-resolver-per-font-bundle-version.md#decision)), and the rule that a font made from bytes takes its file's fingerprint as its identity.

#### 2. Interfaces and contracts

- `openSceneHost(setup, coroutineContext, onInvalidated: () -> Unit)`. `onInvalidated` is called on any thread, while the host opens and during any call to it, so it must not block. It is called after the state `hasPendingWork()` reports is set, and not for a write the scene never read. It can be called before `openSceneHost` returns: `onSemanticsChange` fires while `CanvasLayersComposeScene` is built, as its root node attaches (P50; the `openSceneHost` KDoc).
- `SceneHost.hasPendingWork()` is also true after a semantics change since the last frame.
- Nothing public changes: no API, message or file format. The contract stays version 1.

#### 3. Data flow: the wake rule

A session renders and reads only when one of these says its own screen changed:

1. its `FrameRecomposer`'s `invalidate`: a composition of this scene was invalidated, or one of its effects awaits a frame;
2. its scene's `invalidateLayout` or `invalidateDraw`: a measure, placement or layer read of this scene changed, or a window was added;
3. its semantics listener's `onSemanticsChange`, which also sets a `semanticsChangedSinceFrame` flag that the frame clears;
4. a change to a state its last read read, from the session's `WatchedReads`, which sets `haveChanged`.

Each signal sets its state first, then sends on the session's conflated channel. The loop renders, reads inside `WatchedReads`, sends the document if it differs, and waits. The wait first drops the signal left in the channel (`dropLeftoverSignal`). Then, if `haveChanged || hasPendingWork()`, it waits the frame pause; then it receives until that is true, checking first, so work that is still there after the pause renders with no new signal. A wake is never lost. A signal sets its state before it is sent, so when one is dropped, either that state is still set and the checks after the drop see it, or the frame, which clears the redraw and semantics flags before the read, has already handled it. Nothing is dropped between a check and a receive, and a send between them stays in the channel. A signal during a render is normal (the scene's draw flag never clears, so `invalidateDraw` fires at the end of every measure pass), and the drop saves the check it would cost. No test pins the drop, since without it no render changes: every producer test still passes (P50). An effect that throws closes the channel, and the flow fails with its error.

Compose's per-scene write observer and recomposer loop still run for every global write, as tasks on the scene thread, but they no longer wake or render a session.

#### 4. Constraints and numbers

| | dispatch wake | wake rule | plus `AnnotatedString` node | plus one font resolver |
|---|---|---|---|---|
| Unrelated sessions that render on one change (P39, P43) | 20 of 20; 301 frames with 300 open | 0 | 0 | 0 |
| Frames per session to open N sessions | N/2 (149.6 at 300) | 2.0 | 2.0 | 2.0 |
| Opening 300 sessions | 40.1 s | 5.8 s | 5.4 s | 5.4 s |
| Scene thread CPU per unrelated change, 100 full sessions (P41) | 105 ms | 9.5 ms; 4.7 ms with every source on | | |
| A read of the 50-row screen (P42) | 1.22 ms, 100 new paragraphs | same | 0.20 ms, none | same |
| Memory per live session, 300 sessions (P43) | 12,682 KB | 7,047 KB | 4,261 KB | 3,543 KB |
| Memory per live session on the laptop (P47) | 21,397 KB at 300 | 4,069, 3,869 and 3,716 KB at 300, 1,000 and 2,000 | 3,486 KB at 3,000 | 2,778 KB at 3,000 |

Scene thread CPU per unrelated change with small sessions (P41): 15.2 ms with the dispatch wake and 3.5 to 11.3 ms with the rule at 500, 9.8 to 9.9 ms at 2,000. Most of what is left is the changed session's own frame; the per-scene tasks did not grow it measurably up to 2,000, and it moved by about a factor of two between runs. Only the last column of the memory row repeated: 3,543 KB, and 3,576 KB in a second set of runs with every source on. The middle columns moved by 1 to 1.7 MB between the two sets (5,385 and 5,279 KB in the second, P43), so how the saving splits between the wake rule and the `AnnotatedString` node is not settled; the laptop package measures each step.

On the laptop the candidate measured 2,778 KB per live session at 3,000 sessions (heap 1,105, native 1,673; P47), 89 KB under the budget of 2,867 KB, and inside the 2,700 to 2,900 KB estimated from the Mac. Collecting while opening gave 2,737 KB, three more cycles of opening and closing 2,783 KB with no growth after the trim, and jemalloc 2,839 KB, so the default allocator is kept. The owner decided on 2026-11-27 that the budget counts memory in use after a collection, not headroom for the collector, so the candidate meets it; [T129](tasks.md) measures total memory at 10,000 sessions on the laptop, and the budget question comes back only if it runs out of room there. On the laptop most of the saving is the wake rule (21,397 to 4,069 KB at 300) and the font resolver (3,486 to 2,778 KB at 3,000, 708 KB; 736 KB for bare scenes, 3,315 to 2,579). The `AnnotatedString` node's share is not known: its step ran at 3,000 sessions, the rule alone ran only up to 2,000, and the rule alone still fell as sessions grew (4,069 KB at 300, 3,716 KB at 2,000). Telling it apart needs both measured at the same session count.

Those runs shared one resolver among all sessions and loaded no font up front. Sessions with no font bundle still share one, so 2,778 KB stays the estimate for them; whatever loading a Roboto face that no screen shows adds, once for that resolver, is not in it. With font bundles, each version with a resolver adds, once for the version and not per session, that resolver's Skia font collection, every face of the version and its own copy of the four Roboto faces. That cost is not measured, so no figure here covers sessions with a font bundle.

#### 5. Invariants, and the tests that hold them

1. A change that no composition, layout, semantics or read of a session depends on renders that session zero times. `LiveScreenWakeTest`, two screens on one test dispatcher: a plain write, and one screen's effect writing its own state. Red before the rule (1 frame), green with it (0), P44.
2. A change read only while placing, in a layer, in semantics, or by the reader (a `ColorProducer`), written by another screen's effect in `withMutableSnapshot`, reaches the screen with no other event. `LiveScreenWakeTest`: one test each for placing and for a layer, and two each for semantics and for a `ColorProducer`, the second with a plain write by the screen's own effect. The semantics tests read through a custom `SemanticsModifierNode`, which the reader's inspection does not run, so they fail without S2's signal. Before the rule the placement test showed no new frame; with it, x = 50 (P44).
3. The host's signal, in `SceneHostConformanceTest`: `onInvalidated` is called, with the work already pending, after a write read in composition, in measure, only while placing, only in a layer, only in semantics, and after one that adds a popup; and a host is not told of a plain write that only another host reads.
4. A read lays out nothing: no `Paragraph` is made while the reader reads (the existing `skiaClassesAllocatedBy` helper).
5. Two font files with the same family, weight and style measure with their own bytes through one resolver (P46: 1,075 and 1,093 px), and a popup's text uses the resolver of its screen.
6. Every existing producer test passes with its assertions unchanged; `WakingDispatcherTest` went with `WakingDispatcher`. The prototype passed 189 of 189 (P45).
7. An idle screen renders nothing for a second after it settles, so a read that marks itself changed cannot loop at 16 ms. `LiveScreenWakeTest` has two such tests: a sent screen with a scrolling column and a `ColorProducer` text, and a screen with a scrolling column, a lazy list and a popup, which is not sendable (`SeveralWindows`), so the reader reads none of its nodes. Taking the observer out does not make either fail; reads that mark themselves changed make both fail (P50).
8. A text's width does not depend on which screens ran before it, as long as server code builds no font of its own. T128 tests it on Linux, with a character that the text's own font and the system's fonts lack. Across versions: the text measures the same before and after a session of another version has loaded a font that has the character, and the test is seen failing with one resolver for both. Inside a version: the text measures the same whether or not another screen showed the version's font that has it, and that test is seen failing without the load up front. Where two fonts of the version have it, the pick is the same on each run, in more than one process. macOS cannot hold any of these, since its `.LastResort` font answers every code point and they would pass with no isolation (P48). None has run.

Tests run under `runTest` must settle with `testScheduler.advanceTimeBy` and `runCurrent`, not `advanceUntilIdle()`: work started from `backgroundScope` keeps a delayed frame that `advanceUntilIdle()` does not run, and it lands after the write (P44).

#### 6. Risks and edge cases

- A test may give `LiveScreen` its own dispatcher. One that resumes the screen inside the call that wakes it, such as `Dispatchers.Unconfined`, is safe only when every state write is applied on that same thread: `WatchedReads` wakes the screen under its observer's lock, and with writes applied on two threads that lock can deadlock against the scene lock (the `LiveScreen` KDoc). The default is the producer's scene thread.

- Read in the sources, not run: that a popup's text uses the resolver `ScreenScene` provides (Compose provides its own with `providesDefault`, `CompositionLocals.kt` line 266); that `FontFamily.Resolver.resolve` registers a font made from bytes as a fallback with no text laid out, loading only the face that matches the weight and style asked for (`FontListFontFamilyTypefaceAdapter.resolve`, `SkiaFontLoader.loadBlocking`, then `FontCache.load` and `registerTypeface` in `PlatformFont.skiko.kt`); that two resolvers do not share fonts through Compose's two process-wide typeface caches, whose keys hold the resolver's own font cache; and that opening costs N/2 frames per session because each new first composition is a change for every open session (the count is measured, that reason is inferred).

- 10,000 sessions. Each global write still queues one task per open scene for Compose's write observer and, for a state some composition read, one recomposer loop per scene, and each session's reader observer checks the change. Flat to 2,000 sessions on the Mac (P41); the laptop package measures up to 3,000 and T129 measures 10,000. If it grows, the fallback is one `FrameRecomposer` for many scenes (ADR 0028, option 3).
- Memory headroom for the collector is outside the 2.8 MB budget, by the owner's decision of 2026-11-27; [T129](tasks.md) measures total memory at 10,000 sessions, and the budget question comes back only if the laptop runs out of room there.
- Font fallback on Linux: Compose makes every font it loads from bytes a last-resort fallback of its resolver, so with one resolver a session measured with another session's font (P48). One resolver per version keeps versions apart, and loading its fonts up front fixes each fallback set (invariant 8, T128). What this leaves open, the pick between two fonts of a version, equality with the device, fonts that server code builds itself and faces loaded that no screen uses, is in [ADR 0030's consequences](../../docs/adr/0030-one-font-resolver-per-font-bundle-version.md#consequences).
- Loading a version up front is one task on the scene thread, so it holds every screen. A bundle's size has no cap beyond 16 MiB per font file and 1 MiB for `fonts.json` by default, so a bundle may hold many large files, such as one family with large character sets in every weight. T128 measures the load's time and memory with such a bundle; nothing has been measured.
- The `AnnotatedString` node keeps about 88 KB more heap per session (P43) and is a different node: the contract tests and the 360-row replay must pass. The owner decided on 2026-11-27 that plain `String` server text is laid out through it (S4), and that server text with several styles is supported as a feature of its own, [#250](https://github.com/dev-tonholo/ssr-compose/issues/250). L2b-3 replaces the text measure policy anyway, and the reader's source of `layoutInput` is revisited then.
- Composition never blocks, as before (ADR 0021); nothing here changes the scene thread.

#### 7. Rejected alternatives

See ADR 0028 and ADR 0030. Also rejected: waking on `onLayoutChange`, which fires inside every measure pass and adds nothing `invalidateLayout` does not say; and a process-wide apply observer that filters by what each scene read, which repeats what Compose's own observers and callbacks already do.

#### 8. Slices

All need #227 C1 merged, since they change `SkikoSceneHost`. Each is tests first, compile and detekt per commit.

1. S1, the wake rule (medium): `onInvalidated` through `SceneHost` from `FrameRecomposer`, `invalidateLayout` and `invalidateDraw`; `LiveScreen` wakes on it, checks again after the frame pause, and drops `WakingDispatcher`. Tests: invariant 1 (both), invariant 2 for placement and layer, invariant 3 for those sources. Closes #241, and #242 for placement and layers.
2. S2, semantics (small): `onSemanticsChange` signals and sets its flag. Test: invariant 2 for semantics, plain and mutable snapshot; invariant 3's semantics case.
3. S3, the reader's reads (small): the session's `SnapshotStateObserver`. Tests: invariant 2 for a `ColorProducer`, and invariant 7.
4. S4, reads lay out nothing (small): `ScaledBasicText` for a `String` through the `AnnotatedString` node. Test: invariant 4; the existing text tests and contract tests unchanged.
5. S5, fonts (medium): fingerprint identities, Roboto's computed at load, and only the resolver for sessions with no font bundle, which today is every session. When it is created it resolves the four Roboto faces, in the order `RobotoFace` lists them, on the scene thread and before any screen uses it; `ScreenScene` provides it. Tests: invariant 5, and one for the load up front. No width of the four Roboto faces is known to show it, so the test counts native objects with `skiaClassesAllocatedBy`: once the resolver exists, the first screen with a text in each face makes no `Typeface`, and it makes one when a face was not loaded (P49). One resolver per version, invariant 8 and the `FontVersionChanged` test, which also checks that a Roboto text lays out again with the new version's resolver, go to T128.
6. S6, measuring (small): #246's scale test asserts that another session's change renders 0 frames, and the laptop package runs on the merged code; report against 2.8 MB.

S2 and S3 follow S1; S4 and S5 are independent of each other.

#### 9. Validation checklist

1. No dispatcher wakes a session: `WakingDispatcher` is gone and `LiveScreen` sends on its channel only from `onInvalidated` and the reader observer.
2. `onInvalidated` is called from exactly the three scene callbacks and the semantics listener, each after its state is set. The reader observer, in the `WatchedReads` that `LiveScreen` owns, sets `haveChanged` before it calls back to send, and is checked on its own.
3. `hasPendingWork()` includes the semantics flag, cleared by the frame with the redraw flag.
4. The loop checks again after the frame pause.
5. The invariant 1 tests and the invariant 2 placement and layer tests exist and fail with S1's wiring removed. The invariant 2 semantics tests fail with S2's wiring removed. The invariant 2 `ColorProducer` tests fail with S3's reader observer removed.
6. `SceneHostConformanceTest` holds invariant 3.
7. A read makes no `Paragraph`, and an idle screen renders nothing (invariant 7).
8. Every font made from bytes has a `sha256:` identity, only `ScreenScene` provides a resolver, and S5's resolver has resolved the four Roboto faces before any screen uses it.
9. The laptop numbers are reported against 2,867 KB as memory in use after a collection; total memory at 10,000 sessions is [T129](tasks.md)'s.

#### Measuring on the laptop

The package `ssrcompose-241-wake.tar.gz` (in `.crew/reports-layoutlib/241/`, SHA-256 `2bd8e12a403045be8f9b0553783f4885ceeac7206ea9c8a35b429a5a972cde51`, run with `bash ssrcompose-241-wake/run-memory.sh` after `tar -xzf`) is the C1 package's jars with the two producer jars rebuilt from the scratch prototype; switches turn each part on, and with none set it behaves as 7ac55b61. Steps, one change each: today's rule at 300 (a check against C1's 21,278 KB); the rule at 300, 1,000 and 2,000; plus the `AnnotatedString` node at 3,000; plus one font resolver at 3,000; that with collecting, with three open and close cycles, and with jemalloc; and the bare scene with and without one resolver at 3,000. A run on this Mac at one hundredth of the counts, x86_64 under emulation, ran every step to exit 0, and the laptop ran it on 2026-11-27, 11 of 11 steps exit 0 (P47). After S6, #246's scale test measures the merged code the same way.

### T124 part B, the switch-over (#194)

Written on 2026-11-28 in design mode, against `origin/main` at a5405e18 and T124 part A on `feat/194/consumer-drawing` at 10646f33, which is rebased onto main and not in a pull request yet. It takes no new decision, so it has no ADR: it applies [ADR 0019](../../docs/adr/0019-contract-version-1-carries-the-document.md), [ADR 0023](../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md) and [ADR 0026](../../docs/adr/0026-producer-measures-text-with-layoutlib.md) to what is left of T124.

#### What part A built

Part A adds, in `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`, `DrawnDocument`, which draws a `ScreenDocument` through one exhaustive `when` over `DocumentNode`, and `PlacedNodes`, the one positioned layout: each node is measured at `Constraints.fixed` of its own width and height and placed at its own `x` and `y`, each rounded with `Dp.roundToPx()`. It also adds `DocumentText`, `Decorated`, `BoundComponent`, `DocumentFonts` with `rememberBundledFonts`, the four Roboto files as assets of the consumer AAR, and device tests for each, including R20 example 1 drawn with `ComponentBindings {}`. Nothing calls `DrawnDocument` yet: `SsrScreen` still shows `ScreenContent` through `ProvisionalScreenContent`. Part A adds no `Column` or `Row`: the rule 14 grep run on its branch finds only `internal/screen/PlacedComponents.kt`, which comes from main.

#### What part B must still do

| Item in T124 | Under ADR 0026 (L2b) and the text on the device design | What part B does |
|---|---|---|
| `ProducerMessage.Screen` carries `ScreenDocument` | Holds. [messages.md](contracts/messages.md) already gives `Screen` the fields `screen`, `revision`, `pending`, `fontVersion` and `content`, and `core` already reads and writes that shape beside the old one, in `core/.../message/internal/DocumentScreen.kt` and `DocumentScreenCodec.kt` (T121). | `ProducerMessage.Screen` takes those five fields, `ProducerWireMessage.Screen` takes the same shape, and `DocumentScreen`, `DocumentWireMessage` and `DocumentScreenCodec` are folded into `JsonMessageCodec` and deleted. |
| `ScreenContent`, `ProvisionalScreenContent` and the list loop in `PlacedComponents.kt` deleted | Holds: rule 14 of [the architecture rules](../../.ai/rules/architecture.md). | Deleted, with `PlacedComponentsTest.kt`. `PlacedComponent` and `ActionId` stay in `core` until T125, since `PlacedComponentScope` and the old producer applier still use `PlacedComponent`; after part B no wire message carries a `PlacedComponent`. |
| The consumer places every node through part A's positioned layout | Holds. Under L2b the producer measures each text with Android's own text classes and the device draws it with `BasicText` in the box it was given. The change that "Text measured on the device (#194)" asks of T124, drawing text with the style function the measurement uses, belongs to fallback D, which is not approved; its other change, boxes rounded with `Dp.roundToPx()`, part A already does. | `SsrScreen` draws the shown document with `DrawnDocument`, `rememberBundledFonts()` and `BoundComponent`. |
| Wire `LiveScreen` and `onScreenNotSendable` into the producer session | Does not hold as part of T124: the producer has no session. `git grep -ln "ProducerObserver\|ProducerLimits\|fun Producer("` on main finds only docs, and `producer/src/main` has no `Session.kt`; T051, which builds `Producer`, the session and `ProducerObserver`, is not built. | Moves to T051. `LiveScreen` and its `ScreenFrame` stay as T122 built them. The data that `NotSendableReason.UnavailableFontFace` lacks (the family, the weight and the italic) moves to T128, which tests the faces. |
| The consumer test of `FontScaleCurve.spToDp` against the device's `Density.toDp` | Holds. ADR 0026 keeps the font scale curve and `ScaledBasicText` under L2b, so the producer still turns sp into dp with the curve the device sent, and a device whose own conversion drifts from it would draw text at a size the producer did not measure. The rows that drop this test are in the D and L1 tables only ("Text measured on the device (#194)" and "Text laid out by layoutlib (#194)"). | Kept, as its own pull request (below). |

Why the curve test is expected to pass, and what it guards. Read in the sources of `androidx.compose.ui:ui-unit-android` 1.12.1, the version Compose Multiplatform 1.12.2 resolves to: `Density(context)` (`AndroidDensity.android.kt` line 28) converts with `FontScaleConverterFactory.forScale(fontScale)`, whose tables use the keys 8, 10, 12, 14, 18, 20, 24, 30 and 100 sp (`FontScaleConverterFactory.android.kt` line 37), the same as `FontScaleCurve.SAMPLED_SIZES`. `FontScaleConverterTable.lookupAndInterpolate` interpolates linearly between two keys, from 0 below the first key, and with the last key's dp per sp past the last key, which is what `FontScaleCurve.spToDp` does. So the two agree today, and the test fails when a Compose upgrade changes the keys or the rule. It runs as a device test: a host test has no real `Context`, `FontScaleConverterFactory` is `@RestrictTo(LIBRARY_GROUP)`, and Robolectric is not in the version catalog. That the emulator agrees is unproven until the test runs, since no emulator was running on 2026-11-28.

#### The new `Screen` fields before T125 and T128

- `revision`: the consumer shows the revision the message carries and stops counting `Screen` messages itself. `reportMismatch(revision, component)` keeps its meaning.
- `pending`: a `Screen` with `pending = true` is not shown, and the consumer keeps showing the last document that was not pending, or nothing before the first one (contracts/messages.md rule 3b, R20 invariant 8). T125 then composes and measures the pending document and sends `ComponentMeasured`. Until T125 the producer cannot send a pending document, since a scene cannot host `ConsumerComponent` (section 6).
- `fontVersion`: decoded and not used. The consumer draws every document with the bundled Roboto through `rememberBundledFonts()`. T128 draws each document with the fonts of the version it names. Until T128 the producer refuses every family but the bundled Roboto, so it never sends a `family` or a `fontVersion`.

#### A missing binding by node id

Today `PlacedProblems` keys a problem by the component's position in `ScreenContent`, and `SsrScreen` turns the topmost one into `ScreenProblem.Mismatch` with the component's name and hides the screen in the frame that composed it (`placedOnlyWithoutProblems`). Part A's `BoundComponent` draws nothing for a component with no binding and reports nothing, and its device test only checks that nothing draws. Part B keys problems by node id: `PlacedProblems` holds the name of each failed component by its id, `reporterFor(id)` replaces `reporterAt(position)`, `BoundComponent` reports a component with no binding to its reporter as well as drawing nothing, and `firstComponent(document)` gives the name of the first failed component in the document's depth-first order, the order `DrawnDocument` composes in. It counts only a report whose `PlacedComponent` equals the one the document's `Component` node with that id gives now, as today's rule compares the whole component: a report against an older document, or against a node whose values were since fixed, is dropped. It returns at once when nothing is reported, since it runs in the layout pass and a document can hold 10,000 components. A value a binding cannot read is reported through the same reporter, as today. The cases of today's `PlacedComponentsTest.kt` (binding order, the first problem by order whatever order reports come in, a fixed or an equal component, no failed read, a missing binding, remembered state kept by identity, and one changed component of thousands recomposing alone) move to a common test of `DrawnDocument` with `PlacedProblems`, by node id instead of position.

#### The producer's leftovers until T125

`ScreenApplier`, `PlacedNode` and `PlacedNodeContent` stay until T125, which deletes them. `PlacedNodeContent.toScreenContent()` becomes `toPlacedComponents(): List<PlacedComponent>`, and `ConsumerComponentTest.kt`, `internal/content/PlacedNodeContentTest.kt` and `testing/Label.kt` (`expectedScreen` returns `List<PlacedComponent>`) follow. No production path of the producer sends either type.

#### Order

- T123, the text gate, is dropped (section 8 and "Text measured on the device (#194)", "What replaces the text gate"). Under L2b what replaces it is the replay of the recorded device layouts through the layoutlib text engine, merged in 0705de5d (L2b-2, in `producer-text-layoutlib`), and L2b-5's device test of the ellipsis line limit (`EllipsisFixDeviceTest`, [PR #446](https://github.com/dev-tonholo/ssr-compose/pull/446)). Part B does not wait for it.
- Part B does not wait for L2b-3 either. `producer` does not depend on `producer-text-layoutlib` yet (`producer/build.gradle.kts`), and L2b-3 changes only the producer's measuring, not the document or the consumer.
- Part B builds on part A. Its branch is cut from `feat/194/consumer-drawing`, or from main once part A is merged.
- After part B: T051 hosts each open screen in a `LiveScreen` and sends its frames, which needs the new `ProducerMessage.Screen`; T125, which needs the consumer to draw documents and deletes the old applier and `PlacedComponent`; then T126, T127 and T128 in any order the engineering-manager picks; T129's contract test needs T051, T124 and T125.

#### Pull requests

1. The curve test, in `consumer/src/androidDeviceTest/`. It needs nothing else, touches no production code, and can land before, beside or after the switch-over.
2. The switch-over, in `core`, `consumer` and the producer's test support. The change of `ProducerMessage.Screen` breaks every caller at once, so it is one commit, with the tests that describe it written first and seen failing before that commit. That commit also deletes `ProvisionalScreenContent`, `PlacedComponents.kt` and `PlacedComponentsTest.kt`, since they call the position-keyed `PlacedProblems` that it replaces. The `ScreenContent` type, `DocumentScreen` and `DocumentScreenCodec` go in a second commit, once nothing uses them. Not proven by a build: that it cannot be split further. The reason is that `MessageCodec` decodes every frame, so the consumer cannot read documents while the old `Screen` stays the wire type.

The session wiring is T051's, not a third pull request of T124.

#### Interfaces part B touches

- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/ProducerMessage.kt`: `Screen(screen: String, revision: Long, pending: Boolean, fontVersion: FontBundleVersion? = null, content: ScreenDocument)`.
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/internal/ProducerWireMessage.kt`: the same shape, serial name `Screen`.
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/internal/DocumentScreen.kt` and `DocumentScreenCodec.kt`: deleted.
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/ScreenContent.kt`: `ScreenContent` deleted; the file keeps `ActionId` and `PlacedComponent` and is renamed `PlacedComponent.kt`.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/SessionState.kt`: `Showing(revision: Long, document: ScreenDocument)`.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt`: `onScreen` as above.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreen.kt`: `ShownScreen` draws with `DrawnDocument`. Its public signature does not change.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PlacedProblems.kt` and `internal/document/BoundComponent.kt`: problems by node id.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PlacedComponents.kt`: deleted.
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/content/PlacedNodeContent.kt`: `toPlacedComponents()`.

#### Invariants part B must keep

1. The consumer arranges nothing (rule 14, R20 invariant 1): `git grep -n -E 'foundation.layout.(Column|Row)' -- consumer/src/commonMain ':!consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/problem'` finds nothing after the deletion commit, and every node is placed by `PlacedNodes` at its own `x` and `y`.
2. Every node is drawn through one exhaustive `when` over `DocumentNode` (`DrawnNode` in `DrawnDocument.kt`), with no `else` branch.
3. Nothing on the wire is a list of app components (R20 invariant 2): `git grep -n "ScreenContent" -- '*.kt'` finds nothing, and no message or wire class names `PlacedComponent`.
4. An app with no `@ConsumerComposable` renders server screens (R20 invariant 4, rule 15): an `SsrScreen` test shows R20 example 1 with `ComponentBindings {}`.
5. A pending document is never shown (R20 invariant 8, the part that needs no measuring). Since 2026-12-09 invariant 8 lets a confirmed one be shown ([One frame in flight and a confirmed show](#one-frame-in-flight-and-a-confirmed-show-344-346)).
6. The consumer checks a document while decoding it (R20 invariant 3): `DocumentRulesTest` and the codec tests pass through `JsonMessageCodec`.
7. The contract version stays 1 (R20 invariant 11, [ADR 0019](../../docs/adr/0019-contract-version-1-carries-the-document.md)).
8. No public signature of `consumer`, `producer` or `core-testing` names a marked `core` type (R20 invariant 9): `PublicSignatureMarkerTest` passes.

#### Risks

- A Compose upgrade changes the device's sp to dp conversion. The curve test fails the build, and the curve or the producer's measuring is changed in the same upgrade.
- The curve test fails on its first run. That is a real mismatch between the curve the consumer sends and what the device draws, a finding for the owner, not a tolerance to widen.
- Part A is not in a pull request yet. If review changes `DrawnDocument`, `PlacedNodes` or `BoundComponent`, part B follows; the switch-over depends only on `DrawnDocument`'s signature and `BoundComponent`.
- A document with 10,000 app components, each failing. `firstComponent` walks the document once per layout pass while a problem is reported; it returns at once when none is, which is the normal case.
- `PlacedComponent` lives on in `core` until T125. No message carries it after part B; invariant 3's check keeps it off the wire.

The invariants above are the validation checklist for a validate pass on part B.

#### Principle I

The consumer gets one positioned document and places each node at the box the producer sent: `PlacedNodes` measures each child with `Constraints.fixed(node.width, node.height)` and places it at `node.x`, `node.y`, and nothing in part B measures content to choose a position or a size. The only sizes the device will decide are those of app components, which T125 reports back for the producer to place (ADR 0016); until then a `Component` node draws in the box it was sent, 0 by 0 before a report. The producer side does not change in part B, and it still composes, measures and positions every node. Deleting `ScreenContent` and `ProvisionalScreenContent` removes the last path by which the consumer arranged content on its own, so after part B the rule 14 grep has no exception left.

### T125, app components as holes (#194)

Changed on 2026-12-09 by [One frame in flight and a confirmed show](#one-frame-in-flight-and-a-confirmed-show-344-346): a pending document is shown once it is confirmed, the device acknowledges each frame, and the producer sends within a window of one. Steps 4 and 7 of the data flow and invariants 2 and 3 below are read with that change: a shown box is the device's measurement, sent before the document is shown, where they say "applied report".

Written on 2026-11-29 in design mode, against `origin/main` at 69510273, where T124 part B is merged. It applies [ADR 0016](../../docs/adr/0016-app-components-measured-on-the-device.md) as replaced by [ADR 0031](../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md), which holds the four cases that broke the earlier rules. The owner accepted it on 2026-11-29 with option 2: an update that changes an app component is shown after one round trip, with the box the device measured.

#### T125 and text measured on the device

- Read with `git show`: 6c839194 and bbda6305 (ADR 0025) and 083909e1 and b198fa83 (the text gate's research) on `test/194/layoutlib-probe`, and M0's tests on `test/194/text-measure-device`. They are the older proposal. Their content reached main through later commits, where ADR 0025 is "Not chosen; fallback D" and [ADR 0026](../../docs/adr/0026-producer-measures-text-with-layoutlib.md) is accepted with L2b, whose replay test is merged (0705de5d). No owner decision is open on this point.
- T125 does not wait for it: under L2b the device reports no text sizes.
- If D is ever chosen, `TextMeasured` stays a message of its own, as D's slice M4 says. It cannot share `ComponentMeasured`, since a text answer is a fact about a text key, kept for the last 8 revisions, while a component report is stale once its component changes (ADR 0031). They share the pace instead: on the device one pacer sends `ViewportChanged`, `ComponentMeasured` and `TextMeasured` at most 20 messages per second in all, and on the producer one 30 per second limit merges all three. T125 builds both, so D would add a message type to them, not a mechanism.

#### T125 and T051

T051 builds `Producer`, the session, `ProducerLimits` and `ProducerObserver`, and none of them is on main: `git grep -n -E "fun Producer\(|class ProducerLimits|interface ProducerObserver" -- "*.kt"` finds nothing. `LiveScreen`, the reader and the scene are on main. So:

- Built before T051, each tested with plain parameters and injected clocks: the hole and its reader (slices 2 to 4), measuring in `LiveScreen` with staleness, pending and the round limit (slices 5 and 6), the guard (slice 7), the 30 per second limiter as a class of its own (slice 8), and the whole consumer half (slices 9 and 10), which needs no producer.
- Built with or after T051, as slice 11, by whichever of the two lands second: the session routes `ComponentMeasured` through the limiter into `LiveScreen`, after ignoring one that names a revision later than the latest `Screen` sent, sends `Screen` with `pending`, turns `ScreenFrame.OtherCatalog` into `ScreenUnavailable` and `onComponentFromOtherCatalog`, wires `MeasuringObserver` to `onLayoutNotSettled` and `onMessageRefused` (`onUnknownComponent` and `onMeasurementTooLarge`), reads `measuringRounds` and `measurementsPerSecond` from `ProducerLimits`, refuses a frame it cannot read after acceptance without ending the session, calls `LiveScreen.contextChanged()` on each `DeviceChanged` and `FontVersionChanged`, calls `ReportLimiter.showing(components)` with each frame's component ids and the slot names it gives each before sending it, and calls `ReportLimiter.dropViewport()` on each `OpenScreen`.

Recommended: T125's slices 1 to 10 before T051, so T051 wires finished parts and its `ProducerSessionTest` cases about `ComponentMeasured` (T038) test real behaviour.

#### T125: 1. Boundaries

- `core` owns the wire: the new fields of `DocumentNode.Component`, `SlotContent` and `SlotSpace`, the slot cap of `ComponentMeasured`, and their checks. It deletes `PlacedComponent`. It knows nothing of holes or rounds.
- `producer` owns every decision: `ConsumerComponent` becomes a hole `Layout` (`internal/hole`); the reader reads holes, runs the guard and counts components; `LiveScreen` applies reports and decides staleness, pending and the round limit; `internal/session/ReportLimiter` merges reports over 30 per second. It chooses every constraint and every position, and never sees the app's composables.
- `consumer` measures app components and slots, compares what it measured with what the document holds, and reports. It composes a pending document off screen to measure it and places nothing. It never sizes or places a server node: `PlacedNodes` still places every node at its box.
- `compiler-plugin`: production code unchanged, since bridges call `ConsumerComponent` with the same parameters. Its test fixtures that compose bridges move off `ScreenApplier` (slice 4) and off core's `PlacedComponent` (slice 10).

#### T125: 2. Interfaces and contracts

Wire, in `core` (ADR 0031; [messages.md](contracts/messages.md#screen-content) and [data-model.md](data-model.md#documentnode-core-on-the-wire) carry them):

- `DocumentNode.Component` gains `minWidth` and `minHeight` (dp, default 0, at most the max when one is given) and `measured` (default true). `measured = false` says the producer holds no report of this component for what it shows now, so the device reports it even when its size equals the node's.
- `SlotContent` gains `space: SlotSpace?`, the space the producer laid the slot out in, null when the device reported none: not measured yet, or the app does not show the slot.
- `SlotSpace` gains `minWidth` and `minHeight` (default 0, at most the max when one is given).
- `ComponentMeasured` holds at most 10,000 measurements and at most 10,000 slot spaces in all. A producer screen with more than 10,000 components or more than 10,000 given slots is not sent, so a first report always fits one message.
- `Screen.revision` rises with each `Screen` of a session and may skip numbers: `LiveScreen` numbers a frame before its conflated buffer, which drops a frame a slow sender never takes. Nothing depends on a step of one.
- Defaults stay off the wire, so a document with no app component does not change. Example 3 of section 2 shows `space`.

Producer, internal unless named:

- `ConsumerComponent` keeps its public signature. Its body is `val hole = remember { ComponentHole() }` and a `Layout` whose modifier sets the semantics property `ComponentHoleKey` to `HoleInfo(name, catalogVersion, values, actions, hole)`, whose content is one `SlotLayout(name, content)` per non-null slot, keyed by name, and whose measure policy is `HoleMeasurePolicy(hole, sceneSize)`, with `sceneSize` read from `LocalWindowInfo.current.containerSize`, which the scene host sets to the scene's size. Slice 2 builds this as the internal `HoleLayout`, which slice 4's `ConsumerComponent` calls.
- `ComponentHole` holds `measurement`, snapshot state with the size in pixels and the space in pixels of each slot the latest applied report shows that the component gives (a slot space for a name it does not give is not kept), and `constraints`, the incoming constraints of its latest measure (a plain field written in measure and read by the reader after layout).
- `HoleMeasurePolicy` records the constraints; measures each slot child in the space `measurement` gives that slot or, with none, within the hole's own maximum with an unbounded side replaced by the scene's size; places each slot at 0, 0; and takes the reported size coerced into its constraints, or the constraints' minimum before any report. An intrinsic query answers 0 and marks the hole (`intrinsicsAsked`), and the reader refuses the screen. The mark is not sticky. The rule that sets and clears it is in "T125: the intrinsic mark is decided after the render" below, and that section wins over anything here: nothing is cleared inside `measure`; a marked hole stays marked through a render unless, in that whole render, it was measured in the main pass and no query reached it. Any query sets the mark, in the main pass or the lookahead one. The rest of this bullet is the history that led there. The first rule cleared the mark in the hole's measure when no query came before it, which holds only when the parent measures the hole again. The review of slice 7 (2026-11-30) found four layouts where it does not:
  - (a) a `Column` whose `width(IntrinsicSize.Max)` is dropped, holding a long text and the hole;
  - (b) the same on `Modifier.fillMaxWidth()`, with only the hole;
  - (c) the `Column` with a 5,000 dp wide sibling;
  - (d) a `Row` whose `height(IntrinsicSize.Min)` is dropped, with a 5,000 dp tall sibling.

  In each, the parent stops asking but gives the hole the same constraints. Probe P52 saw Compose skip the hole's measure in cases (b) to (d), leaving the mark set so the screen is never sent again; P53 ran case (a) too. The earlier claim that "the layout that set it has not changed" was wrong.

  The fix has two parts, and needs both: before each render, `LiveScreen` asks every hole with the mark to measure again, and every layout whose last pass asked the hole runs again in that same render. The existing rule then decides.
  - `ComponentHole` gets a `measureRequests` counter in snapshot state and `requestMeasure()`, which raises it. `HoleMeasurePolicy` reads the counter in `measure`, and also as the first step of each of its four intrinsic functions.
  - Every read gives, beside its outcome, every hole that has the mark. They come from the hole walk that runs first (`holeCalls` reaches every hole, nested ones and those in slots with no space), not from the refusal. Another refusal can win over `ComponentIntrinsicSize` (`OtherCatalog`, `TooManyComponents`, `SeveralWindows`, or an image met earlier in the tree), and the tree walk stops at the first marked hole. A mark that only the refusal carried would stay stale once the other cause went away.
  - Before its next render, `LiveScreen` calls `requestMeasure()` on each of them in one mutable snapshot, as it applies reports.
  - Why the read in the intrinsic functions (read in the 1.12.2 sources of `ui-desktop`):
    - Compose records the snapshot reads of a layout's measure, of its placement block and of its layout modifiers' placement, each against that layout's node, and a write to a state read there measures or places that node again (`MeasurePassDelegate.kt` 231, 456 and 689, `LookaheadPassDelegate.kt` 275, 467 and 606, `OwnerSnapshotObserver.kt` 32 to 72). An intrinsic query opens no scope of its own, so a read inside the hole's intrinsic function is recorded against the layout whose measure or placement is running, which is the layout that asked. The write then runs again every layout that asked in its last pass: the nearest and the outer ones, from a measure or a placement block, in the main pass or the lookahead one.
    - An invalidated node runs in the next layout pass when it is placed or a placed parent uses its size (`MeasureAndLayoutDelegate.kt` 200 to 240 and 831 to 852). A layout in neither state does not run, and nor does its hole, which keeps its mark.
    - Compose's own bookkeeping is not enough without that read. A node's `requestRemeasure()` calls `invalidateIntrinsicsParent` (`LayoutNode.kt` 1111 to 1126), which walks up past every ancestor whose intrinsics usage equals the hole's and measures again only the top one (`MeasurePassDelegate.kt` 921 to 937). A nearer layout gets that same usage when an outer query passed through it (line 804). The top one then measures it with unchanged constraints, Compose skips it (lines 499 and 516 to 525), the hole measures alone, no query runs, and the mark clears while the nearer layout still uses the 0 answer. The review of slice 7's fix found this, round 2 (2026-11-30).
    - A query also asks the queried node to measure again (line 791). A query from a placement block runs after the hole's measure, so the hole measures once more in the same pass, and a query from an earlier pass never keeps the mark through a later measure.
    - Why a measure must not decide (the rule of 2026-12-04 at cc62f9b2 let only the main pass measure decide; the section below replaces it). A query that comes from above the outermost lookahead root is sent down the lookahead pass (`MeasurePassDelegate.kt` 736 to 780), and asks the queried node for a lookahead measure (`LookaheadPassDelegate.kt` 669). A lookahead measure request also marks the main measure (`MeasureAndLayoutDelegate.kt` 168 and 169), so in a lookahead subtree a node measured in lookahead is measured in the main pass after it. With a `LookaheadScope` between the asking layout and the hole, the hole then measures twice after one query: the lookahead measure used up the record of the query, and the main measure, seeing none, cleared the mark while the asking layout still used the 0 answer. The review of slice 7 (2026-12-04) found this; P54 ran it. The main pass is also the one the reader reads.
  - So a layout that still asks queries again in that render, and the mark stays. When nothing asks any more, the render after a request measures the hole in the main pass with no query in that render, and the mark clears.
  - The write happens in the same loop turn as the render, so it does not wake the screen again. A refused screen with no other change is not rendered again.
  - The rule depends on Compose recording the read in the asking layout. A layout that queries inside `Snapshot.withoutReadObservation` would not run again, and if its hole measured anyway, the screen would be sent with the 0 answer. Compose UI and foundation 1.12.2 never query a child's intrinsic size that way: in both sources, `withoutReadObservation` guards scroll, pager and lazy list state and subcomposition, not queries. A server developer's own layout could. This is read, not run; slice 2's sticky rule would most likely keep such a screen refused instead. It is the one trade-off of this rule over the sticky one. The owner accepted it for T125 on 2026-11-30, and #280 ends it by lifting the refusal.
  - Probes P52, P53 and P54 ran the rule. The first version of the fix, which read the counter only in `measure`, sent nine of P53's layouts with a maximum of 0. The second, which cleared the mark on every measure, sent ten of P54's 13 layouts while they still asked, with a `LookaheadScope` between the asking layout and the hole, or around a layout that asks in its placement block.

  `LiveScreen` reads every frame anew and sends a screen again once its read is sendable, so a screen that stops asking is sent again (decided on 2026-11-30 after the review of slice 2; a sticky mark would keep it unavailable while the hole stays composed). The reason for the refusal: a reported size is the component's size under the constraints it was given, not an intrinsic size, so answering with it can lock a layout. `Column(Modifier.width(IntrinsicSize.Max))` holding only an app component would get width 0, measure the hole at a maximum width of 0, receive a report of width 0, and settle with the component invisible. The refusal is a current limitation, accepted by the owner on 2026-11-29 on that condition; [#280](https://github.com/dev-tonholo/ssr-compose/issues/280) lifts it.
- `SlotLayout(name, modifier, content)` sets `Modifier.layoutId(name)` and the semantics property `SlotKey` to the slot's name, always composes its content, even before a space, measures each child under the constraints its parent gives it, places each child at 0, 0, and takes the largest child extent coerced into those constraints. It holds no hole: `HoleMeasurePolicy` finds each slot by its `layoutId` and measures it in that slot's space, so each child gets the space's minimum and maximum, as the app's layout measures the server content's roots on a device.
- `ComponentHole`, `HoleInfo` and both keys live in `producer/internal/hole/`. One function there, `holeCalls(roots: List<SemanticsNode>): List<HoleCall>`, gives every hole's name, catalog version, values, actions and nested slot calls in document order. The guard, `ConsumerComponentTest`, `BridgeCompositionRunner` and `TwoModuleBridgeTest` use it.
- The reader turns a node with `ComponentHoleKey` into a `DocumentNode.Component` with its box, its constraints in dp (an unbounded max is null), `name`, `values`, `callbacks` (empty until T067), `measured`, and one `SlotContent` per slot node. The reader computes `measured` from `LiveScreen`'s records: true when the component's input equals its recorded input and a report was applied at or after its `inputSince`; a changed input is false at once, since the revision that brings it cannot have a report yet. When `LiveScreen` numbers a frame, it sets the `inputSince` of each changed input to that number. Each `SlotContent`: with a space, its box, its nodes read from the slot's top-left corner, and `space`; with none, `SlotContent(0, 0, [], null)`. It also gives `LiveScreen`, per component, its id, its input, its hole, its nesting level (1 for a component in no slot) and whether it is inside a slot with no space.
- A component's input: its name, values, callbacks, its minimum and maximum width and height, the name, width and height of each slot content it sends (0 by 0 for a slot with no space), so a slot given or taken away changes it, and the screen's measuring context, a number that rises with each `DeviceChanged` and each `FontVersionChanged`. A report is valid for the input the component had in the revision it names (ADR 0031). The nodes inside a slot content are not in the input: the device draws a slot at its content's width and height, and the app's composable gets the slot only as a composable to call, so nothing else of it can change the app's measurement. A server change inside a slot that keeps the slot's size leaves the report valid; with the nodes in the input it would make the document pending, at one round trip, for no new size. The measuring context is in the input because every `DeviceContext` field can change how the app measures its own composable without changing anything else in the input: `density`, `fontScale` and `fontScaleCurve` change text and dp sizes; `language` changes the app's strings and how text shapes and breaks; `layoutDirection` changes shaping and the app's own layout choices; `theme` can change the app's typography or layout; `screenWidthPx`, `screenHeightPx` and `orientation` reach app code that reads the window size, such as window size classes. A new font version changes the app's fonts. So any of them makes every earlier report stale, and the next document is pending until the device reports under the new values.
- The guard and the caps, in the reader: a hole whose `catalogVersion` is not the session's gives `ScreenRead.OtherCatalog(component, bridge)`, checked in every hole of the semantics tree, inside slots with no space too; more than 10,000 holes or 10,000 slot nodes gives `NotSendableReason.TooManyComponents`; a hole with `intrinsicsAsked` gives `NotSendableReason.ComponentIntrinsicSize` ("an app component asked for its intrinsic size, such as inside `IntrinsicSize.Min` or `Max`"), a current limitation until [#280](https://github.com/dev-tonholo/ssr-compose/issues/280). Whatever the outcome, the read also gives every hole that has `intrinsicsAsked`, for `LiveScreen` to ask to measure again (the `HoleMeasurePolicy` bullet).
- `LiveScreen` gains `catalogVersion`, `measuringRounds` (4 by default), a `MeasuringObserver` interface (`onUnknownComponent()`, `onLayoutNotSettled()`, `onMeasurementTooLarge()`, empty by default), a clock for the hold of step 6, `fun measured(revision: Long, components: List<Measurement>)`, callable from any thread, for a revision at most the latest one the session gave a `Screen` (step 5): it queues the reports and wakes the screen, which applies them on the scene thread before its next render, and `fun contextChanged()`, which the session calls on each `DeviceChanged` and `FontVersionChanged` before the scene takes the new values: it raises the measuring context, resets the round count, ends a hold of step 6 and drops its held reports. Before each render, `LiveScreen` also calls `requestMeasure()`, in one mutable snapshot, on every hole its last read gave as marked, which measures those holes again and runs again every layout that asked them (the `HoleMeasurePolicy` bullet).
- `ScreenFrame.Sent` gains `pending: Boolean`, and `ScreenFrame.OtherCatalog(component: String, bridge: CatalogVersion)` is new.
- `ReportLimiter(perSecond: Int, clock)` in `producer/internal/session/` takes each `ComponentMeasured` and `ViewportChanged`, passes up to `perSecond` messages in each one-second window, and merges the rest into the latest measurement per component id, with the revision it named, and the latest viewport, given out when the next window starts. It holds at most the components of the latest revision and one viewport. Reports alone cannot tell it which ids those are, so it has `showing(components: Map<Int, Set<String>>)`, which the session calls before sending each frame with the component ids of that frame, each with the names of the slots the frame gives it: a merged measurement is held only for an id in the latest call, with only the slot spaces of the slots named for it; held ids that leave, and held slot spaces of slots no longer named, are removed; before the first call nothing over the limit is held. By rule 3 a sent frame has at most 10,000 components and 10,000 given slots, so the limiter holds at most 10,000 measurements and 10,000 slot spaces, the counts of one message. Nothing it leaves out is of use: the hole keeps no space for a slot its component does not give, and a slot given later changes the component's input, so a report from before is stale. Decided on 2026-11-30 after the review of slice 8, which measured 1,180,000 held slot spaces and about 237 MiB of heap in one session with `showing(ids)`; built in slice 8. A message within the limit passes whole, unknown ids and slots included. A message naming a revision later than the latest one the session gave a `Screen` never reaches `offer`: the session ignores it first (step 5), so it cannot replace a held measurement. An unknown id inside a message over the limit is dropped there, so `onUnknownComponent` does not see it; it names no component of the latest frame anyway. Settled on 2026-11-29 while slice 8 was built. As built in slice 8: `offer(message)` returns a list of `LimitedReport`, `Measured(revision, components)` or `ViewportSet(viewport)`, to apply in order (merged reports that are due, then the message if it is within the limit), not rebuilt `ComponentMeasured` messages, so merged measurements from several messages are never thrown away by a message's caps; each `Measured` maps to one `LiveScreen.measured` call, and the order between merged revisions carries no meaning, since staleness is per component. `ComponentMeasured` and `ViewportChanged` share one budget. A window starts with the first message after the last one ended and lasts at least one second. The merged reports given out at its start count as one message of it, so a session gets at most `perSecond` applied messages per window. A release that names several revisions is several `measured` calls, and the scene may render between them, so the layouts per window are usually at most `perSecond`, not always; only a device that lies or is broken goes over the limit at all (step 6). `untilDue()` gives the time left until `takeDue()` gives out the merged reports, or null when none is held. The class is not safe for concurrent use. `dropViewport()` removes the held viewport and keeps the window and its count. The session calls it on each `OpenScreen` before applying that message's viewport: an `OpenScreen` does not pass through the limiter, and a viewport held from before must not replace it. `showing` cannot do this, since a screen with no app component calls it with an empty map on every frame and its held viewport must still apply. `takeDue()` with nothing held gives an empty list and starts no window, so a window starts only with a message or with the merged reports it gives out, and a timer that fires after `dropViewport()` or `showing` removed what it was set for changes nothing. Decided on 2026-11-30 after the review of slice 8; built in slice 8.
- Public ([producer-api.md](contracts/producer-api.md#observer)): `ProducerObserver.onMessageRefused(screen: String?, reason: String)` for a message refused after acceptance that does not end the session; `screen` is null when none is open. `onLayoutNotSettled(screen)` keeps its shape: the round limit ran out (step 6).

Consumer, internal unless named:

- `ConsumerSession` gains `pendingDocument: StateFlow<PendingDocument?>`, the latest pending `Screen` (its revision and document), cleared by a `Screen` that is not pending, by a problem and by a new conversation; and `reportMeasurements(revision: Long, components: List<Measurement>)`, called on the main thread, which keeps only reports for the latest revision it holds (the pending one, else the shown one). A sender sends one `ComponentMeasured` with the merged reports, then waits 50 ms before the next report message (`REPORT_INTERVAL`, shared with `ViewportChanged` once the session sends it). A new latest revision empties the queue. `reportMismatch` also turns a pending document of that revision into `ScreenProblem.Mismatch`, since a component the app cannot draw can never be measured. The sender never splits a message: the queue holds reports for one document only, at most one per component and only for slots the document gives it, since `slot` is strict and `slotOrNull` gives null for a slot not given. So a merged message stays within the 10,000 caps as long as the producer keeps rule 3. Core does not check those caps when it decodes a `Screen`, so a producer that broke rule 3 would make the sender's `ComponentMeasured` throw; the conversation then ends as `ConnectionEnded` (`launchSending` fails the conversation's scope and `connectionEndedOnFailure` catches it), and the app does not crash.
- `MeasureCollector(revision, document, send)`, one per document tree: an id-to-node index built once per document; `componentMeasured(id, size)` and `slotMeasured(id, slot, constraints)`, called in measure; `slotGone(id, slot)`, called when a slot leaves the composition. Each call marks the id and wakes one coroutine. At the start of the next frame (`withFrameNanos`, so after the whole layout pass that made the call) it compares each marked component with its node and sends the ones that differ through `reportMeasurements`, skipping one equal to what it already sent for this revision. A component differs when its node says `measured = false`, when its size in whole pixels differs from the node's, or when the slots it shows, or a shown slot's space in whole pixels, differ from the slots whose `space` is not null. A report holds the size and the space of every slot it shows, each converted as `px / density`, which P25 showed round trips exactly.
  - A slot can have several live copies, for example when a binding calls `slot(name)` twice, or when a `Crossfade` holds the old and the new content at once. Each copy reports its own space (`slotMeasured` and `slotGone` take the copy). A copy that was never measured has no space, so it does not count. The report holds the space of a measured live copy whose space equals the slot's `space` in the collector's document, compared in whole pixels on all four sides as the collector compares a shown slot; when none equals it, or `space` is null, it holds the space of the copy composed first among those still composed (`compositionOrder`, counted across every slot holder, so the copies of a nested component drawn twice compare too). So when the reported copy leaves, the copy composed first among those left takes over, unless one of them already has the document's space.
  - Why the document's space comes first (decided on 2026-12-04 in escalation from slice 10 part B): the shown tree and the off-screen tree each compose their copies in their own order, so "composed first" can name different copies in the two trees. A copy added in front of an older one is composed first in a fresh off-screen tree and second in the shown tree. The off-screen tree then reports one space, the settled screen holds it, the shown tree reports the other, and the next document is pending again. Step 6 resets the round count at every frame sent not pending, so the round limit never stops it. Probe P57 ran this against the producer of PR #300: 40 frames, pending, pending, not pending in every lap, no `onLayoutNotSettled`. The document is the one thing both trees read, so preferring the copy that already has its space makes both trees agree: P57 with this rule settled in 3 frames.
  - Decided on 2026-11-30 from slice 10 part B. "The last copy measured" was turned down: it changes whenever one copy is measured alone, and each change costs the producer a round.
  - The rule is stable while the copies stay. A short extra copy, such as a tooltip, costs no round, and a `Crossfade` costs one round, after the old copy leaves.
  - The price: while two copies are alive, one draws content laid out for the other's space, coerced into its own constraints; usually the newer one draws the older one's layout. For a `Crossfade` that lasts until the old content has faded out, plus a round trip.
- `MeasuredComponent(node, collector, content)` is a `Layout` that measures the binding's content under the node's constraints in pixels (unbounded where the max is null), places it at 0, 0, takes the size its own parent gives it (the node's box, in a shown tree) and calls `componentMeasured`.
- `SsrScreen`: the shown tree draws as now, with a `MeasuredComponent` inside each component's box, and reports only while no pending document exists. Beside it, while `pendingDocument` is not null, `MeasuringDocument` composes the pending document's top-level components (those in no slot), each as a `MeasuredComponent`, inside a `Layout` with `Modifier.clearAndSetSemantics {}` that measures them and places nothing, so nothing in it is drawn, touched or read by TalkBack inside the screen's window. A `Dialog` or `Popup` a binding shows from composition is not covered: it opens its own window from an effect, which neither placement nor semantics reaches, so it is shown, touchable and read by TalkBack from the off-screen tree for as long as the document is pending, also while the first one is `Connecting`, and closes and opens again when the shown tree takes over. The library has no way to keep a binding's window from opening short of a new public read on `PlacedComponentScope` or a stand-in for the window owner, so it is a documented limit in [consumer-api.md](contracts/consumer-api.md#showing-a-screen), decided on 2026-11-30 after the review of slice 10 part A, and [#287](https://github.com/dev-tonholo/ssr-compose/issues/287) designs the fix, next to #189's one-frame limit for stand-ins. The clearing is required: probe P51 found unplaced nodes in the merged semantics tree without it, and none with it. P51 also found that such a tree is measured down to a slot inside a `Column`, measured again when a state its measure reads changes, and that a coroutine woken in measure runs its `withFrameNanos` at the start of the next frame, before that frame's measure, which is what the collector relies on. P51 ran on desktop Compose; slice 10's tests run it in the consumer. The first document is measured this way while the state is still `Connecting`. Before composing it, `SsrScreen` checks the pending document with `isMeasurableAt`, which slice 10 extends to each component's minimum and maximum and each slot content's size, since `MeasuredComponent` and the slot build `Constraints` from them and core bounds none of them above. A pending document that fails composes nothing and calls `reportUnreadable` with its revision. `reportUnreadable` and the check when the conversation ends (`ConsumerSession.endingOf`) then act on the latest revision the session holds, pending or shown, as `reportMismatch` does, so the conversation ends as `AnswerUnreadable` instead of staying pending for ever.
- `PlacedComponentScope` wraps `ComponentCall(name, values, callbacks, slotNames)`, a consumer type that replaces core's `PlacedComponent`, and the component's `ComponentSlots`, a holder per node id whose snapshot state is each slot's latest `SlotContent`. Equality covers only the `ComponentCall`, so a binding is skipped when only its box or its slot content changed, and the slot draws again on its own. `ComponentSlots` also holds, in one snapshot value, the collector the slot reports to and how it draws its nodes, so a slot of a skipped binding reports to the latest document's collector. Holding both in one value means a slot never reads a collector from one revision and a drawer from another. `PlacedProblems` compares the same `ComponentCall`.
- Public ([consumer-api.md](contracts/consumer-api.md#reading-values)): `PlacedComponentScope.slot(name: String): @Composable () -> Unit`, strict like the value reads, and its twin `slotOrNull(name)`, an extension in the same package that gives null when the screen did not give that slot, so the binding uses the app's default. The composable draws the slot's `SlotContent` with `PlacedNodes` at its width and height, coerced into the constraints the app gives it, and calls `slotMeasured` with those constraints. A slot given but not laid out yet draws nothing.

#### T125: 3. Data flow

1. The producer composes the screen. A hole with no report is laid out at its minimum size, and its slots within its maximum, as a guess nobody sees.
2. The reader reads the document. `LiveScreen` records, per component id, its input and the revision in which that input first appeared (`inputSince`), and drops the records of ids that left the document.
3. Pending: a document is pending while a component in it, outside a slot with no space, has no applied report from a revision at or after its `inputSince` (ADR 0031). Such a component is sent with `measured = false`. `LiveScreen` sends a frame when its document or its `pending` differs from the last one sent. It also sends one when a component of the document, outside a slot with no space, has an input that no sent frame has numbered. The measuring context is the one part of an input that is not in the document. After `contextChanged()`, a screen whose components all show `measured = false` already, such as a first frame whose report is in flight, reads the same document and the same `pending`. The device needs a new revision to report against, since its report for the older one is stale. Without that frame the screen stays pending for ever. A change inside a slot with no space sends nothing, and neither does a screen with no app component, since neither has such a component.
4. The consumer shows a document that is not pending and keeps a pending one aside (T124). The tree of the latest document it holds measures: the off-screen tree for a pending document, else the shown one. It reports what differs at most once per frame, and its session sends at most 20 report messages per second, merging.
5. The producer's session records the revision of each frame it takes to send when it calls `showing` for that frame, on the one coroutine that makes every limiter call and before it writes the `Screen`, so no report can be checked against an older record; it keeps that record across `OpenScreen`. It ignores a `ComponentMeasured` naming a revision later than the latest one recorded (rule 5a), whole and before the limiter: no `Screen` of it reached the device, so only a device that lies sends it. `LiveScreen` numbers a frame before its conflated buffer, which can drop it, so the latest revision `LiveScreen` numbered is not the boundary; the latest one sent is. Such a message uses none of the limiter's budget, never replaces a measurement held there, never reaches `LiveScreen` and counts no round, so it cannot raise the last revision counted for good. The session passes every other report through the limiter (30 per second, merging, never dropping a measurement for a component of the latest frame) into `LiveScreen.measured`. On the scene thread, before a measurement is applied or held, `LiveScreen` converts each of its slot spaces to pixels at the density the scene lays out with at that moment, an unbounded max as `Constraints.Infinity`, and checks that Compose can hold each as `Constraints`, as the consumer's `isMeasurableAt` does: `Constraints.fitPrioritizingWidth` gives back the same four values. Rule 5a allows each side up to 100,000 dp, 350,000 px at density 3.5, while `Constraints` holds at most about 262,000 px on one side and less when both sides are large, so building one from a report unchecked can throw on the scene thread. The same check covers the component's own size, as fixed `Constraints` of its width and height in pixels. The hole is laid out at that size, and any layout that hands it on as fixed constraints throws if Compose cannot hold them. Probe from slice 5: at density 3.5, a 120 by 100,000 dp report (420 by 350,000 px), with a `Box(Modifier.matchParentSize())` sibling inside a `verticalScroll`, threw `IllegalArgumentException` in the screen's flow. The consumer's `isMeasurableAt` refuses a document with such a box, so a size that fails the check could never be shown anyway. Coercing the size into what Compose can hold was turned down: the producer would then send a box the device never measured. The check is per measurement, not per call: over the limit, `ReportLimiter` merges measurements from several messages into one `Measured` call per revision, so a call can hold a valid measurement of one component beside a bad one of another, and rule 5a keeps what is usable. A measurement whose size or one of whose spaces does not fit fails its checks. It alone is ignored, lays nothing out and is not held, and the others of the call go on as below. `LiveScreen` calls `onMeasurementTooLarge` once per call that had one, and the session reports it through `onMessageRefused` (step 8). The call counts for rounds as any other (step 6). An honest device never sends a space that fails, since its spaces come from its own `Constraints` at the same density. A size that fails comes only from a component measured in unbounded space to more than Compose can hold as fixed constraints, about 262,000 px on one side. The device could not draw a document with that box either: its `isMeasurableAt` checks each node's box as fixed constraints.
   - The component then has no applied report, and nothing makes the device report it again for the same revision. So the screen stays pending: a first screen never shows, an update never replaces the shown one, and the server developer sees `onMessageRefused`. The round count of step 6 never starts, since it waits for every component to have a report.
   - The owner decided on 2026-11-30 that the screen stays pending, with no `ScreenUnavailable`. Only a lying device, or an app component that large, gets there, and either way the device cannot show it.
   - Ending the screen as `ScreenUnavailable` was turned down. It would tell the app at once, but it needs a frame that a measurement makes not sendable, which no path builds.

   Some reported sizes each fit but still lead the server's layout to sizes Compose cannot hold, such as two of them summed inside a `matchParentSize` sibling. That layout throws and stops the screen like any composition failure (step 8). It stops only the screen of the session whose device sent the sizes. No check at the report can foresee every layout the server writes. The check needs no change to the limiter, which stays as slice 8 built it, and does not run before it: only the scene knows the density it lays out with when the measurement is applied, and a `DeviceChanged` can come between. A second check in the session before the limiter, against the density of the last `DeviceChanged`, was rejected: it would add a second place and a second density for one rule, and gain only a report. Over the limit, a bad measurement that a later one for the same component replaces while held is never applied, so it is not reported either; the layout loses nothing, only a device that lies sends it, and every bad measurement that reaches the scene is still reported. Then, for each measurement that passed:
   - an id that is not a component of the latest read is ignored; `onUnknownComponent` is called only when the report names the latest revision, since an older one may name a component removed since, and once per `measured` call however many ids it names that way, as `onMeasurementTooLarge` is;
   - a revision older than the component's `inputSince` is ignored silently; the device sees the newer revision and reports again if its measurement still differs;
   - otherwise the measurement, with only the slot spaces of the slots the component gives, is written into the hole in one mutable snapshot, which lays the hole out again, or nothing when the size and spaces are equal; either way it counts as applied for that revision.
   Then the screen renders and reads, and goes back to step 3. A slot that gets a space lays its content out in it. A given slot the report leaves out is not shown: it keeps no space, and neither it nor the components inside it hold the document pending.
6. Rounds: a report message is one round when the screen is pending, every component has some applied report, and the message names a revision later than the last one counted. It counts whether its measurements are applied or ignored as stale, so a component whose input changes faster than a round trip, which makes every report stale, still reaches the limit. Counting each revision once keeps a burst of reports already in flight for one older revision, as after a device change, from using up the limit. The count resets when a frame is sent not pending, and on `contextChanged()`. Its limit is the deepest nesting of components through slots in the latest read, plus `measuringRounds`. At the limit the producer sends the latest frame not pending, with the last applied sizes, calls `onLayoutNotSettled` once, and holds: pending then means only "a component with no applied report at all", a report for such a component is applied at once, and a report for any other component is merged into the held reports, the latest per component, with only the slot spaces of the slots it gives; held reports of components that leave the read, and held slot spaces of slots it no longer gives, are removed. These are applied together, each still checked against its component's `inputSince`, once no report has arrived for one second (an injected clock), and the count starts again from 0. A stale one is dropped, its component stays pending, and the device reports it again for the newer revision. An honest device sends at most 20 report messages per second, under the limiter's 30, so merged reports come only from a device that lies or is broken. One release of the limiter reaches `measured` as one call per revision it names. Calls queued before the scene thread applies them cost one layout; the scene may render between them, so a release costs at most one layout per revision it names. When they name several revisions they may count as several rounds, which only brings that device's own screen to the limit sooner (review of slice 8, note 12).
7. When nothing is pending, the producer sends the document with every box the device measured for what it shows. The consumer shows it, and its shown tree takes over measuring.
8. Failures: a report that fails its checks (rule 5a), or any frame the session cannot read after acceptance, is refused and reported through `onMessageRefused` and lays nothing out (slice 11); a measurement whose size or slot space `Constraints` cannot hold at the screen's density is ignored on its own and reported the same way, and the rest of its call applies (step 5). Such a frame has no type, so it counts against the session's trigger limit (rule 7b, 100 per second by default): over it, it is dropped without being decoded and without a report, so a broken or hostile app costs at most 100 decodes and 100 observer calls per second, each decode bounded by T088's frame limit once that exists; a component from another catalog gives `ScreenUnavailable` and `onComponentFromOtherCatalog`; too many components or slots, or a layout that asks an app component for its intrinsic size (a current limitation, [#280](https://github.com/dev-tonholo/ssr-compose/issues/280)), gives `ScreenUnavailable` and `onScreenNotSendable`; a component with no binding in a pending document is a mismatch; server code that throws while laying out slot content, such as a `verticalScroll` in a slot the app leaves unbounded in height, stops the screen like any composition failure, and so does server layout that reported sizes which each fit lead to sizes Compose cannot hold (step 5).

The four cases of ADR 0031, run through these rules:

- R20 example 3 from an empty first document, with the slot holding one text: revision 1 is pending, since the `Section` has no report. The device reports 379.4 by 40 dp with the slot's space. The producer lays the text out in it, which changes the `Section`'s input (its slot content grew from 0 to 20 dp tall), so revision 2 is pending and is round 1. The device measures the `Section` around the text, 379.4 by 60; its input is unchanged since revision 2, so the report applies, and revision 3 is sent not pending with the right box.
- `ComponentMeasured(5)` crosses `Screen(6)`, which changed only a server text: the component's `inputSince` is at most 5, so the report applies. Had revision 6 changed the component, the report is ignored, revision 6 says `measured = false`, and the device reports for 6.
- A producer box that differs from the report does not happen for an applied report, since the device measured under the same constraints, both sides compare in whole pixels, and dp converts back to the same pixel (P25). If it did differ, the device would send one more report per revision, the producer would apply an equal size, lay nothing out and send no new revision, so it cannot loop.
- A slot ping-pong (the app gives its slot more room when the slot's content is tall, and the content gets shorter with more room): rounds climb to the limit, the producer sends the latest sizes not pending, calls `onLayoutNotSettled`, holds the next report for one second, applies it, and runs at most one more burst. An app component that animates its height for 10 seconds with no slot content keeps its input, so each report applies at once, nothing is pending and no round is counted. With slot content whose layout follows its size, the count reaches the limit, the rest is held, and the final size applies one second after the animation stops.

Two more cases, from the review of PR #267:

- A settled component whose server slot content changes height every frame, with a round trip longer than a frame: each frame raises the component's `inputSince`, so every report arrives stale and none applies. Each report names a newer revision, so each is a round; after the nesting plus `measuringRounds` reports, the producer sends the latest frame not pending with the last applied size, calls `onLayoutNotSettled`, and holds. One second after the animation stops, the held report applies if it is for the final input, or is dropped as stale, and the device reports the final revision, which applies.
- A report measured at font scale 1 is in flight when `DeviceChanged` brings font scale 1.3: `contextChanged()` raises the measuring context, every component's input changes at the next frame, the late report names an older revision and is ignored, the frame is sent pending with `measured = false`, and the device reports under 1.3 for it. The frame goes out even when the document was already pending with `measured = false` and so reads the same, because its inputs have no sent revision yet (step 3). The same holds for every other `DeviceContext` field and for `FontVersionChanged`.

#### T125: 4. Constraints and numbers

- Latency: a first screen with app components takes one round trip per level of nesting, and one more when slot content changes a component's size (example 3 above: 2 for one level). An update that changes an app component waits one round trip (ADR 0031).
  - Siblings that share a bounded main axis can add a round. In a `Column` of bounded height, a report that changes one component's height changes the maximum the next one is measured with (800 to 760 px in slice 5's probe). That component's input then changes, and it stays pending for one more report, even when both came in the same report.
  - The design accepts this. A report is valid only for the constraints the device measured under, so the input holds them (ADR 0031).
  - Every size in a report applies together, so the constraints after that round already reflect all of them. The device's next report usually finds the same sizes and settles the level.
  - When the siblings sit in a slot, this round runs alongside the slot content round above, so it adds a round only at the top level or where the parent does not change too.
  - In the worst case, each round settles at least the next sibling whose own size follows the space left to it, so a level with k such siblings can take up to k more rounds. The common case is one.
  - Not checked: the three points above (one extra round as the common case, the overlap with the slot content round, and up to k rounds) are reasoning, not a probe. Slice 6's `Column` test pins the common case.
  - The round limit does not change. `measuringRounds` (4 by default) is the budget beyond the nesting for these rounds, for slot content growth and for ping-pong. A layout over it is still shown, with the last applied sizes and `onLayoutNotSettled`, and the hold of step 6 applies the rest one second later. SC-005 and SC-006 are expected to hold on a local network; T129 measures them.
- Message size: a measurement is about 60 bytes of JSON and a slot space about 110 with a 64-character name, so the largest `ComponentMeasured` is about 10,000 × 60 + 10,000 × 110 bytes, about 1.7 MB. Without the slot cap it was about 130 MB (10,000 measurements of 118 slots each).
- Until T088's frame limit exists, a frame is decoded whole before these counts are checked (rule 5a); T125 does not change that.
- Producer memory per session: `LiveScreen`'s records, one per component of the latest read (at most 10,000 of about 100 bytes, about 1 MB). The limiter's merged reports, the held reports of step 6 and the measurements in the holes each keep at most one measurement per component of the latest frame and one slot space per slot that frame gives, so at most 10,000 of each by rule 3, the counts of one message (about 1.7 MB as JSON, above; their size in memory is not measured). A slot space for a slot the component does not give is never kept. Without that rule the review of slice 8 measured 1,180,000 slot spaces and about 237 MiB of heap held by one session's limiter, and the holes could reach as many through messages within the limit. Each hole's measurement lives in the composition and goes with its node. Nothing grows with time, except one queue.
  - `LiveScreen.measured` queues each call for the scene thread with no bound of its own (slice 5). The scene thread drains the queue before each render, so it grows only while the scene thread is held, for example by a composition that blocks, which the watchdog reports.
  - The limiter bounds messages, not calls. In one window it passes up to 29 ordinary messages, one `measured` call each, and one merged release. The release counts as one message, but it reaches `measured` as one call per revision it names, at most one per shown component.
  - So the calls per window can pass 30: two released revisions plus 29 ordinary reports make 31, and a release naming many revisions makes many more.
  - The payload per window is the bound that holds. The 29 ordinary messages carry at most 10,000 measurements and 10,000 slot spaces each, and the release carries at most one measurement per shown component and one space per slot it gives (rule 3), one message's worth. That is at most 30 messages' counts per second, whatever the number of calls.
  - Slice 6 sizes and tests its bound against the payload, not against 30 calls.
  - This is accepted for slice 5. Slice 6, which owns the round count and the hold, bounds it, and its design picks the rule. The rule must:
    - work on the caller's thread, without the records, which live on the scene thread;
    - keep step 6's count of one round per revision named;
    - keep `onUnknownComponent` once per call.
  - A likely shape is one entry per component, holding the measurement of the latest revision it was reported for. A report for an older revision of the same component is never more current. Not checked against step 6.
- Consumer memory: at most two collectors, the shown tree's and the pending one's, each with an index and a map of what it sent, bounded by its document's components.
- Producer work: each applied report lays the screen out once, at most 30 times per second per session. A report that is applied to no component costs no render and no read, with one exception: a stale report can still count a round, and when that round reaches the limit it starts the hold, so the screen is rendered and read again. An id unknown or ignored as too large never counts a round: it writes into no hole, so the scene thread only applies it and calls the observer (slice 5). On the one scene thread ([ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)) an update of a 50-row screen costs about 3.1 ms laid out only (P38), so about 10 sessions reporting at the limit fill the thread. #223 decides a frame budget; T129 measures it.
- Device work: a pending document composes its app components once more, off screen; the collector compares only components that reported, through an index built once per document.

#### T125: 5. Invariants

1. The consumer places nothing. Check: rule 14's grep finds nothing, and `git grep -n -E '\.place(Relative)?\(' -- consumer/src/commonMain` shows only `PlacedNodes`, `NodeBox`, `SsrScreen`'s problem gate, `MeasuredComponent` and the slot, each placing at 0, 0 or at a node's own `x` and `y`; the off-screen tree places nothing.
2. A shown document never holds a component with no applied report (FR-076, R20 invariant 8). Check: a `LiveScreen` test with components three slots deep stays pending until each is reported, then sends `pending = false`; consumer tests where a pending first document draws nothing and a pending update keeps the last shown one.
3. Under the round limit, every shown component's box is the device's measurement for what it shows (ADR 0031). Check: example 3 from an empty document is first sent not pending at revision 3, with the `Section` 60 dp tall.
4. A report naming a revision the session gave a `Screen` is ignored only for a component that changed after that revision, or for a measurement whose size or slot space does not fit `Constraints` at the screen's density, which is ignored on its own (step 5); one naming a later revision is ignored whole by the session, before the limiter (rule 5a). Check: a report for revision 5 applies after a revision 6 that changed only a text, and is ignored after one that changed the component's values (slice 5); with 6 the latest sent, a report for revision 7 is ignored, also when `LiveScreen` numbered 7 and its buffer dropped it, and over the limit it does not replace a measurement held for the same component (slice 11).
5. The round limit counts only once every component has a report, and allows the nesting plus `measuringRounds`. Check: a ping-pong reaches the limit at that count, sends not pending and calls `onLayoutNotSettled` once; three levels of nesting settle with no call; an animating component with no slot content is never pending; held reports apply one second after the last report, with a manual clock; slot content that changes height on every frame, with each report delivered one revision late so that all are stale, reaches the limit after the nesting plus `measuringRounds` reports, sends not pending and calls `onLayoutNotSettled` once, and settles at the final box one second after the changes stop; a burst of late reports that all name one older revision counts once.
6. Over 30 reports per second nothing is dropped for a component the screen shows. Check: `ReportLimiter` given 31 messages in one window passes 30, gives out the merged latest of each component when the next window starts, and keeps one viewport; a merged measurement for an id not in the latest `showing` call is not held, a held id that leaves it is removed, a merged slot space for a slot the call does not give that component is not held and one whose slot leaves is removed, and before the first `showing` call nothing over the limit is held; after `dropViewport()` the held viewport is never given out and the window keeps its count.
7. The guard covers every hole. Check: a component of another catalog inside a slot inside a `Box` gives `OtherCatalog` (R20 invariant 6), also before its slot has a space.
8. A first report fits one message. Check: 10,000 measurements and 10,000 slot spaces decode, and 10,001 of either is refused (`MeasurementMessagesTest`); a screen with 10,001 holes gives `TooManyComponents`.
9. A screen with no app component is never pending. Check: example 1 through `LiveScreen` is sent with `pending = false` at its first revision, and the consumer shows it with `ComponentBindings {}` and composes no off-screen tree.
10. `ScreenApplier`, `PlacedNode`, `PlacedNodeContent` and `PlacedComponent` are gone. Check: `git grep -n -w -E "ScreenApplier|PlacedNode|PlacedNodeContent|PlacedComponent" -- "*.kt"` finds nothing. The whole-word match leaves out `PlacedNodes` and `PlacedComponentScope`; on main at 69510273 it finds 20 files, in `core`, `consumer`, `producer` and the compiler plugin's tests and fixtures.
11. A device or font version change makes every earlier report stale. Check: a report measured before a `DeviceChanged` to font scale 1.3 and delivered after it is ignored, the next frame is pending with `measured = false`, and a report for that frame applies. That next frame is sent also when the frame before was already pending with every component `measured = false` (slice 5). Then the same for a change of `density`, `language`, `layoutDirection`, `theme`, the screen size and `FontVersionChanged`, one case each, through the session's `DeviceChanged` and `FontVersionChanged` (slice 11), since `LiveScreen` sees only `contextChanged()`.
12. No layout asks an app component for its intrinsic size, a current limitation until [#280](https://github.com/dev-tonholo/ssr-compose/issues/280). Check: `Column(Modifier.width(IntrinsicSize.Max))` holding only an app component, and a `Row(Modifier.height(IntrinsicSize.Min))` holding one beside a text, each give `ComponentIntrinsicSize` at their first layout, before any report. When a state change drops the `IntrinsicSize` modifier and the component stays, the next frame is sent. That includes cases (a) to (d) of the `HoleMeasurePolicy` bullet, where the hole's constraints do not change. A state change elsewhere while the `IntrinsicSize` modifier stays keeps the screen refused, and so does dropping an outer `IntrinsicSize` while a nearer layout still asks with unchanged constraints (sameColumnRow and sameBox in slice 7).

#### T125: 6. Risks and edge cases

- App components composed twice. The off-screen tree composes each component of a pending document, and the shown tree composes them again once it is shown, so an effect such as an impression log runs twice and remembered state starts again. Carrying the composition over with `movableContentOf`, keyed by node id, is #183's question; T125 states the cost in the consumer API.
- The two trees measure one document differently. Remembered state starts again off screen, so a binding whose own state changes a slot space, such as a panel the user expanded, measures one space in the shown tree and another in the fresh off-screen tree. When that space changes the slot content's size, and so the component's input, it loops: the shown tree reports, the next document is pending, the off-screen tree reports the other space, the screen settles, and the shown tree reports again. The copy rule above cannot fix it, since the trees have no space in common. Probe P57 ran it against the producer of PR #300 with that rule: 40 frames, no end, no `onLayoutNotSettled`, because step 6 resets the count at each frame sent not pending. With `measuringRounds = 1` it reached the limit once per lap, 12 times in 40 frames, and the hold's release started the next lap. Open, for #274 and the owner, not for slice 10 part B. The real cure is #183. Until then step 6 needs a rule that carries the count across a not-pending frame when a device report applied to that frame is what made the screen pending again, and the owner decides what happens after the limit for such a screen: bursts once per second, each calling `onLayoutNotSettled`, or keep the last settled frame until the component's input changes on the server. Neither rule is proven.
- A binding that composes a slot but measures it only in a later frame, or never: the first report leaves the slot out, the producer treats it as not shown, and its content arrives one round after the app first measures it.
- A component removed between revisions: its report is ignored with no call, unless it names the latest revision.
- In P53, a layout that queries its child's intrinsic size in its placement block, under a `Column(Modifier.fillMaxWidth().width(IntrinsicSize.Max))`, never finished its first layout pass in Compose 1.12.2, with or without an app component. P54 found the same under a `Row(Modifier.height(IntrinsicSize.Min))` beside a 10 by 5,000 dp `Box`, with the hole as the asking layout's child and with a plain 10 dp `Box` instead, so it does not come from the hole. The same shape inside a `LookaheadScope` was not run. The scene watchdog of ADR 0021 would report such a screen; T125 does not change it, and no slice 7 test may build either shape, since a test that hangs holds the test JVM.
- A device that never reports: the screen stays pending, and the user sees the loading state or the last shown screen. The round limit never forces a component with no report onto the screen.
- A device that lies within the checks: it moves only its own session's boxes. The producer still chooses every constraint and position, and the guard and the caps still hold.
- Deep nesting: the frame's depth limit bounds it at 31 levels (R20 section 4), so one change takes at most 35 rounds with the default `measuringRounds`, each one round trip and one document.
- 10,000 components: one first report of at most about 1.7 MB, 10,000 bindings composed off screen once, about 1 MB of records on the producer.
- A component that keeps changing size: at most 20 report messages per second from an honest device and 30 applied per second on the producer; a loop ends at the round limit and comes back at most once per second after it.
- Server content in a slot that runs an animation: the parent's input changes every frame, so its reports arrive stale; each names a newer revision and is a round, the count reaches the limit, and the app component keeps its last applied size until one second after the animation stops (step 6). The same holds for an app component whose values change faster than a round trip.
- A device change waits one round trip: with app components on screen, the document after any `DeviceChanged` or `FontVersionChanged` is pending until the device reports under the new values (ADR 0031's rule for an update that changes an app component). A screen with no app component is not affected.
- Server layouts that ask an app component for its intrinsic size are refused (`ComponentIntrinsicSize`). The common case is a divider row, `Row(Modifier.height(IntrinsicSize.Min))`, around an app component. This is a current limitation; supporting it needs the device to report intrinsic sizes, below, and is [#280](https://github.com/dev-tonholo/ssr-compose/issues/280).
- Skipped revision numbers: staleness compares revisions only by order, so a number the conflated buffer skipped changes nothing.
- Writing a hole's measurement must wake `LiveScreen` through the scene's layout invalidation, as a read while placing does (`LiveScreenWakeTest`, [ADR 0028](../../docs/adr/0028-live-session-wakes-on-its-own-scene-invalidations.md)). Unproven for a read in measure; slice 2's test proves it.
- Under fallback D, a text in slot content waits for its slot's space first, and D's slice M4 adds its rounds to the same count.
- Not run, only reasoned: that the traces of "T125: 3. Data flow" settle in the rounds given, three levels of nesting within the nesting plus 4 included. Slices 5 and 6 run them as tests; if one needs more rounds, stop and report before raising a limit.
- Defaults off the wire: `JsonMessageCodec` uses kotlinx's default `Json` (`JsonMessageCodec.kt` line 17), which leaves out a property equal to its default. Read, not run; slice 1's test pins it.
- Found by P51, outside T125: a node that is measured and never placed still appears in the semantics tree, with `layoutInfo.isPlaced` false. The producer's reader does not check it today, so server content that a custom layout measures and does not place would be sent with a box. T125's slots are always placed, so T125 is not affected; a follow-up should make the reader skip unplaced nodes, with a test.

#### T125: 7. Rejected alternatives

- Showing an update at once in the old box: ADR 0031, option 3, turned down by the owner on 2026-11-29.
- Answering an intrinsic query with the reported size: a reported size depends on the constraints the component got, so a layout that sizes itself from it can settle at a wrong size, 0 wide for the `IntrinsicSize.Max` column of "T125: 2. Interfaces and contracts" (review of PR #267).
- The device reporting intrinsic sizes for the components the producer asks: right in principle, but it needs a request flag and four more numbers per measurement on the wire, height intrinsics that depend on a width, and a way out for app components whose intrinsics throw, such as any built on `SubcomposeLayout` (`LazyColumn`, `BoxWithConstraints`). Not built in T125, so the refusal is a current limitation; [#280](https://github.com/dev-tonholo/ssr-compose/issues/280), "feat: let server layouts ask app components for their intrinsic size", adds it.
- Invalidating reports only for some `DeviceContext` fields: every field can change what an app composable measures (step 2's input), and a device change is rare, so one rule for all of them costs one round trip and leaves no field to get wrong.
- Counting only applied reports as rounds: a component whose input changes faster than a round trip never has a report applied, so the screen would stay pending until the changes stop and `onLayoutNotSettled` would never be called (review of PR #267).
- Composing slot content only once its space is reported: it saves work for slots the app does not show, but server state in a slot would start again each time the app hides and shows it, the guard could not see the components inside, and the compiler plugin's fixtures would need a fake device to see slot nesting.
- Ignoring every report for an older revision (R20 as first written): a screen that changes faster than a round trip never settles.
- The device keeping what it sent across revisions, instead of reading `measured` and `space` from the document: a report the producer ignored is never sent again.
- One message for component and text reports under D: two staleness rules in one message.
- Measuring a pending document inside the shown tree and hiding its placement: the shown screen would change before the pending one settles, against R20 invariant 8.
- A 20 per second cap per message type on the device: an honest device could send 20 viewports and 20 reports in one second, 40 against the producer's 30.

#### T125: 8. Slices

Each is tests first, one mechanism, compile and detekt on every commit, the tests the change affects while building and the full suite before the push. Sizes from the table in `.ai/agents/engineering-manager.md`.

1. The wire, small. `minWidth`, `minHeight` and `measured` on `DocumentNode.Component`, `space` on `SlotContent`, `minWidth` and `minHeight` on `SlotSpace`, the 10,000 slot spaces cap, and a min above its max failing decoding. Tests: example 3 as updated decodes exactly and round trips; a document with no component encodes as before; one failing decode per new check; 10,000 slot spaces read and 10,001 refused. Break: drop one check, or write a default.
2. The hole, medium. In `producer/internal/hole/`: `ComponentHole`, `HoleInfo`, the keys, `HoleMeasurePolicy`, `SlotLayout`, and an internal `HoleLayout` composable that `ConsumerComponent` does not call yet. Tests in a `ScreenScene`: with no report the hole is its minimum size; with one it is that size coerced into its constraints; a slot is laid out in its space, and composed before it has one; an intrinsic query answers 0 and sets `intrinsicsAsked`, also at the first layout, before any report, with `Column(Modifier.width(IntrinsicSize.Max))` holding only the hole; a hole no layout asks keeps it false; the same `Column` whose `width(IntrinsicSize.Max)` a state change drops, with the hole still composed, clears it at the next render (break: never clear), and one that keeps asking across a render that measures the hole again keeps it set (break: clear on every measure); a measurement written in a snapshot lays it out again and wakes the scene. Break per test.
3. The reader reads holes, medium. `Component` nodes with constraints, `measured` passed in, slots with and without a space; per component its input, level and whether it is inside a slot with no space; `holeCalls`. Tests: example 3's shape read from a `HoleLayout` with a report; a slot with no space is sent empty with `space = null`; the input changes when a slot's content grows and not when the hole moves, nor when a text in a slot changes and the slot's size does not. Break per test.
4. The switch, medium. `ConsumerComponent` calls `HoleLayout`; in the same commit, since a composition has one applier, `ConsumerComponentTest`, `testing/Label.kt`, `BridgeCompositionRunner.fixture.kt` and `TwoModuleBridgeTest` move to a `ScreenScene` and `holeCalls`, and `PlacedNodeContentTest` goes. The next commit deletes `ScreenApplier`, `PlacedNode` and `PlacedNodeContent`. Test first: `ConsumerComponent` reads as a `Component` node with its values. Break: drop the semantics property.
5. Measuring in `LiveScreen`, complex. `measured()`, the records, `inputSince`, staleness, pending, `ScreenFrame.Sent.pending`, the unknown id rule and the fit check of sizes and slot spaces with `onMeasurementTooLarge`. Tests: a report lays the screen out again and sends `pending = false`; example 3 from an empty document settles at revision 3; three levels stay pending until all are reported; the crossing case both ways; an unknown id is ignored, and reported only for the latest revision; a slot left out of a report holds nothing pending; a report naming a slot the component does not give keeps no space for it in the hole; several `measured` calls naming different revisions, made before one render, lay the screen out once; `contextChanged()`:
   - a report in flight across it is ignored, and a new pending frame is sent, also when every component was already `measured = false`;
   - an old report that arrives after it, before a render, is ignored;
   - three changes, each after the screen settled, each make it pending again;
   - a screen with no app component sends no new frame.
   Break: send only when the document or `pending` differs, and the report-in-flight case stays pending for ever. The per-field cases of invariant 11 belong to slice 11. Slot space fit: at density 3.5, a measurement whose slot space is 100,000 dp wide, and one whose space is 20,000 by 20,000 dp (70,000 px each side, each under the one-side limit but not together), is ignored, lays nothing out, is not held during the hold of step 6 and calls `onMeasurementTooLarge` once, while another component's valid measurement in the same call applies, as a merged release from the limiter gives them; a space of 70,000 dp wide by 100 dp tall (245,000 by 350 px), which fits, applies. Break: build the `Constraints` without the check, and the scene thread throws; check each side alone, and the 20,000 by 20,000 dp case throws; check only the first measurement of a call; refuse the whole call, and the valid measurement is lost. Size fit: at density 3.5, a 120 by 100,000 dp report (420 by 350,000 px) for a component beside a `Box(Modifier.matchParentSize())` inside a `verticalScroll` is ignored, lays nothing out and calls `onMeasurementTooLarge` once, while a 120 by 70,000 dp one (420 by 245,000 px) applies. Break: check only slot spaces, and the screen's flow fails. Records across `NotSendable`: a screen that is not sendable for a while keeps the records of its last sendable read. When it is sendable again, each unchanged component keeps its `inputSince`, so a report naming the last sent revision still applies. Break: clear the records on `NotSendable`, and that report is ignored as stale. Complex: untrusted input on the scene thread, on the path of every screen with app components.
6. The round limit, medium. The count over applied and stale reports, once per revision, the limit of nesting plus `measuringRounds`, the hold and its release after one second with a manual clock and a staleness check, the reset and end of the hold on `contextChanged()`, and `MeasuringObserver.onLayoutNotSettled`. Tests: the cases of invariant 5, including slot content that changes every frame with reports delivered one revision late; while holding, a report naming slots the component does not give holds only the given ones, and a component that leaves the read loses its held report. Also:
   - A `Column` of bounded height holding two app components, both reported in one message for revision 1. The second one's maximum changes, so revision 2 is pending with only it `measured = false`, and its report makes revision 3 the first frame sent not pending, with no `onLayoutNotSettled`. Break: leave the constraints out of the input, and revision 2 is already not pending.
   - With the scene thread held, the queue of `measured` calls stays within the bound slice 6 picks (section 4), and the latest measurement of each component still applies when the thread runs.
   Break per test; for the late reports, count only applied ones and the test never reaches the limit; queue every call, and the queue grows past the bound.
7. The guard and the caps, medium, since it now changes slice 2's hole code and `LiveScreen`'s loop as well. `OtherCatalog` from every hole, `TooManyComponents`, `ComponentIntrinsicSize` (a current limitation; its description points server developers at [#280](https://github.com/dev-tonholo/ssr-compose/issues/280)). Tests: invariants 7 and 12, and 10,001 holes. Break: skip holes in slots with no space; ignore `intrinsicsAsked`; keep it set once asked, and the screen that drops `IntrinsicSize` is never sent again.
   Also the reset fix of the `HoleMeasurePolicy` bullet, which changes slice 2's code on main:
   - `ComponentHole.measureRequests`, read in `HoleMeasurePolicy.measure` and first in `recordIntrinsicsAsked()`, and `requestMeasure()`;
   - every read giving the holes that have the mark, beside its outcome;
   - `LiveScreen` asking them to measure before its next render;
   - the mark decided after the render, as slices 7a and 7b of "T125: the intrinsic mark is decided after the render" say. It replaces the rule at cc62f9b2, where `HoleMeasurePolicy.measure` cleared the mark in a main pass measure.
   Tests, through `LiveScreen` as in `LiveScreenGuardTest`:
   - cases (a) and (b), each refused, then sent once the modifier is dropped. Break: no `requestMeasure()` before the render, and the Turbine wait times out, as the review's probe did;
   - cases (c) and (d) the same;
   - with the modifier kept, a state change to a text elsewhere renders the screen again, and it stays refused. Break: clear the mark before the render instead of asking for a measure, and the screen is sent with the 0 answer;
   - another refusal wins while a hole is marked: an image earlier in the tree beside case (b). The modifier is dropped, then the image is removed, and the screen is sent. Break: give the marked holes only with the `ComponentIntrinsicSize` refusal, and the screen stays refused;
   - a refused screen with no change after it does not render again. A `Layout` in the content counts its measures, and after `advanceUntilIdle` the count stays the same. Break: ask the holes to measure after the read instead of before the render, and the write wakes the screen every 16 ms;
   - an outer layout stops asking while a nearer one keeps asking with unchanged constraints, and the screen stays refused after the drop and after a later text change: the review's sameColumnRow (a `Column` toggling `width(IntrinsicSize.Max)` over a 5,000 dp wide `Box` and a `Row(Modifier.height(IntrinsicSize.Min))` holding the hole) and sameBox (a `Column(Modifier.fillMaxWidth())` toggling `width(IntrinsicSize.Max)` over a `Box(Modifier.width(IntrinsicSize.Max))` holding the hole). Each then drops the nearer modifier too and is sent. Break: no read in `recordIntrinsicsAsked()`, and each is sent with a maximum of 0 after the first drop, as at f0c109be (P53). If one stays refused after the second drop, slice 7 stops and reports to the system-architect;
   - the same as sameColumnRow inside `LookaheadScope`, and a layout that queries the hole in its placement block, kept (stays refused after a text change) and dropped by a state read only in that block (sent). Break: no read in `recordIntrinsicsAsked()` sends the lookahead case.
   - a `LookaheadScope` between the asking layout and the hole: `Column(Modifier.width(IntrinsicSize.Max)) { LookaheadScope { hole } }`, a `Row(Modifier.height(IntrinsicSize.Min))` holding a 10 by 40 dp `Box` and `LookaheadScope { hole }`, and a layout that asks in its placement block holding `LookaheadScope { hole }`. Each is refused at its first frame, stays refused after a text change elsewhere, and is sent once the asking stops. Break: clear the mark in a measure that saw no query before it, as at 90f88d05, and the first frame of each is sent while the layout still asks (P54).
   Slice 7 starts with these tests. If a kept case is sent, it stops and reports to the system-architect.
   Slice 5 changed `LiveScreen`'s loop and is on main (1b547132), so slice 7 rebases onto it and calls `requestMeasure()` on the marked holes right before `scene.render()`, after `awaitWork` has applied the reports.
8. `ReportLimiter`, small, with `showing(components)`. Tests: invariant 6 with a manual clock; merged reports from two revisions keep each one's revision; an unknown id in a message over the limit is not passed on; 10,000 shown components each given one slot, over the limit with 118 slots in each measurement, give out at most 10,000 slot spaces. `dropViewport()` drops a held viewport, keeps held measurements and keeps the count, so the next message over the limit in that window is still held; `takeDue()` with nothing held after the window ends starts no window. Break: drop the 31st; hold an id outside the `showing` call; hold every slot a measurement names; keep the viewport on `dropViewport()`; reset the count there.
9. The consumer session, medium. `pendingDocument`, `reportMeasurements`, the sender and its 50 ms interval, the queue emptied by a new revision, and `reportMismatch` on a pending document. Tests over `FakeConnection` in virtual time: three reports within 50 ms go out as one `ComponentMeasured`; 25 reports over one second send at most 20 messages; a report for an older revision is not sent; a pending update keeps the shown document; a mismatch in a pending document becomes the screen's problem. Break per test.
10. Measuring on the consumer, complex. `MeasuredComponent`, `MeasureCollector`, the off-screen tree in `SsrScreen` with its `isMeasurableAt` check and `reportUnreadable` for a pending revision, `slot` and `slotOrNull`, `ComponentCall` and `ComponentSlots` in `PlacedComponentScope`, `PlacedProblems`, `PlacedProblemReporter` and `PlacedReads`; then the deletion of core's `PlacedComponent`, with the compiler plugin's `PlacedComponentScopeStandIn` and `RendererCallerRunner` fixtures given their own fields. Common tests with fake bindings: a pending document draws nothing and its components are reported, measured under the node's constraints; a component measured equal to a node with `measured = true` is not reported; a slot reports its space and draws its `SlotContent` at the producer's boxes; a binding that measures no slot reports the slot left out; the shown tree stops reporting while a pending document exists; a binding is skipped when only its box changed. Also: a pending update that cannot be measured at the device's density ends the conversation as `AnswerUnreadable` and composes no off-screen tree, the same for a pending first document; a component maximum too large for `Constraints` at the density makes a document not measurable. One device test, on `emulator-5554` only, with `ANDROID_SERIAL` set: example 3 drawn, with the slot's text at its box inside the app's `Section`. A second device test pins the window limit until #287 lifts it: a binding that shows a `Dialog` from composition, in a pending update, has its dialog shown while the update is pending. Complex: the app's composables, two trees and a public API.
11. Session wiring, small, with or after T051: the routes, `ProducerLimits.measuringRounds` and `measurementsPerSecond`, `onMessageRefused` (also for `MeasuringObserver.onMeasurementTooLarge`), `onComponentFromOtherCatalog` and `onLayoutNotSettled`, a frame the session cannot read after acceptance refused without ending the session, `LiveScreen.contextChanged()` called on each `DeviceChanged` and `FontVersionChanged` before the scene takes the new values, and `ReportLimiter.showing(components)` called with the component ids of each frame, each with the names of the slots the frame gives it, read from its document, before it is sent. The session makes every `ReportLimiter` call from one coroutine, one at a time, and when `untilDue()` is not null it sets a timer for that long and then calls `takeDue()`, so merged reports apply when the next window starts even if no message follows; each `LimitedReport.Measured` goes to `LiveScreen.measured` and each `ViewportSet` to the viewport change, in the order given. On each `OpenScreen` it calls `ReportLimiter.dropViewport()` before applying that message's viewport, and keeps one limiter for the whole session, so the rate budget does not start again. Revisions must keep rising across an `OpenScreen`, as messages.md says, and slice 11 makes it so: the session gives each `LiveScreen` it opens the last revision it numbered, and the new screen numbers from there. The session also records the revision of each frame it takes to send, when it calls `showing` for it and before writing it, across `OpenScreen`, and ignores before the limiter a `ComponentMeasured` naming a later revision (step 5). Then a measurement held from the screen before names a revision older than any component of the new one and is ignored as stale, and the new screen's first `showing` call removes it. Tests in `ProducerSessionTest` (T038): the per-field cases of invariant 11, one each for `density`, `language`, `layoutDirection`, `theme`, the screen size and `FontVersionChanged`: a report measured before the change and delivered after it is ignored, and the next `Screen` is pending until a report for it arrives; a frame of 10,001 measurements is refused and reported and the session carries on; the guard in a slot gives `ScreenUnavailable`; after a `DeviceChanged` the next `Screen` of a screen with an app component is pending until a report for it arrives; over the limit, a measurement for a component that left the screen is not applied in the next window; a measurement held over the limit, with no message after it, is applied when the next window starts; a viewport held over the limit and then an `OpenScreen` with another viewport: the held one is never applied; after a second `OpenScreen`, the new screen's first `Screen` has a revision above the last one of the screen before; with a valid measurement held over the limit, a message naming a revision later than the latest `Screen` sent, for the same component, is ignored and the valid one is applied when the next window starts, and the same for a revision `LiveScreen` numbered but its buffer dropped; such a message calls no `LiveScreen.measured` and counts no round, so a later honest report still counts. Break: check after the limiter; check against the latest revision `LiveScreen` numbered. Over the limit, in one window, a valid report for one component and another message with a slot space too large for the density for a second component, both naming the same revision: when the next window starts the first applies, the second lays nothing out, and `onMessageRefused` is called once. Break: refuse the whole merged call.

Order: 1, then 2 to 4 in order, then 5 to 8 in any order, 9 at any time, 10 after 1 and 9, and 11 after T051 and slices 5 to 8. T129's contract test then runs R20's examples 2 and 3 across the wire.
#### T125: 9. Validation checklist

1. The core fields, their defaults left off the wire, their checks and both 10,000 caps exist, each with a test.
2. `ConsumerComponent` keeps its signature; its body is one hole `Layout` with `ComponentHoleKey` and one `SlotLayout` per non-null slot; slot content is composed before its space arrives.
3. The reader reads holes into `Component` nodes with minimum and maximum constraints, `measured` and each slot's `space`; a slot with no space is sent empty.
4. `LiveScreen` applies a report only on the scene thread, ignores it only for a component changed after the revision it names, refuses on its own each measurement whose size or slot space `Constraints` cannot hold at the density the scene lays out with, before applying or holding it, while the rest of the call applies, and reports an unknown id only for the latest revision, once per call. The session ignores, before the limiter, a report naming a revision later than the latest `Screen` it sent.
5. Pending follows step 3 of "T125: 3. Data flow", and a slot left out of a report holds nothing pending.
6. The round limit is the nesting plus `measuringRounds`, counts only once every component has a report, counts applied and stale reports once per revision, resets on a device or font version change, holds after it, and releases one second after the last report, with an injected clock, dropping held reports that went stale.
7. `ReportLimiter` never drops a measurement for a component of the latest `showing` call, holds only those ids, only the slot spaces of the slots that call gives them, and one viewport, removes ids and slots that leave, holds nothing over the limit before the first `showing` call, and drops its held viewport on `dropViewport()` without resetting its count.
8. The guard checks every hole, `OtherCatalog` carries the component and the bridge's version, and more than 10,000 components or slots, or an intrinsic query on a hole, is not sendable. A screen that stops asking is sent again, also when the hole's constraints do not change, since `LiveScreen` asks every marked hole to measure before each render. A screen where any layout still asks stays refused, except for a layout that queries inside `Snapshot.withoutReadObservation` as accepted in the `HoleMeasurePolicy` bullet, also when an outer one stopped, since the hole's intrinsic functions read the same counter and every asking layout runs again. The mark is never cleared inside `measure`: it clears only when a whole render after a request measured the hole in the main pass with no query (review points 1 to 9 of "T125: the intrinsic mark is decided after the render").
8b. The measuring context is part of every component's input and rises on each `DeviceChanged` and `FontVersionChanged` (invariant 11).
9. The consumer measures only the latest document it holds, under the node's constraints, compares in whole pixels against `measured` and `space`, reports at most once per frame, and sends at most 20 report messages per second in all.
10. The off-screen tree places nothing and clears its semantics; `MeasuredComponent` and the slot place only at 0, 0; rule 14's grep finds nothing.
11. `PlacedComponentScope` equality covers the name, values, callbacks and slot names only, and `slot` and `slotOrNull` follow the strict and `OrNull` read rules.
12. Invariant 10 holds.
13. The principle I gate below holds.

#### T125: the intrinsic mark is decided after the render (slice 7, #275)

Designed on 2026-12-04, after three reviews each found a new layout shape in the recovery. This section is the one rule for the mark. Where older text of the `HoleMeasurePolicy` bullet, slice 7 or the probes describes `askedSinceMeasure`, it is history.

##### What it achieves

- Refuse: while any layout that Compose runs again on a state write still asks a hole for an intrinsic size, the screen is not sent.
- Recover: once nothing asks, and Compose measures the hole in the main pass, the next frame is sent.
- The rule no longer depends on how many times, or in which order, Compose measures the hole or runs a query inside one render. That dependence is what every review finding had in common.

##### Verdict on the rule at cc62f9b2 (fix 3)

Patched, not proven sound. It decides inside `measure`: a main pass measure with no query since the last main pass measure clears the mark. A measure cannot know whether a query comes later in the same render, and one query followed by two measures clears the mark while the layout still uses the 0 answer. Review 3 found one such pair (a lookahead measure, then a main measure). Fix 3 removed that pair by not counting the lookahead measure, but the rule still clears on any second main pass measure with no query between. I found no layout that does this in the main pass by reading, since Compose's own bookkeeping usually runs the asking layout again (`invalidateIntrinsicsParent`), but that bookkeeping is the same one that failed in review 2 when an intermediate node kept a stale usage. So fix 3 is right on every shape run, and nothing shows it is right on the next one.

##### The rule

`ComponentHole` keeps three plain flags and the existing `measureRequests` snapshot counter:

- `asked`: a query was ever recorded and not yet cleared.
- `askedSinceRequest`: a query ran since the last `requestMeasure()`.
- `measuredSinceRequest`: a main pass measure of the hole ran since the last `requestMeasure()`.

`intrinsicsAsked` becomes a computed, read-only property: `asked && (askedSinceRequest || !measuredSinceRequest)`.

- Each of the four intrinsic functions calls `hole.recordIntrinsicQuery()`: read the counter, set `asked` and `askedSinceRequest`, answer 0.
- `measure` calls `hole.recordMeasure(isLookingAhead)`: read the counter in both passes, and set `measuredSinceRequest` only when `isLookingAhead` is false.
- `requestMeasure()` first stores `asked = intrinsicsAsked`, then sets both "since request" flags to false, then raises the counter.
- `LiveScreen` stays as it is: before each render it calls `requestMeasure()` on every hole its last read gave as marked, in one mutable snapshot. The reader stays as it is: it reads `intrinsicsAsked` after the render.

In words: a marked hole stays marked through a render unless, in that whole render, the hole was measured in the main pass and no query reached it. Nothing is cleared inside `measure`. A hole that was never the subject of a request is marked from its first query on.

##### Why it works

The Compose 1.12.2 facts it rests on (files in `.crew/reviews/275-design-pack/compose-ui-1.12.2/`):

1. Every measure block, placement block and layout modifier placement runs inside a read observation scope of its own node, in the main pass and in the lookahead pass (`MeasurePassDelegate.kt` 231, 456, 689; `LookaheadPassDelegate.kt` 275, 467, 606). A write to a state read there asks that node to measure or place again (`OwnerSnapshotObserver.kt` 33 to 73).
2. An intrinsic query opens no scope (`MeasurePassDelegate.kt` 730 to 807: it calls `onIntrinsicsQueried()` and the coordinator, nothing else). So the counter read inside the hole's intrinsic function is recorded against the node whose block is running, which is the layout that asked.
3. A node asked to measure again runs in the next pass when it is placed, or when a chain of parents that use its size reaches a placed node (`MeasureAndLayoutDelegate.kt` 220 to 238 and 826 to 852).
4. A lookahead measure request also marks the main measure (`MeasureAndLayoutDelegate.kt` 168 and 169).

The argument:

- A layout "still asks" when the latest run of one of its blocks queried the hole. That run read the counter (fact 2), so the next `requestMeasure()` asks that node to run the block again (fact 1).
- If the block runs again in the render, it either queries again, and `askedSinceRequest` keeps the mark whatever the order or count of the hole's measures, or it does not query, and then that layout really stopped.
- If the block does not run in the render, the node is not placed and no placed node uses its size (fact 3). The hole is below that node. For the hole to be measured in the main pass it needs to be placed, or to reach a placed node through parents that use its size. Both go through the asking node: an unplaced node's subtree is unplaced, and a chain that passes the asking node makes the asking node run too. The one exception is a layout that asked only in its placement block and is no longer placed: the hole can be measured without that block running, and the mark clears. That is correct, since a block that does not run places nothing in the document, and when the node is placed again its block runs and queries again.
- So the mark clears only when no observed layout still asks. And it clears whenever nothing asks and the hole is measured in the main pass, which the counter read in `measure` causes for a hole that is placed or whose size a placed parent uses.

What it still depends on, each named so a Compose upgrade can check it:

- Facts 1 and 2: reads in an intrinsic function are recorded against the asking layout. Seen in the source, not documented API. Pinned by the nested tests (sameColumnRow, sameBox).
- Fact 3 as used above. Pinned by the unplaced tests of the table.
- Layout runs only inside `scene.render()`, between the request and the read. True in `LiveScreen` today.

##### Compose 1.13.0

Checked on 2026-12-04 against the Compose Multiplatform 1.13.0 sources (`.crew/reviews/275-design-pack/compose-ui-1.13.0/` and `foundation-layout-1.13.0/`) and by probe P56. The rule holds as written. No change to the rule, the flags or the argument.

The four facts, with their 1.13.0 lines. The code is the same as in 1.12.2 and only the line numbers moved:

1. The read observation scopes: `MeasurePassDelegate.kt` 233, 458, 691; `LookaheadPassDelegate.kt` 276, 474, 613. `OwnerSnapshotObserver.kt` did not change (33 to 73).
2. An intrinsic query opens no scope: `MeasurePassDelegate.kt` 732 to 809, and `LookaheadPassDelegate.kt` 647 to 667 for the lookahead pass.
3. `MeasureAndLayoutDelegate.kt` 220 to 238 and 835 to 861. The only change in the file is a new `onNodeDeactivated` (830), which drops a deactivated node from the relayout list and is not on the rule's path.
4. `MeasureAndLayoutDelegate.kt` 168 and 169, unchanged.

`invalidateIntrinsicsParent` is at `LayoutNode.kt` 1110 to 1125 and `MeasurePassDelegate.kt` 929 to 945, unchanged. `MeasureScope.isLookingAhead` still compiles and the three `LookaheadScope` tests pass on 1.13.0; its source file is not in the pack, so that is proven by the run and not by reading.

One Compose change matters to the tests, not to the rule. `Modifier.width(IntrinsicSize)` and `Modifier.height(IntrinsicSize)` no longer ask their content when the incoming constraints already fix that side (`Intrinsic.kt` 180 to 182 and 244 to 246). So `Modifier.fillMaxWidth().width(IntrinsicSize.Max)` under a bounded width asks nothing on 1.13.0, the hole is measured under the real width, no 0 answer is used, and the screen is sent from the first frame. That is the right result under the rule: nothing asks, so nothing is refused. On 1.12.2 the same shape asks and is refused.

What this means for the tests when the project moves to 1.13.0:

- `FullWidthColumn` in `LiveScreenIntrinsicResetTest` (`fillMaxWidth().width(IntrinsicSize.Max)`) stops being an asking shape. Two tests that expect a refusal from it fail on 1.13.0: "given a refused full width Column, when its intrinsic width is dropped, then the screen is sent" and "given a refused screen that keeps asking, when a text elsewhere changes, then it stays refused". They need an asking shape whose incoming width is not fixed, or a custom layout that calls the intrinsic function itself.
- In sameBox the outer `fillMaxWidth().width(IntrinsicSize.Max)` no longer asks either. The test still passes, but on 1.13.0 it has one asking layout, not two. The nested case then rests on sameColumnRow and the nested askers in a `LookaheadScope`.
- Slices 7a and 7b must not use `IntrinsicSize` under fixed incoming constraints as an asking shape. A custom layout or `Modifier.layout` that calls `minIntrinsicWidth` asks on both versions.

Upgrade check, to run on every Compose version change: `./gradlew :producer:test --tests "*LiveScreenIntrinsicResetTest" --tests "*ComponentIntrinsicRefusalTest" --tests "*HoleIntrinsicsTest"`. The tests that pin each fact:

- Facts 1 and 2: sameColumnRow, the nested askers in a `LookaheadScope`, and both placement block tests. If a read in an intrinsic function stops being recorded against the asking layout, they send while asking.
- Fact 3: the four "is dropped, then sent" cases with unchanged constraints, and the unplaced tests of slice 7b once built.
- Fact 4 and `isLookingAhead`: the three tests with a `LookaheadScope` between the asking layout and the hole.
- A shape that stops asking, like the one above, shows as a "refused" test that gets a sent frame. Read `Intrinsic.kt` before judging it a rule failure.

##### Compared with the alternatives

| Rule | Never sends while asking | Recovers | Depends on | Cost |
|---|---|---|---|---|
| This rule: decide after the render | Yes, for every layout Compose observes | Yes, when the hole is measured in the main pass | Facts 1 to 3 | About 15 changed lines in two files, one changed test; no API or wire change |
| Fix 3 (cc62f9b2): decide inside a main pass measure | On every shape run; not shown beyond them | Yes | Facts 1 to 3, plus the order and count of hole measures and queries in a render | Built; each review so far found a new shape |
| Sticky mark until the screen is opened again | Yes, with no dependence on Compose at all | No, while the hole stays composed | Nothing | Reverses the owner's decision of 2026-11-30; cases (a) to (d) stay unavailable |
| Clear the mark at the request, set it on a query | No: an asking layout that does not run in the render is sent | Yes | Every asking layout runs in every render | Turned down: fails toward sending a 0 |
| Force the whole tree to measure before the render | Yes | Yes | An internal Compose API (none is public), or a density flip that costs a full recomposition and two renders | Turned down |
| Bring #280 forward | The refusal goes away | Not needed | A wire change, device work, and a way out for `SubcomposeLayout` | Large; an owner decision; not needed to close slice 7 |

##### Edge cases

| Case | What happens | Status |
|---|---|---|
| A layout queries inside `Snapshot.withoutReadObservation` | Not run again by the request; if the hole is measured, the screen is sent with the 0 answer | Accepted by the owner on 2026-11-30; read, not run |
| A marked hole that Compose never measures in the main pass again (not placed, and no placed parent uses its size) | Stays refused until it is measured or leaves the composition. The milder failure | Read, not run |
| A layout that asked only in its placement block and is no longer placed | The mark can clear; nothing of that block is in the document; a later placement queries again | Read, not run |
| Two layouts ask one hole, one stops | The other runs again on the request and queries; stays refused | Test (sameColumnRow, sameBox) |
| One layout asks two holes | Each hole has its own counter and flags | Test to add |
| A hole moved by movable content, or a node reused | The flags live in the `ComponentHole`, which moves with the hole. Under a new parent the request measures it; an asking parent queries, another does not | Unproven; test to add |
| A hole that leaves the composition | Its `ComponentHole` is dropped with it; no read gives it as marked | Covered by the reader walk |
| A query from the lookahead pass only, or the main pass only | Any query sets both flags | Test (fix 3's lookahead cases) |
| A refused screen with no other change | The request is written in the same loop turn as the render, so nothing wakes the screen | Test (exists) |
| 10,000 marked holes | One snapshot with 10,000 writes per render, as today | Unchanged |
| The hanging shapes (a placement block query under `Row(Modifier.height(IntrinsicSize.Min))` beside a very tall sibling, or under `Column(Modifier.fillMaxWidth().width(IntrinsicSize.Max))`) | Compose never finishes the first layout, with or without a hole. Not part of this rule; the scene watchdog of ADR 0021 reports it | No test may build them |
| An outer `IntrinsicSize` over a `SubcomposeLayout` or `BoxWithConstraints` holding the hole | Compose throws before the hole is asked (P53) | Not a case |

##### How to test it

Every way Compose can query or measure a hole. "Test" means a test in the named class at cc62f9b2 or one this design adds; "probe" means P55 below; "unproven" means read only.

| Way | Expected | Status |
|---|---|---|
| Query from a measure block, main pass (`IntrinsicSize` on `Column`, `Row`, `Box`, a custom layout) | Refused at the first frame; sent after the drop | Test, `LiveScreenIntrinsicResetTest` and `ComponentIntrinsicRefusalTest`; probe |
| Query from a placement block | Refused, stays refused after a text change, sent after the drop | Test; probe |
| Query from a layout modifier (`Modifier.layout { }` calling `minIntrinsicWidth`) | The same | Test to add (slice 7b) |
| Query routed through the lookahead pass (`LookaheadScope` between the asker and the hole) | The same | Test (three cases); probe |
| Asker inside a `LookaheadScope` | The same | Test (nested askers in a scope); probe |
| Nested askers, outer stops, nearer keeps the same constraints | Stays refused, sent after the second drop | Test (sameColumnRow, sameBox); probe |
| Constraints unchanged after the drop, cases (a) to (d) | Sent | Test; probe |
| Asker inside `BoxWithConstraints` (subcomposition) | Refused, then sent | P53 ran it on fix 2; test to add (slice 7b) |
| `BoxWithConstraints` or `SubcomposeLayout` between the asker and the hole | Compose throws | Not a case |
| Asker measured by its parent and not placed | Stays refused while asking, sent after the drop | P53 ran it on fix 2; test to add (slice 7b) |
| Hole measured by its parent and not placed | Refused; after the drop it is sent or stays refused, and must never be sent while asking | Test, `LiveScreenIntrinsicResetTest` (slice 7): "given a placed layout that asks a hole it measures and never places, when text changes, then it stays refused". After the asking stopped, the screen came back in one run on 1.12.2; the design does not promise that, so the test does not assert it |
| Two main pass measures of the hole after one query in a render | Stays refused | Unit test to add (slice 7a) on `ComponentHole`: query, measure, measure with no request gives `intrinsicsAsked` true |
| A lookahead measure then a main measure after one query | Stays refused | Test (review 3's shapes); probe |
| Movable content moving the hole from an asker to a plain parent | Sent | Unproven; test to add (slice 7b) |
| A text change elsewhere while still asking | Stays refused | Test |
| Another refusal wins, then both causes go | Sent | Test |
| Idle refused screen | Not measured again | Test |
| The hanging shapes | Never built | Excluded |

##### How to review the implementation

1. `ComponentHole.intrinsicsAsked` has no setter outside the class, and is `asked && (askedSinceRequest || !measuredSinceRequest)`.
2. `HoleMeasurePolicy.measure` writes no flag that can clear the mark. It calls `recordMeasure(isLookingAhead)` and nothing else about the mark. `askedSinceMeasure` is gone from the code.
3. `recordMeasure` reads the counter in both passes and sets `measuredSinceRequest` only in the main pass.
4. All four intrinsic functions go through `recordIntrinsicQuery()`, which reads the counter before it sets the flags.
5. `requestMeasure()` stores `asked = intrinsicsAsked` before it resets the two flags, and raises the counter last.
6. `LiveScreen` calls `requestMeasure()` only before `scene.render()`, in one mutable snapshot, and only on the holes of the last read. No other caller exists in main code.
7. The reader and `holeCalls` read `intrinsicsAsked` only after the render, and never inside `WatchedReads` through snapshot state (the flags are plain fields, so reading them wakes nothing).
8. No test builds a hanging shape, and every new `LiveScreen` test has a time limit.
9. Break checks: make `recordMeasure` clear `asked` when `askedSinceRequest` is false. Only the `ComponentHole` unit test "given a query then a request, when only a lookahead measure follows, then intrinsicsAsked is true" fails, and no LiveScreen test can see the change, since a query always sets `askedSinceRequest`, so in any layout that really asks the query runs before the measure; drop the counter read in `recordIntrinsicQuery()`, and sameColumnRow and sameBox are sent; drop the request in `LiveScreen`, and cases (a) to (d) time out.

##### Slices

Slice 7a, the rule. One mechanism: the mark is decided from the whole render. Small.

1. Tests first, in `HoleIntrinsicsTest`:
   - change "when intrinsic width is dropped and re-measured, then intrinsicsAsked clears" to call `Snapshot.withMutableSnapshot { hole.requestMeasure() }` before the second render;
   - add: given a marked hole, when it is rendered again with the asking dropped and no request, then `intrinsicsAsked` stays true;
   - add, on `ComponentHole` alone with no scene: given a query then two main measures with no request, then `intrinsicsAsked` is true; given a request then a main measure, then false; given a request then a lookahead measure only, then true; given a request, a main measure and then a query, then true; given a cleared hole and a second request with no measure, then false.
2. `ComponentHole`: replace the public `intrinsicsAsked` and `askedSinceMeasure` fields with the three private flags, the computed `intrinsicsAsked`, `recordIntrinsicQuery()`, `recordMeasure(isLookingAhead: Boolean)` and the new `requestMeasure()`. `observeMeasureRequests()` becomes private. Update the KDoc to the rule above, in two sentences.
3. `HoleMeasurePolicy`: `measure` starts with `hole.recordMeasure(isLookingAhead = isLookingAhead)` in place of the block that clears; `recordIntrinsicsAsked()` calls `hole.recordIntrinsicQuery()` and returns 0.
4. No change to `LiveScreen`, `ScreenReader`, `ScreenRead` or `HoleCall`.
5. Run `./gradlew :producer:test`. Every test of `LiveScreenIntrinsicResetTest`, `LiveScreenGuardTest` and `ComponentIntrinsicRefusalTest` must pass unchanged. If one fails, stop and report to the system-architect.
6. Fold into the slice 7 commits per the rebase merge rule.

Slice 7b, the untried shapes. Tests only, in `LiveScreenIntrinsicResetTest`, each with the file's existing time limit and helper. Small.

1. A `Box(Modifier.layout { measurable, constraints -> ... })` whose block calls `measurable.minIntrinsicWidth(constraints.maxHeight)` while a state says so, holding the hole: refused, refused after a text change, sent after the state drops the query.
2. `BoxWithConstraints { Column(Modifier.width(IntrinsicSize.Max)) { hole } }`: the same three steps.
3. A custom layout that measures a `Column(Modifier.width(IntrinsicSize.Max)) { hole }` and does not place it: refused, refused after a text change. After the drop, assert only that no frame was sent before the drop.
4. One `Column(Modifier.width(IntrinsicSize.Max))` holding two holes: refused; sent after the drop.
5. `movableContentOf { hole }` shown under a `Column(Modifier.width(IntrinsicSize.Max))`, then moved by a state change under a plain `Column`: refused, then sent.

For each: if a frame is sent while a layout still asks, stop and report to the system-architect; do not change the rule. If a "sent" step times out, report it too; it is the milder failure and may be recorded as a limit.

##### Probe

P55 is recorded under "Probes".

#### T125: principle I gate

1. The producer owns arrangement. A hole is a node of the producer's own Compose layout: its parent's measure policy gives it constraints and places it, and the reader sends that box. The device sends only a component's width and height and the constraints of each slot it shows, from the component's own top-left corner; no position, no order and nothing about another node.
2. A screen with no app component renders (rule 15 of [the architecture rules](../../.ai/rules/architecture.md)). It has no hole, so it is never pending and is sent not pending at its first revision, and the consumer composes no off-screen tree (invariant 9). `ComponentBindings {}` stays valid. A slot that accepts any or producer content keeps receiving server-rendered content, now laid out in the space the app gives it.
3. Nothing makes the catalog the only content (rule 14). No wire type holds only app components: a `Component` is one node case of five, a slot holds a `SlotContent` of any nodes, and the caps bound app components without making them the content. The guard keeps every component in the session's catalog (rule 7).
4. The consumer measures and reports, and positions nothing. `MeasuredComponent` places the app's content at the top-left corner of the box the producer gave, the slot draws server content at the producer's boxes through `PlacedNodes`, and the off-screen tree places nothing (invariant 1).

#### T125: changes to tasks.md for the engineering-manager

tasks.md is outside the system-architect's scope, so these are proposed only:

- T125: point to this section and ADR 0031, list slices 1 to 11, and say that slice 11 lands with or after T051.
- T051: unless T125's slice 11 does it, route `ComponentMeasured` through `ReportLimiter` into `LiveScreen.measured`, after ignoring one that names a revision later than the latest `Screen` sent, call `ReportLimiter.showing(components)` before each frame and `ReportLimiter.dropViewport()` on each `OpenScreen` and `LiveScreen.contextChanged()` on each `DeviceChanged` and `FontVersionChanged`, map `ScreenFrame.OtherCatalog`, add `onMessageRefused`, and refuse and report a frame it cannot read after acceptance without ending the session.
- T038: `ProducerSessionTest` takes ADR 0031's stale report rule in place of "one for an older revision is ignored".
- T040: `ConsumerSessionTest` sends `ComponentMeasured` for the latest revision it holds, at most 20 report messages per second.
- T072 to T074, T077 and T078: delivered by slices 2 to 4 and 10; a given slot with no space is sent empty with `space = null`, and `slotOrNull` is the path to the app's default.
- T129: the contract test runs examples 2 and 3 as updated.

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

Run on 2026-11-20. P1 to P3 in a throwaway worktree of c352229a with a test in `core/src/jvmTest` (`./gradlew :core:jvmTest --tests dev.tonholo.ssrcompose.core.probe.ProbeTest --configuration-cache`, exit 0), and a producer probe (`./gradlew :producer:test --tests dev.tonholo.ssrcompose.producer.probe.ProbeTest --configuration-cache`, exit 0). P4 to P9 and P11 in a throwaway Gradle project outside the repository: Kotlin 2.4.21, Compose Multiplatform 1.12.2 desktop (`ui-desktop`, `foundation-desktop`), `skiko-awt-runtime-macos-arm64` 0.150.2, JVM 17 with `-Djava.awt.headless=true`, on macOS arm64, run by `./gradlew -p <probe> test` (exit 0). Both were removed afterwards.

- P1: a sealed node tree with a nested slot encodes to `{"content":{"type":"Column","modifier":[...],"children":[{"type":"Text","text":"Hello"},{"type":"Component","name":"Card","slots":{"content":[...]}}]}}` and decodes back equal.
- P2: with `exceedsNestingDepth`, a tree of n nested layout nodes needs 2n + 2 levels and n nested slots 3n + 2.
- P3: 1,000 rows of a layout node holding a text and a component is 183,932 bytes of JSON; encoding and decoding it took 2.56 ms on average over 100 runs, and comparing two equal decoded copies 0.21 ms.
- P4: real `Column`, `Row`, `Box`, `BasicText`, `padding`, `size`, `fillMaxWidth`, `background` and `weight` laid out in `ImageComposeScene(1440, 3120, Density(3.5f, 1f))`: padding 16 dp gave 56 px, a 40 dp box 140 px, and a long text wrapped. A state change from 1 to 3 rows laid them out at 0, 33 and 66 px. The first scene took 434 ms to create and 117 ms to render in a cold JVM; 50 later frames took 5.5 ms each.
- P5: with `isDebugInspectorInfoEnabled = true`, the unmerged semantics tree held a `Box` with `size`, `background[color, shape]` and `border[width, color, shape]`, and two texts, one with `clickable[enabled, onClick, onClickLabel, role]`, each with its size and `boundsInRoot`. `Column` and `Row` did not appear.
- P6: a `Column` with a background appeared; a `Box` with only padding, a `Spacer`, an empty sized `Box` and a `Column` with only padding did not; their texts did. A `verticalScroll` column composed all 20 rows and appeared as a `scroll` node; a `LazyColumn` of 1,000 items composed 7.
- P7: 100 scenes of 50 text rows at 1080 by 2400 px took 22.7 ms each and 297 KB of heap each, once warm. Native memory was not measured.
- P8: `Font(identity, data, weight)` loaded TTF files from bytes; one text in a 200 dp box measured 147, 148 and 144 px high with the default font, Arial and Georgia. Ten bytes that are not a font loaded and rendered with the default font, with no error.
- P9: compiling the probes reported no warning, so `ImageComposeScene`, `semanticsOwners`, `SemanticsNode.layoutInfo`, `ModifierInfo` and `InspectableValue` need no opt-in. `ImageComposeScene` takes a `CoroutineContext`. Corrected on 2026-11-20 in slice 3: the constructor and the setter that take a `LayoutDirection` are `@ExperimentalComposeUiApi`, so the direction goes through `LocalLayoutDirection` at the root of the content. `LayoutInfo` has no public list of children; the full layout tree is only in the internal `LayoutNode`.
- P11: in the same project, a text inside a `Box` with a background and padding is a child of that box in the semantics tree; custom `SemanticsPropertyKey`s set on a `Layout` and on a slot `Layout` inside it are readable, with the slot under the hole and its text under the slot; running `SemanticsActions.OnClick` from the semantics ran the `clickable` lambda; `TextLayoutResult.layoutInput.style` gave `fontSize` 18 sp and a `FontFamily` whose loaded font has the identity `arial`, while a text with no size gave `Unspecified`; `FontMgr.default.makeFromData` gave a typeface for Arial and null for 10 bytes that are not a font. The background box's `boundsInRoot` started 8 px down, inside its 4 dp padding at density 2.
- P12: on 2026-11-20, in a throwaway Gradle project outside the repository (Kotlin 2.4.21 JVM, `kotlin { abiValidation { } }`, `./gradlew updateKotlinAbi`, exit 0, removed afterwards), the reference dump was written to `api/<module>.api`. A public function with a parameter of a public class `ScreenDocument`, its signature over several source lines, appeared as `direct (ILprobe/ScreenDocument;)V`, but `generic(documents: List<ScreenDocument>)` appeared as `generic (Ljava/util/List;)V`, a return type `List<ScreenDocument>` as `()Ljava/util/List;`, and a property `Map<String, ScreenDocument>` as `()Ljava/util/Map;`: the JVM dump erases type arguments. In the same project, `kotlin-metadata-jvm` 2.4.21 (`KotlinClassMetadata.readStrict`) gave `[kotlin/collections/List, probe/ScreenDocument]` for the parameter and the return, `[kotlin/collections/Map, kotlin/String, probe/ScreenDocument]` for the property, and visibility `INTERNAL` for an internal function, so a metadata walk catches every case.
- P10: a consumer device test that draws a node tree with foundation, and the existing `ScreenProblemMessageTest`, both failed on a physical Pixel 7 Pro with Android 17, where they should never have been run (device work belongs on `emulator-5554` only), with `NoSuchMethodException: android.hardware.input.InputManager.getInstance` from Espresso. Consumer drawing was not checked on a device.
- P13 to P20 ran on 2026-11-21 on macOS arm64 with 12 cores, in throwaway Gradle projects outside the repository (Kotlin 2.4.21, Compose Multiplatform 1.12.2 desktop, `skiko-awt-runtime-macos-arm64` 0.150.2, tests on JBR 17 with `-Djava.awt.headless=true`, run by `./gradlew -p <probe> test`), removed afterwards. Other work loaded the machine: an earlier pass at a load average of 70 to 100 gave timings that contradicted each other and is not used; P17 to P19 report CPU time per thread and the load average.
- P13: the 1.12.2 sources hold process-wide state with no lock: `classToKindSetMap` (`NodeKind.kt` line 214, written in `calculateNodeKindSetFrom`), `graphicsLayerScope`, `tmpLayerPositionalProperties` and `tmpMatrix` in `NodeCoordinator`'s companion object (lines 1649 to 1654), and `reusableGraphicsLayerScope` (`GraphicsLayerModifier.kt` line 825). `FrameRecomposer` creates its own `Recomposer` (line 88) and runs `runRecomposeAndApplyChanges()` (line 114); `LayoutNode` is `internal` (`LayoutNode.kt` line 74).
- P14: 100 scenes of 5 rows, each created, rendered, changed, rendered, read and closed on a pool of 12 threads with no lock. In a fresh JVM, 1 of 3 runs hung (no result in 60 seconds) and 2 passed. After running each scene once on one thread, 5 of 5 runs in the same JVM passed with no error and every read equal to the one-thread read.
- P15: each screen on `Dispatchers.Default.limitedParallelism(1)` with a process-wide `synchronized` lock, as T122 part B built it. With one composition blocked inside the lock and 24 screens waiting, a coroutine launched on `Dispatchers.Default` did not run within 3 seconds on 12 cores, and ran once the composition was released. A first version that waited for it with `withContext` and a timeout did not return in 15 minutes and was stopped.
- P16: three screens on one single-thread executor that was also their `coroutineContext`. While one screen's `LaunchedEffect` slept 1.5 seconds inside `withContext(Dispatchers.IO)`, another screen showed two changes in 21.8 ms, and the effect finished later. While a third screen's composition slept 1.5 seconds, the two changes took 1,506 ms.
- P17: 50 screens of 50 rows, created, then changed and rendered 10 times each, in three passes in alternating order at a load average of 16 to 25. One thread: 2.31 to 2.47 ms per frame (2.24 to 2.36 ms of CPU), 20.2 to 22.3 ms per new screen (6.2 to 7.0 ms of CPU). The same work on 12 threads behind one lock: 2.34 to 2.55 ms per frame (2.30 to 2.47 ms of CPU), 21.1 to 22.3 ms per new screen.
- P18: lanes, each a child-first class loader for `androidx.*` and the probe's screen code, sharing Skiko, Kotlin and kotlinx.coroutines, each on its own thread with no lock, in the same passes as P17. Per lane, 1 lane: 2.23 to 2.54 ms per frame (2.23 to 2.43 ms of CPU); 2 lanes: 2.71 to 3.03 ms (2.67 to 2.82 ms of CPU); 4 lanes: 6.91 to 7.93 ms (4.85 to 5.47 ms of CPU). New screens took 20, 28 and 55 ms of wall time per lane. Each lane added about 10.7 MB of metaspace and loaded its own `NodeKindKt`; the 6 runs with 2 or 4 lanes had no error. With one lane blocked in a recomposition, a screen in another lane showed two changes in 12.1 ms.
- P19: one JVM alone: 2.22 to 2.33 ms per frame (2.15 to 2.27 ms of CPU). Four JVMs at once, at a load average of 21: 4.03 to 4.39 ms per frame each (3.58 to 3.78 ms of CPU).
- P20: AGP 9.5.1 with an included-build plugin compiled against `com.android.tools.build:gradle-api:9.5.1` with `compileOnly`, reacting to each Android plugin id with `pluginManager.withPlugin` and using the typed extensions, applied in the same `plugins {}` block as AGP, with AGP declared in the root with `apply false` (`./gradlew -p <probe> :app:assembleDebug :app:testDebugUnitTest :jvm:assemble :kmplib:assemble`, exit 0). `sources.res`, `resources` and `assets` were present for `com.android.application` and `com.android.library`; for `com.android.kotlin.multiplatform.library` (variant `androidMain`) only `resources` was. A file added through `sources.resources?.addGeneratedSourceDirectory` was in the APK, an app host test read it from the class loader as one copy, and the multiplatform library put it in its AAR's `classes.jar`. With a library writing the same path, AGP warned "More than one file was found with OS independent path" and that future versions will throw an error. A plain JVM module in a build with no AGP applied the plugin with no error and could not see AGP classes ([ADR 0022](../../docs/adr/0022-android-variant-api-for-generated-resources.md)).
- P21 and P22 ran on 2026-11-26 on macOS arm64, in a copy of branch `test/194/text-gate-server` at 6e449de7 made with `git archive`, outside the repository, with the wiring of [ADR 0024](../../docs/adr/0024-text-gate-producer-half-in-contract-tests-jvm.md): a `jvm()` target on `contract-tests`, `:compiler-plugin` on `kotlinCompilerPluginClasspathJvmTest` with `mode=producer` and `-Xcompiler-plugin-order=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin`, and a test fixture in `producer` that measures through `ScreenScene`. No device command ran: the permission settings of the run refused `adb devices`.
- P21: `./gradlew -p <copy> :contract-tests:jvmTest` (exit 0, the probe printed instead of asserting) replayed the 60 rows of PR #212's emulator file. The server text was `BasicText` in a 200 dp box with the row's font, weight and size, rewritten by the plugin. The curve was Compose's table for font scale 1.3 (8, 10, 12, 14, 18, 20, 24, 30 and 100 sp to 10.4, 13, 15.6, 18.8, 21.6, 23.2, 26.4, 30 and 100 dp) and a straight line for font scale 1, since the file holds no curve; `density * curve.spToDp(size)` matched every row's `fontSizeInPx` to 0.001 px. Roboto was the producer's bundled family and Open Sans `Font(identity, data)` from `ph-fonts-open-sans` 5.0.4, which Skia read. Every text carried the mark, every Roboto row read as a document, and every Open Sans row gave `UnknownFontFamily`, as the reader does until T128. 10 of 60 rows missed the rule; the numbers are in "Text gate (T123)", "Results". Each failing row with equal line counts is a whole number of pixels per line on both sides, height divided by line count: Roboto at 24 sp and font scale 1 is 73 px per line on the device and 74 px on the producer, and Open Sans at 16 sp and font scale 1.3 is 73 px on the device and 72 px on the producer. In the same run, "Καλημέρα κόσμε" in Roboto at 24 sp and font scale 1.3 was 525.9 px wide on one line, in a box of 525 px.
- P22: in the same copy, `./gradlew -p <copy> :contract-tests:compileTestKotlinJvm -Pprobe.order=compose-first` failed with `PLUGIN_ORDER` and the message to pass the order flag (exit 1); with the Compose id misspelled in the order flag (`...plugins.kotlinx`), `:contract-tests:jvmTest` compiled and every one of the 60 texts still carried the mark (exit 0), and with no order flag at all `:contract-tests:compileTestKotlinJvm` compiled (exit 0), so the default order of this build puts the SSR plugin first and a wrong id is ignored without an error; `:contract-tests:testAndroidHostTest :contract-tests:assembleAndroidDeviceTest :producer:test` passed (exit 0); `:contract-tests:jvmTest :producer:verifyMavenPublications --configuration-cache` passed (exit 0). `dependencyInsight` on `:contract-tests:androidHostTestRuntimeClasspath` picked `androidRuntimeElements-published` for `org.jetbrains.compose.ui:ui`, also for `:producer`'s, and found no `org.jetbrains.skiko`. `shasum -a 256` of `fonts/ttf/Roboto/Roboto-Regular.ttf` in `ph-fonts-roboto` 5.0.4, the producer's bundled file, gave `7277cfb805def6410f317129b8e1f78bdd47d1a4e24c233077d06e88a36e57ae`, and of `fonts/ttf/OpenSans/OpenSans-Regular.ttf` in `ph-fonts-open-sans` 5.0.4 gave `c53aceea2dcf5b4098099c0c4d0a061d17e178a049317b42a422b1a9f7f8eb59`, the `fontSha256` of the device file's 30 Roboto and 30 Open Sans rows. `javap` on `ui-unit-android` 1.12.1 showed `Density(Context)` building a `DensityWithConverter` from Compose's own `FontScaleConverterFactory.forScale`, in that artifact.
- P23 to P25 ran on 2026-11-26 on macOS arm64 in the same copy, as producer tests in `producer/src/test` (`./gradlew -p <copy> :producer:test --tests <probe class>`, exit 0 each, results written to a file instead of asserted), at density 2.625. Each wrapped `ScaledBasicText` in a `Layout` whose measure policy took sizes from a table in snapshot state, laid out the producer's own Skia size and recorded the query when the table had none, and re-rendered after each batch of answers. The fake device was a `TextMeasurer` with the producer's bundled Roboto at the font size times 1.03, 1.005 or 0.995 (P23 and P24: 1 and 1.03, and 0.97 in P24).
- P23: with the raw constraints as the key and one id per text, 8 layouts (a column, a row of two short texts and a wrapping one, a row with weights, `IntrinsicSize.Max`, a row with `IntrinsicSize.Min` height, a baseline row, a `FlowRow`, a box) took 1 round trip each when the fake device matched Skia and 1 to 4 at 3% off; texts in a column were asked again only because `maxHeight` shrank as earlier texts grew (2951, 2949 px). No text was asked more than 3 ways in one layout pass, intrinsics included. `readScreen` read every layout as a document. `TextMeasurer` and `BasicText` measured under the same constraints gave the same width, height and rounded baselines in 12 of 12 cases (3 texts, 4 constraints, default overflow and no `maxLines`).
- P24: with the key normalized (no height, the unbounded measurement and intrinsics asked with the first width), and rule 1 of "Text measured on the device", every layout took 1 round trip when the fake device matched Skia, and 1 or 2 at 3% and -3% off; 200 rows of a label and a wrapping value (400 texts) took 2, with 400 unbounded and 600 width measurements.
- P25: the key computed from the text and its style in composition, set as a semantics property on the modifier given to `ScaledBasicText` and read back from every text node of the semantics tree; 13 layouts (P24's, a row of two equal texts at weights 1 and 2, `maxLines = 2` with `Ellipsis`, an `Ellipsis` text and a `Clip` text in a 40 dp tall box, a minimum width above the text's own, centred text, a text that changes by state, 50 rows of label and value), at 1.03, 1.005 and 0.995. After settling, every text's box and position equalled those of the same layout drawn with plain `BasicText` at the fake device's size and no table: 39 of 39. Round trips: 1, or 2 for the row of labels before a wrapping text, the `IntrinsicSize.Min` row, the changing text (also 2 after its change) and the 50 rows. `readScreen` read every one as a document with the key on every text. Converting every pixel from 0 to 1,000,000 to dp (`px / density` as `NodeBox.placedIn` does) and back with `roundToInt` gave 0 misses at densities 1, 1.5, 2.625, 2.975, 3.5 and 10; `ceil` missed 64,038 at 2.625 and 80,099 at 2.975, `floor` 64,026 and 80,089.
- P26: in the same copy, `TextMeasurer` with Roboto at 16 sp on a wrapping text 525 px wide (3 lines, 147 px unbounded): with `Clip` and `maxHeight` 20, 49 or 60 px the height was 20, 49 or 60 with 3 lines and baselines 38.7 and 136.7 px; with `Ellipsis` and `maxHeight` 20 or 49 the height was 20 or 49 with 1 line and both baselines 38.7; with `Ellipsis` and 60 the height was 49 with 1 line. So a height bounded by `maxHeight` can be below the baselines.
- P27 ran on 2026-11-27 on the tablet RX2R600PM0N (SM-P615, LineageOS, API 36, density 1.5), in a copy of M0's commit b0f2a702 (which pins Espresso 3.7.0) made with `git archive`, with one new device test, `EllipsisFixDeviceTest`. `ANDROID_SERIAL=RX2R600PM0N ./gradlew -p <copy> :contract-tests:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.class=dev.tonholo.ssrcompose.contracttests.textgate.EllipsisFixDeviceTest` exited 1 by design: the result XML had 1 test and 1 failure, the assertion "no height: 440". Over M0's 720 cases and 4 constraints, each text was measured with `TextMeasurer` under its constraints, then again in a fixed box of the measured size: with the case's own `maxLines`, 16 of 2,880 differed in line ends, ellipsis flags, size or baselines (M0's 16); with `maxLines` set to the smaller of the case's and the measured line count, 0; at the fixed width with no height limit, 440. Only our own test APK was installed, and Gradle removed it; no input or setting. The test source and its result, keeping only our log lines, are in `.crew/reports-layoutlib/cost/ellipsis-fix-tablet/`.
- P28 ran on 2026-11-27 on this Mac (macOS arm64, M3 Pro) with Paparazzi 2.0.0-alpha05 and layoutlib 16.2.1, in a throwaway probe (`.crew/reports-layoutlib/cost/mac/probe-src`, `./gradlew -p <probe> testDebugUnitTest --tests <class>`, exit 0). The same ellipsis matrix with `TextMeasurer` inside layoutlib, at densities 1.5 and 2.625: 16 mismatches each with the case's own `maxLines`, 0 with the line limit. Text measuring: a new string 0.04 ms median, 0.13 ms at p90, 0.46 ms worst over 1,440; strings seen before 0.03 ms; on 1, 2, 4 and 8 threads, each with its own `TextMeasurer`, 13,250, 12,980, 2,570 and 2,440 texts per second in all, with no error and no size different from one thread. Fallback, at 16 sp and density 2.625, with only the bundled Roboto file: "Hello world" 210 x 49 px, the same as `FontFamily.Default` (layoutlib's own Roboto); an emoji alone 53 px wide; Chinese and Japanese 61 px tall against 49 for Latin; Arabic 72 px tall; Hebrew, Thai and Devanagari laid out with widths of their own; a code point no font has, U+10FFFD, 19 px wide.
- P29 ran on 2026-11-27 on the same Mac (12 cores, 36 GB, load average 3 to 5 from other work), with the same probe. Startup: the JVM ran 1.7 to 2.7 s before the bridge started, the bridge took 0.4 to 0.8 s and the session 0.8 to 1.3 s. A screen of 50 rows of two `BasicText` in a padded `Row`: the first in a process 245 to 424 ms, then 9.5 ms median over 100 new screens (15.5 at p90); one composition updated every frame through `PaparazziSdk.gif` 6.7 ms median over 100 frames, with 1 composition and 101 recompositions; `ViewRootForTest.semanticsOwner` gave 100 text nodes with their bounds. Live screens, composed and laid out together in one column, heap after GC per screen: 716 KB at 10, 768 at 100, 995 at 250, 1,171 at 500, 1,254 at 1,000, 1,292 at 2,000; resident 1.0 to 3.3 MB per screen; 4,000 screens of 1,700 dp failed with "Size(1080 x 20400000) is out of range". Laid out in columns of 1,000 instead: heap per screen 716 KB at 10, 723 at 1,000, 931 at 3,000, resident 1.0, 1.1 and 1.9 MB. The same screen in desktop Compose, `ImageComposeScene` at 1080 x 2340 px and density 2.75, in the copy of branch `test/194/text-gate-server` (`./gradlew -p <copy> :producer:test --tests ...DesktopCostProbeTest`, exit 0, test heap 8 GB): a new screen 22.3 ms median and 36.9 at p90 over 100, an update 4.0 ms median, heap per screen in the same columns 716 KB at 10, 768 at 100, 763 at 1,000 and 2,000. Processes: 1 process 121.6 new screens per second (median 7.6 ms); 4 at once 78.4 to 79.2 each; 8 at once 42.4 to 43.2 each (median 18.3 to 19.5 ms), all overlapping in time, each with a 1 GB heap and 1.2 to 1.3 GB resident. Results in `.crew/reports-layoutlib/cost/mac/`. The same probe for the owner's Linux server is packed with a run script that caps every container at 24 GB; it did not run (P29's Linux half is pending).
- P30: in the same probe, the test task's classpath (232 entries, including the Android Gradle plugin's generated `R.jar` and `android.jar`) and system properties were written to a Java argument file, and `java @<file>` ran `PlainMain`, a `main` function, with no Gradle, no Android Gradle plugin and no JUnit runner: startup 1,975 ms, the first screen 393 ms, then 14.9 ms median over 20, 100 text nodes read from the semantics, and a text measured to 525 x 98 px (exit 0). Then the same with one piece taken away. Without `android.jar`: exit 1, `NoClassDefFoundError: android/os/Build$VERSION` from `androidx.core.os.HandlerCompat`. With `android.jar` replaced by a jar of our own `android.os.Build` (90 lines of Java, compiled with `javac --release 17`, kept in `.crew/reports-layoutlib/cost/mac/Build.java`): exit 0, the same 100 text nodes and the same 525 x 98 px. Without `R.jar`: exit 1, `ClassNotFoundException: probe.R` from Paparazzi's `PaparazziCallback.initResources`. Without JUnit and Hamcrest: exit 1, `NoClassDefFoundError: org/junit/rules/TestRule` from `PaparazziLogger`. In the layoutlib jar, `android.os.Build` is renamed `_Original_Build` and has no replacement, while `ServiceManager`, `SurfaceView`, `WindowManagerImpl` and `WebView`, the other renamed classes, have one.
- P31, read in the class files of layoutlib 16.2.1: `RenderAction.init` and its other entry points call `acquireLock`, which takes `Bridge.getLock()`, a static `ReentrantLock`, and set the static `sCurrentContext`; so one render runs at a time per process. `ui-text-desktop` 1.12.2 and `ui-text-android` and `ui-unit-android` 1.12.1 define the same classes, such as `androidx.compose.ui.text.TextMeasurer` and `androidx.compose.ui.unit.Density`. Sizes read from the Gradle cache: `layoutlib-16.2.1.jar` 60.3 MB, `layoutlib-runtime-16.2.1-linux.jar` 80.7 MB, `-mac-arm.jar` 79.3 MB, `layoutlib-resources-16.2.1.jar` 34.8 MB, `layoutlib-api-32.0.1.jar` 0.1 MB, and about 11 MB of AndroidX jars on the probe's classpath. The POMs of layoutlib, its runtime and Paparazzi declare Apache 2.0; the runtime carries the ICU licence and the licences of its native libraries, and its fonts include Noto (OFL 1.1) and Roboto.
- P32: the two replay rounds of layoutlib against recorded devices, by another worker on 2026-11-27, `.crew/reports-layoutlib/` and `report-round2.md`; summarized under "Text laid out by layoutlib (#194)", "Evidence". I read the RESULT lines of each results file myself, and computed the largest line width difference from the DIFF lines with a script (`python3 -I width_maxima.py`, exit 0): API 30, 31 and 32 0.0156 px in 90 rows each; API 29 and 26 1.5039 px in 140 rows; API 28 (Moto G6, density 3.0) 1.7305 px in 140 rows; API 23 13 px in 142 rows, from the 2 rows cut differently. Box widths from the RESULT lines: 332 of 360 equal on API 23, 26 and 29, 336 on API 28, 360 from API 30.
- P33 ran on 2026-11-27 from 10:32 on the owner's Linux laptop (Lenovo 82QJ, Ryzen 7 5800H, 8 cores and 16 threads, 31 GB, governor `powersave`, on Wi-Fi), run by the coordinator from the P29 package with one change, its wait loop checking that the container is running. All 13 steps exited 0 with no out-of-memory kill (`steps.txt`); results in `.crew/reports-layoutlib/cost/linux/results-20261127-103232/`. I checked the coordinator's reading against the files. Startup: the JVM 2.69 to 2.72 s, bridge start 0.57 s, session 1.44 to 1.49 s; the first screen 426 to 432 ms; new 50-row screens 17.5, 18.1 and 18.2 ms median over 100; updates of one composition 11.06 to 11.18 ms median between frames, 1 composition and 101 recompositions. Text: a new string 0.14 ms median; 8,367, 12,626, 17,763 and 20,310 texts per second on 1, 2, 4 and 8 threads, with no mismatch and no error. Processes, 300 new screens each with a 1 GB heap, in all from the first render to the last: 1 process 62.6 per second, 2 105.9, 4 141.0, 8 140.7, 12 136.0, 16 136.4; median per screen 15.6, 17.3, 25.4, 49.9, 73.3 and 98.7 ms; the container's CPU about 1,570 to 1,600% from 4 processes up (`samples-processes-*.txt`). Memory step, with a 20 GB heap: heap 60, 128, 292, 618, 1,273, 2,568, 5,159 and 9,022 MB and resident 493 MB to 22.5 GB after steps of 10 to 6,000 screens; the step stopped there on its host guard, with 7,137 MB available. The font fallback and ellipsis outputs equal the Mac's line for line (`diff`, exit 0). The coordinator's reading was right except the memory per screen, which P34 corrects.
- P34 ran on 2026-11-27 on this Mac, with the P29 probe. `MemoryStepTest` composes each step in a new `PaparazziSdk.snapshot` without releasing the step before it. Four equal steps of 200 screens: heap 195, 315, 436 and 556 MB, about 120 MB more each time, and 535 MB after the steps. So each step's line counts every earlier step's screens. Counted that way, P33's heap grew by about 650 KB per held screen at every step (0.70 at 10 held, 0.65 at 13,860), and P29's columns by about 700 KB. One fresh JVM with one step of 1,000 screens and a 12 GB heap, the test now reporting committed heap: heap 759 MB (722 KB per screen), committed heap 2,616 MB, resident 3,045 MB, so 429 MB resident outside the committed heap against a base of 394 MB resident before it. Results `memory-repeat-steps.txt` and `memory-fresh-1000.txt` in `.crew/reports-layoutlib/cost/mac/`.
- P35 ran on 2026-11-27 on this Mac, with the desktop half of the baseline package (`ssrcompose-cost-baseline.tar.gz`, folder `desktop`: Compose Multiplatform 1.12.2, Skiko 0.150.2, the same 50-row screen with bundled Roboto, density 3.0, 1080 x 2340 px). The first text node's bounds are (12, 12, 346, 61), the same as layoutlib's. Startup: the JVM 0.25 to 0.28 s before the first scene, the first screen 351 to 390 ms. New screens 22.0 ms median drawn with `ImageComposeScene` and 19.3 ms laid out only with `CanvasLayersComposeScene`, `FrameRecomposer.performFrame` and `measureAndLayout`, over 100. Updates of one scene 3.2 ms drawn and 1.65 ms laid out only, each with 1 composition and 101 recompositions. Memory: 1,000 screens in one scene, heap 765 KB per screen and 2,369 MB resident outside the committed heap; one layout-only scene per screen, heap 788 and 793 KB per screen at 100 and 1,000, resident 4.0 and 3.1 MB per screen; one `ImageComposeScene` per screen, heap 785 to 788 KB and resident 14.0 to 14.8 MB per screen at 100 and 300. Two processes at once, 100 new screens each with a 1 GB heap: 32.8 per second each. The image, built from `eclipse-temurin:21-jdk` for the check, failed until `libgl1` was installed (`libskiko-linux-x64.so: libGL.so.1: cannot open shared object file`); with `libgl1` and `libfontconfig1` it built and ran a memory step and two processes in an x86_64 container on this Mac, under Rosetta, so those numbers are not used. The check image was removed.
- P36 ran on 2026-11-27 on this Mac, with the P29 probe and a new test, `FrameworkTextProbeTest` (copy in `.crew/reports-layoutlib/cost/mac/probe-src/`). It reads a round 2 device file and lays out each plain row, with no line height, no `maxLines` and no ellipsis, with the framework's `StaticLayout`, or `BoringLayout` when the text is boring and fits, from layoutlib 16.2.1, with the values `AndroidParagraph` passes and Compose's width rule, and no Compose at all. API 37 (emulator), 36 (physical tablet) and 33 (physical Motorola): 90 of 90 rows equal in box width, line count, height, line ends, line widths to 0.001 px, bottoms and baselines. API 30 (emulator): all equal but line widths in 21 rows. API 29 (emulator): box width equal in 83, line widths in 56, the rest equal. New texts 0.12 to 0.19 ms median, 0.38 to 0.51 at p90. Without `BoringLayout`, 9 one-line Greek rows per file differed in line width by under 0.5 px; the width rule makes each box width equal the recorded one. With only Paparazzi's `setup()`, the first `Typeface.createFromFile` failed with `UnsatisfiedLinkError: 'long android.graphics.fonts.Font$Builder.nInitBuilder()'`; after `prepare()` it ran. Results `framework-text-*.txt` and `framework-text-boring-*.txt` in `.crew/reports-layoutlib/cost/mac/`.
- P37, sources read on 2026-11-27: Mosaic at commit 9633426 (`mosaic-runtime/build.gradle`, `mosaic.kt`, `layout/Node.kt`, `ui/Layout.kt`, `text/TextLayout.kt`); Compose UI desktop 1.12.2 sources (`Owner.kt`, `RootNodeOwner.skiko.kt`, `ComposeScene.skiko.kt`, `BaseComposeScene.skiko.kt`, `CanvasLayersComposeScene.skiko.kt`, `FrameRecomposer.skiko.kt`, `ImageComposeScene.skiko.kt`); `ui-text-desktop-1.12.2-sources.jar` (`Paragraph.kt`, `ActualParagraph.skiko.kt`); `ui-text-android` 1.12.1 sources, 13,176 lines in `androidMain` (`TextLayout.android.kt`, `LayoutCompat.android.kt`, `StaticLayoutFactory.android.kt`, `AndroidParagraph.android.kt` lines 217 to 303 and 712 to 880); the bytecode of `layoutlib-16.2.1.jar` (`BridgeRenderSession.measure` and `RenderSessionImpl.measure`) and `layoutlib-api-32.0.1.jar` (`RenderSession`); AOSP Minikin, `android.googlesource.com/platform/frameworks/minikin` at 05a978c, cloned into a downloads folder: 15,372 lines of C++ and Rust in `libs`, `include` and `rust`, and `libs/minikin/Android.bp` for its dependencies; and the producer's `ScreenScene.kt` line 39, which creates one `ImageComposeScene` per screen.
- P38 ran on 2026-11-27 on the owner's laptop, by the coordinator, with the governor at `performance` and Lenovo's performance mode on: the baseline package (`ssrcompose-cost-baseline.tar.gz`, SHA-256 `d7195a21e7b060a2c0a45d21f8395b2e346239a98604b2f0284119b797c4e68d`) from 12:06, results in `.crew/reports-layoutlib/cost/linux/results-20261127-120612/`, and layoutlib's startup and process steps from the P29 package again from 11:36, in `.crew/reports-layoutlib/cost/linux/results-performance-20261127-113656/`. Every step exited 0 but `desktop-processes-16`, killed at the 24 GB cap. I read every step's file. Desktop: new screens 16.78, 16.99 and 17.27 ms drawn and 7.85, 7.98 and 7.86 ms laid out only; updates 9.35, 9.21 and 9.01 ms drawn and 3.11, 3.09 and 3.03 ms laid out only, each with 1 composition and 101 recompositions. layoutlib: new screens 19.12, 18.14 and 18.91 ms; updates 13.32, 11.39 and 13.46 ms between frames. One scene with N screens, one fresh JVM, 12 GB heap: desktop 771, 765 and 762 KB of heap and 3.6, 2.8 and 2.7 MB resident per screen at 1,000, 2,000 and 4,000; layoutlib 716, 712 and 710 KB and 1.1, 1.0 and 1.8 MB (at 1,000 and 2,000 resident memory was below the committed heap, since untouched heap pages are not resident). Layout-only scenes: 793 to 794 KB of heap and 3.4 to 3.7 MB resident per scene at 1,000 to 4,000, then 6,100 scenes at 22.2 GB resident before the memory guard; after they were closed, 237 MB of heap and 21.0 GB resident. `ImageComposeScene`s: 14.8, 13.6 and 19.5 MB resident per scene at 100, 500 and 1,000, then the guard. Processes, 300 new screens each, 1 GB heap, in all from the first render to the last: desktop drawn 60.5, 109.2, 169.7, 201.2 and 205.1 per second for 1, 2, 4, 8 and 12; layoutlib 65.1, 106.0, 141.4, 145.8, 140.1 and 136.7 for 1 to 16. One process with 3,000: desktop 67.7 per second, layoutlib 61.2 with 4.9 GB resident at the end.
- P39 ran on 2026-11-27 on this Mac, in a scratch worktree of 7ac55b61 (`feat/227/memory-scale-test`, #227 C1 and #246) with a switch between today's wake and a prototype of ADR 0028's rule, and scratch counters of which `hasPendingWork()` term was true, read by reflection; the probe sources and the prototype's patch are in `.crew/reports-layoutlib/241/`. `WakeProbeTest`, on the real scene thread: 20 sessions each showing its own state, plus a 21st that changes a state only it reads, 1.5 s to settle before and after. Today's rule: a state read in composition, plain write, 20 of 20 others rendered one frame each (true terms: recomposer pending 21 times, frame queue 22, trampoline 1, frame request 0, layout 0, redraw 0); the same state written with `withMutableSnapshot` from the test thread, 0 of 20; a state read only while placing, 0 of 20; a state no composition reads, 0 of 20 and 0 frames. Opening 20 sessions: 10.0 frames per session. #242's shape, screen B's effect writing in `withMutableSnapshot` a state screen A reads only in a layer, or only while placing: 0 of 5 each. The prototype rule (scene callbacks only): 0 of 20 in every case, 2.0 frames per session to open, 5 of 5 for both #242 shapes.
- P40 ran on 2026-11-27 on this Mac, same scratch copy, 3 tries each, a new frame counted as seen. A state read only in `Modifier.semantics { contentDescription = ... }`: today 2 of 3 for a plain write and 0 of 3 when another screen's effect writes in a mutable snapshot; scene callbacks only, 0 of 3 for both; plus `onSemanticsChange` as a signal and a pending flag, 3 of 3 for both. A text color read through a `ColorProducer`: 0 of 3 today and with the scene callbacks, with or without the semantics signal; with a `SnapshotStateObserver` around the reader, 3 of 3 for both writes. With every source on, all four cases 3 of 3.
- P41 ran on 2026-11-27 on this Mac, same scratch copy, `CostProbeTest`: the scene thread's CPU time (`ThreadMXBean`) over the 3 s after one change to a state only one extra session reads. 100 sessions of the 50-row screen: today 105.1 ms and 102 frames; scene callbacks only 9.5 ms and 2 frames; every source on 4.7 ms and 2 frames. Sessions of one text: 500 today 15.2 ms and 502 frames, scene callbacks only 11.3 ms and 2 frames, every source on 3.5 ms and 2 frames; 2,000 with scene callbacks only 9.8 ms and 2 frames, every source on 9.9 ms and 2 frames. Opening: 100 full sessions 5.8 s today and 2.0 to 3.7 s with the rule; 500 small 9.5 s and 7.8 to 9.3 s; 2,000 small 38.5 to 45.6 s with the rule. Scene thread time per change moved by about a factor of two between runs, so read these as an order of size.
- P42 ran on 2026-11-27 on this Mac, same scratch copy, `CostProbeTest`: one layout-only scene of the 50-row screen, laid out once, then read with `readScreen` 20 times to warm and 200 times measured, counting Skiko's native objects made. `String` texts: 1,220 µs per read, and one read made 100 `Paragraph`, 100 `ParagraphBuilder`, 300 `Paint` and 100 `Font`. The same screen with each text an `AnnotatedString`: 197 µs per read and no native object. Opening made the same objects either way (100 paragraphs).
- P43 ran on 2026-11-27 on this Mac, same scratch copy, `MemoryToggleProbeTest`: #246's `MemoryReportKt live 300` in a fresh JVM per case, 3 GB fixed heap. Today's rule: 12,682 KB per session (heap 1,038, native 11,644), 149.6 frames per session to open in 40.1 s, 301 frames for another session's change, 784 paragraphs per screen before collecting. Scene callbacks only: 7,047 KB (heap 1,037, native 6,010), 2.0 frames per session, 5.8 s, 0 frames, 300 paragraphs per screen before collecting. Plus the `AnnotatedString` node: 4,261 KB (heap 1,125, native 3,136), 100 paragraphs per screen before collecting. Plus one font resolver: 3,543 KB (heap 1,125, native 2,418). `hosts-read` with the `AnnotatedString` node: 4,245 KB, against 5,631 in C1's Mac table. A second set with every source on: 5,385 KB; plus the `AnnotatedString` node 5,279 KB; plus one font resolver 3,576 KB (heap 1,123, native 2,453); each with 2.0 frames per session to open and 0 frames for another session's change. The 5,279 does not fit the first set's 4,261: the same heap (1,122 KB) and about 1 MB more native memory; one run each, cause not known. macOS has no native trim, so the closed figures are not used.
- P44 ran on 2026-11-27 on this Mac, same scratch copy, `WakeRuleTest`, the shapes slice S1 commits: two screens on one `StandardTestDispatcher` under `runTest`, settled with `advanceTimeBy(1_000)` and `runCurrent()`. Today's rule: the unrelated screen rendered 1 frame after a plain write and 1 after the other screen's effect wrote its own state, and the screen that reads a position only while placing showed no new frame after another screen's effect wrote it in a mutable snapshot. The full rule: 0, 0, and a frame at x = 50. A first version settled with `advanceUntilIdle()` and failed under both rules: the delayed second frame of a screen opened from `backgroundScope` was not run by it and landed after the write (traced in the scratch host).
- P45 ran on 2026-11-27 on this Mac, same scratch copy: `./gradlew :producer:test --rerun` with the prototype rule as the default, 189 tests and 0 failures, three times: with the scene callbacks only; with every wake source on; and with every wake source, the `AnnotatedString` node, one font resolver and the loop's second check after the frame pause all on. The laptop package's jars were built before that second check was added; it changes only screens that keep asking for frames.
- P46 ran on 2026-11-27 on this Mac, same scratch copy, `FontProbeTest`, measuring one line at 14 sp and density 3 with `ParagraphIntrinsics`. Roboto Regular and Roboto Bold bytes each declared as weight 400, normal, identity `brand-400-normal`: alone, each with its own resolver, 1,075 and 1,093 px; through one resolver, 1,075 and 1,075. With identity `sha256:` and each file's SHA-256: 1,075 and 1,093 through one resolver. Fallback: a line with CJK characters and a check mark in Roboto measured 322 px alone and through one resolver, before and after another session's font with those glyphs (Arial Unicode) was registered in it; on Linux not run.
- P47 ran on 2026-11-27 from 20:36 on the owner's laptop, by the coordinator, governor `performance`, about 30.6 GB available before each step: the package `ssrcompose-241-wake.tar.gz` (SHA-256 `2bd8e12a403045be8f9b0553783f4885ceeac7206ea9c8a35b429a5a972cde51`), results in `.crew/reports-layoutlib/241/results-20261127-203651/`. All 11 steps exited 0. I read every step's file. KB per live session as heap plus native: today's rule at 300, 1,050 + 20,347 = 21,397, 149.5 frames per session to open in 88.1 s, 300 frames for another session's change, 993 paragraphs per screen before collecting; the wake rule at 300, 1,000 and 2,000, 4,069, 3,869 and 3,716, 2.0 frames per session to open (300 in 4.4 s, 2,000 in 34.5 s), 0 frames for another session's change, 114 to 124 paragraphs per screen before collecting; plus the `AnnotatedString` node at 3,000, 1,107 + 2,379 = 3,486, 100 paragraphs per screen before collecting; plus one font resolver at 3,000, 1,105 + 1,673 = 2,778; that collecting every 25 screens, 2,737; at 1,000 with three more cycles, 2,783, resident after each trim -10, -6, -2 and 10 KB per screen; with jemalloc, 2,839. Every live step with the rule rendered 0 frames for another session's change. Bare hosts at 3,000: 932 + 2,383 = 3,315, and with one font resolver 929 + 1,650 = 2,579, against C1's 3,297 and 2,581. No Skiko object stayed after closing in any step.
- P48 was run on 2026-11-27 by the S5 worker, on Linux x64 in Docker (Ubuntu noble, with `fonts-dejavu-core` as its only fonts). The test font was Roboto with one segment of its `cmap` table moved, in memory, to U+E1A7. Roboto alone measured 142 px, and 92 px after another screen had loaded a font with that glyph, with one resolver for both. With one resolver per scene it measured 142 px and 142 px. A code point that DejaVu has did not leak: system fonts win. macOS hides the leak, since its `.LastResort` font answers every code point, so P46 could not see it. These are the figures as the worker reported them: this design did not run the probe again, the report given to it named no sample text, size, density, command or exit status, and the probe's code is not committed in this repository.
- P49 ran on 2026-11-27 on this Mac (macOS arm64), with the code of `main` at 0705de5d, in a copy made with `git archive` outside the repository, with one new producer test, `EagerLoadProbeTest` (`./gradlew -p <copy> :producer:test --tests dev.tonholo.ssrcompose.producer.probe.EagerLoadProbeTest`, exit 0, the probe printed instead of asserting). After one warm-up screen, it recorded with `skiaClassesAllocatedBy` which Skia classes got new native objects while a producer screen with one `BasicText` in each of the four bundled Roboto faces was created, rendered and closed, three times each through a new resolver from `createFontFamilyResolver()`. With no face resolved first, the set held `Typeface` and `Data` 3 of 3 times. With each of the four resolved first, by `resolve(bundledRobotoFamily(), weight, style)`, it held neither, 3 of 3. With all but the italic resolved first, it held both, 3 of 3. It was not run on Linux.
- P50 ran on 2026-11-28 on this Mac, in a copy of the built wake rule (S1 to S3, the tip of `feat/241/reader-reads`) made with `git archive`, outside the repository, with throwaway tests and one source change per run (`./gradlew -p <copy> :producer:test --tests <class>`). A `Modifier.semantics { contentDescription = ... }` box read three times through `WatchedReads` and `readScreen`, with a write after each read: the block ran 1, 0 and 0 times inside the reads, `haveChanged` was true, false and false after the writes, and each document held the latest value. Through `LiveScreen`, two writes in a row both showed; with `onSemanticsChange` emptied, the first showed and the second gave no frame, and the 2 semantics tests of `LiveScreenWakeTest` failed. `openSceneHost` called `onInvalidated` once before it returned, from `LayoutNode.attach` (line 555) through `invalidateSemantics` (line 450) and `onSemanticsChange`, inside the `CanvasLayersComposeScene` constructor. With `WatchedReads` observing nothing, only the 2 `ColorProducer` tests of the 12 in `LiveScreenWakeTest` failed. With every read marking itself changed, both idle tests failed. Without `dropLeftoverSignal`, `:producer:test --rerun` passed.
- P51 ran on 2026-11-29 on this Mac, for T125, as a throwaway test in this workspace's `producer/src/test` that was deleted afterwards (`./gradlew :producer:test --tests dev.tonholo.ssrcompose.producer.probe.UnplacedMeasureProbeTest -i --configuration-cache`, exit 0 twice, results printed). An `ImageComposeScene` of Compose UI desktop 1.12.2, density 1, held a `Layout` that measured its one child with a maximum width of 300 px and placed nothing; the child was a `Layout` with a content description ("component") holding a `Column` with a slot `Layout` ("slot") whose height came from a state. A `LaunchedEffect` waited on a channel that the component's measure signalled, then logged inside `withFrameNanos`. Render 1 measured the slot (max width 300, height 10), then the component (height 10). The flush logged at frame 20,000,000, at the start of render 2 and before its measure. After the state changed to 50, render 2 measured the slot and the component again (height 50), and the next flush came at the start of render 3. Both nodes were in the unmerged semantics tree with `layoutInfo.isPlaced` false. With no semantics modifier on the measuring `Layout`, the merged tree also held "component" and "slot"; with `Modifier.clearAndSetSemantics {}` on it, the merged tree held neither. It ran on desktop, not on a device.
- P52 ran on 2026-11-30 on this Mac, for the slice 7 review's finding 1. It was a throwaway test in this workspace's `producer/src/test` on main at 81ab41ea, plus a temporary `measureRequests` state in `ComponentHole`, read in `HoleMeasurePolicy.measure`. Both were removed afterwards, and `git status` was clean (`./gradlew :producer:test --tests "*IntrinsicsResetProbeTest*" --rerun`, results read from the test XML).
  - Setup: a `ScreenScene` with the default `SceneSpec` held cases (b), (c) and (d) of the `HoleMeasurePolicy` bullet, beside a box whose size came from a second state.
  - Each case rendered once with the `IntrinsicSize` modifier, and had the mark. It then either dropped the modifier or changed the other state, either wrote `requestMeasure()` in a mutable snapshot or did not, and rendered again.
  - The hole's constraints were the same before and after in every run: 0 to 400 by 0 to 800 px for (b), 0 to 400 by 0 to 790 for (c), and 0 to 390 by 0 to 800 for (d).
  - Dropped with no write, the mark stayed, in all three. Dropped with the write, it cleared, in all three.
  - Kept, with or without the write, it stayed set, in all three.
  - P52 had one asking layout per case, so it could not show the flaw P53 found.
- P53 ran on 2026-11-30 on this Mac, for the slice 7 review's round 2 finding 1. It was a throwaway `ArchProbeTest` in a scratch worktree of slice 7's branch at f0c109be, outside every workspace, removed afterwards (`./gradlew :producer:test --tests "*ArchProbeTest*" --rerun`, results read from the test XML). It ran on `LiveScreen`'s loop before slice 5 changed it, so slice 7's tests prove the rule again on main.
  - Setup: each case through `LiveScreen` as in `LiveScreenGuardTest`, under a `Column` with a text from a second state. It awaited the first frame, then either dropped the outer `IntrinsicSize` modifier or changed only the text, advanced 2 s, changed the text again, advanced 2 s, and then counted the hole's measures and queries over 2 s more. A temporary counter in `ComponentHole` did the counting.
  - It ran two code versions: f0c109be as it is, and f0c109be with `observeMeasureRequests()` as the first line of `recordIntrinsicsAsked()` (the rule now in the `HoleMeasurePolicy` bullet).
  - Dropped, outer only, so the screen must be sent: cases (a) to (d); a 50 dp sibling; the hole two plain boxes deep beside a 5,000 dp box; case (c) inside `LookaheadScope`, inside `BoxWithConstraints` and inside a parent that measures it and never places it; a layout that queries in its placement block, with the query dropped by recomposition or by a state read only in that block; a `SubcomposeLayout` that queries the hole it subcomposes. All were sent after the drop under both versions.
  - Outer dropped while a nearer layout keeps asking, so the screen must stay refused: the review's sameBox, sameColumn, sameRowColumn, sameColumnRow and sameCustom; sameBox and sameColumnRow inside `LookaheadScope`; sameColumnRow inside `BoxWithConstraints` and inside a parent that never places it. At f0c109be all nine were sent with a maximum width or height of 0 (sameCustom with 400 by 784, as its layout ignores the answer). With the read in the intrinsic functions, all nine stayed refused after the drop and after the next text change. Three more, where the nearer layout's constraints change with the drop, stayed refused under both versions: an outer `Row` or `Column` toggling its modifier over a `Column(Modifier.width(IntrinsicSize.Max))` holding a 50 dp box and the hole, and an outer `Column` over a `Box(Modifier.width(IntrinsicSize.Max))` holding only the hole.
  - Then the nearer layout stops asking too, so the screen must be sent: sameColumnRow, sameBox and sameCustom, and sameColumnRow inside `LookaheadScope`, inside `BoxWithConstraints` and inside a parent that never places it, each dropping the outer modifier and then the inner one (or the custom layout's query), 2 s apart. With the read in the intrinsic functions, each stayed refused after the first drop and was sent after the second. This ran only on that version, in a second scratch worktree, also removed.
  - Kept, so the screen must stay refused after a text change: the review's kept cases and the five both-kept ones; a placement block query; `LookaheadScope`; a `SubcomposeLayout` that queries; a parent that never places the layout. All stayed refused under both versions.
  - Fresh, each final layout of the review's five rendered with no outer modifier from the start: refused under both versions.
  - Idle: after a refused first frame, a `Column` with `width(IntrinsicSize.Max)`, the nested case, a placement block query, `LookaheadScope`, a `SubcomposeLayout` and an unplaced parent each gave no further measure or query of the hole over 2 s. Every case above gave none in its last 2 s either.
  - With the read in the intrinsic functions, the whole `./gradlew :producer:test --rerun` passed, 297 tests.
  - Not run: clearing the mark at the request instead of at the hole's measure. It was turned down on reading: it clears the mark whenever an asking layout fails to run again, while the chosen rule also needs the hole to measure with no query since its last measure, so where the chosen rule fails without the hole measuring again, it leaves the screen refused instead of sending a 0 to the device (whereas under the `Snapshot.withoutReadObservation` exception in the `HoleMeasurePolicy` bullet, if the hole measures anyway, the 0 is sent). A placement block query, the case it was meant for, already clears under the chosen rule (`MeasurePassDelegate.kt` 791).
  - An outer `IntrinsicSize` over a `SubcomposeLayout` throws in Compose itself ("Asking for intrinsic measurements of SubcomposeLayout layouts is not supported"), so that case does not exist.
  - Found outside T125: a layout that queries a child's intrinsic size in its placement block, under a `Column(Modifier.fillMaxWidth().width(IntrinsicSize.Max))`, never finishes its first layout pass. It ran with a plain 10 dp `Box` as the child and no hole, and the first frame did not arrive before the probe's 90 s watchdog stopped the test. With the hole as the child, a thread dump showed the scene inside `render()` after 38 minutes. Only this one shape ran. Read, not traced: the query asks the child to measure again (`MeasurePassDelegate.kt` 791), which calls `invalidateIntrinsicsParent` and measures the `Column` again, which asks again. On the scene thread this holds every screen of the process, and the watchdog of ADR 0021 reports it after `sceneTaskLimit`.
- P54 ran on 2026-12-04 on this Mac, for the slice 7 review's finding on `LookaheadScope` (2026-12-04). It was a throwaway `ZzScopeProbeTest` and `ZzHangProbeTest` in a scratch worktree of slice 7's branch at 90f88d05, outside every workspace, removed afterwards (`./gradlew :producer:test --tests "*ZzScopeProbeTest*" --rerun`, results written by the test to a log file).
  - Setup: each case through `LiveScreen` under a `Column` with a text from a second state. It recorded the frames until 1 s after the first render, changed the text and recorded 1 s more with the asking kept, then stopped the asking and recorded 1 s more. It ran 90f88d05 as it is, and 90f88d05 with `HoleMeasurePolicy.measure` clearing the mark and resetting `askedSinceMeasure` only when `isLookingAhead` is false.
  - Cases: a `LookaheadScope` between the asking layout and the hole under a `Column(Modifier.width(IntrinsicSize.Max))`, the same on `fillMaxWidth()`, a `Row(Modifier.height(IntrinsicSize.Min))` beside a 10 by 40 dp `Box`, a custom layout querying in its measure, a layout querying in its placement block (outside the scope, and inside a scope around it); the `Column` over a scope holding a `Row(Modifier.height(IntrinsicSize.Min))`; the `Column` over a scope whose `Box` has an `approachLayout` that is done and one that is still running; `SharedTransitionLayout` between the `Column` and the hole, and around the `Column`; and a layout inside a scope that queries only in the lookahead pass, and one only in the main pass.
  - At 90f88d05, ten of the 13 were sent while they still asked: the first frame with a maximum width of 0, or 400 when the layout ignores the answer, or a maximum height of 40 in the `Row`. Only the asking layout inside the scope with the scope around it (`SharedTransitionLayout` around the `Column`), the main pass only asker, and the nested `Row` were refused.
  - With the main pass rule, all 13 were refused at the first frame and after the text change, and the 12 whose asking stopped were each sent within 1 s of it (the nested `Row` kept asking and stayed refused, as it should). The whole `./gradlew :producer:test --rerun` passed, 352 tests with the 13 probes.
  - Read, not run: a hole measured in lookahead and never measured in the main pass keeps its last main pass mark. A node measured in lookahead also has its main measure marked (`MeasureAndLayoutDelegate.kt` 168 and 169), so only a node that is not placed misses it. What the reader gives for such a hole is not proven.
  - The same run confirmed the reviewer's hang: a layout that queries its child's intrinsic width in its placement block, inside a `Row(Modifier.height(IntrinsicSize.Min))` beside a 10 by 5,000 dp `Box`, never gave a first frame, with the hole as the child and with a plain 10 dp `Box`. A watchdog thread in the test stopped the test JVM after 45 s in each run. The same inside a `LookaheadScope` was not run.
- P55 ran on 2026-12-04 on this Mac, for the rule of "T125: the intrinsic mark is decided after the render". It was a scratch worktree of slice 7's branch at cc62f9b2, outside every workspace, removed afterwards. It changed `ComponentHole` and `HoleMeasurePolicy` to the new rule, and one test of `HoleIntrinsicsTest` to call `requestMeasure()` before its second render. No new shape was added, so it proves the rule only on the shapes slice 7 already tests.
  - Run 1, with every measure of the hole counted, lookahead ones too (stricter on the rule than the design, to show it does not lean on telling the passes apart): `./gradlew :producer:test --tests "*LiveScreenIntrinsicResetTest" --tests "*LiveScreenGuardTest" --tests "*ComponentIntrinsicRefusalTest" --tests "*HoleIntrinsicsTest"`, exit 0, 29 tests, 0 failures, read from the test XML. That includes cases (a) to (d), sameColumnRow, sameBox, the nested askers in a `LookaheadScope`, both placement block cases, and the three shapes with a `LookaheadScope` between the asking layout and the hole, which the rule at 90f88d05 sent while they still asked.
  - Run 2, the rule as designed, with only a main pass measure counted: the whole `./gradlew :producer:test`, exit 0, 61 suites, 342 tests, 0 failures, read from the test XML.
  - Not run: the shapes of slice 7b (a layout modifier that asks, `BoxWithConstraints` around the asking layout, an asking layout or a hole that is measured and not placed, two holes under one asking layout, movable content), a query inside `Snapshot.withoutReadObservation`, and two main pass measures of the hole after one query in a real layout. The last one is covered by the rule's form, and by slice 7a's unit test once built.
- P56 ran on 2026-12-04 on this Mac, to check the same rule on Compose Multiplatform 1.13.0. It was a scratch worktree of cc62f9b2 with P55's changes (the rule as designed, and `requestMeasure()` in one test of `HoleIntrinsicsTest`), removed afterwards. Counts are read from the test XML.
  - On 1.12.2: `./gradlew :producer:test`, exit 0, 61 suites, 342 tests, 0 failures.
  - On 1.13.0, with `compose-multiplatform = "1.13.0"` as the only build change: the main code compiles. One test file does not: `BundledRobotoTest.kt` line 34, since Skiko's `FontStyle.weight` is now a `FontWeight` and not an `Int`. With `.weight.value` there, `./gradlew :producer:test` gave exit 1, 61 suites, 342 tests, 21 failures.
  - 2 of the 21 are in `LiveScreenIntrinsicResetTest` (15 tests, 13 pass), both on `FullWidthColumn`, which no longer asks on 1.13.0 ("Compose 1.13.0" above). A probe test showed it directly: a hole in `Column(Modifier.fillMaxWidth().width(IntrinsicSize.Max))` has `intrinsicsAsked` false after a render on 1.13.0 and true on 1.12.2.
  - The other 19 are not about intrinsics: `ConsumerComponentTest` (13), `ScaledBasicTextLineHeightTest` (5) and `ScaledBasicTextMarkTest` (1) fail with "Registered implementation is null, but required is androidx.compose.ui.graphics.SkikoGraphics", thrown by `PlatformGraphicsRegistry.checkIfRegistered` when `SkikoSceneHost.kt` line 90 creates a `SkiaGraphicsContext`. Other tests that open a scene through the same helper pass, two of them in `ScaledBasicTextMarkTest` itself. The cause was not looked into. It belongs to the upgrade task.
  - Every other intrinsic test passes on 1.13.0: `ComponentIntrinsicRefusalTest`, `HoleIntrinsicsTest`, `LiveScreenGuardTest`, sameColumnRow, sameBox, the nested askers in a `LookaheadScope`, both placement block tests and the three shapes with a `LookaheadScope` between the asking layout and the hole.
  - Not run on 1.13.0: the same list as P55, and the hanging shapes.
- P57 ran on 2026-12-04 on this Mac, for slice 10 part B, as a throwaway test in a detached scratch worktree of PR #300's tip 6b8926d8, removed afterwards (`./gradlew -p <worktree> :producer:test --tests "*TwoTreeLoopProbeTest*"`). A real `LiveScreen` held one `Section` whose slot content was `Box(Modifier.fillMaxWidth().height(10.dp))`, so its width, part of the input, followed the slot space. The test played the device by the consumer's rules: on a pending frame the off-screen tree's copies, on a not-pending frame the shown tree's, a report only when the node said `measured = false` or its size or `space` differed from the copy chosen. Copies 80 then 160 dp in the shown tree and 160 then 80 in the off-screen tree, composed-first rule: 40 frames, pending, pending, not pending in every lap, `onLayoutNotSettled` 0. The same with `measuringRounds = 1`: 40 frames, `onLayoutNotSettled` 12. The same copies with the document's space first: settled at revision 3, no report. One 160 dp copy in the shown tree and one 80 dp copy off screen, document's space first: 40 frames, no end, `onLayoutNotSettled` 0. The consumer side was modelled, not run: it assumes, as the slice 10 part B device probe showed for one lap, that the off-screen tree composes fresh for each pending document after a shown one.
- P62 ran on 2026-12-09 on a Moto G6 (Android 9, 1080 by 2160 at 480 dpi, 60 Hz) against a Linux laptop (Ryzen 7 5800H, OpenJDK 21, the server held to 8 CPUs with `-Xmx6g`), for the window of "One frame in flight and a confirmed show". It was a throwaway patch on a5764073 in a temporary worktree, removed afterwards; the facts, the patch and the raw logs are in `.crew/reviews/pipeline-probe/` (`RESULTS.md`, probe A), which git ignores. Kotlin 2.4.21, Compose Multiplatform 1.13.0, Ktor 3.6.2, OkHttp 5.5.1, a release-like build that is not debuggable and is compiled with `cmd package compile -m speed -f`, the JSON codec with compression on.
  - The patch added `ConsumerMessage.ScreenApplied(revision, shown)`, a producer window of one unacknowledged revision, and a consumer that takes the next `Screen` only after the one before is handled. A pending document was handled when its report was sent, acknowledged with `shown = false`. A shown one was handled at its first draw and acknowledged after the next frame callback with `shown = true`.
  - Path: phone, 5 GHz Wi-Fi, a relay on the Mac, the laptop. The added delay was a TCP proxy that holds every chunk 150 ms each way, not `tc netem`.
  - Each cell ran three times for 300 s (105 s for the 1 s ticks). The window flag is per server process, so all window-off runs came first and all window-on runs about an hour later.
  - Results are in the table of that section. Without the window, the 1,000-row screen at 100 ms ticks was killed by `OutOfMemoryError` (heap limit 192 MB) after 100 to 110 s in all three runs, with 363, 366 and 378 documents received, all pending, none shown, and memory at 254, 272 and 254 MB. With it, all three runs lived 300 s with a peak of 134 to 139 MB.
  - No acknowledgement timeout fired on either side in any run.
- P63 ran on 2026-12-09 in the same setup (`RESULTS.md`, probe B), for spreading the first off-screen measuring. The off-screen tree composed its components in batches, one batch per frame, sized from a budget of 4, 8 or 16 ms. Screens of 50, 200 and 500 expandable panels or tickers, three runs per cell, 72 runs.
  - From the screen request to the first screen drawn, 500 panels: 4,838 ms today, 12,386 ms at 4 ms, 12,193 ms at 8 ms, 7,791 ms at 16 ms. 500 tickers: 1,284 ms today, 9,265, 8,226 and 1,703 ms.
  - Longest frame while measuring, 500 panels: 1,013 ms today, 903, 844 and 839 ms.
  - The frame that shows the final screen, 500 panels: 1,685 ms today, 1,470, 1,492 and 1,660 ms. At 200 panels it stayed near 0.6 s.
  - No run logged an ANR, and every run drew its screen.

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

Applied on 2026-11-20: the owner approved this wording, and rule 14 of .ai/rules/architecture.md carries it word for word. Its Column and Row check leaves out the problem message, the app's own UI: `git grep -n -E 'foundation.layout.(Column|Row)' -- consumer/src/commonMain ':!consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/problem'`.

Rule 14 of [the architecture rules](../../.ai/rules/architecture.md) and its checks still allow the top-to-bottom fallback and name `ScreenContent`. Proposed wording, for the engineering-manager to bring to the owner:

- Rule 14: "The core is server-side rendering, never server-driven rendering (principle I). The producer measures and arranges every screen and sends a positioned document. The consumer places each node where the producer put it and never arranges content on its own, in its public API or inside. No wire type, slot or screen holds only consumer catalog components."
- Rule 15: unchanged, with "renders server screens" meaning server-rendered documents.
- Checks: "`git grep -n -E 'foundation.layout.(Column|Row)' -- consumer/src/commonMain` finds nothing. `ScreenDocument.root` is a `DocumentNode.Box`. `SemanticsVisibilityTest` exists in `producer`. The consumer draws every node through one exhaustive `when` over `DocumentNode`."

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

Written on 2026-11-29 in design mode, on `docs/55/producer-session-design`, and updated on 2026-12-05 for current `main` and the owner's decisions. It designs T051 of [tasks.md](tasks.md): `Producer` and its builder, the screen registry, `ProducerLimits`, `ProducerObserver`, and the session's accept, open, not registered, replace and close paths of [the session state table](data-model.md#session-producer). It applies [ADR 0021](../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md) (one scene thread), [ADR 0028](../../docs/adr/0028-live-session-wakes-on-its-own-scene-invalidations.md) (a live screen wakes on its own changes) and [ADR 0031](../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md) with [T125's design](#t125-app-components-as-holes-194). The one new architecture choice, how a session runs and who owns its state, is [ADR 0032](../../docs/adr/0032-one-coroutine-owns-each-producer-session.md), accepted on 2026-12-05. This stack lands before the immutable collection slices of [R21](#r21-immutable-collections-for-ui-inputs-294), on `Map` and `List`.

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
- `ProducerObserver` has every member [producer-api.md](contracts/producer-api.md#observer) lists, `onMessageRefused` included, each with an empty default body, except `onSceneThreadHeld`, which R20 slice 3a adds. The builder's default is an internal observer that does nothing.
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
