# Review of 382-device-indexes

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/383/device-indexes:refs/remotes/origin/feat/383/device-indexes feat/382/document-patch:refs/remotes/origin/feat/382/document-patch crew/report-382-device-indexes:refs/remotes/origin/crew/report-382-device-indexes`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - item brief: `382-device-indexes.md`
   - work branch: `feat/383/device-indexes`
   - head: bb2245a868e4925d13d45d1d8966d63b05778b8e
   - base: 125e0d09eb4e9d54245245b0a9b8fc06ecb51939 on `feat/382/document-patch`
   - review name: `382-device-indexes-review`, so your report branch is `crew/report-382-device-indexes-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The build plugins and the TestKit home need it too.

The base gets small repairs at the moment: runs of `places` may no longer overlap, a list with no change is no longer copied, and more kinds of random changes. Do not report faults of the base again.

# Look at these points first

1. The assembled result must equal the one of `DocumentReconciler.reconcile` on the whole document, for every index. Write your own fuzz with other shapes than the delivery's: chains of 50 patches on one held document, slots in switchers in slots, a component that moves from a slot to the draw path and back, a scroll that moves into a slot, a variant that is chosen, a node whose kind changes with the same id, an empty patch, a change of the density in the middle of a chain, `pending` true and false. Compare `drawOrder`, `slotParents`, `componentsById`, `askedIds`, `scrollIndexes`, `measurable`, `changes` and `confirmed`.
2. The first open question of the worker's report: `core` can give a new object to a node that is equal to the held one. Who compares nodes by identity in the consumer (`componentIdsDifferingFrom`, `PlacedNodes`, `ReconciledNodes`, keys of `remember`)? For each of them say what the user or the main thread pays: a recomposition too many, a new measurement, a wrong picture, or nothing. Prove the worst one with a test. Say if it must be repaired in `core`, in the assembly, or not at all.
3. `asConfirmed()` now uses the patch for whole screens too. Compare its cost with the old walk on 1,000 and 10,000 rows with 1 and with 1,000 asked components, in ms and in objects made. A screen that is slower to confirm than before is a medium finding.
4. A whole screen now walks the tree a second time for `IndexedDocument.of`. Measure it on 1,000 and 10,000 rows next to the reconciler. Is there a way for the reconciler to give its own maps, without opening `core` to wrong ones?
5. The note in the report on `PlacedNodes`: a patched list is a plain list, so every position of a changed list is compared on the main thread. For one changed text in 10,000 rows, how many comparisons does the main thread make now and with a whole screen today? Slice 3 connects this code, so say what it needs.
6. No recursion over the tree, and no walk over every node except the two the design names. Count the reads for one changed text in 10,000 rows.
7. Every row of the table in "The device's indexes" of `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`, and the invariants 6, 7 and 8: the code does what the row says, or it is a finding.
