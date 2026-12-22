package dev.tonholo.ssrcompose.producer.internal.font

import dev.tonholo.ssrcompose.core.font.FontBundleException
import java.io.IOException

private const val REBUILD_ACTION = "Run ssrFontResources again and rebuild the server."

/**
 * The content of the resource, refused before it is read when it reports more than [sizeCap] bytes.
 *
 * @throws FontBundleException when it is larger than [sizeCap] bytes.
 */
internal fun FontResource.readAtMost(sizeCap: Long): ByteArray = open().use { opened ->
    opened.reportedSizeBytes?.let { reported -> requireWithin(sizeBytes = reported, sizeCap = sizeCap) }
    opened.readAtMost(limit = Math.toIntExact(sizeCap + 1))
        .also { bytes -> requireWithin(sizeBytes = bytes.size.toLong(), sizeCap = sizeCap) }
}

/** Runs [block], and reports a bundle or input failure as a broken font bundle at [subject]. */
internal fun <T> failingAs(subject: String, block: () -> T): T = try {
    block()
} catch (cause: FontBundleException) {
    throw brokenBundle(subject = subject, cause = cause)
} catch (cause: IOException) {
    throw brokenBundle(subject = subject, cause = cause)
}

/** The message of a broken font bundle: the [problem], then the [action] that solves it. */
internal fun broken(problem: String, action: String = REBUILD_ACTION): String =
    "Broken font bundle: $problem. $action"

private fun requireWithin(sizeBytes: Long, sizeCap: Long) {
    if (sizeBytes > sizeCap) {
        throw FontBundleException(message = "It is larger than $sizeCap bytes")
    }
}

private fun brokenBundle(subject: String, cause: Exception): IllegalStateException =
    IllegalStateException(broken(problem = "$subject cannot be used. ${cause.message}"), cause)
