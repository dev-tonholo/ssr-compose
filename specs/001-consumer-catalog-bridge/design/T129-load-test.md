# Load test (T129)

Details of [T129](../research.md#load-test-t129).

The load test serves real sessions through `Producer.serve` in one JVM. Each app is faked by an object that is its own `Connection`: it introduces itself, opens the 50-row screen, decodes each `Screen`, checks that all its texts are the ones of its own session, and acknowledges it. It uses no coroutine of its own. Its own share of the memory is about 1.5 KB for each session, measured with 4,000 clients, which is 0.2% of the live heap of a `rows` session and 3% of the live heap of an `empty` one.

Sessions open in stages. The first one has at most 100 sessions, because the heap one session needs is not known before it. After each stage, arrivals stop, garbage is collected, and heap, native memory and swap are read. The figure per session is the slope between the first and the last stage, so one-off costs are not in it. The ramp stops when the machine has less memory left than the run keeps free (3 GB in the full run), when the process holds more than the resident limit (22,000 MB, or 40,000 MB in the full run), when it has memory in swap, or when the next stage would fill the heap past 85%. The warm up asks for the same room before each of its sessions. A refusal there ends the run with no session held, no memory reading and no timed phase.

With a `rate`, the sessions of a stage arrive that many a second, whether or not the ones before have their screen, and the clock starts again at each stage. Time to first screen counts from when a session was due to arrive until the producer hands the first `Screen` to the connection, before the fake app decodes it. It has no network, decoding on the device or drawing in it. So it can show that SC-005 cannot hold at an arrival rate, and never that it holds. Each stage prints the 50th, 95th and 99th percentile, the maximum and the most sessions that waited at once, and judges the 99th percentile against one second. A stage line says how many sessions it covers, and a stage that was cut short gives no verdict.

After the ramp, the sessions are held for 60 seconds with nothing to do, or for `hold` seconds. No frame may be sent to any of them, and one fails the run. With `hold=0` the hold is skipped, and a line says that nothing was watched.

With a `rate`, after the hold, up to 300 held sessions leave and as many arrive at once. That gives the new screens a second, as the number divided by the time to the last first screen, and the processor time of the scene thread for each new screen. When the machine has no room for the whole burst, a line says so and how many sessions the next lines cover.

Last, the counter that the first row of every `rows` screen shows goes up, three times. Each write is timed from just before it until each client gets the new value. It prints the time to the first, the median, the 95th percentile and the last session, the sessions reached a second and the processor time of the scene thread for each session. A write waits 30 seconds plus 20 ms for each session. Sessions that did not answer by then are counted and named, and the run fails. The `empty` screen has no counter, so this step is skipped. In a run with 10,000 sessions the fake apps decode each write on the same threads as the server. A line that says the clients disturbed the times is expected there, and the write times are then an upper bound.

Each timed phase also prints its wall time, the processor time of the scene thread and of the process, the time in garbage collection, the share of the fake apps and the load average at its end. That share is the time the fake apps spend answering frames. It leaves out the introduction each one encodes, and it is a share of the whole process, with garbage collection and the compiler threads in it. Above a 10% share, the clients disturbed the times. When the load average at the start of the run is above 1, or cannot be read, every line with a measured duration of a phase says that the times are not valid. Without a `rate`, sessions open one after another, the ramp prints no time and no sessions leave. The hold and the writes still run.

Each stage also prints the memory in use after a collection for each session, from the base, beside the budget of 2,867 KB. That line is for the eye and is not a check.

The load test covers SC-011 for one catalog version, and only with the `rows` screen. T103 adds the ten versions and the hostile session. A run with that screen that asked for 10,000 sessions and did not meet SC-011 ends with status 1. SC-011 is also not met when any reading of the run found the process in swap, or when swap could not be read, as on macOS.

The full run needs the machine alone and Java 21 or later:

```sh
./gradlew --no-daemon -Pkotlin.compiler.execution.strategy=in-process :producer:loadTestArgs
set -o pipefail
java -Xms<heap>m -Xmx<heap>m @producer/build/load-test/java.args \
  sessions=10000 stage=1000 floor=1500 margin=1500 resident=40000 | tee load-report.txt
```

## Results

The program ran twice with 10,000 sessions of the 50-row screen on 2026-12-22, on a Linux laptop with an AMD Ryzen 7 5800H (16 threads, 31 GB of memory), with Java 21.0.13.1, `-Xms10g -Xmx10g` and revision `28e8be35`. Both runs held every session, so the producer at `28e8be35` met SC-011 for one catalog version. The producer has changed since then. For example, each open screen now also keeps a flow of the viewport and a coroutine that reads it. No later producer was measured with 10,000 sessions, so the run is to be repeated.

| Figure | Run 1 | Run 2 |
|---|---|---|
| Sessions held | 10,000 of 10,000 | 10,000 of 10,000 |
| Live heap for each session | 804 KB | 808 KB |
| Native memory for each session | 261 KB | 267 KB |
| Both for each session | 1,065 KB | 1,075 KB |
| Heap used by all sessions after a collection | 8,063,604 KB | 8,100,355 KB |
| Resident memory of the process | 13,527,944 KB | 13,614,152 KB |
| Memory left on the machine | 15,796,036 KB | 15,521,612 KB |
| Swap | 0 KB | 0 KB |

From 2,100 sessions on, the figure for each session stayed between 1,065 and 1,094 KB in the first run and between 1,073 and 1,082 KB in the second, so it does not grow with the number of sessions.

The laptop was not alone: it ran other programs, and a Gradle build during the second run, and its processor was in the `powersave` mode. So no time of these runs counts, and none is given here.
