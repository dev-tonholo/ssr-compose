package dev.tonholo.ssrcompose.consumer.testing

import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentReconciler
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.BuiltBytes

private const val UNIT_DENSITY = 1f

internal fun shownFrame(
    revision: Long,
    document: ScreenDocument,
    held: AppliedDocument? = null,
    density: Float = UNIT_DENSITY,
): SessionState.Showing {
    (val applied, val changes) = DocumentReconciler.reconcile(held = held, received = document, density = density)
    return SessionState.Showing(
        revision = revision,
        applied = applied,
        changes = changes,
        builtBytes = BuiltBytes(screen = 0),
    )
}

internal fun pendingFrame(
    revision: Long,
    document: ScreenDocument,
    shown: AppliedDocument? = null,
): PendingDocument {
    (val applied, val changes, val confirmed) = DocumentReconciler.reconcile(
        held = shown,
        received = document,
        density = UNIT_DENSITY,
        pending = true,
    )
    return PendingDocument(
        revision = revision,
        applied = applied,
        changes = changes,
        confirmed = checkNotNull(confirmed),
        builtBytes = BuiltBytes(screen = 0),
        changedIds = applied.componentIdsDifferingFrom(shown = shown),
    )
}
