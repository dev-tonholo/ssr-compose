package dev.tonholo.ssrcompose.producer.internal.reader

/** Stops a read at the first content the producer cannot send. */
internal class NotSendableException(
    val reason: NotSendableReason,
    cause: Throwable? = null,
    val detail: String? = null,
) : Exception(reason.description, cause)

internal fun refuse(reason: NotSendableReason, cause: Throwable? = null, detail: String? = null): Nothing =
    throw NotSendableException(reason = reason, cause = cause, detail = detail)
