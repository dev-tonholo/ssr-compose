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
