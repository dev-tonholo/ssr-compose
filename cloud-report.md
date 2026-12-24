PASS

Second look at `feat/82/optional-slot-with-values`, head `62b10007af9e89fb2d3c6dec404aed37aa5944db`, base `b9eaa4677082ce5a68320fbf16d16bafac973672`. No critical, major or medium finding. I found no shape inside the limits that does not compile.

## Findings

### 1. Minor: the R16 method size table no longer matches the column above it

Where: `specs/001-consumer-catalog-bridge/design/R16-scale-and-build-performance.md`, "Largest method of one created bridge".

The `code_length` row now says 12,434. The table below says the largest method at 118 parameters is 9,582 bytes. The scale test on the head prints, without and with source information:

| Shape | Table | Scale test |
|---|---|---|
| Optional text | 9,581 | 12,426 / 12,434 |
| Required text | 7,078 | 7,899 / 7,907 |
| Required callback | 9,530 | 9,523 / 9,531 |
| Optional slot | 9,582 | 9,436 / 9,444 |
| Required slot | 7,080 | 7,073 / 7,081 |
| Text argument slot | 1,260 | 1,377 / 1,385 |
| Mix | 8,831 | 9,659 / 9,667 |

The diff does not change how the body of an optional text is made, so the table was likely stale before this delivery (inferred, the base was not run). A reader can take 9,582 for the worst method. No limit is at risk, since all are far under 32,767. The paragraph before the table does say that no committed test repeats it, but not that it is older.

Smallest fix, one sentence above the table: "These are older measurements. For the largest method today, see `code_length` in the table above."

### 2. Nits

- The new numbers "100 compile and 118 fail" and "59,522 bytes" are not in the R16 list of numbers that no committed test repeats. Both are right (checked below). Add them to that bullet.
- `tasks.md:200` (T048) still calls 55,509 the widest shape. It is 55,541 now. The briefs keep `tasks.md` out of scope.
- `producer-api.md:89` says created bridges take "slots that pass no arguments". A required slot with arguments is also a parameter of its bridge, which only throws. Line 99 says so, so nobody is misled.
- The R16 function boundaries of 177 and 178 are for the text argument shape, which is no longer the widest. The text does not claim they are. The boundary of the flag lists shape was not measured.

## What to check

1. All of these compile and every class loads (throwaway test, removed):
   - 118 slots with 10 lists of text, whole, decimal and flag, with 64 character component and parameter names and a 255 byte package. The widest text is 59,522 bytes, for flags.
   - The same with 10 plain values of each kind, without source information, and with non ASCII names.
   - 118 slots with 1 to 9 lists of flags.
   - Half of 118 as optional slots without arguments, and 117 plus 1.
   - 118 slots plus 500 skipped ones.
   - A mix of slots, lists, callbacks, decimals and optional slots.
   - 150 functions of 118 slots with 10 lists of flags.
2. A caller of 118x12, 80x19, 118x22 and 1x23 lists, of one slot with 11, and of 11 among 120 parameters gets "cannot get a bridge" for each such slot. 119 slots, and 119 plus 2 skipped, get "has 119 parameters, and a bridge can have at most 118". The only other error in each case is Kotlin's "Unresolved reference 'Bad'", as for any refused component. A mention in a comment gives no error.
3. With `MAX_SLOT_ARGUMENTS = 12`, `BridgeLimitsTest` ran 50 tests and 1 failed: `required slot with the most lists of flags` (`AssertionFailedError`, `BridgeLimitsTest.kt:54`). With the limit at 12, 100 slots of 12 lists of texts compile and 118 end in `UTF8 string too large`. The constant was restored.
4. The other changed sentences are true. The scale test confirms eight shapes, 55,541, `max_locals` 266, `code_length` 12,434, and which shapes give the widest pool and the longest method. No text in `docs` or `specs/001-consumer-catalog-bridge` says a slot can pass 22 arguments. See the findings for the table.
5. Each commit alone passes, see below.
6. Both pass on the head.

Both commits have a one line message with no body and no trailer. No added Kotlin line is over 120 characters. The full build was not run, as the brief says. No device checks.

## Commands

| Command | Revision | Exit |
|---|---|---|
| `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` | `6b0dc29` | 0 |
| the same | `62b1000` | 0 |
| `./gradlew :gradle-plugin:functionalTest --configuration-cache` | `62b1000` | 0, 66 tests, 0 failures |
| `./gradlew :compiler-plugin:scaleTest --tests '*widest class*' --configuration-cache -i` | `62b1000` | 0 |
| `./gradlew :compiler-plugin:test --tests '*BridgeLimitsTest' --configuration-cache` with the limit at 12 | `62b1000` plus the break | 1, expected |
| `python3 .ai/scripts/check-links.py` | `62b1000` | 0, 381 links |

The plugin portal could not resolve the Kotlin plugin, so an init script outside the repository put the Google mirror first, also in the TestKit home. Two first tries of the first command failed for this setup reason, and one throwaway probe failed to compile before I fixed it.

## Open questions

None.
