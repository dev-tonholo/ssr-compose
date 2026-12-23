package dev.tonholo.ssrcompose.core.message.internal

import dev.tonholo.ssrcompose.core.message.MAX_NESTING_DEPTH

private const val UNSIGNED = 0
private const val NEGATIVE = 1
private const val BYTE_STRING = 2
private const val TEXT_STRING = 3
private const val ARRAY = 4
private const val MAP = 5
private const val TAG = 6
private const val SEALED_ITEMS = 2
private const val INDEFINITE = -1
private const val TOO_MANY = -2

/** A sealed value adds one array around its map, which is not a level. */
private const val MAX_OPEN_CONTAINERS = 2 * MAX_NESTING_DEPTH

internal enum class CborFrameProblem { Malformed, TooDeep }

/**
 * Checks, without recursion and before any decoder runs, that [frame] is exactly one CBOR item with no tag, that no
 * length goes past the end of the frame, and that it nests at most [MAX_NESTING_DEPTH] levels. A level is an array
 * or a map, except the array around the name and the map of a sealed value. Such an array holds only those two.
 */
internal fun cborFrameProblem(frame: ByteArray): CborFrameProblem? =
    CborFrameWalk(reader = CborHeadReader(frame = frame)).problem()

private class CborFrameWalk(private val reader: CborHeadReader) {
    private val itemsLeft = IntArray(size = MAX_OPEN_CONTAINERS)
    private val isSealed = BooleanArray(size = MAX_OPEN_CONTAINERS)
    private val endsWithBreak = BooleanArray(size = MAX_OPEN_CONTAINERS)
    private var open = 0
    private var levels = 0

    fun problem(): CborFrameProblem? {
        var problem: CborFrameProblem?
        do {
            problem = nextItem()
        } while (problem == null && open > 0)
        return problem ?: CborFrameProblem.Malformed.takeIf { reader.left > 0 }
    }

    private fun nextItem(): CborFrameProblem? = when {
        !reader.next() -> CborFrameProblem.Malformed
        reader.isBreak -> closeIndefinite()
        reader.major == UNSIGNED || reader.major == NEGATIVE ->
            complete(valid = !reader.isIndefinite && reader.argument >= 0)

        reader.major == ARRAY || reader.major == MAP -> openContainer()
        reader.major == BYTE_STRING || reader.major == TEXT_STRING -> complete(valid = skipString())
        else -> complete(valid = reader.major != TAG && !reader.isIndefinite)
    }

    private fun skipString(): Boolean {
        if (!reader.isIndefinite) return reader.skip(length = reader.argument)
        val major = reader.major
        var hasHead = reader.next()
        while (hasHead && skipChunk(major = major)) {
            hasHead = reader.next()
        }
        return hasHead && reader.isBreak
    }

    private fun skipChunk(major: Int): Boolean =
        reader.major == major && !reader.isIndefinite && reader.skip(length = reader.argument)

    private fun openContainer(): CborFrameProblem? {
        val isArray = reader.major == ARRAY
        val items = declaredItems()
        val canBeSealed = items == INDEFINITE || items >= SEALED_ITEMS
        val sealed = isArray && canBeSealed && startsLikeSealed()
        val addsLevel = !sealed
        return when {
            items == TOO_MANY -> CborFrameProblem.Malformed
            sealed && items != SEALED_ITEMS && items != INDEFINITE -> CborFrameProblem.Malformed
            open == MAX_OPEN_CONTAINERS || addsLevel && levels == MAX_NESTING_DEPTH -> CborFrameProblem.TooDeep
            items == 0 -> complete(valid = true)
            else -> push(items = items, sealed = sealed)
        }
    }

    /** The items the container just read declares, a map entry counting two, or [TOO_MANY] for the bytes left. */
    private fun declaredItems(): Int {
        if (reader.isIndefinite) return INDEFINITE
        val itemsPerEntry = if (reader.major == MAP) 2 else 1
        val declared = reader.argument
        return if (declared in 0..reader.left / itemsPerEntry) declared.toInt() * itemsPerEntry else TOO_MANY
    }

    private fun startsLikeSealed(): Boolean {
        val start = reader.position
        val sealed = reader.next() && reader.major == TEXT_STRING && skipString() &&
            reader.next() && reader.major == MAP
        reader.returnTo(position = start)
        return sealed
    }

    private fun push(items: Int, sealed: Boolean): CborFrameProblem? {
        endsWithBreak[open] = sealed && items == INDEFINITE
        itemsLeft[open] = if (sealed) SEALED_ITEMS else items
        isSealed[open] = sealed
        open++
        if (!sealed) levels++
        return null
    }

    private fun closeIndefinite(): CborFrameProblem? {
        if (open == 0 || itemsLeft[open - 1] != INDEFINITE) return CborFrameProblem.Malformed
        close()
        return complete(valid = true)
    }

    private fun close() {
        open--
        if (!isSealed[open]) levels--
    }

    private fun complete(valid: Boolean): CborFrameProblem? {
        var wellFormed = valid
        while (wellFormed && open > 0 && itemsLeft[open - 1] != INDEFINITE) {
            if (--itemsLeft[open - 1] > 0) break
            wellFormed = !endsWithBreak[open - 1] || reader.next() && reader.isBreak
            if (wellFormed) close()
        }
        return CborFrameProblem.Malformed.takeIf { !wellFormed }
    }
}
