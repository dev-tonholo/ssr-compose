# DONE: #82 optional slot with values, repair

One required slot can now pass at most 10 arguments. The widest signature with this limit, 118 required slots with 10 lists of flags each, has 59,522 bytes of the 65,535 a class file text can hold (read with `javap -v` from a throwaway compile).

## Commits

Branch `fix/82/slot-argument-limit`, from `b4822856bbb8d6c20bf58829022ad574b5ede5b4`. Last code commit: `d1dfd97`. Branch head: `bb9200c` (documents only).

- `d1dfd97` `fix(compiler-plugin): keep the signature of a wide bridge within a class file`
- `bb9200c` `docs(spec): say which slots count for a bridge`

## Commands

`slots and limits` is `./gradlew :compiler-plugin:test --tests '*BridgeSlotsTest' --tests '*BridgeLimitsTest' --configuration-cache`.

| Command | When | Exit |
|---|---|---|
| slots and limits | new tests, constant still 22 | 1, 59 tests, 1 failed |
| slots and limits | break, constant 12 | 1, 2 failed |
| slots and limits | break, constant 11 | 1, 1 failed |
| slots and limits | break, constant 9 | 1, 1 failed |
| slots and limits | constant 10 | 0 |
| `./gradlew :compiler-plugin:scaleTest --tests '*widest class*' --configuration-cache -i` | tree of `d1dfd97` before the commit, code unchanged after | 0 |
| `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` | before `d1dfd97` | 0 |
| the same | before `bb9200c` | 0 (tasks up to date, only documents changed) |
| `python3 .ai/scripts/check-links.py` | before each commit | 0 |

Before the tests ran, four runs failed for setup reasons. Maven Central was not reachable, so an init script in the Gradle home, outside the repository, put the Google mirror first (two runs failed). Then the new test shape did not compile twice (type inference), which was fixed in the test.

## Red output and breaks

- `given a required slot with 11 arguments, when compiled, then the component is refused`: red at 22, and again with the break at 11 and at 12: `AssertionFailedError: assertTrue(actual = result.messages.contains(expected), message = result.messages)`.
- `given a required slot with 10 arguments, when a screen places it, then the only error names the slot`: break at 9: `AssertionFailedError: assertEquals(expected = 1, actual = errors.size, message = result.messages)`.
- `required slot with the most lists of flags` (in `given the largest parameter count, ...`): break at 12: `assertEquals(expected = ExitCode.OK, actual = result.exitCode, ...)`, expected `OK` but was `INTERNAL_ERROR`, from `java.lang.IllegalArgumentException: UTF8 string too large`. It passes at 22, because 20 arguments and more give a smaller signature, so its red run is this break.

## Checked for the R16 paragraph

With the constant set to 22 for a throwaway test, then removed: 100 required slots with 12 lists of texts compile, 118 end in `INTERNAL_ERROR`.

## SCALE lines

```
SCALE | fullest bridge class | optional text/false | constant pool 55122 | methods 300 | fields 0 | interfaces 0 | longest utf8 65534 | code 12426 | stack 135 | locals 266 | units 136 | array dimensions 0 | longest metadata chunk 65534
SCALE | fullest bridge class | optional text/true | constant pool 55426 | methods 300 | fields 0 | interfaces 0 | longest utf8 65534 | code 12434 | stack 135 | locals 266 | units 136 | array dimensions 0 | longest metadata chunk 65534
SCALE | fullest bridge class | required text/false | constant pool 55118 | methods 300 | fields 0 | interfaces 0 | longest utf8 65535 | code 7899 | stack 131 | locals 144 | units 132 | array dimensions 0 | longest metadata chunk 65535
SCALE | fullest bridge class | required text/true | constant pool 55422 | methods 300 | fields 0 | interfaces 0 | longest utf8 65535 | code 7907 | stack 131 | locals 144 | units 132 | array dimensions 0 | longest metadata chunk 65535
SCALE | fullest bridge class | required action/false | constant pool 55121 | methods 300 | fields 0 | interfaces 0 | longest utf8 65534 | code 9523 | stack 131 | locals 144 | units 132 | array dimensions 0 | longest metadata chunk 65534
SCALE | fullest bridge class | required action/true | constant pool 55425 | methods 300 | fields 0 | interfaces 0 | longest utf8 65534 | code 9531 | stack 131 | locals 144 | units 132 | array dimensions 0 | longest metadata chunk 65534
SCALE | fullest bridge class | optional slot/false | constant pool 55119 | methods 300 | fields 0 | interfaces 0 | longest utf8 65535 | code 9436 | stack 135 | locals 148 | units 136 | array dimensions 0 | longest metadata chunk 65535
SCALE | fullest bridge class | optional slot/true | constant pool 55423 | methods 300 | fields 0 | interfaces 0 | longest utf8 65535 | code 9444 | stack 135 | locals 148 | units 136 | array dimensions 0 | longest metadata chunk 65535
SCALE | fullest bridge class | required slot/false | constant pool 55115 | methods 300 | fields 0 | interfaces 0 | longest utf8 65534 | code 7073 | stack 131 | locals 144 | units 132 | array dimensions 0 | longest metadata chunk 65534
SCALE | fullest bridge class | required slot/true | constant pool 55419 | methods 300 | fields 0 | interfaces 0 | longest utf8 65534 | code 7081 | stack 131 | locals 144 | units 132 | array dimensions 0 | longest metadata chunk 65534
SCALE | fullest bridge class | required slot with a text argument/false | constant pool 55205 | methods 300 | fields 0 | interfaces 0 | longest utf8 65534 | code 1377 | stack 131 | locals 132 | units 132 | array dimensions 0 | longest metadata chunk 65534
SCALE | fullest bridge class | required slot with a text argument/true | constant pool 55509 | methods 300 | fields 0 | interfaces 0 | longest utf8 65534 | code 1385 | stack 131 | locals 132 | units 132 | array dimensions 0 | longest metadata chunk 65534
SCALE | fullest bridge class | mixed/false | constant pool 55174 | methods 300 | fields 0 | interfaces 0 | longest utf8 65534 | code 9659 | stack 135 | locals 178 | units 136 | array dimensions 0 | longest metadata chunk 65534
SCALE | fullest bridge class | mixed/true | constant pool 55478 | methods 300 | fields 0 | interfaces 0 | longest utf8 65534 | code 9667 | stack 135 | locals 178 | units 136 | array dimensions 0 | longest metadata chunk 65534
SCALE | fullest bridge class | required slot with the most lists of flags/false | constant pool 55237 | methods 300 | fields 0 | interfaces 0 | longest utf8 65535 | code 1377 | stack 131 | locals 132 | units 132 | array dimensions 0 | longest metadata chunk 65535
SCALE | fullest bridge class | required slot with the most lists of flags/true | constant pool 55541 | methods 300 | fields 0 | interfaces 0 | longest utf8 65535 | code 1385 | stack 131 | locals 132 | units 132 | array dimensions 0 | longest metadata chunk 65535
```

## Changed beyond the brief's sentences, in R16

The scale test printed larger values than the "Real plugin" column, so it now has constant pool 55,541 (was 55,509), `max_locals` 266 (was 148) and `code_length` 12,434 (was 9,772). The last two come from the optional text shape, not from the new shape. Two sentences would then have been false, so I changed them too: which shape has the widest constant pool (now the lists of flags) and which has the longest method (now optional texts). The paragraph on the function limit no longer calls the text argument shape the widest. Its figures of 177 and 178 functions are unchanged.

## Skipped

- Full check: the brief leaves it to the engineering manager.
- Device checks: no device here.

## Noticed and not changed

- The estimate in the brief (484 bytes for one slot, about 57,100 in total) counts one `Integer`. The created type has two, so the measured total is 59,522. The limit of 10 still fits.
- `tasks.md` T048 still calls 55,509 the widest shape. `tasks.md` is out of scope.
- The R16 table "Largest method of one created bridge" was not measured again. It may be older than the new `code_length` value.
- The function boundaries of 177 and 178 were not measured again for the new shape, which uses 32 more constant pool entries than the text argument shape.

## Open questions

None.
