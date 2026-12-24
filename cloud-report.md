PASS

Second look at `docs/372/acceptance-results`, head `13e73dad8f263fe02ae8a60f1c5e83f4aa4edea0`, base `725bf09b2`. The medium finding and the eight minor points of the first review are done. One new sentence is wrong (minor, finding 1). Nothing critical, major or medium.

Paths below are under `specs/001-consumer-catalog-bridge/`.

## The points of the first review

| Point | Done | Where |
|---|---|---|
| Medium, SC-018 marked met as a whole | yes | The table has one row for memory, one for the pending count ("by design, not measured") and one for `row-on-top-16` ("no"). The intro, `contracts/messages.md` and T145 match, and T145 leaves both gaps open. |
| Minor 1, SC-019 not run again | yes | `design/R20-sending-only-what-changed.md`, row "SC-020 is newer". See finding 2. |
| Minor 2, the owner's yes | yes | `measurements.md` and the design both give 2026-12-24. Taken from the brief, not checked in the repository. |
| Minor 3, SC-017 at 16 ms | yes | 7.8 ms, 10.0 to 10.2 ms, 16.2 ms and 8.12 ms match the checkpoint. |
| Minor 4, figures per document | yes | 120 rows matches 240 documents. 260.3 and 299.9 ms come from the saved logs, as the brief says. |
| Minor 5, server revision | yes | Named as `6075206d` with the new probe screen. |
| Minor 6, the confirmed form | yes | The SC-020 section now says what preparing includes. See finding 1. |
| Minor 7, commands | yes | New "Commands" table. See finding 3. The log patch and the R8 change are still only described. |
| Minor 8, old figures | yes | `research.md` is updated and the design has a paragraph with the new figures. Line 11 of the design and the ADR draft near line 813 still give only 225.7 ms. |

## Findings

### 1. Minor: the one-row figure does not contain a confirmed form

`design/R20-sending-only-what-changed.md:440` (new): "94.7 ms to decode and 118.4 ms with the confirmed form for one changed row of 1,000".

The confirmed form is built only for a pending document (`DocumentReconciler.kt`, `if (pending) ... asConfirmed()`). `single-row-1000` changes only the text of one row, and its KDoc says the size stays the same (`ProbeScreens.kt`, `SingleRowScreen`). By rule 3b such a document is not pending once the components have reports. The record agrees: 120 documents for 120 changes. So 118.4 ms has no confirmed form in it. The same holds for 116.2 ms. A reader who plans T143 would think the cost of the confirmed form is already counted.

This is from reading the code and the record. No build or phone run was allowed, so the logs could settle it.

Fix: write "118.4 ms to decode and prepare one changed row of 1,000, a document that needs no confirmed form". The row "SC-020 is newer" (line 667, "with the confirmed form counted") could say the same.

### 2. Minor: the start condition row is now only partly true

`design/R20-sending-only-what-changed.md:667`. The row asks for a run on the revision that met SC-017 and SC-019. Its state is "Done for SC-017", and SC-019 did not run again. The text above the table says slice 1 does not start if one row is not true. The reader cannot tell if this row holds. Fix: say whether it counts as true and why, or leave SC-019 open before slice 1.

### 3. Minor: "every case" in the Commands section

`measurements.md`, "Commands": "`samples/scripts/run-update-matrix.sh` ran every case over USB". The table has no SC-017 row, and the SC-017 runs were 40 s with a trace. Fix: say "every case below", and point to the checkpoint for SC-017.

### Nit

`contracts/messages.md:136` says the screen "never shows". The measurement says it did not show within 125 s.

## Checks

The diff from `a5c50c27` to the head changes five documents and no code. The new numbers agree with the other places they appear. The values in the Commands table match the variables the script and the sample server read, and the run counts in the text. The head has two commits over the base, each with a one line message, no trailer, and the same author and committer.

## Commands

- `python3 .ai/scripts/check-links.py` on the head: exit 0, 292 links, 0 broken.

## Skipped

Every build, test and phone run, as the brief says.
