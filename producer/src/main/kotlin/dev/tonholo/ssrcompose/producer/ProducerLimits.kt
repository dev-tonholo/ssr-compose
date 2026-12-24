package dev.tonholo.ssrcompose.producer

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Per-session limits for a [Producer].
 *
 * @property callbacksPerSecond Maximum triggers, switches, font changes, and reports of an unreadable frame or a device
 * out of bounds, per second. A switch over it waits for a later second and is not dropped; the waiting ones are merged
 * and count as one. Must be at least 1.
 * @property measuringRounds Maximum extra measuring rounds beyond component nesting depth. Must be at least 0.
 * @property measurementsPerSecond Maximum measurement, viewport and device messages applied per second, where those
 * held back are merged and count as one. Must be at least 1.
 * @property documentBytes Maximum encoded size of a single screen frame in bytes. Must be at least 1.
 * @property sceneTaskLimit Time one task of a screen may hold the scene thread before it is reported with
 * [ProducerEvent.SceneThreadHeld]. Must be above zero.
 */
public class ProducerLimits(
    public val callbacksPerSecond: Int = DEFAULT_CALLBACKS_PER_SECOND,
    public val measuringRounds: Int = DEFAULT_MEASURING_ROUNDS,
    public val measurementsPerSecond: Int = DEFAULT_MEASUREMENTS_PER_SECOND,
    public val documentBytes: Int = DEFAULT_DOCUMENT_BYTES,
    public val sceneTaskLimit: Duration = DEFAULT_SCENE_TASK_LIMIT,
) {
    init {
        require(value = callbacksPerSecond >= MIN_POSITIVE_LIMIT) {
            "callbacksPerSecond must be at least $MIN_POSITIVE_LIMIT, was $callbacksPerSecond."
        }
        require(value = measuringRounds >= MIN_MEASURING_ROUNDS) {
            "measuringRounds must be at least $MIN_MEASURING_ROUNDS, was $measuringRounds."
        }
        require(value = measurementsPerSecond >= MIN_POSITIVE_LIMIT) {
            "measurementsPerSecond must be at least $MIN_POSITIVE_LIMIT, was $measurementsPerSecond."
        }
        require(value = documentBytes >= MIN_POSITIVE_LIMIT) {
            "documentBytes must be at least $MIN_POSITIVE_LIMIT, was $documentBytes."
        }
        require(value = sceneTaskLimit > Duration.ZERO) {
            "sceneTaskLimit must be above zero, was $sceneTaskLimit."
        }
    }

    private companion object {
        const val MIN_POSITIVE_LIMIT = 1
        const val MIN_MEASURING_ROUNDS = 0
        const val DEFAULT_CALLBACKS_PER_SECOND = 100
        const val DEFAULT_MEASURING_ROUNDS = 4
        const val DEFAULT_MEASUREMENTS_PER_SECOND = 30
        const val DEFAULT_DOCUMENT_BYTES = 8_388_608
        val DEFAULT_SCENE_TASK_LIMIT = 1.seconds
    }
}
