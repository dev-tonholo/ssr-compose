# #386, load test: repair of the three points on #513 and of the review

The points 1 to 14 are done. Every row of the review's breaks table ends with exit 1. One thing in the brief cannot hold as written: the autosquash does not apply without conflicts. See "Folding".

Work branch `crew/386-times-repair`, base `a808a027`, last code commit `e04bf43`.

## Commits

All are `fixup!` commits. In order:

| Commit | Repairs | Points |
|---|---|---|
| `75db481` | `59f6390d` (#513) | 1 |
| `2c34141` | `59f6390d` (#513) | 2 |
| `afbc28f` | `de66d3b5` (#513) | 3 |
| `bcf3a25` | `b4f13029` | 4 |
| `2ee8c2b` | `b4f13029` | 9, time of a first screen |
| `440f13f` | `28b0553c` | 8, 9 meter differences and fake apps time |
| `477e3d5` | `5cf3e4de` | 6, 7, 12 |
| `dd50e46` | `5cf3e4de` | 11 |
| `789efe8` | `44f0aed6` | 13, and the design text for 12 |
| `2c33fc2` | `a3eca862` | 10 hold, 14 |
| `aa2ffb9` | `dab0eefc` | 5, 10 writes |
| `5e857bc` | `a808a027` | 13 disturbed writes, design text for 14 |
| `e04bf43` | `59f6390d` (#513) | the point 2 test did not compile on the folded #513 commit |

## Folding

`GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 43e06bd4` stops with conflicts. Two causes cannot be avoided by a fixup that is right for its commit:

- Point 1 changes `conclude`, and `5cf3e4de` and `a3eca862` change the same lines.
- Point 3 changes a paragraph of `quickstart.md` that is one line, and `44f0aed6` and `a808a027` change the same line.

The others are the same effect in `PhaseMeter`, `PhaseMeterTest` and the design text. I chose code that is right in every folded commit over a clean apply. With the resolutions below the rebase ends, `git diff` against `crew/386-times-repair` is empty, and each folded code commit passes `./gradlew :producer:check --configuration-cache` (exit 0, seven commits).

Run this from the root of a worktree at the head of the work branch, with `S` set to a folder that holds the six files below. It was run as written, apart from the value of `S`.

```sh
Q=specs/001-consumer-catalog-bridge/quickstart.md
D=specs/001-consumer-catalog-bridge/design/T129-load-test.md
step() { git add -A; GIT_EDITOR=true git rebase --continue; }
GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 43e06bd4
python3 -I $S/r1.py && step
git checkout --ours $Q && python3 -I $S/r2.py && step
python3 -I $S/r3.py && step
python3 -I $S/r4.py && step
git checkout --theirs $Q && python3 -I $S/r2.py && step
git checkout --ours $D && python3 -I $S/r5.py && step
python3 -I $S/r6.py && step
git checkout --theirs $Q $D && python3 -I $S/r2.py && python3 -I $S/r5.py && step
```

`r1.py`:

```python
p='producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/LoadRun.kt'
s=open(p).read()
def block(s,start,end,new):
    a=s.index(start); b=s.index(end,a)
    return s[:a]+new+s[b:]
s=block(s,'        val stopped = ramp(held = held)\n','        coroutineContext.cancelChildren()','''        val stopped = ramp(held = held)
        val status = conclude(held = held, stopped = stopped)
        report.notChecked()
''')
s=block(s,'    private fun conclude(','        val problem = problems.first\n        if','''    private fun conclude(held: HeldSessions, stopped: StopReason?): Int {
        val availableKb = host.availableKb()
        val swappedKb = swap.read()
        val count = held.checkedCount()
        val why = stopped?.let { "the ramp stopped for ${it.label}" } ?: "the ramp did not stop early"
        report.line(
            text = "held $count of ${settings.sessions} sessions with the ${settings.screen.label} screen; $why",
        )
        report.environment(availableKb = availableKb, swappedKb = swappedKb)
''')
assert s.count('held = reached,')==1
s=s.replace('held = reached,','held = count,')
open(p,'w').write(s)
```

`r2.py`:

```python
p='specs/001-consumer-catalog-bridge/quickstart.md'
s=open(p).read()
old='The run with 10,000 sessions needs about 14 GB of free memory, and the machine alone if its times are to count.'
new="The process of a run with 10,000 sessions held up to 13,614,152 KB of resident memory at revision `28e8be35` ([table](design/T129-load-test.md#results)). The run keeps another 3,000 MiB free for the machine (`floor=1500 margin=1500`). It needs the machine alone if its times are to count."
assert s.count(old)==1
open(p,'w').write(s.replace(old,new))
```

`r3.py`:

```python
import re
D='producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/'
def resolve(name, new):
    s=open(D+name).read()
    s,n=re.subn(r'<<<<<<< .*?\n.*?>>>>>>> .*?\n', lambda m: new, s, flags=re.S)
    assert n==1
    open(D+name,'w').write(s)
resolve('PhaseMeter.kt','    private val clientTime: ClientTime = ClientTime(),\n')
resolve('PhaseMeterTest.kt','''    private val sceneName = "$SCENE-${System.nanoTime()}"
    private val fakeApps = ClientTime()
    private val meter = PhaseMeter(clientTime = fakeApps, loadAverage = { 0.0 }, sceneThread = sceneName)
''')
```

`r4.py`:

```python
import re
p='producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/LoadRun.kt'
s=open(p).read()
news=['''        val reached = held.checkedCount()
        arrivals?.newScreens(held = held, mayOpenAfter = host.mayOpenAfter)
        val status = conclude(held = held, reached = reached, stopped = stopped)
        report.notChecked(timedScreens = arrivals != null)
''','''        report.line(
            text = "held $reached of ${settings.sessions} sessions with the ${settings.screen.label} screen; $why",
        )
        report.environment(availableKb = availableKb, swappedKb = swappedKb, loadAverage = loadAverage)
''']
s,n=re.subn(r'<<<<<<< .*?\n.*?>>>>>>> .*?\n', lambda m: news.pop(0), s, flags=re.S)
assert n==2
def sub(a,b):
    global s; assert s.count(a)==1,a; s=s.replace(a,b)
sub('private fun conclude(held: HeldSessions, stopped: StopReason?): Int {','private fun conclude(held: HeldSessions, reached: Int, stopped: StopReason?): Int {')
sub('''        val swappedKb = swap.read()
        val count = held.checkedCount()
''','''        val swappedKb = swap.read()
        val loadAverage = host.loadAverage()
        held.checkedCount()
''')
sub('held = count,','held = reached,')
open(p,'w').write(s)
```

`r5.py`:

```python
p='specs/001-consumer-catalog-bridge/design/T129-load-test.md'
s=open(p).read()
def sub(a,b):
    global s; assert s.count(a)==1,a; s=s.replace(a,b)
sub("and judges the 99th percentile against one second.","and judges the 99th percentile against one second. A stage line says how many sessions it covers, and a stage that was cut short gives no verdict.")
sub("and the processor time of the scene thread for each new screen.","and the processor time of the scene thread for each new screen. When the machine has no room for the whole burst, a line says so and how many sessions the next lines cover.")
sub("Above a 10% share, the clients disturbed the times.","That share is the time the fake apps spend answering frames. It leaves out the introduction each one encodes, and it is a share of the whole process, with garbage collection and the compiler threads in it. Above a 10% share, the clients disturbed the times.")
sub("every line with a time says that the times are not valid.","every line with a measured duration of a phase says that the times are not valid.")
open(p,'w').write(s)
```

`r6.py`:

```python
import re
D='producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/'
def resolve(name, new):
    s=open(D+name).read()
    s,n=re.subn(r'<<<<<<< .*?\n.*?>>>>>>> .*?\n', lambda m: new, s, flags=re.S)
    assert n==1
    open(D+name,'w').write(s)
resolve('LoadRun.kt','''        timedPhases(held = held)
        val status = conclude(held = held, reached = reached, stopped = stopped)
''')
resolve('PhaseMeter.kt','    private val clientWork: ClientWork = ClientWork(),\n')
resolve('PhaseMeterTest.kt','''    private val sceneName = "$SCENE-${System.nanoTime()}"
    private val fakeApps = ClientWork()
    private val meter = PhaseMeter(clientWork = fakeApps, loadAverage = { 0.0 }, sceneThread = sceneName)
''')
```

## What changed

1. `conclude` takes the last host readings, then counts the sessions, then prints. SC-011 still uses the count from the ramp on the head. On the folded #513 commit, which has no timed phases, it uses the count taken after the readings.
2. `StopRule` takes `SwapReadings` and stops on `worst`. One effect to know: swap seen by the reading at the start of the run now also stops the ramp.
3. `quickstart.md` gives 13,614,152 KB (the larger of the two runs in the table) and the 3,000 MiB apart, with `28e8be35` and the link. The design does not have the 14 GB sentence.
4. A stage line says `N of M sessions`. A stage cut short says `no verdict on SC-005`. A burst without room prints `new screens: no room for X of Y sessions; the next lines cover Z sessions`. The run still passes.
5. `hold=0` prints `hold: skipped, nothing was watched` and meters nothing.
6. Point 11: the test is now named `then its stages print no time`.
7. Two parameters exist only so that tests can set them: `LoadClient(codec)` and a default for `PhaseMeter(clientWork)`. The default also keeps the new tests free of the `ClientTime` to `ClientWork` rename.

## Proof

Red before the code:

| Test | Red |
|---|---|
| session cancelled in the last reading of the host | `AssertionFailedError at LoadRunEndingSessionTest.kt:109` |
| swap gone after a stage saw it | `AssertionFailedError at LoadRunTest.kt:125` |
| line says how many sessions a stage covers | `AssertionFailedError at ArrivalPhasesTest.kt:42` |
| stage cut short gives no verdict | `AssertionFailedError at ArrivalPhasesTest.kt:55` |
| no room for the whole burst | `AssertionFailedError at ArrivalPhasesTest.kt:82` |
| hold of no time | `AssertionFailedError at HoldPhaseTest.kt:34` |

The review's breaks, replayed together on `e04bf43` with `./gradlew :producer:loadHarnessTest --rerun`, each undone afterwards:

| Break | Exit | Failed assertion (the one that matters) |
|---|---|---|
| `report.stage(reading)` removed | 1 | `LoadRunTest.kt:25` and five others |
| `held.close(count = leaving)` removed | 1 | `ArrivalPhasesTest.kt:69` |
| waiting count never goes down | 1 | `ArrivalsTest.kt:88` |
| write lines use `report.line` | 1 | `LoadRunArrivalTest.kt:93` |
| verdict judged on the median | 1 | `ArrivalPhasesTest.kt:29` |
| screen time taken after decoding | 1 | `LoadClientArrivalTest.kt:16` |
| `clients = Duration.ZERO` in the meter | 1 | `PhaseMeterTest.kt:90` |
| scene thread total, not difference | 1 | `PhaseMeterTest.kt:62` |
| hold runs after a problem | 1 | `HoldPhaseTest.kt:22` |
| no `checkedCount` after timed phases | 1 | `LoadRunEndingSessionTest.kt:109` |
| writes go on after a problem | 1 | `StateWritePhaseTest`, `assertEquals` on the lines of write 2 |
| process total, not difference | 1 | `PhaseMeterTest.kt:77` |

Two more, for tests whose setup changed: a meter that finds no scene thread fails `PhaseMeterTest.kt:32`, `:47` and `:62`; a `StopRule` that ignores the heap fails `StopRuleTest.kt:21`, `:36` and `:72`.

Other breaks run while working, all exit 1: verdict never cut short and the count in the stage line (`ArrivalPhasesTest.kt:55`), no line for a burst without room (`:82`), `hold=0` no longer skipped (`HoldPhaseTest.kt:34`), stop on the current swap reading only (`LoadRunTest.kt:125`).

Point 8 has no red proof. Each test instance now has its own scene thread name and joins that thread before it ends. The failure the review saw once was not reproduced.

## Commands

All on `e04bf43` unless said.

| Command | Exit |
|---|---|
| `./gradlew :producer:loadHarnessTest --rerun` on the base | 0 |
| `./gradlew :producer:loadHarnessTest --rerun`, 10 times in a row | 0 all ten |
| `./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100 rate=10"` | 0 |
| `./gradlew :producer:loadTest -PloadArgs="sessions=60 stage=20 rate=10 hold=2"` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew :producer:check --configuration-cache` on each folded code commit | 0 all seven |

Maven Central answered 429 many times. The same commands were run again until they went through.

In the two load test runs every stage, the hold (0 frames), the burst and three writes completed, and every session got each write. SC-011 was "not checked". Some writes said that the clients disturbed the times. These runs are no result for any time: the machine is a 4 core cloud container.

## Sizes

Added plus removed lines after folding: #513 1,168, arrivals 1,178, writes 562. All are under 1,200, but arrivals has little room left.

The repair is 474 changed lines, above the "under 400" of the brief. Most of it is new test files.

## History note

One push of the second commit failed detekt on long lines in `StopRuleTest`. I amended that commit and pushed it again with `--force-with-lease`, on the work branch only, before any other commit.

## Skipped

Anything on a device, and a run with 10,000 sessions.

## Noticed and not changed

- `quickstart.md` now says 3,000 MiB, and the design says "3 GB in the full run" for the same free memory.
- A burst or stage line can say "1 sessions".

## Open questions

- The autosquash has conflicts. Choice taken: keep each folded commit right, and give the resolutions above.
- The repair is over the size in the brief. Choice taken: keep every point and its test.
- A run whose burst had no room still passes, as the brief says. Its write times then cover fewer sessions, and the new line says how many.
