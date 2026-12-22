package dev.tonholo.ssrcompose.producer.testing

import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime
import dev.tonholo.ssrcompose.producer.internal.text.EngineFonts
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine

private val sharedRuntime = TextEngineRuntime()
private val sharedTestLayout: ServerTextLayout by lazy { sharedRuntime.textLayout() }

/** Shared real-engine [ServerTextLayout] for the test JVM. */
internal fun testServerTextLayout(): ServerTextLayout = sharedTestLayout

/** The engine of [testServerTextLayout], which loads the fonts that layout measures with. */
internal fun testTextEngine(): TextEngine = sharedRuntime.engine()

/** Builds a [ServerTextLayout] around [engine] with bundled Roboto or [fonts]. */
internal fun fakeServerTextLayout(
    engine: TextEngine = FakeTextEngine,
    fonts: EngineFonts = EngineFonts.empty(),
): ServerTextLayout = ServerTextLayout(engine = engine, fonts = fonts)
