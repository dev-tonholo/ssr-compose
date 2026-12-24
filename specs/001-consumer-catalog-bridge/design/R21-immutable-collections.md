# Immutable collections for UI inputs (#294)

Details of [R21](../research.md#r21-immutable-collections-for-ui-inputs-294).

The owner chose the full scope on 2026-11-30. Every composable parameter and UI state in `producer` and `consumer` changes. So do core's types those composables read, and `ConsumerComponent` with the calls the compiler plugin generates. This is a breaking change. [ADR 0033](../../../docs/adr/0033-ui-inputs-use-immutable-collections.md) records the choices.

Checked on 2026-11-30:

- Maven Central's latest release of `org.jetbrains.kotlinx:kotlinx-collections-immutable` is 0.5.2, from August 2026. The project README marks it Alpha.
- `org.jetbrains.compose.runtime:runtime:1.12.2` depends on `androidx.compose.runtime:runtime:1.12.1`.
- `androidx.compose.runtime:runtime-annotation:1.12.1` publishes `jvm` and `android` variants.

Checked again on 2026-12-23, after the repository moved to Compose Multiplatform 1.13.0:

- `org.jetbrains.compose.runtime:runtime:1.13.0` resolves to `androidx.compose.runtime:runtime:1.13.0`, which requires `runtime-annotation:1.13.0`.

Not checked, and slice A proves both:

- that the Compose compiler reads `@Immutable` on a class from a module it did not compile;
- that `@file:UseSerializers` reaches type arguments nested inside a property's type.

## What changes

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

Core's `PlacedComponent` is left as it is. [R20 slice 10](T125-app-components.md#t125-8-slices) deletes it, and in slice 10 part B's workspace no code outside `core` uses it any more. If it is still there when slice C starts, slice C deletes it, so the rule's check does not find its maps.

## The dependency

- The catalog gets two entries:
  - `kotlinx-collections-immutable = "0.5.2"`, for `org.jetbrains.kotlinx:kotlinx-collections-immutable`;
  - `compose-runtime-annotation = "1.13.0"`, for `androidx.compose.runtime:runtime-annotation`.
- `core` declares both as `api` in `commonMain`.
- `producer` and `consumer` (`commonMain`) declare `kotlinx-collections-immutable` as `api`, because their own public signatures show it.
- The annotation version is the AndroidX runtime that `compose-multiplatform` resolves to, and a person moves it with `compose-multiplatform`. A pin older than that runtime loses in `producer` and `consumer`. A newer pin wins, and through AndroidX's atomic group it raises the runtime there with no warning, as [ADR 0027](../../../docs/adr/0027-compose-decides-the-versions-of-libraries-tied-to-it.md) found for Skiko. So slice A adds a Dependabot `ignore` entry for `androidx.compose.runtime:runtime-annotation`. The `kotlin-and-compose` group alone does not stop it from moving ahead of `compose-multiplatform`.
- The library is Alpha. ADR 0033 records the exception to rule 6 of the add-dependency skill.
- 0.5.x names: build with the factories `persistentListOf`, `persistentMapOf`, `toImmutableList()` and `toImmutableMap()`. Copy with the participial methods, `adding` and `putting`, never the deprecated `add` and `put`.
- Maps keep insertion order. Use `persistentMapOf` and `toImmutableMap()`, never `persistentHashMapOf` or `toPersistentHashMap()`. Order is on the wire, and `ConsumerComponent` promises "each map keeps its parameters in the order given".

## Serialization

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

## The compiler plugin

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

## Public API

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

## Slices and order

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

## Rule text

The owner approved this text on 2026-11-30, and `.ai/rules/ui-compose.md` carries it word for word as rule 8. Rules 1 to 7 stay as they are.

- Rule 8: "Composable parameters and UI state use `ImmutableList`, `ImmutableMap` or `ImmutableSet` from kotlinx-collections-immutable, never `List`, `Map`, `Set` or `Collection`. Signatures show `Immutable*`, never `Persistent*`. Build them with `persistentListOf`, `persistentMapOf`, `persistentSetOf`, `toImmutableList()` or `toImmutableMap()`. Use the factories that keep insertion order, never `persistentHashMapOf`, `persistentHashSetOf` or `toPersistentHashMap()`. Copy with the 0.5 names (`adding`, `putting`), not the deprecated ones. The same holds for every collection in a `@Serializable` type of core's `data`, `document` and `message` packages. Core marks each of those types that a composable takes `@Immutable`, and only when all its fields are immutable. Two exceptions: overrides of Compose's own interfaces, such as `MeasurePolicy.measure`, and `ScaledBasicText`, which keeps `BasicText`'s parameters so the compiler plugin can rewrite `BasicText` into it."
- Check: "`./gradlew check` runs `verifyComposeStability`, which fails on an unstable composable parameter in `producer` or `consumer`. `git grep -n -E 'val [a-zA-Z]+: (List|Map|Set)<' -- core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/data core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message` finds nothing."
- Required skills table: add "Choosing parameter and state types | `compose-stability-diagnostics`".
