# Join of the #49 and #50 deliveries

Result: done. Four chained branches are on origin, with the findings fixed.

## Heads

| Order | Branch | Head | Lines against the one before |
|---|---|---|---|
| 1 | `crew/catalog-chain-1-part` | 0b32122d28ed3e7abd6d7128ba06b380a9633528 | +765 -6 |
| 2 | `crew/catalog-chain-2-check` | 03c64bc796ec738ef4c31fcc15afe54397b557ba | +434 -37 |
| 3 | `crew/catalog-chain-3-sync` | bb26e30138b944701a2f8d3176a8b77c547548c9 | +941 -124 |
| 4 | `crew/catalog-chain-4-verify` | 0c60b932a5f220377634f74c4984eaa5c43f4048 | +454 -43 |

The last code commit is the head of branch 4. The four `feat/` branches were not touched.

## What was done

- Branch 1: findings 1 to 5, folded into the commits of the part step, the bundle step and the docs.
- Branch 2: renamed `SavedBundleKind` to `SavedBundleSteps`. Added the dump version test and fixed the KDoc nit. New commit `fix(tooling): tell a bundle that was never built from a changed one`.
- Branch 3: joined the step names. New commit `fix(tooling): keep the passwords and tokens of an address out of messages`.
- Branch 4: kept `readManifest` of delivery 3. Moved `LinkSafeFiles` and its test to `saved`. New commit `docs(spec): record which catalog steps are built`.

Choices that differ a little from the brief:

- The two sentences for a clash between parts are in `catalog-model` (`CrossPartValidation.kt`), where the messages are built. The bundle step cannot tell the two clashes apart without reading the message text. So the catalog reader shows them too.
- The catalog test for "never built" is in the commit that adds `CatalogCheck`, not in the fix commit, because the step does not exist there yet. The fix commit has the font test.
- The secrets fix is its own commit. The fonts already printed the address before these branches.

## The late review

`crew/report-50-catalog-sync-review` was missing, then unfinished, then finished during this run (verdict CHANGES REQUESTED).

- Medium 1, secrets in messages: fixed. User info is removed, the query and fragment show as `***`, and the `URISyntaxException` cause is no longer kept. A location with no `://` is shown as written.
- Minor 2, two syncs at once share a staging folder: not fixed. A staging name for each run also needs a unique backup name and a rule for folders a killed build leaves in `ssr/`, and the fonts share the class. It is more than a few lines of decisions. Open question 1.
- Nits 3 and 4: not required.

## tasks.md

Only T035 is ticked. Sentences that are not true or not tested:

- T033: "no output holds an absolute path or a timestamp" has no full test. Only the bundle is compared across input folders.
- T034 and T046: "Every fetched manifest and part is read through the stream overload of `CatalogBundleReader`". The first read of a fetched manifest uses `readManifest` on bytes. The size cap applies while it is fetched.
- T045: the set of source files is not made yet (T047), and the incremental compile point of #152 is open.

## Commands

Gradle ran with `LANG` and `LC_ALL` as `C.UTF-8` and an init script outside the repository that uses the Google mirror of Maven Central, also in the two TestKit homes. The first two runs without a working mirror exited 1 (a plugin did not resolve, then HTTP 429).

| Command | Where | Exit |
|---|---|---|
| `./gradlew :tooling:test :tooling:detekt :catalog-model:test :catalog-model:detekt` | each new commit of the chain, alone | 0 |
| `./gradlew :gradle-plugin:test :gradle-plugin:detekt` | `refactor(gradle-plugin): take the sync task name from tooling` | 0 |
| `./gradlew :gradle-plugin:functionalTest --tests '*SyncHookTest'` | heads of branch 3 and branch 4 | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | head of branch 4 | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (runs as root) |
| `python3 .ai/scripts/check-links.py` | head of branch 4 | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | head of branch 4 | 0 |

Many of the runs on single commits took a few seconds, because Gradle reused results for unchanged inputs.

## Red output of each new test

Each was run without the code it protects and failed on the assertion named.

| Test | Break | Failure |
|---|---|---|
| `CatalogPartTest` stray file and folder | no filter on the folder | `StepException` caused by `CatalogFileException`, `CatalogPartTest.kt:44` |
| `CatalogPartTest` one name twice | old message | `AssertionFailedError`, `CatalogPartTest.kt:192`, "is twice in" |
| `CatalogBundleTest` same component | no new sentence | `AssertionFailedError`, `CatalogBundleTest.kt:71` |
| `CatalogBundleTest` choice list | no new sentence | `AssertionFailedError`, `CatalogBundleTest.kt:88` |
| `CrossPartValidationTest`, both clash tests | no new sentence | `AssertionFailedError`, lines 30 and 56 |
| `CatalogBundleTest` either order | part files not sorted | `AssertionFailedError`, `CatalogBundleTest.kt:102`, messages differ |
| `FontCheckDumpTest` no manifest | no built check | `AssertionFailedError`, `FontCheckDumpTest.kt:65`, expected message |
| `CatalogCheckTest` no manifest | built check removed | `AssertionFailedError`, `CatalogCheckTest.kt:118`, expected message |
| `CatalogDumpTest` bad version | dump takes the version unparsed | `AssertionFailedError`, `CatalogDumpTest.kt:92` |
| `CatalogSyncTest` secrets | `withoutSecrets` returns the location | `AssertionFailedError`, `CatalogSyncTest.kt:293`, a secret is shown |
| `LocationFetcherTest` secrets | `withoutSecrets` returns the location | `AssertionFailedError`, `LocationFetcherTest.kt:156`, a secret is in the trace |

## Skipped and noticed

- Device checks were skipped. There is no device.
- `ssr/catalogs.lock` and `ssr/fonts.lock` store the address as declared, so a token in it is committed. Not changed.
- The message prefix written twice for an invalid manifest and the twice declared version were left, as the brief says.

## Open questions

1. Should the staging folder get a name for each run, or should T047 hold one lock around the step? Choice taken: left as it is.
2. Are the clash sentences right in `catalog-model`, where the reader shows them too? Choice taken: yes.
3. Should the lock file drop the secrets of an address? Choice taken: no, the contract asks for the location there.

## Range-diffs

### Branch 1: `git range-diff fb75ea90..52d52a5f fb75ea90..0b32122`

````text
1:  f82c7e6 = 1:  f82c7e6 feat(catalog-model): read and write one part file
2:  b3f2b43 ! 2:  0a04f0d feat(tooling): merge the fragments of a module into its part
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogPartStep.kt (new)
     +
     +/** `ssrCatalogPart`: merges the fragments of one compilation of a module into the module's part. */
     +public object CatalogPartStep {
    ++    private const val FRAGMENT_SUFFIX = ".fragment.json"
    ++
     +    /**
     +     * Writes `<partName>.part.json` into [outputFolder], emptied first. A module with no marked composable gets no
     +     * file. The bytes depend only on the fragments that are kept and on [partName].
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogPartStep.kt (new)
     +            message = "The fragments folder is missing or cannot be read at $folder. " +
     +                "Compile the module again in full, so the compiler plugin writes its fragments",
     +        )
    -+        return files.sortedBy { it.name }
    ++        return files.filter { it.isFile && it.name.endsWith(FRAGMENT_SUFFIX) }.sortedBy { it.name }
     +    }
     +
     +    private fun readFragment(file: File): CatalogFragment {
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogPartStep.kt (new)
     +
     +    private fun add(component: ComponentDescriptor, source: String) {
     +        val first = components.putIfAbsent(component.name, Declared(value = component, source = source)) ?: return
    -+        throw StepException(
    -+            message = "The component ${component.name} is in ${first.source} and in $source. " +
    -+                "Give one of them another name",
    -+        )
    ++        val places = if (first.source == source) "twice in $source" else "in ${first.source} and in $source"
    ++        throw StepException(message = "The component ${component.name} is $places. Give one of them another name")
     +    }
     +
     +    private fun add(choice: ChoiceList, source: String) {
    @@ tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogPartTest.kt (new)
     +        assertContains(charSequence = message, other = "broken.fragment.json")
     +    }
     +
    ++    @Test
    ++    fun `given a stray file and folder beside a fragment, when the part is made, then they change nothing`() {
    ++        // Arrange
    ++        write(fragmentOf(source = BANNER, "Banner"))
    ++        run()
    ++        val alone = partFile.readBytes().toList()
    ++        fragments.resolve(".DS_Store").writeText("Bud1")
    ++        fragments.resolve("folder.fragment.json").mkdirs()
    ++
    ++        // Act
    ++        run()
    ++
    ++        // Assert
    ++        assertEquals(expected = alone, actual = partFile.readBytes().toList())
    ++    }
    ++
    ++    @Test
    ++    fun `given one name twice in one source file, when the part is made, then it says twice in that file`() {
    ++        // Arrange
    ++        write(fragmentOf(source = CARD, "Card", "Card"))
    ++
    ++        // Act
    ++        val message = failureMessage()
    ++
    ++        // Assert
    ++        assertContains(charSequence = message, other = "The component Card is twice in $CARD")
    ++    }
    ++
     +    private companion object {
     +        const val BANNER = "app/home/Banner.kt"
     +        const val CARD = "app/home/Card.kt"
3:  729f5bd = 3:  2a5ea9b feat(tooling): name a part after its module path
4:  6c583ca ! 4:  0c381ba feat(tooling): bundle the parts of an app with a manifest
    @@ Metadata
      ## Commit message ##
         feat(tooling): bundle the parts of an app with a manifest
     
    + ## catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/validation/CrossPartValidation.kt ##
    +@@ catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/validation/CrossPartValidation.kt: internal fun requireUniqueComponentNames(parts: List<CatalogPart>) {
    +             val owner = owners.putIfAbsent(component.name, part.name)
    +             require(owner == null) {
    +                 "The component ${component.name.cutForMessage()} is in the part ${owner?.value} " +
    +-                    "and in the part ${part.name.value}"
    ++                    "and in the part ${part.name.value}. Give one of them another name in one of the two modules."
    +             }
    +         }
    +     }
    +@@ catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/validation/CrossPartValidation.kt: internal fun requireSameChoiceLists(parts: List<CatalogPart>) {
    +             val first = firsts.putIfAbsent(choice.name, part.name to choice)
    +             require(first == null || first.second == choice) {
    +                 "The choice list ${choice.name.cutForMessage()} differs between the part ${first?.first?.value} " +
    +-                    "and the part ${part.name.value}"
    ++                    "and the part ${part.name.value}. " +
    ++                    "Give one of the two enums another name, or give both the same entries."
    +             }
    +         }
    +     }
    +
    + ## catalog-model/src/test/kotlin/dev/tonholo/ssrcompose/catalog/validation/CrossPartValidationTest.kt ##
    +@@ catalog-model/src/test/kotlin/dev/tonholo/ssrcompose/catalog/validation/CrossPartValidationTest.kt: import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
    + import dev.tonholo.ssrcompose.catalog.model.PartName
    + import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
    + import kotlin.test.Test
    ++import kotlin.test.assertContains
    + import kotlin.test.assertEquals
    + import kotlin.test.assertFailsWith
    + import kotlin.test.assertTrue
    +@@ catalog-model/src/test/kotlin/dev/tonholo/ssrcompose/catalog/validation/CrossPartValidationTest.kt: class CrossPartValidationTest {
    +         // Assert
    +         val message = assertFailsWith<IllegalArgumentException> { create() }.message.orEmpty()
    +         assertTrue(actual = message.contains(other = "app") && message.contains(other = "home"), message = message)
    ++        assertContains(charSequence = message, other = "Give one of them another name in one of the two modules.")
    +     }
    + 
    +     @Test
    +@@ catalog-model/src/test/kotlin/dev/tonholo/ssrcompose/catalog/validation/CrossPartValidationTest.kt: class CrossPartValidationTest {
    +         // Assert
    +         val named = messages.filter { it.orEmpty().contains(other = "app") && it.orEmpty().contains(other = "home") }
    +         assertEquals(expected = differing.size, actual = named.size, message = messages.toString())
    ++        val advice = "Give one of the two enums another name, or give both the same entries."
    ++        messages.forEach { assertContains(charSequence = it.orEmpty(), other = advice) }
    +     }
    + 
    +     @Test
    +
      ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogBundleStep.kt (new) ##
     @@
     +package dev.tonholo.ssrcompose.tooling
    @@ tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogBundleTest.kt (new
     +import dev.tonholo.ssrcompose.catalog.model.Catalog
     +import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
     +import dev.tonholo.ssrcompose.catalog.model.CatalogPart
    ++import dev.tonholo.ssrcompose.catalog.model.ChoiceList
     +import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
     +import dev.tonholo.ssrcompose.catalog.model.PartName
     +import dev.tonholo.ssrcompose.catalog.testing.ParameterPalette
    @@ tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogBundleTest.kt (new
     +        // Assert
     +        assertContains(charSequence = message, other = "part app")
     +        assertContains(charSequence = message, other = "part payment")
    ++        assertContains(charSequence = message, other = "Give one of them another name in one of the two modules.")
    ++    }
    ++
    ++    @Test
    ++    fun `given two parts with a choice list that differs, when the bundle is made, then it says what to do`() {
    ++        // Arrange
    ++        val app = partOf(name = "app", component = "Banner")
    ++            .copy(choices = listOf(ChoiceList(name = "Style", entries = listOf("Plain"))))
    ++        val payment = partOf(name = "payment", component = "Card")
    ++            .copy(choices = listOf(ChoiceList(name = "Style", entries = listOf("Bold"))))
    ++        val files = listOf(saved(part = app), saved(part = payment))
    ++
    ++        // Act
    ++        val message = failureMessage(partFiles = files)
    ++
    ++        // Assert
    ++        val advice = "Give one of the two enums another name, or give both the same entries."
    ++        assertContains(charSequence = message, other = advice)
    ++    }
    ++
    ++    @Test
    ++    fun `given two clashing parts, when the files come in either order, then the message is the same`() {
    ++        // Arrange
    ++        val app = saved(part = partOf(name = "app", component = "Banner"))
    ++        val payment = saved(part = partOf(name = "payment", component = "Banner"))
    ++
    ++        // Act
    ++        val first = failureMessage(partFiles = listOf(app, payment))
    ++        val second = failureMessage(partFiles = listOf(payment, app))
    ++
    ++        // Assert
    ++        assertEquals(expected = first, actual = second)
     +    }
     +
     +    @Test
5:  52d52a5 ! 5:  0b32122 docs(spec): record what the part and bundle steps settle
    @@ specs/001-consumer-catalog-bridge/tasks.md: A server-only screen is the first de
      
      - [X] T044 [US2] Complete the consumer checker and the fragment writer for value, choice and list parameters in `<compiler>/consumer/ConsumerComposableChecker.kt`, `ParameterKindMapper.kt`, `ConsumerErrors.kt` and `FragmentWriter.kt`. T027 wrote the text-only version of these files and listed what it leaves out in research.md R4 and R8c.
     -- [ ] T045 [P] [US2] Implement the part, the bundle, the check and the dump in `<tooling>/CatalogPartStep.kt`, `CatalogBundleStep.kt`, `PartNames.kt`, `CatalogCheck.kt` and `CatalogDump.kt`. The part step also needs the module's source files, or one more compiler plugin option, to tell that a source file is gone (#152, research.md R4).
    -+- [ ] T045 [P] [US2] Implement the part, the bundle, the check and the dump in `<tooling>/CatalogPartStep.kt`, `CatalogBundleStep.kt`, `PartNames.kt`, `CatalogCheck.kt` and `CatalogDump.kt`. The part step also needs the module's source files, or one more compiler plugin option, to tell that a source file is gone (#152, research.md R4). Built: `CatalogPartStep.kt`, `CatalogBundleStep.kt` and `PartNames.kt`. Still open: `CatalogCheck.kt`, `CatalogDump.kt`, and making the set of source files that the part step takes (T047).
    ++- [ ] T045 [P] [US2] Implement the part, the bundle, the check and the dump in `<tooling>/CatalogPartStep.kt`, `CatalogBundleStep.kt`, `PartNames.kt`, `CatalogCheck.kt` and `CatalogDump.kt`. The part step also needs the module's source files, or one more compiler plugin option, to tell that a source file is gone (#152, research.md R4). Built: `CatalogPartStep.kt`, `CatalogBundleStep.kt` and `PartNames.kt`. Still open: `CatalogCheck.kt`, `CatalogDump.kt`, and making the set of source files that the part step takes (T047). Also open: an incremental compile of an `expect` file can remove the fragment of its `actual` file, and the part step cannot bring it back (research.md R4, #152).
      - [ ] T046 [P] [US2] Implement the sync, the lock file and the verify step in `<tooling>/CatalogSync.kt`, `CatalogLock.kt` and `CatalogVerify.kt`, with the reader and the size cap from `catalog-model`. Every fetched manifest and part is read through the stream overload of `CatalogBundleReader`, so the size cap applies before a file is read in full.
      - [X] T117 [US2] Implement the catalog index in `<catalog>/index/CatalogIndexWriter.kt` and `<catalog>/index/CatalogIndexReader.kt`, in the binary format recorded in research.md R16, and the index step in `<tooling>/CatalogIndexStep.kt`. The second pull request of T031a delivers this task (depends on T016 and on the format choice in research.md R16, not on T031a being ticked).
      - [ ] T047 [US2] Register `ssrCatalogPart`, `ssrCatalogBundle`, `ssrCatalogCheck`, `ssrCatalogDump`, `ssrCatalogSync`, `ssrCatalogIndex` and `ssrCatalogVerify` in `<gradle>/tasks/`, one file per task, with `ssrCatalogCheck` and `ssrCatalogVerify` part of `check`, per variant as research.md R8c says (depends on T045, T046, T117). Replace the stand-in `ssrCatalogSync` task in `<gradle>/SyncHook.kt` with the real task in `<gradle>/tasks/`, keep or revisit the `idea-ext` `afterSync` wiring per `research.md` R6 (known limit: reaching `rootProject` from a subproject is forbidden under Gradle's Isolated Projects mode), and update `SyncHookTest.kt`. `ssrCatalogPart`, `ssrCatalogBundle` and `ssrCatalogIndex` are cacheable, track their inputs by relative path, and write no absolute path or timestamp. It also registers the fragments folder as an output of the compile task, so an up-to-date or cached compile still has its fragments (#151, research.md R4). The build also writes each variant's catalog version into a small generated resource that `<consumer>/internal/CatalogVersionLoader.kt` reads. It also turns on the compiler plugin's `mode=check`, which registers only the check of bridge calls and creates no bridge, in every module that depends on a module that creates a bridge and creates no bridge itself; a module that creates bridges keeps `mode=producer`, which already runs the check, so a call or reference to a bridge that cannot be placed is a compile error there too (research.md R8b). Each server module now creates the bridges it names, and created bridge functions are internal to that module (research.md R9 and R16), so `mode=check` is no longer needed for created bridges (research.md R16). This task decides whether to remove it. It also registers the font bundle steps `ssrFontBundle`, `ssrFontCheck`, `ssrFontDump`, `ssrFontSync`, `ssrFontVerify` and `ssrFontResources` and `ssr/fonts.lock` (contracts/build-tooling.md, T128), and, for each Android variant, `ssrFontVersion<Variant>`, which writes the app's font version into a generated resource as it does the catalog version. Built: `ssrCatalogIndex`, `SyncHook.kt` and all font tasks (`ssrFontBundle`, `ssrFontCheck`, `ssrFontDump`, `ssrFontSync`, `ssrFontVerify`, `ssrFontResources`, `ssrFontVersion<Variant>`). Still open: `ssrCatalogPart`, `ssrCatalogBundle`, `ssrCatalogCheck`, `ssrCatalogDump`, real `ssrCatalogSync`, `ssrCatalogVerify`, `CatalogVersionLoader` resource generation and `mode=check` removal.
````

### Branch 2: `git range-diff fb75ea90..413ce8c9 0b32122..03c64bc`

````text
1:  d338aca ! 1:  a8244c8 refactor(tooling): share the check and the dump of a saved bundle
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/font/SavedFontBundles.kt
     +package dev.tonholo.ssrcompose.tooling.font
     +
     +import dev.tonholo.ssrcompose.core.font.FontBundleManifest
    -+import dev.tonholo.ssrcompose.tooling.saved.SavedBundleKind
    ++import dev.tonholo.ssrcompose.tooling.saved.SavedBundleSteps
     +
    -+internal val savedFontBundles = SavedBundleKind(
    ++internal val savedFontBundles = SavedBundleSteps(
     +    noun = "font",
     +    changedThing = "font",
     +    manifestFile = FontBundleManifest.FILE_NAME,
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/font/SavedFontBundles.kt
     +    dumpStep = FontStepNames.DUMP,
     +)
     
    - ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/saved/SavedBundleKind.kt (new) ##
    + ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/saved/SavedBundleSteps.kt (new) ##
     @@
     +package dev.tonholo.ssrcompose.tooling.saved
     +
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/saved/SavedBundleKind.kt
     +/**
     + * A kind of bundle that is saved in one folder per version, with the names its check and dump steps use.
     + *
    -+ * The `version` of [check] and [dump] is already validated, so it is safe to name a folder.
    ++ * The `version` of [check] and [dump] must already be validated.
     + */
    -+internal class SavedBundleKind(
    ++internal class SavedBundleSteps(
     +    private val noun: String,
     +    private val changedThing: String,
     +    private val manifestFile: String,
-:  ------- > 2:  dd130c3 fix(tooling): tell a bundle that was never built from a changed one
2:  b9b1c9e ! 3:  6870b05 feat(tooling): check a catalog bundle against the saved one
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogCheck.kt (new)
     +public object CatalogCheck {
     +    /**
     +     * @param savedRoot the folder of the saved bundles, `ssr/catalogs`, which holds one folder per version.
    -+     * @throws StepException when [version] is not a valid catalog version, when no bundle is saved for it, or when
    -+     * any file differs, naming each one.
    ++     * @throws StepException when [version] is not a valid catalog version, when no bundle is saved for it, when
    ++     * [bundleFolder] holds no `manifest.json`, or when any file differs, naming each one.
     +     */
     +    public fun run(bundleFolder: File, savedRoot: File, version: String) {
     +        savedCatalogBundles.check(
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogStepNames.kt (new)
     +public object CatalogStepNames {
     +    public const val BUNDLE: String = "ssrCatalogBundle"
     +    public const val DUMP: String = "ssrCatalogDump"
    -+}
    -
    - ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogVersions.kt (new) ##
    -@@
    -+package dev.tonholo.ssrcompose.tooling
    -+
    -+import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
    -+
    -+internal fun catalogVersionOf(text: String): CatalogVersion = try {
    -+    CatalogVersion(value = text)
    -+} catch (cause: IllegalArgumentException) {
    -+    throw StepException(message = "The catalog version \"$text\" is not valid: ${cause.message}", cause = cause)
     +}
     
      ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/SavedCatalogBundles.kt (new) ##
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/SavedCatalogBundles.kt (n
     +package dev.tonholo.ssrcompose.tooling
     +
     +import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
    -+import dev.tonholo.ssrcompose.tooling.saved.SavedBundleKind
    ++import dev.tonholo.ssrcompose.tooling.saved.SavedBundleSteps
     +
    -+internal val savedCatalogBundles = SavedBundleKind(
    ++internal val savedCatalogBundles = SavedBundleSteps(
     +    noun = "catalog",
     +    changedThing = "composable",
     +    manifestFile = CatalogManifest.FILE_NAME,
    @@ tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogCheckTest.kt (new)
     +    }
     +
     +    @Test
    ++    fun `given a built folder with no manifest, when it is checked, then it says to build the bundle`() {
    ++        // Arrange
    ++        val built = root.resolve("never-built")
    ++        val savedRoot = root.resolve("saved")
    ++        writeBundle(folder = savedRoot.resolve(VERSION), catalog = syntheticCatalog())
    ++
    ++        // Act
    ++        val failure = assertFailsWith<StepException> {
    ++            CatalogCheck.run(bundleFolder = built, savedRoot = savedRoot, version = VERSION)
    ++        }
    ++
    ++        // Assert
    ++        val expected = "No catalog bundle is built in $built. Run ssrCatalogBundle to build it."
    ++        assertEquals(expected = expected, actual = failure.message)
    ++    }
    ++
    ++    @Test
     +    fun `given a version that leaves the saved folder, when it is checked, then it fails as not valid`() {
     +        // Arrange
     +        val built = writeBundle(folder = root.resolve("built"), catalog = syntheticCatalog())
3:  413ce8c ! 4:  03c64bc feat(tooling): save a catalog bundle
    @@ tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogDumpTest.kt (new)
     +        assertEquals(expected = contentsOf(folder = old), actual = actual)
     +    }
     +
    ++    @Test
    ++    fun `given a version that is not a folder name, when it is dumped, then it fails and the saved root stays`() {
    ++        // Arrange
    ++        val built = writeBundle(folder = root.resolve("built"), catalog = syntheticCatalog())
    ++        dump(built = built)
    ++        val before = contentsOf(folder = savedRoot)
    ++
    ++        // Act
    ++        val failures = listOf("", "../built").map { version ->
    ++            runCatching { dump(built = built, version = version) }.exceptionOrNull()?.message.orEmpty()
    ++        }
    ++
    ++        // Assert
    ++        failures.forEach { assertTrue(actual = "not valid" in it, message = it) }
    ++        assertEquals(expected = before, actual = contentsOf(folder = savedRoot))
    ++    }
    ++
     +    private fun dump(built: File, version: String = VERSION) {
     +        CatalogDump.run(bundleFolder = built, savedRoot = savedRoot, version = version)
     +    }
````

### Branch 3: `git range-diff fb75ea90..42a90eb3 03c64bc..bb26e30`

````text
1:  8d85cad = 1:  d2963da refactor(tooling): share how a held bundle is fetched and pinned
2:  f469955 = 2:  c24340c feat(catalog-model): read a checked manifest on its own
3:  cbe0d42 ! 3:  e9f5247 feat(tooling): sync a held catalog
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogLock.kt (new)
     +/** `ssr/catalogs.lock`: one entry per held catalog, with the fingerprint of its manifest. */
     +internal val catalogLock = LockFile(section = "catalogs")
     
    - ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogStepNames.kt (new) ##
    -@@
    -+package dev.tonholo.ssrcompose.tooling
    -+
    -+/** The names of the catalog steps, the same in every build tool. */
    -+public object CatalogStepNames {
    + ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogStepNames.kt ##
    +@@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogStepNames.kt: package dev.tonholo.ssrcompose.tooling
    + public object CatalogStepNames {
    +     public const val BUNDLE: String = "ssrCatalogBundle"
    +     public const val DUMP: String = "ssrCatalogDump"
     +    public const val SYNC: String = "ssrCatalogSync"
    -+}
    + }
     
      ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogSync.kt (new) ##
     @@
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogSync.kt (new)
     +            pinned.sync(bundle = bundle, update = update)
     +        }
     +    }
    -+}
    -
    - ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogVersions.kt (new) ##
    -@@
    -+package dev.tonholo.ssrcompose.tooling
    -+
    -+import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
    -+
    -+internal fun catalogVersionOf(text: String): CatalogVersion = try {
    -+    CatalogVersion(value = text)
    -+} catch (cause: IllegalArgumentException) {
    -+    throw StepException(message = "The catalog version \"$text\" is not valid: ${cause.message}", cause = cause)
     +}
     
      ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/HeldCatalog.kt (new) ##
4:  42a90eb = 4:  9e8968c refactor(gradle-plugin): take the sync task name from tooling
-:  ------- > 5:  bb26e30 fix(tooling): keep the passwords and tokens of an address out of messages
````

### Branch 4: `git range-diff fb75ea90..e00831f9 bb26e30..0c60b93`

````text
1:  ea82e27 ! 1:  703dd09 refactor(tooling): check saved bundles of any kind
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/font/FontResourcesStep.kt
      import dev.tonholo.ssrcompose.tooling.output.OutputFolder
      import dev.tonholo.ssrcompose.tooling.output.RelativePath
     +import dev.tonholo.ssrcompose.tooling.saved.SavedBundleCheck
    ++import dev.tonholo.ssrcompose.tooling.saved.readBytesWithoutFollowingLinks
      import java.io.File
      import java.io.IOException
      
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/font/FontVerify.kt: publi
                      saved = savedRoot.resolve(version),
                      pin = pins[version],
     
    + ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/font/LinkSafeFiles.kt => tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/saved/LinkSafeFiles.kt ##
    +@@
    +-package dev.tonholo.ssrcompose.tooling.font
    ++package dev.tonholo.ssrcompose.tooling.saved
    + 
    + import java.io.File
    + import java.io.IOException
    +
      ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/font/SavedBundleCheck.kt => tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/saved/SavedBundleCheck.kt ##
     @@
     -package dev.tonholo.ssrcompose.tooling.font
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/font/SavedBundleCheck.kt
     -import dev.tonholo.ssrcompose.core.font.FontEntry
      import dev.tonholo.ssrcompose.tooling.StepException
      import dev.tonholo.ssrcompose.tooling.fingerprint.FingerprintCheck
    -+import dev.tonholo.ssrcompose.tooling.font.readBytesWithoutFollowingLinks
      import dev.tonholo.ssrcompose.tooling.lock.LockEntry
    - import java.io.File
    - import java.io.IOException
     @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/saved/SavedBundleCheck.kt: import java.nio.file.SimpleFileVisitor
      import java.nio.file.attribute.BasicFileAttributes
      
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/saved/SavedBundleKind.kt
     +internal class SavedManifest(val version: String, val files: List<SavedFile>)
     +
     +internal class SavedFile(val path: String, val fingerprint: String)
    +
    + ## tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/font/LinkSafeFilesTest.kt => tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/saved/LinkSafeFilesTest.kt ##
    +@@
    +-package dev.tonholo.ssrcompose.tooling.font
    ++package dev.tonholo.ssrcompose.tooling.saved
    + 
    + import org.junit.jupiter.api.io.TempDir
    + import java.io.File
2:  e00831f ! 2:  742d3ac feat(tooling): verify the saved catalogs
    @@ Metadata
      ## Commit message ##
         feat(tooling): verify the saved catalogs
     
    - ## catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/bundle/CatalogBundleReader.kt ##
    -@@ catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/bundle/CatalogBundleReader.kt: import dev.tonholo.ssrcompose.catalog.bundle.io.MANIFEST_SUBJECT
    - import dev.tonholo.ssrcompose.catalog.bundle.io.partSubject
    - import dev.tonholo.ssrcompose.catalog.bundle.serialization.describe
    - import dev.tonholo.ssrcompose.catalog.model.Catalog
    -+import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
    - import dev.tonholo.ssrcompose.catalog.model.CatalogPart
    - import dev.tonholo.ssrcompose.catalog.model.PartEntry
    - import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
    -@@ catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/bundle/CatalogBundleReader.kt: public object CatalogBundleReader {
    -         }
    -     }
    - 
    -+    /**
    -+     * Reads and checks the manifest alone, for a caller that needs its entries and not the parts.
    -+     *
    -+     * @param manifest the bytes of the whole manifest file.
    -+     * @param sizeCap the most bytes the manifest may have.
    -+     * @throws CatalogFileException when the manifest is not valid or is over [sizeCap].
    -+     */
    -+    public fun readManifest(manifest: ByteArray, sizeCap: SizeCap = SizeCap.DEFAULT): CatalogManifest =
    -+        CatalogManifestReader.read(bytes = manifest, sizeCap = sizeCap)
    -+
    -     private inline fun readFromBytes(
    -         manifestBytes: ByteArray,
    -         sizeCap: SizeCap,
    -
    - ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogLock.kt (new) ##
    -@@
    -+package dev.tonholo.ssrcompose.tooling
    -+
    -+import dev.tonholo.ssrcompose.tooling.lock.LockFile
    -+
    -+/** `ssr/catalogs.lock`: one entry per held catalog, with the fingerprint of its manifest. */
    -+internal val catalogLock = LockFile(section = "catalogs")
    -
    - ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogStepNames.kt (new) ##
    -@@
    -+package dev.tonholo.ssrcompose.tooling
    -+
    -+/** The names of the catalog steps, the same in every build tool. */
    -+public object CatalogStepNames {
    -+    public const val SYNC: String = "ssrCatalogSync"
    -+}
    -
      ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogVerify.kt (new) ##
     @@
     +package dev.tonholo.ssrcompose.tooling
    @@ tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogVerify.kt (new)
     +    } catch (cause: CatalogFileException) {
     +        throw StepException(message = "The $subject is not valid: ${cause.message}", cause = cause)
     +    }
    -+}
    -
    - ## tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogVersions.kt (new) ##
    -@@
    -+package dev.tonholo.ssrcompose.tooling
    -+
    -+import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
    -+
    -+internal fun catalogVersionOf(text: String): CatalogVersion = try {
    -+    CatalogVersion(value = text)
    -+} catch (cause: IllegalArgumentException) {
    -+    throw StepException(message = "The catalog version \"$text\" is not valid: ${cause.message}", cause = cause)
     +}
     
      ## tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogVerifyTest.kt (new) ##
-:  ------- > 3:  0c60b93 docs(spec): record which catalog steps are built
````
