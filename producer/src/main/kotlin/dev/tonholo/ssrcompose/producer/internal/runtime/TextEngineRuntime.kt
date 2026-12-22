package dev.tonholo.ssrcompose.producer.internal.runtime

import dev.tonholo.ssrcompose.producer.internal.text.EngineFonts
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.defaultLayoutlibHome
import dev.tonholo.ssrcompose.producer.text.layoutlib.startLayoutlibTextEngine
import java.io.IOException
import java.net.URISyntaxException
import java.nio.file.DirectoryIteratorException

private const val MINIMUM_JAVA_VERSION = 21

/** Starts the layoutlib text engine once per process and caches startup failures. */
internal class TextEngineRuntime(
    private val javaVersion: () -> Int = { Runtime.version().feature() },
    private val start: () -> TextEngine = { startLayoutlibTextEngine(home = defaultLayoutlibHome()) },
) {
    private val result by lazy { startEngine() }

    fun engine(): TextEngine = result.getOrThrow().engine

    /** The built-in fonts, which the engine has loaded. */
    fun fonts(): EngineFonts = result.getOrThrow().fonts

    fun textLayout(): ServerTextLayout = result.getOrThrow().textLayout

    private fun startEngine(): Result<StartedRuntime> = try {
        checkJavaVersion()
        val engine = start()
        Result.success(value = StartedRuntime(engine = engine, fonts = EngineFonts.bundledRoboto(engine = engine)))
    } catch (failure: IllegalStateException) {
        Result.failure(exception = failure)
    } catch (failure: IllegalArgumentException) {
        startupFailure(cause = failure)
    } catch (failure: IOException) {
        startupFailure(cause = failure)
    } catch (failure: URISyntaxException) {
        startupFailure(cause = failure)
    } catch (failure: DirectoryIteratorException) {
        startupFailure(cause = failure)
    } catch (failure: SecurityException) {
        startupFailure(cause = failure)
    } catch (failure: LinkageError) {
        startupFailure(cause = failure)
    }

    private fun checkJavaVersion() {
        val runningVersion = javaVersion()
        check(value = runningVersion >= MINIMUM_JAVA_VERSION) {
            "The producer requires Java $MINIMUM_JAVA_VERSION or later. Running Java $runningVersion."
        }
    }

    private fun startupFailure(cause: Throwable): Result<StartedRuntime> =
        Result.failure(exception = IllegalStateException("Could not start the layoutlib text engine", cause))

    private class StartedRuntime(val engine: TextEngine, val fonts: EngineFonts) {
        val textLayout = ServerTextLayout(engine = engine, fonts = fonts)
    }
}
