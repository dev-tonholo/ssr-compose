package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.LayoutDirection
import dev.tonholo.ssrcompose.core.handshake.Theme
import dev.tonholo.ssrcompose.producer.testing.linearCurve

private const val WIDTH_PX = 1080
private const val HEIGHT_PX = 2340
private const val DENSITY = 3f
private const val FONT_SCALE = 1f

internal val loadViewport = Viewport(width = WIDTH_PX / DENSITY, height = HEIGHT_PX / DENSITY)

/** What the fake app of session [number] says about itself. The number travels in the app's flavor. */
internal fun loadIntroduction(number: Int, contractVersion: ContractVersion): Introduction = Introduction(
    contractVersion = contractVersion,
    catalogVersion = CatalogVersion(value = LOAD_CATALOG),
    app = AppIdentity(version = "1.0.0", variant = "release", flavor = number.toString()),
    device = DeviceContext(
        density = DENSITY,
        screenWidthPx = WIDTH_PX,
        screenHeightPx = HEIGHT_PX,
        theme = Theme.Light,
        language = "en-US",
        fontScale = FONT_SCALE,
        fontScaleCurve = linearCurve(scale = FONT_SCALE),
        layoutDirection = LayoutDirection.Ltr,
    ),
)
