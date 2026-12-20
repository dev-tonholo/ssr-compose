package dev.tonholo.ssrcompose.samples.server.delivery

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private const val CENTS_IN_DOLLAR = 100

/** One line of the order: [quantity] items of [name] for [priceCents] in all. */
internal data class OrderLine(val quantity: Int, val name: String, val priceCents: Int)

/** What the customer ordered. */
internal data class OrderSummary(val lines: ImmutableList<OrderLine>) {
    val itemCount: Int get() = lines.sumOf { it.quantity }
    val totalCents: Int get() = lines.sumOf { it.priceCents }
}

internal val SampleOrder = OrderSummary(
    lines = persistentListOf(
        OrderLine(quantity = 1, name = "Burrata and basil pizza", priceCents = 1450),
        OrderLine(quantity = 2, name = "Garlic knots", priceCents = 700),
        OrderLine(quantity = 1, name = "Lemon spritz", priceCents = 450),
    ),
)

internal fun Int.asDollars(): String {
    val cents = this % CENTS_IN_DOLLAR
    return "$${this / CENTS_IN_DOLLAR}.${cents.toString().padStart(length = 2, padChar = '0')}"
}
