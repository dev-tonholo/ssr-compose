# #294 R21 slice A, worker report

Result: done, with two findings that affect slices C to F (the third test break and the report wording for `List` and `Map`).

## Commits

Branch `refactor/294/immutable-slice-a`, from `fb75ea90`. Last code commit `9f7e6ce`.

- `9ff00ab build: write the Compose compiler reports`
- `f0278d8 feat(core): add serializers for immutable collections`
- `9f7e6ce refactor(core): mark the text node immutable`

The branch was force pushed once, with lease, to fold a fix into the first commit. Only commits of this run were rewritten.

## What differs from the brief

The reports are not set with `ComposeCompilerGradlePluginExtension.reportsDestination`. That setting also covers test sources, and the compiler then fails with `IrGenerationExtensionException: Illegal character ',' found` on test names with a comma (`:consumer:compileTestKotlinJvm` and `:producer:compileTestKotlin`, in the first full check). The convention now passes the `reportsDestination` compiler option to the `main` compilations only.

`R21-immutable-collections.md` keeps the 2026-11-30 facts and gets a short "Checked again" note with the 1.13.0 versions.

## Commands

A build script outside the repository (`-I`) added Google's Maven Central mirror, because Maven Central answered 429 to this machine. No repository file changed for it. All Gradle commands below used it.

| Command | Exit |
|---|---|
| `./gradlew :core:jvmTest` with the tests and no serializers (red) | 1 |
| `./gradlew :core:jvmTest :core:testAndroidHostTest :core:detekt` | 0 |
| `./gradlew :contract-tests:jvmTest` | 0 |
| `./gradlew :core:dependencies --configuration jvmRuntimeClasspath` | 0 |
| on `9ff00ab` and on `f0278d8`: `./gradlew detekt :consumer:compileTestKotlinJvm :producer:compileTestKotlin :core:jvmTest :contract-tests:jvmTest --configuration-cache` | 0, 0 |
| on `9f7e6ce`: `./gradlew build -x functionalTest --continue --configuration-cache` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The only failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which is expected as root.

The dependency tree of `core` adds `androidx.compose.runtime:runtime-annotation:1.13.0` and `kotlinx-collections-immutable:0.5.2` with their `jvm` artifacts and Kotlin ones. No Compose runtime.

No expected JSON or bytes of an existing test changed. The only test file in the diff is the new one.

## Red output

Before the serializers existed, all three tests failed to compile:

```
ImmutableSerializersTest.kt:1:22 Unresolved reference 'ImmutableListSerializer'.
ImmutableSerializersTest.kt:1:54 Unresolved reference 'ImmutableMapSerializer'.
```

## Breaks

Each was undone after its run.

- Map written as a list of pairs: "equal those of List and Map" failed with `ComparisonFailure`, expected `{"zulu":1,"alpha":2}` but was `[{"first":"zulu","second":1},{"first":"alpha","second":2}]`. The nested round trip also failed with `JsonDecodingException`.
- `toPersistentHashMap()`: "the keys keep that order" failed with `AssertionError` at line 58.
- `@file:UseSerializers` dropped: it **compiles**, unlike the brief and the design say. "nested immutable collections" then fails at run time with `SerializationException` at line 68.

## Compiler report lines

With the mark, after `--rerun-tasks`:

```
fun dev.tonholo.ssrcompose.consumer.internal.document.DocumentText(
  stable node: Text
```

Without the mark, after `--rerun-tasks`:

```
fun dev.tonholo.ssrcompose.consumer.internal.document.DocumentText(
  unstable node: Text
```

So the compiler does read `@Immutable` from `core`, and `@file:UseSerializers` does reach nested types. Both points the design had not checked hold.

## Noticed, for later slices

- Slice F: the reports write a `List` or `Map` parameter with no mark, not `unstable` (see `PlacedNodes.nodes` and `ConsumerComponent.values` below). A gate that only looks for `unstable` would pass them. The design expects a `List` parameter to fail.
- Slice F: an incremental build after the mark was restored still showed `unstable node`. Only `--rerun-tasks` gave `stable`. Also, a deleted report folder is not written again by an up-to-date build. A gate that reads these files must not trust them as they are.
- Slices C and D: a file that forgets `@file:UseSerializers` compiles and fails only at run time.
- The report file names contain a colon (`dev_tonholo_ssrcompose:consumer-composables.txt`). Windows was not checked.

## Stale text

ADR 0033 names `runtime-annotation:1.12.1` and `compose-multiplatform` 1.12.2. It was not edited. The other `1.12.1` hits in ADRs (0023, 0026) are about other artifacts.

## Skipped

Device and emulator checks (none on the machine, and nothing draws differently), `functionalTest` (the full check excludes it), `poc` (not touched).

## Open questions

- The third break does not stop compilation. Choice taken: keep the test as it is, since it still fails without the annotation, and go on.
- Should slice F fail on parameters with no mark too? Nothing was changed for it here.

## Baseline for slice F

From a `--rerun-tasks` build of `9f7e6ce`. Parameters marked `stable` are left out. Names that appear twice are two declarations.

### consumer

Parameters with `unstable`:

- `consumer.SsrScreen`: `app: AppIdentity`
- `consumer.TimedSsrScreen`: `app: AppIdentity`
- `consumer.internal.document.BoundComponent`: `node: Component`
- `consumer.internal.document.DrawnDocument`: `document: ScreenDocument`
- `consumer.internal.document.ScrolledNodes`: `node: Scroll`
- `consumer.internal.document.PlacedChild`: `slot: ChildSlot`
- `consumer.internal.document.SlotContentBox`: `content: SlotContent?`
- `consumer.internal.measure.MeasuredComponent`: `node: Component`
- `consumer.internal.measure.MeasuredTree.Component`: `node: Component`
- `consumer.text.SsrComposeStringResourceManager.stringResource`: `arguments: Array<out Any>`

Parameters with no mark:

- `consumer.SsrScreen`: `bindings: ComponentBindings`, `connection: SuspendFunction0<Connection>`
- `consumer.TimedSsrScreen`: `bindings: ComponentBindings`, `connection: SuspendFunction0<Connection>`, `timing: SessionTiming`
- `consumer.rememberPendingMeasure`: `session: ConsumerSession`
- `consumer.ScreenContent`: `shown: Showing?`, `pending: PendingDocument?`, `components: AppComponents`, `reports: ScreenReports`
- `consumer.ShownCollector`: `shown: Showing`, `rendering: ScreenRendering`
- `consumer.ShownScreen`: `shown: Showing`, `rendering: ScreenRendering`
- `consumer.rememberIsMeasurable`: `applied: AppliedDocument`
- `consumer.internal.document.BoundComponent`: `bindings: ComponentBindings`, `reporter: PlacedProblemReporter`, `host: SlotHost`
- `consumer.internal.document.DocumentText`: `fonts: DocumentFonts`
- `consumer.internal.document.DrawnDocument`: `fonts: DocumentFonts`
- `consumer.internal.document.DrawnNode`: `node: DocumentNode`, `fonts: DocumentFonts`
- `consumer.internal.document.DrawnChildren.Draw`: `node: DocumentNode`
- `consumer.internal.document.NodeDrawing.Draw`: `node: DocumentNode`
- `consumer.internal.document.PlacedNodes`: `nodes: List<DocumentNode>`, `window: ScrollWindow?`
- `consumer.internal.document.SlotChildren.Draw`: `node: DocumentNode`
- `consumer.internal.document.SlotHost.SlotNode`: `node: DocumentNode`
- `consumer.internal.measure.MeasuredComponent`: `sizes: MeasuredSizes?`
- `consumer.internal.measure.rememberMeasuredSizes`: `stateLed: StateLedMeasurementState?`
- `consumer.internal.measure.rememberDocumentComponents`: `components: AppComponents`
- `consumer.internal.measure.MeasuredTree.SlotNode`: `node: DocumentNode`
- `consumer.internal.measure.rememberMeasuredTree`: `components: AppComponents`, `problems: PlacedProblems`, `sizes: MeasuredSizes`
- `consumer.internal.measure.rememberShownCollector`: `shown: Showing`, `sources: MeasureSources`, `unsettled: UnsettledComponents?`
- `consumer.internal.measure.rememberPlacedProblems`: `applied: AppliedDocument`
- `consumer.internal.measure.MeasuringDocument`: `owners: ComponentOwners`, `tree: MeasuredTree`, `shownSizes: MeasuredSizes`
- `consumer.internal.measure.WithShownSlotLocals`: `placement: ShownSlot`, `owners: ComponentOwners`, `shownSizes: MeasuredSizes`
- `consumer.internal.screen.HandledEffect`: `drawn: Deferred<Unit>`
- `consumer.internal.screen.KeyedPendingHost`: `shown: AppliedDocument?`, `rendering: ScreenRendering`
- `consumer.internal.screen.PendingHost`: `shown: AppliedDocument?`, `rendering: ScreenRendering`
- `consumer.internal.screen.PendingScreen`: `pending: PendingDocument`, `shown: AppliedDocument?`, `rendering: ScreenRendering`, `awaitSizes: SuspendFunction0<Unit>?`
- `consumer.internal.screen.rememberOwners`: `shown: AppliedDocument?`, `pending: PendingDocument`, `rendering: ScreenRendering`
- `consumer.internal.screen.rememberReportingCollector`: `pending: PendingDocument`, `sizes: MeasuredSizes`, `rendering: ScreenRendering`, `awaitSizes: SuspendFunction0<Unit>`
- `consumer.internal.screen.problemTexts`: `problem: ScreenProblem`
- `consumer.problem.ScreenProblemMessage`: `problem: ScreenProblem`

### producer

Parameters with `unstable`:

- none

Parameters with no mark:

- `producer.ConsumerComponent`: `values: Map<String, DataValue?>?`, `actions: Map<String, RemoteAction1<String>?>?`, `slots: Map<String, Function2<Composer, Int, Unit>?>?`
- `producer.ScaledBasicText`: `color: ColorProducer?`, `autoSize: TextAutoSize?`, `inlineContent: Map<String, InlineTextContent>?`, `color: ColorProducer?`, `autoSize: TextAutoSize?`
- `producer.EngineMeasuredText`: `mark: ScaledTextMark`, `color: ColorProducer?`, `scene: ScaledTextScene`, `textLayout: ServerTextLayout`
- `producer.internal.hole.HoleLayout`: `values: Map<String, DataValue?>?`, `actions: Map<String, RemoteAction1<String>?>?`, `slots: Map<String, Function2<Composer, Int, Unit>?>?`, `hole: ComponentHole?`
- `producer.internal.text.ScaledText`: `mark: ScaledTextMark`, `color: ColorProducer?`

