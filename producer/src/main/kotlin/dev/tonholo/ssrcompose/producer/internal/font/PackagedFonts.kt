package dev.tonholo.ssrcompose.producer.internal.font

import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout

/**
 * The packaged fonts every producer of the process shares, and the one text layout that measures with them.
 * A [load] that fails is tried again on the next call.
 */
internal class PackagedFonts(
    textLayout: () -> ServerTextLayout,
    private val loader: () -> HeldFontsLoader,
    load: () -> HeldFonts = { loader().load() },
) {
    private val fonts by lazy(initializer = load)
    private val layoutWithFonts by lazy { textLayout().withFonts(fonts = fonts.engineFonts) }

    fun held(): HeldFonts = fonts

    fun textLayout(): ServerTextLayout = layoutWithFonts

    /** The packaged fonts and the [given] ones. Only the caller holds the given ones. */
    fun heldWith(given: List<GivenFontVersion>): HeldFonts =
        if (given.isEmpty()) held() else loader().loadGiven(given = given, packaged = held())

    /** The layout that measures with [held], which [heldWith] returned. The shared one when nothing was given. */
    fun textLayoutOf(held: HeldFonts): ServerTextLayout =
        if (held === held()) textLayout() else textLayout().withFonts(fonts = held.engineFonts)

    companion object {
        /** The fonts packaged in [resources], loaded into the engine of [runtime] when they are first asked for. */
        fun loadedOn(
            runtime: TextEngineRuntime,
            resources: FontResources = ClassLoaderFontResources(),
        ): PackagedFonts = PackagedFonts(
            textLayout = runtime::textLayout,
            loader = {
                HeldFontsLoader(
                    engine = runtime.engine(),
                    resources = resources,
                    builtInFonts = runtime.fonts(),
                )
            },
        )
    }
}
