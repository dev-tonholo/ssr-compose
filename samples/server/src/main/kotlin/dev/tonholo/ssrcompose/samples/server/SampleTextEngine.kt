package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.startLayoutlibTextEngine
import java.nio.file.Path
import kotlin.time.TimeSource

private const val HOME_PROPERTY = "ssrcompose.layoutlib.home"
private const val USER_HOME_PROPERTY = "user.home"
private const val CACHE_FOLDER = ".ssr-compose"
private const val LAYOUTLIB_FOLDER = "layoutlib"

internal fun sampleLayoutlibHome(property: (String) -> String? = System::getProperty): Path {
    property(HOME_PROPERTY)?.let { return Path.of(it) }
    val userHome = checkNotNull(property(USER_HOME_PROPERTY)) { "no $USER_HOME_PROPERTY" }
    return Path.of(userHome, CACHE_FOLDER, LAYOUTLIB_FOLDER)
}

@OptIn(InternalSsrComposeApi::class)
internal fun startSampleTextEngine(
    home: Path = sampleLayoutlibHome(),
    log: (String) -> Unit = ::println,
): TextEngine {
    val start = TimeSource.Monotonic.markNow()
    val engine = startLayoutlibTextEngine(home = home)
    log("Layoutlib text engine started in ${start.elapsedNow().inWholeMilliseconds} ms")
    return engine
}
