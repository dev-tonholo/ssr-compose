# Review of 384-consumer-draw

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/384/consumer-draw:refs/remotes/origin/feat/384/consumer-draw crew/report-384-consumer-draw:refs/remotes/origin/crew/report-384-consumer-draw`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `384-consumer-draw.md`
   - work branch: `feat/384/consumer-draw`
   - head: 496bd2f4
   - base: 21caefdd, a commit of the same branch (the drawing of remote clicks, reviewed already; review only the one commit after it)
   - review name: `384-consumer-draw-review`, so your report branch is `crew/report-384-consumer-draw-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. A screen with no switcher must cost what it costs today, also once an app provides choices: `rememberSwitcherRaising` walks the whole document in composition for each new document. SC-017 allows 8 ms of the main thread for one changed row of 1,000 on a slow phone, and 7.8 ms are used. Measure that walk for 1,000 rows of eight nodes with a throwaway test on this machine and give the number. If it is not close to zero, say where the flag "holds a switcher" can be made off the main thread. `AppliedDocument` and the reconciler run there.
2. `LocalSwitcherRaising` and `LocalSwitcherChoices` are static composition locals. When a document gains or loses its first switcher, the whole screen is composed again. Is that the only time? Look also at the second read of a local in every `DrawnNode`.
3. The layout modifier of `raisedBy`: `isRaised` is read while placing. Count the placements of a 1,000-row screen when one switcher is tapped, and compare with "only the nodes whose answer changed".
4. A tapped switcher inside a slot of an app component, inside a scroll with a window (`ScrollIndex`), and one nested in another. The worker cut the tests for the first and the last to stay under a size cap. Run them as probes.
5. `SwitcherChoices.keepOnly` sets the state back before it drops it. No test needs that line. Say whether a case exists that does.
6. The root is not raised, unlike the brief says. The worker's reason is in the report. Is it right?
7. A choice for a variant that a later document no longer has, and then has again.
