Crew role: worker · Dispatched by: engineering-manager · Item: #349 (CBOR as the default wire codec, repair of part 1)

# Goal and why

The CBOR codec came back from review. It holds against malformed frames, but it lets a peer deliver NaN and infinity, which JSON never carried, and a few smaller things are wrong. After this repair the two codecs accept the same messages, and the check in front of the decoder allocates almost nothing.

# Size

Small. About 120 changed lines in `core`. After the folds, commit `a63bf78c` together with `ec798ebe`, `cf80306f`, `26d57813` and your work must stay below 1,190 changed lines (added plus removed, without `994debc8`). Today they have about 1,110. Count it at the end and write the number in the report.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the contract.

# Base and branch

Go on with the branch `crew/349-cbor-codec`, head `26d57813`, five commits on `6e1eb651`: `a63bf78c`, `994debc8`, `ec798ebe`, `cf80306f`, `26d57813`. Push it only forward.

A repair of an existing commit is its own commit with the message `fixup! <the full subject of the commit it repairs>` (`git commit --fixup=<sha>`). This is the one exception to the Conventional Commit rule. Someone else folds them later. Do not fold them yourself.

Read the review first, it holds the cases and the proofs: `git fetch origin crew/report-349-cbor-codec-review`, then `git show FETCH_HEAD:cloud-report.md`.

# What to do

## 1. NaN and infinity never reach a peer (finding 1)

The model refuses them, as every other measure in `core` already does. `DataValue.DecimalNumber` and `DeviceContext.density` get a `require` that the value is finite. Look at `requirePlacement` in `core/document/internal/DocumentChecks.kt` for the wording. This covers both codecs, so the codec needs no code for it. `DeviceContext.isWithinBounds()` stays as it is.

This is a commit of its own: `fix(core): refuse numbers that are not finite`. Update the KDoc of both types with one `@throws` line. Tests in the test classes of the two models. One test in `MessageCodecContractTest` is not possible for JSON, which cannot write such a frame, so add one to `CborMessageCodecTest`: a `Screen` whose component value is changed to NaN in the encoded bytes gives only a decoding error.

`CborMessageCodecTest` has two tests on floats and doubles at their limits. Take NaN and the two infinities out of their lists. That is a fixup of `ec798ebe`.

Search the callers that make a `DecimalNumber` or a `DeviceContext` from a value they do not know (`producer/.../ListValues.kt`, the generated bridges of the compiler tooling, the consumer). With JSON such a value already failed when it was encoded. Now it fails when it is made. Write in the report what an author sees in each case, before and after. Change nothing there.

Search `specs/`, `docs/` and `CHANGELOG.md` for a line that says a decimal can be any number, and correct it in the same commit.

## 2. A whole number above `Long` is refused (finding 2)

In `CborFrameCheck`, an item of major type 0 or 1 whose argument does not fit a `Long` is malformed. Today `2^63` becomes `Long.MIN_VALUE`. Test: a frame with an unsigned `2^63` and one with `-2^64` in `ScreenApplied.revision` give only a decoding error, and `Long.MAX_VALUE` and `Long.MIN_VALUE` still come back exactly. The `Int` aliases stay as they are. Fixup of `ec798ebe`.

## 3. An empty array with a definite length is not a sealed value (finding 3)

The review names the case and the fix: only an array of indefinite length or of at least two items can be a sealed value. Test: the component with two slots `a` and `b`, both with `nodes = []`, written with definite lengths, is read equal to the same message with indefinite lengths. Fixup of `ec798ebe`.

## 4. The check allocates almost nothing (finding 4)

One mutable head in the reader in place of a `CborHead` per item, a `next()` that says whether there was one, and no lambda per array. The review measured 1.7 KB in place of 3 MB for 5,000 boxes with that shape. Keep it as readable as it is now: the names must say what the reader holds after `next()`. Measure the allocation on the JVM before and after with a throwaway probe (`ThreadMXBean.getThreadAllocatedBytes`, 200 warm-up calls) and write both numbers in the report. No test of the allocation in the code. Fixup of `ec798ebe`.

## 5. KDoc

`MAX_NESTING_DEPTH` in `NestingDepth.kt` says "objects and arrays". Say in one short sentence that the array that CBOR puts around a sealed value does not count. Fixup of `ec798ebe`.

# Files to change

- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/data/DataValue.kt`
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/handshake/DeviceContext.kt`
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/NestingDepth.kt`
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/internal/CborFrameCheck.kt`, `CborHeadReader.kt`
- Their tests in `core/src/commonTest`, and a document only where step 1 finds a wrong line

# Proof

Each new test is red first, and red again under its own break.

| Test | Break |
|---|---|
| given a decimal number that is not finite, when it is made, then it is refused | Remove the `require` |
| given a density that is not finite, when the context is made, then it is refused | Remove the `require` |
| given a frame that carries NaN, when it is decoded with CBOR, then only a decoding error is thrown | Remove the `require` in `DecimalNumber` |
| given a whole number above `Long`, when it is decoded with CBOR, then only a decoding error is thrown | Skip the range check |
| given empty arrays with definite lengths, when decoded with CBOR, then the message is equal | Call every array that looks like a sealed value one |

Then run the fuzz of the review again as a throwaway probe: at least 1,000,000 changed frames in all three decoders, seed 349. It gives a message or a `MessageDecodingException` and nothing else, and no decoded message has more levels in JSON than the limit.

# Commands

- `./gradlew :core:jvmTest :core:detekt` while you work
- `./gradlew :core:check :producer:check :consumer:check :contract-tests:check`, once on the head, and `:core:check` on each code commit
- The full check of the common rules, once

# Out of scope

Making CBOR the default (another branch, `crew/349-cbor-default`, already does it on top of your base: do not touch it), lone surrogates, chunked strings, a definite empty map in a nullable field, any change in `producer` or `consumer`, speed.

# When stuck

If the `require` in a model breaks a test outside `core` that is right, stop at that point, describe it and report. Do not move the check to another place.
