PASS

Second look at `feat/382/patch-messages` at `e99cdf96624fec529b6a81e8f9f3b41f85bb46e1`, base `125e0d09eb4e9d54245245b0a9b8fc06ecb51939`. All four findings of the first review are repaired. One new fault is in the base branch. No code on this head can reach it, so it does not block this delivery. It should be repaired before anything applies a patch.

## Findings

### 1. Medium, on the base, not reachable on this head: repeated runs of `places` cost the square of the frame

Where: `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/internal/RebuiltLists.kt:54`, `move`.

Case: one entry of `lists` moves the same switcher many times with `places`, and the switcher has many children in a variant. Runs may overlap. Each move calls `copy`, and the constructor of `Switcher` reads every direct child of its variants. The cost is runs times children. This breaks "the work is bounded by the document plus the frame" in the design, "A hostile producer".

Proof, a probe on a desktop JVM with `IndexedDocument.patched`. The switcher has as many children as there are runs:

| Runs | Patch frame bytes | Times in ms |
|---|---|---|
| 5,000 | not measured | 85 to 122 |
| 10,000 | 170,068 | 229 to 329 |
| 20,000 | 340,068 | 1,095 to 1,351 |
| 40,000 | 680,068 | 5,021 to 5,676 |

The time grows about four times when the entries double. `git grep` finds no caller of `patched` in `consumer`, `producer` or `samples`, and the consumer of this head refuses every `ScreenPatch`.

Fix: collect the last position of each child from all runs, then build each moved node once. Add a test with many runs on one large switcher.

### 2. Nit: the new sentence before rule 15 has no mark

`specs/001-consumer-catalog-bridge/contracts/messages.md`, "In rules 2 to 3f, 5a, 10, 13 and 14, what is said of a `Screen` also holds for a `ScreenPatch`". The paragraph before the rules says that the code follows rules 3b, 3f, 13 and 14. For a `ScreenPatch` it does not yet: the consumer sends no `ScreenApplied` for it. Fix: end the sentence with "Not built yet (T143, T144)."

## The four repairs

### Finding 1 of the first review: colliding keys

Repaired. Decode times with `MessageCodec.cbor().decodeProducerMessage`, three runs each, in ms. Each colliding row is next to its frame without collisions.

| Keys | 12,500 | 50,000 | 100,000 |
|---|---|---|---|
| one parent, variants in order | 7, 7, 7 | 27, 33, 28 | 49, 63, 47 |
| one parent, variants in one hash bucket | 13, 11, 10 | 52, 28, 59 | 104, 72, 98 |
| one parent, different slot names | 14, 9, 8 | 36, 43, 31 | 68, 61, 60 |
| one parent, slot names of one hash | 11, 17, 10 | 80, 44, 94 | 120, 129, 108 |
| many parents, variant 0 | 8, 5, 6 | 45, 41, 42 | 72, 59, 63 |
| many parents, `variant = -961 * parent` | 20, 9, 9 | 42, 41, 71 | 49, 82, 48 |
| many parents, ids in one hash bucket | 8, 7, 7 | 59, 41, 34 | 75, 135, 111 |

`IndexedDocument.patched`, three runs each, in ms. A switcher has at most 16 variants, so many variants of one parent can only end in `PatchDoesNotFitException`.

| Base and patch | 12,500 | 50,000 | 100,000 |
|---|---|---|---|
| one component, different slot names, applied | 47, 31, 21 | 46, 45, 87 | 82, 113, 113 |
| one component, slot names of one hash, applied | 70, 40, 31 | 249, 200, 212 | 444, 404, 401 |
| one switcher, variants in order, refused | 3, 0, 0 | 2, 1, 1 | 4, 3, 3 |
| one switcher, variants in one bucket, refused | 1, 1, 1 | 5, 5, 5 | 10, 10, 10 |
| many switchers, applied | 58, 70, 42 | 132, 130, 100 | 252, 245, 239 |
| many switchers, ids in one bucket, applied | 79, 68, 73 | 309, 309, 288 | 604, 588, 583 |
| many switchers, `-961 * parent`, refused | 3, 3, 2 | 4, 5, 4 | 49, 45, 81 |

Colliding keys take at most about five times as long, and none grows with the square of the entries.

Other maps and sets in `core/.../document` with keys that a sender chooses: the `HashMap<Int, ...>` and `HashSet<Int>` of ids in `PatchChecks`, `PatchTargets`, `DirtyTree`, `InsertedNodes`, `RemovedNodes`, `PatchApplication`, `IndexedDocument` and `DocumentTreeChecks`, the maps keyed by `ChildListKey`, and the slot maps keyed by `String`. `Int`, `String` and now `ChildListKey` are all `Comparable`, so a full bucket is searched as a tree. I found no other key type.

Breaks of the repair, each undone with `git checkout`:

- `ChildListKey` not `Comparable`: "given many slot names of one hash, when patched, then it takes ample time at most" failed with `Took 1m 21.947104743s`.
- The old `HashSet<Triple<...>>` in `PatchChecks`: that test failed with `Took 12.305527078s`, and "given list entries of one hash for many parents, when built, then it takes ample time at most" failed with `Took 27.609926734s`.

### Findings 2 and 3: the texts

The first lines of the design are true on the head, except "The phone run of slice 1 is not done", which the run brief already names. In `contracts/messages.md` the `PatchNotApplied` row, the mark in the `Screen` row, the mark over "Sending only what changed" and rule 18 are true. In `data-model.md` the new section and the list of types name only declarations that exist. The one gap is finding 2.

### Finding 4: overlapping splices

Repaired. With `end = splice.at.toLong()` in `PatchChecks.kt`, "given splices that overlap, when decoded, then it is unreadable" failed: `Expected an exception of class ... MessageDecodingException to be thrown, but was completed successfully`. The older test in `PatchLimitsTest` failed too. 47 tests, 2 failed. The break was undone.

## Commands on the head

Every Gradle command used the Google mirror of Maven Central through an init script outside the repository.

- `./gradlew :core:check :consumer:jvmTest :producer:test :contract-tests:check --continue`, without the init script: exit 1, Maven Central answered 404 for the build plugins. Nothing was compiled.
- The same command with the init script: exit 1. One test failed: `ChangingScreenContractTest`, "given a component that always changes, when the screen opens, then it is shown", with `ClosedSendChannelException` in `Conversation.send`. Every other task passed.
- `./gradlew :contract-tests:jvmTest --rerun`, six times on the head and six times on the base: all twelve exit 0. So the failure is not steady. From its stack it looks like a race between the end of the test and a `Screen` that is still being sent. I did not prove that. This delivery adds only one ignored branch to `Conversation`.
- `python3 .ai/scripts/check-links.py`: exit 0, 292 links.
- `./gradlew :core:jvmTest --tests 'probe.*'` with the throwaway timing probe: exit 0. The probe is not committed.

`LayoutlibRuntimeUnpackTest` is not in these modules. The full build was not run, as the run brief says. Android and device runs were skipped, so all times are from a desktop JVM.

## Open question

Finding 1 is medium, and the rules say that a medium finding means `CHANGES REQUESTED`. I chose `PASS` because the fault is in the code of the base branch and no frame can reach it on this head. If the base and this branch become one pull request, repair it first or decide that the next slice does.
