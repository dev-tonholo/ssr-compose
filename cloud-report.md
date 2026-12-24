CHANGES REQUESTED

Review of `feat/50/catalog-sync`, head `42a90eb`, base `fb75ea90`, against `50-catalog-sync.md`. One medium finding blocks. The sync itself held up under every other probe.

## Findings

### 1. Medium: a password or token that is part of an address is printed

Where: `tooling/.../sync/PinnedSync.kt:98` and `tooling/.../fetch/LocationFetcher.kt:42,68,103,108,119`.

Case: a catalog is declared at `http://bob:HUNTER2@<local host>:<port>/1/manifest.json?token=SECRET123` (cleartext only because the probe used a local server). Both secrets then appear in full in:

- the exception when the manifest answers 404 and no copy is saved (twice in one message, and again in the cause)
- the report "The saved copy of catalog version 1 is kept."
- the report "no longer matches catalogs.lock"
- for a text that is not a valid address, the message "is not valid: <address>" and its `URISyntaxException` cause

Proof: a throwaway test ran `CatalogSync` against a local server and printed the messages. All four cases showed `HUNTER2` or `SECRET123`. CI logs keep such messages.

The fonts printed the same before this change (the old `FontSync` used the address in its messages). The catalog messages are new.

Fix: one function gives the printable form of an address, without the user info, query and fragment. Use it in `manifestSubject` and in every `LocationFetcher` message. Do not keep a cause that holds the full address. Fetching still uses the full address. Font messages then change only for an address that holds these parts.

Related, not part of the finding: `ssr/catalogs.lock` stores the address as declared, so a token in it gets committed. The contract asks for the location there.

### 2. Minor: two syncs at once can leave an incomplete folder and both succeed

Where: `tooling/.../output/OutputFolder.kt:64-66`, reached from `PinnedSync.save`.

Case: two `CatalogSync.run` calls on the same project, 30 parts, started together, 20 rounds. In 19 rounds both returned normally, the lock was written, and `ssr/catalogs/1/` did not hold all 31 files. In 1 round one call threw `IOException` and the folder was complete. Both runs use the staging folder `.1.staging`, and the second one clears it while the first fills it.

The next sync repairs a catalog (`isSaved` is false), and the verify step is meant to catch it. The class that does this is unchanged and the fonts share it. A font folder is never repaired this way, because its `isSaved` is always true, as before.

Fix: give each run its own staging name, as `LockFile.write` does, or hold one lock around the step when the Gradle task is built (T047).

### 3. Nit: a part's bytes are held twice

`PinnedCatalogBundle.kt:67` wraps the fetched array in a stream, and `SizeCap.read` copies it, so up to 32 MiB for a 16 MiB part while it is parsed. Found by reading, not measured.

### 4. Nit: doubled words in messages

"The manifest.json of catalog version 1 at X is not valid: The manifest is not valid: ..." and "The catalog of catalog version 1 at X is not valid" (`PinnedCatalogBundle.kt:41,61`). "at X at X" on a 404 or a cap failure was there before.

### Question, not proven

`LocationFetcher` has a read timeout for each read, not for the whole answer. By reading, a server that sends one byte every few seconds is never cut off before the cap. This is unchanged and not in this delivery. I did not run it.

## The points to look at first

1. Hostile input. For the manifest and for one part, with a 4096 byte cap: an endless chunked answer is refused as "larger than 4096 bytes"; an answer cut off under its `Content-Length` or in chunked form is refused. A part name of `../x.part.json`, `..%2fx.part.json`, an absolute path or a full `http` address is refused after one request, the manifest. A wrong fingerprint is refused. In the endless, cut off and name cases nothing was saved, and in the endless and cut off cases no lock was written. The cap stops the read at cap plus one byte (`LocationFetcher.kt:113`).
2. Failure after the first of three parts: the saved root was empty and there was no lock. Two syncs at once: finding 2.
3. Secrets: finding 1.
4. Fonts: a probe with 19 scenarios ran on base and head and printed the exception, its cause, the reports, every file under the server folder with its fingerprint, and the saved folder names. The two outputs are identical. `FontSyncTest` is unchanged.
5. Network when lock and copy agree: this is not "no network". Each catalog makes one request, for the manifest, and none for parts. FR-067, rule 5 and the brief need that request to notice a changed manifest, so I did not count it as a finding. See the open question.
7. `readManifest` calls the same `CatalogManifestReader.read` that `read` uses for its manifest, so it checks the same things: cap, UTF-8, format, shape, repeated keys, names, file values, canonical bytes. It is a one-line body and the smallest way to get the fingerprints. It is acceptable.
8. Not looked into, as asked. It did not happen in my full check.

## Checks

1. Brief: every line is done. The changes outside the file list (`catalog-model`, two more internal files) are explained in the worker's report. Nothing out of scope changed.
2. What it makes wrong: the font path is the same (point 4). A saved folder with an extra part file is left as it is while the manifest agrees; `--update` rebuilds it, by reading the code.
3. Probes: listed above. All were removed.
4. Tests: 16 breaks, each made at least one test fail for the reason in its name: no lock write, fetch every part, refuse an empty list, save each part as it comes, no version check, replace a changed manifest, fail with a copy, go on with no copy, accept `http`, `isSaved` always true, `isSaved` ignores the manifest, no damaged part report, no manifest cap, no part cap, `readManifest` with no parts, location not recorded (`FontSyncTest`). No test repeats a source constant.
5. Each commit alone, exit 0: `:tooling:test :tooling:detekt` on `8d85cad` and `cbe0d42`, `:catalog-model:test :catalog-model:detekt` on `f469955`, `:gradle-plugin:detekt :gradle-plugin:test` on `42a90eb`.
6. Rules: the four commit messages are one line with no trailer. I found no `!!`, wildcard import, `@Suppress` or `java.util.concurrent` in the added lines.
7. Documents: I found none that this change makes wrong. `tasks.md` is out of scope. `security.md` rules 1 to 7 concern the consumer and producer connection and are not touched; rules 8 to 10 hold for the committed files (finding 1 is about build messages, which rule 8 does not name).

## Commands

Every Gradle command ran with `LANG` and `LC_ALL` set to `C.UTF-8`. The first run without a mirror failed to resolve a plugin from Maven Central (exit 1), so the rest used an init script outside the repository that points at the Google mirror.

| Command | Exit |
|---|---|
| `./gradlew :tooling:test :tooling:detekt` on the head | 0 |
| the four per-commit commands above | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `42a90eb` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (running as root) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Skipped: device checks (no device) and `functionalTest` (left out by the full check).

## Open questions

- Should a sync with everything in agreement make no request at all? Choice taken: no, the contract asks for the manifest to be fetched.
- Is finding 2 worth fixing here or with T047? Choice taken: minor, it does not block.
