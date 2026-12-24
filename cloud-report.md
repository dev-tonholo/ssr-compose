# Compat probe report

Base and last code commit: `725bf09b2`. `crew/compat-probe` has no commits of its own, because the probe delivers no code.

## Result in short

- The main code compiles on 2.4.20, 2.4.21, 2.5.0 and 2.5.20-Beta1. It does not compile on 2.4.0 and 2.4.10 (7 errors).
- A plugin built with 2.5.0 breaks on every other version tried. The smallest break is on 2.4.20 and 2.4.21 (one missing method). The largest is on 2.5.20-Beta1.
- Everything rebuilt on 2.5.20-Beta1 passes all 287 tests. Every break there is binary only.
- The enum workaround of research R3 did not work in the small form tried here, on 2.4.0, 2.4.21 and 2.5.0 alike. See the open questions.

## Versions

| Version | Main code compiles | Link check, 2.5.0 build | Tests, main classes from 2.5.0 |
|---|---|---|---|
| 2.4.0 | no, 7 errors | 5 problems | 103 of 287 fail |
| 2.4.10 | no, 7 errors | 5 problems | 103 of 287 fail |
| 2.4.20 | yes | 1 problem | 8 fail: 1 plugin break, 7 test fixture |
| 2.4.21 | yes | 1 problem | 8 fail: 1 plugin break, 7 test fixture |
| 2.5.0 (today) | yes | 0 problems | 287 run, 0 fail, 1 skipped |
| 2.5.20-Beta1 | yes, 4 new deprecation warnings | 26 problems | 87 of 287 fail |

The 7 fixture failures are `BridgeCompositionTest`. `BridgeCompositionRunner.fixture.kt:65` and `:67` use name based destructuring, which needs language version 2.5. They say nothing about the plugin. The counts for 2.4.0 and 2.4.10 may include the same 7.

## Broken symbols

Paths are under `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/`. "Source" means our code does not compile. "Binary" means classes built with 2.5.0 fail to link or are not called.

| Symbol | Our file and line | FIR or IR | Breaks on | Kind | What replaces it |
|---|---|---|---|---|---|
| Top level `cli.common.messages.report` import | `SsrCompilerPluginRegistrar.kt:17`, `producer/BridgeExtensionRegistration.kt:10` | neither (CLI) | 2.4.0, 2.4.10 | source | It does not exist there. Our calls already bind to the `MessageCollector.report` member, so only the import fails |
| `config.MessageCollectorAccess` | `SsrCompilerPluginRegistrar.kt:21`, `:30` | neither | 2.4.0, 2.4.10 | source | The annotation does not exist there, and no opt-in is needed |
| `DeclarationCheckers.namedFunctionCheckers` | `consumer/renderer/fir/checker/RendererCheckersExtension.kt:14` | FIR | 2.4.0, 2.4.10 | source and binary | Named `simpleFunctionCheckers` there. In a binary run our override is never called, so `RendererComposableChecker` would be silently skipped (inferred from the link check) |
| `IrDiagnosticReporter.report(factory, message, location)` | `ir/PluginOrderGuard.kt:46-50` | IR | 2.4.0, 2.4.10 | source and binary | `report(factory, message)`, with no location |
| `FirResolvedQualifierBuilder.qualifierSymbol` setter | `producer/fir/InternalApiOptIn.kt:53` | FIR | 2.4.0, 2.4.10 | source and binary | `symbol` |
| `ir.util.isTopLevelInPackage(IrDeclarationWithName, ...)` | `producer/text/TextCallRewriter.kt:48` | IR | 2.4.0, 2.4.10 | binary | Takes `IrFunction` there. Our source compiles unchanged |
| `IrDiagnosticReporter.at$default(element, file, sourceElement)` | `producer/text/TextCallRewriter.kt:81` | IR | 2.4.0, 2.4.10, 2.4.20, 2.4.21 | binary | `at(element, file)`, with no default argument. In 2.5.0 the three argument form is `at(element, file, sourceElement)`, older ones have `at(sourceElement, element, file)`. Our source compiles unchanged |
| `FirNamedFunctionSymbol.rawStatus`, declared on `FirCallableSymbol` | `consumer/renderer/fir/RendererDeclarationGenerator.kt:82`, `:105`, `consumer/renderer/fir/checker/RendererComposableChecker.kt:46` | FIR | 2.5.20-Beta1 | binary | The return type narrowed from `FirDeclarationStatus` to `FirCallableDeclarationStatus` |
| `DiagnosticFactory1DelegateProvider` constructor, reached by the inline `error1`, with `AbstractSourceElementPositioningStrategy`, `SourceElementPositioningStrategy` and `SourceElementPositioningStrategies` | `consumer/renderer/diagnostic/RendererDiagnostics.kt:17`, `:18`, `producer/diagnostic/BridgeDiagnostics.kt:13`, `producer/diagnostic/TextDiagnostics.kt:13` | FIR (`TextDiagnostics` is reported from IR) | 2.5.20-Beta1 | binary | The three classes are gone. The constructor takes `PositioningStrategyKind`. `error1<PsiElement, ...>` still compiles and is deprecated |
| `reportOn$default(..., AbstractSourceElementPositioningStrategy, ...)` | `consumer/ConsumerComposableChecker.kt:28`, `consumer/EmptyChoiceReadChecker.kt:31`, `consumer/renderer/fir/checker/RendererComposableChecker.kt:31`, `producer/fir/RefusedBridgeCheckers.kt:54`, `:88`, `producer/fir/UnplaceableBridgeCheckers.kt:45` | FIR | 2.5.20-Beta1 | binary | The last parameter is `PositioningStrategyKind`. Our source compiles unchanged |

The compile errors of 2.4.0 and 2.4.10 are the source rows above. More errors could appear after these are fixed. The link check does not read annotations.

The 26 problems on 2.5.20-Beta1 are one line per missing symbol and using class: 15 missing classes, 3 constructors, 6 `reportOn$default` and 2 `getRawStatus`.

## Red output, first of each kind

Source, 2.4.0:

```
e: compiler-plugin/.../SsrCompilerPluginRegistrar.kt:17:49 Unresolved reference 'report'.
e: compiler-plugin/.../SsrCompilerPluginRegistrar.kt:21:36 Unresolved reference 'MessageCollectorAccess'.
e: compiler-plugin/.../RendererCheckersExtension.kt:14:9 'namedFunctionCheckers' overrides nothing.
e: compiler-plugin/.../PluginOrderGuard.kt:49:13 No parameter with name 'location' found.
e: compiler-plugin/.../InternalApiOptIn.kt:53:21 Unresolved reference 'qualifierSymbol'.
```

Link check, 2.4.20:

```
METHOD org/jetbrains/kotlin/ir/IrDiagnosticReporter at$default(...)  used by producer/text/TextCallRewriter
```

Tests, 2.5.20-Beta1:

```
java.lang.NoSuchMethodError: 'org.jetbrains.kotlin.fir.declarations.FirDeclarationStatus org.jetbrains.kotlin.fir.symbols.impl.FirNamedFunctionSymbol.getRawStatus()'
java.lang.NoClassDefFoundError: org/jetbrains/kotlin/diagnostics/SourceElementPositioningStrategies
```

Tests, 2.4.0:

```
java.lang.NoSuchMethodError: 'void org.jetbrains.kotlin.fir.expressions.builder.FirResolvedQualifierBuilder.setQualifierSymbol(org.jetbrains.kotlin.fir.symbols.impl.FirClassLikeSymbol)'
```

## Test run: a trap worth knowing

Changing only the version of the two test dependencies is not enough below 2.5.0. Gradle keeps compiler 2.5.0 (the higher one) next to the older Compose plugin. The first runs of 2.4.0 to 2.4.21 were wrong for this reason (139 failures, `NoClassDefFoundError: org/jetbrains/kotlin/ir/interpreter/UtilsKt` from the Compose plugin). The numbers above come from runs with the version forced, checked with `dependencyInsight`.

## Enum workaround (R3)

The throwaway test registers a FIR generator that creates `enum class probe.Color` with `createTopLevelClass`, casts `klass.declarations` to `MutableList` and adds two `buildEnumEntry` entries plus `values`, `valueOf` and `entries` from `EnumClassUtilsKt`. An IR extension fills the constructor and the entry initializers.

- As R3 describes it, the file fails with `Unresolved reference 'RED'`, `'entries'`, `'valueOf'` and `'values'`, on 2.4.0, 2.4.21 and 2.5.0.
- Likely cause (read from `FirDeclaredMemberScopeProvider` bytecode): a class with a plugin origin gets a generated member scope that asks the extension for callables and does not read `declarations`.
- With a class built by `buildRegularClass` and a non plugin origin (`Library`, `Synthetic.DataClassMember`, `SamConstructor`), the entries resolve and FIR to IR conversion then crashes. With `containingClassForStaticMemberAttr` set on each entry the crash is `IllegalStateException: IrEnumEntrySymbolImpl is already bound`. A `Source` origin is refused without a source element.
- I stopped after about 12 of the 30 minutes and did not find a working form. The IR part never ran, so it is unproven.

Symbols the R3 form needs: `FirRegularClass.declarations` (with `DirectDeclarationsAccess`), `buildEnumEntry` and the setters of `FirEnumEntryBuilder`, `FirEnumEntrySymbol`, `FirResolvedDeclarationStatusImpl`, `EnumClassUtilsKt.generateValuesFunction`, `generateValueOfFunction` and `generateEntriesGetter`, `FirResolvePhase`, `createTopLevelClass`, `ClassBuildingContext.superType`, `buildResolvedTypeRef`, `CallableId`, `StandardClassIds.Enum`. For IR: `IrDelegatingConstructorCallImpl`, `IrEnumConstructorCallImpl`, `IrInstanceInitializerCallImpl`, `IrEnumEntry.initializerExpression`, `buildConstructor`, `irBuiltIns.enumClass`.

Link check of the compiled probe classes (FIR and IR symbols): 0 problems on 2.4.0 to 2.5.0. On 2.5.20-Beta1:

| Symbol | Kind | What is there instead |
|---|---|---|
| `FirResolvedDeclarationStatusImpl` | missing class | `FirResolvedCallableDeclarationStatusImpl` and `FirResolvedClassLikeDeclarationStatusImpl` exist |
| `generateValuesFunction`, `generateValueOfFunction`, `generateEntriesGetter` (symbol forms) | other parameters | No package and class name parameters |
| `FirEnumEntryBuilder.setStatus(FirDeclarationStatus)` | other parameter type | `setStatus(FirCallableDeclarationStatus)` |

Also noticed, not tried: `FirRegularClass.replaceDeclarations` exists in 2.4.0 and 2.5.20-Beta1, which would avoid the unchecked cast.

## Reading the compiler version

| Jar | `META-INF/compiler.version` | `KotlinCompilerVersion.VERSION` |
|---|---|---|
| 2.4.0 | 2.4.0 | 2.4.0 |
| 2.4.10 | 2.4.10 | 2.4.10 |
| 2.4.20 | 2.4.20 | 2.4.20 |
| 2.4.21 | 2.4.21 | 2.4.21 |
| 2.5.0 | 2.5.0 | 2.5.0 |
| 2.5.20-Beta1 | 2.5.20-Beta1 | 2.5.20-Beta1 |

`VERSION` is not a compile time constant (`javap -constants` shows no value), so compiled code reads the running compiler's value. The IDE's bundled compiler was not checked.

## Commands

All Gradle runs after the first used `-I mirror.init.gradle.kts`.

| Command | Exit |
|---|---|
| `./gradlew :compiler-plugin:test`, several times without and with early forms of the init script | 1, dependency download only |
| `:compiler-plugin:test --refresh-dependencies`, base | 0, 192 s, 287 tests |
| `:compiler-plugin:compileKotlin -PprobeCompile=<v> --rerun-tasks`, 2.4.20, 2.4.21, 2.5.20-Beta1 | 0 |
| the same, 2.4.0, 2.4.10 | 1 |
| `java LinkCheck <2.5.0 classes> <2.5.0 jar> <v jar> <stdlib>`, all six versions | 0 |
| `:compiler-plugin:test -PprobeTest=<v> --continue`, 2.4.0, 2.4.10, 2.4.20, 2.4.21, 2.5.20-Beta1 | 1 |
| `:compiler-plugin:test --continue` with `kotlin = "2.5.20-Beta1"` in the catalog | 0, 150 s, 287 tests, 0 fail |
| `:compiler-plugin:test --tests '*EnumProbeTest'`, all variants | 1 |
| `:compiler-plugin:compileTestKotlin` for the two probe variants | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Throwaway changes

All were undone. None was committed.

The init script, kept outside the repository, because `repo.maven.apache.org` and `plugins.gradle.org` answered 404 at random for files that exist:

```kotlin
beforeSettings {
    val mirror = "https://maven-central.storage-download.googleapis.com/maven2"
    pluginManagement.repositories { google(); maven(mirror); mavenCentral(); gradlePluginPortal() }
    dependencyResolutionManagement.repositories { google(); maven(mirror) }
}
```

Build patch for steps 2 and 3:

```diff
diff --git a/compiler-plugin/build.gradle.kts b/compiler-plugin/build.gradle.kts
index 9bc8651..8f2986e 100644
--- a/compiler-plugin/build.gradle.kts
+++ b/compiler-plugin/build.gradle.kts
@@ -19,12 +19,16 @@ tasks.named<KotlinCompile>("compileTestKotlin") {
     exclude("**/*.fixture.kt")
 }
 
+val kotlinToday = libs.versions.kotlin.get()
+val probeCompile = providers.gradleProperty("probeCompile").getOrElse(kotlinToday)
+val probeTest = providers.gradleProperty("probeTest").getOrElse(kotlinToday)
+
 dependencies {
     implementation(projects.catalogModel)
-    compileOnly(libs.kotlin.compiler.embeddable)
+    compileOnly("org.jetbrains.kotlin:kotlin-compiler-embeddable:$probeCompile")
 
-    testImplementation(libs.kotlin.compiler.embeddable)
-    testImplementation(libs.kotlin.compose.compiler.plugin.embeddable)
+    testImplementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:$probeTest")
+    testImplementation("org.jetbrains.kotlin:kotlin-compose-compiler-plugin-embeddable:$probeTest")
     testImplementation(libs.compose.runtime)
     testImplementation(libs.kotlin.compile.testing)
     testImplementation(projects.producer)
@@ -36,3 +40,17 @@ dependencies {
 tasks.named<Test>("scaleTest") {
     maxHeapSize = "12g"
 }
+
+listOf("testCompileClasspath", "testRuntimeClasspath").forEach { name ->
+    configurations.matching { it.name == name }.configureEach {
+        resolutionStrategy.eachDependency {
+            val compilerArtifacts = listOf(
+                "kotlin-compiler-embeddable",
+                "kotlin-compose-compiler-plugin-embeddable",
+                "kotlin-daemon-embeddable",
+                "kotlin-script-runtime",
+            )
+            if (requested.group == "org.jetbrains.kotlin" && requested.name in compilerArtifacts) useVersion(probeTest)
+        }
+    }
+}
```

For step 4 the only change was `kotlin = "2.5.20-Beta1"` in `gradle/libs.versions.toml`, so the Kotlin Gradle plugin moved too. The build patch was in place with its properties unset.

The link check is one Java file on ASM 9.9. It reads every class of `build/classes/kotlin/main` and checks classes, methods with descriptor, fields, static or interface kind, through super types. Beyond the brief it also reports overrides that no longer override and abstract methods left unimplemented. It reports 0 on 2.5.0.

The enum probe was one test file under `src/test/kotlin`, removed after the run.

## Skipped

- `K2JVMCompiler` small compile: not needed, `kotlin-compile-testing` ran on every version.
- Full `./gradlew build`: there is no code commit to check.
- Device checks and IDE: no device and no IDE here.

## Noticed, not changed

- `.ai/skills/system-architecture/SKILL.md` says the project uses Kotlin 2.4.21. The catalog says 2.5.0.

## Open questions

- R3 says the enum workaround was checked in the command line compiler and Gradle, but the small form here fails to resolve. Choice taken: report the failure and the symbols, and do not claim that any Kotlin version broke it. The original experiment may have done something this probe did not. The architect should not rely on R3 until that code is found or a new probe works.
