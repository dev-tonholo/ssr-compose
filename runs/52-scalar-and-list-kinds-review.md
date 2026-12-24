# Review of 52-scalar-and-list-kinds

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/52/scalar-and-list-kinds:refs/remotes/origin/feat/52/scalar-and-list-kinds crew/report-52-scalar-and-list-kinds:refs/remotes/origin/crew/report-52-scalar-and-list-kinds`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `52-scalar-and-list-kinds.md`
   - work branch: `feat/52/scalar-and-list-kinds`
   - head: 80cde360c5141522aeac912fa8ab534803d167a9
   - base: fb75ea90 on `main`
   - review name: `52-scalar-and-list-kinds-review`, so your report branch is `crew/report-52-scalar-and-list-kinds-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Compile and run a bridge for each kind: text, every number type, flags, choices, lists of each, nullable, optional, and nullable and optional at once. Does the value that arrives equal the one given, also for the largest and smallest numbers, for an empty list, and for a list with 10,000 entries?
2. A catalog that holds a name which is a Kotlin keyword, a parameter named like something in the generated code, two choice lists with the same name in two components, and a choice list with no entry.
3. The error of the compiler for a kind it does not support: does it name the component, the parameter and the catalog version, and point to a place the developer can open?
4. Generated code must be the same for the same catalog, whatever the order in the file.
