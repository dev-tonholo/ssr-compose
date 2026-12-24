package dev.tonholo.ssrcompose.producer.internal.session

/** A screen whose switchers a conversation can set, and the name its reports use. */
internal interface SwitchableScreen {
    val name: String

    fun select(switcher: Int, variant: Int)
}
