package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.defaultLayoutlibHome
import dev.tonholo.ssrcompose.producer.text.layoutlib.startLayoutlibTextEngine
import java.nio.file.Path
import kotlin.time.TimeSource

@OptIn(InternalSsrComposeApi::class)
internal fun startSampleTextEngine(
    home: Path = defaultLayoutlibHome(),
    log: (String) -> Unit = ::println,
): TextEngine {
    val start = TimeSource.Monotonic.markNow()
    val engine = startLayoutlibTextEngine(home = home)
    log("Layoutlib text engine started in ${start.elapsedNow().inWholeMilliseconds} ms")
    return engine
}
