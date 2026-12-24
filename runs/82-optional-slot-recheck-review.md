# Second look at 82-optional-slot-with-values

You are an independent reviewer for the ssr-compose repository. You did not write this delivery. This is a short second look, not a full review.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/82/optional-slot-with-values:refs/remotes/origin/feat/82/optional-slot-with-values crew/report-82-optional-slot-with-values-review:refs/remotes/origin/crew/report-82-optional-slot-with-values-review crew/report-82-optional-slot-repair:refs/remotes/origin/crew/report-82-optional-slot-repair`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both, with the changes below.
3. The values your task needs:
   - item brief: `82-optional-slot-with-values.md`, and the repair brief `82-optional-slot-repair.md`
   - work branch: `feat/82/optional-slot-with-values`
   - head: 62b10007af9e89fb2d3c6dec404aed37aa5944db
   - base: b9eaa4677082ce5a68320fbf16d16bafac973672. The delivery is the two commits on top of it. The repair is folded into the second one.
   - review name: `82-optional-slot-recheck-review`, so your report branch is `crew/report-82-optional-slot-recheck-review`

The skill for this review: `build-and-verify`.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The build plugins and the TestKit home need it too.

# What to check

1. Finding 1 of the first review: no component inside the limits ends in an internal compiler error. Limits: 118 parameters, and 10 arguments for one required slot. Try the shapes of the table in the first review again, and more: 118 slots with 10 lists of each of the four kinds, the longest names the catalog allows (64 characters for the component, its parameters), a bridge package of 255 bytes, 118 slots of which some are optional without arguments, and slots mixed with lists and callbacks. The bound is on the number of arguments of one slot, not on the sum. Say if you find a shape inside the limits that does not compile.
2. A component over the limit gets the "cannot get a bridge" error and nothing else that is wrong for it.
3. The new shape in `BridgeLimitsTest` turns red with `MAX_SLOT_ARGUMENTS = 12`.
4. The texts: `docs/limitations.md`, `contracts/producer-api.md`, `research.md` R8b and `design/R16-scale-and-build-performance.md`. Every changed sentence is true, and no other text says 22. Two tables of R16 now disagree: "Largest method of one created bridge" still has older numbers than `code_length` in the table above it. The paragraph before the table says which numbers a committed test repeats. Say if a reader is misled, and the smallest fix.
5. Each of the two commits alone: `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache`.
6. On the head: `./gradlew :gradle-plugin:functionalTest --configuration-cache` and `python3 .ai/scripts/check-links.py`.

Do not run the full build. The engineering manager runs it. The verdict is PASS or CHANGES REQUESTED.
