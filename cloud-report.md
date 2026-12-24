# Run report: 382-patch-session

The result is done. `feat/383/patch-session` holds the consumer side of slice 3. The branch ends at `10cdbee`, which changes only texts. The last commit that changes Kotlin is `97b88d8`. Base: `b83e9bb`. The diff is 17 files, 693 lines added and 71 removed.

## Commits

- `299abca` feat(consumer): put a screen patch on the shown document or refuse it
- `a77f900` test(consumer): require the whole screen to show before it is answered
- `e118864` feat(consumer): count the changes of a patch from the shown document
- `97b88d8` feat(consumer): hold a patched document to the size rule
- `10cdbee` docs(spec): record that the consumer applies a patch

## What was done

- A patch is put on the shown document with its `base` revision. It is shown or held aside. Else `PatchNotApplied` is queued and nothing else changes.
- The step is in `DecodedScreen.kt`. The waiting answer is in `PatchRefusal.kt`, so that `ReportQueue` stays under the detekt limit of functions.
- For the missing font family, only the changed text nodes are looked at. The whole document is walked only when one of them names a family the fonts lack, to name the first one in draw order. `firstFamilyMissingFrom` takes a whole document, so it has no narrower form.
- One test beyond the design: a patch that names a missing family is a mismatch.

## Commands

All Gradle commands ran with `LANG=C.UTF-8 LC_ALL=C.UTF-8`.

- `./gradlew :consumer:jvmTest --tests '*ConsumerSessionPatch*'`: first try exit 1, a plugin POM did not resolve. An init script outside the repository then put the Google mirror of Maven Central first, for every later command.
- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:check`: exit 0 on the tree of each of the five commits, before it was committed.
- `./gradlew build -x functionalTest --continue --configuration-cache` on `10cdbee`: exit 1. The only failure is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which is expected as root.
- The three new test classes, `--rerun`, 20 times in a row: 20 of 20 exit 0, 17 tests each time.
- `python3 .ai/scripts/check-links.py`: exit 0.
- `python3 .ai/scripts/sync-agents.py --check`: exit 0.

## Red before the code

Run on the base code, exit 1, 16 of 17 failed.

- `given a declined screen without a component, when a patch is shown, then the component is not left`: `java.lang.AssertionError: Expected value to be of type <dev.tonholo.ssrcompose.consumer.internal.session.SessionState$Showing (Kotlin reflection is not available)>, actual <class dev.tonholo.ssrcompose.consumer.internal.session.Se`
- `given a declined screen without a component, when a pending patch is confirmed, then it is not left`: `java.lang.AssertionError: Expected value to be of type <dev.tonholo.ssrcompose.consumer.internal.session.SessionState$Showing (Kotlin reflection is not available)>, actual <class dev.tonholo.ssrcompose.consumer.internal.session.Se`
- `given one declined screen, when a patch is shown, then a component only it had is left`: `java.lang.AssertionError: Expected value to be of type <dev.tonholo.ssrcompose.consumer.internal.session.SessionState$Showing (Kotlin reflection is not available)>, actual <class dev.tonholo.ssrcompose.consumer.internal.session.Se`
- `given two declined screens, when a patch is shown, then a component only the first had is left`: `java.lang.AssertionError: Expected value to be of type <dev.tonholo.ssrcompose.consumer.internal.session.SessionState$Showing (Kotlin reflection is not available)>, actual <class dev.tonholo.ssrcompose.consumer.internal.session.Se`
- `given a patch of 5 MiB declined, when another of 5 MiB arrives, then it is held aside`: `java.lang.AssertionError: assertNotNull(actual = harness.session.pendingDocument.value) | | | | | | | null | | kotlinx.corouti`
- `given a patch of 5 MiB shown and a small Screen declined, when 5 MiB more arrive, then it is refused`: `java.lang.AssertionError: assertEquals( expected = listOf(ConsumerMessage.PatchNotApplied(revision = LAST_PATCH_REVISION)), | | | | |`
- `given a patch of 5 MiB shown, when another of 5 MiB arrives, then PatchNotApplied is sent`: `java.lang.AssertionError: Expected value to be of type <dev.tonholo.ssrcompose.consumer.internal.session.SessionState$Showing (Kotlin reflection is not available)>, actual <class dev.tonholo.ssrcompose.consumer.internal.session.Se`
- `given a problem while a patch is applied, when it is ready, then it is not shown`: `java.lang.AssertionError: assertEquals(expected = ScreenProblem.Mismatch(component = COMPONENT), actual = harness.problem()) | | | | |`
- `given a patch that does not fit, when the whole screen follows, then it is shown and answered once`: `java.lang.AssertionError: Expected value to be of type <dev.tonholo.ssrcompose.consumer.internal.session.SessionState$Showing (Kotlin reflection is not available)>, actual <class dev.tonholo.ssrcompose.consumer.internal.session.Se`
- `given PatchNotApplied waiting, when the shown screen mismatches, then it is still sent`: `java.lang.AssertionError: assertEquals( expected = listOf(ConsumerMessage.PatchNotApplied(revision = PATCH_REVISION)), | | | | | 43`
- `given a problem on screen, when a patch arrives, then PatchNotApplied is sent and the problem stays`: `java.lang.AssertionError: assertEquals(expected = problem, actual = harness.problem()) | | | | | AnswerUnreadable | dev.tonholo`
- `given a pending patch, when confirmed, then it is shown with every component measured and answered`: `java.lang.AssertionError: assertNotNull(actual = harness.session.pendingDocument.value) | | | | | | | null | | kotlinx.corouti`
- `given another shown revision, when a patch arrives, then PatchNotApplied is sent`: `java.lang.AssertionError: Expected value to be of type <dev.tonholo.ssrcompose.consumer.internal.session.SessionState$Showing (Kotlin reflection is not available)>, actual <class dev.tonholo.ssrcompose.consumer.internal.session.Se`
- `given a retry, when a patch of the old opening arrives, then the loading state stays`: `java.lang.AssertionError: assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value) | | | | |`
- `given a patch naming a font family the app lacks, when it arrives, then it is a mismatch`: `java.lang.AssertionError: assertEquals(expected = ScreenProblem.Mismatch(component = MISSING_FAMILY), actual = harness.problem()) | | | |`
- `given a shown revision, when a patch names it, then the patched screen is shown`: `java.lang.AssertionError: Expected value to be of type <dev.tonholo.ssrcompose.consumer.internal.session.SessionState$Showing (Kotlin reflection is not available)>, actual <class dev.tonholo.ssrcompose.consumer.internal.session.Se`

Test 17 (`given a patch Compose cannot measure`) passed in that run, because the base also ended as unreadable. It got one more assertion, that the patched revision is shown first, and then failed on the base with `expected:<43> but was:<null>`.

## Red again with each break

Each break was made on purpose and then taken back.

- test 1: base from held. Exit 1, `given a shown revision, when a patch names it, then the patched screen is shown`: `java.lang.AssertionError: assertEquals(expected = documentOf(text(value = "After"), COMPONENT_NODE), actual = shown.document) | | | | | | | | | ScreenDocument(root=Box(id=1, x=0.0, y=0.0, width=400.0, height=400.0, decoration=null`
- test 2: missing base is unreadable. Exit 1, `given a problem on screen, when a patch arrives, then PatchNotApplied is sent and the problem stays`: `java.lang.AssertionError: assertEquals(expected = problem, actual = harness.problem()) | | | | | AnswerUnreadable | dev.tonholo.ssrcompose.consumer.internal.session.Harness Unavailable(reason=The screen is resting) expected:<Unava`
- test 3: no revision comparison. Exit 1, `given another shown revision, when a patch arrives, then PatchNotApplied is sent`: `java.lang.AssertionError: assertEquals(expected = BASE_REVISION, actual = harness.showing().revision) | | | | 41 | | 44 | Showing(revision=44, applied=dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument, changes=Docu`
- test 6: no step 5. Exit 1, `given a problem while a patch is applied, when it is ready, then it is not shown`: `java.lang.AssertionError: Expected value to be of type <dev.tonholo.ssrcompose.consumer.internal.session.SessionState$Problem (Kotlin reflection is not available)>, actual <class dev.tonholo.ssrcompose.consumer.internal.session.Se`
- test 7: patched form as confirmed. Exit 1, `given a pending patch, when confirmed, then it is shown with every component measured and answered`: `java.lang.AssertionError: assertTrue(actual = shown.applied.componentsById.getValue(key = COMPONENT_ID).measured) | | | | | | | | | | 2 false | | | Component(id=2, x=0.0, y=0.0, width=400.0, height=200.0, maxWidth=400.0, maxHeight`
- test 8: base from the document shown last. Exit 1, `given a retry, when a patch of the old opening arrives, then the loading state stays`: `java.lang.AssertionError: assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value) | | | | | | | Showing(revision=43, applied=dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument, changes`
- test 13: clearKeepingAcknowledgement drops the refusal. Exit 1, `given PatchNotApplied waiting, when the shown screen mismatches, then it is still sent`: `java.lang.AssertionError: assertEquals( expected = listOf(ConsumerMessage.PatchNotApplied(revision = PATCH_REVISION)), | | | | | 43 | PatchNotApplied(revision=43) [PatchNotApplied(revision=43)] actual = harness.refusals(), | | | [`
- test 17: unmeasurable is refused. Exit 1, `given a patch Compose cannot measure, when it arrives, then it is unreadable and not refused`: `java.lang.AssertionError: assertEquals(expected = PATCH_REVISION, actual = shownRevision) | | 43 41 expected:<43> but was:<41>`
- family: no missing family for a patch. Exit 1, `given a patch naming a font family the app lacks, when it arrives, then it is a mismatch`: `java.lang.AssertionError: Expected value to be of type <dev.tonholo.ssrcompose.consumer.internal.session.SessionState$Problem (Kotlin reflection is not available)>, actual <class dev.tonholo.ssrcompose.consumer.internal.session.Se`
- test 4: wait for the refused revision. Exit 1, `given a patch that does not fit, when the whole screen follows, then it is shown and answered once`: `java.lang.AssertionError: assertEquals(expected = PATCH_REVISION, actual = shownBeforeItsAnswer) | | 43 41 expected:<43> but was:<41>`
- test 5: add pendingChanges in replace. Exit 1, `given a declined screen without a component, when a patch is shown, then the component is not left`: `java.lang.AssertionError: assertEquals(expected = emptySet(), actual = harness.showing().changes.leftComponentIds) | | | | | [] | | | [2] | | DocumentChanges(changedNodes=[1, 10], changedComponentIds=[], leftComponentIds=[2]) | Sh`
- test 10: add pendingChanges in holdAside. Exit 1, `given a declined screen without a component, when a pending patch is confirmed, then it is not left`: `java.lang.AssertionError: assertEquals(expected = emptySet(), actual = harness.showing().changes.leftComponentIds) | | | | | [] | | | [2] | | DocumentChanges(changedNodes=[1, 10], changedComponentIds=[], leftComponentIds=[2]) | Sh`
- test 11: leave out pendingChanges. Exit 1, `given two declined screens, when a patch is shown, then a component only the first had is left`: `java.lang.AssertionError: assertEquals(expected = setOf(EXTRA_COMPONENT_ID), actual = harness.showing().changes.leftComponentIds) | | | | | | [11] 11 | | | [] | | DocumentChanges(changedNodes=[1, 10], changedComponentIds=[], leftC`
- test 12: leave out the ids of the document aside. Exit 1, `given one declined screen, when a patch is shown, then a component only it had is left`: `java.lang.AssertionError: assertEquals(expected = setOf(EXTRA_COMPONENT_ID), actual = harness.showing().changes.leftComponentIds) | | | | | | [11] 11 | | | [] | | DocumentChanges(changedNodes=[1, 10], changedComponentIds=[], leftC`
- test 14: count the whole Screen and the newest patch only. Exit 1, `given a patch of 5 MiB shown, when another of 5 MiB arrives, then PatchNotApplied is sent`: `java.lang.AssertionError: assertEquals(expected = PATCH_REVISION, actual = harness.showing().revision) | | | | 43 | | 44 | Showing(revision=44, applied=dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument, changes=Doc`
- test 15: one sum for the session, each patch adds. Exit 1, `given a patch of 5 MiB declined, when another of 5 MiB arrives, then it is held aside`: `java.lang.AssertionError: assertEquals(expected = NEXT_PATCH_REVISION, actual = pending.revision) | | | 44 | 43 PendingDocument(revision=43, applied=dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument, changes=Docume`
- test 16: start the sum again at each whole Screen that arrives. Exit 1, `given a patch of 5 MiB shown and a small Screen declined, when 5 MiB more arrive, then it is refused`: `java.lang.AssertionError: assertEquals( expected = listOf(ConsumerMessage.PatchNotApplied(revision = LAST_PATCH_REVISION)), | | | | | 45 | PatchNotApplied(revision=45) [PatchNotApplied(revision=45)] actual = harness.refusals(), | `

## What I noticed

- Test 4 in its first form passed with its break (exit 0). The test answered the frame by hand, which unblocked the waiting session. `a77f900` makes it check that the whole screen is shown before it is answered.
- The break of test 8 also needs the check of step 5 to use the last shown document. Step 5 alone would still refuse the patch.
- The old test `given a shown screen, when a ScreenPatch arrives, then the answer is unreadable` was removed, because this task replaces that behaviour.
- Four other test files build `Showing` or `PendingDocument` by hand. They now pass `builtBytes`. No assertion changed.
- Test 9 is in `core` from the first pull request and was not touched.

## Skipped

- Device tests and any check on a phone or emulator: the machine has none. No drawing code changed.

## Open questions

- The brief says `PatchNotApplied` is encoded as other reports are, and names `encodeReport`. No such function is in this tree. I send it through `MessageSender` like every report, which encodes in the decoding context.
- `tasks.md` still shows T144 open. It is not in the list of files to change, so I left it.
