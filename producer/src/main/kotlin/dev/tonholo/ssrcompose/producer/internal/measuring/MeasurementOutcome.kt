package dev.tonholo.ssrcompose.producer.internal.measuring

/** What a screen made of one measurement of a report. */
internal enum class MeasurementOutcome {
    /** A size or a slot space Compose cannot hold: ignored, whatever component it names. */
    MeasurementTooLarge,

    /** It names no component of the latest read: ignored. */
    UnknownComponent,

    /** It names a component that changed after the revision the report names: ignored. */
    Stale,

    /** Its component is laid out with it. */
    Applied,

    /** It equals the geometry of its component in the frame the device measured. */
    Confirmed,

    /** Held until the quiet period after the round limit ends. */
    Held,
}
