package dev.tonholo.ssrcompose.producer.internal.font

import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontBundleReader
import dev.tonholo.ssrcompose.producer.internal.text.EngineFonts
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr

/** The content of one font file. A failure calls it [name] and takes its message from [refusal]. */
internal class FontFile(val bytes: ByteArray, val name: String, val refusal: (problem: String) -> String)

internal fun FontFile.unusable(cause: FontBundleException): IllegalStateException =
    IllegalStateException(refusal("$name cannot be used. ${cause.message?.removeSuffix(".")}"), cause)

/** Checks one font file and loads it into [engine], unless it is one of [builtInFonts] or was loaded before. */
internal class FontFileChecks(
    private val engine: TextEngine,
    private val builtInFonts: EngineFonts,
    private val isReadableFont: (ByteArray) -> Boolean,
) {
    fun load(file: FontFile, fingerprint: String, engineFonts: MutableMap<String, TextFont>) {
        try {
            FontBundleReader.requireStaticFont(bytes = file.bytes)
        } catch (cause: FontBundleException) {
            throw file.unusable(cause = cause)
        }
        check(isReadableFont(file.bytes)) {
            file.refusal("${file.name} cannot be read as a font")
        }
        val identity = fontIdentity(fingerprint = fingerprint)
        engineFonts.getOrPut(key = identity) {
            builtInFonts.fontOf(identity = identity) ?: loadIntoEngine(file = file)
        }
    }

    private fun loadIntoEngine(file: FontFile): TextFont = try {
        engine.loadFont(bytes = file.bytes)
    } catch (cause: IllegalArgumentException) {
        val problem = "${file.name} cannot be loaded into the text engine"
        throw IllegalStateException(file.refusal(problem), cause)
    }
}

internal fun isReadableBySkia(bytes: ByteArray): Boolean = Data.makeFromBytes(bytes = bytes).use { data ->
    FontMgr.default.makeFromData(data = data)?.use { true } == true
}
