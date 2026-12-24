# Created renderers for every value parameter (T055, #59)

Details of [T055](../research.md#created-renderers-for-every-value-parameter-t055-59).

Recorded on 2026-12-24 by the system-architect against main at `fb75ea90`. This is a design for the owner to approve before a worker starts. It changes the public API of `consumer` and two rows of [build-tooling.md](../contracts/build-tooling.md), and it needs [ADR 0044](../../../docs/adr/0044-find-created-renderers-by-class-name.md). The wire format and the catalog do not change.

Every probe named here was throwaway code on Kotlin 2.5.0, Compose Multiplatform 1.13.0, AGP 9.5.3 and JDK 25. "Not checked" marks what no probe settled.

## The design in short

For each marked composable the compiler plugin adds two things in its IR step, before the Compose compiler runs:

1. A renderer function in the composable's own file. It reads each parameter from the placed component, uses a copy of the parameter's default when the server left it out, and calls the composable once with every argument.
2. A small class in one fixed package. Its name comes from the component's name, and its only work is to call the renderer function.

The consumer library builds the class name from the component's name and loads that class the first time a screen places the component. So there is no index: no file, no build step and no list to read at start.

```kotlin
// written by the app, in Offer.kt
@ConsumerComposable
@Composable
fun Offer(title: String, badge: String = badgeFor(title), count: Int = 7) { ... }

// what the plugin adds, shown as source
@Composable
fun `Offer$SsrRenderer`(placed: PlacedComponentScope) {
    val title = placed.text("title")
    val badge = if (placed.isGiven("badge")) placed.text("badge") else badgeFor(title)
    val count = if (placed.isGiven("count")) placed.int("count") else 7
    Offer(title, badge, count)
}

package dev.tonholo.ssrcompose.renderers
class Offer_1 : ComponentRenderer {
    @Composable @NonRestartableComposable
    override fun Render(placed: PlacedComponentScope) = `Offer$SsrRenderer`(placed)
}
```

## Boundaries

| Module | Owns | Must not know |
|---|---|---|
| `core` | `RendererClass`: the rule from a component's name to its class name | how a class is made or loaded |
| `compiler-plugin` | the renderer function, the class, and the errors for a repeated name and a missing consumer library | the Gradle plugin, other modules' components |
| `consumer` | `ComponentRenderer`, the reads that renderers call, `CreatedRenderers` which loads a class by name, and the R8 rule | the compiler plugin, any list of components |
| `gradle-plugin` | adds `consumer` to each module in consumer mode | names of components |
| `tooling` | nothing for renderers. `RendererIndex.kt` of T055 is not made | |

## Interfaces

All of them are marked `@InternalSsrComposeApi`, because only created code and this repository call them. Compiled app modules hold calls to them, so a renamed function breaks modules compiled by an older plugin. The plugin and the library always have the same version in one build, so no other rule is needed before the first release.

In `core`, package `dev.tonholo.ssrcompose.core.catalog`:

```kotlin
@InternalSsrComposeApi
public object RendererClass {
    public const val PACKAGE: String = "dev.tonholo.ssrcompose.renderers"
    public fun simpleNameOf(component: String): String
    public fun nameOf(component: String): String // PACKAGE + "." + simpleNameOf(component)
}
```

`simpleNameOf` is the component's name, `_`, and a hexadecimal number. Bit `i` of that number is 1 when the character at index `i` differs from its own `lowercaseChar()`. `Offer` gives `Offer_1` and `offer` gives `offer_0`. Without it, `Card` and `card` would write one file on a disk that ignores case. A name has at most 64 characters, so a `ULong` holds the bits.

In `consumer`, package `dev.tonholo.ssrcompose.consumer.renderer`:

```kotlin
@InternalSsrComposeApi
public interface ComponentRenderer {
    @Composable
    public fun Render(placed: PlacedComponentScope)
}

@InternalSsrComposeApi public fun PlacedComponentScope.isGiven(name: String): Boolean
@InternalSsrComposeApi public fun PlacedComponentScope.int(name: String): Int
@InternalSsrComposeApi public fun PlacedComponentScope.float(name: String): Float
@InternalSsrComposeApi public fun <E : Enum<E>> PlacedComponentScope.choiceOf(name: String, entries: Array<E>): E
@InternalSsrComposeApi public fun PlacedComponentScope.texts(name: String): ImmutableList<String>
@InternalSsrComposeApi public fun PlacedComponentScope.wholes(name: String): ImmutableList<Long>
@InternalSsrComposeApi public fun PlacedComponentScope.ints(name: String): ImmutableList<Int>
@InternalSsrComposeApi public fun PlacedComponentScope.decimals(name: String): ImmutableList<Double>
@InternalSsrComposeApi public fun PlacedComponentScope.floats(name: String): ImmutableList<Float>
@InternalSsrComposeApi public fun PlacedComponentScope.flags(name: String): ImmutableList<Boolean>
@InternalSsrComposeApi public fun <E : Enum<E>> PlacedComponentScope.choicesOf(
    name: String,
    entries: Array<E>,
): ImmutableList<E>
```

Each read except `isGiven` has an `OrNull` twin with the same parameters and a nullable result, such as `intOrNull(name): Int?` and `choicesOfOrNull(name, entries): ImmutableList<E>?`. `isGiven` is true when the component's values hold the name, also when they hold `DataValue.None`.

Owner decision 2: these types are public with an opt-in marker. Recommended, because generated code in another module cannot call an `internal` function.

## Value kinds

The renderer picks the function from the parameter's Kotlin type:

| Kotlin type | Read, not nullable | Read, nullable |
|---|---|---|
| `String` | `text` | `textOrNull` |
| `Long` | `whole` | `wholeOrNull` |
| `Int` | `int` | `intOrNull` |
| `Double` | `decimal` | `decimalOrNull` |
| `Float` | `float` | `floatOrNull` |
| `Boolean` | `flag` | `flagOrNull` |
| an enum `E` | `choiceOf(name, E.values())` | `choiceOfOrNull(name, E.values())` |
| `List<String>`, `List<Long>`, `List<Int>` | `texts`, `wholes`, `ints` | the `OrNull` twins |
| `List<Double>`, `List<Float>`, `List<Boolean>` | `decimals`, `floats`, `flags` | the `OrNull` twins |
| `List<E>` | `choicesOf(name, E.values())` | `choicesOfOrNull(name, E.values())` |

What the parameter's shape adds:

| Shape | Renderer |
|---|---|
| required | the read from the table. A nullable one gets null for `None`, which is what the bridge sends for a required null |
| optional, with or without a nullable type | `if (placed.isGiven(name)) <read> else <copy of the default>` |
| `Modifier` with a default | the copy of the default |
| `Modifier` without a default | the `Modifier` companion object |
| a slot | no renderer is created for the composable until T075, as today. Bind it by hand |

- A whole number that does not fit an `Int` is a failed read, and so is a decimal number that turns into an infinite `Float`. The component is reported, the stand-in is `0` or `0f` (null for an `OrNull` read), and the screen becomes `ScreenProblem.Mismatch`. Nothing is cut off or clamped. A `Double` that a `Float` can only hold rounded is rounded.
- A list item of another kind, one that does not fit, or an unknown entry fails the whole list. The message names the component, the parameter, the index and what was found. The stand-in is an empty list.
- The enum's own `values()` is called, so an enum of another module works with no reflection. The probe used `DeprecationLevel` of the Kotlin library.
- The lists are `ImmutableList`, which is a `List`, so `ImmutableList<T>` parameters (#294) need only one more row in the type mapping.

Probe `everyKind` ran one composable with 21 parameters, all rows of the first table except some nullable twins, and got every value. Probe `failures` got `PlacedValueException` for `int`, `float` and `ints` out of range, for `None` in a required text and for an unknown entry. Inside a screen the same read reported once and gave `0`.

Owner decision 5: a number that does not fit is a `Mismatch`. Recommended: it is wrong data, and a wrapped number would be shown as a correct one.

## Defaults

The renderer holds a copy of each default expression. The IR step copies the expression with its own symbols, and replaces each use of an earlier parameter with the renderer's local for it. The locals are made in the order of the parameters, as Kotlin evaluates defaults. The renderer then calls the composable once with every argument, so the Compose compiler has no default to turn into a mask.

This works because the renderer is in the same file and class as the composable. A default may call a private function, and the renderer may too. The renderer of T029 sits in a file of its own and could not.

Measured with the real `PlacedComponentScope`:

- Three optional parameters, `subtitle = title.uppercase()`, `badge = badgeFor(title)` with `badgeFor` private in the file, and `count = 7`. Four screens in a row, with nothing given, then `badge`, then `badge` and `count`, then nothing again, each gave the right text. `badgeFor` ran only for the two screens without `badge`.
- 118 optional parameters, each default using the one before it, with none given and with every second one given. The renderer is 4,277 bytes of code and the composable itself 10,551, of the 65,535 a method may have.
- Defaults with `remember`, a composition local, a composable private function, a private class, a private object, a private constant, an object expression, a lambda, a local function, a reified inline call, `try` and an earlier `Modifier` parameter.
- An `inline` marked composable, and a file with `@JvmMultifileClass`.
- An `expect` with a default whose `actual` has none. The `actual` already holds the default when the IR step runs.

The limit is the method size, and the composable reaches it before the renderer, because it holds the same defaults plus its own code. That is reasoned from the two sizes above, not tested. Above the limit the Kotlin compiler fails with its own "method too large" error, and this plugin adds none. The catalog's limit stays at 118 parameters.

One difference to know: a default that reads state now makes the renderer run again, and with it the composable. The user sees the same result.

## Recomposition

- The Compose compiler makes the renderer function skippable, since `PlacedComponentScope` is `@Immutable` and compares by value. In the probe the parent ran again with an equal scope, and neither the renderer nor the composable ran.
- There is one call of the composable in the renderer, so its place in the composition never changes. The probe changed a value, gave a missing value and left it out again, and a `remember` in the composable kept its first value each time.
- A list parameter is a new list each time the renderer runs. The renderer runs only when a value of its component changed, so the composable has to run then anyway.

## Names

- The renderer function is `<Name>$SsrRenderer`. It exists only in IR, so no source code can call it and the editor never shows it. A user function `<Name>Renderer` in the package has another name. Only a function the user writes in backticks with that exact `$` name, in the same file and with the same parameter, could clash.
- The class of the other package holds the component's name only, not the user's package. Component names are unique in a catalog, so two modules that mark the same name are an error in any case, in the same package or not.
- Both names depend only on the composable's name, so they are the same in every build.

A repeated name fails in one of these places:

| Where the two are | What reports it | Probe |
|---|---|---|
| one module, compiled together | the plugin's IR step, at both functions | yes. Without the check the compile passes and one renderer silently wins |
| one module, only one file compiled again | the same step, which looks for the class in the compiler's output folder | yes |
| two modules | `ssrCatalogBundle`, naming both places (T047, not built yet), and before that D8: "Type ... is defined multiple times" | D8, yes |

Under Gradle's incremental compile, the outputs of the files that are compiled again are deleted first. So a class that is still in the output folder belongs to another file. The step looks only when `JVMConfigurationKeys.INCREMENTAL_COMPILATION_COMPONENTS` is set, because a plain `kotlinc` into an old folder would find its own last output. Moving a composable to another file, swapping the names of two files, and a compile of several rounds gave no false error.

## Finding a renderer

```kotlin
internal class CreatedRenderers {
    fun find(name: String): (@Composable (PlacedComponentScope) -> Unit)?
}

internal expect fun createRenderer(className: String): ComponentRenderer?
```

`find` keeps each renderer it found in a plain map, and keeps nothing for a name it did not find. It is called only in composition, on the main thread, and `SsrScreen` remembers one instance. `createRenderer` has the same body in `androidMain` and `jvmMain`: `Class.forName` with the class loader of `ComponentRenderer`, then the constructor with no parameters. It returns null for `ClassNotFoundException` and catches nothing else.

`consumer` publishes one R8 rule in its AAR:

```
-keep,allowoptimization class dev.tonholo.ssrcompose.renderers.** implements dev.tonholo.ssrcompose.consumer.renderer.ComponentRenderer { public <init>(); }
```

The R8 inside AGP 9.5.3 ran on the probe's classes. With the rule the renamed app found and ran the renderer, and the interface, the scope and the composable's own class were renamed. Without the rule it failed with `ClassNotFoundException`. The rule was found in `proguard.txt` of the built AAR. The rule also keeps marked composables that no app code calls, which is what the server needs.

What each way costs in milliseconds, from 5 runs in a new JVM each. The table shows the run with the median start. "First 100" finds 100 different components:

| Way | 1,000: start | first 100 | 20,000: start | first 100 |
|---|---|---|---|---|
| class by name (chosen) | 0.02 | 50 | 0.02 | 73 |
| resource with names, class by name | 19 | 33 | 58 | 32 |
| `ServiceLoader`, one entry per component | 198 | 0.6 | 1,305 | 0.7 |
| one class that makes every renderer | 125 | 0.6 | 1,065 | 1.4 |

On a slow phone, taken as 5 to 10 times slower than this machine, reading a resource of 20,000 names takes 0.3 to 0.6 s at start, and the two eager ways 5 to 13 s. The factor is an assumption, and no phone was measured. The chosen way costs nothing at start. Its cost is one class load for each different component name, once in the life of the app, about 0.5 to 0.7 ms each on a cold JVM. The renderer classes must be loaded to be used, so no way avoids that part.

In DEX a marked composable with four parameters grows by 1,135 bytes, or 1.1 MB for 1,000 components and 23 MB for 20,000. Without `@NonRestartableComposable` on `Render` it is 1,584 bytes.

Owner decision 1: no index, and a class found by name. Recommended, see [ADR 0044](../../../docs/adr/0044-find-created-renderers-by-class-name.md).

## No renderer, or no index

- An app with no marked composable has no class in the package. Nothing is read at start, and the screen connects and draws server content.
- There is no index that can be missing or hold a name twice.
- A component with neither a binding nor a renderer is reported as today: `ScreenProblem.Mismatch` with its name.
- A module that marks composables but has only `core` on its classpath gets no renderer today, with no message. The probe confirmed it: the build passes and writes a fragment and no class. The Gradle plugin adds only `core` by itself. So the Gradle plugin also adds `consumer`, and the compiler plugin fails the build at the marked function when `PlacedComponentScope` is not on the classpath: "The marked composable 'X' needs the ssr-compose consumer library. Add dev.tonholo.ssrcompose:consumer to this module."

Owner decision 4: the Gradle plugin adds `consumer`, at its own version, as an `implementation` dependency of every module in consumer mode. Recommended. The probe did it with `withDependencies` on the source set's `implementation` configuration, because the mode is known only after the build script ran, and the renderer was then created. It was checked in a JVM module, not in an Android or multiplatform one.

## `SsrScreen`

Owner decision 3, recommended:

```kotlin
@Composable
public fun SsrScreen(
    screen: String,
    catalogVersion: CatalogVersion,
    connection: suspend () -> Connection,
    app: AppIdentity,
    modifier: Modifier = Modifier,
    bindings: ComponentBindings = noBindings,
    fonts: AppFonts? = null,
    unavailable: @Composable (problem: ScreenProblem, retry: () -> Unit) -> Unit = defaultUnavailable,
)
```

- `noBindings` is a private top-level value, as `defaultUnavailable` is, so each recomposition gets the same instance.
- A hand-written binding wins over a created renderer of the same name. So existing apps keep working, a team can replace one renderer, and a composable with a slot is bound by hand next to created ones.
- `bindings` moves behind `modifier`, because it is optional now. A caller with named arguments does not change. One function is enough, so there is no second overload.
- `catalogVersion` stays until T047 reads it from a resource.

## Data flow

1. Compile: the consumer checker reports bad functions and writes fragments, as today. The IR step then stops at the first of these: the Compose compiler ran first, the consumer library is missing, a name is repeated. Else it adds the function and the class for each marked composable that has only value and `Modifier` parameters.
2. The Compose compiler transforms both, like any code of the app.
3. The class is written with the file entry of the composable's source file. That is how the Kotlin incremental compiler knows which source it belongs to.
4. At run time `BoundComponent` asks the hand-written bindings, then `CreatedRenderers`, and reports the component when both have nothing.

The IR step makes a new `IrFile` with the fixed package and the user file's `fileEntry`, and adds it to the module. No FIR declaration is needed, so `RendererDeclarationGenerator`, `RendererKey` and the created file names of T029 are deleted. `PluginOrderGuard` looks at the marked composables themselves for `$composer`.

## Incremental builds

A real Gradle build with the incremental Kotlin compiler, three marked files and one plain file:

| Edit | Result |
|---|---|
| change a private default function | only that file's class and its renderer class are written again |
| rename the composable | the old class is gone and the new one is there |
| delete the file | its class and its renderer class are gone |
| remove the annotation | the renderer class is gone, the file's class is written again |
| add the same name in another file | the build fails, and the classes stay as they were |
| move the composable to a new file | the class is written from the new file |

The Kotlin compiler removes stale classes by itself, so nothing else has to. The untouched classes kept their time stamps. The fragment of a deleted file stays, which is #152 and not part of this design.

## The contract test

`contract-tests` has a JVM target today, and its `jvmTest` already sees the internals of `consumer` through `consumerFriend`. So the test goes in `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConsumerRendererContractTest.kt`, not in `androidHostTest`. The `compose` convention plugin is already applied. The wiring that ran:

```kotlin
tasks.named<KotlinCompile>("compileTestKotlinJvm") {
    friendPaths.from(consumerFriend)
    compilerOptions.freeCompilerArgs.addAll(
        "-P", "plugin:dev.tonholo.ssrcompose:mode=consumer",
        "-Xcompiler-plugin-order=dev.tonholo.ssrcompose>androidx.compose.compiler.plugins.kotlin",
    )
}

dependencies {
    "kotlinCompilerPluginClasspathJvmTest"(projects.compilerPlugin)
}
```

With it, all existing JVM tests of `contract-tests` and `consumer` passed. A producer screen with `ComponentBindings {}` drew a marked composable through its created renderer.

## `ConsumerFonts`

Owner decision 6: take the last sentence of T055 out and make it an item of its own. It shares nothing with renderers. It has to turn font files into a `FontFamily`, which on Android needs a resource id or an asset and on desktop a class path resource, so it needs its own design. Until then an app writes `AppFonts` by hand.

## Constraints

- No work at start that grows with the catalog, and one class load per different component name.
- No work in a build for a module whose sources did not change.
- Security: the component's name comes from the server and becomes part of a class name. `RendererClass.PACKAGE` is a fixed prefix, but the wire does not promise that a name is an identifier. `CreatedRenderers.find` returns null when `isKotlinIdentifier(text = name)` is false, before it builds a class name, so a name with a dot never leaves the package. Only found renderers are kept, so a server cannot fill the memory with unknown names.

## Invariants

1. A missing optional parameter uses the composable's own default, evaluated in the order of the parameters. Check: the default tests of slice 4.
2. A created renderer calls its composable exactly once, and an equal scope skips it. Check: the recomposition tests of slice 2.
3. No number is cut off without a problem. Check: `RendererReadsTest`.
4. Two marked composables with one name never compile in one module. Check: `RepeatedNameTest` and the incremental functional test.
5. A renderer class exists exactly when its marked composable does. Check: `ConsumerRendererIncrementalTest`, against a clean build.
6. The class name rule has one definition, in `core`. Check: `grep -rn "ssrcompose.renderers" --include=*.kt --include=*.pro .` finds `RendererClass.kt`, its test and the R8 rule only.
7. An app with no marked composable connects and draws a server screen without `bindings` ([architecture rule 15](../../../.ai/rules/architecture.md)). Check: a contract test of slice 5.

## Risks

- `IrFileImpl` with a user file's entry is compiler API with no promise. A Kotlin update can break it. The contract test and the incremental test fail then.
- A compile error in a copied default points to the composable's file and line, since the copy keeps its offsets. Not checked.
- Not checked: an app running on a device, an Android variant compile of a marked module, a dynamic feature module (its classes may be in another class loader), and the Kotlin toolchain's own incremental compile.
- A plain `kotlinc` build into a folder with old classes keeps stale classes, as for all its classes.

## Rejected alternatives

- One call for each set of missing parameters: 2 to the power of 118 calls. Even 16 optional parameters give 65,536.
- Calling the composable in the form with the mask, after the Compose compiler. It needs a second compiler plugin id that runs after Compose, and it ties us to Compose's private parameter layout: 16 extra `int` parameters for 118 parameters in the probe. Not tried, because copying the defaults works.
- Copying the defaults into a renderer in a file of its own. A private function is not reachable from there: T029 saw a private callee crash the IR lowering.
- An index resource read at start, as [R7](R7-consumer-renderers.md#consumer-side-one-renderer-per-marked-composable) planned. It costs a part step, a bundle step and a loader, it needs the same class loading and R8 rule, and it can be stale, missing or doubled.
- An index class made in the app module. The app's compile would need the entries of its own sources before it runs, so the class would have to be written as bytecode in a later step.
- `ServiceLoader` with one entry per component makes every renderer at start. With one entry per module it needs the same aggregate class as above.

## Slices

Each is one pull request of at most 800 changed lines, tests first. Slice 1 and slice 6 can be built at the same time. After slice 2, slices 3 and 5 can be built at the same time. Slice 4 follows slice 3.

### Slice 1: the reads and the class name

- Files: `core/.../core/catalog/RendererClass.kt`, `consumer/.../consumer/renderer/ComponentRenderer.kt`, `consumer/.../consumer/renderer/RendererReads.kt`, and new messages in `consumer/.../internal/read/PlacedValueProblems.kt`.
- Tests, `RendererClassTest` in `core/src/commonTest`: `Card` and `card` give names that differ when case is ignored. Break: return the plain name.
- Tests, `RendererReadsTest` in `consumer/src/commonTest`: each read gives its value; the smallest and largest `Int` pass and one past each fails; a too large decimal fails as `Float`; a wrong item fails the list and the message has its index; an unknown entry fails; a failure in a screen reports once and gives the stand-in; `isGiven` is true for `None`. Breaks: `toInt()` with no check, `toFloat()` with no check, `mapNotNull` for the items, `isGiven` as `values[name] != DataValue.None`.

### Slice 2: the renderer in the composable's file

- Depends on slice 1. Text parameters only, as today.
- Files: `compiler-plugin/.../consumer/renderer/ir/RendererIrGenerationExtension.kt`, `RendererFunctionBuilder.kt` and `RendererClassBuilder.kt` in the same folder, `RendererNames.kt`, `PluginOrderGuard.kt`, `ConsumerFirRegistrar.kt`, `contract-tests/build.gradle.kts`. Deleted: `RendererDeclarationGenerator.kt`, `RendererKey.kt`, `RendererBodyGenerator.kt`, and in `RendererExperimentTest` the tests that call `GreetingRenderer`, `CounterRenderer` or `SectionRenderer` by name, with their fixtures.
- Tests, `ConsumerRendererContractTest`: a text reaches the composable; a missing required text throws `PlacedValueException`; an equal scope does not run the composable again; a changed text keeps a remembered value; a user function `GreetingRenderer(placed)` in the package compiles. Breaks: pass an empty string, use the `OrNull` read, compose the renderer under a `key` that changes, name the function `GreetingRenderer`. For the equal scope, mark the renderer function `@NonSkippableComposable`.
- The order guard test of `RendererExperimentTest` stays and must pass.

### Slice 3: every value kind

- Depends on slice 2. Files: `RendererReadCalls.kt` in the `ir` folder, with the type table, and the filter for which composables get a renderer.
- Tests in `ConsumerRendererContractTest`: one composable with every row of the table; the same with nullable types and `None`; an enum of another module; an `Int` out of range. Breaks: swap `int` and `whole` (the compile fails), use the strict read for a nullable type, leave out one row.
- Composables with an optional or `Modifier` parameter still get no renderer.

### Slice 4: defaults

- Depends on slice 3. Files: `DefaultCopies.kt` in the `ir` folder and the function builder.
- Tests, `RendererDefaultsContractTest`: the three-parameter case of this design with each parameter missing in turn; `None` for an optional nullable parameter gives null and not the default; 118 optional parameters; a `Modifier` with and without a default; an `expect` default; a default with a local function, an object and a lambda. Breaks: always read, do not replace the parameter uses, treat `None` as missing, leave out the `Modifier` argument.

### Slice 5: `SsrScreen` without bindings

- Depends on slice 2. Files: `consumer/.../internal/renderer/CreatedRenderers.kt` with `createRenderer` in `androidMain` and `jvmMain`, `internal/measure/MeasuredTree.kt` (`AppComponents` holds the renderers and answers `find`), `internal/document/BoundComponent.kt`, `SsrScreen.kt`, `consumer/consumer-rules.pro`, `consumer/build.gradle.kts` (`optimization.consumerKeepRules` with `publish = true`), `contracts/consumer-api.md`.
- Tests, `CreatedRenderersContractTest` in `contract-tests/src/jvmTest`: a producer screen with no `bindings` draws a marked composable; a hand-written binding wins; an unknown component is a `Mismatch`; a name with a dot gives nothing and loads no class; a screen with only server content draws. Breaks: skip the lookup, ask the renderers first, throw for a missing class, remove the identifier check.
- A Gradle check like `VerifyAarAssets` that the AAR's `proguard.txt` holds the rule. Break: `publish = false`.

### Slice 6: the consumer library in every consumer module

- Depends on nothing. Files: `gradle-plugin/.../PluginCoordinates.kt`, `ssr-compose-plugin.properties`, `gradle-plugin/build.gradle.kts`, `SsrComposePlugin.kt`.
- Tests in `SsrComposePluginTest` and `KmpAndroidFragmentsTest`: a consumer module has the dependency and a producer module does not. Break: add it in every mode.

### Slice 7: repeated names, a missing library and incremental builds

- Depends on slices 2 and 6. Files: `RepeatedNames.kt` in the `ir` folder, `SsrCompilerPluginRegistrar.kt` (passes the output folder when the compile is incremental), `RendererDiagnostics.kt`, `ConsumerComposableChecker.kt` for the missing library.
- Tests, `RepeatedNameTest` in `compiler-plugin`: two packages with one name fail at both functions; a module without the consumer library fails at the function. The step checks for a repeated name before it looks up `ComponentRenderer`, so the small `PlacedComponentScope` stand-in of the compile tests is enough. Fixtures that have marked composables and no `PlacedComponentScope` need the stand-in too, once the missing library is an error.
- Tests, `ConsumerRendererIncrementalTest` in `gradle-plugin/src/functionalTest`: each row of the incremental table, compared with a clean build as `NamedBridgeIncrementalTest` does. Breaks: give the new `IrFile` an entry of its own (expected: the stale class stays, not tried), remove the output folder check.

### Slice 8: contracts and samples

- Depends on all. `contracts/build-tooling.md`: `ssrCatalogPart` and `ssrCatalogBundle` lose their sentences about renderer entries and the renderer index. `docs/limitations.md` gains the slot limit. The sample app drops the bindings of its composables that have no slot.

## Validation checklist

1. The renderer function is in the composable's own file and is not declared in FIR.
2. `RendererClass` is the only definition of the package and the name rule.
3. The plugin copies defaults in parameter order, and replaces every use of an earlier parameter.
4. `isGiven` decides between value and default, and `None` never picks the default.
5. The created call passes every argument.
6. `Int` and `Float` reads fail for a value that does not fit.
7. A repeated name fails in a clean build and in an incremental one.
8. The new `IrFile` uses the source file's entry, and the incremental tests compare with a clean build.
9. The R8 rule is in the AAR and matches `RendererClass.PACKAGE`.
10. `CreatedRenderers` checks the name before it builds a class name, and catches only `ClassNotFoundException`.
11. A hand-written binding wins, and `noBindings` is one instance.
12. No resource, no build step and no class lists the renderers.
13. A module without the consumer library fails at the marked function.
14. T064 and T075 can add a row to the type table and a name set to `isGiven`, with no other change.

## Owner decisions

1. Find a renderer by its class name, with no index. Recommended (ADR 0044).
2. New public types behind `@InternalSsrComposeApi` in `core` and `consumer`. Recommended.
3. `SsrScreen` with an optional `bindings` that wins over created renderers. Recommended.
4. The Gradle plugin adds `consumer` to modules in consumer mode. Recommended.
5. A number that does not fit is a `Mismatch`. Recommended.
6. `ConsumerFonts` becomes an item of its own. Recommended.
