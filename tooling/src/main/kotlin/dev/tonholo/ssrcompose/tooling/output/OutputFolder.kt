package dev.tonholo.ssrcompose.tooling.output

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID
import kotlin.io.path.exists
import kotlin.time.Duration.Companion.hours

private const val HIDDEN_PREFIX = "."
private const val STAGING_SUFFIX = ".staging"
private const val BACKUP_SUFFIX = ".previous"
private const val MAXIMUM_SWAP_ATTEMPTS = 100
private val LEFTOVER_AGE = 1.hours

/** A staging or backup folder of one run. The name of its [target] starts with a dot, which no version does. */
private fun runFolder(target: File, suffix: String): File =
    target.resolveSibling(HIDDEN_PREFIX + target.name + "." + UUID.randomUUID() + suffix)

/**
 * Deletes the staging and backup folders of [target] that a run left behind more than [LEFTOVER_AGE] ago. A folder
 * that cannot be deleted now is left for a later run.
 */
private fun deleteLeftovers(target: File) {
    val run = """(\.\p{XDigit}{8}(-\p{XDigit}{4}){3}-\p{XDigit}{12})?"""
    val suffix = "(${Regex.escape(STAGING_SUFFIX)}|${Regex.escape(BACKUP_SUFFIX)})"
    val leftover = Regex(Regex.escape(HIDDEN_PREFIX + target.name) + run + suffix)
    val oldest = System.currentTimeMillis() - LEFTOVER_AGE.inWholeMilliseconds
    target.absoluteFile.parentFile.listFiles().orEmpty()
        .filter { leftover.matches(it.name) && it.lastModified() < oldest }
        .forEach { runCatching { deleteWithoutFollowingLinks(folder = it) } }
}

private object LinkSafeDeletion : SimpleFileVisitor<Path>() {
    override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
        Files.delete(file)
        return FileVisitResult.CONTINUE
    }

    override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
        if (exc != null) throw exc
        Files.delete(dir)
        return FileVisitResult.CONTINUE
    }
}

/** Deletes [folder] and what it holds. A symbolic link is deleted itself, and its target is never touched. */
private fun deleteWithoutFollowingLinks(folder: File) {
    val path = folder.toPath()
    if (path.exists(LinkOption.NOFOLLOW_LINKS)) Files.walkFileTree(path, LinkSafeDeletion)
}

/** A folder that a build step writes its outputs into, by [RelativePath] only. */
public class OutputFolder(public val root: File) {
    public fun fileOf(path: RelativePath): File = root.resolve(path.value)

    public fun write(path: RelativePath, bytes: ByteArray) {
        val file = fileOf(path = path)
        file.parentFile.mkdirs()
        file.writeBytes(array = bytes)
    }

    public fun copy(path: RelativePath, from: File) {
        from.copyTo(target = fileOf(path = path), overwrite = true)
    }

    /** Deletes the folder's content, leaving it empty. */
    public fun clear() {
        deleteWithoutFollowingLinks(folder = root)
        root.mkdirs()
    }

    public companion object {
        /**
         * Replaces [target] whole: [fill] writes the new content into a staging folder next to it, and only when it
         * returns does the staging folder take the target's place. When [fill] throws, [target] is kept as it was.
         * Runs that replace one target at the same time each have their own folders, and the last one to end wins.
         * Folders that a run left behind more than an hour ago are deleted.
         *
         * @throws IOException when the staging folder cannot take the target's place.
         */
        public fun replace(target: File, fill: (OutputFolder) -> Unit) {
            deleteLeftovers(target = target)
            val staging = runFolder(target = target, suffix = STAGING_SUFFIX)
            val staged = OutputFolder(root = staging).apply { clear() }
            var swapped = false
            try {
                fill(staged)
                swap(staging = staging, target = target)
                swapped = true
            } finally {
                if (!swapped) deleteWithoutFollowingLinks(folder = staging)
            }
        }

        /** [move] renames a folder, and returns whether it did. */
        internal fun swap(staging: File, target: File, move: (File, File) -> Boolean = File::renameTo) {
            repeat(times = MAXIMUM_SWAP_ATTEMPTS) {
                if (trySwap(staging = staging, target = target, move = move)) return
            }
            throw IOException("Cannot replace $target while other runs keep replacing it")
        }

        /** @return false when another run put its folder at [target] between the two moves. */
        private fun trySwap(staging: File, target: File, move: (File, File) -> Boolean): Boolean {
            val backup = runFolder(target = target, suffix = BACKUP_SUFFIX)
            val movedAside = move(target, backup)
            if (!movedAside && target.exists()) throw IOException("Cannot move aside $target")
            if (movedAside) backup.setLastModified(System.currentTimeMillis())
            val moved = move(staging, target)
            if (!moved && !target.exists()) {
                if (movedAside) move(backup, target)
                throw IOException("Cannot move the new content into $target")
            }
            deleteWithoutFollowingLinks(folder = backup)
            return moved
        }
    }
}
