# Review of the repair of 387-read-remote-clicks

You are an independent reviewer for the ssr-compose repository. You did not write this repair.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/387/read-remote-clicks:refs/remotes/origin/feat/387/read-remote-clicks crew/report-387-read-remote-clicks-review:refs/remotes/origin/crew/report-387-read-remote-clicks-review`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both, for the repair only.
3. The values your task needs:
   - work branch: `feat/387/read-remote-clicks`
   - head: 4ba842fc
   - base: dd0199e9. The repair is the one commit after it.
   - earlier review with the finding: `git show origin/crew/report-387-read-remote-clicks-review:cloud-report.md`
   - review name: `387-several-clicks-review`, so your report branch is `crew/report-387-several-clicks-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# The decision

A node with more than one click modifier stops the screen with `NotSendableReason.SeveralClicks`, the same way several scrolls do. Do not ask for the innermost click instead: that is a later step if somebody needs it.

# Look at these points first

1. Finding 1 of the earlier review: every row of its table now gives `SeveralClicks`. Try them.
2. Is a click modifier missed? List each public modifier of `androidx.compose.foundation` of the pinned version that adds an `OnClick`, and see whether its inspector name is in the list of `ClickReading.kt`. Also `clickable` with an `indication` and an `interactionSource`, which goes another way inside Compose.
3. Is anything refused that should be sent? A `clickable` followed by `semantics { onClick(label = ...) }`, a clickable parent with a clickable child, a clickable node inside an app component's slot, and the screens of `samples/`.
4. The words in `docs/limitations.md`, `producer-api.md` and the KDoc of `ActionId` match the code.
5. Findings 2 and 4 and the first nit of the earlier review are done. Finding 3 waits for the part that connects `Trigger`.
