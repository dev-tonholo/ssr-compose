# Second look at 382-held-document (slice 5a), and at two moves

You are an independent reviewer for the ssr-compose repository. You did not write this delivery. This is a short second look, not a full review.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/382/held-document:refs/remotes/origin/feat/382/held-document crew/report-382-held-document-review:refs/remotes/origin/crew/report-382-held-document-review crew/report-382-held-document-repair:refs/remotes/origin/crew/report-382-held-document-repair crew/report-382-patch-messages-recheck-review:refs/remotes/origin/crew/report-382-patch-messages-recheck-review`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both, with the changes below.
3. The values your task needs:
   - item brief: `382-held-document.md`
   - work branch: `feat/382/held-document`
   - head: 92b72f10a5bf4d0cddec32ed1dae2a83c9aca994
   - base: ea97b65d00d2999579b079a8c2aa5c0b523cbce4, an earlier commit of the same branch. The delivery is the four commits on top of it.
   - review name: `382-held-document-recheck-review`, so your report branch is `crew/report-382-held-document-recheck-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# What to check

The first review is the file `cloud-report.md` on `crew/report-382-held-document-review`, the repair is described on `crew/report-382-held-document-repair`. The repair is folded into the two commits that made the files.

1. Finding 1: nothing reachable from `HeldDocument` holds the bytes of a frame. The repair also promises that a session holds one document after a patch was shown, and not the patched copy next to the new one. Measure the retained heap per session for a screen of 1,000 rows, as the first review did, in four states: a whole screen waits, it was shown, a patch waits, it was shown. Repeat the last one after 50 patches in a row.
2. Findings 2 and 3: the breaks of the first review turn a test red.
3. `ScreenEncoding.rebuilds` compares the patched copy with the new document and then indexes the new document. Is the document that becomes the base always the one the device holds, slot order included? Run the model test of the first review again, 24,000 steps.
4. Each of the four commits alone: `./gradlew :producer:check --configuration-cache`.

The commits below the base were moved onto a new main, with these changes of text only. Read them and say if one is wrong:

- `git diff 1cf3dbd241d7f9b7e547a32921a1e5c5af340ed7 ea97b65d00d2999579b079a8c2aa5c0b523cbce4 -- specs`: `contracts/messages.md` now says that runs of `places` are in rising order and do not overlap (the text below "Sending only what changed" and rule 18), and what is not built yet. The code of that rule is `requireListChanges` in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/internal/PatchChecks.kt`.
- `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/LoadClient.kt` has a branch for a patch.

On the head: `python3 .ai/scripts/check-links.py`. Do not run the full build, it passed on another machine. The verdict is PASS or CHANGES REQUESTED.
