# Contract: what the build does

What a developer sets up and runs. The same steps exist for Gradle and for the Kotlin toolchain, with the same names and behaviour. Sketches of the shape, not final syntax.

In Gradle the plugin is applied through the version catalog, never by a plugin id written as a string. The catalog line, in `gradle/libs.versions.toml`:

```toml
[plugins]
ssrcompose = { id = "dev.tonholo.ssrcompose", version.ref = "ssrcompose" }
```

Inside this repository (the samples and the TestKit fixtures) the entry has an id and no version, since the plugin comes from the included root build. This one plugin is all a module needs: it adds `core`, which holds `@ConsumerComposable` and `@ProducerComposable`, to the compile classpath of each compilation by itself, at the plugin's own version.

## In the app's project (the consumer)

Setup, Gradle form, in the module that sets the catalog version (usually the application module):

```kotlin
plugins { alias(libs.plugins.ssrcompose) }

ssrCompose {
    consumer {
        catalogVersion = "3"
        catalogDir = layout.projectDirectory.dir("ssr/catalogs")
    }
}
```

In any other module that has marked composables:

```kotlin
plugins { alias(libs.plugins.ssrcompose) }

ssrCompose {
    consumer {
        partName = "payment" // optional; by default it comes from the module's path
    }
}
```

| Step | Where | What it does |
|---|---|---|
| compile | every module with the plugin | The compiler plugin checks every `@ConsumerComposable` and writes one fragment per source file. An unsupported parameter, or a marked function that is not `@Composable`, is a compile error at that line. |
| `ssrCatalogPart` | every module with the plugin | Merges the module's fragments into the module's part, `<name>.part.json`, and writes the module's renderer entries (name to renderer). Fails when a name is used twice in the module, or when two fragments disagree about a choice list. Cacheable: its only inputs are the module's fragments and its part name. The renderer entries are not part of the catalog, and they follow the same per-module rule as the part: a change in one module produces again only that module's part and its renderer entries. Where the renderer entries are written is settled by T055 and not checked yet. |
| `ssrCatalogBundle` | the module that sets `catalogVersion` | Collects its own part and the parts of the modules it depends on, checks across parts (a component name used in two parts, a choice list that differs between two parts, two modules with the same part name, each naming both places), and writes the manifest. It also writes the app's renderer index as a resource, from the renderer entries of every part. Cacheable: its inputs are the parts, the renderer entries and the catalog version. The renderer index is not part of the catalog either, and it follows the same rule as the manifest: it is the one app-level output written again when any part changes, and no other module's part or renderer entries are produced again. Where the renderer index is written is settled by T055 and not checked yet. |
| `ssrCatalogCheck` | the module that sets `catalogVersion` | Compares the bundle with the saved one in `ssr/catalogs/<version>/`, byte for byte, and names each file that differs. Fails when any differs, and when no saved bundle exists yet for that version, with a message that says to run `ssrCatalogDump`. It never writes the saved bundle itself. It is part of the normal check and build. |
| `ssrCatalogDump` | the module that sets `catalogVersion` | Writes the bundle to `ssr/catalogs/<version>/`: `manifest.json` and one `<name>.part.json` file per part, and removes any part file the manifest does not list. Run on purpose, after changing a marked composable and raising the version. The folder is committed. |
| `ssrCatalogVersion<Variant>` | One per Android variant, such as `ssrCatalogVersionDebug`, in the module that sets `catalogVersion`. Writes the catalog version into a small generated resource the consumer reads, `ssrcompose/catalog-version`, and adds it to the variant's Java resources (ADR 0022). Cacheable. It runs before the resources are processed and is not meant to be run by hand. |

The saved folders are what the app team publishes for server projects, at any location both can reach.

Which compilation a part comes from:

- A part belongs to one compilation of its module: one Android variant, or one target's compilation in a Kotlin Multiplatform module. The compiler plugin writes its fragments in a folder per compilation.
- Every variant has a catalog version. By default it is the project's `catalogVersion`. A variant or flavor whose marked composables differ sets its own, for example `variant("catalogV1") { catalogVersion = "1" }`.
- `ssrCatalogCheck` runs for the variant being built and compares that variant's bundle with the saved bundle of its version. So two variants that share a version must have the same marked composables, or the check fails.
- The app sends, at the handshake, the catalog version of the variant it was built as.
- A marked `expect` and `actual` pair counts as one component.

## In the server's project (the producer)

Setup, Gradle form:

```kotlin
plugins { alias(libs.plugins.ssrcompose) }

ssrCompose {
    producer {
        moduleName = "server" // optional; by default derived from the module path
        catalog(version = "2") {
            location = "https://example.com/app/catalogs/2/manifest.json"
            bridgePackage = "com.example.app.bridge.v2"
        }
        catalog(version = "3") {
            location = "https://example.com/app/catalogs/3/manifest.json"
            bridgePackage = "com.example.app.bridge.v3"
        }
    }
}
```

Each `catalog` block declares one held catalog: its version, the address of its manifest, and the package its bridge is created in. Versions and packages are each unique. `moduleName` sets the subpackage segment where this module's choice enums live (`<bridgePackage>.<moduleSegment>.<ChoiceName>`); when left out, it is derived from the module's path (`:feature:checkout` gives `feature_checkout`, `:` gives `root`; see [research.md R18](../design/T048-server-bridge-kinds.md#enum-design-module-name-rule-and-compiler-option) and [ADR 0010](../../../docs/adr/0010-per-module-choice-enums-in-bridge-subpackage.md)). Which versions the running producer serves is not set here: it serves the versions it has screens registered for. See [producer-api.md](producer-api.md).

| Step | What it does |
|---|---|
| `ssrCatalogSync` | For each held catalog, fetches the manifest, checks it, fetches only the parts not already saved for that version, checks each part against its fingerprint in the manifest, and saves them in `ssr/catalogs/<version>/`. Records the location and the manifest's fingerprint in `ssr/catalogs.lock`. The plugin wires it into IDE sync via JetBrains `idea-ext` `afterSync` (unverified in Android Studio), and a developer can run it directly. |
| `ssrCatalogIndex` | One per held catalog. Turns the saved bundle into an index the compiler plugin reads, in the build folder. Cacheable, internal, never committed and never shared between builds. Its format is binary ([research.md R16](../research.md#r16-scale-and-build-performance)). It runs before compile and is not meant to be run by hand. |
| compile | The compiler plugin reads each index and creates one bridge per held catalog in its `bridgePackage`: one `internal` `@Composable` function for each component the module names (in classes named after the compilation's module) and one `internal enum class` per used choice list in `<bridgePackage>.<moduleSegment>` (reused from `main` in test compilations), each body passing the catalog version as a constant. It never uses the network and never parses a catalog's JSON. Each server module that calls bridges holds the catalogs it needs and creates the bridges it names ([research.md R9](../research.md#r9-one-bridge-per-held-catalog)). The build passes the module's source folders as an internal compiler option and `bridgeModule` as a normal compiler option. |
| `ssrCatalogVerify` | Fails when a saved manifest does not match its fingerprint in the lock file, when a saved part does not match its fingerprint in the manifest, when a part file the manifest lists is missing from the saved folder, when a declared catalog has no saved bundle, when a saved manifest's version differs from its declared version, or when the saved folder holds a part file the manifest does not list. It is part of the normal check and build. |

Rules for `ssrCatalogSync`:

1. Only `https` addresses and file paths are accepted, unless the developer opts in to something else.
2. A manifest or a part larger than the size cap is refused before it is read. The cap is 16 MiB each by default, set with `catalogFileSizeLimit` in `ssrCompose { }`.
3. Each part's `file` must be its `name` followed by `.part.json`, and the `file` values must be unique and never empty, a dot or `manifest.json`, as [catalog-bundle.md](catalog-bundle.md) says. A manifest that breaks this is rejected before any part is fetched. Parts are fetched from the manifest's location with that file name.
4. A manifest whose version differs from the declared version, a part that does not match its fingerprint, a catalog that is not valid, or one that holds a name that cannot be a Kotlin name, is rejected, and nothing of that catalog is saved. The same holds when the manifest loads but one of its parts cannot be fetched: nothing of that catalog is saved, and the saved copy, if there is one, is kept as it was.
5. When the manifest at a location no longer matches the lock file, the step says so and keeps the saved copy. `--update` replaces it.
6. When a location cannot be reached and a saved copy exists, the saved copy is used and the developer is told. With no saved copy, the step fails.
7. Since a catalog is saved whole or not at all, and a changed manifest is kept out until `--update`, fetching only the missing parts happens in two cases: a sync with `--update`, where parts whose fingerprint did not change are kept, and a sync after a saved part file was removed by hand. A first sync of a version fetches every part. In every case each part is checked against the manifest before anything is saved.
8. `ssr/catalogs/` and `ssr/catalogs.lock` are committed, so the same commit always builds the same way, with or without a network.

## Fonts

The app's fonts travel in a font bundle of their own, separate from the catalog, with its own version ([font-bundle.md](font-bundle.md), [research.md R20](../design/R20-server-rendered-content.md#fonts)).

In the app's project, in the module that sets `catalogVersion`:

```kotlin
ssrCompose {
    fonts {
        version = "1"
        family("brand") {
            font(file = "src/main/res/font/inter_regular.ttf", weight = 400)
            font(file = "src/main/res/font/inter_bold.ttf", weight = 700)
        }
    }
}
```

| Step | What it does |
|---|---|
| `ssrFontBundle` | Writes the font bundle (`fonts.json` and the font files) from the declared families. Fails when the `fonts.json` would be over the size cap the reader allows. It reads the header and the table list of each file, and fails on a variable font, a font collection and a file with another signature. It does not load the font: a damaged file can pass here, and `Producer { }` refuses it when the server starts. Cacheable: its inputs are the bytes of each declared file, each declaration's family, weight and italic, and the version, so a changed declaration with the same file and version is not taken from the cache and `ssrFontCheck` sees it. |
| `ssrFontVersion<Variant>` | One per Android variant, such as `ssrFontVersionDebug`, in the module that declares the fonts. Writes the font version into a small generated resource the consumer reads, `ssrcompose/font-version`, as for the catalog version, and adds it to the variant's Java resources (ADR 0022). Cacheable. It runs before the resources are processed and is not meant to be run by hand. |
| `ssrFontCheck` | Compares the font bundle with the saved one in `ssr/fonts/<version>/`, byte for byte, and names each file that differs. Fails when any differs, or when no saved bundle exists for that version, with a message that says to run `ssrFontDump`. Part of the normal check and build. |
| `ssrFontDump` | Writes the font bundle to `ssr/fonts/<version>/` and removes any font file its `fonts.json` does not list. Run on purpose, after changing a font and raising the font version. The folder is committed and published like a catalog. |

An app that declares no font family has no font bundle, and none of these steps does anything.

The font version resource, like the catalog version and the renderer index, is a Java resource that the plugin adds to each Android variant through the Android Gradle plugin's variant API (`variant.sources.resources`), in `com.android.application`, `com.android.library` and `com.android.kotlin.multiplatform.library` modules. Only the module that sets `catalogVersion` writes it, so an app holds one copy of each path. Its path is defined once, in `core`, outside `META-INF` ([ADR 0022](../../../docs/adr/0022-android-variant-api-for-generated-resources.md)).

In the server's project:

```kotlin
ssrCompose {
    fonts {
        bundle(version = "1", location = "https://example.com/ssr/fonts/1/fonts.json")
    }
}
```

| Step | What it does |
|---|---|
| `ssrFontSync` | For each held font bundle, fetches `fonts.json` and checks it. A `fonts.json` whose version differs from the declared version is rejected, and nothing of that bundle is saved, as for catalogs (rule 4 of `ssrCatalogSync`). When the version has no saved copy yet, it fetches every font file, checks each against its fingerprint, saves them in `ssr/fonts/<version>/`, and records the location and the fingerprint of `fonts.json` in `ssr/fonts.lock`. When a saved copy exists and the fetched `fonts.json` no longer matches its fingerprint in the lock file, the step says so, fetches nothing and keeps the saved copy and the lock file as they were; `--update` replaces them, as for catalogs (rule 5 of `ssrCatalogSync`, FR-016). A lock entry is the pin even when its saved folder is missing: a fetched `fonts.json` that matches it is fetched and saved again, and one that does not match fails the step, saves nothing and says to run `ssrFontSync --update`. A bundle is saved whole or not at all, and the lock file is replaced whole: when the lock file cannot be written, the saved copy and the lock file are kept as they were. Runs with `ssrCatalogSync` on IDE sync, and can be run directly. A location that cannot be reached keeps the saved copy, as for catalogs. |
| `ssrFontVerify` | Fails when a saved `fonts.json` does not match its fingerprint in the lock file, when a saved font file does not match its fingerprint, when a listed file is missing, when the folder holds a font file not listed, or when a declared font bundle has no saved copy. It also fails when a saved `fonts.json` is for another version than its folder, and when a saved folder holds a symbolic link, is one, or sits in `ssr/fonts` when that is one, and it reads nothing through a link. Part of the normal check and build. |
| `ssrFontResources` | Copies every saved font bundle into the server's resources under `ssrcompose/fonts/<version>/`, with an index of the versions at `ssrcompose/font-versions.json`, where the producer loads them when it starts. The index sits outside `ssrcompose/fonts/`, so no version label can name it. Cacheable. Before it copies, it checks each saved bundle as `ssrFontVerify` does, except for files `fonts.json` does not list, and it copies nothing when a check fails. With no held font bundle it empties its output, so bundles held earlier are not left in the server's resources. It runs before the resources are processed and is not meant to be run by hand. |

`ssr/fonts.lock` has the same shape as `ssr/catalogs.lock`: one entry per held font version with its location and the fingerprint of its `fonts.json`.

## The lock file

```json
{
  "catalogs": [
    { "version": "2", "location": "https://example.com/app/catalogs/2/manifest.json", "fingerprint": "..." },
    { "version": "3", "location": "https://example.com/app/catalogs/3/manifest.json", "fingerprint": "..." }
  ]
}
```

`fingerprint` is the manifest's fingerprint, the lowercase hexadecimal SHA-256 of its bytes, which covers every part. The field has the same name, and the same kind of value, as each part's `fingerprint` in the manifest.

## Build performance and the build cache

- Every catalog step (`ssrCatalogPart`, `ssrCatalogBundle`, `ssrCatalogIndex`) declares its inputs and outputs, and can be taken from the build cache.
- Inputs are tracked by relative path, and outputs hold no absolute path and no timestamp, so a cache entry made on one machine is reused on another and in another checkout folder.
- A build with nothing changed runs no catalog step. A change in one app module runs that module's `ssrCatalogPart` and the `ssrCatalogBundle`, and nothing else.
- The compile step of a server module has the indexes as inputs, not the catalogs' JSON.

Not checked: all of the above in the finished build. T114 tests it with Gradle TestKit, and T115 measures it with a catalog of 20,000 components. T031a measured a prototype ([research.md R16](../design/R16-scale-and-build-performance.md#scale-and-build-performance)).

## What the build-tool plugins take care of

- They apply the compiler plugin with its options. In Gradle this is one `KotlinCompilerPluginSupportPlugin` class. Its compiler plugin id is the one constant that `catalog-model` generates from the `ssrcompose.compiler.plugin.id` property of this repository's root `gradle.properties`, and its option names come from `catalog-model` too. The compiler plugin and the toolchain plugin read the same constant and names.
- They add `core` (the annotations) to the compile classpath of each Kotlin compilation, at the plugin's own version, so a developer adds no dependency by hand to mark composables.
- They put the bridge plugin before the Compose compiler. The bridge plugin also stops the build with a clear message if it finds it ran second.
- They declare each index as a compile input, so a changed saved catalog causes a rebuild.

## The editor

To see what the compiler creates, turn off `kotlin.k2.only.bundled.compiler.plugins.enabled` in the IDE registry. This is a one-time setup step and is documented for users.