package dev.tonholo.ssrcompose.compiler.producer

import androidx.compose.compiler.plugins.kotlin.ComposePluginRegistrar
import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import dev.tonholo.ssrcompose.catalog.model.Catalog
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.compiler.testing.CompileTestSupport
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.catalog
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.producerOptions
import dev.tonholo.ssrcompose.compiler.testing.TestCatalogs
import java.io.File
import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TwoModuleBridgeTest {
    @Test
    fun `given two modules naming one component, when compiled, then each writes its own bridge class`() {
        // Arrange
        val first = compileModule(moduleName = FIRST_MODULE)

        // Act
        val second = compileModule(moduleName = SECOND_MODULE)

        // Assert
        val firstClasses = bridgeClasses(result = first)
        val secondClasses = bridgeClasses(result = second)
        assertEquals(expected = 1, actual = firstClasses.size)
        assertEquals(expected = 1, actual = secondClasses.size)
        assertTrue(actual = firstClasses.intersect(other = secondClasses).isEmpty())
    }

    @Test
    fun `given a bridge of another module, when a module without the plugin calls it, then it cannot reach it`() {
        // Arrange
        val first = compileModule(moduleName = FIRST_MODULE)

        // Act
        val result = CompileTestSupport(registrars = listOf(ComposePluginRegistrar())).compileSource(
            fileName = CALLER_FILE,
            source = CALLER_SOURCE,
            classpath = listOf(first.outputDirectory),
        )

        // Assert
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        assertTrue(actual = result.messages.contains(INTERNAL_ERROR), message = result.messages)
    }

    @Test
    fun `given two modules on one classpath, when each composes its bridge, then each runs its own bridge`() {
        // Arrange
        val first = compileRunner(moduleName = FIRST_MODULE, callerPackage = FIRST_CALLER, held = CATALOG)
        val second = compileRunner(moduleName = SECOND_MODULE, callerPackage = SECOND_CALLER, held = SECOND_CATALOG)
        val outputs = listOf(first.outputDirectory, second.outputDirectory)
        val loader = URLClassLoader(outputs.map { it.toURI().toURL() }.toTypedArray(), javaClass.classLoader)

        // Act
        val firstVersion = placedVersion(loader = loader, callerPackage = FIRST_CALLER)
        val secondVersion = placedVersion(loader = loader, callerPackage = SECOND_CALLER)

        // Assert
        assertTrue(actual = bridgeClasses(result = first).intersect(bridgeClasses(result = second)).isEmpty())
        assertEquals(expected = CATALOG.version.value, actual = firstVersion)
        assertEquals(expected = SECOND_CATALOG.version.value, actual = secondVersion)
    }

    private fun placedVersion(loader: ClassLoader, callerPackage: String): String =
        loader.loadClass("$callerPackage.$RUNNER_CLASS").getMethod(RUNNER_FUNCTION).invoke(null) as String

    private fun compileRunner(moduleName: String, callerPackage: String, held: Catalog): JvmCompilationResult {
        val result = CompileTestSupport().compileSource(
            fileName = RUNNER_FILE,
            source = runnerSource(callerPackage = callerPackage),
            options = producerOptions(catalog(catalog = held, bridgePackage = BRIDGE_PACKAGE)),
            friendPaths = listOf(producerClasses()),
            moduleName = moduleName,
            fixtures = listOf(TEXT_ENGINE_FIXTURE),
        )
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        return result
    }

    private fun producerClasses(): File =
        File(Class.forName(PRODUCER_CLASS).protectionDomain.codeSource.location.toURI())

    private fun runnerSource(callerPackage: String): String =
        listOf(runnerHeaderSource(callerPackage = callerPackage), runnerFunctionSource())
            .joinToString(separator = SOURCE_PART_SEPARATOR)

    private fun runnerHeaderSource(callerPackage: String): String =
        // language=kotlin
        """
        @file:JvmName("$RUNNER_CLASS")

        package $callerPackage

        import androidx.compose.ui.unit.Density
        import androidx.compose.ui.unit.LayoutDirection
        import app.bridge.$COMPONENT
        import app.fixture.FixtureTextEngine
        import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
        import dev.tonholo.ssrcompose.core.handshake.FontScalePoint
        import dev.tonholo.ssrcompose.producer.internal.hole.holeCalls
        import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
        import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene
        import dev.tonholo.ssrcompose.producer.internal.text.EngineFonts
        import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
        import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
        import kotlinx.coroutines.Dispatchers

        private const val SCENE_WIDTH_PX = 400
        private const val SCENE_HEIGHT_PX = 800
        private const val DEFAULT_DENSITY = 1f
        private const val DEFAULT_FONT_SCALE = 1f
        """.trimIndent()

    private fun runnerFunctionSource(): String =
        // language=kotlin
        """
        fun $RUNNER_FUNCTION(): String = ScreenScene(
            setup = SceneSetup(
                widthPx = SCENE_WIDTH_PX,
                heightPx = SCENE_HEIGHT_PX,
                density = Density(density = DEFAULT_DENSITY, fontScale = DEFAULT_FONT_SCALE),
                layoutDirection = LayoutDirection.Ltr,
            ),
            coroutineContext = Dispatchers.Unconfined,
            textLayout = ServerTextLayout(engine = FixtureTextEngine, fonts = EngineFonts.empty()),
            readScaledTextScene = {
                ScaledTextScene(
                    curve = FontScaleCurve(
                        points = FontScaleCurve.SAMPLED_SIZES.map { sp ->
                            FontScalePoint(sp = sp, dp = sp * DEFAULT_FONT_SCALE)
                        },
                    ),
                    fontScale = DEFAULT_FONT_SCALE,
                )
            },
        ).use { scene ->
            scene.setContent { $COMPONENT(title = "text") }
            scene.render()
            scene.read { roots -> holeCalls(roots = roots).single().catalogVersion.value }
        }
        """.trimIndent()

    private fun compileModule(moduleName: String): JvmCompilationResult {
        val result = CompileTestSupport().compileSource(
            fileName = CALLER_FILE,
            source = CALLER_SOURCE,
            options = producerOptions(catalog(catalog = CATALOG, bridgePackage = BRIDGE_PACKAGE)),
            moduleName = moduleName,
        )
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        return result
    }

    private fun bridgeClasses(result: JvmCompilationResult): Set<String> =
        result.outputDirectory.resolve(BRIDGE_FOLDER).listFiles().orEmpty().mapTo(destination = HashSet()) { it.name }

    private companion object {
        const val COMPONENT = "Alpha"
        const val FIRST_MODULE = "module-one"
        const val SECOND_MODULE = "module-two"
        const val BRIDGE_PACKAGE = "app.bridge"
        const val BRIDGE_FOLDER = "app/bridge"
        const val CALLER_FILE = "Screen.kt"
        const val INTERNAL_ERROR = "it is internal"
        const val FIRST_CALLER = "module.one"
        const val SECOND_CALLER = "module.two"
        const val RUNNER_FILE = "Runner.kt"
        const val TEXT_ENGINE_FIXTURE = "FixtureTextEngine"
        const val RUNNER_CLASS = "ModuleRunner"
        const val RUNNER_FUNCTION = "placedVersion"
        const val PRODUCER_CLASS = "dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene"
        val ALPHA_COMPONENT = ComponentDescriptor(name = COMPONENT, parameters = listOf(TestCatalogs.requiredTitle))
        val CATALOG = TestCatalogs.catalogOf(version = "1", ALPHA_COMPONENT)
        val SECOND_CATALOG = TestCatalogs.catalogOf(version = "2", ALPHA_COMPONENT)

        const val SOURCE_PART_SEPARATOR = "\n\n"

        // language=kotlin
        val CALLER_SOURCE = """
            package module.caller

            import androidx.compose.runtime.Composable
            import app.bridge.$COMPONENT

            @Composable
            fun Screen() {
                $COMPONENT(title = "text")
            }
        """.trimIndent()
    }
}
