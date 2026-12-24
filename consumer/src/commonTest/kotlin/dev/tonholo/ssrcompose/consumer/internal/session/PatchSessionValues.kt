@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent

internal const val PATCH_TEXT_ID = 10
internal const val EXTRA_COMPONENT_ID = 11
internal const val BASE_REVISION = 41L
internal const val DECLINED_REVISION = 42L
internal const val PATCH_REVISION = 43L
internal const val NEXT_PATCH_REVISION = 44L

internal val COMPONENT_NODE = componentNode(id = COMPONENT_ID, name = COMPONENT)
internal val EXTRA_COMPONENT_NODE = componentNode(id = EXTRA_COMPONENT_ID, name = OTHER_COMPONENT)

internal fun text(value: String) = textNode(id = PATCH_TEXT_ID, family = null, text = value)

internal val BASE_DOCUMENT = documentOf(text(value = "Before"), COMPONENT_NODE)

internal fun textPatch(value: String) = DocumentPatch(nodes = listOf(text(value = value)))

/** A session that shows [BASE_DOCUMENT] as [BASE_REVISION] and is done with it. */
internal fun Harness.showBase() {
    deliverScreen(document = BASE_DOCUMENT, revision = BASE_REVISION)
    handleLastFrame()
}

/** Delivers a `ScreenPatch`, after the `Screen` before it is handled. */
internal fun Harness.deliverPatch(
    revision: Long = PATCH_REVISION,
    base: Long = BASE_REVISION,
    content: DocumentPatch = textPatch(value = "After"),
    pending: Boolean = false,
) {
    handleLastFrame()
    offerPatch(revision = revision, base = base, content = content, pending = pending)
}

/** Delivers a `ScreenPatch` without handling the frame before it, so it waits until the session takes it. */
internal fun Harness.offerPatch(
    revision: Long = PATCH_REVISION,
    base: Long = BASE_REVISION,
    content: DocumentPatch = textPatch(value = "After"),
    pending: Boolean = false,
) {
    val patch = ProducerMessage.ScreenPatch(revision = revision, base = base, pending = pending, content = content)
    connection.deliver(message = patch)
    scope.runCurrent()
}

internal fun Harness.refusals(): List<ConsumerMessage.PatchNotApplied> =
    connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.PatchNotApplied>()

internal fun Harness.screenAnswers(): List<ConsumerMessage.ScreenApplied> =
    connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>()
