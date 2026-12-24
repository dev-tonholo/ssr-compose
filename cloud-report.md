FAIL

# full-check-52-423

| Branch | Commit | Command | Exit | Tests ran / failed |
| --- | --- | --- | --- | --- |
| crew/check-52-option | 189402ab79ee33805748cfa33ab6fb9968aaa4af | `./gradlew build --continue --configuration-cache --console=plain` | 1 | 3374 / 2 (3 skipped) |
| crew/check-52-option | 189402ab79ee33805748cfa33ab6fb9968aaa4af | `./gradlew -p build-logic test --console=plain` | 0 | 7 / 0 |
| crew/check-52-option | 189402ab79ee33805748cfa33ab6fb9968aaa4af | `python3 .ai/scripts/check-links.py` | 0 | none |
| crew/check-52-option | 189402ab79ee33805748cfa33ab6fb9968aaa4af | `python3 .ai/scripts/sync-agents.py --check` | 0 | none |
| test/423/functional-test-inputs | c4883f7376a9fe7eb1b7d7199a351109bc48230b | `./gradlew build --continue --configuration-cache --console=plain` | 1 | 3350 / 1 (3 skipped, 2636 restored from the build cache) |
| test/423/functional-test-inputs | c4883f7376a9fe7eb1b7d7199a351109bc48230b | `./gradlew -p build-logic test --console=plain` | 0 | 7 / 0 |
| test/423/functional-test-inputs | c4883f7376a9fe7eb1b7d7199a351109bc48230b | `python3 .ai/scripts/check-links.py` | 0 | none |
| test/423/functional-test-inputs | c4883f7376a9fe7eb1b7d7199a351109bc48230b | `python3 .ai/scripts/sync-agents.py --check` | 0 | none |

## Failures on crew/check-52-option

`SsrComposePluginTest`, "given no block, when the setup is read, then the build fails and names both blocks" (`:gradle-plugin:functionalTest`). It failed again when run alone on the same commit. It is an `org.opentest4j.AssertionFailedError`. The message is the output of the fixture build, which failed with:

```
A problem occurred configuring root project 'fixture'.
> Could not create task ':printCompilerSetup'.
   > Cannot query the value of Gradle property 'ssrFixtureCompileTask' because it has no value available.
```

`LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache, when unpacked, then the error names the home and property". This is the known failure as root. Message: "Expected an exception of class java.lang.IllegalStateException to be thrown, but was completed successfully".

## Failures on test/423/functional-test-inputs

In step 2 only the known `LayoutlibRuntimeUnpackTest` failure, with the same message as above.

Step 2 restored 2636 test results from the build cache, so those tests did not execute. I ran their tasks again with `--rerun` and `--continue` (`:consumer`, `:contract-tests`, `:core`, `:core-testing` and `:producer` test tasks). That command exited 1 with one failure:

`ChangingScreenContractTest`, "given a shown screen, when a component changes once while another always changes, then it is shown[jvm]" (`:contract-tests:jvmTest`). Message: `kotlinx.coroutines.channels.ClosedSendChannelException: Channel was closed`. It passed when run alone once on the same commit (exit 0), so it looks intermittent.

## Environment

Maven Central answered 404 for a POM that the build needs. An init script outside the repository added the Google mirror. The first two runs of step 2 failed to resolve dependencies (first the main build, then the builds of the functional tests) and are not counted. The script was then also copied into the TestKit home. For `crew/check-52-option` the table shows the third run. Most of its tasks were up to date from the second run, on the same commit.

No device was used.
