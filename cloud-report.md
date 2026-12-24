UNFINISHED

CHANGES REQUESTED

# Review of the repair of the joined catalog branches (#49 and #50)

Head `ac0b3379` of `crew/catalog-chain-4-verify`. The repair is `f30257e1`.

## Findings

### 1. Medium: part of a password is printed in the default Gradle output

Where: `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/fetch/LocationFetcher.kt:49` and `:91`.

Case: `https://bob:987654/rest@host/fonts.json`, a password with a `/` that was not percent encoded and that starts with digits above 65535. `java.net.URI` reads `bob` as the host and `987654` as the port.

Proof: a throwaway functional test ran `ssrFontSync`. Gradle printed `> java.lang.IllegalArgumentException: port out of range:987654` under "What went wrong", with no `--stacktrace` needed. The exception is a `RuntimeException`, not an `IOException`, so it is not turned into a `StepException`. It also names no catalog or font, so a developer with three catalogs cannot tell which address is wrong. A plain port typo (`:70000`) and a redirect to such a port do the same.

Fix, not tried: refuse a port above 65535 as not valid before connecting. In `readUrl`, also turn a `RuntimeException` from the connection into a failure that names the subject and keeps no cause, for the redirect case. Add both rows to the secrets test.

### 2. Medium: the kept cause prints the user name or part of the password

Where: `fetch/LocationFetcher.kt:111-112` (`unreachable` keeps the cause).

Proof, through `LocationFetcher.fetch`, `CatalogSync` and `FontSync`, with cleartext allowed. `?` and `#` in place of `/` do the same. With `https` and no proxy the cause is the same `UnknownHostException`.

| Address | Printed in the stack trace |
|---|---|
| `http://USER:12345/SECRET@host/a` (a row of the earlier table) | `UnknownHostException: USER` |
| `http://USER:PW1@PW2/SECRET@host/a` (a password with `@` and then `/`) | `UnknownHostException: PW2` |

Gradle shows this cause with `--stacktrace`, not in the default output. The decision is that nothing shows an address, and here the "host" is a part of the secret. The new test does not catch it: its rows that connect use a loopback host.

Fix, not tried: do not keep the cause in `unreachable`. To keep the reason, put only the class name of the cause in the message.

### 3. Minor: the spec still says the failure names the location

Where: `specs/001-consumer-catalog-bridge/spec.md:102`, acceptance scenario 9: "the sync fails with a message that names the location". The messages now name the bundle. Change the sentence to say so.

### 4. Minor: the messages do not say what to do

The three catalog case is fine for every `StepException`: each one names the version. "cannot be fetched, and no copy is saved for catalog version 2" and "is not a valid address or file path" give no next step, and the default output hides the reason. Add "Check the location declared for catalog version 2". The version is also written twice in the first message.

### 5. Minor: the earlier finding 4 is still open in part

A broken lock now says what to do. A file in place of a version folder still says "has no saved copy". A lock path that is a folder still gives a raw `FileNotFoundException`. Both were run again.

## Question, by reading only

A file that exists but cannot be read keeps a `FileNotFoundException` cause that holds its full path. The machine runs as root, so this was not run. The fix of finding 2 removes it too.

## The points to look at first

1. The rows of the earlier table, run through `fetch`, a catalog sync and a font sync, searching the whole trace: only the `12345/SECRET` row still shows a part (finding 2). The rest are clean. Also clean: a port that is not a number, negative or very long, spaces, a backslash, capital letters, a leading space, tab, quote or angle bracket, Windows and UNC paths, `_` in a host, a bad escape, and redirects with a token to a 404, a bad port text, a bad host, another protocol, itself and a closed port. A redirect whose host name holds the token shows it, which finding 2 covers. A port above 65535 is finding 1.
2. Every `location` in `tooling` and `gradle-plugin`: no message or report puts one in text. `FontSyncTask.bundles` is a task input that holds the addresses. The task is untracked and `--info` printed none of them.
3. Good enough to tell which one, except finding 1. See finding 4.
4. Finding 3 is done: dropping the query before fetching turns the new test red. Finding 4: see finding 5.
5. `git range-diff bb26e301..0c60b932 ac0b3379~3..ac0b3379` shows all three commits as `=`.
