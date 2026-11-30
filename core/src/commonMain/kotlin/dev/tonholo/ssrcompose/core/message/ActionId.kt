package dev.tonholo.ssrcompose.core.message

import kotlin.jvm.JvmInline
import kotlinx.serialization.Serializable

/**
 * A short text the producer assigns to one callback of one placed component.
 * It is unique inside a session and means nothing outside it.
 */
@Serializable
@JvmInline
public value class ActionId(public val value: String)
