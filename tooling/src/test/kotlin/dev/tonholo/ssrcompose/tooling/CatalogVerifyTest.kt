package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleWriter
import dev.tonholo.ssrcompose.catalog.bundle.SizeCap
import dev.tonholo.ssrcompose.catalog.model.Catalog
import dev.tonholo.ssrcompose.catalog.model.CatalogPart
import dev.tonholo.ssrcompose.catalog.model.PartName
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.tooling.lock.LockEntry
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/** `ssrCatalogVerify` of contracts/build-tooling.md. */
class CatalogVerifyTest {
    @TempDir
    lateinit var root: File

    private val savedRoot: File
        get() = root.resolve("ssr/catalogs")

    private val lockFile: File
        get() = root.resolve("ssr/catalogs.lock")

    private fun save(vararg versions: String) {
        val entries = versions.map { version ->
            val files = CatalogBundleWriter.write(catalog = catalogOf(version = version))
            val folder = savedRoot.resolve(version).apply { mkdirs() }
            folder.resolve(MANIFEST).writeBytes(array = files.manifest)
            files.parts.forEach { [name, bytes] -> folder.resolve(name).writeBytes(array = bytes) }
            LockEntry(version = version, location = LOCATION, fingerprint = files.fingerprint)
        }
        catalogLock.write(file = lockFile, entries = entries)
    }

    private fun catalogOf(version: String) = Catalog(
        version = CatalogVersion(value = version),
        parts = listOf("app", "home").map { name ->
            CatalogPart(name = PartName(value = name), choices = emptyList(), components = emptyList())
        },
    )

    private fun verifyFailure(versions: List<String> = listOf(VERSION), sizeCap: SizeCap = SizeCap.DEFAULT): String {
        val failure = assertFailsWith<StepException> {
            CatalogVerify.run(versions = versions, savedRoot = savedRoot, lockFile = lockFile, sizeCap = sizeCap)
        }
        return failure.message.orEmpty()
    }

    private fun assertNames(message: String, problem: String) {
        assertContains(charSequence = message, other = problem)
    }

    private fun assertOnlyLinkReported(message: String) {
        assertNames(message = message, problem = "is a symbolic link")
        listOf("does not match its fingerprint", "is not valid", "is missing", "has no saved copy").forEach { problem ->
            assertFalse(actual = message.contains(problem), message = message)
        }
    }

    private fun moveOutAndLink(path: File): File {
        val target = root.resolve("outside/${path.name}")
        target.parentFile.mkdirs()
        Files.move(path.toPath(), target.toPath())
        Files.createSymbolicLink(path.toPath(), target.toPath())
        return target
    }

    @Test
    fun `given saved catalogs that match the lock, when verified, then it passes`() {
        // Arrange
        save(VERSION, OTHER_VERSION)

        // Act
        val result = runCatching {
            CatalogVerify.run(versions = listOf(VERSION, OTHER_VERSION), savedRoot = savedRoot, lockFile = lockFile)
        }

        // Assert
        assertEquals(expected = null, actual = result.exceptionOrNull())
    }

    @Test
    fun `given a declared catalog with no saved copy, when verified, then it fails naming it and the fix`() {
        // Arrange
        save(VERSION)
        savedRoot.resolve(VERSION).deleteRecursively()

        // Act
        val message = verifyFailure()

        // Assert
        assertNames(message = message, problem = "catalog version $VERSION has no saved copy")
        assertNames(message = message, problem = "Run ssrCatalogSync --update")
    }

    @Test
    fun `given a saved catalog with no entry in the lock, when verified, then it fails saying so`() {
        // Arrange
        save(VERSION)
        catalogLock.write(file = lockFile, entries = emptyList())

        // Act
        val message = verifyFailure()

        // Assert
        assertNames(message = message, problem = "catalog version $VERSION has no entry in the lock file")
    }

    @Test
    fun `given a changed manifest, when verified, then it fails saying it does not match the lock`() {
        // Arrange
        save(VERSION)
        savedRoot.resolve("$VERSION/$MANIFEST").appendText("\n")

        // Act
        val message = verifyFailure()

        // Assert
        assertNames(message = message, problem = "$MANIFEST of catalog version $VERSION in the lock file")
    }

    @Test
    fun `given a manifest that is not valid, when verified, then it fails saying so`() {
        // Arrange
        save(VERSION)
        savedRoot.resolve("$VERSION/$MANIFEST").writeText("not json")

        // Act
        val message = verifyFailure()

        // Assert
        assertNames(message = message, problem = "$MANIFEST of catalog version $VERSION is not valid")
    }

    @Test
    fun `given a manifest of another version than its folder, when verified, then it fails naming both`() {
        // Arrange
        save(VERSION)
        savedRoot.resolve(VERSION).renameTo(savedRoot.resolve(OTHER_VERSION))
        val manifest = savedRoot.resolve("$OTHER_VERSION/$MANIFEST").readBytes()
        val fingerprint = Fingerprint.of(bytes = manifest)
        val entry = LockEntry(version = OTHER_VERSION, location = LOCATION, fingerprint = fingerprint)
        catalogLock.write(file = lockFile, entries = listOf(entry))

        // Act
        val message = verifyFailure(versions = listOf(OTHER_VERSION))

        // Assert
        assertNames(message = message, problem = "catalog version $OTHER_VERSION is for catalog version $VERSION")
    }

    @Test
    fun `given a listed part that is missing, when verified, then it fails naming it`() {
        // Arrange
        save(VERSION)
        savedRoot.resolve("$VERSION/$PART").delete()

        // Act
        val message = verifyFailure()

        // Assert
        assertNames(message = message, problem = "part $PART of catalog version $VERSION is missing")
    }

    @Test
    fun `given a changed part, when verified, then it fails saying it does not match its fingerprint`() {
        // Arrange
        save(VERSION)
        savedRoot.resolve("$VERSION/$PART").appendText("\n")

        // Act
        val message = verifyFailure()

        // Assert
        assertNames(message = message, problem = "part $PART of catalog version $VERSION")
        assertNames(message = message, problem = "does not match its fingerprint")
    }

    @Test
    fun `given a file the manifest does not list, when verified, then it fails naming it`() {
        // Arrange
        save(VERSION)
        savedRoot.resolve("$VERSION/$UNLISTED_PART").writeText("extra")

        // Act
        val message = verifyFailure()

        // Assert
        assertNames(message = message, problem = "file $UNLISTED_PART of catalog version $VERSION is not listed")
    }

    @Test
    fun `given a part that is a link to changed bytes, when verified, then only the link is reported`() {
        // Arrange
        save(VERSION)
        moveOutAndLink(path = savedRoot.resolve("$VERSION/$PART")).writeText("tampered")

        // Act
        val message = verifyFailure()

        // Assert
        assertOnlyLinkReported(message = message)
    }

    @Test
    fun `given a version folder that is a link to changed files, when verified, then only the link is reported`() {
        // Arrange
        save(VERSION)
        moveOutAndLink(path = savedRoot.resolve(VERSION)).resolve(PART).writeText("tampered")

        // Act
        val message = verifyFailure()

        // Assert
        assertOnlyLinkReported(message = message)
    }

    @Test
    fun `given a saved root that is a link to changed files, when verified, then only the link is reported`() {
        // Arrange
        save(VERSION)
        moveOutAndLink(path = savedRoot).resolve("$VERSION/$PART").writeText("tampered")

        // Act
        val message = verifyFailure()

        // Assert
        assertOnlyLinkReported(message = message)
    }

    @Test
    fun `given problems in two catalogs, when verified, then both are named`() {
        // Arrange
        save(VERSION, OTHER_VERSION)
        savedRoot.resolve("$VERSION/$PART").delete()
        savedRoot.resolve("$OTHER_VERSION/$UNLISTED_PART").writeText("extra")

        // Act
        val message = verifyFailure(versions = listOf(VERSION, OTHER_VERSION))

        // Assert
        assertNames(message = message, problem = "part $PART of catalog version $VERSION is missing")
        assertNames(message = message, problem = "file $UNLISTED_PART of catalog version $OTHER_VERSION")
    }

    @Test
    fun `given a manifest over the size cap, when verified, then it fails saying so`() {
        // Arrange
        save(VERSION)
        val manifestSize = savedRoot.resolve("$VERSION/$MANIFEST").length().toInt()

        // Act
        val message = verifyFailure(sizeCap = SizeCap(bytes = manifestSize - 1))

        // Assert
        assertNames(message = message, problem = "$MANIFEST of catalog version $VERSION is over its size cap")
    }

    @Test
    fun `given a part over the size cap, when verified, then it fails saying so`() {
        // Arrange
        save(VERSION)
        val manifestSize = savedRoot.resolve("$VERSION/$MANIFEST").length().toInt()
        savedRoot.resolve("$VERSION/$PART").writeBytes(array = ByteArray(size = manifestSize + 1))

        // Act
        val message = verifyFailure(sizeCap = SizeCap(bytes = manifestSize))

        // Assert
        assertNames(message = message, problem = "part $PART of catalog version $VERSION is over its size cap")
    }

    @Test
    fun `given a declared version that is not a valid label, when verified, then it fails naming it`() {
        // Arrange
        save(VERSION)

        // Act
        val message = verifyFailure(versions = listOf("../$VERSION"))

        // Assert
        assertNames(message = message, problem = "catalog version \"../$VERSION\" is not valid")
    }

    private companion object {
        const val VERSION = "1"
        const val OTHER_VERSION = "2"
        const val LOCATION = "https://example.com/app/catalogs/manifest.json"
        const val MANIFEST = "manifest.json"
        const val PART = "app.part.json"
        const val UNLISTED_PART = "extra.part.json"
    }
}
