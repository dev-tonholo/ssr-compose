DONE

# 382-device-indexes-last-points

## What was done

Branch `fix/383/device-indexes-last-points`, from `d73796dfd`. Last code commit `dd8b598`, branch head `f82c64a`.

- `dd8b598 test(consumer): report a component whose empty slots change places`: the new test and the three KDoc edits.
- `f82c64a docs(spec): say when an unchanged node is a new object`: the exception in the "Changed nodes" row.

The import of `PatchDoesNotFitException` was accepted by the compiler and by detekt, so the short name is used.

The test name in the brief made a line of 124 characters. The limit is 120, so the name ends in "then it is in the changes".

## Test and break

The test passes on the unchanged code, as expected, because the code was already right. The red output comes from the break.

Break: removed `|| slotNames() != held.slotNames()` from `differsItselfFrom`. `:consumer:jvmTest --tests '*PatchedDocumentAssemblyTest'` gave exit 1, 10 tests, 1 failed, the new one, at `PatchedDocumentAssemblyTest.kt:146`:

```
assertEquals(expected = expected.changes, actual = result.changes)
expected:<DocumentChanges(changedNodes=[1, 2], changedComponentIds=[2], leftComponentIds=[])>
but was:<DocumentChanges(changedNodes=[], changedComponentIds=[], leftComponentIds=[])>
```

The break was then undone.

## Commands

Gradle ran with `export LANG=C.UTF-8 LC_ALL=C.UTF-8`. `-I <mirror>` is an init script outside the repository for the Maven Central mirror.

| Command | Exit |
|---|---|
| `./gradlew :consumer:jvmTest --tests '*PatchedDocumentAssemblyTest' --configuration-cache`, no mirror | 1, plugins did not resolve |
| the same with `-I <mirror>` | 0 |
| the same with the break | 1, as above |
| `./gradlew -I <mirror> :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt --configuration-cache` on `dd8b598` content | 0 |
| the same on `f82c64a` (tasks up to date, only a document changed) | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `git grep -n "Only the reconciler"` | 0, one result, see below |

## Skipped

The full check, as the brief says. Everything that needs a device.

## Noticed and not changed

`git grep -n "Only the reconciler"` still finds `DocumentChanges.kt:5`: "Only the reconciler and [plus] build instances." The brief expected no result.

## Open questions

`DocumentChanges.kt:5` has the same kind of stale sentence, since `PatchedDocumentAssembly` also builds a `DocumentChanges`. It is not in the list of files to change, so I left it. The fix would be to remove the sentence.
