Crew role: worker · Dispatched by: engineering-manager · Item: docs-116-118-115-repair

# Repair three deliveries of texts (#116, #118, #115)

## Goal and why

Three branches with documents were reviewed and each needs corrections before its pull request. Do all findings of the review, medium, minor and nit, except the ones named below.

## Size and reason

Small. Only text changes, each named with file, line and wording in the review.

## Skills

`build-and-verify` for the commands you write into a document. Follow the rules in `common.md` on writing.

## Facts and decisions

- The review: `git fetch origin crew/report-docs-116-118-115-review`, then `git show FETCH_HEAD:cloud-report.md`. It has one part per branch.
- The branches: `docs/116/catalog-adrs` (5cebae0), `docs/118/registry-and-build-skill` (bb47abd), `docs/115/editor-setup` (bd3b5a2). All three started on `fb75ea90`. Rebase each onto `725bf09b2` (`main`) first, and push it with `--force-with-lease`. This is the only case where you may force a push, and only on these three branches.
- Fold your corrections into the one commit of each branch, so that each branch has one commit with its old message.
- Row 1, finding 10 is about ADR 0003, which this branch adds. Correct it there. Two branches on their way to `main` add number, flag and list parameters to the created bridges. Choices and lists of choices stay open (T048). So write only what stays true with both: "Choice parameters are not built yet (T048)."
- Row 1, finding 9: leave the date, and say in the ADR that ADR 0036 made the desktop target part of the library later.
- Row 2, finding 6: leave it, and name it in your report.
- Row 3, finding 5: leave it.
- Row 3, finding 1 and 2: say that choice enums are not built yet (#52), and that the check list waits for the catalog tasks (#51), the choice enums (#52) and a sample that uses a created bridge (#74).
- Check each statement you write against the code or the file you name. A wrong sentence in an accepted ADR cannot be corrected after the merge.

## Files to change

Only the files that the three branches already change, and generated copies: when you change `.ai/`, run `python3 .ai/scripts/sync-agents.py` and add what it writes.

## Commands

- `python3 .ai/scripts/check-links.py`, `python3 .ai/scripts/sync-agents.py --check` and `python3 .ai/scripts/lint-roles.py .ai/agents` on each branch, exit 0 each.
- `./gradlew :contract-tests:testAndroidHostTest :consumer:testAndroidHostTest` and `./gradlew -p build-logic test` once, since row 2 names them now. Exit 0 each.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

Each finding is done or named above as left out. Each branch has one commit on `725bf09b2`, and the three checks pass on it.

## What could go stale

Search `docs/`, `specs/` and `.ai/` for each sentence you correct, since the wrong form may stand elsewhere too. Name such places in the report and do not change them.

## Out of scope

Code, `tasks.md`, other ADRs, pull requests.

## When stuck

If a finding and the code disagree, follow the code and say so in the report.

## Report

As `common.md` says, `crew/report-docs-116-118-115-repair`: for each finding what you wrote, and the head of each branch.
