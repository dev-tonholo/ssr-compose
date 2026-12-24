# Review of 81-slot-arguments-in-catalog

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/81/slot-arguments-in-catalog:refs/remotes/origin/feat/81/slot-arguments-in-catalog crew/report-81-slot-arguments-in-catalog:refs/remotes/origin/crew/report-81-slot-arguments-in-catalog`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `81-slot-arguments-in-catalog.md`
   - work branch: `feat/81/slot-arguments-in-catalog`
   - head: ce2cb4e9024728607392451c8d1bf01d6d69ddcb
   - base: fb75ea90 on `main`
   - review name: `81-slot-arguments-in-catalog-review`, so your report branch is `crew/report-81-slot-arguments-in-catalog-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Every shape of a slot type: none, one and five parameters, a nullable parameter, a type alias, a list of an enum, a receiver, a context parameter, a suspend function, a slot that returns something else. For each, does the build give a catalog or a clear error at the right line?
2. Two enums with one name in one slot, in two slots, and in a slot and a value parameter.
3. A catalog written before this change reads the same, and a component without slot arguments gives the same bytes as before.
4. The errors that existed before keep their words, their line and their column.
