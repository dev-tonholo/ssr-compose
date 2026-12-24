package dev.tonholo.ssrcompose.compiler.producer

/** Names the package of the choice enums that the module called [bridgeModule] creates for a held catalog. */
internal class BridgeEnumPackageRule(private val bridgeModule: String) {
    fun enumPackageOf(bridgePackage: String): String = "$bridgePackage.$bridgeModule"
}
