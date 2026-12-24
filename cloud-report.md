# Run report: 382-patch-contract

## Result

Tests 2, 3, 5, 6, 8, 9 and 16 pass with both libraries, and each went red with a break. The two sides held equal documents. No file of a product's `main` folder changed. The work is on `feat/382/patch-contract`. The last code commit is `8240439`.

Commits, from base `baa92f3`:

1. `1709602` test(contract): read a patch as a whole screen in the test connections
2. `e41dd36` test(contract): prove that the app follows the server's patches
3. `088b203` test(contract): compare both sides after random changes and reports
4. `c9f7bfb` docs: record that the producer now sends only what changed
5. `8240439` test(sample): read a patch as a whole screen in the sample server tests

About 800 changed lines, texts included.

## Commands

Every Gradle command ran with `--init-script` for an init script outside the repository that puts the Google mirror of Maven Central first. Without it the build failed to resolve the Kotlin plugin (exit 1).

| Command | Exit |
|---|---|
| `./gradlew :contract-tests:jvmTest --configuration-cache` on the base | 1, 6 of 26 red |
| `./gradlew :core-testing:check :producer:test :producer:check :consumer:jvmTest :contract-tests:check --configuration-cache --continue` before commit 1 | 1 (two imports missing), then 0 |
| `./gradlew :contract-tests:jvmTest --tests '*ScreenPatch*' --rerun`, 10 times in a row | 0, 10 times |
| `./gradlew :core-testing:check :producer:test :consumer:jvmTest :contract-tests:check --configuration-cache --continue` with the new tests | 1 (detekt `MaxLineLength`), then 0 |
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | 0 |
| `./gradlew -p samples/server build` on `c9f7bfb` | 1, 8 tests red |
| the same before commit 5 | 0, 79 tests |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `8240439` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full build failed only in `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", the known failure of a run as root.

Commits 2 to 5 did not each get the full per-commit command on their own. Commits 2 and 3 were checked together in one tree.

## Red with each break

Each break was made by one edit, run with `--tests '*ScreenPatch*' --rerun`, and undone with the reverse edit. The table above has the green runs.

| Break | Test | Failed assertion |
|---|---|---|
| `HeldDocument.acknowledged` takes the document as sent, never `confirmed()` | 2 | `patch.content.nodes.none { node -> node.id == change.componentId }` was false |
| the same | 3 | "the device shows the component as measured and the server does not": expected `[42]` to contain `51` |
| the same | 8 | "seed 1, revision 3": the server's document and the device's differ |
| `HeldDocument.patchNotApplied` drops the `isPatch` check | 5 | expected `[Screen 1, Patch 2, Screen 2, Patch 3]`, the frames held one more whole `Screen` |
| `ScreenOutbox.patchNotApplied` does nothing | 6 | "the screen stayed on the problem" |
| `MAX_WRITTEN_SHARE` is 1 | 9 | expected `Screen`, got `ScreenPatch` |
| `Measurements` counts only the revision of a whole `Screen` as the latest one | 16 | "no revision followed the report that names the patch" |

The break of test 3 is the same edit as that of test 2. The design says "Take the base from `FrameNumbering`". `HeldDocument` cannot reach it, and when the producer cannot match an answer, what `FrameNumbering` holds is the document as it was sent.

## Changed assertions

None. The changes to existing tests are:

- `RecordingConnection` records a patch as the whole screen it gives. That alone turned the 6 red tests of the base green.
- `ChangingScreenContractTest` uses the new shared `components()`, which also looks into scrolls, switchers and slots. The components it asks for are not in any of those.
- The sample server tests wrap the app's end of their in-memory pair in `WholeScreenConnection`.

## Open places in the ADR

`docs/adr/0044-an-update-carries-only-what-changed.md` is `Proposed` and keeps:

- `<Link the run on the revision that met SC-017 and SC-019.>`
- `<Add the phone's figure.>`

## Choices the design and the brief do not settle

- `FakeDeviceDocuments` moved from the producer's tests to `core-testing`, so it is in a `commonMain` folder. The brief asks for both "put it into `core-testing`" and no change under `commonMain`. I took the first, since `core-testing` has no other place for shared test code.
- Test 8 needs the server's own document of each revision, and a patch does not carry it. Its connection holds each patch back, asks the producer for it whole with an injected `PatchNotApplied`, keeps that as the server's document, and then gives the app the original patch. Without this, a model of the device agrees with the device also under the break. The cost: after a declined patch the next frame is whole, so test 8 does not cover a patch that follows a declined one. Test 4 and `DeclinedUpdateContractTest` cover declines.
- Test 8 runs seeds 1, 2 and 3 with 16 frames each, in about 1.2 s. It also asserts that enough patches were compared and that at least one report was held back.
- "Release performance evidence" has no word-for-word text, and the phrase the design asks to replace is not there any more. I added the link to the run that opened T143 and said that no phone run has measured SC-020 with patches.
- I also updated one sentence in `plan.md` and one entry in `research.md` that still said the patch was not built.
- ADR 0039 got "Amended by ADR 0044" on its status line.

## Questions, each with the choice taken

- The design's first paragraph now says that only the phone run of slice 6 is open, as the brief asks. The memory measurement of slice 5 is not in `measurements.md` yet. Should the paragraph name it too until you have run it?

## Noticed and not changed

- `recordShowcaseDelivery` now writes whole screens where the producer sends patches, since its app end rebuilds them. The recorded files did not change in this run. If the showcase should replay real patches, the recorder needs the raw frames.
- `quickstart.md` and `README.md` have no sentence that says each update sends the whole screen.

## Skipped

- Anything on a device or emulator: there is none.
- The memory measurement, the phone run and `tasks.md`: out of scope.
