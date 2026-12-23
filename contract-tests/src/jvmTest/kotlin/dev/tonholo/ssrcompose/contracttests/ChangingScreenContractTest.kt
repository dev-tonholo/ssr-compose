package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.Test
import kotlin.test.assertTrue

private const val TICKER = "Ticker"
private const val BADGE = "Badge"
private const val SECTION = "Section"
private const val NEWCOMER = "Newcomer"
private const val LABEL = "Label"
private const val CONTENT = "content"
private const val TICK_PARAM = "tick"
private const val LABEL_PARAM = "label"
private const val FIRST_LABEL = "first"
private const val SECOND_LABEL = "second"
private const val SLOT_TEXT = "Server content"
private const val TEXT_SP = 14
private const val WIDTH_DP = 100
private const val HEIGHT_DP = 20
private const val GROWN_HEIGHT_DP = 40

/** Enough screens for any screen to settle, so that one that never does ends the test. */
private const val MAX_SCREENS = 30

class ChangingScreenContractTest {
    @Test
    fun `given a component that always changes, when the screen opens, then it is shown`() {
        // Arrange
        val server = ChangingServer().apply { changing = true }

        // Act
        var shown = false
        var sent = 0
        server.run { screen, recording ->
            screen.drawUntil { recording.shownScreens().isNotEmpty() || recording.screens.size >= MAX_SCREENS }
            shown = recording.shownScreens().isNotEmpty()
            sent = recording.screens.size
        }

        // Assert
        assertTrue(actual = shown, message = "no screen shown after $sent screens")
    }

    @Test
    fun `given a shown screen, when a component enters while another always changes, then it is shown`() {
        // Arrange
        val server = ChangingServer()

        // Act
        val shown = server.shownAfterChange(
            change = { server.hasNewcomer = true },
            isThere = { screen -> screen.component(name = NEWCOMER) != null },
        )

        // Assert
        assertTrue(actual = shown)
    }

    @Test
    fun `given a shown screen, when a component changes once while another always changes, then it is shown`() {
        // Arrange
        val server = ChangingServer()

        // Act
        val shown = server.shownAfterChange(
            change = { server.label = SECOND_LABEL },
            isThere = { screen ->
                screen.component(name = LABEL)?.values?.get(LABEL_PARAM) == DataValue.Text(value = SECOND_LABEL)
            },
        )

        // Assert
        assertTrue(actual = shown)
    }
}

/** A screen whose ticker takes a new value with every screen sent, while [changing]. */
private class ChangingServer {
    var changing by mutableStateOf(value = false)
    var hasNewcomer by mutableStateOf(value = false)
    var label by mutableStateOf(value = FIRST_LABEL)
    private var ticks by mutableIntStateOf(value = 0)

    fun run(block: suspend (ProducerScreen, RecordingConnection) -> Unit) {
        lateinit var recording: RecordingConnection
        runProducerScreen(
            producer = producer { Screen() },
            bindings = bindings(),
            serverSide = { connection ->
                RecordingConnection(
                    delegate = connection,
                    beforeSend = { if (changing) ticks++ },
                ).also { recording = it }
            },
        ) { screen -> block(screen, recording) }
    }

    /** Waits for a first screen that rests, makes [change], and tells whether a screen with it is shown. */
    fun shownAfterChange(change: () -> Unit, isThere: (ProducerMessage.Screen) -> Boolean): Boolean {
        var shown = false
        run { screen, recording ->
            screen.drawUntil { recording.shownScreens().isNotEmpty() }
            val before = recording.screens.size
            Snapshot.withMutableSnapshot {
                changing = true
                change()
                ticks++
            }
            screen.drawUntil {
                recording.shownScreens().any(predicate = isThere) || recording.screens.size >= before + MAX_SCREENS
            }
            shown = recording.shownScreens().any(predicate = isThere)
        }
        return shown
    }

    @Composable
    private fun Screen() {
        val style = TextStyle(fontFamily = LocalConsumer.current.fonts.default, fontSize = TEXT_SP.sp)
        val version = CatalogVersion(value = CATALOG)
        Column {
            ConsumerComponent(
                catalogVersion = version,
                name = TICKER,
                values = mapOf(TICK_PARAM to DataValue.Text(value = ticks.toString())),
            )
            ConsumerComponent(catalogVersion = version, name = BADGE)
            ConsumerComponent(
                catalogVersion = version,
                name = SECTION,
                slots = mapOf(
                    CONTENT to {
                        Column {
                            ScaledBasicText(text = SLOT_TEXT, style = style)
                            ConsumerComponent(catalogVersion = version, name = BADGE)
                        }
                    },
                ),
            )
            ConsumerComponent(
                catalogVersion = version,
                name = LABEL,
                values = mapOf(LABEL_PARAM to DataValue.Text(value = label)),
            )
            if (hasNewcomer) ConsumerComponent(catalogVersion = version, name = NEWCOMER)
        }
    }

    private fun bindings() = ComponentBindings {
        listOf(TICKER, BADGE, NEWCOMER).forEach { name ->
            bind(name = name) { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = HEIGHT_DP.dp)) }
        }
        bind(name = LABEL) { placed ->
            val height = if (placed.text(name = LABEL_PARAM) == FIRST_LABEL) HEIGHT_DP else GROWN_HEIGHT_DP
            Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = height.dp))
        }
        bind(name = SECTION) { placed -> Column { placed.slot(name = CONTENT)() } }
    }
}

private fun ProducerMessage.Screen.component(name: String): DocumentNode.Component? =
    content.root.components().firstOrNull { component -> component.name == name }

private fun DocumentNode.components(): List<DocumentNode.Component> = when (this) {
    is DocumentNode.Box -> children.flatMap { child -> child.components() }
    is DocumentNode.Component -> listOf(this)
    else -> emptyList()
}
