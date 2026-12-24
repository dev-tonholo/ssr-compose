# Item 70, remote action types

## What was done

Added `RemoteAction0` and `RemoteAction2` to `RemoteAction4`. `RemoteAction1.kt` was renamed to `RemoteAction.kt` with `git mv`. Git shows it as a delete and an add because most lines are new. Added `RemoteActionTest.kt` and updated the texts.

Branch `feat/70/remote-action-types`, base `fb75ea90`. One commit, which is also the last code commit:

- `e6f9add` feat(producer): add remote actions of zero and two to four arguments

## Commands

The environment variables `LANG` and `LC_ALL` were `C.UTF-8` for every Gradle run.

| Command | Exit |
|---|---|
| `./gradlew :producer:test --tests '*RemoteActionTest'` (red and green steps, see below) | 1 on red, 0 on green |
| `./gradlew :producer:test` | 0 |
| `./gradlew :producer:detekt` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, one known failure |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full check had one failed test, `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". It is the one that fails because the run is root.

Maven Central answered HTTP 429 to the first Gradle runs, which failed before any compile. A temporary Gradle init script outside the repository then sent Maven Central requests to Google's mirror of it (`maven-central.storage-download.googleapis.com`). All results above used that mirror.

## Red output

A declaration has no body to break, so every red is a compile error: both the first run of each test and each break. Each interface was added after its own test failed.

A first attempt used `+=` in the three ordered tests, which does not compile. The test code was fixed to `addAll` and those red and green steps were run again. The output below is from the clean run.

red0, first run:

```
e: RemoteActionTest.kt:11:22 Unresolved reference 'RemoteAction0'.
e: RemoteActionTest.kt:14:9 Unresolved reference 'action'.
```

red2, first run:

```
e: RemoteActionTest.kt:24:22 Unresolved reference 'RemoteAction2'.
e: RemoteActionTest.kt:24:51 Cannot infer type for value parameter 'first'. Specify it explicitly.
e: RemoteActionTest.kt:24:58 Cannot infer type for value parameter 'second'. Specify it explicitly.
e: RemoteActionTest.kt:29:9 Unresolved reference 'action'.
```

red3, first run:

```
e: RemoteActionTest.kt:39:22 Unresolved reference 'RemoteAction3'.
e: RemoteActionTest.kt:39:60 Cannot infer type for value parameter 'first'. Specify it explicitly.
e: RemoteActionTest.kt:39:67 Cannot infer type for value parameter 'second'. Specify it explicitly.
e: RemoteActionTest.kt:39:75 Cannot infer type for value parameter 'third'. Specify it explicitly.
e: RemoteActionTest.kt:44:9 Unresolved reference 'action'.
```

red4, first run:

```
e: RemoteActionTest.kt:54:22 Unresolved reference 'RemoteAction4'.
e: RemoteActionTest.kt:54:66 Cannot infer type for value parameter 'first'. Specify it explicitly.
e: RemoteActionTest.kt:54:73 Cannot infer type for value parameter 'second'. Specify it explicitly.
e: RemoteActionTest.kt:54:81 Cannot infer type for value parameter 'third'. Specify it explicitly.
e: RemoteActionTest.kt:54:88 Cannot infer type for value parameter 'fourth'. Specify it explicitly.
e: RemoteActionTest.kt:59:9 Unresolved reference 'action'.
```

## Breaks

Each break was undone with the reverse edit, and the file was compared with its saved copy afterwards.

one parameter on `RemoteAction0.invoke`:

```
e: RemoteActionTest.kt:14:9 No value passed for parameter 'argument'.
```

`(B, A)` on `RemoteAction2`:

```
e: RemoteActionTest.kt:29:16 Argument type mismatch: actual type is 'String', but 'Int' was expected.
e: RemoteActionTest.kt:29:25 Argument type mismatch: actual type is 'Int', but 'String' was expected.
```

first two types swapped on `RemoteAction3`:

```
e: RemoteActionTest.kt:44:16 Argument type mismatch: actual type is 'String', but 'Int' was expected.
e: RemoteActionTest.kt:44:25 Argument type mismatch: actual type is 'Int', but 'String' was expected.
```

first two types swapped on `RemoteAction4`:

```
e: RemoteActionTest.kt:59:16 Argument type mismatch: actual type is 'String', but 'Int' was expected.
e: RemoteActionTest.kt:59:25 Argument type mismatch: actual type is 'Int', but 'String' was expected.
```

## Skipped

Nothing that the brief asked for. No device checks apply.

## Noticed

- The diff is 119 added and 15 removed lines, a little over the "under 120 changed lines" estimate.
- `design/R21-immutable-collections.md` plans `@Stable` for `RemoteAction1` in a later slice. The code does not have it yet. The four new interfaces will probably need it too. Not changed.
- `plan.md` line 144 still said that T065 folds `RemoteAction1` into `RemoteAction.kt`. It was not in the brief's list, but this work made it wrong, so the comment was removed and the file name updated.
- `plan.md` line 51 still lists the new types as not checked as created parameter types. That is still true.
- Line 76 of `contracts/producer-api.md` was not touched.

## Open questions

Should the slice that adds `@Stable` to `RemoteAction1` cover the other four? Choice taken here: no annotation on any of them, as today.
