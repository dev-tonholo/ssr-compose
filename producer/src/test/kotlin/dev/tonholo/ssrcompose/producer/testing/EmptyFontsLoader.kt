package dev.tonholo.ssrcompose.producer.testing

import dev.tonholo.ssrcompose.producer.internal.font.FakeFontResources
import dev.tonholo.ssrcompose.producer.internal.font.HeldFontsLoader

/** A loader with no packaged font bundle, for tests that hold no fonts or give their own. */
internal fun emptyFontsLoader(): HeldFontsLoader =
    HeldFontsLoader(engine = FakeLoadingTextEngine(), resources = FakeFontResources())
