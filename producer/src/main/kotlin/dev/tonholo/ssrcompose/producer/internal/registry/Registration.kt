package dev.tonholo.ssrcompose.producer.internal.registry

import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.ContractVersion

/**
 * Immutable producer configuration snapshot of served screens, supported contract versions, and held font bundles.
 */
internal class Registration(
    val screens: ScreenRegistry,
    contractVersions: Set<ContractVersion>,
    fontVersions: Set<FontBundleVersion> = emptySet(),
) {
    val contractVersions: Set<ContractVersion> = contractVersions.toSet()
    val fontVersions: Set<FontBundleVersion> = fontVersions.toSet()

    init {
        require(value = this.contractVersions.isNotEmpty()) {
            "Registration requires at least one supported contract version."
        }
    }
}
