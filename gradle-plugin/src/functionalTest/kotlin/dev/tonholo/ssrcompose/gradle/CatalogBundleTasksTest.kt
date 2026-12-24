package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleReader
import dev.tonholo.ssrcompose.gradle.testing.FixtureSources
import dev.tonholo.ssrcompose.gradle.testing.KmpAndroidFixtureProject
import dev.tonholo.ssrcompose.gradle.testing.KmpAndroidSources
import dev.tonholo.ssrcompose.gradle.testing.consumerFixture
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CatalogBundleTasksTest {
    @TempDir
    lateinit var projectDir: File

    @TempDir
    lateinit var otherDir: File

    @TempDir
    lateinit var cacheDir: File

    @Test
    fun `given no marked composable, when bundled, then the manifest lists no part`() {
        // Arrange
        val fixture = consumerFixture(directory = projectDir, source = "fun plain() = Unit")

        // Act
        fixture.run(BUNDLE_TASK)

        // Assert
        val manifest = File(projectDir, MANIFEST_PATH)
        assertTrue(actual = manifest.isFile, message = "no manifest at $MANIFEST_PATH")
        assertEquals(expected = emptyList(), actual = CatalogBundleReader.readManifest(manifest.readBytes()).parts)
    }

    @Test
    fun `given the same app in two folders, when the second bundles, then it is from the cache`() {
        // Arrange
        consumerFixture(directory = projectDir, buildCacheDirectory = cacheDir).run(BUNDLE_TASK)
        val second = consumerFixture(directory = otherDir, buildCacheDirectory = cacheDir)

        // Act
        val result = second.run(BUNDLE_TASK)

        // Assert
        assertEquals(expected = TaskOutcome.FROM_CACHE, actual = result.task(":$BUNDLE_MAIN_TASK")?.outcome)
    }

    @Test
    fun `given no saved bundle, when checked, then it fails, names ssrCatalogDump and writes nothing`() {
        // Arrange
        val fixture = consumerFixture(directory = projectDir)

        // Act
        val result = fixture.runAndFail(task = CHECK_TASK)

        // Assert
        assertContains(charSequence = result.output, other = "Run ssrCatalogDump to save it")
        assertFalse(actual = File(projectDir, "ssr").exists(), message = result.output)
    }

    @Test
    fun `given a dumped bundle, when checked, then it passes and catalogDir defaults to ssr catalogs`() {
        // Arrange
        val fixture = consumerFixture(directory = projectDir)
        fixture.run(DUMP_TASK)

        // Act
        val result = fixture.run(CHECK_TASK)

        // Assert
        assertEquals(expected = TaskOutcome.SUCCESS, actual = result.task(":$CHECK_MAIN_TASK")?.outcome)
        assertEquals(expected = SAVED_FILES, actual = savedFiles(folder = "ssr/catalogs/3"))
    }

    @Test
    fun `given a set catalogDir, when dumped, then the bundle is saved there`() {
        // Arrange
        val block = """consumer { catalogVersion = "3"; catalogDir = layout.projectDirectory.dir("saved") }"""
        val fixture = consumerFixture(directory = projectDir, block = block)

        // Act
        fixture.run(DUMP_TASK)

        // Assert
        assertEquals(expected = SAVED_FILES, actual = savedFiles(folder = "saved/3"))
    }

    @Test
    fun `given a changed composable and the same version, when checked, then it fails naming the part`() {
        // Arrange
        val fixture = consumerFixture(directory = projectDir)
        fixture.run(DUMP_TASK)
        fixture.run(CHECK_TASK)
        val changed = FixtureSources.MARKED_COMPOSABLE_SOURCE
            .replace(oldValue = "Marked()", newValue = "Marked(title: String)")
        fixture.addFile(relativePath = FixtureSources.MARKED_SOURCE_PATH, text = changed)

        // Act
        val result = fixture.runAndFail(task = CHECK_TASK)

        // Assert
        assertContains(charSequence = result.output, other = "root.part.json")
        assertContains(charSequence = result.output, other = "manifest.json")
    }

    @Test
    fun `given an app module, when check is planned, then it runs ssrCatalogCheck and no dump`() {
        // Arrange
        val fixture = consumerFixture(directory = projectDir)

        // Act
        val result = fixture.run("check", "--dry-run")

        // Assert
        assertContains(charSequence = result.output, other = ":$CHECK_MAIN_TASK SKIPPED")
        assertFalse(actual = DUMP_TASK in result.output, message = result.output)
    }

    @Test
    fun `given a module with no catalogVersion, when the bundle steps run, then each is skipped`() {
        // Arrange
        val fixture = consumerFixture(directory = projectDir, block = "consumer { }")

        // Act
        val result = fixture.run(BUNDLE_TASK, CHECK_TASK, DUMP_TASK)

        // Assert
        val outcomes = listOf(BUNDLE_MAIN_TASK, CHECK_MAIN_TASK, DUMP_MAIN_TASK)
            .map { result.task(":$it")?.outcome }
        assertEquals(expected = List(size = outcomes.size) { TaskOutcome.SKIPPED }, actual = outcomes)
    }

    @Test
    fun `given a library with two variants and the configuration cache, when both are dumped, then one at a time`() {
        // Arrange
        val project = KmpAndroidFixtureProject(directory = projectDir, extraBuildScript = SLOW_LOGGED_DUMPS)
        KmpAndroidSources.ALL.forEach { [path, text] -> project.addFile(relativePath = path, text = text) }

        // Act
        project.run(
            "ssrCatalogDumpAndroidFreeDebug",
            "ssrCatalogDumpAndroidPaidDebug",
            "--configuration-cache",
            "--max-workers=4",
        )

        // Assert
        val events = project.file(relativePath = DUMP_LOG).readLines()
        assertEquals(expected = listOf("start", "end", "start", "end"), actual = events)
        val saved = project.file(relativePath = "ssr/catalogs/1")
        val manifest = CatalogBundleReader.readManifest(File(saved, "manifest.json").readBytes())
        val expected = manifest.parts.map { "${it.name.value}.part.json" } + "manifest.json"
        assertEquals(expected = expected.sorted(), actual = saved.list().orEmpty().sorted())
    }

    @Test
    fun `given no saved bundle, when check and dump run in one build, then the check reads the new bundle`() {
        // Arrange
        val fixture = consumerFixture(directory = projectDir)

        // Act
        val result = fixture.run(CHECK_TASK, DUMP_TASK, "--configuration-cache")

        // Assert
        assertEquals(expected = TaskOutcome.SUCCESS, actual = result.task(":$CHECK_MAIN_TASK")?.outcome)
    }

    private fun savedFiles(folder: String): List<String> =
        File(projectDir, folder).list().orEmpty().sorted()

    private companion object {
        const val BUNDLE_TASK = "ssrCatalogBundle"
        const val BUNDLE_MAIN_TASK = "ssrCatalogBundleMain"
        const val CHECK_TASK = "ssrCatalogCheck"
        const val CHECK_MAIN_TASK = "ssrCatalogCheckMain"
        const val DUMP_TASK = "ssrCatalogDump"
        const val DUMP_MAIN_TASK = "ssrCatalogDumpMain"
        val SAVED_FILES = listOf("manifest.json", "root.part.json")
        const val MANIFEST_PATH = "build/ssr/bundle/main/manifest.json"
        const val DUMP_LOG = "build/dumps.log"

        // language=kotlin
        val SLOW_LOGGED_DUMPS = """
            tasks.matching { it.name.startsWith("ssrCatalogDumpAndroid") }.configureEach {
                val log = layout.buildDirectory.file("dumps.log").get().asFile
                doFirst {
                    log.appendText("start\n")
                    Thread.sleep(2000)
                }
                doLast { log.appendText("end\n") }
            }
        """.trimIndent()
    }
}
