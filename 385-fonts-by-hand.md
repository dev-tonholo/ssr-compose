Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, slice 8: the `fonts` block of `Producer { }`)

# Goal and why

The producer loads the font bundles that the build packed into the server's resources, and serves each session the bundle its app named. A server that has its font files elsewhere cannot give them yet. `contracts/producer-api.md` promises a block for it:

```kotlin
Producer {
    fonts(version = "1") {
        family(name = "brand") {
            font(bytes = interRegular, weight = 400)
        }
    }
}
```

After this delivery an app that names such a version is accepted and its text is measured with those fonts, the same as with a packaged version.

# Size

Medium, one branch that becomes one pull request, about 500 changed lines with tests. If it goes past 1,000 lines, stop at a commit that builds alone and report what is left.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for what a producer owns and for the public API rules.

# Base and branch

`crew/385-fonts-by-hand`, made from `47d3d884` on branch `crew/385-fonts-stack`. That base is `main`, then the open pull request about the size of an open screen, then the font slices 4, 9, 5, 6, 7 and 10.

# Read first

`git show origin/crew/cloud-briefs:385/design.md`: "Slice 8: the public builder", "Decision 5: the public builder" and "Memory per held version". It is older than your base. Where this brief and the design differ, this brief wins.

Then, in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`: `Producer.kt`, `ProducerBuilder.kt`, `CatalogScope`, and `internal/font/HeldFontsLoader.kt`, `HeldFonts.kt`, `PackagedFonts.kt`. In `core`: `FontBundleManifest`, `FontEntry`, `FontBundleReader`.

# What to build

```kotlin
public fun fonts(version: String, families: FontsScope.() -> Unit)   // member of ProducerBuilder

@ProducerDsl
public class FontsScope internal constructor() {
    public fun family(name: String, fonts: FontFamilyScope.() -> Unit)
}

@ProducerDsl
public class FontFamilyScope internal constructor() {
    public fun font(bytes: ByteArray, weight: Int, italic: Boolean = false)
}
```

- The rules about names, weights and repeats stay in `core`. Build the entries with `FontEntry` and the manifest with `FontBundleManifest.sortedOf`, and write no second copy of a rule. A wrong version, family name or weight, and a repeated version, family or face, fail with `IllegalArgumentException` inside the call, as `catalog` does. A repeated `family` call with one name fails too, also when the faces differ.
- A `fonts` block with no family, and a family with no font, fail in the call as well.
- `font` copies the bytes in the call.
- The files get the same checks as packaged ones: size cap, static font, readable by Skia, loaded into the engine once per distinct file. Share the code with `HeldFontsLoader`. Do not write a second loader. The fingerprint is computed here, so there is nothing to compare it with.
- A file that fails a check makes `Producer { }` fail with `IllegalStateException`. The message names the version, the family and the face as `brand/400-normal`, with no extension and no path. The packaged message ends with "Run ssrFontResources again and rebuild the server." That advice is wrong for a file given by hand, so do not show it there.
- A version that is given by hand and is also packaged fails when the producer is created, with `IllegalArgumentException` that names the version.
- Packaged fonts are shared by all producers of the process. Fonts by hand belong to the one producer that got them: another producer of the process must neither accept their version nor measure with them. A file that is also packaged or built in is not loaded into the engine a second time.
- A producer without a `fonts` block does exactly what it does today, with the same shared objects.
- An invalid configuration still fails before anything is loaded into the engine, where the order today allows it.
- Look at which types are public in `producer` and how that is guarded, for example `PublicSignatureMarkerTest` in `contract-tests`, and at the explicit API mode. The three names above are all that becomes public.

# Tests

| # | Test | Break |
|---|---|---|
| 1 | given fonts by hand, when an app names that version, then it is accepted and its text is measured with them | Do not pass them to the loader |
| 2 | given a repeated version, a repeated family, a repeated face, when configured, then the call fails with `IllegalArgumentException` (one test each) | Keep the last one |
| 3 | given a version that is also packaged, when the producer is created, then it fails naming the version | Let one win |
| 4 | given bytes changed after the call, when the producer is created, then it measures with the bytes as they were given | Do not copy |
| 5 | given bytes that are not a font, when the producer is created, then it fails naming the version, the family and `400-normal`, and says nothing of `ssrFontResources` | Use the packaged message |
| 6 | given two producers, when only one has fonts by hand, then the other refuses their version | Put them in the shared fonts |
| 7 | given a file that is packaged and given by hand under another version, when both are loaded, then the engine loads it once | Load it again |
| 8 | given fonts by hand and packaged ones, when an app changes from one version to the other, then the screen names the new one | Accept only one kind |

"Measured with" must fail when Roboto is used in its place: use a font with other widths, as `PackagedFontAdmissionTest` does. Use the fake engine or the test text engine that the neighbours use, and add no Gradle test task.

# Documents

- `contracts/producer-api.md`: the bullet about the font bundles says "Not built yet (T128): the `fonts` block, and the app library sending its font version." The app side is built in your base, so both halves go. Say what is true after this delivery, in few words.
- `docs/limitations.md`, "Packaged font bundles": it says that all producers of a process share the copies. Add that fonts by hand belong to one producer, are kept in memory on the heap and in the engine, and are loaded again by each `Producer { }` that gets them.
- `specs/001-consumer-catalog-bridge/tasks.md`, T128: its last sentence says what is still open. After this, nothing in the code of T128 is open. A check on a phone with a real bundle is. Leave the box unchecked.
- `data-model.md`, "The font versions the producer holds": "Giving them by hand is not built yet (T128)".
- `contracts/font-bundle.md`, and then a search for "by hand" and "T128" in `docs/` and `specs/`. Leave the design files as they are, they are history.
- The KDoc of `Producer { }`, `ProducerBuilder.fonts` and the two scopes: what it is for, what the caller gives, what it throws. No more.

# Proof

Each new test is red first, and red again under its own break.

# Commands

- `./gradlew :producer:test --tests '*Font*' --tests '*ProducerBuilder*' --tests '*ProducerStartup*'` while you work
- `./gradlew :producer:check :contract-tests:check` on each code commit
- The full check of the common rules, once, on the last code commit

# Out of scope

Reading fonts from a file or a folder, a cap on the number or the total size of versions, a change of fonts after the start, `consumer`, `core`, `tooling`, `gradle-plugin`, the sample server, memory measurements.

# When stuck

If sharing the loader needs more than small changes in `HeldFontsLoader`, stop after the first commit that builds, describe the shape you would choose, and go on with the one that changes less.
