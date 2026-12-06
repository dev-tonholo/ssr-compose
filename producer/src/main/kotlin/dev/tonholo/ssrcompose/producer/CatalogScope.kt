package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.Composable

/**
 * Registers screens for a single catalog version inside [ProducerBuilder.catalog].
 */
@ProducerDsl
public class CatalogScope internal constructor() {
    private val screens = mutableMapOf<String, @Composable () -> Unit>()

    /**
     * Registers [content] under [name] for this catalog version.
     *
     * @throws IllegalArgumentException if [name] was already registered in this catalog version.
     */
    public fun screen(name: String, content: @Composable () -> Unit) {
        require(value = name !in screens) {
            "Screen '$name' is already registered in this catalog version."
        }
        screens[name] = content
    }

    internal fun build(): Map<String, @Composable () -> Unit> = screens.toMap()
}
