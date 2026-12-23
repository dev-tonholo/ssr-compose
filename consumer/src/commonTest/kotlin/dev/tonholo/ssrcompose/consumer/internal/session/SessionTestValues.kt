package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.core.handshake.FontScalePoint
import dev.tonholo.ssrcompose.core.handshake.LayoutDirection
import dev.tonholo.ssrcompose.core.handshake.Theme
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage

internal const val SCREEN = "checkout"
internal const val COMPONENT = "Greeting"
internal const val OTHER_COMPONENT = "Banner"
internal const val UNAVAILABLE_REASON = "The screen is resting"
internal const val COMPONENT_ID = 2

internal val CODEC = MessageCodec.cbor()
internal val CONTRACT_VERSION_OF_CODEC = ContractVersion(value = 1)
internal val CATALOG_VERSION = CatalogVersion(value = "3")
internal val APP = AppIdentity(version = "2.4.0", variant = "release", flavor = "play")
internal val DEVICE = DeviceContext(
    density = 2.5f,
    screenWidthPx = 1080,
    screenHeightPx = 2400,
    theme = Theme.Dark,
    language = "pt-BR",
    fontScale = 1f,
    fontScaleCurve = FontScaleCurve(
        points = FontScaleCurve.SAMPLED_SIZES.map { sp -> FontScalePoint(sp = sp, dp = sp) },
    ),
    layoutDirection = LayoutDirection.Ltr,
)
internal val SPACE = Viewport(width = 400f, height = 800f)
internal val ACCEPTED = ProducerMessage.Answered(
    answer = Answer.Accepted(contractVersion = CONTRACT_VERSION_OF_CODEC),
)
internal val DOCUMENT = documentOf(componentNode(id = COMPONENT_ID, name = COMPONENT))
internal val OTHER_DOCUMENT = documentOf(componentNode(id = COMPONENT_ID, name = OTHER_COMPONENT))
