package dev.tonholo.ssrcompose.producer.text.layoutlib

import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.HexFormat
import java.util.jar.JarEntry
import java.util.jar.JarFile
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively

private const val COMPLETE_MARKER = ".complete"
private const val HASH_ALGORITHM = "SHA-256"

internal fun unpackLayoutlibRuntime(jar: JarFile, home: Path, version: String, classifier: String): Path {
    val entries = runtimeEntries(jar)
    val hash = runtimeHash(jar = jar, entries = entries)
    val destination = home.resolve("$version-$classifier-$hash")
    if (Files.exists(destination, NOFOLLOW_LINKS)) {
        check(isCompleteRuntime(destination)) {
            "Incomplete layoutlib runtime at $destination. Remove it to unpack again."
        }
        return destination
    }
    try {
        Files.createDirectories(home)
        val temporary = Files.createTempDirectory(home, ".unpacking-")
        unpackAndPublish(jar = jar, entries = entries, temporary = temporary, destination = destination)
        return destination
    } catch (failure: IOException) {
        val message = "Cannot unpack layoutlib into $home. Set $LAYOUTLIB_HOME_PROPERTY to a writable folder."
        throw IllegalStateException(message, failure)
    }
}

private fun runtimeEntries(jar: JarFile): List<JarEntry> = jar.entries().asSequence()
    .onEach { entry -> checkRuntimePath(entry.name) }
    .filter { it.name == BUILD_PROPERTIES || it.name.startsWith("$DATA_FOLDER/") }
    .onEach { entry ->
        check("." !in entry.name.split('/')) { "Unsafe layoutlib runtime entry: ${entry.name}" }
    }
    .sortedBy(JarEntry::getName)
    .toList()

private fun checkRuntimePath(name: String) {
    check(!name.startsWith('/') && '\\' !in name && '\u0000' !in name) { "Unsafe layoutlib runtime entry: $name" }
    check(".." !in name.split('/')) { "Unsafe layoutlib runtime entry: $name" }
}

private fun runtimeHash(jar: JarFile, entries: List<JarEntry>): String {
    val runtimeDigest = MessageDigest.getInstance(HASH_ALGORITHM)
    val entryDigest = MessageDigest.getInstance(HASH_ALGORITHM)
    for (entry in entries) {
        DigestInputStream(jar.getInputStream(entry), entryDigest).use { it.transferTo(OutputStream.nullOutputStream()) }
        runtimeDigest.update(entry.name.encodeToByteArray())
        runtimeDigest.update(0)
        runtimeDigest.update(entryDigest.digest())
    }
    return HexFormat.of().formatHex(runtimeDigest.digest())
}

@OptIn(ExperimentalPathApi::class)
private fun unpackAndPublish(jar: JarFile, entries: List<JarEntry>, temporary: Path, destination: Path) {
    AutoCloseable { temporary.deleteRecursively() }.use {
        for (entry in entries) {
            unpackEntry(jar = jar, entry = entry, folder = temporary)
        }
        Files.createFile(temporary.resolve(COMPLETE_MARKER))
        try {
            Files.move(temporary, destination, ATOMIC_MOVE)
        } catch (failure: IOException) {
            if (!isCompleteRuntime(destination)) throw failure
        }
    }
}

private fun unpackEntry(jar: JarFile, entry: JarEntry, folder: Path) {
    val target = folder.resolve(entry.name)
    check(target.normalize().startsWith(folder.normalize())) { "Unsafe layoutlib runtime entry: ${entry.name}" }
    if (entry.isDirectory) {
        Files.createDirectories(target)
    } else {
        Files.createDirectories(target.parent)
        jar.getInputStream(entry).use { Files.copy(it, target) }
    }
}

private fun isCompleteRuntime(folder: Path): Boolean =
    Files.isDirectory(folder, NOFOLLOW_LINKS) && Files.isRegularFile(folder.resolve(COMPLETE_MARKER), NOFOLLOW_LINKS)
