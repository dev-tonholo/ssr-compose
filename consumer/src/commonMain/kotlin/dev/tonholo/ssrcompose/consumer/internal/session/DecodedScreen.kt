package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.internal.document.PatchedDocumentAssembly
import dev.tonholo.ssrcompose.consumer.internal.document.ReconcileResult
import dev.tonholo.ssrcompose.consumer.internal.document.firstFamilyMissingFrom
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.PatchDoesNotFitException
import dev.tonholo.ssrcompose.core.message.BuiltBytes
import dev.tonholo.ssrcompose.core.message.ProducerMessage

/**
 * A received document, ready to be shown or held aside. [changedIds] are the components of a pending one that differ
 * from the document on screen. [builtBytes] are the bytes of the frames it was built from.
 */
internal data class DecodedScreen(
    val result: ReconcileResult,
    val missingFamily: String?,
    val changedIds: Set<Int>,
    val builtBytes: BuiltBytes,
)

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
    (val result, val missingFamily, val changedIds, val builtBytes) = decoded
    if (pending && missingFamily == null) {
        val document = PendingDocument(
            revision = revision,
            applied = result.applied,
            changes = result.changes,
            confirmed = checkNotNull(result.confirmed),
            builtBytes = builtBytes,
            fonts = fonts,
            changedIds = changedIds,
        )
        holdAside(document = document, isPatched = isPatched)
    } else {
        val showing = SessionState.Showing(
            revision = revision,
            applied = result.applied,
            changes = result.changes,
            builtBytes = builtBytes,
            fonts = fonts,
        )
        replace(next = showing, isPatched = isPatched)
    }
    missingFamily?.let { family ->
        replaceWithProblem(problem = SessionState.Problem(problem = ScreenProblem.Mismatch(component = family)))
    }
}

/**
 * Puts [patch], which came in a frame of [frameBytes], on the document of [shown] at [density]. Returns null when it
 * does not fit, or the document would break the size rule of [BuiltBytes].
 */
internal fun patchedScreen(
    shown: SessionState.Showing,
    patch: ProducerMessage.ScreenPatch,
    frameBytes: Int,
    density: Float,
): DecodedScreen? {
    val builtBytes = shown.builtBytes.plusPatch(frameBytes = frameBytes)
    val result = try {
        PatchedDocumentAssembly.takeIf { builtBytes.isWithinLimit }?.assemble(
            held = shown.applied,
            patch = patch.content,
            density = density,
            pending = patch.pending,
        )
    } catch (_: PatchDoesNotFitException) {
        null
    } ?: return null
    return DecodedScreen(
        result = result,
        missingFamily = result.familyMissingAfterPatch(families = shown.fonts?.families?.keys.orEmpty()),
        changedIds = if (patch.pending) {
            result.applied.componentIdsDifferingFrom(shown = shown.applied)
        } else {
            emptySet()
        },
        builtBytes = builtBytes,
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
