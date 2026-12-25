package dev.tonholo.ssrcompose.producer.load

/** What a fake app answers to every update after its first screen. */
internal enum class UpdateAnswer(val label: String) {
    Shown(label = "shown"),
    Waiting(label = "waiting"),
    Declined(label = "declined"),
}
