package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleFiles
import dev.tonholo.ssrcompose.catalog.bundle.SizeCap
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.tooling.lock.LockEntry
import dev.tonholo.ssrcompose.tooling.lock.LockFile
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** `ssrCatalogSync` of contracts/build-tooling.md. */
class CatalogSyncTest {
    @TempDir
    lateinit var root: File

    private lateinit var fixture: CatalogServerFixture

    @BeforeEach
    fun startServer() {
        fixture = CatalogServerFixture(root = root)
    }

    @AfterEach
    fun stopServer() {
        fixture.close()
    }

    private fun publishBoth(first: String = "Card", second: String = "Banner"): CatalogBundleFiles =
        fixture.publish(VERSION, APP to first, HOME to second)

    private fun syncedOnce() {
        publishBoth()
        fixture.sync(VERSION)
        fixture.requests.clear()
    }

    private fun lock(): List<LockEntry> = LockFile(section = "catalogs").read(file = fixture.lockFile)

    private fun failureOf(action: () -> Unit): Throwable? = runCatching { action() }.exceptionOrNull()

    private fun savedVersions(): List<String> = fixture.savedRoot.list().orEmpty().sorted()

    private fun requested(vararg files: String) = files.map { "$VERSION/$it" }

    @Test
    fun `given a new catalog, when it is synced, then its files are saved and its manifest is pinned`() {
        // Arrange
        val files = publishBoth()
        val location = "../app/catalogs/$VERSION/manifest.json"

        // Act
        fixture.sync(held = listOf(HeldCatalog(version = VERSION, location = location)))

        // Assert
        assertEquals(expected = fixture.publishedFiles(VERSION), actual = fixture.savedFiles(VERSION))
        val fingerprint = Fingerprint.of(bytes = files.manifest)
        val pin = LockEntry(version = VERSION, location = location, fingerprint = fingerprint)
        assertEquals(expected = listOf(pin), actual = lock())
    }

    @Test
    fun `given an app with no parts, when it is synced, then the manifest is saved and pinned`() {
        // Arrange
        val files = fixture.publish(VERSION)

        // Act
        fixture.sync(VERSION)

        // Assert
        assertEquals(expected = setOf(MANIFEST), actual = fixture.savedFiles(VERSION).keys)
        assertEquals(expected = listOf(Fingerprint.of(bytes = files.manifest)), actual = lock().map { it.fingerprint })
    }

    @Test
    fun `given one saved part removed by hand, when it is synced, then only that part is fetched`() {
        // Arrange
        syncedOnce()
        fixture.savedRoot.resolve("$VERSION/$HOME_FILE").delete()

        // Act
        fixture.sync(VERSION)

        // Assert
        assertEquals(expected = requested(MANIFEST, HOME_FILE), actual = fixture.requests)
        assertEquals(expected = fixture.publishedFiles(VERSION), actual = fixture.savedFiles(VERSION))
    }

    @Test
    fun `given a saved manifest removed by hand, when it is synced, then it is saved again and no part is fetched`() {
        // Arrange
        syncedOnce()
        fixture.savedRoot.resolve("$VERSION/$MANIFEST").delete()

        // Act
        fixture.sync(VERSION)

        // Assert
        assertEquals(expected = requested(MANIFEST), actual = fixture.requests)
        assertEquals(expected = fixture.publishedFiles(VERSION), actual = fixture.savedFiles(VERSION))
    }

    @Test
    fun `given a saved part changed by hand, when it is synced, then it is fetched again and the developer is told`() {
        // Arrange
        syncedOnce()
        fixture.savedRoot.resolve("$VERSION/$HOME_FILE").writeText("edited")

        // Act
        fixture.sync(VERSION)

        // Assert
        assertEquals(expected = requested(MANIFEST, HOME_FILE), actual = fixture.requests)
        assertEquals(expected = fixture.publishedFiles(VERSION), actual = fixture.savedFiles(VERSION))
        assertContains(charSequence = fixture.reports.joinToString(), other = HOME_FILE)
    }

    @Test
    fun `given an update that changed one part, when it is synced with update, then only that part is fetched`() {
        // Arrange
        syncedOnce()
        val files = publishBoth(second = "Tile")

        // Act
        fixture.sync(VERSION, update = true)

        // Assert
        assertEquals(expected = requested(MANIFEST, HOME_FILE), actual = fixture.requests)
        assertEquals(expected = fixture.publishedFiles(VERSION), actual = fixture.savedFiles(VERSION))
        assertEquals(expected = listOf(Fingerprint.of(bytes = files.manifest)), actual = lock().map { it.fingerprint })
    }

    @Test
    fun `given a manifest that loads and a part that does not, when it is synced, then nothing is saved`() {
        // Arrange
        syncedOnce()
        val savedBefore = fixture.savedFiles(VERSION)
        val lockBefore = fixture.lockFile.readText()
        publishBoth(first = "Sheet", second = "Tile")
        fixture.published.resolve("$VERSION/$HOME_FILE").delete()

        // Act
        val failure = failureOf { fixture.sync(VERSION, update = true) }

        // Assert
        assertEquals(expected = StepException::class, actual = failure?.let { it::class })
        assertEquals(expected = savedBefore, actual = fixture.savedFiles(VERSION))
        assertEquals(expected = lockBefore, actual = fixture.lockFile.readText())
        assertEquals(expected = listOf(VERSION), actual = savedVersions())
    }

    @Test
    fun `given a manifest that lists a bad or repeated file, when it is synced, then no part is fetched`() {
        // Arrange
        val manifest = publishBoth().manifest.decodeToString()
        val broken = listOf(MANIFEST, APP_FILE, "", ".", "other.part.json")
            .map { file -> manifest.replace(oldValue = "\"$HOME_FILE\"", newValue = "\"$file\"") }

        // Act
        val failures = broken.map { text ->
            fixture.published.resolve("$VERSION/$MANIFEST").writeText(text)
            failureOf { fixture.sync(VERSION) }?.let { it::class }
        }

        // Assert
        assertEquals(expected = broken.map { StepException::class }, actual = failures)
        assertEquals(expected = broken.map { "$VERSION/$MANIFEST" }, actual = fixture.requests)
        assertEquals(expected = emptyList(), actual = savedVersions())
    }

    @Test
    fun `given a manifest or a part over the cap, when it is synced, then it is refused before it is read in full`() {
        // Arrange
        val files = publishBoth()
        val sizeCap = SizeCap(bytes = files.manifest.size)

        // Act
        val messages = listOf(MANIFEST, APP_FILE).map { file ->
            fixture.declaredLengths.clear()
            fixture.declaredLengths["$VERSION/$file"] = sizeCap.bytes + 1L
            failureOf { fixture.sync(VERSION, sizeCap = sizeCap) }?.message.orEmpty()
        }

        // Assert
        messages.forEach { message -> assertContains(charSequence = message, other = "larger than") }
        assertEquals(expected = emptyList(), actual = savedVersions())
    }

    @Test
    fun `given a manifest for another version, when it is synced, then nothing is saved`() {
        // Arrange
        publishBoth()
        val held = HeldCatalog(version = OTHER_VERSION, location = fixture.locationOf(VERSION))

        // Act
        val failure = failureOf { fixture.sync(held = listOf(held)) }

        // Assert
        assertEquals(expected = StepException::class, actual = failure?.let { it::class })
        assertEquals(expected = requested(MANIFEST), actual = fixture.requests)
        assertEquals(expected = emptyList(), actual = savedVersions())
        assertEquals(expected = false, actual = fixture.lockFile.exists())
    }

    @Test
    fun `given a part that does not match its fingerprint, when it is synced, then nothing is saved`() {
        // Arrange
        publishBoth()
        fixture.published.resolve("$VERSION/$HOME_FILE").appendText(" ")

        // Act
        val failure = failureOf { fixture.sync(VERSION) }

        // Assert
        assertEquals(expected = StepException::class, actual = failure?.let { it::class })
        assertEquals(expected = emptyList(), actual = savedVersions())
        assertEquals(expected = false, actual = fixture.lockFile.exists())
    }

    @Test
    fun `given parts that repeat a name or hold a keyword, when it is synced, then nothing is saved`() {
        // Arrange
        val files = publishBoth()
        val part = files.parts.getValue(HOME_FILE)
        val broken = listOf("Card", "class").map { name ->
            val changed = part.decodeToString().replace(oldValue = "Banner", newValue = name).encodeToByteArray()
            val manifest = files.manifest.decodeToString()
                .replace(oldValue = Fingerprint.of(bytes = part), newValue = Fingerprint.of(bytes = changed))
            CatalogBundleFiles(manifest = manifest.encodeToByteArray(), parts = files.parts + (HOME_FILE to changed))
        }

        // Act
        val failures = broken.map { bundle ->
            fixture.write(version = VERSION, files = bundle)
            failureOf { fixture.sync(VERSION) }?.let { it::class }
        }

        // Assert
        assertEquals(expected = broken.map { StepException::class }, actual = failures)
        assertEquals(expected = emptyList(), actual = savedVersions())
    }

    @Test
    fun `given a manifest that no longer matches the lock, when it is synced, then the saved copy stays`() {
        // Arrange
        syncedOnce()
        val savedBefore = fixture.savedFiles(VERSION)
        val lockBefore = fixture.lockFile.readText()
        publishBoth(second = "Tile")

        // Act
        fixture.sync(VERSION)

        // Assert
        assertEquals(expected = savedBefore, actual = fixture.savedFiles(VERSION))
        assertEquals(expected = lockBefore, actual = fixture.lockFile.readText())
        assertEquals(expected = requested(MANIFEST), actual = fixture.requests)
        assertContains(charSequence = fixture.reports.joinToString(), other = "ssrCatalogSync --update")
    }

    @Test
    fun `given an address with a password and a token, when a sync reports or fails, then neither is shown`() {
        // Arrange
        publishBoth()
        val location = fixture.locationOf(VERSION).replace("://", "://deployer:hunter2@") + "?key=s3cr3t"
        val held = listOf(HeldCatalog(version = VERSION, location = location))
        fixture.sync(held = held)
        publishBoth(second = "Tile")
        fixture.sync(held = held)
        val part = fixture.published.resolve("$VERSION/$HOME_FILE")

        // Act
        publishBoth(second = "Sheet")
        part.appendText(" ")
        val invalid = failureOf { fixture.sync(held = held, update = true) }
        publishBoth(second = "Chip")
        part.delete()
        val missing = failureOf { fixture.sync(held = held, update = true) }
        fixture.published.resolve("$VERSION/$MANIFEST").writeText("{")
        val unreadable = failureOf { fixture.sync(held = held, update = true) }
        fixture.published.deleteRecursively()
        fixture.sync(held = held)

        // Assert
        val failures = listOf(invalid, missing, unreadable).map { it?.stackTraceToString().orEmpty() }
        val shown = fixture.reports + failures
        assertEquals(expected = 5, actual = shown.count { "catalog version $VERSION" in it }, message = shown.toString())
        listOf("deployer", "hunter2", "s3cr3t").forEach { secret ->
            assertEquals(expected = emptyList(), actual = shown.filter { secret in it })
        }
    }

    @Test
    fun `given an address that cannot be reached and a saved copy, when it is synced, then the copy is used`() {
        // Arrange
        syncedOnce()
        val savedBefore = fixture.savedFiles(VERSION)
        fixture.published.deleteRecursively()

        // Act
        fixture.sync(VERSION)

        // Assert
        assertEquals(expected = savedBefore, actual = fixture.savedFiles(VERSION))
        assertContains(charSequence = fixture.reports.joinToString(), other = "catalog version $VERSION")
    }

    @Test
    fun `given an address that cannot be reached and no copy, when it is synced, then it fails`() {
        // Arrange
        val held = listOf(HeldCatalog(version = VERSION, location = fixture.locationOf(VERSION)))

        // Act
        val failure = failureOf { fixture.sync(held = held) }

        // Assert
        assertEquals(expected = StepException::class, actual = failure?.let { it::class })
        assertContains(charSequence = failure?.message.orEmpty(), other = "catalog version $VERSION")
    }

    @Test
    fun `given an http address, when it is synced without the opt-in, then it is refused`() {
        // Arrange
        publishBoth()

        // Act
        val failure = failureOf { fixture.sync(VERSION, allowCleartext = false) }

        // Assert
        assertEquals(expected = StepException::class, actual = failure?.let { it::class })
        assertEquals(expected = emptyList(), actual = fixture.requests)
        assertEquals(expected = emptyList(), actual = savedVersions())
    }

    @Test
    fun `given a second catalog that fails, when both are synced, then the first stays saved and pinned`() {
        // Arrange
        publishBoth()

        // Act
        val failure = failureOf { fixture.sync(VERSION, OTHER_VERSION) }

        // Assert
        assertEquals(expected = StepException::class, actual = failure?.let { it::class })
        assertEquals(expected = fixture.publishedFiles(VERSION), actual = fixture.savedFiles(VERSION))
        assertEquals(expected = listOf(VERSION), actual = lock().map { it.version })
    }

    @Test
    fun `given a declared version that is not valid, when it is synced, then the step fails`() {
        // Arrange
        val held = HeldCatalog(version = "../1", location = fixture.locationOf(VERSION))

        // Act
        val failure = failureOf { fixture.sync(held = listOf(held)) }

        // Assert
        assertEquals(expected = StepException::class, actual = failure?.let { it::class })
        assertEquals(expected = emptyList(), actual = fixture.requests)
    }

    private companion object {
        const val VERSION = "1"
        const val OTHER_VERSION = "2"
        const val APP = "app"
        const val HOME = "home"
        const val APP_FILE = "app.part.json"
        const val HOME_FILE = "home.part.json"
        const val MANIFEST = "manifest.json"
    }
}
