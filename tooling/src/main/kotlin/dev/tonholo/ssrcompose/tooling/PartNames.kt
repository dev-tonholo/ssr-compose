package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.model.PartName

private const val HYPHEN = "-"
private const val ROOT_NAME = "root"
private val ROOT_PATHS = setOf("", ":")
private val OTHER_CHARACTERS = Regex(pattern = "[^a-z0-9]+")

/** The default names of the parts of a catalog, as contracts/catalog-bundle.md, "Part names", says. */
public object PartNames {
    /**
     * The part name of the module at [modulePath], such as `feature-home` for `:feature:home`. The root module,
     * `:` or an empty path, gives `root`.
     *
     * @throws StepException when the path gives no name, one over 64 characters or a Windows device name.
     */
    public fun fromModulePath(modulePath: String): PartName {
        val name = if (modulePath in ROOT_PATHS) {
            ROOT_NAME
        } else {
            modulePath.lowercase().replace(regex = OTHER_CHARACTERS, replacement = HYPHEN).trim { it in HYPHEN }
        }
        return try {
            PartName(value = name)
        } catch (cause: IllegalArgumentException) {
            throw StepException(
                message = "The module $modulePath gives no valid part name: ${cause.message}. " +
                    "Set partName in that module",
                cause = cause,
            )
        }
    }

    /**
     * The name a developer set as [partName], used as it is, or else the name of [modulePath].
     *
     * @throws StepException when [partName] is not a valid part name, or the path gives none.
     */
    public fun of(modulePath: String, partName: String?): PartName {
        if (partName == null) return fromModulePath(modulePath = modulePath)
        return try {
            PartName(value = partName)
        } catch (cause: IllegalArgumentException) {
            throw StepException(
                message = "The part name \"$partName\" of the module $modulePath is not valid: ${cause.message}. " +
                    "Set another partName in that module",
                cause = cause,
            )
        }
    }
}
