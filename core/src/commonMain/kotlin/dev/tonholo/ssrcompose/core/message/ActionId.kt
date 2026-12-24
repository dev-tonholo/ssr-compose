package dev.tonholo.ssrcompose.core.message

import kotlin.jvm.JvmInline
import kotlinx.serialization.Serializable

/**
 * A short text the producer assigns to the click of one server node or to one callback of one placed component.
 * It is unique inside a session and means nothing outside it.
 */
@Serializable
@JvmInline
public value class ActionId(public val value: String)
