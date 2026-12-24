@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ProducerMessage

private const val INDENT = "  "

/**
 * What the app bindings read from a message: the screen, the component names, their values and slots, and the
 * texts. Positions and sizes are left out, because the app measures its own components.
 */
internal fun ProducerMessage.contract(): String = when (this) {
    is ProducerMessage.Answered -> "answered ${if (answer is Answer.Accepted) "accepted" else "refused"}"
    is ProducerMessage.ScreenUnavailable -> "unavailable $screen"
    is ProducerMessage.ScreenPatch -> "patch pending=$pending"
    is ProducerMessage.Screen -> (listOf("screen $screen pending=$pending") + content.root.contractLines(indent = ""))
        .joinToString(separator = "\n")
}

private fun DocumentNode.contractLines(indent: String): List<String> = when (this) {
    is DocumentNode.Text -> listOf("${indent}text \"$text\"")
    is DocumentNode.Box -> children.flatMap { it.contractLines(indent = indent) }
    is DocumentNode.Scroll -> children.flatMap { it.contractLines(indent = indent) }
    is DocumentNode.Switcher -> variants.flatten().flatMap { it.contractLines(indent = indent) }
    is DocumentNode.Component -> componentLines(indent = indent)
}

private fun DocumentNode.Component.componentLines(indent: String): List<String> {
    val inner = indent + INDENT
    val valueLines = values.toSortedMap().map { (key, value) -> "${inner}value $key = ${value.describe()}" }
    val slotLines = slots.toSortedMap().flatMap { (key, slot) ->
        listOf("${inner}slot $key") + slot.nodes.flatMap { it.contractLines(indent = inner + INDENT) }
    }
    return listOf("${indent}component $name") + valueLines + slotLines
}

private fun DataValue.describe(): String = when (this) {
    is DataValue.Text -> "text \"$value\""
    is DataValue.WholeNumber -> "whole $value"
    is DataValue.DecimalNumber -> "decimal $value"
    is DataValue.Flag -> "flag $value"
    is DataValue.Choice -> "choice $entry"
    is DataValue.ListValue -> items.joinToString(prefix = "list [", postfix = "]") { it.describe() }
    is DataValue.Bytes -> "bytes ${value.size}"
    DataValue.None -> "none"
}
