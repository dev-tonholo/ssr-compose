package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.handshake.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

private const val VIEWPORT_DP = 250
private const val CARD_DP = 100
private const val CARDS = 5
private const val SERVER_SCROLL_PX = 600
private const val CONTENT_DP = CARDS * CARD_DP
private const val FIRST_ARGB = 0xFFFF0000u
private const val MIDDLE_ARGB = 0xFF00FF00u
private const val LAST_ARGB = 0xFF0000FFu
private val CARD_COLORS = listOf(FIRST_ARGB) + List(size = CARDS - 2) { MIDDLE_ARGB } + LAST_ARGB

class ScrollContractTest {
    @Test
    fun `given a moved right to left scroll, when the consumer opens it, then it can reach both ends`() = runTest {
        // Arrange
        val producer = producer { MovedCards() }

        // Act
        withSession(producer = producer, layoutDirection = LayoutDirection.Rtl) { session ->
            val shown = session.awaitShown()

            // Assert
            val scroll = assertIs<DocumentNode.Scroll>(value = shown.document.root.children.single())
            assertEquals(expected = CONTENT_DP.toFloat(), actual = scroll.contentWidth)
            assertEquals(expected = (CONTENT_DP - CARD_DP).toFloat(), actual = scroll.cardAt(argb = FIRST_ARGB).x)
            assertEquals(expected = 0f, actual = scroll.cardAt(argb = LAST_ARGB).x)
        }
    }
}

private fun DocumentNode.Scroll.cardAt(argb: UInt): DocumentNode.Box =
    children.filterIsInstance<DocumentNode.Box>()
        .single { card -> card.decoration?.background == DocumentColor(argb = argb) }

@Composable
private fun MovedCards() {
    val moved = rememberScrollState(initial = SERVER_SCROLL_PX)
    Row(modifier = Modifier.width(width = VIEWPORT_DP.dp).horizontalScroll(state = moved)) {
        CARD_COLORS.forEach { argb ->
            Box(modifier = Modifier.size(size = CARD_DP.dp).background(color = Color(color = argb.toInt())))
        }
    }
}
