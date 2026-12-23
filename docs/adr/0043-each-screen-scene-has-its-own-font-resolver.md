# 0043. Each screen scene has its own font resolver

- Status: Accepted on 2026-12-22 by the owner (#256)
- Date: 2026-12-22
- Modules: `producer`

## Context

This record replaces the sharing rule of [ADR 0030](0030-one-font-resolver-per-font-bundle-version.md). Its rule for a font's identity stays. When ADR 0030 was accepted, Skia measured server text through Compose's font resolver, so a shared resolver could change a text's width, and one per scene cost 708 KB more per session. Since [ADR 0026](0026-producer-measures-text-with-layoutlib.md), Layoutlib measures every text the producer sends, and it does not use that resolver. What still does is `TextMeasurer` and texts the producer refuses. A font that server code loads there stays in a shared resolver for the life of the process and can change what another session measures ([#256](https://github.com/dev-tonholo/ssr-compose/issues/256)).

## Options

- A: one resolver per font bundle version, as ADR 0030 decided. Sessions share loaded fonts. A foreign font still reaches every session of the version, and each version pays for a second copy of its fonts that sent text does not use.
- B: one resolver per scene, the one Compose creates. Sessions cannot reach each other's fonts. A session that measures with `TextMeasurer` loads its own copy of each face it uses.
- C: refuse a foreign font before it loads. Compose's resolver is sealed, so the producer cannot step in.

## Decision

Option B. `ScreenScene` provides no resolver.

## Consequences

- Good: no session can change what another one measures, also inside one font version.
- Good: a foreign font reaches no other screen. It is not freed with its screen: two caches that Compose keeps for the process, of 16 entries each, hold it until later fonts push it out.
- Good: nothing has to be loaded on the scene thread before a version's first screen.
- Good: a session that does not use `TextMeasurer` pays nothing for its own resolver. On the Linux reference server, with 1,000 live screens and medians of five runs, a session took 1,146 KB with the shared resolver and 1,146 KB with one per scene. Single runs took 1,117 to 1,156 KB.
- Bad: each screen that uses `TextMeasurer` reads and loads its fonts alone, on the scene thread, while other screens wait. In the same setup, a screen that also measured one text with it took 1,359 KB, so 213 KB more.
- Bad: inside one screen, a glyph that the text's font and the system lack can still come from another font of that screen.
