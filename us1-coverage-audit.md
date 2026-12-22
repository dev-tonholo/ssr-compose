Crew role: reviewer · Dispatched by: engineering-manager · Item: #35 (which promises of User Story 1 have no test)

# Goal and why

Epic #35 closes when User Story 1, "The server renders a screen", is done. Before that we need to know which promises of the story no test protects. You read and run tests. You change nothing except the report.

# Base

`main` at `32636dd5`. You change nothing, so you have only the report branch, `crew/report-us1-coverage-audit`.

# What to check

In `specs/001-consumer-catalog-bridge/`:

- `spec.md`: the four acceptance scenarios of User Story 1, and every functional requirement and edge case that User Story 1 needs. Find them by following the requirement numbers named in the `[US1]` tasks of `tasks.md`, then read each requirement in full.
- `contracts/messages.md`: rules 1 to 14, with their letters. `contracts/producer-api.md` and `contracts/consumer-api.md`: every sentence that promises a behaviour the story uses.

Leave out what is known to be missing, and list it in one line each: the switcher (T127), fonts (T128), load (T129), patches (T143 and T144), device numbers (T145, SC-017 to SC-021) and live resize of an open screen (#340). Leave out promises about app composables, callbacks and the build tools, which belong to other stories.

# How

For each promise, find the test that would fail if the promise broke. A test that only touches the code does not count. Read its assertion. When you doubt it, break the code, run that one test class, keep the result, and undo the break with the reverse edit. Do at least 15 such breaks, on the promises that matter most to a user: a screen that is wrong, frozen, blank or shown at the wrong time.

Give each promise one mark:

- held: a test fails when it breaks. Name it at `path:line`.
- half held: a test covers part of it. Say which part is open.
- not held: no test. Say what a user would see if it broke, and describe the smallest test that would hold it, with its name in the form `given X, when Y, then Z`, its module and the fixture to use.
- not true: the code does something else. Show it with a run. This is the most valuable find.

Before you mark something "not held", search in `consumer`, `producer`, `contract-tests`, `core` and `samples`, in every test source set, also `androidDeviceTest`. Then try to prove yourself wrong once more.

# Report

`cloud-report.md`: first the "not true" list, then "not held" with the worst for a user first, then "half held", then a table of the held ones with one line each. Then the breaks you ran, with the assertion that failed. At the end, what you did not check.

# Out of scope

Writing the missing tests, fixing code or documents, style remarks.
