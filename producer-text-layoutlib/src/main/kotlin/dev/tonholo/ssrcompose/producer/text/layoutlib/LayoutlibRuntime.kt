package dev.tonholo.ssrcompose.producer.text.layoutlib

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import java.io.IOException
import java.net.JarURLConnection
import java.net.URL
import java.nio.file.Path
import java.util.Properties

internal const val LAYOUTLIB_HOME_PROPERTY = "ssrcompose.layoutlib.home"
internal const val BUILD_PROPERTIES = "build.prop"
internal const val DATA_FOLDER = "data"
private const val USER_HOME_PROPERTY = "user.home"
private const val CACHE_FOLDER = ".ssr-compose"
private const val LAYOUTLIB_FOLDER = "layoutlib"
private const val LIBRARIES_FOLDER = "lib64"
private const val VERSION_RESOURCE = "layoutlib.properties"
private const val VERSION_PROPERTY = "version"
private const val MAC_ARM_CLASSIFIER = "mac-arm"
private const val MAC_LIBRARY_SUFFIX = "dylib"
private const val LINUX_LIBRARY_SUFFIX = "so"

/**
 * Returns the layoutlib runtime cache folder, using `ssrcompose.layoutlib.home` when set or
 * `~/.ssr-compose/layoutlib` under `user.home`.
 *
 * @throws IllegalStateException when neither `ssrcompose.layoutlib.home` nor `user.home` is set.
 */
@InternalSsrComposeApi
public fun defaultLayoutlibHome(property: (String) -> String? = System::getProperty): Path {
    property(LAYOUTLIB_HOME_PROPERTY)?.let { return Path.of(it) }
    val userHome = checkNotNull(value = property(USER_HOME_PROPERTY)) { "Missing $USER_HOME_PROPERTY" }
    return Path.of(userHome, CACHE_FOLDER, LAYOUTLIB_FOLDER)
}

/**
 * Starts the classpath's layoutlib runtime, unpacking it under [home] when it is packaged in a jar.
 *
 * @throws IllegalStateException when the runtime cannot be found, unpacked or started.
 */
@InternalSsrComposeApi
public fun startLayoutlibTextEngine(home: Path): TextEngine {
    val runtime = findLayoutlibRuntime(home = home, classLoader = LayoutlibBridge::class.java.classLoader)
    return LayoutlibTextEngine(runtimeRoot = runtime)
}

internal fun findLayoutlibRuntime(home: Path, classLoader: ClassLoader): Path {
    val classifier = layoutlibRuntimeName(os = System.getProperty("os.name"), arch = System.getProperty("os.arch"))
    val suffix = if (classifier == MAC_ARM_CLASSIFIER) MAC_LIBRARY_SUFFIX else LINUX_LIBRARY_SUFFIX
    val nativeFolder = nativeLibraryFolder(classifier)
    val library = "$DATA_FOLDER/$nativeFolder/libandroid_runtime.$suffix"
    val version = layoutlibVersion()
    val resource = checkNotNull(classLoader.getResource(library)) {
        "Add com.android.tools.layoutlib:layoutlib-runtime:$version:$classifier to the runtime classpath"
    }
    return try {
        when (resource.protocol) {
            "file" -> Path.of(library).fold(Path.of(resource.toURI())) { parent, _ -> parent.parent }
            "jar" -> unpackRuntimeJar(resource = resource, home = home, version = version, classifier = classifier)
            else -> error("Cannot read the layoutlib runtime from $resource")
        }
    } catch (failure: IOException) {
        throw IllegalStateException("Cannot read the layoutlib runtime from $resource", failure)
    }
}

internal fun nativeLibraryFolder(classifier: String): String = "$classifier/$LIBRARIES_FOLDER"

private fun unpackRuntimeJar(resource: URL, home: Path, version: String, classifier: String): Path {
    val connection = resource.openConnection() as JarURLConnection
    connection.useCaches = false
    return connection.jarFile.use { jar ->
        unpackLayoutlibRuntime(jar = jar, home = home, version = version, classifier = classifier)
    }
}

private fun layoutlibVersion(): String {
    val properties = Properties()
    val resource = checkNotNull(LayoutlibBridge::class.java.getResourceAsStream(VERSION_RESOURCE)) {
        "Missing $VERSION_RESOURCE for the layoutlib runtime"
    }
    resource.use(properties::load)
    return checkNotNull(properties.getProperty(VERSION_PROPERTY)) { "Missing version in $VERSION_RESOURCE" }
}
