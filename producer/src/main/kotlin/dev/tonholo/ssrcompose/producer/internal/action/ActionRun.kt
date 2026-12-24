package dev.tonholo.ssrcompose.producer.internal.action

internal sealed interface ActionRun {
    data object Ran : ActionRun
    data class Failed(val cause: Throwable) : ActionRun
}
