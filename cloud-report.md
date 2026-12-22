# Run report: 475-references

## Result

One commit, `71fa285` (`docs(spec): link the references that now cross design files`), on `crew/475-references`, made from `afe75ec6`. It is the last code commit. It has 111 edits in 20 files and adds 127 links.

## How the references were found

I read all 28 files of `design/`, `research.md` and the moved part of `measurements.md` (from "Device checks of server screens" to the end) from top to bottom. I then swept with scripts for above and below, quoted headings, numbered invariants, sections, points, decisions and examples, and `R20` followed by a number.

## Commands

| Command | Exit |
|---|---|
| `python3 .ai/scripts/check-links.py` | 0 (284 relative links, 0 broken) |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| edit script, first run | 1 (one wrong line number; it writes only after every edit matches, so nothing was written) |
| edit script, second run | 0 (111 edits, 20 files) |
| check script: resolve links, reverse the edits, list word changes | 0 |

The scripts are not committed.

The check script resolved every added link, file and heading, with GitHub's anchor rule: 127 checked, 0 bad. Each target heading is unique in its file.

## Only references changed

The check script applied the 111 edits backwards to the new files. The result is byte for byte equal to `afe75ec6`, the set of changed files is the set of edited files, and each file has the same line count. It then compared the words of each old and new string, without the link targets. The only differences are:

- 13 direction words removed, where a link replaced a quoted heading or name followed by "above" or "below", or where a link already stood before "above" (`R20-working-by-change.md:9`)
- "this file's" replaced by "the" in `R20-text-engine-l2b-3.md:308`, because the proposal is not in that file

Quotes and some parentheses around the old headings went with them.

## Links

| File and line | Old words | New link |
|---|---|---|
| R20-child-lambda-drawing.md:5 | of decision 4 on | T141-placing-near-the-viewport.md#owner-decisions |
| R20-one-frame-in-flight.md:44 | examples 1 to 3 | R20-server-rendered-content.md#2-interfaces-and-contracts |
| R20-one-frame-in-flight.md:45 | R20 invariant 8 | R20-server-rendered-content.md#5-invariants |
| R20-one-frame-in-flight.md:48 | examples 1 to 3 | R20-server-rendered-content.md#2-interfaces-and-contracts |
| R20-one-frame-in-flight.md:52 | R20 invariant 1 | R20-server-rendered-content.md#5-invariants |
| R20-scenes-and-threads.md:51 | invariant 13 | R20-server-rendered-content.md#5-invariants |
| R20-scenes-and-threads.md:71 | Invariant 13 | R20-server-rendered-content.md#5-invariants |
| R20-scenes-and-threads.md:94 | invariant 13 | R20-server-rendered-content.md#5-invariants |
| R20-server-rendered-content.md:62 | "T124 part B, the switch-over (#194)" | T124-switch-over.md#t124-part-b-the-switch-over-194 |
| R20-server-rendered-content.md:96 | "T125, app components as holes (#194)" | T125-app-components.md#t125-app-components-as-holes-194 |
| R20-server-rendered-content.md:118 | "T125, app components as holes (#194)" | T125-app-components.md#t125-app-components-as-holes-194 |
| R20-server-rendered-content.md:125 | "T125, app components as holes (#194)" | T125-app-components.md#t125-app-components-as-holes-194 |
| R20-server-rendered-content.md:235 | "T125, app components as holes (#194)" | T125-app-components.md#t125-app-components-as-holes-194 |
| R20-server-rendered-content.md:140 | "Text measured on the device (#194)" | R20-text-measured-on-the-device.md#text-measured-on-the-device-194 |
| R20-server-rendered-content.md:233 | "Text measured on the device (#194)" | R20-text-measured-on-the-device.md#text-measured-on-the-device-194 |
| R20-server-rendered-content.md:324 | "Text measured on the device (#194)" | R20-text-measured-on-the-device.md#text-measured-on-the-device-194 |
| R20-server-rendered-content.md:239 | "Text gate (T123)", "Where it runs" | T123-text-gate.md#text-gate-t123, T123-text-gate.md#where-it-runs |
| R20-server-rendered-content.md:239 | "Text measured on the device (#194)" | R20-text-measured-on-the-device.md#text-measured-on-the-device-194 |
| R20-server-rendered-content.md:241 | "Text laid out by layoutlib (#194)" | R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194 |
| R20-server-rendered-content.md:298 | "Text measured on the device (#194)" | R20-text-measured-on-the-device.md#text-measured-on-the-device-194 |
| R20-server-rendered-content.md:298 | "Text gate (T123)" | T123-text-gate.md#text-gate-t123 |
| R20-server-rendered-content.md:318 | "T125: 9. Validation checklist" | T125-app-components.md#t125-9-validation-checklist |
| R20-text-engine-l2b-3.md:135 | "Waking and fonts for live sessions" | R20-waking-and-fonts.md#waking-and-fonts-for-live-sessions-241-242 |
| R20-text-engine-l2b-3.md:159 | "First slices of L2b" | R20-text-engine-on-foundation.md#first-slices-of-l2b |
| R20-text-engine-l2b-3.md:308 | this file's proposal ("Text laid out by layoutlib (#194)") | R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194 |
| R20-text-engine-l2b-3.md:316 | "An engine of our own on Compose foundation (#194)" | R20-text-engine-on-foundation.md#an-engine-of-our-own-on-compose-foundation-194 |
| R20-text-engine-on-foundation.md:62 | "Text laid out by layoutlib (#194)" | R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194 |
| R20-text-laid-out-by-layoutlib.md:5 | accepted; "An engine of our own on Compose foundation (#194)" below) | R20-text-engine-on-foundation.md#an-engine-of-our-own-on-compose-foundation-194 |
| R20-text-laid-out-by-layoutlib.md:5 | "Text measured on the device (#194)" above | R20-text-measured-on-the-device.md#text-measured-on-the-device-194 |
| R20-text-laid-out-by-layoutlib.md:5 | in "An engine of our own on Compose foundation (#194)" below | R20-text-engine-on-foundation.md#an-engine-of-our-own-on-compose-foundation-194 |
| R20-text-laid-out-by-layoutlib.md:73 | "An engine of our own on Compose foundation (#194)" | R20-text-engine-on-foundation.md#an-engine-of-our-own-on-compose-foundation-194 |
| R20-text-laid-out-by-layoutlib.md:99 | "First slices of L2b" below | R20-text-engine-on-foundation.md#first-slices-of-l2b |
| R20-text-laid-out-by-layoutlib.md:148 | "The compat seam and the layout-only scene" below | R20-text-engine-on-foundation.md#the-compat-seam-and-the-layout-only-scene |
| R20-text-measured-on-the-device.md:5 | "Text laid out by layoutlib (#194)" below | R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194 |
| R20-text-measured-on-the-device.md:151 | "Text gate (T123)" above | T123-text-gate.md#text-gate-t123 |
| R20-text-measured-on-the-device.md:151 | "Results" | T123-text-gate.md#results |
| R20-text-measured-on-the-device.md:165 | R20's examples 1 to 3 | R20-server-rendered-content.md#2-interfaces-and-contracts |
| R20-text-measured-on-the-device.md:166 | "An engine of our own on Compose foundation (#194)", "The compat seam and the layout-only scene" below | R20-text-engine-on-foundation.md#an-engine-of-our-own-on-compose-foundation-194, R20-text-engine-on-foundation.md#the-compat-seam-and-the-layout-only-scene |
| R20-working-by-change.md:9 | -344-346) above. | none, removed the word left beside an existing link |
| R20-probes.md:29 | "Text gate (T123)", "Results" | T123-text-gate.md#text-gate-t123, T123-text-gate.md#results |
| R20-probes.md:33 | "Text measured on the device" | R20-text-measured-on-the-device.md#text-measured-on-the-device-194 |
| R20-probes.md:41 | "Text laid out by layoutlib (#194)", "Evidence" | R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194, R20-text-laid-out-by-layoutlib.md#evidence |
| R20-probes.md:62 | the `HoleMeasurePolicy` bullet | T125-app-components.md#t125-2-interfaces-and-contracts |
| R20-probes.md:70 | the `HoleMeasurePolicy` bullet | T125-app-components.md#t125-2-interfaces-and-contracts |
| R20-probes.md:78 | the `HoleMeasurePolicy` bullet | T125-app-components.md#t125-2-interfaces-and-contracts |
| R20-probes.md:88 | "T125: the intrinsic mark is decided after the render" | T125-app-components.md#t125-the-intrinsic-mark-is-decided-after-the-render-slice-7-275 |
| R20-probes.md:95 | "Compose 1.13.0" above | T125-app-components.md#compose-1130 |
| R20-probes.md:100 | "One frame in flight and a confirmed show" | R20-one-frame-in-flight.md#one-frame-in-flight-and-a-confirmed-show-344-346 |
| R20-probes.md:104 | that section | R20-one-frame-in-flight.md#numbers |
| R21-immutable-collections.md:54 | R20 slice 10 | T125-app-components.md#t125-8-slices |
| T051-producer-and-session.md:33 | R20 example 1 | R20-server-rendered-content.md#example-1-a-screen-with-no-app-component |
| T051-producer-and-session.md:88 | R20 slice 3a | R20-server-rendered-content.md#8-slices |
| T051-producer-and-session.md:89 | R20 slice 3a | R20-server-rendered-content.md#8-slices |
| T051-producer-and-session.md:152 | R20 slice 3a | R20-server-rendered-content.md#8-slices |
| T051-producer-and-session.md:169 | R20 slice 3a | R20-server-rendered-content.md#8-slices |
| T051-producer-and-session.md:179 | R20 invariant 12 | R20-server-rendered-content.md#5-invariants |
| T051-producer-and-session.md:180 | example 1 | R20-server-rendered-content.md#example-1-a-screen-with-no-app-component |
| T051-producer-and-session.md:205 | example 1 | R20-server-rendered-content.md#example-1-a-screen-with-no-app-component |
| T051-producer-and-session.md:232 | example 1 | R20-server-rendered-content.md#example-1-a-screen-with-no-app-component |
| T123-text-gate.md:5 | "Text measured on the device (#194)" below | R20-text-measured-on-the-device.md#text-measured-on-the-device-194 |
| T123-text-gate.md:75 | R20 says | R20-server-rendered-content.md#8-slices |
| T123-text-gate.md:106 | R20 names | R20-server-rendered-content.md#8-slices |
| T124-switch-over.md:9 | R20 example 1 | R20-server-rendered-content.md#example-1-a-screen-with-no-app-component |
| T124-switch-over.md:17 | "Text measured on the device (#194)" | R20-text-measured-on-the-device.md#text-measured-on-the-device-194 |
| T124-switch-over.md:19 | "Text measured on the device (#194)" and "Text laid out by layoutlib (#194)" | R20-text-measured-on-the-device.md#text-measured-on-the-device-194, R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194 |
| T124-switch-over.md:26 | R20 invariant 8 | R20-server-rendered-content.md#5-invariants |
| T124-switch-over.md:26 | section 6 | R20-server-rendered-content.md#6-risks-and-edge-cases |
| T124-switch-over.md:39 | section 8 and "Text measured on the device (#194)", "What replaces the text gate" | R20-server-rendered-content.md#8-slices, R20-text-measured-on-the-device.md#text-measured-on-the-device-194, R20-text-measured-on-the-device.md#what-replaces-the-text-gate |
| T124-switch-over.md:66 | R20 invariant 1 | R20-server-rendered-content.md#5-invariants |
| T124-switch-over.md:68 | R20 invariant 2 | R20-server-rendered-content.md#5-invariants |
| T124-switch-over.md:71 | R20 invariant 3 | R20-server-rendered-content.md#5-invariants |
| T124-switch-over.md:72 | R20 invariant 11 | R20-server-rendered-content.md#5-invariants |
| T124-switch-over.md:73 | R20 invariant 9 | R20-server-rendered-content.md#5-invariants |
| T124-switch-over.md:69 | R20 invariant 4 | R20-server-rendered-content.md#5-invariants |
| T124-switch-over.md:69 | R20 example 1 | R20-server-rendered-content.md#example-1-a-screen-with-no-app-component |
| T124-switch-over.md:70 | R20 invariant 8 | R20-server-rendered-content.md#5-invariants |
| T124-switch-over.md:70 | 2026-12-09 invariant 8 | R20-server-rendered-content.md#5-invariants |
| T125-app-components.md:40 | Example 3 of section 2 | R20-server-rendered-content.md#example-3-a-slot-holding-server-content, R20-server-rendered-content.md#2-interfaces-and-contracts |
| T125-app-components.md:116 | R20 example 3 | R20-server-rendered-content.md#example-3-a-slot-holding-server-content |
| T125-app-components.md:128 | example 3 above | R20-server-rendered-content.md#example-3-a-slot-holding-server-content |
| T125-app-components.md:156 | R20 invariant 8 | R20-server-rendered-content.md#5-invariants |
| T125-app-components.md:157 | example 3 | R20-server-rendered-content.md#example-3-a-slot-holding-server-content |
| T125-app-components.md:208 | example 3 | R20-server-rendered-content.md#example-3-a-slot-holding-server-content |
| T125-app-components.md:210 | example 3 | R20-server-rendered-content.md#example-3-a-slot-holding-server-content |
| T125-app-components.md:212 | example 3 | R20-server-rendered-content.md#example-3-a-slot-holding-server-content |
| T125-app-components.md:241 | example 3 | R20-server-rendered-content.md#example-3-a-slot-holding-server-content |
| T125-app-components.md:161 | R20 invariant 6 | R20-server-rendered-content.md#5-invariants |
| T125-app-components.md:163 | example 1 | R20-server-rendered-content.md#example-1-a-screen-with-no-app-component |
| T125-app-components.md:177 | R20 section 4 | R20-server-rendered-content.md#4-constraints-and-non-functional-requirements |
| T125-app-components.md:198 | R20 as first written | R20-server-rendered-content.md#3-data-flow |
| T125-app-components.md:201 | R20 invariant 8 | R20-server-rendered-content.md#5-invariants |
| T125-app-components.md:244 | R20's examples 2 and 3 | R20-server-rendered-content.md#2-interfaces-and-contracts |
| T125-app-components.md:434 | "Probes" | R20-probes.md#probes |
| T125-app-components.md:452 | examples 2 and 3 | R20-server-rendered-content.md#2-interfaces-and-contracts |
| T141-placing-near-the-viewport.md:44 | invariant 13 | R20-working-by-change.md#invariants-continued |
| T141-placing-near-the-viewport.md:52 | "Reconciling and working by change (#343)" | R20-working-by-change.md#reconciling-and-working-by-change-343 |
| T141-placing-near-the-viewport.md:61 | Invariant 1 | R20-server-rendered-content.md#5-invariants |
| T141-placing-near-the-viewport.md:61 | Invariant 7 | R20-server-rendered-content.md#5-invariants |
| T141-placing-near-the-viewport.md:61 | Invariant 8 | R20-server-rendered-content.md#5-invariants |
| T141-placing-near-the-viewport.md:160 | the drawing interface section below | R20-child-lambda-drawing.md#drawing-interface-for-the-child-lambda-444 |
| T141-placing-near-the-viewport.md:166 | invariant 1 so | R20-server-rendered-content.md#5-invariants |
| T150-stable-layout.md:38 | invariant 18 | T141-placing-near-the-viewport.md#invariants |
| T150-stable-layout.md:88 | invariants 22 to 27 | R20-working-by-change.md#invariants-of-t149 |
| T150-stable-layout.md:96 | Invariants 1, 10, 16 to 21 and | R20-server-rendered-content.md#5-invariants, R20-working-by-change.md#invariants-continued, T141-placing-near-the-viewport.md#invariants |
| T150-stable-layout.md:108 | invariants 17 and 18 | T141-placing-near-the-viewport.md#invariants |
| T150-stable-layout.md:139 | invariant 10 | R20-working-by-change.md#invariants-continued |
| T150-stable-layout.md:139 | invariant 27 | R20-working-by-change.md#invariants-of-t149 |
| T151-layer-per-row.md:45 | Invariants 1, 10, 16 to 21 and 28 to 32 and | R20-server-rendered-content.md#5-invariants, R20-working-by-change.md#invariants-continued, T141-placing-near-the-viewport.md#invariants, T150-stable-layout.md#invariants |
| T152-short-child-loop.md:11 | invariant 10 | R20-working-by-change.md#invariants-continued |
| T152-short-child-loop.md:64 | Invariants 1, 10, 16 to 21 and 28 to 36 and | R20-server-rendered-content.md#5-invariants, R20-working-by-change.md#invariants-continued, T141-placing-near-the-viewport.md#invariants, T150-stable-layout.md#invariants, T151-layer-per-row.md#invariants |
| research.md:653 | invariant 12 | design/R20-working-by-change.md#invariants-continued |

## Left because the target is in the same file

Counts per file, from a script with a hand-made list of the uses of "above" and "below" that are quantities (such as "above 1"). The counts are approximate. "Directions" is above and below that point at text (in `measurements.md`, also "the next part"). "Quoted" is a quoted name of a heading of the same file. "Numbered" is a section, point, item, finding or invariant number of the same file. Slice, step, test and probe numbers are not counted.

| File | Directions | Quoted | Numbered |
|---|---|---|---|
| R16-scale-and-build-performance.md | 12 | 0 | 0 |
| R19-problem-message.md | 6 | 0 | 8 |
| R2-plugin-order.md | 8 | 0 | 0 |
| R20-child-lambda-drawing.md | 0 | 0 | 0 |
| R20-first-open-viewport.md | 0 | 0 | 0 |
| R20-one-frame-in-flight.md | 2 | 1 | 1 |
| R20-probes.md | 1 | 0 | 2 |
| R20-scenes-and-threads.md | 6 | 0 | 5 |
| R20-server-rendered-content.md | 3 | 11 | 37 |
| R20-text-engine-l2b-3.md | 6 | 3 | 18 |
| R20-text-engine-on-foundation.md | 4 | 1 | 0 |
| R20-text-laid-out-by-layoutlib.md | 3 | 0 | 0 |
| R20-text-measured-on-the-device.md | 8 | 1 | 0 |
| R20-waking-and-fonts.md | 2 | 1 | 17 |
| R20-working-by-change.md | 5 | 0 | 28 |
| R21-immutable-collections.md | 3 | 0 | 0 |
| R4-fragments-and-manifest.md | 2 | 0 | 0 |
| R5-build-tool-plugins.md | 5 | 0 | 0 |
| R7-consumer-renderers.md | 0 | 0 | 0 |
| T048-server-bridge-kinds.md | 2 | 0 | 4 |
| T051-producer-and-session.md | 1 | 3 | 16 |
| T123-text-gate.md | 4 | 9 | 1 |
| T124-switch-over.md | 3 | 0 | 1 |
| T125-app-components.md | 14 | 3 | 12 |
| T141-placing-near-the-viewport.md | 7 | 2 | 13 |
| T150-stable-layout.md | 5 | 0 | 0 |
| T151-layer-per-row.md | 1 | 0 | 1 |
| T152-short-child-loop.md | 0 | 0 | 0 |
| research.md | 6 | 0 | 1 |
| measurements.md | 7 | 0 | 0 |

## Left as it was, already wrong or unclear before the split

- `R20-waking-and-fonts.md:19` names "Constraints and non-functional requirements" for a 2026-11-21 measurement. The old file had three headings with that name, and none of them holds the quoted words "one or two dispatches per idle scene, no render".
- `T048-server-bridge-kinds.md:236` says "R16 line 972". Line 972 of the old file is about a module of 3,000 source files, not about bridge functions.

## Skipped

The Gradle build of the common rules. The brief says nothing is built, and only Markdown changed.

## Noticed and not changed

- `R20-working-by-change.md` has the heading "Invariants (continued)". The first invariants are now in `R20-one-frame-in-flight.md`. Changing a heading would change its anchor.
- `measurements.md:1276` has "repair below" inside the text of a link to another file. It already leads to the right place.
- "two-trees" rules and invariants in `R20-working-by-change.md` name a design that has no section in the old `research.md`.

- `LayoutlibTextEngineReplayTest.kt:16` (`producer-text-layoutlib`) cites "Tests that replace T123" in `research.md`. That text is now in `design/R20-text-laid-out-by-layoutlib.md`. Code is out of scope.

## Open questions

- A quoted heading followed by "below" or "above": I replaced both with the link, so the sentence does not point the wrong way. Keeping the word would be the other reading of "change nothing else".
- References that name a design with its own file (`T125 step 3`, `T150's test 4`, `T141's 21`, `R18`, "as T151", "#242's invariant 2", slice and probe numbers) stay as they are, since the name still leads to the file. `R20` and `T149` numbers are linked, since no file has that name.
- A bare number that now lives in another file (invariant 10, example 3) is linked in each sentence that uses it, not only the first one.
