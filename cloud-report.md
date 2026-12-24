# Run report: 382-held-document

The result is done. `HeldDocument` and `ScreenEncoding` exist with their tests. Nothing calls them yet.

## Commits

Branch `feat/382/held-document`, from `f814ce6acaf50f0aef1fc8036d661b0d29f8d865`. The last code commit is `b0863dae053fc61bd99f3ce1f821acd3fb689660`. 734 changed lines (657 added, 77 removed).

- `3e57153` refactor(producer): move the screen refusal out of the conversation
- `ece05a2` test(producer): apply found patches with the function of core
- `b5948cb` feat(producer): choose between a patch and the whole screen
- `b0863da` feat(producer): keep what the device shows and what was sent last

## Commands

All Gradle commands ran with `LANG=C.UTF-8`, and all but the first with an init script outside the repository that adds the Google mirror of Maven Central.

| Command | Exit |
|---|---|
| `./gradlew :producer:test :producer:detekt` without the mirror | 1, plugin artifacts were not resolved |
| the same with a first, wrong init script | 1, the plugin portal was dropped |
| `./gradlew :producer:test :producer:detekt` after `ece05a2` was written (with `3e57153`) | 0 |
| the same on `3e57153`, `ece05a2` and `b5948cb`, each checked out alone, possibly with cached results | 0, 0, 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `b0863da` | 1, only the known failure below |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The one failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". The run is as root.

Red and break runs used `./gradlew :producer:test --tests '*ScreenEncodingTest'` or `'*HeldDocumentTest'` and ended with exit 1. One detekt run also failed once on `ReturnCount`, fixed before the commit. Two runs of the tests failed to compile (helper names and `TextStyleSpec` arguments) and were fixed before any red result was taken.

## Tests of the design

| Test | Class | Break | Failed assertion |
|---|---|---|---|
| 4 | `HeldDocumentTest` | start from the declined one | patch base expected 41, was 42 |
| 7 | `HeldDocumentTest` | keep the base on `clear()` | expected `Whole`, was `Patch` |
| 12 | `HeldDocumentTest` | add the bytes when a patch is sent | expected `Patch`, was `Whole` |
| 13 | `ScreenEncodingTest` | send without comparing | expected `Whole`, was `Patch` |
| 14 | `ScreenEncodingTest` | do not check the nesting of the patch frame | expected `Whole`, was `Patch` |
| 15 | `ScreenEncodingTest` | check only `documentBytes` | third kind expected `Whole`, was `Patch` |

The other tests were each broken once too, see the end. Three of them passed already when first run, so their only red run is the break: half of the nodes, the refusal of a whole screen, and "did not fit" after a whole screen.

The six rows of "When the whole screen is sent": no base (test 7 and "did not fit"), font version (own test), half of the nodes (own test), size rule (test 15, and an own test for the `documentBytes` side), nesting (test 14), check (test 13, and own tests for a misfit and for the order of slots).

## The claim about swapped slots

It holds only in part. `FrameNumbering.toSentFrame` (`FrameNumbering.kt`, lines 63 to 67) drops a read whose document is equal by `==` only when `pending` and the font version are equal too, there is no correction and no unnumbered input. So a change of only the order of slots is not sent, as today. But in those other cases the session can ask `ScreenEncoding` for an equal document. That is safe: `changeOf` in `DocumentDiff.kt` (line 109) puts a component with another slot order in `nodes`, and the check compares the order.

## Choices the design does not settle

- `HeldScreen` (revision, `IndexedDocument`, `BuiltBytes`, font version) lives in `ScreenEncoding.kt`. It is the input of `encode` and part of its result.
- `encode` takes the screen name, the frame and the base. The result is `EncodedScreen.Patch`, `Whole` or `Refused`.
- `patchNotApplied()` gives back a `ScreenFrame.Sent`, so the caller passes it to `encode` with `held.base`, which is then null, and calls `sent` with the result.
- Until that second `sent` call, the sent document still has the bytes of the patch. The design says it gets the length of the whole frame, which is only known once the caller encodes it. The number can only be read after `acknowledged(shown = true)` without a `sent` call, which is a wrong use.
- `HeldDocument` takes no revision in its answers. `Measurements` decides whether an answer names the waiting one, as the design says.
- After `shown = false` the sent document is dropped, not only its bytes.
- The order of slots is compared as the list of slot names of every component, in the order one walk meets them. It runs after the documents compared equal.
- The font version is compared before changes are looked for.
- A whole screen is indexed only when it is not refused. A resent screen is indexed again, since the caller gets only the frame data.
- Opened again, closed and refused are one method, `clear()`.

## Skipped

- Everything that needs a device.
- Tests 1 to 3, 5, 6, 8 to 11, 16 and 17, the memory measurement and the texts. They belong to the next pull request.
- The `system-architecture` skill was not loaded. No module boundary or public contract changes, and the design names both files.

## Noticed and not changed

- The design says `HeldDocument` "drops the base and marks the sent document as whole, with the length of the whole frame as its bytes". See the choice above.
- The next task must call `held.clear()` also when a font version ends the session or a screen stops.

## Open questions

- Should the task that wires the session rely on "never an equal document"? The choice taken: no code relies on it.

## Red before the code

Encoding tests, against a path that sent a patch with no check (the base patch test was first red against "always whole"):

```text
FAIL given a patch frame over 128 levels of a document that keeps them, when sent, then it is whole()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch (K
FAIL given a font version other than the base's, when a text changes, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch (K
FAIL given a patch with a fault, when the check compares the result, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch (K
FAIL given documentBytes over 8 MiB, when patches pass 8 MiB in all, then a whole screen is sent()
      org.opentest4j.AssertionFailedError: 
assertEquals(expected = expected, actual = kinds)
                        |                  |
                        |                  [class EncodedScreen$Patch (Kotlin 
pass given more than half of the nodes changed, when sent, then the whole screen is sent()
FAIL given a patch that loses the order of slots, when checked, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch (K
pass given a base, when one text changes, then a patch from it is encoded()
pass given a whole screen over documentBytes and no base, when encoded, then it is refused()
FAIL given a patch that does not fit the base, when it is checked, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch (K
FAIL given a patch whose bytes pass documentBytes, when sent, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch (K
```

Held document tests, against a `HeldDocument` that did nothing:

```text
FAIL given a resent whole screen, when it is shown, then it is the base with the bytes of its own frame()
      org.opentest4j.AssertionFailedError: 
assertNotNull(actual = held.patchNotApplied())
                       |    |
                       |    null
                       HeldDocument@4f63e3c7
 ==> expected: not
pass given a document held before OpenScreen, when the same document follows it, then it is sent whole()
FAIL given a declined screen, when the next one is sent, then the patch starts from the last shown one()
      org.opentest4j.AssertionFailedError: Expected value to be of type <ProducerMessage$ScreenPatch>, actual <class ProducerMessage$Screen (Kotlin reflectio
pass given a whole screen, when told that a patch did not fit, then nothing is sent again()
FAIL given a patch that did not fit, when told twice, then the same revision is to be sent whole once()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Patch>, actual <class EncodedScreen$Whole (K
FAIL given a pending screen with nested components, when shown, then the base has each one measured()
      org.opentest4j.AssertionFailedError: 
assertEquals(expected = document.withEveryComponentMeasured(), actual = held.base?.indexed?.document)
                        |        |                                      |    |     |        |
                        | 
FAIL given a declined patch, when the next fits the size rule without it, then a patch is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Patch>, actual <class EncodedScreen$Whole (K
```

Test 7 with everything written but `clear()`:

```text
pass given a resent whole screen, when it is shown, then it is the base with the bytes of its own frame()
FAIL given a document held before OpenScreen, when the same document follows it, then it is sent whole()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch (K
pass given a declined screen, when the next one is sent, then the patch starts from the last shown one()
pass given a whole screen, when told that a patch did not fit, then nothing is sent again()
pass given a patch that did not fit, when told twice, then the same revision is to be sent whole once()
pass given a pending screen with nested components, when shown, then the base has each one measured()
FAIL given a declined patch, when the next fits the size rule without it, then a patch is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Patch>, actual <class EncodedScreen$Whole (K
```

## Breaks, each undone after its run

```text
## break: send without comparing (exit 1)
FAIL given a patch with a fault, when the check compares the result, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch>.
FAIL given a patch that loses the order of slots, when checked, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch>.

## break: do not compare slot order (exit 1)
FAIL given a patch that loses the order of slots, when checked, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch>.

## break: do not catch a misfit (exit 1)
FAIL given a patch that does not fit the base, when it is checked, then the whole screen is sent()
      PatchDoesNotFitException: A splice of the node 1 ends past its list, at 10

## break: do not check the nesting of the patch frame (exit 1)
FAIL given a patch frame over 128 levels of a document that keeps them, when sent, then it is whole()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch>.

## break: check only documentBytes (exit 1)
FAIL given documentBytes over 8 MiB, when patches pass 8 MiB in all, then a whole screen is sent()
      org.opentest4j.AssertionFailedError: | assertEquals(expected = expected, actual = kinds) | | [class EncodedScreen$Patch, class EncodedScreen$Patch, class EncodedScreen$Patch] | [class EncodedScreen$Patch, class EncodedScreen$Patch, class dev.tonholo.ssrcompose.producer.

## break: check only the size rule (exit 1)
FAIL given a patch whose bytes pass documentBytes, when sent, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch>.

## break: ignore the font version (exit 1)
FAIL given a font version other than the base's, when a text changes, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch>.

## break: raise the written share to all nodes (exit 1)
FAIL given more than half of the nodes changed, when sent, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch>.

## break: do not add the frame to the bytes (exit 1)
FAIL given documentBytes over 8 MiB, when patches pass 8 MiB in all, then a whole screen is sent()
      org.opentest4j.AssertionFailedError: | assertEquals(expected = expected, actual = kinds) | | [class EncodedScreen$Patch, class EncodedScreen$Patch, class EncodedScreen$Patch] | [class EncodedScreen$Patch, class EncodedScreen$Patch, class dev.tonholo.ssrcompose.producer.
FAIL given a base, when one text changes, then a patch from it is encoded()
      org.opentest4j.AssertionFailedError: | assertEquals(expected = bytes, actual = patch.screen.builtBytes) | | | | BuiltBytes(screen=1266, patches=0) | | | HeldScreen(revision=42, indexed=IndexedDocument@557eb543, builtBytes=BuiltBytes(screen=1266, patches=0), fontVersion=null) | | EncodedScreen$Patch@3be4fcc0 | BuiltBytes(sc ...
FAIL given a patch whose bytes pass documentBytes, when sent, then the whole screen is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch>.

## break: never refuse the whole screen (exit 1)
FAIL given a whole screen over documentBytes and no base, when encoded, then it is refused()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Refused>, actual <class EncodedScreen$Whole>.
```

```text
## break: start from the declined one (exit 1)
FAIL given a declined screen, when the next one is sent, then the patch starts from the last shown one()
      org.opentest4j.AssertionFailedError: | assertEquals(expected = BASE_REVISION, actual = patchMessage(screen = third).base) | 41 | | 42 | | EncodedScreen$Patch@58e85c6f | ScreenPatch(revision=43, base=42, pending=false, content=DocumentPatch(nodes=[Text(id=10, x=0.0, y=0.0, width=400.0, height=9.0, text=Third, style=TextStyl ...
FAIL given a declined patch, when the next fits the size rule without it, then a patch is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Patch>, actual <class EncodedScreen$Whole>.

## break: keep the base on clear (exit 1)
FAIL given a document held before OpenScreen, when the same document follows it, then it is sent whole()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch>.

## break: add the bytes when a patch is sent (exit 1)
FAIL given a declined screen, when the next one is sent, then the patch starts from the last shown one()
      org.opentest4j.AssertionFailedError: | assertEquals(expected = bytes, actual = third.screen.builtBytes) | | | | BuiltBytes(screen=1266, patches=419) | | | HeldScreen(revision=43, indexed=IndexedDocument@58e85c6f, builtBytes=BuiltBytes(screen=1266, patches=419), fontVersion=null) | | EncodedScreen$Patch@62628e78 | BuiltByte ...
FAIL given a declined patch, when the next fits the size rule without it, then a patch is sent()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Patch>, actual <class EncodedScreen$Whole>.

## break: send it each time it is asked for (exit 1)
FAIL given a patch that did not fit, when told twice, then the same revision is to be sent whole once()
      org.opentest4j.AssertionFailedError: actual value is not null ==> expected: <null> but was: <Sent(revision=42, document=ScreenDocument(root=Box(id=1, x=0.0, y=0.0, width=400.0, height=400.0, decoration=null, click=null, semantics=null, children=[Text(id=10, x=0.0, y=0.0, width=400.0, height=9.0, text=Second, style=TextStyl ...

## break: send again after a whole screen (exit 1)
FAIL given a whole screen, when told that a patch did not fit, then nothing is sent again()
      org.opentest4j.AssertionFailedError: actual value is not null ==> expected: <null> but was: <Sent(revision=41, document=ScreenDocument(root=Box(id=1, x=0.0, y=0.0, width=400.0, height=400.0, decoration=null, click=null, semantics=null, children=[Text(id=10, x=0.0, y=0.0, width=400.0, height=9.0, text=Row 10, style=TextStyl ...
FAIL given a patch that did not fit, when told twice, then the same revision is to be sent whole once()
      org.opentest4j.AssertionFailedError: actual value is not null ==> expected: <null> but was: <Sent(revision=42, document=ScreenDocument(root=Box(id=1, x=0.0, y=0.0, width=400.0, height=400.0, decoration=null, click=null, semantics=null, children=[Text(id=10, x=0.0, y=0.0, width=400.0, height=9.0, text=Second, style=TextStyl ...

## break: keep the base when the patch did not fit (exit 1)
FAIL given a resent whole screen, when it is shown, then it is the base with the bytes of its own frame()
      org.opentest4j.AssertionFailedError: Expected value to be of type <EncodedScreen$Whole>, actual <class EncodedScreen$Patch>.
FAIL given a patch that did not fit, when told twice, then the same revision is to be sent whole once()
      org.opentest4j.AssertionFailedError: actual value is not null ==> expected: <null> but was: <HeldScreen(revision=41, indexed=IndexedDocument@6e8a9c30, builtBytes=BuiltBytes(screen=1288, patches=0), fontVersion=FontBundleVersion(value=fonts))>

## break: take the document as it was sent (exit 1)
FAIL given a pending screen with nested components, when shown, then the base has each one measured()
      org.opentest4j.AssertionFailedError: | assertEquals(expected = document.withEveryComponentMeasured(), actual = held.base?.indexed?.document) | | | | | | ScreenDocument(root=Box(id=1, x=0.0, y=0.0, width=400.0, height=400.0, decoration=null, click=null, semantics=null, children=[Component(id=100, x=0.0, y=0.0, width=100.0,  ...
```
