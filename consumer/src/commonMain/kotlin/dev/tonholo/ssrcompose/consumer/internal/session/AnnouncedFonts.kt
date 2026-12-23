package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import androidx.compose.runtime.snapshotFlow
import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.message.ConsumerMessage

/**
 * The app's fonts that one conversation told the producer about, by version. They are all kept until it ends,
 * because a later screen may name any version that was sent.
 */
@MainThread
internal class AnnouncedFonts {
    private val byVersion = mutableMapOf<FontBundleVersion, AppFonts>()
    private var sent: FontBundleVersion? = null

    operator fun get(version: FontBundleVersion): AppFonts? = byVersion[version]

    /** Keeps the [fonts] that the introduction names, and returns their version. */
    fun introduce(fonts: AppFonts?): FontBundleVersion? {
        sent = record(fonts = fonts)
        return sent
    }

    /** Sends each change of the version of [fonts] with [send], after its fonts are kept, until cancelled. */
    suspend fun follow(fonts: () -> AppFonts?, send: suspend (ConsumerMessage) -> Unit) {
        snapshotFlow { fonts() }.collect { current ->
            val version = record(fonts = current)
            if (version != sent) {
                sent = version
                send(ConsumerMessage.FontVersionChanged(fontVersion = version))
            }
        }
    }

    private fun record(fonts: AppFonts?): FontBundleVersion? {
        if (fonts != null) byVersion[fonts.version] = fonts
        return fonts?.version
    }
}
