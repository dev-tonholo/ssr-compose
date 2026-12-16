package dev.tonholo.ssrcompose.producer.text.layoutlib

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

/** What happens to the text past the last line that [TextRequest.maxLines] allows. */
@InternalSsrComposeApi
public enum class TextOverflow {
    Clip,
    Ellipsis,
}
