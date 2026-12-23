package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.producer.internal.admission.ProducerCodecs
import dev.tonholo.ssrcompose.producer.internal.font.GivenFontVersion
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry

/**
 * Configures a [Producer] with screens per catalog version, fonts, supported contract versions, and limits.
 */
@ProducerDsl
public class ProducerBuilder internal constructor() {
    private val catalogs = mutableMapOf<CatalogVersion, Map<String, @Composable () -> Unit>>()

    private val catalogsInProgress = mutableSetOf<CatalogVersion>()

    private val fontsByVersion = mutableMapOf<FontBundleVersion, GivenFontVersion>()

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

    /**
     * Gives this producer the fonts of the font [version], for a server that has its font files outside the
     * packaged font bundles. Only this producer holds them.
     *
     * The files are checked and loaded when the producer is created, which then throws [IllegalStateException]
     * for one that cannot be used.
     *
     * @throws IllegalArgumentException if [version] is not a valid font version label or was already given, if
     * [families] registers no family, or for what [FontsScope.family] refuses. Creating the producer throws it too
     * when [version] is also packaged.
     */
    public fun fonts(version: String, families: FontsScope.() -> Unit) {
        val fontVersion = FontBundleVersion(value = version)
        val given = FontsScope(version = fontVersion).apply(families).build()
        require(value = fontVersion !in fontsByVersion) {
            "Font version '${fontVersion.value}' is already given."
        }
        fontsByVersion[fontVersion] = given
    }

    internal val givenFonts: List<GivenFontVersion> get() = fontsByVersion.values.toList()

    internal fun build(packagedFontVersions: Set<FontBundleVersion>): Registration {
        val unsupported = supportedContractVersions - ProducerCodecs.byContractVersion.keys
        require(value = unsupported.isEmpty()) {
            val versions = unsupported.joinToString { version -> version.value.toString() }
            "Unsupported contract versions: $versions."
        }
        val twice = fontsByVersion.keys.intersect(packagedFontVersions)
        require(value = twice.isEmpty()) {
            val versions = twice.joinToString { version -> "'${version.value}'" }
            "Font versions given by hand are also packaged: $versions. Give each version in one way only."
        }
        return Registration(
            screens = ScreenRegistry(screens = catalogs),
            contractVersions = supportedContractVersions,
            fontVersions = packagedFontVersions + fontsByVersion.keys,
        )
    }
}
