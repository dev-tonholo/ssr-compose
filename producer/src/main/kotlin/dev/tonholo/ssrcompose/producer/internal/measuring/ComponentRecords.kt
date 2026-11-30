package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.producer.internal.reader.ComponentInput
import dev.tonholo.ssrcompose.producer.internal.reader.ReadComponent

/**
 * One record per component the latest document of one hosted screen shows. A component in a slot with no space is
 * not in the document, so it has none. Not safe for concurrent use.
 */
internal class ComponentRecords {
    private var records = emptyMap<Int, ComponentRecord>()

    /** The revision of the latest frame that showed a read, or null before the first. */
    var latestRevision: Long? = null
        private set

    /** Whether a component the document shows has no report for what it shows now. */
    val pending: Boolean get() = records.values.any { record -> !record.isMeasured }

    /** Whether a component the document shows has an input that no numbered frame has shown. */
    val hasUnnumberedInput: Boolean get() = records.values.any { record -> !record.isNumbered }

    /** Whether the component [id], showing [input], has a report for it. */
    fun isMeasured(id: Int, input: ComponentInput): Boolean =
        records[id]?.let { record -> record.input == input && record.isMeasured } == true

    /** Takes the [components] of the latest read. */
    fun show(components: List<ReadComponent>) {
        records = components
            .filterNot { component -> component.inUnspacedSlot }
            .associate { component -> component.id to recordOf(component = component) }
    }

    /** The record of the component [id], or null when the document shows none. */
    operator fun get(id: Int): ComponentRecord? = records[id]

    /** Says that the frame numbered [revision] shows the latest read. */
    fun numbered(revision: Long) {
        latestRevision = revision
        records.values.forEach { record -> record.numbered(revision = revision) }
    }

    private fun recordOf(component: ReadComponent): ComponentRecord =
        records[component.id]?.takeIf { record -> record.input == component.input }
            ?: ComponentRecord(input = component.input, hole = component.hole)
}
