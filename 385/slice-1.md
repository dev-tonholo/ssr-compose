# #385 (T128) producer font startup: smallest first slice

Design only. Nothing here was built, run, measured or written to GitHub. "Read" means read in source or docs at the pin. "Not run" means nobody in this task executed it.

## Pin

- `683103dd2eb2d71dda4dc09155c0a7ba9a1a0b0b`. Local `HEAD` and GitHub `main` (read with `git ls-remote`) both match. The working tree was clean.
- #385 has no native blocker and its parent is #194 (both read through the GitHub API).
- #459 is an open issue (T149), not a pull request. None of the five open pull requests (#453, #454, #457, #458, #460) changes a file under `producer/`, `core/` or `tooling/`.

## Recommendation

Build one internal check first: when `Producer { }` starts, it opens every font bundle that `ssrFontResources` put in the server's resources, validates it, and fails with a clear message if it is broken.

- It adds no public declaration, message or file format. One sentence of the `Producer` KDoc changes.
- It leaves `Registration.fontVersions` empty, so an app that names a font version is still refused with `FontVersionNotSupported`, as today.
- It creates no font resolver and keeps no font bytes.
- It validates with Skia only. Loading into Layoutlib is required before any version is admitted, but it belongs in the next slice.

This gives FR-080's startup failure for build-made bundles. It does not let anyone draw with a bundle yet.

## Four things that must stay apart

| Step | What it means | Where it belongs |
|---|---|---|
| Trust and sync | `ssrFontSync` fetches and records the pin in `ssr/fonts.lock`. `ssrFontVerify` and `ssrFontResources` check the saved copy against that pin. | Build time. Already built. |
| Startup validation | The running producer opens the packaged copy and checks that it is whole and readable. ADR 0017 requires this. | This slice |
| Resolver creation | Compose gets one loaded `FontFamily.Resolver` per version (ADR 0030). | Later. Its timing is open. |
| Admission | The producer accepts an app that names the version, and must then draw with it and name it. | Last |

The producer never fetches and never trusts a file on first use. `ssr/fonts.lock` is not copied into the resources, and the index lists only versions. So at run time the producer can prove that each font matches `fonts.json`, but not that `fonts.json` still matches the lock. The contract asks only for the first. Do not add the second here.

## Existing contracts

- `spec.md:187` and `spec.md:319` (FR-080): a missing or unreadable font file stops the producer at start, and the message names the font version, the family and the file.
- `contracts/font-bundle.md`, "Rules": size caps apply before a file is read, each fingerprint is checked again at start, and Skia must read each file.
- `contracts/build-tooling.md`, "Fonts": bundles are at `ssrcompose/fonts/<version>/`, with the index at `ssrcompose/font-versions.json`.
- `contracts/producer-api.md:81`: bundles come from the build, or by hand with `fonts(version = "1") { family(name = "brand") { font(bytes = interRegular, weight = 400) } }`. The public builder entry point is therefore specified, but not built.
- `contracts/messages.md:92-93` (rules 3d and 3e): refusal, switching, and the version each `Screen` names.
- ADR 0020: exact weight and italic only. ADR 0021: scenes and resolvers stay on the scene thread. ADR 0030: one resolver per version, Roboto faces first, then `fonts.json` order.
- ADR 0040 covers the consumer session only. It sets no rule for this slice.

## What is already built

| Piece | Path | Reuse |
|---|---|---|
| Index paths and reader | `core/.../core/font/FontVersionsIndex.kt` | Caps the index at 1 MiB, checks labels, refuses repeats |
| Manifest reader | `core/.../core/font/FontBundleReader.kt` | Checks the 1 MiB cap, format 1, version label, order and entries |
| Safe file names | `core/.../core/font/FontEntry.kt` | A name is always built from family, weight and italic, so it cannot leave its folder |
| Font size cap | `FontBundleReader.requireFontFileSize` | 16 MiB |
| Fingerprint | `core/.../core/fingerprint/Fingerprint.kt` | SHA-256 |
| Packaging | `tooling/.../tooling/font/FontResourcesStep.kt`, wired by `gradle-plugin/.../ServerFontTasks.kt` | Writes the exact layout above |
| Held version admission | `producer/.../internal/admission/Admission.kt`, `internal/registry/Registration.kt` | Works with an injected set. Production never fills it. |
| Resolver helper | `loadedFontResolver(faces)` in `internal/font/RobotoFontResolver.kt` | For a later slice |

`FontBundleReader` does not compare the manifest's version with its folder. `SavedBundleCheck` does that in `tooling`, which `producer` cannot depend on. The producer must make that comparison itself.

## Current call path

1. `Producer(configure)` in `Producer.kt:43` checks Skiko.
2. `TextEngineRuntime.textLayout()` checks Java 21 or later, starts Layoutlib, and loads the four Roboto files through `EngineFonts.bundledRoboto`. The result, success or failure, is kept for the whole process.
3. `createProducer` in `Producer.kt:58` runs the builder and calls `ProducerBuilder.build()`.
4. `build()` creates `Registration` without font versions.

No producer main code reads a font bundle.

## First slice

### Boundaries

- `producer/internal/font` owns opening and validating packaged bundles. It must not know about sessions, admission, sync, locks or `tooling`.
- `core` stays the only definition of the format, paths, caps and fingerprint. It does not change.
- `producer-text-layoutlib`, `tooling`, `gradle-plugin` and `consumer` do not change.

### Files

| File | Change |
|---|---|
| `producer/.../internal/font/StartupFontBundles.kt` | New internal class with `fun check()` |
| `producer/.../internal/font/FontResources.kt` | New internal resource source, with its class loader version |
| `producer/.../producer/Producer.kt` | Run the check, add its seam to the existing internal overload, update `@throws IllegalStateException` |
| `producer/src/test/.../internal/font/StartupFontBundlesTest.kt` | New |
| `producer/src/test/.../producer/ProducerStartupTest.kt` | Startup and error scope cases |
| `docs/limitations.md` | The worker updates it under documentation rule 8. Open PR #453 also edits this file. |

`ProducerBuilder`, `Registration`, `Admission`, `ConsumerFonts`, `ScreenScene`, `TextReading`, `EngineFonts` and `Conversation` do not change.

### Interfaces, all internal

```kotlin
internal class StartupFontBundles(
    private val resources: FontResources = ClassLoaderFontResources(),
    private val isReadableFont: (ByteArray) -> Boolean = ::isReadableBySkia,
) {
    fun check()
}

internal interface FontResources {
    /** Every place [path] is found, in class path order. */
    fun locationsOf(path: String): List<FontResource>
}

internal interface FontResource {
    val location: String

    /** Opens the resource. The caller closes it. */
    fun open(): OpenedFontResource
}

internal interface OpenedFontResource : AutoCloseable {
    /** The size the source reports, or null when it does not know. */
    val reportedSizeBytes: Long?

    /** Reads at most [limit] bytes. */
    fun readAtMost(limit: Int): ByteArray
}
```

`ClassLoaderFontResources` takes a `ClassLoader` and uses `getResources`, so it can see two indexes. `StartupFontBundles` owns the limits and every check. Tests use a hand-written `FakeFontResources` where they must control sizes or count reads.

No source test stops main code in `internal/font` from importing `org.jetbrains.skia.FontMgr`. `InternalComposeUiApiSourceTest` and `TextEngineBoundaryTest` limit other names. It would be the first `org.jetbrains.skia` import in producer main code.

The internal `Producer(...)` overload gains `checkFontBundles: () -> Unit = StartupFontBundles()::check`. The public function uses the same default.

`check()` returns nothing on purpose. Returning manifests or bytes that no caller uses would be unused state. The next slice replaces it with a load that validates and keeps the bytes from one single read.

### Order of work

1. Skiko, Layoutlib and the builder run as today. Registration errors stay `IllegalArgumentException`.
2. Find `FontVersionsIndex.PATH`. With no index, there is nothing to check, and the producer starts with Roboto only.
3. Read the index through `FontVersionsIndex.read`.
4. For each version, in index order, read `<FOLDER>/<version>/fonts.json` through `FontBundleReader.read`, and require its version to equal the folder's version.
5. For each entry, in `fonts.json` order: open the exact named file, enforce the size cap, compare the fingerprint, then ask Skia to read it. Drop the bytes before the next file.
6. The first problem throws `IllegalStateException` and keeps the cause.

Error messages:

- A font file problem names the version, family and file.
- A `fonts.json` problem names the version and file, since no family is known yet.
- An index problem names the index path.

Catch only `IOException` and `FontBundleException`. Other exceptions and JVM errors pass through. Never skip a broken version and start with the rest.

### Size limits on a resource

`requireFontFileSize` expects a size from a file system, which a resource may not have. Inside the open stream's `use` block:

1. If the source reports a size (`URLConnection.contentLengthLong` for a class loader), check it before reading any byte.
2. Read at most the cap plus one byte, then check the real size. This covers an unknown or wrong size.

Use the same read for the index, `fonts.json` and font files. When the size is unknown, this reads up to the cap plus one byte before refusing. That is my reading of the contract's "before they are read", not a change to it.

### Skia check

`FontMgr.default.makeFromData` returns null for data it does not recognise, and its caller must close the typeface (read in the Skiko 0.150.2 source). Close both the `Data` and the `Typeface`. Compose's `Font(identity, data)` is not a check: it falls back to the default font with no error (probe P8, recorded on an older Compose version).

## Compose and Layoutlib in the first slice

They do different jobs, so "validated" needs care.

| Reader | Job | First slice |
|---|---|---|
| Skia | The readability check the contract names. Also what Compose uses to load the font. | Yes |
| Compose resolver | Holds the loaded fonts of one version for its sessions | No. Creating one is not validation. |
| Layoutlib | Measures server text today, through `EngineFonts` | No, but required before admission |

Reasons to leave Layoutlib out of this slice:

- `TextEngine.loadFont` allocates a direct buffer per file, and the interface has no unload. Nothing read here shows that a font loaded only for checking is released.
- The next slice has to load and keep those fonts anyway, so it can load each one once.
- The contract says a font file is "parsed only by the producer, with Skia". It is unclear whether that rules out Layoutlib, so the wording should be settled before a second parser reads bundle files.

The cost is a known gap: a file that Skia reads and Layoutlib refuses will pass this slice. It cannot cause a wrong layout, because no font version is admitted. The gap must close before the first version is.

## Why registration stays empty

Passing the checked versions to `Registration` is a small edit, and it would break the contract. `Admission` would accept the app, and then:

- `ConsumerFonts.family(name)` always throws.
- `TextReading` refuses every family except Roboto and checks faces only against Roboto.
- `EngineFonts` holds only Roboto, and `ScreenScene` always provides the Roboto resolver.
- `Conversation.sendScreen` never sets `Screen.fontVersion`.
- `Conversation` ignores `FontVersionChanged`.

`docs/limitations.md:15` already describes part of this mismatch. Refusing is safe and clear. Existing tests can keep using an injected `Registration`, so later slices can be built without making partial support reachable.

## Later slices

| Order | Slice | Depends on |
|---|---|---|
| 1 | Startup check (this design) | Nothing |
| 2 | Held fonts: one validated read, families with `sha256:` identity, `EngineFonts` per version, one resolver per version. Not wired into production. | 1, the Layoutlib wording, the resolver experiment |
| 3 | Session binding: families in `ConsumerFonts`, resolver and engine fonts per scene, reader names and exact faces, `Screen.fontVersion`. Tested with an injected `Registration`. | 2 |
| 4 | `FontVersionChanged`: switch on a held version, refuse on any other, keep remembered state. Shares work with T125 slice 11 part B. `LiveScreen.contextChanged()` already exists. | 3 |
| 5 | Turn it on: fill `Registration` from the same loaded set that sessions use | 4 |
| 6 | Public `fonts(version) { }` builder, in its own pull request | 2, owner approval. It must not ship before 5, or it would accept fonts nobody can use. |
| Separate | Consumer `ConsumerFonts` on `SsrScreen`, drawing by version, sending `FontVersionChanged` | Needs coordination with #453 and #459. Not assigned here. |

Slice 4 comes before slice 5 because rule 3e applies to every app the producer accepts with a font version.

## Compatibility

- Contract version 1 and all messages stay the same. Apps that send no font version are unaffected.
- Servers with no packaged bundle start as before.
- Servers with a valid bundle start more slowly, by an amount nobody has measured.
- Servers with a broken packaged bundle stop starting. FR-080 asks for this, but it is a visible change for the release notes.
- The producer still needs Java 21 or later at run time. The consumer stays on Java 17.

## Events and messages

The preflight lists this as unresolved. The code and `producer-api.md:77` settle it:

| Case | Server developer sees | App sees |
|---|---|---|
| Broken bundle at start | Exception from `Producer { }` | Nothing. No session exists. |
| App names a version that is not held | `ProducerEvent.Refused` | `Refused` with `FontVersionNotSupported` |
| Text uses a family or face that cannot be sent | `ProducerEvent.ScreenNotSendable` | `ScreenUnavailable` |
| Server code asks `family(name)` for a missing name | `ProducerEvent.ScreenStopped`, since composition throws | `ScreenUnavailable` |

`Conversation.reject` emits the event and sends the message for the last two. This slice adds neither.

## Lifecycle and memory

- The check runs on the caller's thread inside `Producer { }`. It opens no scene and no resolver, so ADR 0021 does not require the scene thread.
- It handles one font at a time. Live data is bounded by one file of at most 16 MiB, its temporary copies during the read, and Skia's native copy. Nothing is kept after the check.
- Total work has no useful bound. A 1 MiB `fonts.json` can list about 7,000 short entries (my arithmetic, about 150 bytes each), which at 16 MiB each is about 109 GiB for one version. ADR 0030 already notes that a version has no total cap. Bundles are reviewed and pinned, so this is an operations risk and not input from apps. Do not add a cap without an owner decision.
- Each `Producer { }` call checks again. The result is not kept for the process, because a process may create producers with different resources in tests.
- Memory becomes a real question in slice 2, where bytes, engine fonts and resolvers stay for the life of the process.

## Acceptance, tests first

For real files, use `@TempDir` and a `ClassLoaderFontResources` over a `URLClassLoader` with a null parent, as `LayoutlibRuntimeLookupTest` does. Use the bundled Roboto files and the Open Sans test dependency as real fonts. Write fixtures with `FontBundleWriter` and `FontVersionsIndex`, so no test repeats the format. Do not put an index in the shared test resources, or every producer test will read it.

Each test must fail first, and then fail again under its own break and no other change.

| # | Given, when, then | Break |
|---|---|---|
| 1 | No index, when checked, then it succeeds | Require an index |
| 2 | Two valid versions with the same family and file name and different fonts, when checked, then it succeeds | Read every font from the first version's folder |
| 3 | Same two versions, where only 2 is damaged, when checked, then it fails naming 2, the family and the file | Check only the first version |
| 4 | Folder `1` holds a valid `fonts.json` for version `2`, when checked, then it fails naming version 1 | Remove the version comparison |
| 5 | A real font replaced by another real font, when checked, then it fails | Remove the fingerprint check. Skia still accepts the file. |
| 6 | Bytes that are not a font, with the right fingerprint, when checked, then it fails | Replace the Skia check with Compose `Font(...)` |
| 7 | A listed font is missing, when checked, then it fails naming version, family and file | Skip missing files |
| 8 | The index names a version with no folder, when checked, then it fails naming the version | Skip missing versions |
| 9 | `fonts.json` has an unknown format, when checked, then it fails naming the version | Let the `core` error through without the version |
| 10 | A font that reports a size over 16 MiB, when checked, then no byte of it is read | Remove the size check before the read |
| 11 | A font of unknown size that never ends, when checked, then at most the cap plus one byte is asked for | Ask for more than that |
| 12 | A font of exactly 16 MiB, with a stub that accepts it, when checked, then it succeeds | Change the limit to "less than" |
| 13 | `isReadableFont` throws an `AssertionError`, when checked, then that same error escapes | Catch `Throwable` in `check()` |

Tests 10 to 12 use `FakeFontResources`, which sets the reported size and records how many bytes were asked for. `core` already tests format, names and order, so do not repeat those here.

Startup and error scope, in `ProducerStartupTest` and the session tests:

| # | Given, when, then | Break |
|---|---|---|
| 14 | A broken bundle, when creating a producer, then `IllegalStateException` escapes with its cause | Do not call the check |
| 15 | One producer failed on a broken bundle, when another is created with valid resources and the same text engine, then it starts | Run the check inside `TextEngineRuntime`, which keeps its first failure |
| 16 | A valid packaged version, when an app names it, then it is refused with `FontVersionNotSupported`, and an app with no font version is accepted | Pass the checked versions to `Registration` |

Test 16 guards a temporary state. Slice 5 replaces its first half. The worker should say so in the pull request, not in a code comment.

Gates for the worker: `./gradlew build` and `./gradlew check --configuration-cache`. Check at least one real file from a jar, since servers usually ship jars and a folder behaves differently.

## Owner choices

Needed before slice 1:

1. Approve this split and its new startup failure. Recommendation: yes.
2. Decide what happens when two `font-versions.json` files are on one classpath. A plain lookup silently uses one and hides the other's versions. Recommendation: fail at start and name both locations. No contract covers this case. If approved, add one test whose break is using only the first location.
3. Confirm which class loader to read from. Recommendation: the producer library's own, as `RobotoFace` and the Layoutlib runtime lookup do. The limit is a container that loads the library in a parent loader: it would not see the app's resources and would look as if no bundle exists.

Needed before later slices:

4. Settle the "parsed only with Skia" sentence, since Layoutlib has to parse the same files (slice 2).
5. Decide when a resolver is created, after the experiment below (slice 2).
6. Approve the public builder (slice 6). The documented call leaves open: whether the same version may come from both the build and the builder, what "file" an error names when only bytes were given, whether the bytes are copied, and whether errors appear inside the call or when the producer is built.

## Resolver timing: producer start or first use

This is separate from startup validation, which happens either way. R20 "Fonts" point 4 can be read as building everything at start, while ADR 0030 leaves the timing to T128 and leans towards first use. Follow ADR 0030.

Evidence needed, all missing today:

- How long creating one version's resolver holds the scene thread, since every screen waits for it.
- Heap and native memory kept per version, including its own copy of the four Roboto faces.
- The delay seen by the first session of a version.
- Producer start time with several versions.

First use also keeps validated bytes in memory, or reads them again and must check them again. Producer start has its own problem: resolvers belong to the scene thread, `Producer { }` is not a suspend function, and project rules forbid `runBlocking`.

### Smallest experiment

A throwaway producer test on an otherwise idle Linux x64 machine:

1. Use two bundles: four Open Sans or Roboto sized faces, and several large faces near 16 MiB.
2. Time `loadedFontResolver(faces)` on the scene thread, in a fresh process for each run.
3. Record heap and native memory before, after, and after a collection.
4. Load the same files with `TextEngine.loadFont`, drop the results, collect, and record whether native memory returns. This also answers whether a check-only Layoutlib load is safe.

Choose first use if the hold is acceptable next to opening a screen, which ADR 0021 records as 20 to 22 ms for a 50-row screen on a loaded machine. Otherwise choose producer start. The owner should set the limit before the run. Slice 1 does not wait for this.

ADR 0030's Linux fallback tests (R20 invariant 8) stay with the resolver slice. macOS cannot show that problem.

## Rejected

- Filling `Registration` in this slice: it accepts apps the producer cannot serve.
- Putting the public builder first: it accepts fonts that cannot be used, and it needs API approval.
- Building a resolver as the check: Compose accepts bad bytes silently, and it fixes the timing choice too early.
- Logging a broken bundle and starting anyway: FR-080 forbids it.
- Moving `SavedBundleCheck` into `core`: the shared rules are already there. What is left is file and link handling for the build, plus one version comparison.

## What stays open in T128

Everything except the startup check for packaged bundles: by-hand bundles, Layoutlib loading, resolvers, named families, exact faces for bundle families, admission in production, `Screen.fontVersion`, `FontVersionChanged`, the Linux fallback tests, load time and memory, and the whole consumer side. `NotSendableReason.UnavailableFontFace` also still lacks the family, weight and italic that R20 asks for. Do not tick T128 or close #385 after this slice.

## Spec check

Scoped to producer startup fonts, with `speckit-analyze` used as a reading guide. It was not a full run over every requirement, and the prerequisite script was not run.

| Severity | Finding |
|---|---|
| High | `font-bundle.md` and R20 say fonts are parsed only with Skia, which is ambiguous now. The producer measures with Layoutlib, and R20's L2b-3 section plans engine fonts per version. |
| Medium | R20 "Fonts" point 4 and ADR 0030 can be read differently on resolver timing. |
| Medium | No contract covers two indexes on one classpath, or the class loader. |
| Medium | A font bundle has no total size cap. |
| Low | `font-bundle.md` names `ScreenUnavailable` in one rule and `ScreenNotSendable` in another. Both happen. |
| Low | ADR 0021 is still marked "Proposed", while later accepted ADRs build on it. |

No conflict with the constitution was found for slice 1.

## Not measured or proven

- Startup time, memory and resolver cost. No test, build or probe was run.
- Whether Skia and Layoutlib agree on which files they accept.
- Whether `FontMgr.default` is safe when two producers start at once on different threads.
- Whether a font dropped after `TextEngine.loadFont` frees its native memory.
- P8, P11 and P48 are earlier recorded results. They were not repeated.

## Evidence

- Preflight: `.crew/385-font-preflight.md`
- Spec: `specs/001-consumer-catalog-bridge/` (`spec.md`, `tasks.md:135`, `research.md` R20 "Fonts", "Waking and fonts for live sessions", "L2b-3" and R22, `data-model.md`, and the contracts above)
- Decisions: `docs/adr/` 0017, 0020, 0021, 0030, 0040
- Code: the paths named in each section

Skills for the slice 1 worker: `superpowers:test-driven-development`, `rafaeltonholo-skills:design-behavior-tests`, `rafaeltonholo-skills:write-clean-code`, `build-and-verify`, and `superpowers:verification-before-completion`.

## What slowed this down

- The Kotlin API design and grounded-writing skills named in the brief are not in the installed list.
- The preflight calls the builder shape and the event question open. `producer-api.md`, which it does not cite, answers both.
- `research.md` is over 4,600 lines, and its font rules are spread over five sections.
