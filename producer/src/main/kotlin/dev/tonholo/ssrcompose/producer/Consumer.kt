package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.DeviceContext

/**
 * The connected app of the current session.
 *
 * [device] is state: when the app reports a change, code that reads [device] recomposes and remembered state stays.
 * [fonts] is state too. It holds the fonts of the version the app introduced, or of the one it changed to since.
 */
@Stable
public class Consumer internal constructor(
    device: DeviceContext,
    public val app: AppIdentity,
    public val catalogVersion: CatalogVersion,
    fonts: ConsumerFonts = ConsumerFonts(),
) {
    public var device: DeviceContext by mutableStateOf(value = device)
        internal set

    public var fonts: ConsumerFonts by mutableStateOf(value = fonts)
        internal set
}
