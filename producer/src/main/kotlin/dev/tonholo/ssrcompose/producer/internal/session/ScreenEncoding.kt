package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.message.MAX_NESTING_DEPTH
import dev.tonholo.ssrcompose.core.message.MessageCodec

/** Why the whole screen in [encoded] cannot be sent, or null when it can. */
internal fun MessageCodec.refusalFor(encoded: ByteArray, documentBytes: Int): String? = when {
    encoded.size > documentBytes -> "a document larger than $documentBytes bytes"
    isNestedTooDeeply(frame = encoded) ->
        "a document nested deeper than $MAX_NESTING_DEPTH levels; boxes, slots and list values all add levels"
    else -> null
}
