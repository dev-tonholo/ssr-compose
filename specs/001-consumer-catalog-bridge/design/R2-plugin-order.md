# The order of the two compiler plugins is a correctness matter

Details of [R2](../research.md#r2-the-order-of-the-two-compiler-plugins-is-a-correctness-matter).

Decision: the bridge plugin's IR step must run before the Compose compiler's. The Gradle plugin passes `-Xcompiler-plugin-order=<bridge>><compose>` itself, and the bridge plugin keeps a guard that stops the build with a clear message if it runs second. Whether the Kotlin toolchain plugin can add the flag itself is still open (T101); in the probe below, the module sets it by hand.

Checked by experiment:

- With the right order it works. With the wrong order and no guard, the build passes and the program fails at run time with `NoClassDefFoundError: androidx/compose/runtime/internal/ComposableFunction0`. That is a silent miscompile.
- The order flag controls this in Gradle, both ways.
- The guard turns the wrong order into a compile error.
- The compile-testing library hides every plugin behind one ID, so the flag cannot be tested there. Only list order counts in those tests.

Checked in the Kotlin toolchain probe (T030, run on 2026-11-16 with Kotlin toolchain 0.14.0 and Kotlin 2.4.21; the setup and `<probe>` are explained in [R5](R5-build-tool-plugins.md#the-kotlin-toolchain-probe-t030)):

- The toolchain has no setting for plugin order. Its documentation page on compiler plugins and the output of `<probe> show settings` list none.
- The toolchain builds the compiler arguments itself. For the `app` module (`mode=producer`), the run's `build/logs/<run>/debug.log` has a `Kotlin compiler args:` line. This one is from the run `amper_2026-11-16_18-51-37_90046-53686_build`. These are the plugin parts of it, with long paths shortened:

```
-Xplugin=<cache>/kotlin-compose-compiler-plugin-embeddable-2.4.21.jar,~/.m2/repository/dev/tonholo/ssrcompose/compiler-plugin/unspecified/compiler-plugin-unspecified.jar,~/.m2/repository/dev/tonholo/ssrcompose/catalog-model/unspecified/catalog-model-unspecified.jar,<stdlib, annotations and serialization-json jars>,~/.m2/repository/dev/tonholo/ssrcompose/core-jvm/unspecified/core-jvm-unspecified.jar,<serialization-core and coroutines jars>
-P plugin:androidx.compose.compiler.plugins.kotlin:generateFunctionKeyMetaAnnotations=true,plugin:androidx.compose.compiler.plugins.kotlin:sourceInformation=true,plugin:dev.tonholo.ssrcompose:mode=producer
-Xcompiler-plugin-order=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin
-verbose
```

- In that one `-Xplugin=` argument the Compose compiler is first and this plugin is second. The module's `freeCompilerArgs` come after the plugin arguments, so a flag written there reaches the compiler as written. The module file of `app` in [R5](R5-build-tool-plugins.md#the-kotlin-toolchain-probe-t030) passes the order flag that way.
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

Not checked: adding the flag from a `KotlinCompilerPluginSupportPlugin` (T025 passed it from a plain `build.gradle.kts`), and that the Android Gradle Plugin keeps it. Also not checked: that the toolchain plugin of T101 can add the flag itself (see [Open risk for T101](R5-build-tool-plugins.md#open-risk-for-t101) in R5), an Android IR-order subprocess trace, and the internal Kotlin toolchain source code that builds the `-Xplugin=` list.
