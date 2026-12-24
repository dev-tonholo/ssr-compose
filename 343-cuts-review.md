# What to review for #343, the two cuts together

This file adds the five values to `review-delivery.md`, which holds your task and the shape of your report.

- Item briefs: `343-changed-positions.md` (first commit) and `343-next-frame.md` (second commit). The reports of the workers are on `crew/report-343-changed-positions` and `crew/report-343-next-frame`.
- Work branch: `crew/343-cuts`. Head: `5fbaa48e`. Base: `fb75ea90` on `main`.
- Your report branch: `crew/report-343-cuts-review`.

The engineering manager added two things to the first commit after its report: the test "given children reconciled before, when one of them changes, then the new list names only its position" in `DocumentReconcilerTest`, and a shorter KDoc of `ReconciledNodes`.

# Look at these first

1. `ReconciledNodes` and `PlacedLayout`: can the layout ever trust positions that belong to another list, and so keep an old row on the screen? Follow at least these cases through `SessionDocuments`, `AppliedDocument.asConfirmed` and `withEveryComponentMeasured`: a pending document that is confirmed and then followed by a shown one, a pending document that is dropped, a problem that replaces a screen and the screen that clears it, a switcher that changes its variant, and a list in the slot of an app component. Write a probe that sends random documents, some of them pending, through a real `ConsumerSession` or `SessionDocuments` and compares what the layout holds with the document. Change nothing in the repository for it.
2. The same class for a list with one position changed out of 10,000, and for the memory it keeps: which objects does the newest list hold, and does it hold any older list or node?
3. `HandledEffect.android.kt`: can a revision be left without its acknowledgement for good, or get two? Think of `drawn` that is already complete when the effect starts, of a second draw of the same revision, of a revision that changes between the draw and the callback, and of an `onHandled` that changes in between. The producer waits for each acknowledgement, so a lost one stops the screen (rule 13 in `contracts/messages.md`).
4. Accepted by the engineering manager, so not a finding: when the app is hidden exactly between the draw and the callback, that one acknowledgement still leaves. Say in one sentence if you see an effect of it that is worse than one more `Screen` in the app's memory.
5. The device tests cannot run on your machine. Read them as code. The engineering manager runs them and their breaks on a phone.
6. Is there anything in this difference that the item does not need?
