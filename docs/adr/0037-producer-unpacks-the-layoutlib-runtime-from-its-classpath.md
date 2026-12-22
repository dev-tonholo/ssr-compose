# 0037. The producer unpacks the layoutlib runtime from its class path

- Status: Accepted (2026-12-08)
- Date: 2026-12-08
- Modules: `producer`, `producer-text-layoutlib`, `samples/server`

## Context

Under [ADR 0026](0026-producer-measures-text-with-layoutlib.md) (L2b) the producer measures server text with `LayoutlibTextEngine` in `producer-text-layoutlib`. Slice L2b-3 publishes that module and makes `producer` depend on it ([research.md, "L2b-3, server text measured by the layoutlib engine (#194)"](../../specs/001-consumer-catalog-bridge/design/R20-text-engine-l2b-3.md#l2b-3-server-text-measured-by-the-layoutlib-engine-194)).

The engine needs layoutlib's native runtime as files on disk: `Bridge.init` takes paths to `build.prop`, the fonts folder, the native libraries, the ICU data and the hyphenation data, and the native libraries can only be loaded from a file. Maven ships the runtime as one jar per OS, `com.android.tools.layoutlib:layoutlib-runtime:<version>:<classifier>` (82 MB for Linux, 80 MB for macOS arm64, about 148 MB unpacked). Today only a Gradle `Sync` task in the module's own test build unpacks it, and the tests pass the folder in the system property `ssrcompose.layoutlib.runtime`. A server has no such task, and a Kotlin toolchain server has no Gradle at all.

Other limits: several producer processes may start at once on one machine (P38 ran 12); a failed `Bridge.init` cannot be retried in the same process; layoutlib is on Google's Maven repository only (P59); the constitution asks for a small public API (principle VIII) and that nothing a user needs works only through Gradle.

## Options

1. The producer finds the runtime jar on its class path and unpacks it into a folder of its own at start, as Skiko does with its native library. Nothing new in the public API; works the same from Gradle, the Kotlin toolchain and a shaded jar. Costs a one-time unpack of about 148 MB per machine and version, and needs a writable folder.
2. The server developer unpacks the runtime and passes the folder, through a `ProducerBuilder` option. No unpacking code, but every server repeats a build step, a Kotlin toolchain server has to script it, and the public API grows for a deployment detail.
3. The published module bundles the runtime of every supported OS. No extra coordinate for servers, but every server downloads every OS's runtime (about 160 MB more), and the unpack problem stays.

## Decision

Option 1, proposed by the system-architect for L2b-3.

- The server adds the runtime of its OS as a runtime-only dependency, `com.android.tools.layoutlib:layoutlib-runtime:<version>:linux` or `:mac-arm`, as it adds `skiko-awt-runtime-<host>` today. `producer-text-layoutlib`'s POM does not declare it.
- At `Producer { }`, `startLayoutlibTextEngine(home)` maps the host to its classifier with `layoutlib-hosts.properties`, then asks the class loader for the native runtime library, `data/<classifier>/lib64/libandroid_runtime.so` or `.dylib`. From a `jar:` URL it opens that jar; from a `file:` URL the runtime is already unpacked and is used where it is. Not found: `IllegalStateException` naming the coordinate to add, with the version from a resource generated from the version catalog.
- `home` is the system property `ssrcompose.layoutlib.home`, or `${user.home}/.ssr-compose/layoutlib`. The runtime goes to `<home>/<version>-<classifier>-<hash>`, where `<hash>` is a hash over every extracted runtime entry's name and contents (such as `build.prop` and every entry under `data/`), so two jars with the same version and native library but different font or ICU data get different folders.
- Unpacking writes `build.prop` and every entry under `data/` into a new temporary folder inside `home`, refuses an entry whose path would leave that folder, writes a `.complete` marker last, and moves the folder to its final name in one atomic move. When another process moved its copy first, the loser deletes its own and uses the winner's. Startup reuses an existing final folder that has `.complete` without writing to `home`; an incomplete folder is never used. Creating a missing cache in a `home` that cannot be created or written fails with `IllegalStateException` naming the folder and the property, so a read-only image sets the property to a writable volume or runs the producer once at build time.
- The result of the start, success or failure, is kept for the life of the process and given to every later `Producer { }`, since layoutlib does not retry a failed start.
- The docs tell servers to add `google()`, the runtime jar for their OS, and `--enable-native-access=ALL-UNNAMED`, which JDK 24 and later warn without.

Why: it keeps the public API as it is, works the same from every build tool and from a shaded jar, survives several processes starting at once, and fails at creation with a message that says what to add.

## Consequences

- The producer requires JDK 21 or later at runtime because layoutlib 17.0.4 is compiled for Java 21. The consumer, core and plugins stay on Java 17.

- Good: a server adds one runtime coordinate, as for Skiko, and nothing else changes in its code or build.
- Good: the producer's own tests, the contract tests and the sample server go through the same start path a production server uses.
- Bad: the first start on a machine writes about 148 MB, and each layoutlib version or build leaves its own folder in `home` until someone deletes it.
- Bad: a shaded jar that also holds another library's `build.prop` at its root confuses the lookup. Documented, not detected.
- Bad: only Linux x86-64 and macOS arm64 can start a producer, the hosts in `layoutlib-hosts.properties`; another host needs its classifier and a replay run on it.
- Bad: every server build must list Google's Maven repository, which also applies to Kotlin toolchain servers; that this works from the toolchain is unproven until T101 and T102.
- Follow-up: slice A of L2b-3 builds the lookup and the unpacker in `producer-text-layoutlib`; L2b-4 proves them on Linux in the sample server; slice C wires `Producer { }`.
