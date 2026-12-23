package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.producer.internal.admission.ProducerCodecs
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry

/**
 * Configures a [Producer] with screens per catalog version, supported contract versions, and limits.
 */
@ProducerDsl
public class ProducerBuilder internal constructor() {
    private val catalogs = mutableMapOf<CatalogVersion, Map<String, @Composable () -> Unit>>()

    private val catalogsInProgress = mutableSetOf<CatalogVersion>()

    /** Contract versions accepted by this producer. Defaults to every version with a built-in codec. */
    public var supportedContractVersions: Set<ContractVersion> = ProducerCodecs.byContractVersion.keys

    /** Per-session limits applied by this producer. */
    public var limits: ProducerLimits = ProducerLimits()

    /**
     * Registers screens for the catalog [version].
     *
     * @throws IllegalArgumentException if [version] is not a valid catalog label or was already registered.
     */
    public fun catalog(version: String, screens: CatalogScope.() -> Unit) {
        val catalogVersion = CatalogVersion(value = version)
        require(value = catalogVersion !in catalogs && catalogVersion !in catalogsInProgress) {
            "Catalog version '${catalogVersion.value}' is already registered."
        }
        catalogsInProgress.add(catalogVersion)
        try {
            catalogs[catalogVersion] = CatalogScope().apply(screens).build()
        } finally {
            catalogsInProgress.remove(catalogVersion)
        }
    }

    internal fun build(fontVersions: Set<FontBundleVersion>): Registration {
        val unsupported = supportedContractVersions - ProducerCodecs.byContractVersion.keys
        require(value = unsupported.isEmpty()) {
            val versions = unsupported.joinToString { version -> version.value.toString() }
            "Unsupported contract versions: $versions."
        }
        return Registration(
            screens = ScreenRegistry(screens = catalogs),
            contractVersions = supportedContractVersions,
            fontVersions = fontVersions,
        )
    }
}
