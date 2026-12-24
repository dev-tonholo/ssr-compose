UNFINISHED

Review `small-third-wave-review`. Gradle ran with an init script outside the repository that adds Google's Maven Central mirror, because the default repository failed to serve some files. No device was used.

## 88, introduction limits: PASS

Head 35773264, base fb75ea90. No critical, major or medium finding.

### Findings

Minor, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/admission/Admission.kt` (the size branch of `admit`): no test holds the order "contract version first, size second". An app with a newer contract and a first frame over 8,192 bytes must get "too new". I moved the size branch above the version branch and all 1070 tests of `:core:jvmTest` and `:producer:test` passed. Fix: one `AdmissionTest` case, an 8,193 byte frame with prefix 2 and the set `{1}`, expecting `ContractVersionTooNew`.

Nit, `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/admission/AdmissionTest.kt` (screen width test): it guards a line that two older tests in the same file already guard (see "Repeated tests"). The brief asked for it.

Nit, `core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/handshake/AppIdentityTest.kt`: the three cases are all C0 or DEL, none is C1. C1 is refused today (probe below).

### Is the limit checked before anything is decoded

Yes, for both codecs. Only the 4 byte prefix is read before the size check. A wrapper codec that counted `decodeFirstFrame` calls saw 0 calls at 8,193 and at 10,000,000 bytes, with CBOR and with JSON, and 1 call at 8,192. The transport has still handed over the whole array by then, which is outside this item.

### Largest valid introduction

It is far under 8,192 bytes. The introduction carries one font version label, not the fonts, so an app with many fonts sends the same size. With every field at its bound, a 32 point font scale curve and three byte characters, the largest admitted frame I built is 1,637 bytes in CBOR (the wire codec) and 2,125 bytes in JSON.

### Control characters and the other planes

In each of version, variant and flavor, NUL, TAB, LF, DEL, U+0085 and U+009F give `Refusal(IntroductionNotValid, introduction = null)`, the same result as 65 characters, with both codecs. Characters outside the first plane are accepted (an emoji, U+E0001) and count as two toward the 64, so 32 emoji pass and 33 are refused. U+2028 and U+202E are accepted, since they are not ISO controls. The language tag still accepts control characters, which the brief left out on purpose.

### Checks

1. Brief: every line is done. The two extra files (`docs/limitations.md`, two design files) follow `documentation.md` rule 8 and the brief's "what could go stale". Nothing outside scope changed.
2. Callers: `Admission` is the only production caller of `AppIdentity.isWithinBounds`, and `ProducerSession` the only caller of `admit`. A version name with a trailing newline is now refused, which is what research R14 asks.
3. Probes: one throwaway `ProbeTest` in `:producer`, exit 0, removed.
4. Breaks, each with `:core:jvmTest :producer:test`: control check removed, and each of the three fields checked for length only (1 failure each, the control character test); `>` to `>=` (the 8,192 test); size branch removed (the 8,193 test and `RefusalTest`); device bounds removed (screen width, language and density tests); size branch moved above the version branch (0 failures).
5. Each of the three commits: `detekt :core:jvmTest :producer:test`, exit 0.
6. Rules: no `!!`, no wildcard import, no new comment besides KDoc, one line commit messages with no trailer.
7. Documents: `messages.md`, `data-model.md`, `tasks.md`, the designs and `limitations.md` agree with the code.

Full check on 35773264: `./gradlew build -x functionalTest --continue --configuration-cache` exit 1, with one failure, `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root). `check-links.py` exit 0, `sync-agents.py --check` exit 0.

Security rules: 1 and 2 (transport encryption) not touched. 3 and 4 are the consumer's, not touched. 5 (session state) not touched. 6 (action IDs) not touched. 7 (handshake input) is what this change tightens, and it holds. 8 (logging) holds, nothing is logged. 9 (secrets) and 10 (personal names) hold.
