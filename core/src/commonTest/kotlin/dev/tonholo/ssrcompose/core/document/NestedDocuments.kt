package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage

internal const val HOLDER_ID = 2
private const val FIRST_WRAPPER_ID = 1_000

/**
 * A document whose box [HOLDER_ID] lies under [boxes] boxes and, when [underSwitcher], under one switcher too. A box
 * takes 2 levels and a switcher 3, so any level can be reached.
 */
internal fun holderDocument(
    boxes: Int,
    underSwitcher: Boolean,
    holder: DocumentNode = box(id = HOLDER_ID),
): ScreenDocument {
    val wrapped = (0 until boxes).fold(initial = holder) { inner, index ->
        box(id = FIRST_WRAPPER_ID + index, children = listOf(inner))
    }
    val outer = if (underSwitcher) {
        switcher(id = FIRST_WRAPPER_ID - 1, variants = listOf(listOf(wrapped), emptyList()))
    } else {
        wrapped
    }
    return documentOf(outer)
}

internal fun wholeScreenReads(document: ScreenDocument): Boolean {
    val codec = MessageCodec.cbor()
    val message = ProducerMessage.Screen(screen = "home", revision = 1, pending = false, content = document)
    return try {
        codec.decodeProducerMessage(frame = codec.encode(message = message)) == message
    } catch (_: MessageDecodingException) {
        false
    }
}
