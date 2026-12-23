package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import kotlin.concurrent.Volatile

/**
 * The fonts a session's app wants now, until [apply] gives them to the [consumer]. The session changes them, and the
 * scene thread of the open screen reads them.
 */
internal class WantedFonts(private val consumer: Consumer, initial: ConsumerFonts) {
    @Volatile
    var latest: ConsumerFonts = initial
        private set

    /**
     * Acts on [change]. Fonts of another version than [latest] become the wanted ones, and the open [screen] is told
     * to apply them. Without one, the next screen applies them when it opens. Returns the version the session has to
     * be refused for, or null.
     */
    fun follow(change: FontChange?, screen: OpenedScreen?): FontBundleVersion? {
        when (change) {
            null -> Unit
            is FontChange.Refuse -> return change.version
            is FontChange.Switch -> if (change.fonts.version != latest.version) {
                latest = change.fonts
                screen?.contextChanged()
            }
        }
        return null
    }

    fun apply() {
        consumer.fonts = latest
    }
}
