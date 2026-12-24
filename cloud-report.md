UNFINISHED

CHANGES REQUESTED

Major: the new `api` dependency `androidx.compose.runtime:runtime-annotation:1.13.0` in `core/build.gradle.kts` needs Android minSdk 24, and the repository's `min-sdk` is 23. An Android app with minSdk 23 no longer merges its manifest. `./gradlew :gradle-plugin:functionalTest --tests '*AndroidFontVersionTest'` passes 7 of 7 on fb75ea90 and fails 3 of 7 on 9f7e6ced.
