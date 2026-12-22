package dev.tonholo.ssrcompose.consumer.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainCoroutineDispatcher

/**
 * The desktop main dispatcher. It fails when [Dispatchers.Main] was left on a test dispatcher, because work sent
 * there would never run and the caller would wait forever.
 */
internal fun desktopMain(): MainCoroutineDispatcher {
    check(!isTestMainInstalled()) { "Dispatchers.Main was left on a test dispatcher" }
    return Dispatchers.Main.immediate
}

/** Whether [Dispatchers.Main] is a test dispatcher now. Only a real main dispatcher has its own immediate one. */
internal fun isTestMainInstalled(): Boolean = Dispatchers.Main.immediate == Dispatchers.Main
