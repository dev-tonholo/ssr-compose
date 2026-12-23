package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.TimedSsrScreen
import dev.tonholo.ssrcompose.consumer.internal.session.APP
import dev.tonholo.ssrcompose.consumer.internal.session.CATALOG_VERSION
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.withTimeoutOrNull

private val FRAME_INTERVAL = 16.milliseconds
private val SCREEN_TIMEOUT = 5.seconds

/**
 * Shows a screen that talks over [connection] with [bindings] in a controlled desktop scene at [density], on a
 * dispatcher that posts unless it [resumesAtOnce]. [host] places the screen in the scene.
 */
internal fun runSsrScreen(
    connection: FakeConnection,
    bindings: ComponentBindings = ComponentBindings {},
    density: Float = 1f,
    resumesAtOnce: Boolean = false,
    host: @Composable (@Composable () -> Unit) -> Unit = { content -> content() },
    fonts: @Composable () -> AppFonts? = { null },
    block: suspend TestScope.(ImageComposeScene) -> Unit,
) = runControlledScene(
    density = density,
    resumesAtOnce = resumesAtOnce,
    content = {
        host {
            TimedSsrScreen(
                screen = SCREEN,
                bindings = bindings,
                catalogVersion = CATALOG_VERSION,
                connection = { connection },
                app = APP,
                timing = this,
                fonts = fonts(),
            )
        }
    },
    block = block,
)

/** Draws frames until [done] holds, and tells whether it did before the screen timeout. */
internal suspend fun ImageComposeScene.renderUntil(done: () -> Boolean): Boolean =
    withTimeoutOrNull(timeout = SCREEN_TIMEOUT) {
        do {
            render().close()
            val finished = done()
            if (!finished) delay(duration = FRAME_INTERVAL)
        } while (!finished)
        true
    } ?: false

/** Draws frames until [text] is shown, and tells whether it was before the screen timeout. */
internal suspend fun ImageComposeScene.awaitText(text: String): Boolean = renderUntil { hasText(text = text) }

internal fun ImageComposeScene.hasText(text: String): Boolean =
    semanticsOwners.any { owner -> owner.rootSemanticsNode.containsText(text = text) }

private fun SemanticsNode.containsText(text: String): Boolean =
    config.getOrNull(key = SemanticsProperties.Text).orEmpty().any { shown -> shown.text == text } ||
        children.any { child -> child.containsText(text = text) }

/** The family the shown [text] was laid out with, or null while it is not shown. */
internal fun ImageComposeScene.familyOf(text: String): FontFamily? {
    val results = mutableListOf<TextLayoutResult>()
    semanticsOwners.forEach { owner -> owner.rootSemanticsNode.layOut(text = text, into = results) }
    return results.lastOrNull()?.layoutInput?.style?.fontFamily
}

private fun SemanticsNode.layOut(text: String, into: MutableList<TextLayoutResult>) {
    config.getOrNull(key = SemanticsActions.GetTextLayoutResult)?.action?.invoke(into)
    into.removeAll { result -> result.layoutInput.text.text != text }
    children.forEach { child -> child.layOut(text = text, into = into) }
}
