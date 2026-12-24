# Review of 49-part-and-bundle

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/49/catalog-part-and-bundle:refs/remotes/origin/feat/49/catalog-part-and-bundle crew/report-49-part-and-bundle:refs/remotes/origin/crew/report-49-part-and-bundle`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `49-part-and-bundle.md`
   - work branch: `feat/49/catalog-part-and-bundle`
   - head: HEAD_COMMIT
   - base: fb75ea90 on `main`
   - review name: `49-part-and-bundle-review`, so your report branch is `crew/report-49-part-and-bundle-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Names of parts come from module paths. Look for two modules that get one name, such as `:a:b-c` and `:a-b:c`, for names that differ only in upper and lower case on a file system that does not tell them apart, and for names a file system refuses.
2. The same input must give the same bytes on every machine: the order in which a folder is listed, the language of the machine, line ends, absolute paths.
3. A fragment whose source file is gone is left out. Who knows the source files is decided later (T047). Is what this step asks for enough for that, on all platforms of a multiplatform module?
4. The same component in two modules: does the message name both, and is nothing written then?
5. What is on disk after a failure in the middle, and after a second run with fewer modules than the first?
6. Size: 20,000 components in 50 parts. Run it once and give time and memory.
7. Accepted, so not a finding: `CatalogVersions.kt` and `CatalogLock.kt` are written in the same words on the branches of #49 and #50, and `CatalogStepNames.kt` has other names on each. They are joined later.
