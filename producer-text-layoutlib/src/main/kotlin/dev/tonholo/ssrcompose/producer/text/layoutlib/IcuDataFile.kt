package dev.tonholo.ssrcompose.producer.text.layoutlib

import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

private const val ICU_DATA_PATTERN = "icudt*.dat"

/**
 * Finds the one ICU data file the layoutlib runtime ships in [icuFolder]. Its name carries the ICU
 * version, which changes between layoutlib releases.
 *
 * @throws IllegalStateException when [icuFolder] is missing, holds no ICU data file or holds more than one.
 */
internal fun icuDataFile(icuFolder: Path): Path {
    check(icuFolder.isDirectory()) { "No ICU folder at $icuFolder" }
    val files = icuFolder.listDirectoryEntries(glob = ICU_DATA_PATTERN).filter { it.isRegularFile() }
    return when (files.size) {
        1 -> files.single()
        0 -> error("No $ICU_DATA_PATTERN file in $icuFolder")
        else -> error("Expected one $ICU_DATA_PATTERN file in $icuFolder, found ${files.map { it.name }.sorted()}")
    }
}
