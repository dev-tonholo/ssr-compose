package dev.tonholo.ssrcompose.producer.internal.action

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsNode
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.producer.internal.reader.actionIdOf
import dev.tonholo.ssrcompose.producer.internal.reader.clickAction
import dev.tonholo.ssrcompose.producer.internal.selfAndDescendants
import kotlin.coroutines.cancellation.CancellationException

/** The actions of every remote click of the document, the ones it shows now and the ones it does not. */
internal fun ScreenDocument.remoteActions(): Set<ActionId> = root.selfAndDescendants()
    .mapNotNull { node -> (node.click as? Click.Remote)?.action }
    .toSet()

private val DocumentNode.click: Click?
    get() = when (this) {
        is DocumentNode.Box -> click
        is DocumentNode.Text -> click
        is DocumentNode.Scroll,
        is DocumentNode.Switcher,
        is DocumentNode.Component,
        -> null
    }

/** The lambda of [action], or null when it was not offered or no placed node holds it now. */
internal fun findRemoteClick(roots: List<SemanticsNode>, action: ActionId, offered: Set<ActionId>): (() -> Unit)? {
    if (action !in offered) return null
    val node = placedNodes(roots = roots).firstOrNull { actionIdOf(nodeId = it.id) == action }
    return node?.clickAction()?.action?.let { click -> { click() } }
}

/** Runs [call] so that its state writes are kept only when it finishes. */
internal fun runInSnapshot(call: () -> Unit): ActionRun {
    val snapshot = Snapshot.takeMutableSnapshot()
    return try {
        runCatching {
            snapshot.enter(block = call)
            snapshot.apply().check()
        }.fold(
            onSuccess = { ActionRun.Ran },
            onFailure = { cause ->
                if (cause is CancellationException) throw cause
                ActionRun.Failed(cause = cause)
            },
        )
    } finally {
        snapshot.dispose()
    }
}

private fun placedNodes(roots: List<SemanticsNode>): Sequence<SemanticsNode> = sequence {
    val remaining = ArrayDeque(elements = roots)
    while (remaining.isNotEmpty()) {
        val node = remaining.removeLast()
        if (!node.layoutInfo.isPlaced) continue
        yield(node)
        remaining.addAll(elements = node.children)
    }
}
