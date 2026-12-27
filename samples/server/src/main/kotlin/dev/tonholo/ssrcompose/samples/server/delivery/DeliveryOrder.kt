package dev.tonholo.ssrcompose.samples.server.delivery

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

internal const val FULL_PROGRESS = 100
private const val NO_PROGRESS = 0
private const val PREPARING_TICKS = 4
private const val PICKED_UP_TICKS = 2
private const val ON_THE_WAY_TICKS = 11
private const val DELIVERED_TICKS = 4
private const val TICKS_TO_DELIVERY = PREPARING_TICKS + PICKED_UP_TICKS + ON_THE_WAY_TICKS
private const val FIRST_ON_THE_WAY_TICK = PREPARING_TICKS + PICKED_UP_TICKS
private const val PICKED_UP_START_PROGRESS = 8
private const val PICKED_UP_END_PROGRESS = 14
private const val ARRIVING_PROGRESS = 96
private const val FULL_WAIT_MINUTES = 14

/** Ticks one order lasts, from preparing until it is delivered and a new order starts. */
internal const val ORDER_CYCLE_TICKS = TICKS_TO_DELIVERY + DELIVERED_TICKS

/** The stages of one order, in the order they happen. */
internal enum class DeliveryStatus(val label: String, val sentence: String) {
    Preparing(label = "Preparing", sentence = "The kitchen is cooking your order."),
    PickedUp(label = "Picked up", sentence = "Marta has your order and is heading out."),
    OnTheWay(label = "On the way", sentence = "Marta is riding to your door."),
    Delivered(label = "Delivered", sentence = "Enjoy your meal. Marta dropped it at your door."),
}

/** The label of each stage, in the order the stages happen. */
internal val StageLabels: ImmutableList<String> = DeliveryStatus.entries.map { it.label }.toImmutableList()

/** What the order looks like at one moment. [progress] goes from 0 to [FULL_PROGRESS] along the route. */
internal data class DeliveryState(
    val status: DeliveryStatus,
    val progress: Int,
    val etaMinutes: Int,
) {
    val sentence: String get() = status.sentence
    val step: Int get() = status.ordinal + 1
}

/** Which order is running [tick] ticks after the first one started, counted from zero. */
internal fun orderNumberAt(tick: Int): Int = tick.floorDiv(ORDER_CYCLE_TICKS)

/** The order [tick] ticks after it started. Orders repeat every [ORDER_CYCLE_TICKS] ticks. */
internal fun deliveryAt(tick: Int): DeliveryState {
    val inOrder = tick.mod(ORDER_CYCLE_TICKS)
    val status = statusAt(tick = inOrder)
    return DeliveryState(
        status = status,
        progress = progressAt(tick = inOrder, status = status),
        etaMinutes = etaAt(tick = inOrder),
    )
}

private fun statusAt(tick: Int): DeliveryStatus = when {
    tick < PREPARING_TICKS -> DeliveryStatus.Preparing
    tick < FIRST_ON_THE_WAY_TICK -> DeliveryStatus.PickedUp
    tick < TICKS_TO_DELIVERY -> DeliveryStatus.OnTheWay
    else -> DeliveryStatus.Delivered
}

private fun progressAt(tick: Int, status: DeliveryStatus): Int = when (status) {
    DeliveryStatus.Preparing -> NO_PROGRESS
    DeliveryStatus.PickedUp -> PICKED_UP_START_PROGRESS +
        (tick - PREPARING_TICKS) * (PICKED_UP_END_PROGRESS - PICKED_UP_START_PROGRESS) / (PICKED_UP_TICKS - 1)
    DeliveryStatus.OnTheWay -> PICKED_UP_END_PROGRESS +
        (tick - FIRST_ON_THE_WAY_TICK + 1) * (ARRIVING_PROGRESS - PICKED_UP_END_PROGRESS) / ON_THE_WAY_TICKS
    DeliveryStatus.Delivered -> FULL_PROGRESS
}

private fun etaAt(tick: Int): Int {
    val ticksLeft = (TICKS_TO_DELIVERY - tick).coerceAtLeast(minimumValue = 0)
    return (ticksLeft * FULL_WAIT_MINUTES + TICKS_TO_DELIVERY - 1) / TICKS_TO_DELIVERY
}
