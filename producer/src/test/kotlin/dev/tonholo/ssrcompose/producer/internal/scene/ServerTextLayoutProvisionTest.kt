package dev.tonholo.ssrcompose.producer.internal.scene

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.internal.font.HeldFonts
import dev.tonholo.ssrcompose.producer.internal.font.PackagedFonts
import dev.tonholo.ssrcompose.producer.internal.font.fingerprintedFont
import dev.tonholo.ssrcompose.producer.internal.font.fontIdentity
import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime
import dev.tonholo.ssrcompose.producer.internal.session.screenIntroduction
import dev.tonholo.ssrcompose.producer.internal.session.withClient
import dev.tonholo.ssrcompose.producer.internal.text.LocalScaledTextScene
import dev.tonholo.ssrcompose.producer.internal.text.LocalServerTextLayout
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextMark
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.emptyFontsLoader
import dev.tonholo.ssrcompose.producer.testing.FakeLoadingTextEngine
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.linearCurve
import dev.tonholo.ssrcompose.producer.testing.openTestScene
import dev.tonholo.ssrcompose.producer.testing.testDevice
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextIntrinsics
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextMeasurement
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlinx.coroutines.test.runTest

private const val ROBOTO_FACE_COUNT = 4
private const val GERMAN_LANGUAGE_TAG = "de-DE"

class ServerTextLayoutProvisionTest {
    @Test
    fun `given a producer scene, when composed, then LocalServerTextLayout and scene locale are provided`() {
        // Arrange
        var layout: ServerTextLayout? = null
        var locale: Locale? = null
        val spec = SceneSpec(locale = Locale.GERMANY)

        // Act
        openTestScene(spec = spec) {
            layout = LocalServerTextLayout.current
            locale = LocalScaledTextScene.current?.locale
        }.use { scene -> scene.render() }

        // Assert
        assertNotNull(actual = layout)
        assertEquals(expected = Locale.GERMANY, actual = locale)
    }

    @Test
    fun `given a shared runtime, when two producers open screens, then loadFont runs once per Roboto face and passes session locale`() =
        runTest {
            // Arrange
            var loadCalls = 0
            val engine = object : TextEngine {
                override fun loadFont(bytes: ByteArray): TextFont {
                    loadCalls++
                    return object : TextFont {}
                }

                override fun measure(request: TextRequest): TextMeasurement = error("Unused")

                override fun intrinsics(request: TextRequest): TextIntrinsics = error("Unused")
            }
            val runtime = TextEngineRuntime(start = { engine })
            val observedLayouts = mutableListOf<ServerTextLayout?>()
            val observedLocales = mutableListOf<Locale?>()
            val firstProducer = Producer(
                checkSkiko = {},
                fonts = PackagedFonts(textLayout = runtime::textLayout, loader = ::emptyFontsLoader),
            ) {
                catalog(version = "1") {
                    screen(name = "first") {
                        observedLayouts += LocalServerTextLayout.current
                        observedLocales += LocalScaledTextScene.current?.locale
                    }
                }
            }
            val secondProducer = Producer(
                checkSkiko = {},
                fonts = PackagedFonts(textLayout = runtime::textLayout, loader = ::emptyFontsLoader),
            ) {
                catalog(version = "1") {
                    screen(name = "second") {
                        observedLayouts += LocalServerTextLayout.current
                        observedLocales += LocalScaledTextScene.current?.locale
                    }
                }
            }
            val introduction = Introduction(
                contractVersion = ContractVersion(value = 1),
                catalogVersion = CatalogVersion(value = "1"),
                app = AppIdentity(version = "1.0.0", variant = "release"),
                device = testDevice().copy(language = GERMAN_LANGUAGE_TAG),
            )

            // Act
            withClient(producer = firstProducer, introduction = introduction) { client ->
                client.open(screen = "first")
            }
            withClient(producer = secondProducer, introduction = introduction) { client ->
                client.open(screen = "second")
            }

            // Assert
            assertEquals(expected = ROBOTO_FACE_COUNT, actual = loadCalls)
            assertEquals(expected = 2, actual = observedLayouts.size)
            observedLayouts.forEach { assertNotNull(actual = it) }
            assertEquals(expected = listOf(Locale.GERMANY, Locale.GERMANY), actual = observedLocales)
        }

    @Test
    fun `given held engine fonts, when a screen reads the text layout, then it finds them`() = runTest {
        // Arrange
        val runtime = TextEngineRuntime(start = { FakeLoadingTextEngine() })
        val expected = object : TextFont {}
        val family = FontFamily(
            fingerprintedFont(fingerprint = "ab", weight = FontWeight.Normal, style = FontStyle.Normal) {
                error("unused")
            },
        )
        var layout: ServerTextLayout? = null
        val producer = Producer(
            checkSkiko = {},
            fonts = PackagedFonts(textLayout = runtime::textLayout, loader = ::emptyFontsLoader) {
                HeldFonts(familiesByVersion = emptyMap(), engineFonts = mapOf(fontIdentity("ab") to expected))
            },
        ) {
            catalog(version = "1") { screen(name = "home") { layout = LocalServerTextLayout.current } }
        }

        // Act
        withClient(producer = producer, introduction = screenIntroduction()) { client -> client.open(screen = "home") }

        // Assert
        val request = requireNotNull(layout).requestFor(
            text = "a",
            mark = ScaledTextMark(
                style = TextStyle(fontFamily = family),
                maxLines = 1,
                overflow = TextOverflow.Clip,
                softWrap = false,
            ),
            scene = ScaledTextScene(curve = linearCurve(scale = 1f), fontScale = 1f, locale = Locale.US),
            density = 1f,
            layoutDirection = LayoutDirection.Ltr,
            constraints = Constraints(),
        )
        assertSame(expected = expected, actual = request?.font)
    }
}
