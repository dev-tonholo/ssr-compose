package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.core.document.withEveryComponentMeasured
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.assertEquals

/** The documents a fake app holds, so that a test can read a patch as the whole screen it gives. */
internal class FakeDeviceDocuments {
    private var shown: ProducerMessage.Screen? = null
    private var unanswered: ProducerMessage.Screen? = null

    fun received(screen: ProducerMessage.Screen): ProducerMessage.Screen {
        unanswered = screen
        return screen
    }

    /** [patch] put on the document shown last, which it must start from. */
    fun received(patch: ProducerMessage.ScreenPatch): ProducerMessage.Screen {
        val base = checkNotNull(value = shown) { "A patch arrived before any screen was shown" }
        assertEquals(expected = base.revision, actual = patch.base)
        return received(
            screen = base.copy(
                revision = patch.revision,
                pending = patch.pending,
                content = IndexedDocument.of(document = base.content).patched(patch = patch.content).indexed.document,
            ),
        )
    }

    /** The app answered [revision]. A shown pending document is held in its confirmed form. */
    fun answered(revision: Long, isShown: Boolean) {
        val answered = unanswered?.takeIf { it.revision == revision } ?: return
        unanswered = null
        if (!isShown) return
        shown = if (answered.pending) {
            answered.copy(content = answered.content.withEveryComponentMeasured())
        } else {
            answered
        }
    }
}
