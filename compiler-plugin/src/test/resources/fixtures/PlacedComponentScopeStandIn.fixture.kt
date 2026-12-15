package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.Immutable
import dev.tonholo.ssrcompose.core.data.DataValue

/**
 * Stand-in for `:consumer`'s `PlacedComponentScope` so `:compiler-plugin` JVM compile tests can compile and run
 * created consumer renderers without depending on the Android-only `:consumer` module.
 */
@Immutable
class PlacedComponentScope(
    val name: String,
    val values: Map<String, DataValue> = emptyMap(),
) {
    fun choice(name: Int): EmptyOverload = error("fixture")

    /** Reads the text value of [name], or fails when it is absent or not text. */
    fun text(name: String): String {
        val value = values[name] as? DataValue.Text
        return checkNotNull(value = value) { "${this.name}.$name needs a text value" }.value
    }

    /** Reads the first entry of [E], which is all the compile tests need from a choice read. */
    inline fun <reified E : Enum<E>> choice(name: String): E = enumValues<E>().first()
}

enum class EmptyOverload

const val OVERLOAD_NAME: Int = 1

/** Reads the first entry of [E] for [name], or null when [E] has no entry. */
inline fun <reified E : Enum<E>> PlacedComponentScope.choiceOrNull(name: String): E? = enumValues<E>().firstOrNull()

fun PlacedComponentScope.choiceOrNull(name: String): String? = name

fun PlacedComponentScope.choiceOrNull(name: Int): EmptyOverload? = null
