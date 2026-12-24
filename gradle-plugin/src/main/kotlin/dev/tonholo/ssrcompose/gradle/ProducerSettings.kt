package dev.tonholo.ssrcompose.gradle

import org.gradle.api.Action
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import javax.inject.Inject

/**
 * Setup of the server project, inside `ssrCompose { producer { } }`.
 */
public abstract class ProducerSettings @Inject constructor(private val objects: ObjectFactory) {
    internal val heldCatalogs: MutableList<HeldCatalogSettings> = mutableListOf()

    /**
     * The name of this module in the packages of its choice enums. When it is not set, it comes from the path of
     * the Gradle project, so `:feature:checkout` gives `feature_checkout` and the root project gives `root`.
     */
    public abstract val moduleName: Property<String>

    /** Declares one held catalog: its [version], the address of its manifest and the package of its bridge. */
    public fun catalog(version: String, action: Action<HeldCatalogSettings>) {
        val settings = objects.newInstance(HeldCatalogSettings::class.java, version)
        action.execute(settings)
        heldCatalogs += settings
    }
}
