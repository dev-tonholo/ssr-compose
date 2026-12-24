# Compat probe report

UNFINISHED

## Commands

| Command | Exit | Note |
|---|---|---|
| `./gradlew :compiler-plugin:test` | 1 | Dependency download failed: random 404 from Maven Central and the plugin portal. No code ran. |
| `./gradlew -I mirror.init.gradle.kts :compiler-plugin:test --refresh-dependencies` | 0 | 192 s. |

The init script lives outside the repository. It only adds a Google mirror of Maven Central in front of the usual repositories.

## Step 1, baseline

287 tests in 35 classes, 0 failures, 0 errors, 1 skipped. Test time 67 s.

## Step 2, source break

2.4.20, 2.4.21 and 2.5.20-Beta1 compile the main sources with no error (exit 0). 2.4.0 and 2.4.10 fail with 7 errors (exit 1). No metadata flag was needed.

## Step 3a, link check

Exit 0 for every run. 110 classes, 3829 member references. Problems: 2.5.0: 0, 2.4.0: 5, 2.4.10: 5, 2.4.20: 1, 2.4.21: 1, 2.5.20-Beta1: 26.

Tables follow.

## Steps 3b and 4, test runs

Main classes on 2.5.0, test class path forced to the version: 2.4.0 and 2.4.10 fail 103 of 287, 2.4.20 and 2.4.21 fail 8 (7 are a test fixture that needs language version 2.5), 2.5.20-Beta1 fails 87. Everything on 2.5.20-Beta1: 287 tests, 0 failures, exit 0.
