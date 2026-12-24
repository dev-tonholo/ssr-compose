Crew role: worker · Dispatched by: engineering-manager · Item: #115 (T106)

# Goal and why

A developer who uses the plugin must change one IDE setting to see created declarations. There is no page for it. The owner must also check some things by hand, since an agent has no IDE.

# Size and reason

Small. One page.

# Skills

None beyond the rules on documentation.

# Facts and decisions

Base `main` at `fb75ea90`. Branch `docs/115/editor-setup`.

- Setting: turn off `kotlin.k2.only.bundled.compiler.plugins.enabled` in the IDE registry, once (`contracts/build-tooling.md:179`).
- Known behaviour, tested by the owner on IntelliJ IDEA 2026.3 on 2026-11-18 (`design/R16-scale-and-build-performance.md`, "Named bridges in the real plugin"):
  - A component named for the first time stays unresolved until a Gradle sync. Reopening the file does not help.
  - A bridge removed from the code still resolves until the next sync.
  - A name that is not in the catalog stays red, which is right.
  - Completion offers a declared bridge only under a star import of the bridge package. Auto-import does not offer it (KTIJ-27574, KTIJ-29912).
  - Quick Documentation is empty for a bridge, and symbol search does not find it.
- Not checked in any IDE (`research.md:373`): the enum workaround of R3, and a catalog change while the plugin is loaded. From reading the code, the index is read once for each plugin load, so a changed catalog is not seen until reload.
- Command line builds are not affected by any of this.
- No other IDE was tried. Android Studio is not checked.
- The catalog tasks and a sample that uses a created bridge do not exist yet (#51, #52). Say on the page that the check waits for them.

# Files to change

- add `docs/editor-setup.md`
- `README.md`: one link, next to "Limitations"

# Tests

None.

# Exact text or example

The check list for the owner, to adjust only in wording:

1. After a sync, each bridge function and each choice enum resolves with no red text.
2. A new catalog component is seen after `ssrCatalogSync` and a Gradle sync.
3. A `when` over a choice enum with every entry needs no `else`, and `entries` and `valueOf` resolve.
4. Record the IDE name, version and each result in `research.md` R13.

# Commands

- `python3 .ai/scripts/check-links.py`

# Done

The page has the setting, the known behaviour, the check list and what is not checked. The links resolve.

One commit: `docs: describe the editor setup`.

# What could go stale

`docs/limitations.md` has no editor section. Do not add one.

# Out of scope

`research.md`, `tasks.md`, any code.

# When stuck

If the registry key is named differently anywhere in the repository, report it.

# Report

Verdict, commit, commands with exit codes.
