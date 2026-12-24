package dev.tonholo.ssrcompose.producer

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.time.Duration

/** Notable events in producer sessions. Screen names and introductions from apps are untrusted. */
public sealed interface ProducerEvent {
    /**
     * An app is refused with [kind] and optional [introduction]. Its introduction is refused, or, after acceptance, it
     * changes to a font version the producer does not accept, which ends the session. [introduction] then names the
     * version asked for.
     */
    public data class Refused(public val kind: RefusalKind, public val introduction: Introduction?) : ProducerEvent

    /** [screen] placed [component] from [bridge] instead of the session's [session] catalog version. */
    public data class ComponentFromOtherCatalog(
        public val component: String,
        public val screen: String,
        public val session: CatalogVersion,
        public val bridge: CatalogVersion,
    ) : ProducerEvent

    /** An app requests [screen], which is not registered for [catalogVersion]. */
    public data class ScreenNotRegistered(
        public val screen: String,
        public val catalogVersion: CatalogVersion,
    ) : ProducerEvent

    /** A trigger for [action] arrives and [screen] no longer holds that action. */
    public data class TriggerIgnored(public val action: ActionId, public val screen: String) : ProducerEvent

    /** A trigger for [action] on [screen] fails argument validation or conversion. */
    public data class TriggerRefused(public val action: ActionId, public val screen: String) : ProducerEvent

    /** A trigger for [action] on [screen] is dropped: over the callback rate limit, or with too many waiting to run. */
    public data class TriggerDropped(public val action: ActionId, public val screen: String) : ProducerEvent

    /** Running the callback for [action] on [screen] throws [cause]. */
    public data class ActionFailed(
        public val action: ActionId,
        public val screen: String,
        public val cause: Throwable,
    ) : ProducerEvent

    /** [screen] stops because its composition or an effect throws [cause]. */
    public data class ScreenStopped(public val screen: String, public val cause: Throwable) : ProducerEvent

    /** [screen] cannot be sent to the app for [reason]. */
    public data class ScreenNotSendable(public val screen: String, public val reason: String) : ProducerEvent

    /** [screen] exceeds the measuring round limit before its layout settles. */
    public data class LayoutNotSettled(public val screen: String) : ProducerEvent

    /** A message after acceptance is refused for [reason] while [screen] is open, or null if none. */
    public data class MessageRefused(public val screen: String?, public val reason: String) : ProducerEvent

    /**
     * A task for [screen] has held the scene thread for [heldFor], longer than [ProducerLimits.sceneTaskLimit]. The
     * task may still hold it. It is reported once per task.
     */
    public data class SceneThreadHeld(public val screen: String, public val heldFor: Duration) : ProducerEvent
}
