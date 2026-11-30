package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.MAX_MEASUREMENT_DP
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.identifier.MAX_IDENTIFIER_LENGTH

/** The most slots an app component may have, the most parameters a bridge can have. */
private const val MAX_SLOTS_PER_COMPONENT = 118

/** A size the device reports: finite, not negative and at most [MAX_MEASUREMENT_DP] dp. */
internal fun requireMeasure(value: Float, what: String) {
    require(value in 0f..MAX_MEASUREMENT_DP) { "A $what must be from 0 to $MAX_MEASUREMENT_DP dp, was $value" }
}

/** A minimum is at most its maximum; a null maximum is unbounded. */
internal fun requireMinWithinMax(min: Float, max: Float?, what: String) {
    require(max == null || min <= max) { "A $what must be at most its max $max, was $min" }
}

/** At most [MAX_SLOTS_PER_COMPONENT] slots, each named with at most 64 characters. */
internal fun requireSlotSpaces(slots: Map<String, SlotSpace>) {
    require(slots.size <= MAX_SLOTS_PER_COMPONENT) {
        "A measurement holds at most $MAX_SLOTS_PER_COMPONENT slots, was ${slots.size}"
    }
    require(slots.keys.all { name -> name.length <= MAX_IDENTIFIER_LENGTH }) {
        "A slot name has at most $MAX_IDENTIFIER_LENGTH characters"
    }
}

/** A side of the space the app gives a screen: above 0 and at most [MAX_MEASUREMENT_DP] dp. */
internal fun requireViewportSide(value: Float, what: String) {
    require(value > 0f && value <= MAX_MEASUREMENT_DP) {
        "A $what must be above 0 and at most $MAX_MEASUREMENT_DP dp, was $value"
    }
}
