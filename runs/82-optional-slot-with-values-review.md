# Review of 82-optional-slot-with-values

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/82/optional-slot-with-values:refs/remotes/origin/feat/82/optional-slot-with-values crew/report-82-optional-slot-with-values:refs/remotes/origin/crew/report-82-optional-slot-with-values`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - item brief: `82-optional-slot-with-values.md`
   - work branch: `feat/82/optional-slot-with-values`, two commits
   - head: b4822856bbb8d6c20bf58829022ad574b5ede5b4
   - base: b9eaa4677082ce5a68320fbf16d16bafac973672 on `main`
   - review name: `82-optional-slot-with-values-review`, so your report branch is `crew/report-82-optional-slot-with-values-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The functional tests need the same script in their TestKit home.

Run the full check once on the head: `./gradlew build --continue --configuration-cache`, `./gradlew -p build-logic test`, `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`. Give each exit code and each failed test by name. `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", fails when it runs as root. That one is known. Then check that the first commit alone compiles and passes `:compiler-plugin:test :compiler-plugin:detekt`.

# Look at these points first

1. Try your own catalogs in throwaway tests, compiled with the plugin: a component whose only parameter is an optional slot with values; one with an optional slot with values between two required parameters, called by position and by name; one with an optional slot with values and a required slot with values; a required slot that passes a list of numbers, a decimal number and a flag; one with 22 and one with 23 values; two components, where the first is refused and the second is not.
2. A skipped parameter must be skipped in both compiler phases. Look for any other reader of the catalog's parameters in `compiler-plugin` and `gradle-plugin` that still counts or names the skipped one: the KDoc or the dump of the bridge, the check of names that collide, the message for unplaceable components, incremental compile inputs.
3. The name of the skipped slot: does the user of the bridge get any hint that the slot exists and was left out? A missing hint is not a finding when the documents say it, but say what a user sees.
4. A required slot that passes values with a parameter that is refused for another reason: which error comes, and is there only one?
5. The documents: `research.md` R8b, `contracts/producer-api.md` and `docs/limitations.md`. Each changed sentence must be true on the head, and no other sentence of these files may say the opposite. Look also at `spec.md` FR-036, `data-model.md` and `tasks.md` T076. Do not ask for a change of `spec.md`, name the line instead.
6. Code rules: named arguments, no comment that explains how, no name that reads wrong at its call site (`toBridgeMapping`, `madeOrRefused`, `MappedComponent`).
