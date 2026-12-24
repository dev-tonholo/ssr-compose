# Review of 387-read-remote-clicks

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/387/read-remote-clicks:refs/remotes/origin/feat/387/read-remote-clicks crew/report-387-read-remote-clicks:refs/remotes/origin/crew/report-387-read-remote-clicks`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `387-read-remote-clicks.md`
   - work branch: `feat/387/read-remote-clicks`
   - head: dd0199e9638a6378b2eb1e7d125a281a96a8d77e
   - base: fb75ea90 on `main`
   - review name: `387-read-remote-clicks-review`, so your report branch is `crew/report-387-read-remote-clicks-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. The app is not trusted. Can a session run a lambda that its latest document did not offer? Look at `findRemoteClick`: the set of offered actions, a node that is no longer placed, a node of another screen or session, an action text that is not a number or is very long.
2. The same screen read twice gives the same document, byte for byte. If an ID changed with each read, the producer would send the screen for ever.
3. A click that throws leaves the state as it was. Try a click that writes two states and throws after the first, one that calls suspend code through a scope of its own, and one whose write clashes with another write. A `CancellationException` must go on, and the snapshot is disposed in every case.
4. A disabled node, a node inside a scroll, a node with `mergeDescendants` and two nested clickable nodes: which click is sent for each, and is it the one a user would hit?
5. The time to read a screen with 1,000 clickable rows, before and after. The reader runs on the one scene thread of the server.
6. No screen changes for an app that has no clickable node: compare the documents of the existing examples.
