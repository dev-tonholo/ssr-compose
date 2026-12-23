@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import app.cash.turbine.ReceiveTurbine
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.core.handshake.FontScalePoint
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.LayoutDirection
import dev.tonholo.ssrcompose.core.handshake.Theme
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage

internal val codec = MessageCodec.cbor()
internal val contract = ContractVersion(value = 1)
internal val viewport = Viewport(width = 400f, height = 800f)

internal suspend fun ReceiveTurbine<ByteArray>.message() = codec.decodeProducerMessage(frame = awaitItem())

internal suspend fun Connection.acknowledge(screen: ProducerMessage.Screen, shown: Boolean = true) =
    send(frame = codec.encode(message = ConsumerMessage.ScreenApplied(revision = screen.revision, shown = shown)))

internal fun ProducerMessage.Screen.components() = descendants().filterIsInstance<DocumentNode.Component>().toList()

internal fun ProducerMessage.Screen.descendants(): Sequence<DocumentNode> = content.root.walk()

private fun DocumentNode.walk(): Sequence<DocumentNode> = sequenceOf(this) + when (this) {
    is DocumentNode.Box -> children.asSequence().flatMap { it.walk() }
    is DocumentNode.Scroll -> children.asSequence().flatMap { it.walk() }
    else -> emptySequence()
}

internal fun ProducerMessage.Screen.measurement() = ConsumerMessage.ComponentMeasured(
    revision = revision,
    components = components().map { component ->
        Measurement(id = component.id, width = component.width, height = component.height)
    },
)

internal fun introductionFrame(catalogVersion: CatalogVersion = CatalogVersion(value = "1")) = codec.encodeFirstFrame(
    introduce = ConsumerMessage.Introduce(
        introduction = Introduction(
            contractVersion = contract,
            catalogVersion = catalogVersion,
            app = AppIdentity(version = "1.0.0", variant = "test"),
            device = testDevice(),
        ),
    ),
)

private fun testDevice() = DeviceContext(
    density = 1f,
    screenWidthPx = viewport.width.toInt(),
    screenHeightPx = viewport.height.toInt(),
    theme = Theme.Light,
    language = "en-US",
    fontScale = 1f,
    fontScaleCurve = FontScaleCurve(
        points = FontScaleCurve.SAMPLED_SIZES.map { size -> FontScalePoint(sp = size, dp = size) },
    ),
    layoutDirection = LayoutDirection.Ltr,
)
