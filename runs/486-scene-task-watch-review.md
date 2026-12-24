# Review of 486-scene-task-watch

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/486/scene-task-watch:refs/remotes/origin/feat/486/scene-task-watch crew/report-486-scene-task-watch:refs/remotes/origin/crew/report-486-scene-task-watch`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `486-scene-task-watch.md`
   - work branch: `feat/486/scene-task-watch`
   - head: af2c11c4edc02a40ae93f21f00e9f5e7c1178195
   - base: fb75ea90 on `main`
   - review name: `486-scene-task-watch-review`, so your report branch is `crew/report-486-scene-task-watch-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Can `running` stay set after its task ended? Probe a task that throws, a task that is cancelled, an undispatched start, `withContext` with the same dispatcher, and a nested `runBlocking`-like event loop. A value that stays set gives a false report for a screen that rests.
2. Which thread counts as the scene thread? The first thread the element runs on. Can the first run happen on another thread, for a screen with a `flowOn`, a `rememberCoroutineScope` or an effect on another dispatcher?
3. A task that ends in the same moment its limit passes: is a report still sent, and is that right?
4. When a session ends by a cancel, by a closed connection and by an exception, is the watching coroutine gone? Does `serve` still return in each case?
5. Measure the cost again on your own, as the item brief says, and give your figures.
6. Two sessions with a long task each, one after the other on the same thread: does each report name the right screen and a right time?
7. Is there any text left that says this is not built? Is each new sentence of the documents true?
