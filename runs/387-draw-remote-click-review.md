# Review of 387-draw-remote-click

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/387/draw-remote-click:refs/remotes/origin/feat/387/draw-remote-click crew/report-387-draw-remote-click:refs/remotes/origin/crew/report-387-draw-remote-click`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `387-draw-remote-click.md`
   - work branch: `feat/387/draw-remote-click`
   - head: 21caefdd3b691c847f3ff8213291d47d8488e4d8
   - base: fb75ea90 on `main`
   - review name: `387-draw-remote-click-review`, so your report branch is `crew/report-387-draw-remote-click-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. The tap area is the node's box, also when the node has padding, a corner shape or a child that is larger than it.
2. What a screen reader gets: one label and one role, not two of them, since `nodeSemantics` sets a role too. Texts inside the node are read with it, as in plain Compose.
3. A node without a click costs nothing new: no extra modifier, no extra recomposition, no extra layout. The rows of a list are measured to the tenth of a millisecond in this project.
4. The local has a default that does nothing. A screen shown today must look and behave as before.
5. When only the click of a node changes, only that node is drawn again.
6. Nothing outside `consumer/internal/document/` changes.
