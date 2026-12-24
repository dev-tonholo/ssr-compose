package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.core.document.withEveryComponentMeasured
import dev.tonholo.ssrcompose.core.message.ProducerMessage

/** The documents a fake app holds, so that a test can read a patch as the whole screen it gives. */
@InternalSsrComposeApi
public class FakeDeviceDocuments {
    private var shown: ProducerMessage.Screen? = null
    private var unanswered: ProducerMessage.Screen? = null

    public fun received(screen: ProducerMessage.Screen): ProducerMessage.Screen {
        unanswered = screen
        return screen
    }

    /** [patch] put on the document shown last, which it must start from. */
    public fun received(patch: ProducerMessage.ScreenPatch): ProducerMessage.Screen {
        val base = checkNotNull(value = shown) { "A patch arrived before any screen was shown" }
        check(value = base.revision == patch.base) {
            "A patch from revision ${patch.base} arrived while revision ${base.revision} was shown"
        }
        return received(
            screen = base.copy(
                revision = patch.revision,
                pending = patch.pending,
                content = IndexedDocument.of(document = base.content).patched(patch = patch.content).indexed.document,
            ),
        )
    }

    /** The app answered [revision]. A shown pending document is held in its confirmed form. */
    public fun answered(revision: Long, isShown: Boolean) {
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
