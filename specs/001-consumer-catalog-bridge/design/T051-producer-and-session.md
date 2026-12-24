# The producer, its builder and the session (T051, #55)

Details of [R22](../research.md#r22-the-producer-its-builder-and-the-session-t051-55).

Written on 2026-11-29 in design mode, on `docs/55/producer-session-design`, and updated on 2026-12-05 for current `main` and the owner's decisions. It designs T051 of [tasks.md](../tasks.md): `Producer` and its builder, the screen registry, `ProducerLimits`, `ProducerObserver`, and the session's accept, open, not registered, replace and close paths of [the session state table](../data-model.md#session-producer). It applies [ADR 0021](../../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md) (one scene thread), [ADR 0028](../../../docs/adr/0028-live-session-wakes-on-its-own-scene-invalidations.md) (a live screen wakes on its own changes) and [ADR 0031](../../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md) with [T125's design](T125-app-components.md#t125-app-components-as-holes-194). The one new architecture choice, how a session runs and who owns its state, is [ADR 0032](../../../docs/adr/0032-one-coroutine-owns-each-producer-session.md), accepted on 2026-12-05. This stack lands before the immutable collection slices of [R21](R21-immutable-collections.md#immutable-collections-for-ui-inputs-294), on `Map` and `List`.

## R22: who builds each case

The session's `when` over `ConsumerMessage` and over the open screen's events is exhaustive, so each case needs a behaviour on the day T051 lands, also when the task that owns it lands later.

| Case | Built by | What T051's session does until then |
|---|---|---|
| `Introduce` in the first frame | T051 slice 1 (decision) and slice 2 (answer); T088 adds the frame limit and the field rules of R14; T089 adds codecs for more contract versions | |
| `Introduce` in a later frame | `core` | `decodeConsumerMessage` rejects it, so it is an unreadable frame (below) |
| `OpenScreen` | T051 slice 3; its rate limit is decided later | handled with no rate limit |
| `ViewportChanged` | #340 slice 2 (live resize, [plan.md](../plan.md#viewport-on-first-open-and-on-resize-340)), ahead of T097 and T128 | applied by the server since slice 2; the app sends it once a new room of an open screen has settled |
| `ComponentMeasured` | T125 slice 11 part A | ignored |
| `Trigger` | T067 | remote clicks run on the open screen; app callbacks and arguments are not built yet |
| `DeviceChanged` | T097 and T125 slice 11 part B | applied by the server since T097, under [messages.md](../contracts/messages.md#rules) rule 5b |
| `FontVersionChanged` | T128 and T125 slice 11 part B | ignored |
| `Switched` | T127 | applied by the server, under [messages.md](../contracts/messages.md#rules) rule 4a; the app does not send it yet |
| A frame that cannot be decoded after acceptance, which includes a `ComponentMeasured` or `ViewportChanged` that fails its checks, since `core` checks them while decoding | T051 slice 4 | dropped with no call; the session goes on |
| `ScreenFrame.Sent` | T051 slice 3 (`pending` is already on `main` from T125 slice 5) | |
| `ScreenFrame.NotSendable` | T051 slice 3 | |
| `ScreenFrame.OtherCatalog` | T051 slice 3 (already on `main` from T125 slice 7) | |
| The screen's flow fails, because its composition or an effect throws | T051 slice 3; T090 adds T084's tests | |

Rows of the state table: a valid introduction, every refusal, open, not registered, the not sendable and too large paths, the screen's code failing and the connection ending are T051's (slices 1 to 3). Font version changes are T128's (with T125 slice 11 part B), device changes T097's (with T125 slice 11 part B), the viewport #340 slice 2's, the measuring rows T125 slice 11 part A's, `Switched` T127's and triggers T067's.

## R22: principle I gate

1. The producer arranges every screen. The session sends only what `LiveScreen` read: the scene wraps every screen in the producer's root `Box` (`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/ScreenScene.kt` line 54), and the reader turns its semantics tree into positioned nodes (`internal/reader/ScreenReader.kt` line 33). The session reads one thing from a document, its encoded size. It filters no node kind, sizes nothing and places nothing.
2. A screen with no app component renders. The registry takes any composable for a name, and the producer holds no catalog, so an app with an empty catalog is admitted on its catalog version like any other. Slice 3's first test registers [R20 example 1](R20-server-rendered-content.md#example-1-a-screen-with-no-app-component), written with foundation and no bridge, and expects `Screen(revision = 1, pending = false)` with example 1's nodes.
3. Nothing makes the catalog the only content. No type here names app components. The guard and the caps stay T125's.
4. Composable logic runs on the producer. The session provides `LocalConsumer`, and a state change sends a new revision (slice 3).

## R22: 1. Boundaries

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

## R22: 2. Interfaces and contracts

Public, in `dev.tonholo.ssrcompose.producer`. [producer-api.md](../contracts/producer-api.md) holds the contract; this is the shape slice 2 builds:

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
- `catalog(version)` turns the label into a `CatalogVersion`, whose check throws for a bad label, so `Producer { }` fails at once and names it. A version twice, a screen name twice in one version, an empty `supportedContractVersions` or one with a version the library has no codec for throws `IllegalArgumentException` naming it. A `catalog` block with no screen serves nothing and is not an error ([data-model.md](../data-model.md#registration-producer)).
- `ProducerLimits` is a plain class, not a data class, so adding a member later breaks no caller's `copy` or destructuring. Each value is at least 1, except `measuringRounds`, which is at least 0; otherwise `IllegalArgumentException` names it. `sceneTaskLimit` is added by [R20 slice 3a](R20-server-rendered-content.md#8-slices), as that slice says, and T088 adds its limits; neither is T051's.
- `ProducerObserver` has every member [producer-api.md](../contracts/producer-api.md#events) lists, `onMessageRefused` included, each with an empty default body, except `onSceneThreadHeld`, which [R20 slice 3a](R20-server-rendered-content.md#8-slices) adds. The builder's default is an internal observer that does nothing.
- `serve` runs one session and returns when it ends: after a refusal, or when the connection ends. It always closes the connection before it returns. It rethrows its own cancellation, and a failure that is not the connection's, such as an observer that throws ([ADR 0032](../../../docs/adr/0032-one-coroutine-owns-each-producer-session.md)).
- A thin font handle lands before T128: `fonts: ConsumerFonts` on `Consumer` with only the bundled Roboto as its default family, so server code can write `BasicText` using `LocalConsumer.current.fonts` before bundle loading exists. `family(name)` fails clearly for any name while no bundle is held. Bundle loading and `FontVersionChanged` stay in T128.

Internal:

- `Registration(screens: ScreenRegistry, contractVersions: Set<ContractVersion>, fontVersions: Set<FontBundleVersion>)`. `fontVersions` is empty until T128 fills it.
- `Admission(registration, codecs: Map<ContractVersion, MessageCodec>)` with `admit(firstFrame: ByteArray): AdmissionResult`, either `Admitted(introduction, codec)` or `Refusal(kind: RefusalKind, introduction: Introduction?)`, `introduction` null when the frame was not decoded. The checks, in order: the prefix can be read (else `IntroductionNotValid`); its version is in the set (else `ContractVersionTooOld` when below the set's highest, gaps included, and `ContractVersionTooNew` above it); the frame decodes with that version's codec, which also checks the prefix against the version inside (else `IntroductionNotValid`); the catalog version has a screen (else `CatalogVersionNotSupported`); the font version is null or held (else `FontVersionNotSupported`).
- `ProducerEnvironment(codecs, sessionContext: CoroutineContext = Dispatchers.Default, timeSource: TimeSource = TimeSource.Monotonic, checkSkiko: () -> Unit = SkikoRuntime::check)`, which the public factory fills with defaults and tests replace.
- `TriggerBudget(perSecond: Int, timeSource: TimeSource)` with `tryTake(): Boolean`: a one-second window that starts at the first take after the last one ended, counted on arrival, with no timer.
- `OpenedScreen(name, scope)` holds the job that collects one `LiveScreen` and the channel of its events; `close()` cancels the job and waits for it.
- `ScreenEvent`: `Frame(frame: ScreenFrame)` or `Stopped(cause: Throwable)`.
- `ReasonTexts` with `refusal(kind): String` and `screenUnavailable(): String`, English only for now. Its English texts, approved in PR 2: "This app is too old for the server. Please update the app." (too old), "This app is newer than the server. Please try again later." (too new), "This version of the app is no longer supported. Please update the app." (catalog version and font version), "The server could not read this app's request. Please try again." (introduction not valid) and "This screen cannot be shown right now." (every `ScreenUnavailable`). None carries a name, a version or a value from the app ([messages.md](../contracts/messages.md#rules) rule 7).
- `SkikoRuntime.check()` calls `org.jetbrains.skiko.Library.load()`. On `LibraryLoadException`, which the loader throws with "Cannot find ... proper native dependency missing." when no runtime jar is on the class path (`LibraryLoader.kt` in `skiko-awt` 0.150.2, read, not run), it throws `IllegalStateException` that names `org.jetbrains.skiko:skiko-awt-runtime-<hostId>`, with `hostId` from Skiko's public `org.jetbrains.skiko.hostId`, and keeps the cause.
- `LiveScreen` is built per open screen with: the registered content wrapped in `CompositionLocalProvider(LocalConsumer provides consumer)`; `sceneSetup(viewport, consumer.device)`; `scaledTextScene = { ScaledTextScene(curve = consumer.device.fontScaleCurve, fontScale = consumer.device.fontScale) }`, which reads the device as state, so T097's change recomposes text; `catalogVersion = sessionVersion`; and the session's one `Revisions`. One `Consumer` per session, made from the introduction, holding `fonts`.

Messages and contract: no message changes, and the contract stays version 1. `Screen.fontVersion` is null until T128. `RefusalKind.FontVersionNotSupported` is the "font version not supported" that [data-model.md](../data-model.md#answer) already lists; `RefusalKind` in code has four entries today.

## R22: 3. Data flow

1. `serve(connection)` switches to the session context, `Dispatchers.Default` by default, and opens a `coroutineScope`, so every coroutine of the session is a child of the caller's and none is stored ([ADR 0032](../../../docs/adr/0032-one-coroutine-owns-each-producer-session.md)). Incoming frames go through `connection.incoming.buffer(Channel.RENDEZVOUS).produceIn(scope)`.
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

## R22: 4. Constraints and numbers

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
| `ProducerObserver` | the server developer | every session at once, on `Dispatchers.Default`, and [R20 slice 3a](R20-server-rendered-content.md#8-slices)'s watchdog | the observer must be thread safe and must not block; its KDoc says so |
| The scene thread, scene lock, `SnapshotNotifier` | unchanged | | ADR 0021 and ADR 0028 |

Back pressure and bounded queues:

- Incoming: a rendezvous channel. At most one frame waits in the session and one is handled, so a flood slows the transport and holds no memory in the session. The first frame has a limit of 8,192 bytes. Each later frame is decoded whole until T088 limits it; until then its size is the transport's.
- Outgoing: one writer. A slow transport holds the conversation in `send`; meanwhile `LiveScreen` and the event channel keep only the latest frame, so the app gets the newest document, never a backlog. At most one frame waits as a `ScreenDocument` and one encoded frame is in flight, the latter at most `documentBytes` once checked. The check runs after encoding, so it bounds what is sent, not what is encoded; the reader's caps (10,000 components, T125) and the scene's size bound the encode.
- Screens: at most one per session, open or being created, since `OpenScreen` joins the old screen before it starts the new one. A session that sends `OpenScreen` for registered names in a loop waits for the scene thread each time, so its tasks queue behind every other session's instead of filling the queue; but that is a fair share, not a bound, and many such sessions still fill the scene thread.
- `OpenScreen` itself has no rate limit for now (decided later). A loop of `OpenScreen` for names with no screen never waits for the scene thread: each one sends a `ScreenUnavailable` and calls `onScreenNotRegistered`, as fast as the app sends them, bounded only by the transport.
- Observer calls: refusals once per session; `onMessageRefused` at most `callbacksPerSecond` a second per session; `onScreenNotRegistered` once per `OpenScreen`; the rest at most once per screen event.
- Timers: none while a session is idle. `TriggerBudget` reads its time source on arrival. `ReportLimiter` needs a timer only while it holds merged reports.

At the bounds of SC-005, SC-011 and T129, 10,000 open sessions:

- Memory: each open screen costs about 2,778 KB of heap and native memory (P47, at 3,000 sessions), about 27 GB at 10,000, which T129 measures. The session itself adds three coroutines and two channels, not measured; T129's load test reports it as part of the per-session figure.
- Scene thread: a new 50-row screen costs 6.2 to 7.0 ms of CPU (P17), about 45 opens a second per process; a burst above that waits, and T129 measures the time to first screen at a stated arrival rate.
- Rates per session: incoming triggers and unreadable frames at most `callbacksPerSecond` acted on (100), reports at most `measurementsPerSecond` (30, T125), outgoing documents at most about 62 a second for a screen that keeps asking for frames, fewer when the transport is slow.
- A closing session waits for its scene to close on the scene thread. While a composition blocks it, every closing session of the process waits too; the connection is closed only after that. The watchdog of [R20 slice 3a](R20-server-rendered-content.md#8-slices) reports the blocking screen.

## R22: 5. Invariants

1. `Accepted` or `Refused` is the first message, and nothing follows `Refused`. Test: `ProducerSessionTest`, accepted and refused cases.
2. A session's messages leave in the order it decided them, from one writer. Check: `connection.send` is called only in `Conversation` and `ProducerSession` (`git grep -n "connection.send" -- producer/src/main` lists only those two files).
3. After `OpenScreen`, no frame of the earlier screen is sent, and revisions keep rising across screens. Test: a screen that changes every frame is replaced; every `Screen` after the replacement names the new screen and has a higher revision than any before it.
4. Replacing a screen disposes the old composition before the new one sends a frame. Test: the old screen's `DisposableEffect` has run before the first `Screen` of the new one arrives.
5. A failing, not sendable or too large screen never ends the session. Tests: one each, then an `OpenScreen` that gets a `Screen`.
6. A session never reads another's state (security rule 5). Test: two sessions of different catalog versions open the same name at once and each gets its own version's screen and its own `LocalConsumer`.
7. Every scene step stays on the scene thread and encoding never runs there. Test: a codec that records its thread through `ProducerEnvironment` never sees `ssr-compose-scene`; [R20 invariant 12](R20-server-rendered-content.md#5-invariants) keeps the scene side.
8. A screen with no app component is sent not pending at its first revision (principle I). Test: [example 1](R20-server-rendered-content.md#example-1-a-screen-with-no-app-component) through a producer with no bridge.
9. `serve` always closes the connection. Tests: after a refusal, after the app ends, after cancellation and after an observer throws, the other end's `incoming` completes.
10. No public signature names a marked `core` type. Check: `PublicSignatureMarkerTest` passes with the new public types.
11. Reasons carry no internal details. Test: every `Refused` and `ScreenUnavailable` reason equals one of the `ReasonTexts` entries.

## R22: 6. Risks and edge cases

- A connection that never sends a first frame holds three coroutines and no scene, forever. T051 sets no timeout; the transport's idle timeout covers it today. A follow-up for T088: an introduction timeout in `ProducerLimits`.
- An observer that blocks holds a `Dispatchers.Default` worker. With 10,000 sessions and a few cores, a slow logger slows every session. Documented on `ProducerObserver`.
- `NotSendable` followed quickly by a sendable frame: the session sees only the latest, through the conflated channel, and sends it. A screen not sendable only between two reads is not refused. This matches what the app can see.
- A screen whose composition blocks: every session waiting to open, replace or close a screen waits. Scale comes from more processes (ADR 0021).
- An `OpenScreen` for the screen already open (the consumer's retry) replaces it: remembered state starts again. That is what "replaces the open screen" in [messages.md](../contracts/messages.md#consumer-to-producer) says.
- A screen name from the app is untrusted: it is only a map key, echoed in `ScreenUnavailable` to the same app, and passed to `onScreenNotRegistered`. The observer's KDoc says its values come from the app (security rule 8).
- `produceIn` of a plain flow uses a buffer of 64 (`Channel.BUFFERED`) unless a buffer is set before it: `asChannelFlow` gives such a flow `Channel.OPTIONAL_CHANNEL`, and `produceCapacity` turns that into `Channel.BUFFERED` (`flow/internal/ChannelFlow.kt` of kotlinx-coroutines-core 1.11.0, read, not run). So slice 3's code sets the rendezvous buffer before `produceIn`.

## R22: 7. Rejected alternatives

In [ADR 0032](../../../docs/adr/0032-one-coroutine-owns-each-producer-session.md): a reader and a writer coroutine sharing state under a lock, the session on the scene thread, and the session on the caller's dispatcher. Also rejected: replacing a screen without waiting for the old one to close (a session sending `OpenScreen` in a loop could hold many scenes, and a late frame of the old screen could break rising revisions); building `ProducerLimits` and `ProducerObserver` member by member in the slices that use them (rule 11 makes each a public API change; one reviewed change in slice 2 is smaller); and loading font bundles in T051 ("R22: for the engineering-manager").

## R22: 8. Slices

Each is tests first, one mechanism, compile and detekt on every commit, the affected tests while building and the full suite before the push. Sizes from the table in `.ai/agents/engineering-manager.md`. JVM test names are `given X, when Y, then Z` in backticks, each test seen failing, and each with its own break.

1. Registry, admission and the new refusal kind, small. `RefusalKind.FontVersionNotSupported` in `core`; `internal/registry` and `internal/admission`. Tests in `AdmissionTest`: contract 1 with a served catalog and no font version is admitted with the JSON codec; the set `{1, 3}` and a frame prefixed 2 gives too old with no introduction (break: compare with the lowest version); the set `{1}` and prefix 2 gives too new; a frame shorter than 4 bytes, a prefix that differs from the version inside, and a first frame holding `OpenScreen` give introduction not valid; a catalog version with no screen gives catalog version not supported with the introduction; an unheld font version gives font version not supported, and no font version is admitted. `HandshakeTypesTest` lists five kinds.
2. Public API and the accept path, medium. The public types of section 2 (except `ConsumerFonts`, which lands in its own thin slice of T128), `ProducerEnvironment`, `ReasonTexts` with its English texts only, `ProducerSession` up to acceptance, and a conversation that reads frames and ignores each message until the connection ends; a frame it cannot decode is dropped with no call until slice 4. Tests: T118's `ProducerRegistrationTest`; in `ProducerSessionTest` over `InMemoryConnection`, `Accepted(1)` comes first; each refusal sends `Refused` with its kind and its English text from `ReasonTexts`, word for word (invariant 11 for refusals), calls `onRefused` and closes the connection; a frame that is not JSON after acceptance sends nothing and ends nothing; `serve` returns when the app closes and when the connection ends before any frame; `Trigger`, `DeviceChanged`, `Switched`, `FontVersionChanged` and `ComponentMeasured` after acceptance send nothing and end nothing; cancelling `serve` closes the connection; an observer that throws in `onRefused` makes `serve` throw it, with the connection closed; each `ProducerLimits` value below its minimum throws naming it. A public API change, so its own pull request.
3. Screens in the session, complex: concurrency, and the path of every screen. `Conversation`'s loop, `OpenedScreen`, `ScreenEvent`, `ScreenEvents.kt`, `ScreenOpening.kt`. Tests in `ProducerSessionScreenTest`: [example 1](R20-server-rendered-content.md#example-1-a-screen-with-no-app-component) with no bridge arrives as `Screen(revision = 1, pending = false)` (invariant 8); a name with no screen gets `ScreenUnavailable` and `onScreenNotRegistered`, and a later `OpenScreen` works; invariants 3 and 4; `LocalConsumer.current` gives the introduction's `device`, `app`, `catalogVersion` and `fonts`; a state change sends a higher revision; a screen with one hand-written `ConsumerComponent` is sent with `pending = true`; a composition that throws at once, and an effect that throws later, give `ScreenUnavailable` and `onScreenStopped`, and the session goes on; a `LazyColumn` gives `ScreenUnavailable`, `onScreenNotSendable` and a disposed composition; `documentBytes = 100` gives `ScreenUnavailable` and `onScreenNotSendable`; with a connection whose `send` is held, five changes end in one `Screen` with the last state once it is released; the app closing and `serve` being cancelled each dispose the open composition and close the connection; every `ScreenUnavailable` reason is `ReasonTexts.screenUnavailable()` (invariant 11 for screens); invariants 6 and 7. Break per test. Can be split into open/replace/close first and failure/not-sendable paths second.
4. Unreadable frames and the trigger budget, small. `TriggerBudget` and step 6, using option A of rule 5a (every frame is decoded and the budget bounds reports). Tests: `TriggerBudgetTest` with a `TestTimeSource`, 100 takes in a window pass, the 101st does not, and after one second they pass again (break: never reset); in `ProducerSessionTest`, a frame that is not JSON calls `onMessageRefused` with the open screen's name and a fixed reason, and a later `OpenScreen` works; 101 such frames in one second give 100 calls; a `ComponentMeasured` with 10,001 measurements is refused the same way.
5. Reasons in the app's language, deferred. English only for now; builder-provided languages are left for later.
6. The Skiko check at start, small. `SkikoRuntime` and the call in the factory. Tests: a check that throws `LibraryLoadException` makes `Producer { }` throw `IllegalStateException` naming `skiko-awt-runtime-` and keeping the cause (break: swallow it); the real check passes with the test runtime.
7. The scene follows the viewport, deferred (#340 slice 2, ahead of T097 and T128). `SceneHost.resize(setup)` in the compat seam, `LiveScreen.resize(setup)` callable from any thread and applied on the scene thread before the next render, and the `ViewportChanged` route. First test, in `SceneHostConformanceTest`: a resized host lays a `fillMaxSize` box out at the new size and keeps a remembered counter. `SceneHost.resize` is proven by `SceneHostConformanceTest`: `SkikoSceneHost` holds its `SceneSetup` in snapshot state, its `WindowInfo` reads it, and it gives `CanvasLayersComposeScene` the new `size`, `density` and `layoutDirection`. Then in `ProducerSessionTest`, `ViewportChanged` sends a revision with the new root size and state kept. The server's part is done.
8. The `OpenScreen` limit, deferred (decided later). Until then `OpenScreen` has no rate limit.

Thin font handle (small, part of T128 before screen slices): `ConsumerFonts` with only the bundled Roboto as its default family, and `fonts` on `Consumer`. Tests: a text in `LocalConsumer.current.fonts`' default family is read with no `family`; `family(name)` fails clearly for any name while no bundle is held.

Samples (T056 and T057, scoped): use a hand-written bridge in `dev.tonholo.ssrcompose.samples.server.bridge.v1` and hand-written bindings, with no catalog step yet.

Order: 1, 2, thin font handle, 3 (and 4, 6), then T125 slice 11 part A. Slices 5, 7 and 8 are deferred.

## R22: 9. Validation checklist

1. The public types match section 2 and [producer-api.md](../contracts/producer-api.md); `Producer` is an interface with an internal implementation.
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
13. The principle I gate holds: the session reads only a document's size, and [example 1](R20-server-rendered-content.md#example-1-a-screen-with-no-app-component) with no bridge is sent not pending.
14. Security rules 3 to 8 are answered as in "R22: security".
15. `OpenScreen` has no rate limit until its limit is decided later, as section 4 says.

## R22: the seam with T125

`ScreenFrame.Sent.pending`, `ScreenFrame.OtherCatalog`, `LiveScreen`'s `catalogVersion`, `measuringObserver` and `measuringRounds`, and `ReportLimiter` are all on `main`.

T125 slice 11 is split into two parts:

- Part A (now, after T051's screen slices): routes `ComponentMeasured` through `ReportLimiter` into `LiveScreen.measured`, calls `ReportLimiter.showing(components)` before each frame and `ReportLimiter.dropViewport()` on each `OpenScreen`, reads `measuringRounds` and `measurementsPerSecond` from `ProducerLimits`, and wires the session's `MeasuringObserver` over a channel of 64 to the conversation so `onLayoutNotSettled` and `onMessageRefused` run off the scene thread.
- Part B (`DeviceChanged` built by T097, the rest with T128): routes `DeviceChanged` through `ReportLimiter` to `LiveScreen.resize(setup)`, whose setup holds the device, and `FontVersionChanged` to `LiveScreen.contextChanged()`. The viewport is not in part B. #340 slice 2 routes `ViewportChanged` to `LiveScreen.resize(setup)` and ships ahead of T097 and T128, per [plan.md](../plan.md#viewport-on-first-open-and-on-resize-340). Since T097, the producer follows rotation, theme and font scale changes mid session.

## R22: security

Each rule of [the security rules](../../../.ai/rules/security.md): 1 and 2, the transport's, unchanged; 3, the consumer's, unchanged; 4, admission refuses a contract version the producer cannot read before decoding; 5, invariant 6, and all session state is confined to its conversation; 6, T067's; 7, the introduction is checked by `core` while decoding and by T088's rules, a screen name is only a map key, and nothing from the app sizes anything before `core`'s checks pass; 8, the producer logs nothing, and the observer's KDoc says its values come from the app; 9 and 10, nothing here.

## R22: owner decisions

All accepted on 2026-12-05:

1. ADR 0032 (one coroutine owns each producer session): accepted.
2. Thin font handle first: `fonts` (`ConsumerFonts`) on `Consumer` with only the bundled Roboto; bundle loading stays in T128, and T051's sentence about loading moves there.
3. T125 slice 11 split: part A (reports, `ReportLimiter`, observer) now; part B with T097, T128 and the viewport resize. Until part B the producer ignores rotation, theme and font scale changes mid session. Superseded for the viewport on 2026-12-19 by the #340 split in [plan.md](../plan.md#viewport-on-first-open-and-on-resize-340): live resize is #340 slice 2, not part B, and ships ahead of T097 and T128. Part B still holds `DeviceChanged` and `FontVersionChanged`.
4. Immutable collections: this stack lands before R21's immutable collection slices, on `Map` and `List`.
5. Samples: hand-written bridge in `dev.tonholo.ssrcompose.samples.server.bridge.v1` and hand-written bindings, with no catalog step yet.
6. Open points:
   - Refusal reasons: English only for now (the texts in section 2 are approved in PR 2); builder-provided languages are deferred.
   - Rule 5a, "dropped without being decoded": option A, every frame is decoded and the budget bounds the reports, not the decodes (needed for slice 4 / PR 10 only).
   - `OpenScreen` rate limit: decided later; until then it is the one path with no rate limit.

2026-12-06: The observer became `Producer.events: Flow<ProducerEvent>` under [ADR 0034](../../../docs/adr/0034-producer-reports-events-through-a-flow.md).

## R22: for the engineering-manager

These change `tasks.md`, outside the system-architect's scope:

- T051: point to this section and ADR 0032; list slices 1 to 4 and 6 (slices 5, 7 and 8 deferred); move the loading of font bundles to T128 (T051 keeps the unknown font version refusal against the held versions, which are none until T128, and the Skiko check); note English-only reasons for now and no `OpenScreen` rate limit yet; update paths to `internal/registry/ScreenRegistry.kt` and `internal/session/`. The same path update applies to T067, T088, T089, T090 and T097 (`internal/session/` or `internal/admission/`).
- T125: split slice 11 into part A (now: `ComponentMeasured`, `ReportLimiter`, `MeasuringObserver`) and part B (with T097 and T128). The viewport resize is #340 slice 2, see owner decision 3.
- T128: add the thin font handle (`Consumer.fonts` with only the bundled Roboto) before the rest of T128; keep bundle loading and `FontVersionChanged` in T128.
- T056 and T057: note the scoped demo path using a hand-written bridge in `dev.tonholo.ssrcompose.samples.server.bridge.v1` and hand-written bindings, with no catalog step yet.
- T130: mark as done on `main` (`TextCallRewriter.kt` is registered in `SsrCompilerPluginRegistrar.kt`).

## R22: not proven

- That `Library.load()` throws `LibraryLoadException` with no runtime jar, and that `producer` can compile against `org.jetbrains.skiko` without a new dependency line (Skiko reaches it through Compose UI; read, not built).
- That detekt's `FunctionNaming` accepts the `Producer` factory function; if it does not, the worker asks before changing the detekt config.
- The memory a session adds beyond its scene, which T129 measures.

Connection ownership moved to the caller on 2026-12-06. `Connection` is `AutoCloseable`; callers close it with `use`, and `serve` never closes it ([ADR 0035](../../../docs/adr/0035-the-caller-owns-and-closes-a-connection.md)). As history, R22's data flow step 7 and failure table said a send failure ended the session and `serve` returned normally; T051 propagates transport failures from `serve`.
