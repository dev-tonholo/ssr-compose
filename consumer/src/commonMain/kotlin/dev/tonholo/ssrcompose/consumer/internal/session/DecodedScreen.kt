package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.internal.document.PatchedDocumentAssembly
import dev.tonholo.ssrcompose.consumer.internal.document.ReconcileResult
import dev.tonholo.ssrcompose.consumer.internal.document.firstFamilyMissingFrom
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.PatchDoesNotFitException
import dev.tonholo.ssrcompose.core.message.ProducerMessage

/**
 * A received document, ready to be shown or held aside. [changedIds] are the components of a pending one that differ
 * from the document on screen.
 */
internal data class DecodedScreen(val result: ReconcileResult, val missingFamily: String?, val changedIds: Set<Int>)

/**
 * Holds [decoded] aside when it is [pending], else shows it. A missing font family is at once reported as a mismatch.
 * [isPatched] says that a patch made it.
 */
internal fun SessionDocuments.publish(
    revision: Long,
    pending: Boolean,
    decoded: DecodedScreen,
    fonts: AppFonts?,
    isPatched: Boolean = false,
) {
    (val result, val missingFamily, val changedIds) = decoded
    if (pending && missingFamily == null) {
        val document = result.pendingAt(revision = revision, fonts = fonts, changedIds = changedIds)
        holdAside(document = document, isPatched = isPatched)
    } else {
        val showing = result.shownAt(revision = revision, fonts = fonts)
        replace(next = showing, isPatched = isPatched)
    }
    missingFamily?.let { family ->
        replaceWithProblem(problem = SessionState.Problem(problem = ScreenProblem.Mismatch(component = family)))
    }
}

/** Puts [patch] on the document of [shown] at [density], or returns null when it does not fit. */
internal fun patchedScreen(
    shown: SessionState.Showing,
    patch: ProducerMessage.ScreenPatch,
    density: Float,
): DecodedScreen? {
    val result = try {
        PatchedDocumentAssembly.assemble(
            held = shown.applied,
            patch = patch.content,
            density = density,
            pending = patch.pending,
        )
    } catch (_: PatchDoesNotFitException) {
        return null
    }
    return DecodedScreen(
        result = result,
        missingFamily = result.familyMissingAfterPatch(families = shown.fonts?.families?.keys.orEmpty()),
        changedIds = if (patch.pending) {
            result.applied.componentIdsDifferingFrom(shown = shown.applied)
        } else {
            emptySet()
        },
    )
}

/** Walks the whole document only when a changed text names a family that [families] lack. */
private fun ReconcileResult.familyMissingAfterPatch(families: Set<String>): String? {
    val isAnyMissing = changes.changedNodes.any { id ->
        val family = (applied.nodesById[id] as? DocumentNode.Text)?.style?.family
        family != null && family !in families
    }
    return if (isAnyMissing) applied.document.firstFamilyMissingFrom(families = families) else null
}

private fun ReconcileResult.pendingAt(revision: Long, fonts: AppFonts?, changedIds: Set<Int>) = PendingDocument(
    revision = revision,
    applied = applied,
    changes = changes,
    confirmed = checkNotNull(confirmed),
    fonts = fonts,
    changedIds = changedIds,
)

private fun ReconcileResult.shownAt(revision: Long, fonts: AppFonts?) =
    SessionState.Showing(revision = revision, applied = applied, changes = changes, fonts = fonts)
