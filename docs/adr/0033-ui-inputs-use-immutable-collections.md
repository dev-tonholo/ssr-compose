# 0033. UI inputs use immutable collections, and core marks its UI types immutable

- Status: Accepted
- Date: 2026-11-30
- Modules: `core`, `producer`, `consumer`, `compiler-plugin`

## Context

The owner's rule is that UI inputs use `kotlinx-collections-immutable`, so Compose inputs are stable (#294). Today every composable in `producer` and `consumer` takes a plain `List` or `Map`, and the Compose compiler treats those as unstable.

Swapping the collection types is not enough on its own:

- `core` is not compiled with the Compose compiler. So `producer` and `consumer` see `DocumentNode`, `SlotContent`, `DataValue` and the other core types as unstable classes from another module, whatever their fields are.
- `ImmutableList<T>` is only stable when `T` is stable. So `PlacedNodes(nodes: ImmutableList<DocumentNode>)` would still be unstable.
- With strong skipping, an unstable parameter is compared by identity. Every `Screen` message decodes new instances, so every node of the document is composed again, even when nothing in it changed.

The library is Alpha. Rule 6 of the add-dependency skill says no Alpha type may reach public API. The owner chose the full scope on 2026-11-30, so the library's types will reach public API:

- `DataValue.ListValue`;
- `PlacedComponentScope.list()`;
- `ConsumerComponent`.

## Options

### Stability of core's types

1. List core's types in a stability configuration file in the compose convention. Core gets no new dependency. The file does not reach app modules, so an app composable that takes `placed.list(name)` stays unstable.
2. Mark core's types `@Immutable` with `androidx.compose.runtime:runtime-annotation`. The artifact holds only the annotations and no runtime code, and it works in every module, app modules included. Core gets a Compose artifact. Its version is pinned in the catalog, because core has no Compose to supply it.
3. Compile `core` with the Compose compiler. That needs the Compose runtime in core, a framework in the domain module.

### Collections

1. `kotlinx-collections-immutable`, as the owner's rule says.
2. Keep plain collections and mark each holder `@Immutable` by hand. That is a promise the compiler cannot check, and it does not follow the owner's rule.

## Decision

Collections: option 1, `org.jetbrains.kotlinx:kotlinx-collections-immutable:0.5.2`. It is `api` in `core`, `producer` and `consumer`, because their public types expose it.

Stability: option 2, `androidx.compose.runtime:runtime-annotation:1.12.1`, `api` in `core`.

- It is the AndroidX runtime that `compose-multiplatform` 1.12.2 resolves to.
- A person moves it with `compose-multiplatform`. Dependabot ignores it.

Two rules apply to the `@Immutable` mark:

- A core type is marked only when every field is a `val` of an immutable type.
- The mark goes on each type a composable takes, or that is a type argument of a collection a composable takes. The cases of a sealed type are each marked too.

### The one exception: `DataValue.Bytes`

`DataValue.Bytes` holds a `ByteArray`, which Kotlin cannot make read-only. It is still marked, as a case of `DataValue`, because the mark on `DataValue` already speaks for every case, so no case can be left out.

It is the only type marked against the first rule above, and it is allowed for these reasons:

- it exists only as a callback argument;
- it is never a value of a placed component, so no composable compares it;
- its KDoc says the array must not change after the value is made;
- its `equals` compares the bytes.

An immutable copy, such as a byte string type, would need a new dependency or a copy on each read. Nothing in UI state needs that. Any other exception needs a new ADR.

This is an exception to rule 6 of the add-dependency skill. It covers only the `Immutable*` interfaces (`ImmutableList`, `ImmutableMap` and `ImmutableSet`) and the `persistent*Of` factories.

- Signatures show only these read-only interfaces, never the `Persistent*` types.
- 0.5.0 renamed only the copy methods of the `Persistent*` types (KEEP-0459). It did not change these interfaces or the `persistent*Of` factories.

The owner approved these decisions on 2026-11-30:

1. The exception to rule 6 of the add-dependency skill, limited to the `Immutable*` interfaces and the `persistent*Of` factories.
2. `androidx.compose.runtime:runtime-annotation` in `core`, at a pinned version.
3. Bridge list parameters become `ImmutableList`.
4. Rule 8 of `.ai/rules/ui-compose.md`, with the `verifyComposeStability` check and `compose-stability-diagnostics` in the required skills table.

The wire format does not change. [research.md R21](../../specs/001-consumer-catalog-bridge/research.md#r21-immutable-collections-for-ui-inputs-294) says how core encodes these types, and it gives the slices and the rule text.

## Consequences

- Good: an unchanged part of a new document is skipped, and an app composable that takes `placed.list(name)` is stable.
- Good: the compiler reports become a gate. A check fails on an unstable parameter in `producer` or `consumer`.
- Bad: a breaking change. A hand-written bridge, a binding that stores `placed.list(name)` as a `List`, and code that builds `DataValue.ListValue` all change.
- Bad: a stable parameter is compared with `equals`. For a new document, each level compares its whole subtree, so a deep document costs more than an identity check. A scale test can measure it if it matters.
- Bad: an Alpha library in public API. A 0.6 or 0.7 release can rename or remove API, and apps would see that change through ours.
- Bad: the annotation version is a pin, which ADR 0027 avoids for other libraries tied to Compose. Core has no Compose to supply the version. A pin newer than the runtime that `compose-multiplatform` resolves to wins, and through AndroidX's atomic group it raises that runtime in `producer` and `consumer` with no warning. The Dependabot `ignore` entry stops automatic bumps. A person's bump is caught only in review.
- Bad: `DataValue.Bytes` is marked although its `ByteArray` can change. See [the one exception](#the-one-exception-datavaluebytes).
- Follow-up: T065 makes `Callback` stable, since it is a value of `ConsumerComponent`'s `callbacks` map.
- Follow-up: slice F of R21 builds `verifyComposeStability`, which rule 8 of `.ai/rules/ui-compose.md` names as its check.
