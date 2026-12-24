# Review of 382-patch-in-core (slice 1: a patch and how it is applied)

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/382/document-patch:refs/remotes/origin/feat/382/document-patch`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - item brief: `382-patch-in-core.md`. The paths of a Mac in it are not for you.
   - work branch: `feat/382/document-patch`, four commits
   - head: ef6da199228d6e0779de5f6646e08c1d99c7ee69
   - base: 725bf09b2 on `main`
   - review name: `382-document-patch-review`, so your report branch is `crew/report-382-document-patch-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The functional tests need the same script in their TestKit home.

Run the full check once on the head: `./gradlew build --continue --configuration-cache`, `./gradlew -p build-logic test`, `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`. Give each exit code and each failed test by name. `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", fails when it runs as root. That one is known. Then check that each commit alone compiles and passes `:core:check :core-testing:check :consumer:jvmTest :contract-tests:jvmTest`.

# Decisions that were taken on the way

- `RandomDocuments` and `RandomChange` are public classes of `core-testing` marked with `@InternalSsrComposeApi`, and the scanner of `PublicSignatureMarkerTest` skips declarations of a marked class in `core-testing` only. That is on purpose. Check that the scanner still refuses every other case, with a break.
- A node that sits in a slot or variant which `nodes` takes away counts as removed, so its id can come back in the same patch in another place.
- The size of the delivery is known to be over 1,200 lines. It becomes a stack of pull requests, one for each group of commits. Say if a cut you can see is better than: types, random documents, applying a patch, the tests of the limits.

# Known already, being fixed

`PatchChecks` and `ChildListKey` use hash keys that are not `Comparable`, so a crafted patch with one hash for all keys costs quadratic time (100,000 entries took 130 s). The fix comes in a new commit. Do not report it again. Do look for the same thing in other places: any `HashMap` or `HashSet` whose key a sender chooses and that is neither an `Int` nor a `String`.

# Look at these points first

1. The design `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`, sections "`ScreenPatch`, producer to consumer", "What counts as one change", "The device's indexes", "Limits" and "Slice 1": does the code do each sentence of them that belongs to `core`? Name each one it does not.
2. A hostile patch. The phone gets it from the network. Try to break `IndexedDocument.patched` with your own inputs, as throwaway tests: two entries that insert the same id, an insert under a node that the same patch removes, a node made its own child, a list named under an inserted node, `at` and `remove` near the largest `Int`, `places` past the end or with runs that overlap, a slot in `nodes` that brings nodes with it, a changed root id or kind, a switcher whose selected variant goes away, a click on a switcher that goes away, nesting that is too deep only through `nodes`. Each must end in `PatchDoesNotFitException` and never in another exception, an endless loop, or a wrong document. Is there an input that costs much more than its own size plus the size of the lists it names?
3. A document made by a patch must be as good as one that went through the constructor. Take random patches, build the same document again through the public constructor and compare, and read both back through `MessageCodec.cbor()`. Is there a rule of `requireValidTree` that `PatchChecks` leaves out?
4. The new internal way to build a `ScreenDocument` without checks: who can reach it? Do `equals`, `hashCode`, `copy` and the serializer behave as before?
5. `NodeNesting` against `CborFrameCheck`: do the two counts agree for each kind of node, value and slot, at the limit and one over it?
6. Cost: a patch of one text in 10,000 rows. What is walked, what is copied, and how often? A walk over all rows that is not the copy of the two maps or of one child list is a finding.
7. `RandomDocuments`: does it cover each row of "What counts as one change", and does it make its result without the code under test?
8. The tests: does each of the 14 tests turn red with the break the design names?
