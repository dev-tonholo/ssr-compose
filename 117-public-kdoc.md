Crew role: worker · Dispatched by: engineering-manager · Item: #117 (T108)

# Goal and why

App and server developers read the public API in their editor. Some public types have no documentation. T108: "Add short API documentation to every public type named in the one list of public `core` types in `data-model.md` and under "What is public" in `contracts/producer-api.md` and `contracts/consumer-api.md`, and confirm with `grep` that nothing else in `core`, `consumer` and `producer` is public".

# Size and reason

Small. Text only, many places.

# Skills

`build-and-verify`, `system-architecture`.

# Facts and decisions

Base: `main` after #294 slice A has merged, since both edit `DocumentNode.kt`. Line numbers below are of `fb75ea90`. Branch `docs/117/public-kdoc`.

The lists: `specs/001-consumer-catalog-bridge/data-model.md`, "What is public in `core`" (also its later paragraphs for the font types and the identifier rule); `contracts/producer-api.md:235`; `contracts/consumer-api.md:282`; `core-testing` may expose only `InMemoryConnection` and `pair()`.

Declarations found with no KDoc, under `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/`:

- `handshake/RefusalKind.kt:6`, `handshake/Orientation.kt:3`, `handshake/Theme.kt:6`
- `handshake/Answer.kt:10` `Accepted`, `:12` `Refused`
- `data/DataValue.kt`: `Text` 14, `WholeNumber` 18, `Flag` 31, `ListValue` 40, `None` 58
- `data/ValueKind.kt`: `Text` 7, `Whole` 9, `Decimal` 11, `Flag` 13, `Bytes` 15
- `message/ConsumerMessage.kt:42` `DeviceChanged`; `message/ProducerMessage.kt:14` `Answered`, `:29` `ScreenUnavailable`
- `document/DocumentNode.kt`: `Box` 31, `Overflow` 69, `Orientation` 96
- `document/Decoration.kt`: `Border` 19, `Shape` 26, `Rectangle` 29, `Rounded` 33
- `document/TextStyleSpec.kt:33` `Align`

This list came from a script that looked at `class`, `interface` and `object` lines. Check functions, properties and enum files yourself too. `consumer` and `producer` showed no undocumented type.

Rule: comments are short API documentation. Say what the value means to a caller, never how the code works. No em dashes.

# Files to change

The files above. `data-model.md` or the contracts only if the public check below finds a difference.

# Tests

None. Documentation has no behaviour. Do not add one.

# Exact text or example

```kotlin
/** Why a producer refused an app at its introduction. */
public enum class RefusalKind {
```

```kotlin
/** A text value. */
public data class Text(val value: String) : DataValue
```

# Commands

- `git grep -hE "^(@\w+ )?public " -- core/src/commonMain consumer/src/commonMain producer/src/main core-testing/src/commonMain`
- `./gradlew build -x functionalTest --continue --configuration-cache`
- `python3 .ai/scripts/check-links.py`

# Done

Every listed declaration has KDoc. The report has a table of every public top level name of the four modules and the list line that allows it. A name in code and in no list, or the other way round, is reported and not changed: a change of visibility is a public API change.

One commit: `docs(core): document the public types`.

# What could go stale

`docs/`, contracts: none expected. #52, #59 and #65 add public API and document it themselves.

# Out of scope

Visibility changes, `tasks.md`.

# When stuck

If you cannot tell what a type means from its users, list it in the report without KDoc.

# Report

Verdict, commit, the table, commands with exit codes.
