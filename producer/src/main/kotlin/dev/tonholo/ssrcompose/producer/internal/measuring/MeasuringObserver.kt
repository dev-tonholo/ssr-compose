package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.core.message.ActionId

/** What a live screen had to ignore or could not do with what it was given. Each call runs on the scene thread. */
internal interface MeasuringObserver {
    /**
     * A report named the latest revision and an id that is no component of it. Called once for such a report, however
     * many ids it names that way.
     */
    fun onUnknownComponent() = Unit

    /**
     * A measurement held a size or a slot space that Compose cannot hold as constraints at the screen's density, and
     * was ignored on its own. Called once for a report that had any.
     */
    fun onMeasurementTooLarge() = Unit

    /**
     * Measuring rounds reached the limit before the layout settled. The screen sends the latest applied sizes as
     * not pending and holds further reports until quiet.
     */
    fun onLayoutNotSettled() = Unit

    /** A trigger named [action], which no click the screen offers holds now. */
    fun onActionIgnored(action: ActionId) = Unit

    /** The call of [action] failed with [cause], and what it wrote was thrown away. */
    fun onActionFailed(action: ActionId, cause: Throwable) = Unit
}
