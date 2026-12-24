# Run report: 51 version resource

Result: done. The loader is built and nothing calls it yet, as the brief says. Nothing needs a device.

## Commits

Base `413ce8c9`. Branch `feat/51/version-resource`. Last code commit `1b9bd798`.

- `feat(core): define the catalog version resource`
- `feat(gradle-plugin): write the catalog version into each Android variant` (also holds the `tooling` step and the contract row)
- `feat(consumer): load the catalog version the build wrote` (also holds the `tasks.md` lines; T040, T047 and T054 stay open)

## Commands

Every Gradle command ran after `export LANG=C.UTF-8 LC_ALL=C.UTF-8` with `-I /tmp/mirror.gradle`, because Maven Central answered 429. The mirror script was also copied into both TestKit homes.

| Command | Exit |
|---|---|
| first `./gradlew :core:jvmTest`, without the mirror | 1 (429) |
| `./gradlew :core:jvmTest :core:testAndroidHostTest :core:detekt` | 1 once (test line too long, fixed), then 0 |
| `./gradlew :tooling:test :tooling:detekt` | 0 |
| `./gradlew :gradle-plugin:detekt :gradle-plugin:test` | 0 |
| `./gradlew :gradle-plugin:functionalTest --tests '*AndroidCatalogVersionTest'` | 1 (red) |
| `./gradlew :gradle-plugin:functionalTest --tests '*AndroidCatalogVersionTest' --tests '*AndroidFontVersionTest'` | 0 |
| `./gradlew :consumer:testAndroidHostTest :consumer:detekt` | 0 |
| `./gradlew :gradle-plugin:functionalTest --continue` on `1b9bd798` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `1b9bd798` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" failed, which is expected as root |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Red output

| Tests | Red before the code |
|---|---|
| both `CatalogVersionResourceTest` tests | compile error, `Unresolved reference 'CatalogVersionResource'` |
| both `CatalogVersionResourceStepTest` tests | compile error, `Unresolved reference 'CatalogVersionResourceStep'` |
| the three "holds the version" functional tests | `AssertionFailedError` at `AndroidCatalogVersionTest.kt:27`, `:39`, `:51` |
| "given a module with no catalogVersion" | passed before the code, since nothing wrote the resource. Its break below shows it fails |
| both `CatalogVersionLoaderTest` tests | compile error, `Unresolved reference 'CatalogVersionLoader'` |

## Breaks

Each break was undone after its run.

| Break | Failure |
|---|---|
| write a trailing newline | "written and read": `IllegalArgumentException` from `read`, the label ends with a newline |
| `read` returns a fixed version on failure | "bytes that are no version": `AssertionError` at `CatalogVersionResourceTest.kt:32` |
| step does not clear the folder | "nothing else is left": `AssertionFailedError` at `CatalogVersionResourceStepTest.kt:23` |
| step ignores a bad version | "the step fails": `AssertionFailedError` at `CatalogVersionResourceStepTest.kt:35` |
| folder not added to `variant.sources.resources` | APK and both AAR tests: `AndroidCatalogVersionTest.kt:27`, `:39`, `:51` |
| no library plugin | library AAR test: `AndroidCatalogVersionTest.kt:39` |
| no multiplatform plugin | multiplatform AAR test: `AndroidCatalogVersionTest.kt:51` |
| write for every consumer module | "no catalogVersion": `AndroidCatalogVersionTest.kt:63` |
| loader returns null always | "the resource": `AssertionError` at `CatalogVersionLoaderTest.kt:33` |
| loader throws when the stream is null | "no resource": `IllegalStateException` at `CatalogVersionLoaderTest.kt:21` |

## Noticed and not changed

- An invalid `catalogVersion` fails the build only when `ssrCatalogVersion<Variant>` runs, not at configuration. The font version works the same way.
- A desktop (JVM) consumer gets no resource, which is out of scope.

## Open questions

- The brief's file list has no `tooling` test. I added `CatalogVersionResourceStepTest` (two tests), since the rules ask for tests first.
