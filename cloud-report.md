# #387 part 2: the consumer draws a remote click

Result: DONE. Workspace branch `feat/387/draw-remote-click`, last code commit `21caefdd` (signature G), base `fb75ea90`. Nothing was pushed and no report branch was made.

## What I did

- Added `consumer/.../internal/document/RemoteClick.kt` with `LocalRemoteClick` and `Modifier.remoteClick(click)`.
- Applied it on the `Box` branch after `nodeSemantics` and on the `NodeBox` modifier of the `Text` branch.
- Made `NodeRole.toRole()` internal.
- Added `DrawnClickTest.kt` with the five tests of the table. Taps use `sendPointerEvent`, which reaches `clickable`, so the fallback in the brief was not needed.

Commit: `21caefdd feat(consumer): make a server node with a remote click tappable` (4 files, 169 lines added, 3 removed).

## Commands

Gradle ran through `.crew/lbuild.sh` with `--console=plain`. Logs are in `.crew-out/` of the workspace (not committed).

| Command | Exit | Log |
|---|---|---|
| `:consumer:jvmTest --tests '*DrawnClickTest'` with two compile errors in my test (a constant name clash) | 1, 1 | overwritten by the red run |
| same, red run against a stub `remoteClick` that returns `this` | 1 | `red.log` |
| `:consumer:jvmTest` (704 tests, 0 failed) | 0 | `jvmTest.log` |
| five break runs of `:consumer:jvmTest --tests '*DrawnClickTest'` | 1 each | `break-*.log` |
| `:consumer:detekt` | 0 | `detekt.log` |
| `build -x functionalTest --continue --configuration-cache :consumer:testAndroidHostTest :consumer:compileAndroidDeviceTest` on `21caefdd` | 0 | `build.log` |
| `python3 .ai/scripts/check-links.py` | 0 | `links.log` |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | `sync.log` |

`consumer:testAndroidHostTest` ran 515 tests and `contract-tests:jvmTest` ran 25, with no failure. No count test moved.

Warnings in the full build are all in files I did not touch (deprecated `Locale.current`, unused return values and one deprecated `SourceFile.fromPath` in tests). None name a file of this change.

## Red output

The stub run. `given a box with no click, when drawn, then it offers no click` passes against the stub, so it could not be red first. Its evidence is break 4 below.

```
given a box with a remote click, when tapped, then its action is reported[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(FIRST_ACTION), actual = reported)
                        |      |                       |
                        |      ActionId(value=a1)      []
                        [ActionId(value=a1)]
 expected:<[ActionId(value=a1)]> but was:<[]>
given a remote click with a label and a role, when drawn, then the node offers both[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(CLICK_LABEL to Role.Switch), actual = offered)
                        |      |           |       |                 |
                        |      "Add one"   |       Switch            []
                        |                  (Add one, Switch)
                        [(Add one, Switch)]
 expected:<[(Add one, Switch)]> but was:<[]>
given a shown click, when its action changes, then a tap reports the new one[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(FIRST_ACTION, SECOND_ACTION), actual = reported)
                        |      |             |                        |
                        |      |             ActionId(value=a2)       []
                        |      ActionId(value=a1)
                        [ActionId(value=a1), ActionId(value=a2)]
 expected:<[ActionId(value=a1), ActionId(value=a2)]> but was:<[]>
given a text with a remote click, when tapped, then its action is reported[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(FIRST_ACTION), actual = reported)
                        |      |                       |
                        |      ActionId(value=a1)      []
                        [ActionId(value=a1)]
 expected:<[ActionId(value=a1)]> but was:<[]>
```

## Breaks

Each break was undone with the reverse edit. The script stopped twice while undoing (breaks 1 and 2, because the reverse text matched more than one place); I put those two lines back and checked the diff before going on.

Remove `remoteClick` from the `Box` branch:

```
given a box with a remote click, when tapped, then its action is reported[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(FIRST_ACTION), actual = reported)
                        |      |                       |
                        |      ActionId(value=a1)      []
                        [ActionId(value=a1)]
 expected:<[ActionId(value=a1)]> but was:<[]>
given a remote click with a label and a role, when drawn, then the node offers both[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(CLICK_LABEL to Role.Switch), actual = offered)
                        |      |           |       |                 |
                        |      "Add one"   |       Switch            []
                        |                  (Add one, Switch)
                        [(Add one, Switch)]
 expected:<[(Add one, Switch)]> but was:<[]>
given a shown click, when its action changes, then a tap reports the new one[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(FIRST_ACTION, SECOND_ACTION), actual = reported)
                        |      |             |                        |
                        |      |             ActionId(value=a2)       []
                        |      ActionId(value=a1)
                        [ActionId(value=a1), ActionId(value=a2)]
 expected:<[ActionId(value=a1), ActionId(value=a2)]> but was:<[]>
```

The other breaks:

Remove `remoteClick` from the `Text` branch:

```
given a text with a remote click, when tapped, then its action is reported[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(FIRST_ACTION), actual = reported)
                        |      |                       |
                        |      ActionId(value=a1)      []
                        [ActionId(value=a1)]
 expected:<[ActionId(value=a1)]> but was:<[]>
```

Drop `onClickLabel` and `role`:

```
given a remote click with a label and a role, when drawn, then the node offers both[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(CLICK_LABEL to Role.Switch), actual = offered)
                        |      |           |       |                 |
                        |      "Add one"   |       Switch            [(null, null)]
                        |                  (Add one, Switch)
                        [(Add one, Switch)]
 expected:<[(Add one, Switch)]> but was:<[(null, null)]>
```

Make `null` clickable too:

```
given a box with no click, when drawn, then it offers no click[jvm] | java.lang.AssertionError: 
assertEquals(expected = 0, actual = clickable)
                                    |
                                    2
 expected:<0> but was:<2>
given a remote click with a label and a role, when drawn, then the node offers both[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(CLICK_LABEL to Role.Switch), actual = offered)
                        |      |           |       |                 |
                        |      "Add one"   |       Switch            [(null, null), (Add one, Switch)]
                        |                  (Add one, Switch)
                        [(Add one, Switch)]
 expected:<[(Add one, Switch)]> but was:<[(null, null), (Add one, Switch)]>
```

`remember { click.action }` with no key:

```
given a shown click, when its action changes, then a tap reports the new one[jvm] | java.lang.AssertionError: 
assertEquals(expected = listOf(FIRST_ACTION, SECOND_ACTION), actual = reported)
                        |      |             |                        |
                        |      |             ActionId(value=a2)       [ActionId(value=a1), ActionId(value=a1)]
                        |      ActionId(value=a1)
                        [ActionId(value=a1), ActionId(value=a2)]
 expected:<[ActionId(value=a1), ActionId(value=a2)]> but was:<[ActionId(value=a1), ActionId(value=a1)]>
```

## Requirements and their proof

| Requirement | Test | How I tried to break it |
|---|---|---|
| Tap on a remote `Box` reports its action | box test | removed the call on `Box` |
| Tap on a remote `Text` reports its action | text test | removed the call on `Text` |
| Label and role are offered | label and role test (the node has no `semantics`, so the role can only come from the click) | dropped both arguments |
| No click means not clickable | no click test | made `null` clickable |
| A changed action is the one reported | changed action test | `remember` with no key |
| `Click.Local` draws as today | no test; the `click !is Click.Remote` check returns early | not run |
| The local's default does nothing, the signatures of `DrawnDocument` and `DrawnNode` are unchanged | by reading the diff | not run |

## Self-review

Checked against reviewer.md section 2: only the four files of the brief changed; no new dependency; `consumer` still depends only on `core`; `toRole()` is reused, not copied; test names and AAA structure; only two short KDoc comments; one commit with no body or trailer; size matches the brief. I searched the docs and specs for the behaviour and names: `contracts/messages.md` still says a tap does nothing, which stays true, so no doc changed. T126 was not ticked.

## Skipped

- Nobody looked at this on a phone or an emulator. No tap, indication or TalkBack behaviour was checked on a device.

## Noticed and not changed

- Not covered by a test: a click inside app component slot content, a remote click inside a scroll, and a node whose `semantics.role` differs from `click.role`. I did not check which role wins in that last case.
- Until the next brief provides `LocalRemoteClick`, a node with a remote click shows the indication and is announced as clickable, but a tap does nothing. The producer sends no click yet.

## Open questions

- `remoteClick` could be `@ReadOnlyComposable` by the `compose-state-authoring` skill, since it only reads a composition local. The brief's text has no such annotation, and it could change how the click lambda is remembered (not checked). Choice taken: the brief's text.
- `Click.Local` draws as today, but no test proves it. Choice taken: only the five tests of the brief.

## What slowed me down

A test constant named `LABEL` clashed with one in the same package, and BSD `sed` ignores `\b`, so it took two compile runs.
