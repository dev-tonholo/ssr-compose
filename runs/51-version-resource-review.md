# Review of 51-version-resource

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/51/version-resource:refs/remotes/origin/feat/51/version-resource crew/report-51-version-resource:refs/remotes/origin/crew/report-51-version-resource`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `51-version-resource.md`
   - work branch: `feat/51/version-resource`
   - head: 1b9bd798fe48c7f214a738fd95d1281e71b901fd
   - base: 413ce8c9 on `feat/49/catalog-check-and-dump`
   - review name: `51-version-resource-review`, so your report branch is `crew/report-51-version-resource-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. An app and one of its library modules that both set `catalogVersion`: does the APK still build, and which value wins? Compare with the font version.
2. The resource must reach the APK of each variant, also with R8 and resource shrinking on, and the AAR of a library. Prove it with a fixture build.
3. The loader: a missing resource, an empty one, one with a wrong label, one that is very large. None may crash the app with an error that says nothing.
4. The configuration cache, the build cache and an incremental change of `catalogVersion`: is the new value in the APK?
5. The renamed class: is an old name left in a build file, a test or a document?
