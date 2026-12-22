Crew role: system-architect · Dispatched by: engineering-manager · Item: #345 (design of the message that sends only what changed, tasks T143 and T144)

# Goal and why

Mode: design. When one line of a 1,000-row screen changes, the server sends the whole screen again, about 355 KB. Decoding it takes the slowest supported phone about 226 ms, and the limit of SC-020 for decoding and preparing is 50 ms. The way out that the spec names is to send only what changed. Write that design now, on paper, so that the code can start on the day it is allowed.

The code is not allowed yet. `specs/001-consumer-catalog-bridge/tasks.md` keeps T143 and T144 behind a condition: SC-020 still fails once SC-017 and SC-019 are met. You change nothing of that condition.

# Size

Large: a new wire message, both libraries, and the rules of ADR 0039.

# Skills

`system-architecture` first. `build-and-verify` only if you run a small throwaway measurement.

# Base

`main`, newest commit. Name it in the report. You push no work branch, only the report branch `crew/report-345-patch-design`, with the design in `cloud-report.md`.

# Facts

- Measured on the Moto G6, release build, `rows-1000`, one change each second (`specs/001-consumer-catalog-bridge/measurements.md`, "SC-020 release checkpoint, Moto G6"): frames of 354,341 to 356,345 bytes, median 225.7 ms to decode and 20.6 ms to reconcile, both off the main thread. So a design that only makes decoding free still has 20 of the 50 ms used.
- `data-model.md` (`Screen` message, `DocumentNode`) and `contracts/messages.md` hold the rules that a document keeps. `core` checks them while it decodes. A patched document must keep all of them, also those that need the whole tree, for example unique ids and the depth limit.
- `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md`: one frame at a time is out. The consumer answers each `Screen` with one `ScreenApplied(revision, shown)`, after the reports for that revision. Once the producer reads `shown = true`, the consumer holds exactly that revision, in its confirmed form if it was pending.
- After `shown = false` for a document that did not match, the consumer holds that revision as it was sent, with `measured = false` where the producer wrote it.
- After `shown = false` because a problem replaced the screen, the consumer holds nothing. The wire does not tell this case from the one above.
- After a `shown = true` that the producer cannot match, the consumer holds the confirmed form, while `FrameNumbering.lastFrame` of the producer still holds the form it sent. A patch must start from the confirmed form.
- Node ids are the semantics ids of the server's scene. Check when an id stays, when it changes, and if one can come back for another node.
- `DocumentReconciler` on the consumer already keeps the objects of unchanged subtrees, and the drawing depends on that identity (`research.md`, "T149" and "Stable layout when nothing moves").
- The wire format is JSON today. Whether another codec comes is a different question (#349). The patch must not depend on the codec.
- The branches `perf/346/show-when-queued` and `perf/346/measure-on-arrival` change when the consumer answers and shows. Design for the state after both, and say where it matters. Their design is `346/design.md` on the branch `crew/cloud-briefs`.
- The branch `feat/340/viewport-route` lets the producer resize an open screen. A resize can move every node.

# Questions the design must answer

1. The message: its name, its fields, and how it names the document it starts from. What is one change: a new node, a removed node, a moved child, a changed field, a changed subtree? Choose the smallest set that covers the real cases, and show each one with a small example. Two examples must be complete: one text of a 1,000-row screen changes, and one row is added at the top.
2. The producer: how it finds the changes between two documents, what that costs for 1,000 and 10,000 rows, and when it sends the whole screen instead. Give the rule with its reason: for example the size of the patch, a resize, a new screen, or a doubt about what the consumer holds.
3. The base: when does the producer know for certain what the consumer holds? Go through each case under "Facts", a reconnect, a retry, a catalog problem, and a message that was refused.
4. The consumer: how it applies a patch without walking the whole screen, keeps the identity of what did not change, checks the document rules, and finds a base that does not fit. Say what it does then and what the user sees. A wrong picture that nobody notices is never allowed.
5. The gain: what is left of the 226 and 20.6 ms, by step. Say what you measured, what you worked out from other numbers, and what nobody knows yet. If the reconciling step alone can still break the limit, say what it needs.
6. Pending documents: can a patch carry a pending document, and can it start from one?
7. Old and new library versions: how does each side know that the other understands patches? Look at the handshake and at the rules for compatible changes in the constitution and the contracts.
8. Limits: the size and count limits of `messages.md` for a patch, and what a hostile producer or consumer can do with it.
9. The slices: each one small enough for one pull request of at most 1,200 lines, with its tests, the break for each test, and the files. The first slice should prove the riskiest claim.
10. What must be true in the results of SC-017, SC-019 and SC-020 before the first slice starts, in one table that a person can check.

You may run a throwaway measurement on the desktop, for example decoding a whole 1,000-row screen against a patch of one row. It shows a ratio and not the times of the phone. Commit none of it. Put its code in the report.

# Rejected ideas to write down

At least: compressing the whole document, a binary codec instead of a patch, sending the changed rows as whole subtrees only, and a hash of the document on every message. One or two sentences each, with the reason.

# Done

The report holds the design with these parts: boundaries, messages with their fields, data flow, invariants with the test that holds each, risks with what is proven and what is not, rejected ideas, slices, a validation checklist, the text to land in the spec, the contract and a new ADR (the ADR number is left open), and a list of decisions for the owner, each with your recommendation and its cost.

# Out of scope

Code, the condition in `tasks.md`, the choice of a codec, the server's CPU and memory that #345 also names. Say in two sentences what a patch does and does not do for those two.

# When stuck

If two rules of ADR 0039 or of the contract make a patch impossible in a case, do not bend them. Say which two, in which case, and send the whole screen there.
