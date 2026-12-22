# #385 and #256 (T128, design A-2): fonts per version

Design only, read at `411afd4e`. Nothing was built, run or measured. "Read" means read in source or docs. Kotlin blocks were not compiled.

It continues `.crew/385-font-startup-design.md` ("the slice 1 design"), which covers the startup check only.

## Summary

1. ADR 0030 was written when Skia measured server text. Layoutlib measures every text we can send now, and it does not use Compose's font resolver. So the leak of #256 cannot change the size of a sendable text any more. It can still change what `TextMeasurer` answers.
2. Recommendation for #256: give each screen scene its own resolver, the one Compose already makes. Our shared one goes away, mostly by deleting code. This changes ADR 0030, so the owner decides. Slices 2 to 4 and the app slices do not depend on the answer.
3. Loaded fonts for measuring are created when the producer starts, off the scene thread, once per distinct file.
4. A session switches fonts on the scene thread between two frames, so a `Screen` always names the version it was laid out with.
5. New finding: variable fonts would be drawn differently from how they are measured. I recommend refusing them.
6. Nine slices follow slice 1. Nothing after slice 1 starts without an answer: decision 2 opens the server side (slice 2), and decision 3 opens the app side (slice 9). Slices 3, 6 and 8 also wait for decisions 4, 1 and 5. Slice 6 also waits for a run.

## What changed since slice 1 was designed

`git diff --stat 683103dd 411afd4e` shows no change under `producer`, `core`, `core-testing`, `tooling`, `gradle-plugin` or `producer-text-layoutlib`. Nothing breaks slice 1's code design. Three notes in it are old:

- It warns that open PR #453 also edits `docs/limitations.md`. That work has landed, so the worker starts from the current file.
- It read `FontMgr.default.makeFromData` in Skiko 0.150.2. The build resolves 0.156.1. The worker checks again that it returns null for bad data and who closes the result.
- The consumer changed a lot (`SsrScreen.kt`, `ConsumerSession.kt`, `SessionDocuments.kt`, `PendingDocument.kt`, `PlacedNodes.kt`). Slice 1 does not touch it. The app slices below use the current code.

Its three owner choices are assumed as recommended: the split is approved, two indexes on one classpath fail the start, and the class loader is the producer library's own.

## 1. Boundaries

| Place | Owns | Must not know |
|---|---|---|
| `producer/internal/font` | Loading held bundles, the families of each version | Sessions, messages, `tooling` |
| `producer/internal/text` | One `EngineFonts` per producer, keyed by file fingerprint | Versions and family names |
| `producer/internal/session` | Which version a session uses, the limit, the refusal | Font files |
| `producer/internal/LiveScreen` | When a change is applied, and the version of each frame | Why it changed |
| `producer/internal/reader` | Family to name, exact face check | How fonts were loaded |
| `core/font` | Format, caps, and the variable font check of slice 3 | Compose, Skia, Layoutlib |
| `consumer` | The app's font type, one set of families per version it announced | The producer's font code |

`gradle-plugin` does not change. `tooling` changes only in slice 3.

## 2. Interfaces and contracts

Contract version 1 and every message stay the same. `Introduction.fontVersion`, `Screen.fontVersion` and `FontVersionChanged` already exist in `core`.

### Public API

| Change | Module | Slice | Compatibility |
|---|---|---|---|
| `ConsumerFonts.family(name)` returns families of the session's bundle | producer | 4 | Same signature. It always failed before. |
| `Consumer.fonts` becomes state | producer | 4 | Same type, still read only for server code |
| `ProducerEvent.Refused` is also emitted after acceptance | producer | 5 | KDoc changes. Same shape. |
| `ProducerBuilder.fonts(version) { }` with its two scopes | producer | 8 | New |
| `AppFonts`, and `SsrScreen(fonts: AppFonts? = null)` | consumer | 9 | New parameter with a default |
| `FontBundleReader.requireStaticFont(bytes)` | core | 3 | New |

### The app's font type

```kotlin
/** The app's own fonts: the [version] of its font bundle and its [families], by the name server text uses. */
@Immutable
public class AppFonts(
    public val version: FontBundleVersion,
    public val families: ImmutableMap<String, FontFamily>,
)
```

- `families` is an `ImmutableMap`, as ADR 0033 asks of UI inputs. At the pin `consumer` does not have that library yet, so slice 9 adds `api(libs.kotlinx.collections.immutable)` to `consumer/build.gradle.kts` if #294 has not.
- It has `equals` and `hashCode` over version and families, because apps will build it inside a composable.
- The constructor refuses a family called `default`, since `font-bundle.md` reserves that name.
- `SsrScreen` takes `fonts: AppFonts? = null` after `modifier` and before `unavailable`. Null means the app declares no font, as an absent `fontVersion` does in the messages.

### Who sees what

| Case | Server developer | App |
|---|---|---|
| A held file is broken, or Layoutlib refuses it | `IllegalStateException` from `Producer { }` naming version, family, file | Nothing |
| The app switches to a version that is not held | `ProducerEvent.Refused` with the version asked for | `ScreenProblem.Refused` |
| A text uses a family outside the session's bundle | `ScreenNotSendable` | `ScreenProblem.Unavailable` |
| `family(name)` for a name the bundle lacks | `ScreenStopped`, with the message | `ScreenProblem.Unavailable` |
| A document names a family the app lacks | Nothing today (#186) | `ScreenProblem.Mismatch(family)` |
| A `Screen` names a version the app never announced | Nothing | `ScreenProblem.AnswerUnreadable` |

The last row is new. The server broke rule 3e, and the app has no fonts to draw that document with.

## 3. Data flow

### Start

1. Skiko, Layoutlib and the builder run as today.
2. `HeldFonts` reads the index, then each bundle in index order, then each file in `fonts.json` order.
3. For each file: size cap, fingerprint, static font check, Skia check, then `TextEngine.loadFont`. The bytes are dropped before the next file.
4. A file with a fingerprint already loaded by this producer is not loaded into Layoutlib again.
5. The first problem throws. No producer is created. A later `Producer { }` tries again, because this result is not kept in `TextEngineRuntime`.

### A session

1. `Admission` accepts a held version. `Conversation` builds `Consumer` with the fonts of that version.
2. The screen calls `LocalConsumer.current.fonts.family("brand")`. The text is measured by Layoutlib through the file's fingerprint.
3. The reader turns the family into its name and checks the exact face.
4. The frame carries the font version. `sendScreen` copies it from the frame and never from the session.

### A font change while a screen is open

1. `Conversation` receives `FontVersionChanged` and gives it to `FontChanges`, which takes one unit of the trigger limit.
2. Over the limit, `FontChanges` keeps only the latest version. A timer branch in `handleNext` applies it when the next second starts.
3. For a held version, the session writes the wanted fonts in a holder and calls `LiveScreen.contextChanged()`.
4. On the scene thread, between two frames, the screen does three things in one step: it raises `measuringContext`, sets `consumer.fonts` from the holder, and marks a read as owed.
5. When the window has room, the screen renders once. The frame names the new version, and gets a new revision even when the document is equal.

A full window does not block step 4. It only delays step 5. A late `ScreenApplied` for the old revision makes room and confirms nothing, because its measuring context is old (`ReportApplier.applyAcknowledgement`).

With no open screen, the session sets `consumer.fonts` at once. When a screen opens, `ScreenOpening` always sets it again after the old screen has closed. That covers a change that the old screen never got to apply.

### Two traps in today's code

The change must not travel inside the event. `MeasuringEventQueue.offer` keeps one `ContextChanged` and drops the ones before it. T097 will use the same event for device values, so a font change and a device change would erase each other. A holder with the latest wanted values has no such problem.

`contextChanged()` raises the counter on the caller's thread today. A frame rendered between that and the switch is recorded with the new context and the old fonts. After the switch the component's input looks unchanged, so an old report counts as fresh. Slice 5 moves the raise into step 4. `measuringContext` then lives on the scene thread and needs no atomic.

### Refusal after acceptance

`receive` also runs while a send is in progress, `send()` replaces `sending`, and `run` cancels `sending` when it ends. So a refusal cannot just be sent. The rule:

1. Close the open screen, clear measurements, drop a waiting `OpenScreen`, emit `ProducerEvent.Refused`, and keep the refusal as the last frame.
2. If a send is in progress, wait for it through the `select` that exists. Then send the last frame.
3. When the last frame has left, `handleNext` returns false and `serve` returns.
4. Messages that arrive meanwhile are read and ignored. If the app closes first, the session ends as today.

The event carries `introduction.copy(fontVersion = <the version asked for>)`, so the server developer sees which one was missing.

### The app

1. `SsrScreen` sends `fonts?.version` in `Introduce`.
2. When the version changes, it sends `FontVersionChanged`, the way `followDevice` sends `DeviceChanged`. A change before acceptance is sent right after it. `fonts` is not a key of the session's `remember`, so nothing restarts.
3. Every version the app passes in is kept for the life of the session, with its families. "Keep while a document names it" is not enough: with version 1 shown and 2 then 3 announced, a `Screen` naming 2 can still arrive.
4. Each document is drawn with the fonts of the version it names. The shown and the pending document may name different ones.
5. While decoding, off the main thread, the session looks for a family the version does not have, in every node, slots and all switcher variants included. If there is one, it holds the document and at once calls `reportMismatch`, so the existing path sends `ScreenApplied(shown = false)`.

## 4. Constraints and numbers

Trade-off: we spend memory and start time once per producer, so that no session waits for a font.

| Need | Number or check |
|---|---|
| Memory per live session | At most 2,867 KB after a collection (`research.md`, "Waking and fonts") |
| Scene thread work for a switch | One layout of the screen. No file is read. |
| A font change, over the limit | Applied at the next second. At most one is waiting. |
| Font file | At most 16 MiB, checked before it is read |
| Start time per file | Not measured. Run 3 reports it. |

### Memory per held version

`F` is the total size of the distinct files. Sizes are bounds from the 16 MiB cap, not measurements.

| What | Where | Size | Life |
|---|---|---|---|
| Layoutlib's copy | Native, direct buffer | `F`, once per distinct file in a producer | The producer, or longer (run 3) |
| Families, names, fingerprints | Heap | A few KB per face, my estimate | The producer |
| File bytes of a packaged bundle | Heap | None kept | - |
| File bytes given by hand | Heap | `F` | The producer |
| Skia's copy with option B | Native | The faces used, per session that uses `TextMeasurer` | The screen |
| Skia's copy with option A | Native | `F` plus four Roboto faces, per version | The process |

| Case | Versions and faces | Layoutlib's share |
|---|---|---|
| Common | 3 versions of 4 faces at 0.5 MiB, all different | 6 MiB |
| Realistic top | 10 versions of 12 faces, 2 of them CJK at 16 MiB, all different | 370 MiB |
| The same, only the version label changed | 10 versions, equal files | 37 MiB |
| Every face at the cap | 10 versions of 12 faces at 16 MiB | 1.9 GiB |

A version has no total cap. A 1 MiB `fonts.json` can list about 7,000 faces. Bundles are pinned and reviewed, so I add no cap.

Direct buffers count against `-XX:MaxDirectMemorySize`, which follows `-Xmx` when it is not set. A server with a small heap and large fonts stops at start with `OutOfMemoryError`. That error passes through. The docs say so.

Skia's bytes are read again on demand, on the scene thread, and only when `TextMeasurer` uses that face. Each read is up to 16 MiB. With option B it happens once per screen and face, with option A once per process. The file is not hashed a second time there, since it was checked at start and hashing 16 MiB would add to the hold. Run 3 measures the read from plain files. A read from a jar also has to decompress, so it can be slower.

## 5. Invariants

| # | Always true | Enforced by |
|---|---|---|
| 1 | A `Screen` names the version its text was measured with | Slice 5 tests 2 and 3 |
| 2 | No version is admitted unless Layoutlib loaded all its files | Slice 2 test 3, slice 7 test 1 |
| 3 | No sendable text is sized by Skia | The existing `FakeTextEngine` test (`research.md`, L2b-3 invariant 3) |
| 4 | A file is loaded into Layoutlib once per producer | Slice 2 test 2 |
| 5 | A session never uses another version's family, though all share one `EngineFonts` | Slice 4 test 3 |
| 6 | A report from before a switch is stale after it | Slice 5 test 4 |
| 7 | One session's fonts do not change another session's `TextMeasurer` result | Slice 6 tests |
| 8 | The app draws a document only with the version it names | Slice 10 test 3 |
| 9 | Fonts made from bytes use `sha256:` identities and the 4-parameter `Font` overloads | Existing `FingerprintedFontTest`, slice 2 test 5 |

Invariant 9 matters because `LoadedFont.equals` compares identity, weight, style and variation settings, and never the bytes.

## 6. Risks and edge cases

### Variable fonts are drawn differently from how they are measured

Read in Compose 1.13.0: on Android, `Font(path, assetManager, ...)` and `Font(file, ...)` default to `FontVariation.Settings(weight, style)` (`AndroidFont.android.kt:49, 69`). So with these two, the device moves a variable font to the asked weight. The short `Font(resId, weight, style)` passes no settings (`Font.kt:272`), so there it depends on how the app declares the font. `LayoutlibTextEngine.loadFont` sets no axis and measures the file's default weight. When the two differ, so do the widths, and nothing reports it. No code or contract in this repository mentions variable fonts.

I recommend refusing a file with an `fvar` table (slice 3, owner decision 4).

### A family kept in `remember` with no key

After a switch, `remember { fonts.family("brand") }` still holds the old family. If the file is the same, the two families are equal and nothing breaks. If not, the reader refuses the text with a clear reason. The docs show `remember(fonts) { ... }`.

### A family that the new version does not have

`family(name)` throws, and the screen stops as the contract says. The session stays accepted, and a retry works once the server code is fixed.

### Two names for the same files

Their families are equal in Compose. The reader writes the first name in `fonts.json` order. Both names draw the same.

### Hostile or fast version changes

The version is a checked label that only selects something already held. 1,000 messages a second cost their decode and one waiting value.

### By-hand app fonts that do not match the bundle

The app can pass a version label with the wrong files, or without a weight the bundle has. The library cannot see this. T055 removes it, because the build will make `AppFonts` from the declared files.

### Largest inputs of new loops

| Loop | Largest input |
|---|---|
| Start loads | Every face of every version, realistically 120 |
| App family check | 10,000 app components plus all text nodes of a document of 8 MiB, off the main thread |
| Versions kept by a session in the app | One per version the app passes, realistically under 5, a few KB each |

## 7. Rejected alternatives

| Alternative | Why not |
|---|---|
| Refuse a foreign font before Compose loads it | `FontFamily.Resolver` is sealed and its interceptor is internal, so we cannot wrap it (read in 1.13.0) |
| Make `LocalFontFamilyResolver` throw inside a screen | A text we refuse today with a clear `ScreenNotSendable` would become `ScreenStopped`, and ADR 0038 keeps `onTextLayout` text on Skia on purpose |
| Clear foreign fonts from a shared resolver | `FontCache` has no way to unregister a font |
| One `EngineFonts` per version, as `research.md:2799` plans | The engine never falls back to another loaded font, so sharing by fingerprint is safe, uses less memory, and leaves `ServerTextLayout` alone on a switch |
| Load engine fonts at first use | A file that Layoutlib refuses would fail a running session, and FR-080 asks for a failure at start |
| Keep packaged bytes in the heap | Up to 1.9 GiB in the worst row above, for a reader that sendable text does not use |
| Put the change inside `MeasuringEvent.ContextChanged` | The queue collapses that event |
| Check families inside `DocumentText` | Unselected switcher variants are never composed, so a bad one would show up only after a tap |

## #256 and when a version's resolver is created

### What still reaches Compose's resolver

| Server code | Uses the resolver | Can be sent |
|---|---|---|
| Rewritten `BasicText` in any family | No. An unknown family is laid out as 0 by 0. | Only a held family |
| `TextMeasurer` | Yes | Its result can size a box that is sent |
| `BasicText` with `onTextLayout` or `autoSize` | Yes | Refused |
| Text the plugin did not rewrite, text fields | Yes | Refused, except under `clearAndSetSemantics`, where the box is sent and the text is lost (ADR 0023) |

So a foreign font in a normal text is already refused before it loads. What is left is `TextMeasurer` and boxes sized by refused kinds of text.

### Options

| | A: ADR 0030 as written | B: one resolver per scene (recommended) |
|---|---|---|
| Sharing | One per version, loaded up front in a fixed order | None |
| Foreign font | Stays for the life of the process, and can change `TextMeasurer` results of the same version | Goes away with the screen, and touches no other session |
| A session that never uses `TextMeasurer` | Shares a loaded resolver | Pays nothing new, because Compose already creates an empty one per scene. Read, not run. |
| A session that uses `TextMeasurer` | Shares the fonts | Loads its own copy of each face it uses |
| Code | A map, a load order, a creation rule, Linux tests of the order | Deletes `RobotoFontResolver.kt` and one `provides` line |

Cost of B, stated plainly: ADR 0030 rejected it on memory, 3,486 KB against 2,778 KB per session (P47). Those runs measured text with Skia. That 708 KB should now apply only to sessions that use `TextMeasurer`. With a 16 MiB CJK face it is at least 16 MiB per such session. The docs must say not to size with `TextMeasurer`: its numbers come from Skia and not from the device's text engine.

What a server developer sees with B: nothing changes in code. Their own `Font()` in a text is refused as today. In `TextMeasurer` it works, for their screen only.

### When it is created

With B the question goes away. Compose creates it when the scene opens, and it loads a face when something asks for it.

With A, create it for the first session of the version, if run 3 stays under its limit. Otherwise create it at producer start by dispatching the load to `sceneDispatcher`. No session exists yet, so nobody waits, and it needs no `runBlocking`. Its cost is memory for versions no app uses.

### ADR 0030's three unproven claims

| Claim | With B | With A |
|---|---|---|
| Skia's fallback pick is the same for the same load order | Not needed | Needs the Linux test of `research.md` invariant 8 |
| A Roboto text lays out again when only the resolver changes | Not needed, Layoutlib measures it | Not needed for sendable text either. Slice 5 test 1 covers state. |
| Load time and memory | Runs 1 and 2 | Run 3 |

## 8. Slices

Order: 1, 2, 3, 4, 5, 6, 7, then 8. Slice 9 can start any time. Slice 10 needs 7 and 9.

| Slice | Holds | Audit | Depends on |
|---|---|---|---|
| 1 | Startup check | F1 | Designed already |
| 2 | Held fonts, not used yet | F1, F3 | 1, decision 2 |
| 3 | Refuse variable fonts | new | 2, decision 4 |
| 4 | Session binding | F3, F4 | 2, F6 |
| 5 | `FontVersionChanged` | F5 | 4 |
| 6 | The resolver, #256 | F3 | Decision 1, runs 1 and 2 (B) or run 3 (A) |
| 7 | Turn it on | F1 | 3, 5, 6 |
| 8 | Public builder | F2 | 7, decision 5 |
| 9 | App font type, named families, mismatch | F7, F8 | Decision 3 |
| 10 | The app's version follows the session | F7, F9 | 7, 9 |

The "Later slices" table of the slice 1 design used other numbers. Its 3, 4, 5 and 6 are 4, 5, 7 and 8 here. Its 2 is split into 2 and 6. Its "Separate" row is 9 and 10. So "slice 5" in slice 1's test 16 means slice 7 here.

F6 (reasons that carry family, weight and italic) is planned on its own. Slice 4 uses it. Slice 6 comes before 7 so that two versions never share a resolver in production.

Each slice is under 1,200 changed lines by my estimate. The largest are 4 and 5. Every worker loads `superpowers:test-driven-development`, `rafaeltonholo-skills:design-behavior-tests`, `rafaeltonholo-skills:write-clean-code` and `build-and-verify`. Slices 5 and 10 add `rafaeltonholo-skills:kotlin-coroutines-guidance`. Slices 9 and 10 add `chrisbanes-skills:compose-stability-diagnostics`. Slice 9 also adds `add-dependency`.

### Slice 2: held fonts

Goal: read each file once, check it, and keep what sessions need. Production still admits no version.

Files in `producer/src/main/.../producer/`:

- `internal/font/StartupFontBundles.kt` becomes `internal/font/HeldFontsLoader.kt`. `check()` becomes `load()`.
- New `internal/font/HeldFonts.kt`.
- `internal/font/FingerprintedFont.kt`: add an overload that takes `getData: () -> ByteArray`.
- `internal/text/EngineFonts.kt` and `internal/text/ServerTextLayout.kt`: `plus` and `withFonts`.
- `Producer.kt`: load, and build the producer's own `ServerTextLayout`.

```kotlin
internal class HeldFonts(
    private val familiesByVersion: Map<FontBundleVersion, Map<String, FontFamily>>,
    val engineFonts: Map<String, TextFont>,
) {
    val versions: Set<FontBundleVersion> get() = familiesByVersion.keys

    fun familiesOf(version: FontBundleVersion): Map<String, FontFamily>?
}

internal class HeldFontsLoader(
    private val engine: TextEngine,
    private val resources: FontResources = ClassLoaderFontResources(),
    private val isReadableFont: (ByteArray) -> Boolean = ::isReadableBySkia,
) {
    fun load(): HeldFonts
}

internal operator fun EngineFonts.plus(fonts: Map<String, TextFont>): EngineFonts
internal fun ServerTextLayout.withFonts(fonts: Map<String, TextFont>): ServerTextLayout
```

The internal `Producer(...)` overload changes slice 1's `checkFontBundles` into `loadFonts: () -> HeldFonts`. Its default is `{ HeldFontsLoader(engine = textEngineRuntime.engine()).load() }`. Tests that inject `textLayout` pass empty held fonts, so they need no engine.

`plus` and `withFonts` are members, since the map and the engine are private. Family maps keep `fonts.json` order. `engineFonts` keys are the `sha256:` identities. Catch `IllegalArgumentException` around `loadFont` only, and rethrow it as `IllegalStateException` naming version, family and file.

| # | Test | Break |
|---|---|---|
| 1 | given a bundle with two weights, when loaded, then each face measures with its own file | Key engine fonts by family |
| 2 | given two versions that share one file, when loaded, then the engine loads it once | Load per version |
| 3 | given a file Skia reads and the engine refuses, when loaded, then it fails naming version, family and file | Let the engine's error through |
| 4 | given a failed load, when another producer starts with good resources, then it starts | Load inside `TextEngineRuntime` |
| 5 | given a loaded packaged bundle, when no text uses Compose's resolver, then its file is opened once | Keep a second read at start |

Stale after it: slice 1's tests move from `check` to `load`. `font-bundle.md` gets the text below.

### Slice 3: refuse variable fonts

Goal: a file with an `fvar` table never reaches a producer or a saved bundle.

Files: `core/.../font/FontBundleReader.kt`, `HeldFontsLoader.kt`, `tooling/.../font/FontBundleStep.kt`.

```kotlin
/** @throws FontBundleException when [bytes] are a variable font, a font collection, or too short for a table list. */
public fun requireStaticFont(bytes: ByteArray)
```

It accepts only files that start with a single font's tag (`00 01 00 00`, `OTTO` or `true`), so a collection (`ttcf`) is refused too. It reads the table count at byte 4 and the 16-byte records from byte 12, at most 65,535 of them, and never past the end. The tooling call makes `ssrFontBundle` fail in the app's build, where the developer can fix it.

| # | Test | Break |
|---|---|---|
| 1 | given a font with an fvar table, when checked, then it is refused | Return without looking |
| 2 | given the bundled Roboto files, when checked, then they pass | Refuse every font |
| 3 | given a table count larger than the file, when checked, then it is refused without reading past the end | Trust the count |
| 4 | given a font collection, when checked, then it is refused | Look for `fvar` only |
| 5 | given a declared variable font, when bundled, then the step fails naming the file | Drop the tooling call |

The test font is a small table list written by the test, since only the header is read.

### Slice 4: session binding

Goal: a session lays out, reads and names the fonts of its version. Tested with an injected `Registration` and `HeldFonts`.

Files in `producer/src/main/.../producer/`:

- `ConsumerFonts.kt`, `Consumer.kt`
- `internal/ProducerEnvironment.kt`: `heldFonts`, with an empty default for tests
- `internal/session/Conversation.kt`: build `Consumer`, copy `frame.fontVersion`
- `internal/session/ScreenOpening.kt`, `internal/LiveScreen.kt`: pass `fonts: () -> ConsumerFonts`
- `internal/ScreenFrame.kt`, `internal/measuring/FrameNumbering.kt`: carry and compare the version
- `internal/reader/ScreenReader.kt`, `internal/reader/TextReading.kt`

```kotlin
@Immutable
public class ConsumerFonts internal constructor(
    public val default: FontFamily = bundledRobotoFamily(),
    internal val version: FontBundleVersion? = null,
    private val families: Map<String, FontFamily> = emptyMap(),
) {
    public fun family(name: String): FontFamily

    internal fun nameOf(family: FontFamily): String?
}

data class Sent(
    val revision: Long,
    val document: ScreenDocument,
    val pending: Boolean,
    val fontVersion: FontBundleVersion?,
) : ScreenFrame

fun frameToSend(read: ScreenRead, fontVersion: FontBundleVersion?): ScreenFrame?
```

- `family(name)` fails with `IllegalStateException` naming the family, the version, and the names it has.
- The reader takes `ConsumerFonts` in place of the global Roboto checks. Roboto is checked first and gives no name. The face check looks for the exact weight and style in the text's own family.
- `LiveScreen` reads the version on the scene thread, right after the read of the same frame.

| # | Test | Break |
|---|---|---|
| 1 | given a session of version 1, when its screen uses a bundle family, then the text carries that name and the size of that file | Map every family to null |
| 2 | given a session of version 1, when its screen is sent, then the message names version 1 | Leave `fontVersion` out |
| 3 | given two held versions, when a screen uses the other version's family, then it is not sendable | Look names up in every version |
| 4 | given a family with weights 400 and 700, when a text asks for 500, then it is not sendable and the reason names the face | Check faces against Roboto |
| 5 | given a missing name, when `family` is called, then the error lists the names the version has | Return the default family |
| 6 | given an app with no font version, when its screen is sent, then it names none and uses Roboto | Fall back to the first held version |

Stale after it: `ConsumerFontsTest`, `ScreenReaderRefusalTest`, `TextFaceRefusalTest`, every call of `readScreen` and `ScreenFrame.Sent` in tests, the KDoc of `ConsumerFonts`, and the `NotSendableReason` texts that name the bundled Roboto (`UnknownFontFamily`, and `UnavailableFontFace` if F6 left it).

### Slice 5: `FontVersionChanged`

Goal: rule 3e, complete.

Files in `producer/src/main/.../producer/`:

- New `internal/session/FontChanges.kt`, new `internal/session/WantedFonts.kt`
- `internal/session/Conversation.kt`, `internal/session/TriggerBudget.kt`, `internal/session/ScreenOpening.kt`, `internal/session/OpenedScreen.kt`
- `internal/LiveScreen.kt`, `ProducerEvent.kt` (KDoc)

```kotlin
internal class FontChanges(private val held: HeldFonts, private val budget: TriggerBudget) {
    fun receive(version: FontBundleVersion?): FontChange?
    fun untilDue(): Duration?
    fun takeDue(): FontChange?
}

internal sealed interface FontChange {
    data class Switch(val fonts: ConsumerFonts) : FontChange
    data class Refuse(val version: FontBundleVersion) : FontChange
}

internal class WantedFonts(private val consumer: Consumer, initial: ConsumerFonts) {
    @Volatile var latest: ConsumerFonts
    fun apply()
}

/** The time until the next window starts, or zero when a unit is free. */
fun untilNextWindow(): Duration
```

`untilNextWindow` is a member of `TriggerBudget`, since its window is private.

- `LiveScreen` gains `applyContext: () -> Unit = {}`. It calls it inside one mutable snapshot when the events it took hold `ContextChanged`, before it applies the reports of that batch, and raises `measuringContext` in the same place.
- `apply()` runs on the scene thread, or on the session coroutine when no screen is open.
- The timer branch goes before `incoming` in `handleNext`, next to the one for measurements, so a busy app cannot starve it.
- A change to no version is always held: the session gets `ConsumerFonts()`, which is Roboto only, and is never refused. The next `Screen` names no version.
- The waiting change must tell "nothing waits" from "a change to no version waits", so a plain nullable version is not enough.
- A change to the version already in use costs one unit and does nothing else.
- T097 adds its device values to the same `applyContext`. Do not add a second hook.

`TriggerBudget.untilNextWindow` and the timer branch are also what rule 4a needs for `Switched` (design A-1). Whichever slice lands first adds them. The other one uses them.

| # | Test | Break |
|---|---|---|
| 1 | given a screen with remembered state, when the app switches to a held version, then the state is kept and the new screen names the new version | Reopen the screen |
| 2 | given a screen whose document does not change, when the version changes, then a new revision names it | Compare documents only in `FrameNumbering` |
| 3 | given a frame waiting for its acknowledgement, when the version changes, then no frame is sent until it arrives, and the next one names the new version | Set `consumer.fonts` on the session coroutine |
| 4 | given a component reported before a switch, when the same report arrives after it, then the component is still pending | Raise the context in `contextChanged()` |
| 5 | given a version that is not held, when it arrives, then `Refused` is the last message, the event names the version, and `serve` returns | Only ignore it |
| 6 | given a `Screen` send in progress, when an unheld version arrives, then the `Screen` leaves whole and `Refused` follows | Send the refusal at once |
| 7 | given a used up limit, when two changes arrive, then only the latest is applied, when the next second starts | Drop changes over the limit |
| 8 | given no open screen, when the version changes and a screen opens, then its first frame names the new version | Apply changes only to an open screen |
| 9 | given a change the old screen had not applied, when another screen opens, then its first frame names the new version | Skip the set in `ScreenOpening` |
| 10 | given a session with a version and a screen in Roboto, when it changes to no version, then the next screen names none and the session goes on | Refuse a version that is not in the held set, null included |

Stale after it: `limitations.md:154`, and the existing `contextChanged()` tests must pass unchanged.

### Slice 6: the resolver (#256)

Waits for owner decision 1. Exactly one variant is built.

Variant B, recommended. Waits for run 1.

- `ScreenScene.kt`: delete the `LocalFontFamilyResolver provides` line and its value.
- Delete `RobotoFontResolver.kt`, `LoadedFontResolverTest`, `RobotoFacesLoadedFirstScreenTest`, the `robotoFacesLoadedTest` entry in `producer/build.gradle.kts`, and the `HostsSharedFonts` memory scenario.
- `ScreenSceneFontResolverTest` now asserts the opposite.
- Add the new ADR.

| # | Test | Break |
|---|---|---|
| 1 | given two scenes, when each composes, then each has its own resolver, a popup included | Provide a shared resolver |
| 2 | given a screen that measured a foreign font with a glyph Roboto lacks, when another screen measures that glyph with `TextMeasurer`, then its width is as if it ran alone | The same |
| 3 | given a screen of Roboto text only, when it renders, then Skia creates no typeface for it | Measure one text through `BasicText` |

Test 2 runs on Linux only, since macOS answers every code point (P48). It uses P48's font: Roboto with one `cmap` segment moved to U+E1A7 in memory.

Variant A, ADR 0030 as written. Waits for run 3.

- New `internal/font/VersionResolvers.kt`, used on the scene thread only: `fun resolverFor(version: FontBundleVersion?): FontFamily.Resolver`. It keeps one per version and builds it with `loadedFontResolver(faces)`, the Roboto faces first, then `fonts.json` order.
- `ScreenScene` provides it as state, so a switch changes it in the same step as the fonts.
- If run 3 is over the limit, `Producer { }` dispatches one load per held version to `sceneDispatcher`.
- `ScreenSceneFontResolverTest` stays for equal versions.

| # | Test | Break |
|---|---|---|
| 1 | given sessions of two versions, when each composes, then their resolvers differ, and two sessions of one version share theirs | One resolver for all |
| 2 | given version 2 loaded a font with a glyph version 1 lacks, when version 1 measures it with `TextMeasurer`, then its width does not change (Linux) | The same |
| 3 | given two fonts of one version with the glyph, when measured in several processes, then the width is the same (Linux) | Load faces in a random order |

Variant A leaves #256 open inside a version. The docs must say so.

### Slice 7: turn it on

Goal: admit exactly the versions that are loaded.

Files: `Producer.kt`, `ProducerBuilder.kt` (`build(fontVersions: Set<FontBundleVersion>)`), `docs/limitations.md` lines 15 and 17, and `producer-api.md:80`.

| # | Test | Break |
|---|---|---|
| 1 | given a packaged version, when an app names it, then it is accepted and its text is measured with it | Leave the set empty |
| 2 | given a packaged version, when an app names another one, then it is refused | Accept any version |

It replaces the first half of slice 1's test 16.

### Slice 8: the public builder

Goal: `fonts(version = "1") { family(name = "brand") { font(bytes = ..., weight = 400) } }`. Its own pull request, because it is public API.

```kotlin
public fun ProducerBuilder.fonts(version: String, families: FontsScope.() -> Unit)

@ProducerDsl
public class FontsScope internal constructor() {
    public fun family(name: String, fonts: FontFamilyScope.() -> Unit)
}

@ProducerDsl
public class FontFamilyScope internal constructor() {
    public fun font(bytes: ByteArray, weight: Int, italic: Boolean = false)
}
```

`fonts` is a member of `ProducerBuilder`. It makes a `FontBundleManifest` with `sortedOf`, so `core` stays the one place for the rules, and passes the entries to `HeldFontsLoader` with the bytes as their source.

| # | Test | Break |
|---|---|---|
| 1 | given fonts by hand, when an app names that version, then its text is measured with them | Do not pass them to the loader |
| 2 | given a repeated version, family or face, when configured, then the call fails with `IllegalArgumentException` | Keep the last one |
| 3 | given a version that is also packaged, when the producer is created, then it fails naming the version | Let one win |
| 4 | given bytes changed after the call, when the producer is created, then it uses the bytes as they were given | Do not copy |
| 5 | given bytes that are not a font, when the producer is created, then it fails naming version, family and `brand/400-normal` | Name no file |

### Slice 9: the app's font type

Goal: an app can hand its families to `SsrScreen`, and a family it lacks is a clear problem. No version is sent yet. Its own pull request, because it is public API.

Files: `consumer/build.gradle.kts` (see section 2), and in `consumer/src/commonMain/.../consumer/`: new `AppFonts.kt`, `SsrScreen.kt`, `internal/document/DocumentFonts.kt`, new `internal/document/MissingFamily.kt`, `internal/session/ConsumerSession.kt`, and `docs/limitations.md:122`, which is wrong today: an unknown family is drawn as nothing.

```kotlin
internal fun appFonts(bundled: DocumentFonts, families: Map<String, FontFamily>): DocumentFonts

/** The first family in draw order that a text of this document names and [families] lacks. */
internal fun ScreenDocument.firstFamilyMissingFrom(families: Set<String>): String?
```

`ConsumerSession` gains the constructor parameter `fonts: () -> AppFonts?`. `SsrScreen` passes `{ latestFonts }`, where `latestFonts` comes from `rememberUpdatedState(newValue = fonts)`, the way it already passes `latestConnection`. The session reads it on the main thread, before it switches to the decoding context.

| # | Test | Break |
|---|---|---|
| 1 | given an app family, when a text names it, then it is drawn with it | Answer only the null name |
| 2 | given an unknown family, when a screen arrives, then the problem is `Mismatch` with that name | Draw nothing |
| 3 | given an unknown family in an unselected variant or in a slot, when a screen arrives, then it is a mismatch | Walk only drawn children |
| 4 | given a mismatch, when it replaces the screen, then `ScreenApplied` with `shown = false` is sent once | Report before holding the document |
| 5 | given equal fonts built again, when the caller recomposes, then no text recomposes | Drop `equals` |

`DocumentTextTest.kt:59` keeps its assertion. That path can no longer be reached from `SsrScreen`.

### Slice 10: the app's version follows the session

Goal: send the version, send its changes, and draw each document with the version it names.

It ships after slice 7. An app that sends a version to an older server is refused.

Files in `consumer/src/commonMain/.../consumer/`: `SsrScreen.kt`, new `internal/document/FontsByVersion.kt`, `internal/session/ConsumerSession.kt`, `internal/session/SessionState.kt`, `internal/session/PendingDocument.kt`, `internal/session/SessionDocuments.kt`, `internal/screen/PendingScreen.kt`.

```kotlin
/** The fonts of every version this session's app has passed. Main thread only. */
internal class FontsByVersion {
    fun add(fonts: AppFonts?)
    fun of(version: FontBundleVersion?): DocumentFonts
}

data class Showing(
    val revision: Long,
    val applied: AppliedDocument,
    val changes: DocumentChanges,
    val fontVersion: FontBundleVersion? = null,
) : SessionState
```

- `PendingDocument` gets the same field. `SessionDocuments.confirm` copies it to `Showing`.
- `SsrScreen` calls `add` in composition, on a plain map. The call can repeat with no effect. When a known version comes with equal families, the old instance stays. When its families differ, the new ones replace them: that is a mistake in the app, and the latest call wins.
- The session follows `snapshotFlow { fonts()?.version }` for changes.
- `of` returns the same instance for the same version. So `AppComponents` stays the same across revisions and nothing recomposes for it.
- `ShownScreen` and `PendingScreen` each remember their own `AppComponents(bindings, fonts)`.
- The session keeps the set of versions it announced, and the family names of each for the check of slice 9. A `Screen` naming any other version ends the conversation with `AnswerUnreadable`.

| # | Test | Break |
|---|---|---|
| 1 | given app fonts, when the session starts, then `Introduce` names their version | Leave it out |
| 2 | given a session, when the version changes, then `FontVersionChanged` is sent once and the session does not restart | Key the session on `fonts` |
| 3 | given a shown document of version 1, when the app switches to 2, then it is drawn with version 1 until a screen names 2 | Draw with the latest fonts |
| 4 | given versions 1, 2 and 3 announced in a row, when a screen naming 2 arrives, then it is drawn with 2 | Keep only the shown and the latest |
| 5 | given a change between the introduction and the acceptance, when accepted, then it is sent | Start following from the current version |
| 6 | given a screen naming a version never announced, when it arrives, then the problem is `AnswerUnreadable` | Fall back to Roboto |
| 7 | given an app component with remembered state, when the shown version changes, then the state is kept | Wrap the document in `key(version)` |
| 8 | given a new revision with the same version, when shown, then unchanged texts do not recompose | Build fonts per revision |

Stale after it: tests that build `ScreenContent` with `AppComponents`, and `DesktopSsrScreen`.

Device check: on a physical phone, one screen in a named family before and after a version change, against the boxes the producer sent.

## Unproven, and the runs that settle it

All three run on Linux x64 with nothing else running, on a throwaway copy of `411afd4e` that is never committed. Each number is the median of 5 fresh JVMs. The owner agrees on the limits before the run.

### Run 1: does a scene pay for its own unused resolver?

Slice 6 variant B waits for this.

1. Run it on the unchanged code.
2. In `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/ScreenScene.kt`, delete `val fontResolver = robotoFontResolver()`, the line `LocalFontFamilyResolver provides fontResolver,` and the two imports. Run it again.

```shell
./gradlew :producer:scaleTest --tests "*LiveScreenMemoryScaleTest" -PmemoryScreens=1000 --rerun -i
```

The test runs `live` first and then seven other scenarios, and `drawn` may not fit at 1,000 screens. Only the `MEMORY RESULT scenario=live` line counts. Stop the run after it, or ignore a later failure. The line must say `screens=1000`, or the memory guard stopped it early.

The `live` scenario goes through `ScreenScene`, and Layoutlib measures its texts. The `hosts` scenarios provide no engine, so they measure with Skia and do not answer this.

- Yes to B: `totalKb` with the edit is at most 30 KB per session above the unchanged code. 30 KB is 0.3 GB at 10,000 sessions.
- No: a larger difference. Then build variant A.

Report the total against the 2,867 KB budget too, but do not decide on it. If the unchanged code is already over, variant A does not fix that.

### Run 2: what does a session that uses `TextMeasurer` pay with B?

With the edit of run 1 in place, add this to `MemoryScreen` in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/memory/MemoryScreen.kt`, after `val style`:

```kotlin
rememberTextMeasurer().measure(text = "Row of screen $seed", style = style)
```

Import `androidx.compose.ui.text.rememberTextMeasurer`. Same command. It has no pass limit. The owner needs the number to accept B's cost, so slice 6 variant B waits for it too. My guess from P47 is up to 708 KB.

### Run 3: what does loading cost?

Slice 6 variant A waits for this. Slice 2 does not: its loads run before any session exists. The result still goes in the docs as start time.

New file `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/memory/FontCostProbeTest.kt`:

```kotlin
package dev.tonholo.ssrcompose.producer.memory

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font as bytesFont
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.producer.internal.font.loadedFontResolver
import dev.tonholo.ssrcompose.producer.internal.font.robotoFontResolver
import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime
import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import dev.tonholo.ssrcompose.producer.internal.scene.withSceneLock
import java.io.File
import kotlin.test.Test
import kotlin.time.measureTimedValue
import kotlinx.coroutines.runBlocking

class FontCostProbeTest {
    @Test
    fun `given font files, when one reader loads them, then prints time and memory`() {
        // Arrange
        val folder = File(checkNotNull(System.getenv("SSR_FONT_PROBE_DIR")))
        val reader = checkNotNull(System.getenv("SSR_FONT_PROBE_READER"))
        val files = checkNotNull(folder.listFiles()).sortedBy { file -> file.name }
        val faces = files.map(::lazyFace)
        val engine = TextEngineRuntime().engine()
        onSceneThread { robotoFontResolver() }
        val before = ProcessMemory.settled()

        // Act
        val holder = arrayOfNulls<Any>(size = 1)
        val loading = measureTimedValue {
            when (reader) {
                "skia" -> onSceneThread { loadedFontResolver(faces = faces) }
                "layoutlib" -> files.map { file -> engine.loadFont(bytes = file.readBytes()) }
                else -> error("Unknown reader $reader")
            }
        }.also { timed -> holder[0] = timed.value }.duration
        val loaded = ProcessMemory.settled()
        println("FONT PROBE $reader files=${files.size} bytes=${files.sumOf { it.length() }} time=$loading")
        println("FONT PROBE before: $before")
        println("FONT PROBE loaded: $loaded, holding ${holder[0] != null}")
        holder[0] = null
        val dropped = ProcessMemory.settled()
        println("FONT PROBE trim: ${ProcessMemory.trimNativeHeap()}")

        // Assert
        println("FONT PROBE dropped: $dropped, trimmed: ${ProcessMemory.settled()}")
    }

    private fun lazyFace(file: File): Font = bytesFont(
        identity = "sha256:${Fingerprint.of(bytes = file.readBytes())}",
        getData = { file.readBytes() },
        weight = FontWeight.Normal,
        style = FontStyle.Normal,
    )

    private fun <T> onSceneThread(block: () -> T): T =
        runBlocking(context = sceneDispatcher) { withSceneLock(block = block) }
}
```

Run it for each reader (`skia`, `layoutlib`) and each folder:

```shell
SSR_FONT_PROBE_DIR=<folder> SSR_FONT_PROBE_READER=skia ./gradlew :producer:test --tests "*FontCostProbeTest" --rerun -i
```

- Folder 1: the four Open Sans or Roboto files the build already uses.
- Folder 2: four different real `.ttf` or `.otf` files of 10 to 16 MiB each, such as CJK faces. Record their names and sizes. Do not make up bytes.

Results:

- With variant A, first use is fine when `skia` takes at most 20 ms for both folders. ADR 0021 gives 20 to 22 ms for one new 50-row screen, so nobody waits longer than for one more screen. If either is over, load at producer start.
- `layoutlib`, "trimmed" against "before": if it returns to within 10% of the file bytes, a dropped producer frees its fonts. If not, the docs say that creating producers again and again grows the process.

### Also unproven

- That `skia` run includes Skia's work in `resolve` with no text laid out. It is read in `FontListFontFamilyTypefaceAdapter`, and P49 saw it on macOS.
- That app component state survives a change of the drawn fonts. Slice 10 test 7 settles it. No slice waits.
- That a variable font really gives different widths. It follows from the sources. If the owner wants proof before slice 3, measure one variable font at weight 700 on a phone and with `TextEngine`.

## Owner decisions

### Decision 1: who shares a Compose font resolver (#256, changes ADR 0030)

- A: keep ADR 0030, one per version. A foreign font still leaks inside a version.
- B: one per screen scene. Nothing leaks. Each session that uses `TextMeasurer` pays for its own fonts.

Recommendation: B, if run 1 passes. It answers #256 fully with less code. It reverses an earlier choice: one font resolver per bundle version, with all its fonts loaded up front.

### Decision 2: "parsed only by the producer, with Skia"

- A: say Skia checks the file and Layoutlib loads it, and either one can stop the start.
- B: drop the Skia check and use Layoutlib alone. One parser fewer sees the file, but `TextMeasurer` could then meet a file Skia cannot read, and Compose falls back in silence (P8).

Recommendation: A. The files are pinned and reviewed, and both parsers run at start only. With `TextMeasurer`, Skia reads the file again later.

### Decision 3: the name of the app's type

- A: `ConsumerFonts` in both libraries, as `font-bundle.md` says.
- B: `AppFonts` in the app's library.

Recommendation: B. The types differ: one gives families to server code, the other takes them from the app. `contract-tests` sees both modules, so equal names would need import aliases. Nothing is built on the app side, so only contract text changes.

### Decision 4: variable fonts

- A: refuse a file with an `fvar` table, in `ssrFontBundle` and at producer start.
- B: allow them and document that the app must turn variation settings off. Nothing would catch a mistake.
- C: support them, with axis values in `fonts.json` and in Layoutlib. A feature of its own with a format change.

Recommendation: A now. C can follow if someone needs it.

### Decision 5: the public builder

| Open point | Recommendation |
|---|---|
| The same version from the build and by hand | Fail at start |
| Bytes | Copied in the call |
| Wrong names, repeats | `IllegalArgumentException` in the call, as `catalog` does |
| Unreadable font | `IllegalStateException` when the producer is created |
| The "file" in the error | `brand/400-normal`, with no extension |

### Decision 6: two small public shapes

| Point | Recommendation | Other option |
|---|---|---|
| An app with no fonts | `fonts: AppFonts? = null`, as the message leaves the version out | A default object that holds neither, as `consumer-api.md` words it today |
| The event for a refusal in mid-session | `ProducerEvent.Refused`, with the introduction carrying the version asked for | A new event type |

## 9. Validation checklist

1. No file under `producer/src/main` loads a font into the engine after `Producer { }` returns.
2. A failed font load is not kept in `TextEngineRuntime`.
3. A packaged bundle's bytes are not kept in the heap.
4. Every `Font` the producer makes uses a `sha256:` identity and a 4-parameter overload.
5. `sendScreen` takes `fontVersion` from the frame only.
6. `consumer.fonts` is written in `WantedFonts.apply` and `ScreenOpening` only. With a screen open, it is written on the scene thread.
7. `measuringContext` is raised in the same step that applies the change.
8. `MeasuringEvent.ContextChanged` carries no data.
9. `FrameNumbering` compares the font version.
10. After a refusal, `serve` returns only once `Refused` has left or the app has closed.
11. The font timer branch comes before `incoming` in `handleNext`.
12. `Registration.fontVersions` comes from the loaded `HeldFonts`, and slices 3, 5 and 6 are on `main` first.
13. Exactly one resolver variant is built, and the ADR matches it.
14. `fonts` is not a key of the `remember` that creates `ConsumerSession`.
15. The family check runs in the decoding context and covers slots and every variant.
16. An app that passes no fonts sends the same bytes as before.
17. `docs/limitations.md` lines 15, 17, 122 and 154 match the code after slices 5, 7 and 9.

## Text to land

### `specs/001-consumer-catalog-bridge/contracts/font-bundle.md`, "Rules" (decisions 2 and 4)

Replace the bullet that starts "A font file is untrusted input on the server" with:

> - A font file is untrusted input on the server. It is pinned by its fingerprint and by the lock file, and reviewed when it is first saved, like a catalog. When the producer starts, it checks each file's size and fingerprint, checks that Skia reads it as a font, and loads it into Layoutlib, which measures server text with it. A file that fails any of these stops `Producer { }` and names the version, the family and the file. After the start, Skia reads a file again only when server code measures with `TextMeasurer`.
> - A variable font, a file with an `fvar` table, is refused by `ssrFontBundle` and by the producer. The device can draw it at the asked weight, while the producer measures the file's default weight.

### `specs/001-consumer-catalog-bridge/contracts/font-bundle.md`, "How the two sides agree at run time" (decision 3)

Replace `ConsumerFonts` with `AppFonts` in the first and the fifth bullet. The third bullet talks about the producer and stays.

### `specs/001-consumer-catalog-bridge/contracts/consumer-api.md`, "Showing a screen"

Replace the `fonts` bullet with:

> - `fonts` is an `AppFonts`: the app's font version and its font families, by name ([font-bundle.md](font-bundle.md)). The version is sent in the introduction. When `fonts` changes to another version during a session, the library sends `FontVersionChanged`, and it draws each document with the fonts of the version that document names ([messages.md](messages.md#rules), rule 3e). It keeps every version the app passed until the session ends. A server text in a family that version does not have makes the screen `ScreenProblem.Mismatch`. A document that names a version the app never announced is `ScreenProblem.AnswerUnreadable`. Text with no family is drawn with the library's own Roboto. The default is null: no version and no family. The build creates `AppFonts` from the declared fonts (T055).

Add `AppFonts` to the list under "What is public".

### `specs/001-consumer-catalog-bridge/contracts/messages.md`, "Rules", 3e

Add at the end:

> A `Screen` that names a font version the app did not send in this session cannot be drawn, and the consumer treats it as unreadable (rule 10).

### `specs/001-consumer-catalog-bridge/contracts/producer-api.md`, "Writing a screen"

Add after the `fonts.family(name)` bullet, and drop that bullet's last sentence when slice 7 lands:

> - After a font version change, `fonts` holds the families of the new version. Read a family where you use it, or keep it with `remember(fonts) { ... }`. A family kept from the old version is refused when its files changed.
> - Do not size content with `TextMeasurer`. It measures with Skia, and the device draws with Android's text engine, so the numbers can differ. Each screen that uses it also loads its own copy of the fonts it measures.

The last sentence of the second bullet is true only with decision 1, option B.

### `specs/001-consumer-catalog-bridge/data-model.md`, "Font registration (`producer`)"

Replace "Every file is checked against its fingerprint and read by Skia as a font" with:

> Every file is checked against its fingerprint, refused when it is a variable font, read by Skia as a font and loaded into Layoutlib once per distinct file

### `specs/001-consumer-catalog-bridge/research.md`

In "L2b-3", the `EngineFonts` bullet, replace "T128 adds one per font bundle version, loaded in the same order as that version's resolver." with:

> T128 keeps one per producer. It holds Roboto and every distinct file of the held bundles, keyed by fingerprint, so a font version change does not touch it.

In R20, "Fonts", add:

> 10. A session changes fonts on the scene thread between two frames. The same step raises the measuring context, so a report measured before the change is stale after it, and each `Screen` names the version it was laid out with.

In the same list, point 4: replace "and that Skia's `FontMgr.makeFromData` reads it as a font (probe P11; Compose's own `Font(identity, data)` falls back silently, probe P8)" with the same words plus ", refuses a variable font, loads the file into Layoutlib once per distinct file". With decision 1, option B, also replace "Each version has a font resolver of its own" and its link with a sentence that links the new ADR.

In R20, "4. Constraints and non-functional requirements", the "Fonts" bullet: replace "and parsed only by Skia" with "and parsed by Skia and Layoutlib, on the server only".

In "Consumer API", replace `fonts: ConsumerFonts` with `fonts: AppFonts?` (decision 3).

### New ADR, next free number (0042 at the pin), only with decision 1, option B

> # 00NN. Each screen scene has its own font resolver
>
> - Status: Proposed
> - Modules: `producer`
>
> ## Context
>
> This record replaces the sharing rule of [ADR 0030](0030-one-font-resolver-per-font-bundle-version.md). Its rule for a font's identity stays. When ADR 0030 was accepted, Skia measured server text through Compose's font resolver, so a shared resolver could change a text's width, and one per scene cost 708 KB more per session. Since [ADR 0026](0026-producer-measures-text-with-layoutlib.md), Layoutlib measures every text the producer sends, and it does not use that resolver. What still does is `TextMeasurer` and texts the producer refuses. A font that server code loads there stays in a shared resolver for the life of the process and can change what another session measures (#256).
>
> ## Options
>
> - A: one resolver per font bundle version, as ADR 0030 decided. Sessions share loaded fonts. A foreign font still reaches every session of the version, and each version pays for a second copy of its fonts that sent text does not use.
> - B: one resolver per scene, the one Compose creates. Sessions cannot reach each other's fonts. A session that measures with `TextMeasurer` loads its own copy of each face it uses.
> - C: refuse a foreign font before it loads. Compose's resolver is sealed, so the producer cannot step in.
>
> ## Decision
>
> Option B. `ScreenScene` provides no resolver.
>
> ## Consequences
>
> - Good: no session can change what another one measures, also inside one font version.
> - Good: a foreign font is freed with its screen.
> - Good: nothing has to be loaded on the scene thread before a version's first screen.
> - Bad: each screen that uses `TextMeasurer` reads and loads its fonts alone, on the scene thread, while other screens wait. <Numbers of runs 1 and 2.>
> - Bad: inside one screen, a glyph the text's font and the system lack can still come from another font of that screen.

ADR 0030 gets "Replaced in part by" with a link, and `docs/adr/README.md` gets a row.

## Wrong or imprecise lines in the brief

| Brief | Found |
|---|---|
| Pull requests F1 to F9 "near line 136" of `audit-a.md` | Line 136 is the T127 table. T128 starts at line 150, with F1 to F10 at 154 to 163. |
| `audit-a.md:60-98` for what exists | Right, but the table of the task's six claims starts at line 52 |

These are right: `385-font-startup-design.md` lines 187 and 266, `messages.md:91-93`, `producer-api.md:80, 81` and `tasks.md:135`.

Also wrong outside the brief: `limitations.md:122` says an unknown family shows `Mismatch`, and today it draws nothing. The `system-architecture` skill still says Compose 1.12.2 in several facts, and says that a version has one resolver, which changes with decision 1.

## What slowed me down

- ADR 0030, R20 and L2b-3 each describe part of the font rules, and only L2b-3 knows that Layoutlib measures the text. It took most of the time to see that this changes #256.
- Compose's sources had to be unpacked to learn who creates a resolver and what variation settings Android applies.
