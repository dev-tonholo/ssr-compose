Crew role: worker · Dispatched by: engineering-manager · Item: #70 (first part of T065)

# Goal and why

A server developer passes a lambda for a callback of an app component. Only `RemoteAction1` exists. This adds `RemoteAction0` and `RemoteAction2` to `RemoteAction4`, which `Callback`, the bridge and `NameField` or `CounterCard` need later.

# Size and reason

Trivial, under 120 changed lines: four function interfaces, one test file and a few texts.

# Skills

`build-and-verify`.

# Facts and decisions

Base: `main` with the brief `387-read-remote-clicks` merged, since both edit `contracts/producer-api.md`. If it is not merged, base on `fb75ea90` and say so. Branch: `feat/70/remote-action-types`.

Today, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/RemoteAction1.kt`:

```kotlin
/**
 * A callback of one argument that runs on the server when the app triggers it.
 *
 * @param A the type of the argument the app sends.
 */
public fun interface RemoteAction1<A> {
    public operator fun invoke(argument: A)
}
```

`research.md:169` (R8): a callback parameter of a bridge function has one of `RemoteAction0`, `RemoteAction1<A>`, `RemoteAction2<A, B>`, `RemoteAction3<A, B, C>` or `RemoteAction4<A, B, C, D>`. Each is a function interface. There is no result type. The pattern stops at four.

`design/T048-server-bridge-kinds.md:96`: `RemoteAction0` to `RemoteAction4` do not carry `@InternalSsrComposeApi`.

The compiler plugin finds `RemoteAction1` by class ID (`compiler-plugin/.../producer/ProducerNames.kt:20`), so moving it to another file changes nothing there.

# Files to change

- rename `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/RemoteAction1.kt` to `RemoteAction.kt` with `git mv`, and add the four interfaces
- add `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/RemoteActionTest.kt`
- the texts under "What could go stale"

# Exact text or example

`invoke()` for none. `invoke(argument: A)` stays for one. `invoke(first: A, second: B)`, `invoke(first: A, second: B, third: C)` and `invoke(first: A, second: B, third: C, fourth: D)` for the others. No variance on the type parameters, as today. Each has a KDoc of the same shape as the one above.

# Tests

A declaration has no body to break, so the break is in the signature and the test then fails to compile. The red of the first run is a compile error too. Say both in the report.

| Test | Break that must make it fail |
|---|---|
| `given a lambda as RemoteAction0, when invoked, then it runs` | declare one parameter on `invoke` |
| `given a lambda as RemoteAction2, when invoked, then it gets both arguments in order` | swap the parameter types to `(B, A)` |
| `given a lambda as RemoteAction3, when invoked, then it gets all three in order` | swap two parameter types |
| `given a lambda as RemoteAction4, when invoked, then it gets all four in order` | swap two parameter types |

Use arguments of different types in each test, so that a swap cannot compile.

# Commands

From the repository root, after the two exports of `common.md`:

```
./gradlew :producer:test
./gradlew :producer:detekt
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

# Done

One commit, `feat(producer): add remote actions of zero and two to four arguments`. The full check passes, except the one test `common.md` names.

# What could go stale

- `contracts/producer-api.md`: "Only `RemoteAction1` exists, and no tap reaches the server yet (T065, T067, T068)." becomes "The bridge creates only `RemoteAction1<String>` parameters, and no tap reaches the server yet (T065 to T068)."
- `contracts/producer-api.md`, "What is public": take `RemoteAction0` and `RemoteAction2` to `RemoteAction4` out of the "not built yet" sentence. The switcher types stay in it.
- `research.md:189`: keep "Not checked" for `Callback` and its conversion only.
- `tasks.md`, T065: say that the five interfaces exist and that `Callback` and `ConsumerComponent` are what is left. Do not tick it.

# Out of scope

`Callback`, `ConsumerComponent`, `HoleLayout`, the compiler plugin. Their shape waits for the owner.

# When stuck

If detekt refuses the file name or the file, report the rule and the message. Do not suppress it.

# Report

As `common.md` says. Report branch: `crew/report-70-remote-action-types`.
