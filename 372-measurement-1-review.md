Crew role: reviewer · Dispatched by: engineering-manager · Item: #372 (measurement 1: the missing test screens)

# Goal and why

Review one small commit you did not write. It adds test screens to the sample server. Phone measurements that decide whether Epic #35 can close will rest on them, so a screen that does something else than its name says would spoil the numbers.

# Base

Branch `test/372/probe-screens`: base `32636dd5`, one commit. You change nothing, so you have only the report branch, `crew/report-372-measurement-1-review`.

# First step

The sample builds were never tried on this machine. Before anything else, run them on the untouched base:

- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once
- `./gradlew -p samples/server build`


If one fails, find out in a few minutes whether the machine is the cause. If it is, stop and report the error.

# Facts

- What was asked: a screen shape with prefix `single-row-of-100rows`, the same content as `single-row` with 100 rows instead of 1,000. A period of 16 ms. Six new names: `home-16`, `rows-16`, `single-row-16`, `single-row-of-100rows-1000`, `single-row-of-100rows-100`, `single-row-of-100rows-16`. Everything that existed stays exactly as it was, because old measurements refer to it.
- The number at the end of a name is the period in milliseconds.
- `specs/001-consumer-catalog-bridge/spec.md`: SC-017 (line 370), SC-018 (line 371) and the assumption at line 378 say what the screens are for.

# Check

1. The old screens build the same document as before, node for node. Show it with a run on the base and on the head, not only by reading.
2. The new shape changes one row and nothing else on each tick, and has 100 rows.
3. A period of 16 ms really ticks every 16 ms on the server, and does not queue ticks up when a client is slow. Say what happens then.
4. The three tests: does each one fail for the reason in its name? Break the code three times.
5. No measuring screen can be reached by a normal user of the sample in a way that surprises them.
6. Code rules in the common file, and the commit is one line, with no trailer.

# Commands

`./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, once, then `./gradlew -p samples/server build`. The full check of the common rules is not needed.

# Verdict

First line of the report: exactly `PASS` or `CHANGES REQUESTED`. A critical, major or medium finding means `CHANGES REQUESTED`. Then the findings with `path:line`, what goes wrong and the fix. Then one or two sentences for each point.

# Out of scope

The benchmark app, the script, library code, changing the code.
