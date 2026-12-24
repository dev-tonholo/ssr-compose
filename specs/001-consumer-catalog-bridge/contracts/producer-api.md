# Contract: producer library API

What a server developer writes. Sketches of the shape, not final signatures. The library has no server framework and no transport in its API, and it holds no catalog at run time.

## Setting up

Screens are registered per catalog version:

```kotlin
val producer = Producer {
    catalog(version = "2") {
        screen(name = "home") { HomeScreenV2() }
    }
    catalog(version = "3") {
        screen(name = "home") { HomeScreenV3() }
        screen(name = "checkout") { CheckoutScreen() }
    }
    supportedContractVersions = setOf(ContractVersion(1))
    limits = ProducerLimits(callbacksPerSecond = 100)
}

val eventScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
eventScope.launch {
    producer.events.collect { event -> println(event) }
}

suspend fun onNewConnection(connection: Connection) = connection.use { producer.serve(it) }
```

- The producer serves a catalog version while at least one screen is registered for it. An app of any other catalog version is refused at the introduction with the kind "catalog version not known or no longer supported".
- To stop serving a version, remove its `catalog` block. Its apps are then refused clearly.
- The app asks for a screen by name. The producer serves the screen registered under that name for the session's catalog version. A name with no screen for that version gets "screen unavailable", and the session stays accepted.
- `Producer { }` fails at once when a version is registered twice, or a screen name twice in one version.
- The caller owns the connection and closes it with `use`. `serve` closes nothing. It returns when the session ends, including after a refusal or when the app's side ends. While a reply is sent in a child coroutine, the session keeps reading `incoming`, and only the conversation coroutine decides what to send. When `incoming` completes, the session cancels the pending send and `serve` returns normally. Failures from `send` or from `incoming` that are not a normal end propagate to the caller, and cancellation is rethrown. An event collector's exception does not reach a session through the flow. Keep collection separate from serving, as in the `SupervisorJob` scope above, or catch failures in the collector so they cannot cancel sessions. The session runs on `Dispatchers.Default`, never on the caller's dispatcher or the scene thread ([ADR 0032](../../../docs/adr/0032-one-coroutine-owns-each-producer-session.md), [ADR 0034](../../../docs/adr/0034-producer-reports-events-through-a-flow.md), [ADR 0035](../../../docs/adr/0035-the-caller-owns-and-closes-a-connection.md)).
- `Producer` has `serve` and `events: Flow<ProducerEvent>`, so a server's own tests can fake it; `Producer { }` is the factory. The exact shapes of the builder, `CatalogScope` and `ProducerLimits` are in [research.md R22](../design/T051-producer-and-session.md#r22-2-interfaces-and-contracts).
- `supportedContractVersions` is the set of contract versions the producer accepts. By default it holds every version this library has a codec for. An app whose contract version is not in the set is refused: with the kind "contract version too old" when its version is below the highest version in the set, including a version in a gap of the set (the set is `{1, 3}` and the app speaks 2), and with "contract version too new" when it is above the highest. To stop a contract version, leave it out of the set. A set that is empty, or that holds a version this library has no codec for, makes `Producer { }` fail at once.
- `supportedContractVersions` and `limits` are optional.
- The language of a `Refused` and `ScreenUnavailable` reason follows [messages.md](messages.md) rule 7. Every reason is in English for now ([research.md R22](../design/T051-producer-and-session.md#r22-owner-decisions), decision 6); other languages are left for later.

## Writing a screen

A screen is plain Compose UI foundation code, run and laid out on the producer ([research.md R20](../research.md#r20-server-rendered-content-194)). Each held catalog has its own bridge, created by the compiler in the package the build setup names for it, and a screen places the app's components by calling the bridge functions of its catalog version, like any composable. The producer sends a `LocalSwitcher`, but the device does not switch or report yet (T127). In this example, the named font family needs an app that sends its font version, and choice parameters (T048) and callbacks with no argument (T065, T066) are not built yet:

```kotlin
import com.example.app.bridge.v3.Greeting
import com.example.app.bridge.v3.PaymentSection
import com.example.app.bridge.v3.server.Style

@Composable
fun CheckoutScreen() {
    var paid by remember { mutableStateOf(false) }
    val brand = LocalConsumer.current.fonts.family(name = "brand")

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        BasicText(text = "Your order", style = TextStyle(fontFamily = brand, fontSize = 24.sp))
        PaymentSection(
            title = if (paid) "Thank you" else "Pay now",
            onPayClick = { paid = true },
        ) {
            Row(modifier = Modifier.background(Color(0xFFEEEEEE), RoundedCornerShape(8.dp)).padding(8.dp)) {
                BasicText(text = "Order 42")
                Greeting(title = "Ships today", style = Style.titleLarge)
            }
        }
        LocalSwitcher(variants = 2) { variant ->
            BasicText(text = if (variant == 0) "Show details" else "Hide details", modifier = Modifier.switchTo(1 - variant))
        }
    }
}
```

Server content:

- The producer wraps every screen in its own `Box` and measures it with the device's density, font scale, layout direction and the space the app gives the screen.
- Text follows the device's font scale curve. The compiler plugin rewrites each `BasicText` call in a server module into the library's `ScaledBasicText`, which lays the text out at the size the device draws it ([ADR 0023](../../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md)). Server code writes `BasicText` and never calls `ScaledBasicText`. Every module that holds screens applies the Gradle plugin with `producer { }`, also with no catalog. `LocalDensity.current.fontScale` is the user's font scale, and `with(LocalDensity.current) { 16.sp.toDp() }` scales straight; for the device's curve read `LocalConsumer.current.device.fontScaleCurve.spToDp`.
- Supported: `Box`, `Column`, `Row`, `Spacer`, `BasicText` with one style, `verticalScroll` and `horizontalScroll`, size, padding, weight and alignment modifiers, `background` and `border` with a color and a rectangle or rounded corner shape, `clickable`, and semantics (`contentDescription`, `heading`, `role`). A `clickable` that is enabled is sent as a remote click. A tap on it runs its lambda on the producer. A click on a node that also scrolls is not sent. Give each row of a list that can change its own `key(...)`: without it, a tap on an older frame can run the lambda of the row that took its place.
- Refused with `ScreenUnavailable` and a `ScreenNotSendable` event for: images, brushes, other shapes, lazy lists, a node with more than one click modifier, text with several styles or inline content, a text the compiler plugin did not rewrite (Material's `Text`, a text from a module compiled without the plugin, a function reference to `BasicText`) or whose size changed after it (`autoSize`), a font family the session's font bundle does not have, a weight or italic its font family has no file for, more than 10,000 app components or 10,000 slots given to them, a layout that asks an app component for its intrinsic size (such as `IntrinsicSize.Min` or `Max` around it; a current limitation, lifted by [#280](https://github.com/dev-tonholo/ssr-compose/issues/280)), and an app component inside a switcher variant. Custom drawing (`Canvas`, `drawBehind`) is not seen by the producer and is not sent.
- `LocalSwitcher(variants, modifier, initial = 0) { variant -> }` composes and lays out every variant; `Modifier.switchTo(variant)` inside it shows that variant on the device at once, in a box of the largest variant's size, with no round trip. The device then sends `Switched`, the switcher's selected variant becomes that one, and the producer lays the screen out again so the content around it moves into place ([messages.md](messages.md#screen-content)). 2 to 16 variants, and `initial` is one of them. A node with `switchTo` cannot have a `clickable` as well. The `modifier` may size, pad and align the switcher; a background, border, scroll, click or semantics other than a `testTag` on it stops the screen, so put them on a `Box` around it. The producer sends the switcher and handles `Switched`; the device does not switch or report yet (T127).
- `LocalConsumer.current` gives the session's `device`, `app`, `catalogVersion` and `fonts`. `device` is state: when the app reports a change, the screen recomposes and what it holds stays.
- `LocalConsumer.current.fonts.family(name)` gives a font family of the session's font bundle ([font-bundle.md](font-bundle.md)). It fails with a clear message for a name that bundle does not have. `LocalConsumer.current.fonts.default` holds the library's own Roboto, which the device draws with too. A server text must name a family: a text with no family, or with `FontFamily.Default`, stops the screen with a `ScreenNotSendable` event, since Compose has no public way to remap the default ([ADR 0020](../../../docs/adr/0020-bundle-roboto-as-the-default-font.md)). A session whose app names no font version has only Roboto.
- After a font version change, `fonts` holds the families of the new version. Read a family where you use it, or keep it with `remember(fonts) { ... }`. A family kept from the old version is refused when its files changed.
- The font bundles the producer holds come from the build (`ssrFontResources`), or by hand: `fonts(version = "1") { family(name = "brand") { font(bytes = interRegular, weight = 400) } }` in `Producer { }`. A session gets the bundle its app named in the introduction, and an app whose font version the producer does not hold is refused. A missing or unreadable font file makes `Producer { }` fail at start, as does a missing Skiko runtime for the server's OS. Packaged bundles are loaded once for all producers of the process. Fonts by hand belong to the producer that got them. A version given in both ways makes `Producer { }` fail.
- `ProducerLimits` also has `measuringRounds` (4 by default: the rounds one change may take beyond the deepest nesting of app components through slots, after which the latest reported sizes are sent and a `LayoutNotSettled` event is emitted, [messages.md](messages.md#rules) rule 3b), `measurementsPerSecond` (30 `ComponentMeasured`, `ViewportChanged` and `DeviceChanged` messages per second by default, apart from the trigger limit), `documentBytes` (8 MiB by default) and `sceneTaskLimit` (1 second by default, above zero).
- A screen's changes are sent at the device's pace. The producer sends a `Screen` only after the app acknowledged the one before, and it composes and reads the screen only when it may send, so changes made meanwhile arrive together in the next `Screen`. A screen that changes faster than the app can draw, such as one that animates on the server, is shown at the app's rate, not frame by frame. The number of unacknowledged `Screen` messages is an internal constant, 1 today, and not a `ProducerLimits` value ([messages.md](messages.md#rules) rule 14, [ADR 0039](../../../docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md)).
- An app component is a hole in the screen's layout: the device measures it under the constraints the screen's layout gives it and reports its size, and the producer places it. Server content given to one of its slots is composed at once and sent once the device reports the space the app gives that slot ([ADR 0031](../../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md)). Server content in a slot the app leaves unbounded must not need a bounded size: a `verticalScroll` there stops the screen like any composition failure.
- Every screen of the process is composed, laid out and read on one scene thread, and its effects run there ([ADR 0021](../../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)). A composable must never block: while it blocks, every other screen of the process waits. Blocking work goes in an effect that leaves that thread, for example `LaunchedEffect(key) { val data = withContext(Dispatchers.IO) { load() } }`. A click lambda must not block either ([Single scene thread](../../../docs/limitations.md#single-scene-thread)). When one task of a screen holds the scene thread longer than `sceneTaskLimit`, the producer emits `ProducerEvent.SceneThreadHeld` with the screen and time held. It emits it once per task, usually while the task still holds the thread, and it cannot take the thread back. Work that an effect moves to another thread is not counted. One process composes about 45 new 50-row screens or 400 frames of one per second; run more processes for more.
- Do not size content with `TextMeasurer`. It measures with Skia, and the device draws with Android's text engine, so the numbers can differ. Each screen that uses it also loads its own copy of the fonts it measures. Never measure text outside the composition's own thread, for example inside `withContext(Dispatchers.IO)`, because Compose's font cache has no lock ([ADR 0021](../../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)).

App components through the bridge. Created bridges take text, whole numbers, decimal numbers, flags and lists of these, required callbacks with one text argument, and slots that pass no arguments; the rest, choices among them, is not built yet (T048, T065, T066, T076):

- Choice enums live in a subpackage of the bridge package named after the server module, `<bridgePackage>.<moduleSegment>.<ChoiceName>` (above, `server`), and are `internal` to that module ([ADR 0010](../../../docs/adr/0010-per-module-choice-enums-in-bridge-subpackage.md), [research.md R18](../research.md#r18-server-bridge-kinds-choice-enums-and-consumercomponent-t048-design)). A screen's `main` and `test` compilations share the same import and enum types.
- Because the catalog collapses `Int` and `Long` into `whole`, and `Float` and `Double` into `decimal`, bridge parameters use `Long` for whole numbers and `Double` for decimal numbers. List parameters use `ImmutableList<String>`, `ImmutableList<Long>`, `ImmutableList<Double>`, `ImmutableList<Boolean>` or `ImmutableList<<ChoiceEnum>>` from kotlinx-collections-immutable, so Compose sees them as stable ([ADR 0033](../../../docs/adr/0033-ui-inputs-use-immutable-collections.md)). Until #294 changes the bridges, created list parameters are `List`.
- State held with `remember` lives on the server, in that app's session, and is gone when the session ends.
- A lambda that throws changes nothing: what it wrote is thrown away, the screen stays as it was, and an `ActionFailed` event is emitted. This holds for remote clicks today; callbacks of app components are not built yet (T067).
- `onPayClick = { ... }` is a `RemoteAction0`. It runs on the server when the user taps. A callback that carries a scan result is a `RemoteAction1<ByteArray>`. The pattern follows Kotlin's function types: `RemoteAction0`, `RemoteAction1<A>`, up to `RemoteAction4<A, B, C, D>`, one per number of arguments the app's callback has. There is no result type, because the app's callback returns at once and cannot wait for the server. Each is a function interface, so a lambda is enough. Only `RemoteAction1` exists, and no tap on an app component reaches the server yet (T065, T067, T068).
- The trailing block fills the `content` slot with server content written with foundation, which can hold other bridge composables of the same version. The producer lays it out in the space the app's component gives the slot.
- A slot that passes arguments cannot be filled in this feature:
  - When the slot is optional, the bridge function has no parameter for it and the app uses its own default.
  - When the slot is required, the component cannot be placed. Its bridge function exists when the slot passes up to 10 texts, numbers, flags or lists of these; a slot with a choice or more arguments gets no bridge yet (T076). Calling it or referencing it is a compile error that names the component and each such slot, and says that slots with arguments are not supported yet. The function carries `@UnplaceableBridge`, an annotation of the producer library that belongs to the compiler plugin: do not write it in code. The compiler plugin reads it from the created bridge. A created bridge function is internal to the module that creates it ([research.md R9](../research.md#r9-one-bridge-per-held-catalog)). A call that still gets past the compiler throws the same message when the function is composed. `CameraScanner` and a `PaymentSection` whose title is a slot with arguments are in this group until remote composables exist.

## Screens for several catalog versions

Screens for two versions repeat their layout, because the two bridges are different functions. State and logic can be shared as plain Kotlin:

Not built yet (T065, T066): callbacks with no argument, such as `onAddOne` below.

```kotlin
import com.example.app.bridge.v2.CounterCard as CounterCardV2
import com.example.app.bridge.v3.CounterCard as CounterCardV3

class HomeState { var count by mutableLongStateOf(0L) }

@Composable
fun HomeScreenV2(state: HomeState = remember { HomeState() }) {
    CounterCardV2(count = state.count, onAddOne = { state.count++ })
}

@Composable
fun HomeScreenV3(state: HomeState = remember { HomeState() }) {
    CounterCardV3(count = state.count, onAddOne = { state.count++ })
}
```

This is a known cost of keeping older apps working without adapting screens for them. A composable that a newer catalog removed is still in the older versions' bridges, so screens for older apps can keep using it.

The guard: every bridge function passes its catalog version to `ConsumerComponent` as a constant. When a screen places a component from the bridge of a version other than the session's, for example a screen registered for "2" that calls a `bridge.v3` function, the producer does not send that screen. The app is told the screen cannot be shown, and a `ComponentFromOtherCatalog` event is emitted with the composable, the screen and both versions.

## What a bridge function is

Each one has no logic of its own. Its body is one call to `ConsumerComponent`, passing its catalog version as a `CatalogVersion` constant, `DataValue?` entries for its value parameters (with `null` meaning omitted and `DataValue.None` meaning an explicit nothing), a `Callback?` for each callback parameter (with `null` meaning omitted), and a slot lambda for each slot parameter (with `null` meaning omitted):

```kotlin
@InternalSsrComposeApi
@Composable
public fun ConsumerComponent(
    catalogVersion: CatalogVersion,
    name: String,
    values: ImmutableMap<String, DataValue?> = persistentMapOf(),
    callbacks: ImmutableMap<String, Callback?> = persistentMapOf(),
    slots: ImmutableMap<String, (@Composable () -> Unit)?> = persistentMapOf(),
)
```

Until T065 introduces `Callback`, the code has an `actions: Map<String, RemoteAction1<String>?> = emptyMap()` parameter in place of `callbacks` ([research.md R18](../design/T048-server-bridge-kinds.md#2-interfaces-and-contracts)). Each map keeps its entries in the order given, so build it with `persistentMapOf` or `toImmutableMap()`, never a hash map. The other maps are `Map` today too; they become `ImmutableMap` with #294, so the call's parameters are stable ([research.md R21](../research.md#r21-immutable-collections-for-ui-inputs-294)).

Example bridge function (compiler-generated bridges attach `@OptIn(InternalSsrComposeApi::class)` in FIR so server callers never need their own opt-in; a hand-written bridge writes `@OptIn(InternalSsrComposeApi::class)` itself). It does not compile until T065 is built:

```kotlin
@OptIn(InternalSsrComposeApi::class)
@Composable
internal fun PaymentSection(
    title: String,
    tags: ImmutableList<String>? = null,
    onPayClick: RemoteAction0,
    content: (@Composable () -> Unit)? = null,
) {
    ConsumerComponent(
        catalogVersion = CatalogVersion("3"),
        name = "PaymentSection",
        values = persistentMapOf(
            "title" to DataValue.Text(title),
            "tags" to tags?.let(::textListValue),
        ),
        callbacks = persistentMapOf("onPayClick" to Callback(arguments = emptyList(), convert = { { onPayClick() } })),
        slots = persistentMapOf("content" to content),
    )
}
```

For list parameters, `producer` provides five list-to-`DataValue.ListValue` helpers (`textListValue`, `wholeListValue`, `decimalListValue`, `flagListValue`, `choiceListValue`) marked with `@InternalSsrComposeApi` for generated and hand-written bridges. Each takes a `List`, so an `ImmutableList` works, and gives a `DataValue.ListValue` whose `items` is a `List` (an `ImmutableList` with #294). The full kind mapping table lives in [research.md R18](../design/T048-server-bridge-kinds.md#parameter-kind-mapping).

### What a bridge gives the producer for one callback

A `Callback` holds two things:

- `arguments`: the kinds of the callback's arguments, as `ValueKind` from `core`, the same type the catalog uses. Empty when the callback has none.
- `convert`: a conversion from the values the app sent (`DataValue`s) to the lambda's typed arguments. It returns the call to run. This is where a choice entry becomes its enum, a whole number becomes `Int` or `Long`, a decimal becomes `Float` or `Double`, and a list becomes a typed list.

A sketch of the shape, not final signatures. `Callback` and triggers for app callbacks are not built yet (T065, T067). The value readers (`entry`, `whole`, `list`) are helpers this library gives generated and hand-written bridges:

```kotlin
"onPick" to Callback(
    arguments = listOf(ValueKind.Choice(listName = "Style"), ValueKind.Whole),
    convert = { values ->
        val style = enumValueOf<Style>(values.entry(index = 0))
        val count = Math.toIntExact(values.whole(index = 1))
        { onPick(style, count) }
    },
)
```

When a trigger arrives, the producer:

1. Checks the number and the kinds of the values against `arguments`.
2. Runs `convert`. An unknown choice entry, a number that does not fit its type, or a list with one wrong element makes `convert` fail.
3. Runs the returned call, inside a snapshot, as research.md R10a says.

A failure in step 1 or step 2 is a refused trigger: nothing runs, the screen stays as it was, the session carries on, and a `TriggerRefused` event is emitted. No `ActionFailed` event is emitted, which is only for a call that fails while it runs in step 3.

Parameters the app can leave out:

- A parameter that is not required in the catalog becomes nullable in the bridge, with `null` as its default. `null` means "not given": nothing is sent for it, and the app's composable uses its own default. The server never knows that default.
- A required parameter whose type is nullable in the app stays required and nullable in the bridge. `null` is then sent as an explicit "nothing". Created bridges do not take a choice or a list of choices yet (T048).
- One limit follows: for a parameter that is both nullable and optional, the server cannot send an explicit "nothing". Leaving it out and sending nothing look the same, and the app's default applies.

A developer can write the same thing by hand, so the library works and can be tested without the compiler plugin.

## Events

```kotlin
sealed interface ProducerEvent {
    data class Refused(val kind: RefusalKind, val introduction: Introduction?) : ProducerEvent
    data class ComponentFromOtherCatalog(val component: String, val screen: String, val session: CatalogVersion, val bridge: CatalogVersion) : ProducerEvent
    data class ScreenNotRegistered(val screen: String, val catalogVersion: CatalogVersion) : ProducerEvent
    data class TriggerIgnored(val action: ActionId, val screen: String) : ProducerEvent
    data class TriggerRefused(val action: ActionId, val screen: String) : ProducerEvent
    data class TriggerDropped(val action: ActionId, val screen: String) : ProducerEvent
    data class ActionFailed(val action: ActionId, val screen: String, val cause: Throwable) : ProducerEvent
    data class ScreenStopped(val screen: String, val cause: Throwable) : ProducerEvent
    data class ScreenNotSendable(val screen: String, val reason: String) : ProducerEvent
    data class LayoutNotSettled(val screen: String) : ProducerEvent
    data class SceneThreadHeld(val screen: String, val heldFor: Duration) : ProducerEvent
    data class MessageRefused(val screen: String?, val reason: String) : ProducerEvent
}
```

`MessageRefused` comes with T125 ([research.md R20](../design/T125-app-components.md#t125-app-components-as-holes-194)). It is emitted for a message refused after acceptance that does not end the session, such as a `ComponentMeasured` that fails its checks, a frame that cannot be decoded, or a measurement that names a component the latest revision does not have ([messages.md](messages.md#rules) rule 5a). `screen` is the open screen, or null when none is open. `reason` names what was refused and carries no value from the message.

`TriggerIgnored`, `TriggerRefused`, `TriggerDropped` and `ActionFailed` are emitted for triggers of remote clicks. App callbacks get no action ID yet (T067).

`Producer.events` is a `Flow<ProducerEvent>`. The library depends on no logging library.

The producer holds one `MutableSharedFlow` with no replay and a fixed buffer of 64 events. When it fills, the oldest event is dropped. Sessions and the scene watchdog publish with `tryEmit`, so publishing never suspends or blocks a session or the scene thread. Events published while nobody collects are lost. A collector's exception does not reach a session through the flow; servers must isolate collection with a separate scope such as a `SupervisorJob`, or catch collector failures, so they cannot cancel sessions ([ADR 0034](../../../docs/adr/0034-producer-reports-events-through-a-flow.md)). Screen names and introductions in events come from the app and are untrusted ([ADR 0032](../../../docs/adr/0032-one-coroutine-owns-each-producer-session.md)).

## What is public

In `producer`:

- Server developer API: `Producer` and its builder (`ProducerBuilder`, `CatalogScope`, `FontsScope`, `FontFamilyScope` and `ProducerDsl`), `ProducerEvent`, `ProducerLimits`, `RemoteAction0` to `RemoteAction4`, `LocalConsumer` and its `Consumer` type with `ConsumerFonts`, and `LocalSwitcher` with `LocalSwitcherScope`. Of these, `RemoteAction0`, `RemoteAction2` to `RemoteAction4` (T065) are not built yet. The opt-in annotation `InternalSsrComposeApi` moves to `core` ([ADR 0014](../../../docs/adr/0014-one-opt-in-marker-for-internal-api.md)).
- Bridge entry points marked `@InternalSsrComposeApi` (`@RequiresOptIn(level = RequiresOptIn.Level.WARNING)`): `ConsumerComponent`, `textListValue`, `wholeListValue`, `decimalListValue`, `flagListValue`, `choiceListValue`, `Callback` and its value readers (not built yet, T065), and `UnplaceableBridge`. The compiler plugin opts generated bridge functions in automatically, so server screens never need an opt-in; hand-written bridges opt in with `@OptIn(InternalSsrComposeApi::class)`. The compiler plugin owns `UnplaceableBridge` and puts it on a bridge that cannot be placed; it has to be public so the plugin can read it from compiled code, and developers must not write it.

`ScaledBasicText`, which the compiler plugin calls, is public and marked too. Everything else in `producer` is internal.

The `core` types this API uses are in the one list of public `core` types in [data-model.md](../data-model.md#what-is-public-in-core).
