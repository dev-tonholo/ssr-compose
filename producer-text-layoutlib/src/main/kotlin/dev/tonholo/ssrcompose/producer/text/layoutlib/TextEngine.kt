package dev.tonholo.ssrcompose.producer.text.layoutlib

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

/** Measures text the way Android lays it out. Safe to call from several threads. */
@InternalSsrComposeApi
interface TextEngine {
    /**
     * Loads a font from the content of a font file. Keep the result and share it between calls and threads.
     *
     * @throws IllegalArgumentException when [bytes] are empty or not a font the engine can read.
     */
    fun loadFont(bytes: ByteArray): TextFont

    /** Lays [request] out. Its font must come from [loadFont] of this kind of engine. */
    fun measure(request: TextRequest): TextMeasurement

    /** The intrinsic widths of [request]'s text, which no width or line limit changes. */
    fun intrinsics(request: TextRequest): TextIntrinsics
}
