package dev.tonholo.ssrcompose.compiler.producer

/** A composable is unplaceable when it has a required slot whose content receives arguments. */
internal object UnplaceableComponent {
    /** Returns the error for [component], or null when the server can place it. */
    fun messageOf(component: BridgeComponent): String? {
        val slots = component.parameters.filter { it.isRequiredSlotWithArguments() }.map { "'${it.name}'" }
        if (slots.isEmpty()) return null
        return "The composable '${component.name}' cannot be placed from the server: its required " +
            "${describe(slots = slots)} arguments, and slots with arguments are not supported yet."
    }

    private fun describe(slots: List<String>): String =
        if (slots.size == 1) {
            "slot ${slots.single()} receives"
        } else {
            "slots ${slots.dropLast(n = 1).joinToString()} and ${slots.last()} receive"
        }

    private fun BridgeParameter.isRequiredSlotWithArguments(): Boolean =
        isRequired && kind is BridgeParameterKind.SlotWithArguments
}
