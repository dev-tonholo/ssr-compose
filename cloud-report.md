# Run report: 345-land-design

## Result

The design is in `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. SC-020, `research.md` and `tasks.md` point the same way. Only Markdown changed. Nothing was marked done.

Branch `docs/345/patch-design`, from `9aaa610acb795737d6fe3f8f685c1998ca2d1c37`. Last commit: `c41c9d5`.

| Commit | Subject |
|---|---|
| `0f82771` | docs(spec): design the patch message that sends only what changed |
| `ecc0f9f` | docs(spec): say which update SC-020 measures |
| `c41c9d5` | docs(spec): give T143 and T144 the slices of the patch design |

The diff is 699 lines added and 4 removed, in 4 files.

## Commands

| Command | Exit code | Result |
|---|---|---|
| `python3 .ai/scripts/check-links.py` | 0 | 286 links, 0 broken. It does not read `specs/`. |
| A throwaway script that resolves each relative link and anchor in the four changed files, outside code blocks | 0 | 133 links, 0 broken |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | Clean |
| `git diff --stat 9aaa610a..HEAD` | 0 | The 4 files above |
| `grep -rn` for the em dash character in the new file | 1 | Nothing found |

## Where each section of the working paper went

| Paper section | Where it is now, or why it is out |
|---|---|
| Head and summary | Status paragraph and "Why". The run's story is out. |
| 1. Boundaries | "Boundaries". The remark about the text of T143 is out, since T143 is rewritten. |
| 2. Messages | "The two messages", with both examples and the types. "What counts as one change". |
| Examples "the other cases, small" | The slot case is kept. The other three fragments are out, the table says the same. |
| 3. Data flow | "Data flow". |
| 4. When the whole screen is sent | "When the whole screen is sent". The cost table went to "Figures". The name of an old branch is out. |
| 5. What the device holds, clashing rules, node ids | "What the device holds" and "Node ids". |
| 6. The consumer without a walk | "The device's indexes". |
| 7. The gain | "Figures", split into measured on the phone, measured on a desktop and worked out. |
| 8. Limits and hostile sides | "Limits", "A hostile producer", "A hostile consumer". |
| 9. Pending documents | End of "What the device holds". |
| 10. Old and new versions | The first paragraph of "The two messages", only choice 3. The codec condition is under "Start condition". |
| 11. Constraints | Out. Each number is in SC-020, "Figures" or "Limits", and the rest restates the constitution. |
| 12. Invariants | "Invariants". Number 10 (contract version 2) is out. |
| 13. Risks | Out as a table. The open claims are in "Figures" and slice 1, the `key(...)` and plain `Column` notes in "Node ids". |
| 14. Rejected ideas | "Rejected ideas", one line each. |
| 15. Slices | "Slices". The test for contract version 2 is out, so slice 5 has 11 tests. |
| 16. Before the first slice | "Start condition", with the current state. |
| 17. Validation checklist | Out. It is for the review of the deliveries. Its points are in "Data flow", "Limits", "Invariants" and "Slices". |
| 18. Text to land | "Texts for the contracts", the last section, copied by script. |
| 19. Decisions for the owner | Each choice and its reason, where it applies. |
| 20 to 22, appendices | Out: the run, the raw figures, the prototype, the probe's code, answered questions. |

In "Texts for the contracts", these differ from the paper:

- The sentence for contract version 2 is out, and the ADR's decision names only version 1 (choice 3).
- The note that `spec.md` needs no change is out, since it changed.
- The blockquote marks became code blocks, so that links written for other files do not break in the design folder. The wording is the same.

## Facts I corrected

| Paper | On `main` now |
|---|---|
| Newest SC-017 median is 27.4 ms (T150) | 22.78 ms, and 23.99 ms at the 95th percentile (T152) |
| Slice 3 needs both `perf/346` branches merged | The confirmed show once its report is queued is on `main`. `perf/346/measure-on-arrival` is not: there is no `ConsumerSession.shownDocument`. The base check reads the shown state, and slice 3 needs only slice 2. |
| SC-019 time, 140.6 to 160.1 ms | Same figure, now marked as older than the change of rules 3b and 3f |
| The SC-020 run stands for one changed row | It ran on `rows-1000`, which changes the ticker above the rows. The start condition says it is not known for one row, and asks for that. |
| Decode of 225.7 ms is current | It is also older than the JSON decoder change `2107c848`, which is not in `683103dd` |
| T145 adds the patch ADR, the design lands it with slice 5 | `tasks.md` now has it in T143 with slice 5, in one place |
| Tests of `producer` do not compile | Fixed on `main`. It is not part of the design. |

## Skipped

- The Gradle check, because only Markdown changed.
- Anything on a phone. The desktop figures and the node id probe are taken from the paper and were not run again.

## Noticed and not changed

- `measurements.md`, "SC-020 release checkpoint", says `rows-1000` ran "with one row changing each second". The SC-017 section of the same file says the change is the top ticker, not one of the rows.
- `design/R20-working-by-change.md` (near line 155) repeats SC-020 in its old, shorter words, inside a dated T149 design. `design/T152-short-child-loop.md` and `research.md` say a patch would not remove the child loop, which was about the loop before T152. I left these records as they are.
- `contracts/messages.md`, "Release performance evidence", is still true. Its new text is in the design, for when the code lands.
- I pushed the work branch once after the third commit, not after each commit.

## Open questions

| Question | Choice I took |
|---|---|
| Slice 1 goes on at 30 ms or less and stops over 50 ms. What happens between? | Kept as the paper has it |
| Is `perf/346/measure-on-arrival` still coming? | Wrote the design for `main` as it is |
| Should `measurements.md` be fixed about what the SC-020 run changed each second? | Not touched, it is outside the brief |
| T143 and T144 now depend on each other in turn (slices 1, then 2 and 3, then 4 and 5). Should they be split into more tasks? | Kept both numbers, as the brief asks |
