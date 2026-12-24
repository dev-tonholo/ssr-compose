FAIL

`test/78/state-change-in-slot` has no failure except the known one. `feat/69/describe-callbacks` also has one failure in `SkikoSceneHostTest`, which passed when run once more alone.

| Branch | Commit | Command | Exit | Tests ran / failed |
|---|---|---|---|---|
| test/78/state-change-in-slot | caad0ae118000bed37f128917f217f9163144659 | `./gradlew build --continue --configuration-cache --console=plain` | 1 | 3350 / 1 (known) |
| test/78/state-change-in-slot | caad0ae | `./gradlew -p build-logic test --console=plain` | 0 | 7 / 0 |
| test/78/state-change-in-slot | caad0ae | `python3 .ai/scripts/check-links.py` | 0 | none |
| test/78/state-change-in-slot | caad0ae | `python3 .ai/scripts/sync-agents.py --check` | 0 | none |
| feat/69/describe-callbacks | e69ea8c5559415dc1d40923461c17254aa508f99 | `./gradlew build --continue --configuration-cache --console=plain` | 1 | 3365 / 2 (1 known) |
| feat/69/describe-callbacks | e69ea8c | the failed test alone, `./gradlew :producer:test --tests '<class and name>'` | 0 | 1 / 0 for that test |
| feat/69/describe-callbacks | e69ea8c | `./gradlew -p build-logic test --console=plain` | 0 | 7 / 0 |
| feat/69/describe-callbacks | e69ea8c | `python3 .ai/scripts/check-links.py` | 0 | none |
| feat/69/describe-callbacks | e69ea8c | `python3 .ai/scripts/sync-agents.py --check` | 0 | none |

## Failures

### `SkikoSceneHostTest` (`feat/69/describe-callbacks`, `:producer:test`)

Test: `given a slot that layout replaces while measuring, when replaced often, then old ones are let go`

Message: `java.lang.IllegalArgumentException: LayoutNode 10988 not found in RectList`

It failed in the full build and passed once alone on the same commit, so it looks intermittent. The branch changes no file under `producer/`. Whether it also fails on `main` was not checked. Top of the stack:

```
androidx.compose.ui.spatial.RectManager.indexInRectList(RectManager.kt:964)
androidx.compose.ui.spatial.RectManager.remove(RectManager.kt:481)
androidx.compose.ui.node.LayoutNode.detach
androidx.compose.ui.node.LayoutNode.removeAll
androidx.compose.ui.platform.DefaultUiApplier.onClear
androidx.compose.runtime.CompositionImpl.dispose
androidx.compose.ui.layout.LayoutNodeSubcompositionsState.disposeOrReuseStartingFromIndex
```

### `LayoutlibRuntimeUnpackTest` (both branches, known, runs as root)

Test: `given a read-only home with no cache, when unpacked, then the error names the home and property()`

Message: `Expected an exception of class java.lang.IllegalStateException to be thrown, but was completed successfully`

## Notes

- Maven Central answered 404, so an init script outside the repository pointed it to the Google mirror. Plugin resolution needed the mirror too.
- On the first branch, the first build stopped at plugin resolution. The second failed 62 `:gradle-plugin:functionalTest` tests because their TestKit builds did not see the mirror. After copying the init script into the TestKit home, the third build had only the known failure. The table shows the third build.
- Test counts come from the JUnit XML files and leave out 3 skipped tests. Gradle reused some test results from its cache or from an earlier build of the same commit. Results from the first branch were deleted before the second.
- No device was used.
