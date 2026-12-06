package dev.tonholo.ssrcompose.producer

/**
 * Per-session limits for a [Producer].
 *
 * @property callbacksPerSecond Maximum trigger and unreadable-frame reports acted on per second. Must be at least 1.
 * @property measuringRounds Maximum extra measuring rounds beyond component nesting depth. Must be at least 0.
 * @property measurementsPerSecond Maximum measurement and viewport messages applied per second. Must be at least 1.
 * @property documentBytes Maximum encoded size of a single screen frame in bytes. Must be at least 1.
 */
public class ProducerLimits(
    public val callbacksPerSecond: Int = DEFAULT_CALLBACKS_PER_SECOND,
    public val measuringRounds: Int = DEFAULT_MEASURING_ROUNDS,
    public val measurementsPerSecond: Int = DEFAULT_MEASUREMENTS_PER_SECOND,
    public val documentBytes: Int = DEFAULT_DOCUMENT_BYTES,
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
    }

    private companion object {
        const val MIN_POSITIVE_LIMIT = 1
        const val MIN_MEASURING_ROUNDS = 0
        const val DEFAULT_CALLBACKS_PER_SECOND = 100
        const val DEFAULT_MEASURING_ROUNDS = 4
        const val DEFAULT_MEASUREMENTS_PER_SECOND = 30
        const val DEFAULT_DOCUMENT_BYTES = 8_388_608
    }
}
