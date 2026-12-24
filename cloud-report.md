CHANGES REQUESTED

# Review of the joined catalog branches (#49 and #50)

| Branch | Head | Verdict |
|---|---|---|
| `crew/catalog-chain-1-part` | `0b32122d` | PASS |
| `crew/catalog-chain-2-check` | `03c64bc7` | PASS |
| `crew/catalog-chain-3-sync` | `bb26e301` | CHANGES REQUESTED |
| `crew/catalog-chain-4-verify` | `0c60b932` | PASS for its own commits. It sits on branch 3, so it waits for that fix |

Both medium findings are in `bb26e301`, which says it keeps passwords and tokens out of messages. It does so for a well formed address only.

## Findings

### 1. Medium: a password is still printed for several addresses that are not valid

Where: `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/fetch/SecretFreeLocations.kt:4-12` and `fetch/LocationFetcher.kt:49`.

Proof: a throwaway test ran `LocationFetcher.fetch` and searched the whole stack trace. `PW` and `SECRET` stand for parts of a password or a token.

| Address | What is printed |
|---|---|
| `http://bob:PW/SECRET@host/a`, and the same with `?` or `#` in the password | a raw `MalformedURLException`, `Error at index 0 in: "PW"`, not a `StepException` |
| `http://bob:12345/SECRET@host/a` | the whole address |
| `https:/bob:PW@host/a?t=SECRET`, `https:bob:...`, `http:///bob:...` | the whole address |
| `//bob:PW@host/a?t=SECRET` | the whole address, as a file that is not found |
| `https://h/a?t=1` then a line break then `SECRET` | the text after the line break |

A `/`, `?` or `#` in a password that was not percent encoded is an easy mistake, and CI logs keep the message.

Causes: `uri.toURL()` is outside every `try`. `USER_INFO` stops at the first `/`, `?` or `#`. An address without `://` is shown as written. `.+` does not match a line break.

Suggested fix, not tried: build the `URL` inside the same `try` as the `URI` and report it as not valid. For an address with a scheme, remove everything from the scheme to the last `@`, which hides too much rather than too little. Let `.` match line breaks. Add these rows to the two secrets tests.

### 2. Medium: a lock file that is not valid prints every address in it, with its secrets

Where: `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/lock/LockFile.kt:44-45`, reached from `CatalogSync` and `CatalogVerify`.

Case: `ssr/catalogs.lock` has a trailing comma, or a merge conflict left in it. The lock stores each address as declared.

Proof: `CatalogSync.run` with such a lock. The cause of the `StepException` is a `JsonDecodingException` that ends with `JSON input: {"catalogs":[{"version":"1","location":"https://u:PWSECRET@h/m.json?t=QSECRET",...`.

`LockFile` is older than these branches and the fonts share it. The catalog use of it is new, and the brief of this review names the cause of an exception.

Suggested fix, not tried: do not keep that cause, or keep only its text before `JSON input`. Name the lock file and say what to do. Add a test with a broken lock that holds a password.

### 3. Minor: no test shows that fetching uses the full address

Where: `fetch/LocationFetcher.kt:39`.

Proof: with `uriOf(location = withoutSecrets(location))` in `parsed`, `:tooling:test :catalog-model:test` exit 0. The code is right today. Fix: a test where the server answers only when the query arrives.

### 4. Minor: two earlier points are not named in the report of the join

- The verify review, nit 4: a file in place of a version folder says "has no saved copy" and does not say what is in the way.
- The verify review, point 7 of what it noticed: a lock path that is a folder gives a raw `FileNotFoundException`, and a broken lock says no next step.

Nit 2 of the check review (tests written together) has nothing left to fix.

## The points to look at first

1. Earlier findings: fixed as asked, or named with a reason, except those in finding 4. The secrets fix is incomplete (finding 1).
2. Secrets: findings 1 and 2. These were clean in the probe: a well formed address with user, password, query and fragment, a password with `@`, a space, `ftp`, `file` with a host, a 404, a short answer, and redirects to a 404 with secrets, to a bad port, to a bad host, to an unknown host, to another protocol and to itself.
3. Never built: both kinds give the asked message. Removing the check turns the catalog test and the font test red. A bundle that differs still takes the old path.
4. Conflicts: the four deliveries add 22, 9, 19 and 16 test names. All are on branch 4, and no test of the base is gone.
5. Each branch alone: all 17 commits pass their tests and detekt, so no commit needs a later one.
6. Fonts: by reading, the only changes are the never built message and the hidden parts of an address, which also shows a harmless query as `***`. The font tests pass.
7. Changed lines against the branch before: 771, 471, 1065 and 497.

## The other checks

- The range-diffs pair the commits as the report of the join shows them.
- Breaks, each undone: no fragment filter, part files not sorted, no built check, addresses shown as written, the `URISyntaxException` cause kept. Each turned the named test red. Fetching the shortened address did not (finding 3). I did not repeat the other breaks of the join.
- Commit messages are one line with no body and no trailer. Author and committer match. I found no `!!`, wildcard import, `@Suppress`, `synchronized` or `java.util.concurrent` in the added lines.
- `tasks.md` and R4 say the same about #152. Only T035 is ticked.

## Commands

Gradle ran with `LANG` and `LC_ALL` as `C.UTF-8` and an init script outside the repository that uses the Google mirror of Maven Central.

| Command | Where | Exit |
|---|---|---|
| `./gradlew :tooling:test :tooling:detekt :catalog-model:test :catalog-model:detekt --no-build-cache` | each of the 17 commits | 0 |
| `./gradlew :gradle-plugin:test :gradle-plugin:detekt` | `9e8968cc`, in the same run | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | `0c60b932` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (runs as root) |
| `./gradlew :gradle-plugin:functionalTest --tests '*SyncHookTest'` | `0c60b932` | 0 |
| the same | `bb26e301` | 1 the first time, with the mirror script missing from that checkout's test home, then 0 |
| `python3 .ai/scripts/check-links.py` | `0c60b932` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `0c60b932` | 0 |

Skipped: device checks, there is no device. Windows was not run.
