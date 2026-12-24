Crew role: worker · Dispatched by: engineering-manager · Item: #91 (T084)

# Goal and why

The guard stops a screen that places another catalog's component. It is tested at open and inside slots, not when the component appears after a state change. Add that one test. It is the last open part of T084.

# Size and reason

Trivial. One test in one file and one line of `tasks.md`. The code exists.

# Skills

`build-and-verify`.

# Facts and decisions

Base: `main`, exactly the commit fb75ea90. Other runs edit neighbouring lines of `tasks.md` at the same time, so change only the lines this brief names. Branch: `test/91/guard-after-state-change`.

- `producer/.../internal/session/Conversation.kt:205-222`: a `ScreenFrame.OtherCatalog` calls `reject` with `ProducerEvent.ComponentFromOtherCatalog(component, screen, session, bridge)`.
- `Conversation.kt:242-248`: `reject` calls `screen.close()`, emits the event and sends `ScreenUnavailable`.
- `producer/.../internal/session/OpenedScreen.kt:26-35`: the collection of frames ends after the first frame that is not `ScreenFrame.Sent`, which also disposes the composition.
- The producer keeps one `Screen` unacknowledged (`messages.md` rule 14). The test must send `ConsumerMessage.ScreenApplied(revision = first.revision, shown = true)` or no later render happens.

The existing test to copy from is `ProducerSessionScreenTest.kt:313-345` (component from another catalog at open). The state change pattern is at `:581` (`given open text screen, when state changes, ...`). Fixtures are in `SessionScreenFixtures.kt`: `screenProducer`, `withClient`, `DisposeInto`, `awaitCompleted`, `assertUnavailable`, `HOME`, `DETAILS`, `CATALOG`. `OTHER_CATALOG` and `COMPONENT` are in the test file.

# Files to change

- `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/ProducerSessionScreenTest.kt`
- `specs/001-consumer-catalog-bridge/tasks.md`

# Exact text or example

| Test | Break that must make it fail |
|---|---|
| `given a shown screen, when state places another catalog's component, then it stops and is disposed` | two breaks, each shown separately, see below |

The screen:

```kotlin
val isOther = mutableStateOf(value = false)
val disposed = CompletableDeferred<Unit>()
HOME to {
    DisposeInto(disposed = disposed)
    if (isOther.value) ConsumerComponent(catalogVersion = OTHER_CATALOG, name = COMPONENT)
}
```

Steps: open `HOME`, acknowledge it, set `isOther.value = true`, then assert in this order: the reply is `ScreenUnavailable` for `HOME`; the event is `ComponentFromOtherCatalog(component = COMPONENT, screen = HOME, session = CATALOG, bridge = OTHER_CATALOG)`; `disposed.awaitCompleted()` returns; `client.open(screen = DETAILS)` answers with `DETAILS`.

Break A (the stop): in `Conversation.handleFrame`, make the `OtherCatalog` branch do nothing (`-> Unit`). The reply assertion must fail.

Break B (the disposal): two edits together, because each alone still disposes. In `Conversation.reject` remove `screen.close()`, and in `OpenedScreen` make the `transformWhile` block end in `true`. `disposed.awaitCompleted()` must time out.

Undo each break with the reverse edit.

`tasks.md:285` (T084): tick it and remove "Still open".

# Commands

```
./gradlew :producer:test --tests "*ProducerSessionScreenTest"
./gradlew detekt
```

Each passes with exit code 0. The full check of `common.md` runs once.

# Done

The test passes, both breaks were shown to fail it, and `git diff` holds no production code. One commit: `test(producer): stop a screen that places another catalog's component later`.

# What could go stale

Only the line of `tasks.md`.

# Out of scope

Production code, `LiveScreen`, `ScreenOpening`, other guard tests.

# When stuck

The breaks were worked out by reading, not run. If a break does not make the test fail, find which mechanism still covers it and report that. If the test fails with no break, that is a bug: stop and report it with the output.

# Report

As `common.md` says.
