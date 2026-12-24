# Review of 382-find-changes

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/382/find-changes:refs/remotes/origin/feat/382/find-changes feat/382/document-patch:refs/remotes/origin/feat/382/document-patch`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - item brief: `382-find-changes.md`
   - work branch: `feat/382/find-changes`
   - head: 0a8b0a9a802bb2e760f1a5bec17c80e757c329e5
   - base: 73fcb7ee8375d8736f62eff2c09f5846ecc26c83 on `feat/382/document-patch`
   - review name: `382-find-changes-review`, so your report branch is `crew/report-382-find-changes-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

The full check of the delivery is done and known: only `LayoutlibRuntimeUnpackTest` (root) and `PublicSignatureMarkerTest` (a fault of the base, being fixed there) fail. Do not run the full check again. Spend the time on the points below.

# Look at these points first

1. The design section "What counts as one change" and "Slice 4" of `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`: does the code do each sentence of it? Name each one it does not.
2. Can `changesBetween` give a patch that `core` would refuse or that gives another document? Try to break it with your own inputs, not only the random ones: a node that goes from one parent to another, into its own former child, and out of a removed subtree; a node whose id stays while its kind changes, with the old one's children kept elsewhere; a slot that goes away while another gets its nodes; a component with two swapped slots and a moved child; a switcher that loses a variant from its middle; a root with a new size; positions of -0.0 and 0.0. Write the inputs as throwaway tests, with `PlainPatch.kt`.
3. `PlainPatch.kt` is a second reading of the design. Does it accept something the design refuses, so that test 1 hides a fault? The field tables of the design decide.
4. Cost: 10,000 rows in reversed order, 10,000 rows where every second one leaves, 10,000 rows sorted at random. Count the visited nodes or measure the growth from 1,000 to 10,000. More than about k log k is a finding.
5. The limit of half the nodes: does the walk stop when it is passed, also inside one large inserted subtree and inside one long child list? Does it count each written node once?
6. The tests: does each test of the table in "Slice 4" turn red with the break the design names for it, and is the expected value never taken from the code under test?
