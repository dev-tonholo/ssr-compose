package dev.tonholo.ssrcompose.producer.load

/** What a fake app tells the harness. Both are called from the session's own coroutine. */
internal interface ClientListener {
    fun onScreen(client: LoadClient, shown: ShownScreen)

    fun onProblem(client: LoadClient, problem: String)
}
