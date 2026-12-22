Crew role: worker · Dispatched by: engineering-manager · Item: #194 (repair after the review of the contract documents)

# Goal and why

A review of your branch's six commits found one note that says "not built yet" about something that works, and some smaller mistakes. Developers trust these documents, so fix them before they go to `main`.

# Size

Small: sentences in five Markdown files.

# Skills

None beyond the common rules: nothing is built.

# Base

Branch `docs/194/contract-text`, head `26f6adcc`, six commits on `main` at `32636dd5`, one per document. Your branch: the same one. Fold each fix into the commit of its document with `git commit --fixup=<sha>` and `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 32636dd5`, and push with `--force-with-lease`. It ends with the same six commits and messages.

# Findings

The report is in the branch `crew/report-docs-audit-review`, file `cloud-report.md`. Read it. Check each finding against the code before you change the text. Files are in `specs/001-consumer-catalog-bridge/` unless said otherwise.

1. `contracts/consumer-api.md:50`: the note "Not built yet (T128)" covers the whole bullet, also "Text with no family is drawn with the library's own Roboto", which works. Keep that sentence outside of the note.
2. `contracts/producer-api.md:82`: `sceneTaskLimit` is listed as a property of `ProducerLimits`. It does not exist. Say so there.
3. `contracts/producer-api.md:98`: "Its bridge function exists" is true only for a required slot that passes one text. Any other arguments give no bridge yet (T076).
4. `quickstart.md:149`: the sample's catalogs 2 and 3 are built in T069 and T079. T093 and T094 are the other parts of that step. `contracts/producer-api.md:79`: the task that handles `DeviceChanged` is T097.
5. `quickstart.md:139`: the note can read as if server content in a slot does not work. It does. Only the sample screen for this step is missing.
6. `contracts/messages.md:80`: the producer assigns no action ID today (T067).
7. `contracts/producer-api.md:112`: the two example screens pass callbacks with no argument, which are not built (T065, T066).
8. `docs/limitations.md`: the "Last reviewed" date is 2026-12-13. This branch reviewed the whole file, so set 2026-12-21.

For each task number, open `tasks.md` and check that the task builds that thing.

# Checks

- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check` exit 0
- `git range-diff 32636dd5..26f6adcc 32636dd5..HEAD` shows only these changes
- `git diff --stat 32636dd5` shows the same six Markdown files

# Out of scope

Rules 3b, 3f and 13 of `messages.md`, the paragraph above rule 1, the paragraph of `consumer-api.md` on when a pending document is shown, everything on resizing, `research.md`, `tasks.md`, any ADR.

# When stuck

If a finding is wrong, leave the sentence and show the code that proves it.
