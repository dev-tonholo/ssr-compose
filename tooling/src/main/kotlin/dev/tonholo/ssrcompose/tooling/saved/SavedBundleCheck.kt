package dev.tonholo.ssrcompose.tooling.saved

import dev.tonholo.ssrcompose.tooling.StepException
import dev.tonholo.ssrcompose.tooling.fingerprint.FingerprintCheck
import dev.tonholo.ssrcompose.tooling.font.readBytesWithoutFollowingLinks
import dev.tonholo.ssrcompose.tooling.lock.LockEntry
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/**
 * Checks the saved copy of one version of a [SavedBundleKind] against its lock entry and its own manifest. Nothing
 * is read through a symbolic link, and a symbolic link in the folder, the folder itself or the saved root above it
 * is a problem.
 *
 * @param reportUnlistedFiles whether a file that the manifest does not list is a problem.
 */
internal class SavedBundleCheck(
    private val kind: SavedBundleKind,
    private val version: String,
    private val saved: File,
    private val pin: LockEntry?,
    private val reportUnlistedFiles: Boolean,
) {
    fun problems(): List<String> = try {
        savedProblems()
    } catch (cause: IOException) {
        listOf("The saved copy of ${kind.versionNoun} $version cannot be read: ${cause.message}")
    }

    private fun savedProblems(): List<String> {
        val manifestFile = saved.resolve(kind.manifestName)
        val content = SavedContent.of(folder = saved)
        val linkProblems = content.links.map { link ->
            "The saved $link of ${kind.versionNoun} $version is a symbolic link"
        }
        return linkProblems + when {
            content.isLinked(path = kind.manifestName) -> emptyList()
            kind.manifestName !in content.files ->
                listOf("The ${kind.versionNoun} $version has no saved copy in $saved")
            manifestFile.length() > kind.manifestSizeCap ->
                listOf("The ${kind.manifestName} of ${kind.versionNoun} $version is over its size cap")
            else -> problemsOf(bytes = manifestFile.readBytesWithoutFollowingLinks(), content = content)
        }
    }

    private fun problemsOf(bytes: ByteArray, content: SavedContent): List<String> =
        pinProblems(bytes = bytes) + manifestProblems(bytes = bytes, content = content)

    private fun pinProblems(bytes: ByteArray): List<String> = when (pin) {
        null -> listOf("The ${kind.versionNoun} $version has no entry in the lock file")
        else -> listOfNotNull(
            failureOf {
                val subject = "${kind.manifestName} of ${kind.versionNoun} $version in the lock file"
                FingerprintCheck.require(bytes = bytes, fingerprint = pin.fingerprint, subject = subject)
            },
        )
    }

    private fun manifestProblems(bytes: ByteArray, content: SavedContent): List<String> = try {
        val subject = "${kind.manifestName} of ${kind.versionNoun} $version"
        val manifest = kind.readManifest(bytes, subject)
        versionProblems(manifest = manifest) +
            manifest.files.mapNotNull { file -> fileProblem(listed = file, content = content) } +
            unlistedFiles(manifest = manifest, content = content)
    } catch (failure: StepException) {
        listOfNotNull(failure.message)
    }

    private fun versionProblems(manifest: SavedManifest): List<String> =
        if (manifest.version == version) {
            emptyList()
        } else {
            val subject = "${kind.manifestName} of ${kind.versionNoun} $version"
            listOf("The $subject is for ${kind.versionNoun} ${manifest.version}")
        }

    private fun fileProblem(listed: SavedFile, content: SavedContent): String? {
        val file = saved.resolve(listed.path)
        val subject = "${kind.fileNoun} ${listed.path} of ${kind.versionNoun} $version"
        return when {
            content.isLinked(path = listed.path) -> null
            listed.path !in content.files -> "The $subject is missing"
            file.length() > kind.fileSizeCap -> "The $subject is over its size cap"
            else -> failureOf {
                val bytes = file.readBytesWithoutFollowingLinks()
                FingerprintCheck.require(bytes = bytes, fingerprint = listed.fingerprint, subject = subject)
            }
        }
    }

    private fun unlistedFiles(manifest: SavedManifest, content: SavedContent): List<String> {
        if (!reportUnlistedFiles) return emptyList()
        val listed = manifest.files.map { it.path }.toSet() + kind.manifestName
        return (content.files - listed).sorted().map { path ->
            "The file $path of ${kind.versionNoun} $version is not listed in its ${kind.manifestName}"
        }
    }

    private fun failureOf(check: () -> Unit): String? = try {
        check()
        null
    } catch (failure: StepException) {
        failure.message
    }
}

/**
 * What a folder holds, found without following a symbolic link: its regular files and its links, by relative path.
 * When the folder or its parent is a link, it holds nothing that may be read.
 */
private class SavedContent(
    val files: Set<String>,
    val links: List<String>,
    private val coversEverything: Boolean = false,
) {
    /** Whether [path] is a link, or lies in a linked folder, so nothing at it may be read. */
    fun isLinked(path: String): Boolean =
        coversEverything || links.any { link -> path == link || path.startsWith("$link/") }

    companion object {
        fun of(folder: File): SavedContent {
            val root = folder.toPath()
            val linkedFolders = listOfNotNull(folder.parentFile, folder)
                .filter { candidate -> Files.isSymbolicLink(candidate.toPath()) }
            return when {
                linkedFolders.isNotEmpty() -> SavedContent(
                    files = emptySet(),
                    links = linkedFolders.map { linked -> linked.name },
                    coversEverything = true,
                )
                !Files.exists(root, LinkOption.NOFOLLOW_LINKS) -> SavedContent(files = emptySet(), links = emptyList())
                else -> walked(root = root)
            }
        }

        private fun walked(root: Path): SavedContent {
            val files = mutableSetOf<String>()
            val links = mutableListOf<String>()
            Files.walkFileTree(
                root,
                object : SimpleFileVisitor<Path>() {
                    override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                        val name = relativeName(root = root, file = file)
                        if (attrs.isSymbolicLink) links += name else files += name
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = throw exc
                },
            )
            return SavedContent(files = files, links = links.sorted())
        }

        private fun relativeName(root: Path, file: Path): String {
            val relative = root.relativize(file).toString().replace(oldChar = File.separatorChar, newChar = '/')
            return relative.ifEmpty { root.fileName.toString() }
        }
    }
}
