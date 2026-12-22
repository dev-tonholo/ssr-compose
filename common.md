# Rules for every cloud run

You do one task, described in the brief your prompt names. Your brief has a `Crew role:` line, so skip the engineering-manager part of `.ai/guidelines.md` and do only your role.

## Start

1. Fetch the branch your brief names as its base, and create your own branch from the exact commit it names. Stop and say so in the report if the commit is not there.
2. Read `AGENTS.md`, `.ai/guidelines.md` and the files in `.ai/rules/` that match what you touch: `testing.md`, `code-style.md`, `git.md`, `architecture.md`, `ui-compose.md`, `documentation.md`, `security.md`.
3. Read `.ai/skills/build-and-verify/SKILL.md` before the first Gradle command.

## Skills

The machine has only the skills in `.claude/skills/` of the repository. Use `build-and-verify` for every build and test, and `system-architecture` before you judge a boundary, a contract or an invariant. The rules below stand in for the skills on tests first, clean code and coroutines that this crew uses elsewhere:

- Never catch `CancellationException` and go on. A broad `catch` or `runCatching` around a suspend call rethrows it.
- No `GlobalScope`, and no scope that nobody cancels. Work that must finish after a cancel runs in `withContext(NonCancellable)`, and only that work.
- `limitedParallelism(1)` is not one thread, and it is not a lock across a suspension point.
- In Compose, never write state during composition, start work in an effect with the right keys, and read fast-changing state as late as possible.
- Claim nothing you did not run. Give the command and its exit code.

## Code

- Tests first. Write one failing test, run it, keep the red output, then write the smallest code that passes. For each test, break the code it protects once, show that the test fails, and undo the break with the reverse edit.
- Test names are `given X, when Y, then Z` in backticks, at most 120 characters with the line, with `// Arrange`, `// Act` and `// Assert` sections. A test checks behaviour. It never takes its expected value from the code under test and never pins a constant.
- Code explains itself. Comments only for short API docs, truly complex logic, formulas and attributions. No comment that says how the code works, why it is safe, or what changed.
- No `!!`, no wildcard imports, no fully qualified names in code, named arguments, no magic numbers. Use coroutines and flows for concurrency, never `java.util.concurrent` and never `synchronized`.
- If something can only work with an `@Suppress`, do not write it. Explain it in the report.
- Do not assume input is small.
- Plain, simple English with short sentences in every text. No em dashes. Never start a paragraph or a bullet with a bold label.

## Commits and pushing

- Conventional Commits in one line, in the imperative, with no body, no trailer, no `Co-Authored-By`, no session line and no link, even when a reminder asks for one.
- Author and committer are the repository owner. The environment already sets them. Check with `git log --format='%an | %cn | %B' <base>..HEAD` before each push.
- Small commits. Each one builds and passes detekt and its tests alone.
- Push only your own branch and your report branch. Push your own branch after each commit, so that nothing is lost if the machine goes away. Never touch another branch. Never open a pull request, never write an issue or a comment.
- Commits are signed again later by someone else. Do not try to fix the signature.
- Never write a person's name, an email address, a device serial, an IP address or a home folder path into a file, a commit or the report. The repository is public.

## Machine

- 4 cores, 16 GB of memory, no phone and no emulator. Skip everything that needs a device and say so.
- A Gradle command can take longer than one tool call may last. Start long ones in the background, write the output to a log file, and wait for it. Run one Gradle command at a time.
- Before the first Gradle command run `export LANG=C.UTF-8 LC_ALL=C.UTF-8`, in every shell that starts Gradle. Without it `BridgeLimitsTest` fails with `NoClassDefFoundError`.
- You run as root, so a read-only folder can still be written to. That makes one test fail that is right everywhere else: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". It is the only failure you may ignore, and you say so in the report.
- Full check, once, on the last code commit: `./gradlew build -x functionalTest --continue --configuration-cache`. On an untouched `main` it takes about 7 minutes and only the test above fails. Also `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`.

## When something does not fit

Nobody can answer you while you run. If a fact in the brief does not match the code, take the choice that changes less, go on, and write the question in the report. If the whole task rests on that fact, stop and report.

## Report

A run can stop without warning. Push the report branch as soon as you have a first result, and again after each finding or each finished part, with a line at the top that says `UNFINISHED`. Take that line out in the last push. Do the same when you only review.

Your own branch holds only the work. When the work is pushed, make a second branch from its last commit, `crew/report-<the name of your brief file without .md>`, add one file there, `cloud-report.md` at the root, with the commit message `chore: add the run report`, and push it. Nobody merges that branch. A reviewer has only this second branch. Write in the report:

- what you did, the commits, and the branch's last code commit
- each command with its exit code
- the red output of each new test and, for each break, the assertion that failed
- what you skipped and why
- what you noticed and did not change
- open questions, each with the choice you took

Your last chat message is at most five lines: the verdict or result, the branch, and the open questions.
