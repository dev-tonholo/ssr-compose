package dev.tonholo.ssrcompose.producer.internal.registry

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion

/**
 * Immutable mapping from [CatalogVersion] to registered screen names and their composable content.
 */
internal class ScreenRegistry(
    screens: Map<CatalogVersion, Map<String, @Composable () -> Unit>>,
) {
    private val screensByVersion: Map<CatalogVersion, Map<String, @Composable () -> Unit>> =
        screens.mapValues { (_, versionScreens) -> versionScreens.toMap() }.toMap()

    /**
     * Returns true when [catalogVersion] has at least one registered screen.
     */
    fun serves(catalogVersion: CatalogVersion): Boolean =
        !screensByVersion[catalogVersion].isNullOrEmpty()

    /**
     * Returns the composable registered under [name] for [catalogVersion], or null when absent.
     */
    fun screen(catalogVersion: CatalogVersion, name: String): (@Composable () -> Unit)? =
        screensByVersion[catalogVersion]?.get(name)
}
