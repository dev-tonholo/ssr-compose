package dev.tonholo.ssrcompose.samples.server.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.producer.ProducerBuilder
import dev.tonholo.ssrcompose.samples.server.TickerEffect
import dev.tonholo.ssrcompose.samples.server.bridge.showcase.CourierMap
import dev.tonholo.ssrcompose.samples.server.bridge.showcase.DeliverySteps
import dev.tonholo.ssrcompose.samples.server.bridge.showcase.OrderCard
import dev.tonholo.ssrcompose.samples.server.bridge.showcase.SHOWCASE_CATALOG_VERSION
import dev.tonholo.ssrcompose.samples.server.delivery.SampleOrder
import dev.tonholo.ssrcompose.samples.server.delivery.StageLabels
import dev.tonholo.ssrcompose.samples.server.delivery.asDollars
import dev.tonholo.ssrcompose.samples.server.delivery.deliveryAt
import dev.tonholo.ssrcompose.samples.server.delivery.orderNumberAt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val SCREEN_NAME = "delivery"
private const val INITIAL_TICK = 0
private const val COURIER_NAME = "Marta"
private const val COURIER_RATING = "4.9"
private val TickPeriod = 1500.milliseconds
private val SideMargin = 20.dp
private val SectionSpacing = 22.dp
private val TopSpacing = 24.dp
private val BottomSpacing = 32.dp

internal fun ProducerBuilder.showcaseCatalog(waitForTick: suspend (Duration) -> Unit) {
    catalog(version = SHOWCASE_CATALOG_VERSION) {
        screen(name = SCREEN_NAME) { DeliveryScreen(waitForTick = waitForTick) }
    }
}

@Composable
private fun DeliveryScreen(waitForTick: suspend (Duration) -> Unit, modifier: Modifier = Modifier) {
    val tick = remember { mutableIntStateOf(value = INITIAL_TICK) }
    var selectedTip by remember(orderNumberAt(tick = tick.intValue)) { mutableStateOf<Int?>(value = null) }
    TickerEffect(waitForTick = waitForTick, period = TickPeriod, onTick = { tick.intValue++ })
    val state = deliveryAt(tick = tick.intValue)
    Box(modifier = modifier.fillMaxSize().background(color = Background)) {
        Column(modifier = Modifier.verticalScroll(state = rememberScrollState())) {
            CourierMap(progress = state.progress)
            Column(
                modifier = Modifier.padding(horizontal = SideMargin).padding(top = TopSpacing, bottom = BottomSpacing),
                verticalArrangement = Arrangement.spacedBy(space = SectionSpacing),
            ) {
                StatusBlock(state = state, modifier = Modifier.fillMaxWidth())
                DeliverySteps(labels = StageLabels, step = state.step)
                CourierRow(name = COURIER_NAME, rating = COURIER_RATING)
                TipChoices(
                    courierName = COURIER_NAME,
                    selectedTip = selectedTip,
                    onSelectedTipChange = { selectedTip = it },
                )
                OrderCard(
                    title = "Your order",
                    subtitle = "${SampleOrder.itemCount} items - ${SampleOrder.totalCents.asDollars()}",
                    content = { OrderLines(order = SampleOrder) },
                )
                OfferCard()
            }
        }
    }
}
