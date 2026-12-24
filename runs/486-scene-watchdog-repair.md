Crew role: worker · Dispatched by: engineering-manager · Item: #486 (repair of the report about a held scene thread)

# Goal and why

The first brief of this item had a mistake, so the delivery may have it too. An effect of a screen can switch to another dispatcher:

```kotlin
LaunchedEffect(Unit) { withContext(Dispatchers.IO) { readSlowly() } }
```

The `ThreadContextElement` that watches the scene thread is part of the context, so it goes along to the other thread. Two things go wrong when it does not look at the dispatcher: slow work on that thread is reported as `SceneThreadHeld` although nobody holds the scene thread, and the element's plain counter is touched by two threads at the same time, so a later report can be lost or doubled.

# Size

Small: a few lines in one class and two tests.

# Skills

`build-and-verify` before the first Gradle command. Follow the coroutine rules in `common.md`.

# Base

The branch `feat/486/scene-thread-held` as it is on origin. Work on that branch and push to it, without `--force`, as new commits. Read the brief `486-scene-watchdog.md` again: it is corrected now, in the point about calls that nest and in the table of tests.

# What to do

1. Look first whether the delivery handles this already. If it does, prove it with the two tests and write that.
2. Write the two new tests of the table, and see them fail:
   - given an effect that works on another dispatcher for longer than the limit, when it runs, then nothing is reported
   - given such work next to a long task of the same screen, when the task passes the limit, then one event is reported
3. In the element, compare `context[ContinuationInterceptor]` with the scene dispatcher in `updateThreadContext`. When they are not the same object, do nothing, and do nothing in the matching `restoreThreadContext`. Give the element the dispatcher through its constructor. `updateThreadContext` returns a state that `restoreThreadContext` gets back: use it to tell the two cases apart, not a field.
4. Check the other direction too: work on another dispatcher that calls `withContext` with the scene dispatcher counts again.

# Commits

One: `fix(producer): count only tasks on the scene thread`. It is folded into the commit it repairs later, by someone else.

# Commands

`./gradlew :producer:test :producer:detekt :contract-tests:jvmTest`, and the two new tests 100 times in a loop once.

# Done

Both tests were red without the check, with the output in the report, and green 100 times.

# Out of scope

Everything else of the item.

# Report

As in `common.md`, on `crew/report-486-scene-watchdog-repair`.
