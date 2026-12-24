@file:JvmName("OptionalSlotRunner")

package app.caller

import app.bridge.slots.Sheet

fun sentSlotNames(): String = composeOnce(
    content = { Sheet(title = "a", content = {}) },
    observe = { calls -> calls.single().slots.keys.toString() },
)
