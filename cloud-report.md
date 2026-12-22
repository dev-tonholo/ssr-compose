CHANGES REQUESTED

Review of `docs/194/contract-text`, head `26f6adcc`, base `32636dd5`. One medium finding, the rest minor. Paths starting with `contracts/` or `quickstart.md` are under `specs/001-consumer-catalog-bridge/`.

## Findings

### 1. Medium: a note calls something that works "not built yet"

`contracts/consumer-api.md:50`. The bullet now starts with "Not built yet (T128):", and the note covers every sentence in it, including "Text with no family is drawn with the library's own Roboto." That works today. A developer would read that server text without a family name is not drawn yet. The server's bundled Roboto text is sent without a family, so this is the normal case.

Proof: `consumer/.../internal/document/DocumentFonts.kt` returns the bundled Roboto for a null name. `./gradlew :consumer:jvmTest --tests '*DesktopBundledFontsTest'` exits 0, 2 tests, 0 failures, one of them "given no family name, when each face is measured, then it matches its Roboto file".

Fix: move the sentence out of the noted bullet, or end the bullet with "Text with no family is drawn with the library's own Roboto today."

### 2. Minor: `sceneTaskLimit` is still listed as a property of `ProducerLimits`

`contracts/producer-api.md:82`. "`ProducerLimits` also has ... `sceneTaskLimit` (1 second by default)." `ProducerLimits.kt` has no such property and nothing in `producer/src` names it, so `ProducerLimits(sceneTaskLimit = ...)` does not compile. The worker added the note only in a later bullet, although their table claims this one.

Fix: add "(`sceneTaskLimit` is not built yet)" here.

### 3. Minor: a missed sentence about required slots with arguments

`contracts/producer-api.md:98`. "When the slot is required, the component cannot be placed. Its bridge function exists ..." This holds only for a slot with one text argument. For any other arguments no bridge function is created, and the error is the general "cannot get a bridge ... not supported yet".

Proof: a throwaway test of `toBridgeParameter()` on a required slot printed `[Text] -> kind=SlotOfText`, `[Whole] -> null`, `[Text, Text] -> null`.

Fix: "Its bridge function exists when the slot passes one text; other shapes get no bridge yet (T076)."

### 4. Minor: task numbers in two notes do not name the task that builds the thing

- `quickstart.md:149` says "(T093, T094)" for "the sample server has no catalog of version 2 or 3". `tasks.md` builds catalog 2 in T069 and catalog 3 in T079. T093 confirms `catalogV1`, adds the command line argument and `MixedScreen.kt`. Fix: "(T069, T079, T093, T094)".
- `contracts/producer-api.md:79` says "(T125 slice 11 part B)" for the ignored `DeviceChanged`. T097 is the task that handles it, and `quickstart.md` section 6 names T097. Fix: "(T097, T125 slice 11 part B)".

### 5. Nits

- `quickstart.md:139`: "Not built yet (T075, T079, T080)" can read as if server content in a slot does not work. It does. "The sample screen for this step is not built yet" says it better.
- `contracts/messages.md:80`: "An action ID is a short text the producer assigns" has no note. The producer assigns none today (`callbacks = emptyMap()` in `ScreenReader.kt`, T067).
- `contracts/producer-api.md:112`: the two screens pass callbacks with no argument, which are not built (T065, T066), with no note.
- `docs/limitations.md` still says "Last reviewed: 2026-12-13".

## The points to look at first

1. Changed sentences against the code: one wrong note (finding 1). The others I checked hold. For callbacks, a throwaway consumer compile of `onPayClick: () -> Unit` ended in `COMPILATION_ERROR` "its type is not a supported value, choice, list or composable slot". This answers the worker's open question 3. `ImmutableList` I checked by reading only: `ParameterKindMapper.kt` accepts only `kotlin.collections.List` (the probe's classpath had no immutable collections).
2. The limit of #268 is gone. `ScreenReaderTest` and a throwaway probe (unplaced text, scroll, app component and app component with a slot, all omitted) exit 0. With the `isPlaced` return in `ScreenReader.kt` removed, both fail with `AssertionFailedError` (`ScreenReaderTest.kt:137` and the probe), 12 tests, 2 failed. The line was put back.
3. Task numbers: finding 4. "research.md slice 3a" for the watchdog is right that `tasks.md` has no task for it.
4. Rules 3b, 3f and 13, the paragraph above rule 1, the pending paragraph and the resizing text are not in the difference.
5. Six files read once: findings 2, 3 and 5. The worker's "code may be wrong" item 1 holds by reading: `Conversation.decode` decodes before it asks the trigger budget.
6. No em dash or bold lead-in in the added lines. Text is plain.

## Other checks

- Scope: `git diff --stat 32636dd5` shows the six Markdown files only. No ADR, `tasks.md` or code changed. The part 2 ADR notes in the worker's report were not verified again.
- Commits: six, one line each, no trailer. `python3 .ai/scripts/check-links.py` exits 0 on each commit (284 links, 0 broken). `python3 .ai/scripts/sync-agents.py --check` exits 0 on the head.
- Gradle: only the targeted tests above, since no code changes. The full check and the quickstart commands were not run again.
- All probes and the one break were undone; `git status` was clean before this report.

## Open questions

None.
