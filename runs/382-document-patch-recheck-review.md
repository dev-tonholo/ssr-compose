# Second look at 382-patch-in-core (slice 1)

You are an independent reviewer for the ssr-compose repository. You did not write this delivery. This is a short second look, not a full review.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/382/document-patch:refs/remotes/origin/feat/382/document-patch crew/report-382-document-patch-review:refs/remotes/origin/crew/report-382-document-patch-review`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both, with the changes below.
3. The values your task needs:
   - item brief: `382-patch-in-core.md`. The paths of a Mac in it are not for you.
   - work branch: `feat/382/document-patch`, seven commits
   - head: 2390a04acdbcfb9434d5ca8af4cb53acf5b932aa
   - base: b9eaa4677 on `main`
   - review name: `382-document-patch-recheck-review`, so your report branch is `crew/report-382-document-patch-recheck-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# What to check

The first review is the file `cloud-report.md` on `crew/report-382-document-patch-review`. Its findings were repaired, and the commits were put in a new order on the current main.

1. Finding 1: runs of `places` in one `ChildListPatch` must now be in rising order without overlap, checked in `requireListChanges`. Build a switcher with many children and as many runs as the 1 MB frame holds, as in the first review, and give the times for 1,000, 10,000 and 50,000 children. The time must not grow with runs times children. Also try runs at the edge: two runs next to each other (allowed), an overlap by one, `from` near the largest `Int`, one run with `x` and one with `y` for the same child (refused now). Does `design/R20-sending-only-what-changed.md` still leave a producer able to say every change it lists, now that two runs may not touch the same child?
2. Finding 2: test 7 turns red with the break the design names ("build only the changed ids, no parent above").
3. Finding 3: a list with no entry and no changed child is the same object after `patched`, and its children are not read. Look at `isUntouched` in `PatchApplication.kt`: is there a patch where a list is taken as untouched although a node in it changed? Think of a node that moved from one list to another, a slot renamed, a subtree removed and its id used again, a change two levels down. Compare 100,000 random patches with a fresh index of the result.
4. Findings 4 and 5: random documents have clicks and slot spaces, a second maker does not reuse an id, and the breaks named in the report of the first review turn the tests red.
5. Hostile input that is new since the first review: colliding slot names and list keys (`NodeNesting`, `PatchChecks`, `PatchApplication`). A colliding frame may take a few times as long, and must not grow with the square of the entries.
6. Each of the seven commits alone: `./gradlew :core:check :core-testing:check :consumer:jvmTest :contract-tests:compileTestKotlinJvm detekt`. If a task name does not exist, use the nearest one and say so.
7. On the head: `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`. Do not run the full build, it runs on another machine.
8. The first two commits become a pull request each, then the next three together, then one each. Is there a file in a commit that belongs in a later one, or a public name without a user at the end of the seven?

Do not repeat the other points of the first review. The verdict is PASS or CHANGES REQUESTED.
