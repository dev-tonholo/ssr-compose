PASS

Second review of `feat/382/document-patch`, head `2390a04acdbcfb9434d5ca8af4cb53acf5b932aa`, base `b9eaa4677`. The repairs hold. Only two nits.

## Findings

### Nit: test helpers and the nesting count arrive before their user

`core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/document/NestedDocuments.kt` comes in `81c3edc`. `holderDocument` and `wholeScreenReads` have no caller there. The first callers are in `27fe6c4`. `NodeNesting.kt` of the same commit also has no caller until `27fe6c4`, and its own test comes in `2390a04`. So the pull request of the three middle commits holds code that nothing runs. Moving the helpers to `27fe6c4` would put it over 1,200 changed lines (1,190 today, plus 38). I would leave it and say so in the pull request.

### Nit: `core` takes `core-testing` before it uses it

`core/build.gradle.kts` changes in `826be23`. The first import of `core.testing` in `core` comes in `27fe6c4`. The item brief asks for this, so no change is needed.

## The points to look at

1. Repaired. Times of `patched` on the desktop JVM, median of 7, one run per child, in ms. The patch of 50,000 runs is 949,758 bytes.

   | Children | Each child of a switcher moved | A switcher and as many rows moved |
   |---|---|---|
   | 1,000 | 0.53 | 1.75 |
   | 10,000 | 2.9 | 3.3 |
   | 50,000 | 13.5 | 20.4 |

   Before the repair, 10,000 children with 25,000 runs took 720 ms. The time now follows the children. A child can be in one run only, so a switcher is moved once at most for each patch.
   Edges: adjacent runs fit and give the right positions. An overlap by one, falling order, and one run with `x` and one with `y` for the same child are refused by the constructor. `from = Int.MAX_VALUE` with two numbers does not fit (end 2147483649, no overflow). A run after one that ends past the largest `Int` is refused.
   The design still lets a producer say every change. A child needs one run at most. A run with both `x` and `y` carries the value the child already has on the axis that did not move, and two adjacent runs can carry different axes.
2. Repaired. With only the changed ids built, test 7 is red (`DocumentPatchTest.kt:37`), with 12 and more other tests.
3. No patch found where a list is taken as untouched although a node in it changed. 100,000 random changes and 110,703 hand-mixed patches that fit (35,117 more were refused) gave the same document, slot order, parents, `leftIds` and `changedNodes` as a reference. For the random changes the reference is the result of `RandomDocuments` with a fresh index. For the mixed ones it is a second applier that rebuilds every list, written for this review. The mixed patches moved nodes and inner nodes between lists, renamed slots, used removed ids again, changed deep nodes and set runs.
   One limit of the wording: a list next to a changed one, in the same component or switcher, is still read once to see that it holds no changed node. It is not copied. The test name says "read once at most".
4. Repaired. `core-testing` goes red without the slot space edit, without clicks, without `continueAfter` and without the click repair.
5. No growth with the square of the entries. Component with N slots and one list entry per slot, apply in ms, plain names and then names with one hash: 3.5 and 13.5 (N = 1,000), 10.2 and 17.7 (4,000), 8.5 and 34.7 (8,000), 10.9 and 92 (16,000, a 3 MB patch). Decode, a new slot order and a removed component put back show the same shape. These are single short runs, so read them as sizes.
6. All seven commits pass alone. Every task name exists.
7. Both scripts pass.
8. No public name is left without a user in the seven commits or a named later slice. `IndexedDocument`, `PatchedDocument` and `PatchDoesNotFitException` are used by tests only until slice 2, as the item brief says. For files, see the two nits.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :core:check :core-testing:check :consumer:jvmTest :contract-tests:compileTestKotlinJvm detekt --continue --configuration-cache`, on each of `4b80c13`, `826be23`, `17d08bb`, `81c3edc`, `37a171e`, `27fe6c4`, `2390a04` | 0 each |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew :core:jvmTest --tests '*ProbeTest'` with throwaway probes | 1, a mistake in my timing probe (children outside their switcher). The fuzz, edge and slot name probes passed. |
| `./gradlew :core:jvmTest --tests '*RunsProbeTest.timings' --rerun`, probe fixed | 0 |
| `./gradlew :core:jvmTest` with each of 4 breaks, `./gradlew :core-testing:jvmTest` with each of 4 breaks | 1 each, as wanted |

## Breaks

| Break | Red |
|---|---|
| Build the changed ids only | test 7 and others, `DocumentPatchTest.kt:37` |
| Drop the order check of runs | `PatchLimitsTest.kt:26` |
| No list is untouched | `IndexedDocumentTest.kt:144` and `:159` |
| Untouched whenever no entry names the list | 12 and more tests, among them the random ones |
| No slot space edit, or no clicks | `RandomDocumentsTest`, "every kind of change happens" |
| No `continueAfter` | `RandomDocumentsTest.kt:82`, `IllegalArgumentException` |
| No click repair | three tests of `RandomDocumentsTest` |

Probes and breaks were thrown away. The tree was clean after them.

## Skipped

The full build (it runs on another machine) and every device step. The other points of the first review were not repeated. Maven Central went through the Google mirror with an init script outside the repository. My first script missed the plugin classpath, so the first per-commit run stopped before any task, and I ran it again.
