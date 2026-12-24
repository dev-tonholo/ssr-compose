package dev.tonholo.ssrcompose.gradle.testing

import java.io.File

/** A consumer module with one source file, next to a stand-in of the `@Composable` annotation. */
internal fun consumerFixture(
    directory: File,
    buildCacheDirectory: File? = null,
    block: String = FixtureSources.CONSUMER_BLOCK,
    source: String = FixtureSources.MARKED_COMPOSABLE_SOURCE,
): FixtureProject =
    FixtureProject(directory = directory, buildCacheDirectory = buildCacheDirectory)
        .configure(ssrComposeBlock = block)
        .addFile(relativePath = FixtureSources.COMPOSABLE_STAND_IN_PATH, text = FixtureSources.COMPOSABLE_STAND_IN)
        .addFile(relativePath = FixtureSources.MARKED_SOURCE_PATH, text = source)
