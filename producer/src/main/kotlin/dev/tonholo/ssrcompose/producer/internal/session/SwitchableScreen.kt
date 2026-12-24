package dev.tonholo.ssrcompose.producer.internal.session

/** A screen whose switchers a conversation can set, and the name its reports use. */
internal interface SwitchableScreen {
    val name: String

    /** Selects the variant [variants] has for each switcher node id, all at once. */
    fun select(variants: Map<Int, Int>)
}
