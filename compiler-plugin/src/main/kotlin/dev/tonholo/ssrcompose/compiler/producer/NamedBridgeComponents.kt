package dev.tonholo.ssrcompose.compiler.producer

import dev.tonholo.ssrcompose.catalog.index.CatalogIndex
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.model.Parameter

/** The components the code of a module names: those that get a bridge, and why the others cannot. */
internal class NamedComponents(
    val created: List<BridgeComponent>,
    val refusals: Map<String, String>,
)

/** Decodes only the components of an index that the code of the module names. */
internal class NamedBridgeComponents(private val classRule: BridgeClassRule) {
    fun of(index: CatalogIndex, named: Set<String>): NamedComponents {
        val names = index.componentNames.filter { name -> name in named }
        val classRefusals = BridgeLimits.classRefusals(componentNames = names, classRule = classRule)
        val components = names.mapNotNull(index::component).map(::mappedComponent)
        val refusals = components.mapNotNull { component ->
            (refusalOf(component = component) ?: classRefusals[component.name])?.let { component.name to it }
        }.toMap()
        return NamedComponents(
            created = components.filterNot { it.name in refusals }.map(::bridgeComponent),
            refusals = refusals,
        )
    }

    private fun mappedComponent(descriptor: ComponentDescriptor): MappedComponent =
        MappedComponent(
            name = descriptor.name,
            parameters = descriptor.parameters.map { it to it.toBridgeMapping() },
        )

    private fun refusalOf(component: MappedComponent): String? =
        unsupportedParameters(component = component)
            ?: BridgeLimits.parameterRefusal(
                componentName = component.name,
                parameterCount = bridgeComponent(component = component).parameters.size,
            )

    private fun unsupportedParameters(component: MappedComponent): String? =
        component.parameters.filter { [_, mapping] -> mapping == ParameterMapping.Refused }
            .takeIf { refused -> refused.isNotEmpty() }
            ?.joinToString(separator = " ") { [parameter, _] ->
                "The composable '${component.name}' cannot get a bridge: its parameter '${parameter.name}' " +
                    "${parameter.shapeDescription()} is not supported yet."
            }

    private fun bridgeComponent(component: MappedComponent): BridgeComponent =
        BridgeComponent(
            name = component.name,
            parameters = component.parameters.mapNotNull { [_, mapping] ->
                (mapping as? ParameterMapping.Made)?.parameter
            },
        )

    private class MappedComponent(
        val name: String,
        val parameters: List<Pair<Parameter, ParameterMapping>>,
    )
}
