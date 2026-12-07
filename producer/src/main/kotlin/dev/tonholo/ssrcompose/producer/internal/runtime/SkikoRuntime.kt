package dev.tonholo.ssrcompose.producer.internal.runtime

import java.io.IOException
import org.jetbrains.skiko.Library
import org.jetbrains.skiko.LibraryLoadException
import org.jetbrains.skiko.hostId

/** Loads the native runtime that producer scenes need. */
internal class SkikoRuntime(private val defaultLoad: () -> Unit = { Library.load() }) {
    private val defaultResult by lazy { loadRuntime(load = defaultLoad) }

    fun check() = defaultResult.getOrThrow()

    fun check(load: () -> Unit) = loadRuntime(load = load).getOrThrow()

    private fun loadRuntime(load: () -> Unit) =
        try {
            load()
            Result.success(Unit)
        } catch (failure: LibraryLoadException) {
            missingRuntime(cause = failure)
        } catch (failure: IOException) {
            missingRuntime(cause = failure)
        }

    private fun missingRuntime(cause: Exception) = Result.failure<Unit>(
        IllegalStateException(
            "Could not load Skiko. Add org.jetbrains.skiko:skiko-awt-runtime-$hostId to the runtime classpath.",
            cause,
        ),
    )
}
