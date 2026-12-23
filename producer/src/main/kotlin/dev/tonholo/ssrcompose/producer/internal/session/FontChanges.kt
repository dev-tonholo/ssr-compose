package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.internal.font.HeldFonts
import kotlin.time.Duration

/** What a session does about a font version change. */
internal sealed interface FontChange {
    data class Switch(val fonts: ConsumerFonts) : FontChange

    data class Refuse(val version: FontBundleVersion) : FontChange
}

/**
 * Turns the font version changes of one session into what to do, each taking one unit of [budget]. Over the limit
 * only the latest change is kept, and it is due when the next window starts. A version is switched to only when it is
 * [held] and in [admitted], the versions an app may introduce. Not safe for concurrent use.
 */
internal class FontChanges(
    private val held: HeldFonts,
    private val admitted: Set<FontBundleVersion>,
    private val budget: TriggerBudget,
) {
    private var waiting: Waiting? = null

    /** What to do now about a change to [version], or null when it has to wait. */
    fun receive(version: FontBundleVersion?): FontChange? {
        waiting = Waiting(version = version)
        return takeDue()
    }

    /** The time left until the waiting change is due, or null when none waits. */
    fun untilDue(): Duration? = waiting?.let { budget.untilNextWindow() }

    /** What to do about the waiting change, given out once, or null when none is due. */
    fun takeDue(): FontChange? {
        val (version) = waiting?.takeIf { budget.tryTake() } ?: return null
        waiting = null
        val fonts = held.consumerFonts(version = version)?.takeIf { version == null || version in admitted }
        return fonts?.let { FontChange.Switch(fonts = it) }
            ?: version?.let { FontChange.Refuse(version = it) }
    }

    private data class Waiting(val version: FontBundleVersion?)
}

/** The fonts of [version], Roboto only when it is null, or null when [version] is not held. */
internal fun HeldFonts.consumerFonts(version: FontBundleVersion?): ConsumerFonts? {
    if (version == null) return ConsumerFonts()
    return familiesOf(version = version)?.let { families -> ConsumerFonts(version = version, families = families) }
}
