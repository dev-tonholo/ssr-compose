package dev.tonholo.ssrcompose.compiler.consumer

import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import dev.tonholo.ssrcompose.catalog.fragment.CatalogFragment
import dev.tonholo.ssrcompose.catalog.model.ChoiceList
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.model.Parameter
import dev.tonholo.ssrcompose.catalog.model.SlotAccepts
import dev.tonholo.ssrcompose.compiler.testing.CompileTestSupport
import dev.tonholo.ssrcompose.core.data.ValueKind
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

private const val RECEIVER_SLOT_LOCATION = "SlotKindsReceiver.fixture.kt:9:5"
private const val CONTEXT_SLOT_LOCATION = "SlotKindsContext.fixture.kt:9:5"
private const val NULLABLE_VALUE_LOCATION = "SlotKindsNullableValue.fixture.kt:11:5"
private const val BOTH_ANNOTATIONS_LOCATION = "SlotKindsBothAnnotations.fixture.kt:10:5"
private const val ENUM_CLASH_LOCATION = "SlotKindsEnumClash.fixture.kt:17:5"
private const val FIRST_OF_TWO_CLASHES_LOCATION = "SlotKindsTwoEnumClashes.fixture.kt:19:5"
private const val SECOND_OF_TWO_CLASHES_LOCATION = "SlotKindsTwoEnumClashes.fixture.kt:20:5"

class SlotKindsTest {
    @TempDir
    lateinit var fragmentsDir: File

    private val support: CompileTestSupport = CompileTestSupport()

    @Test
    fun `given a slot that passes values, when compiled, then the fragment records its arguments in order`() {
        // Arrange
        val expected = listOf(
            Parameter.Slot(
                name = "methodPicker",
                accepts = SlotAccepts.Any,
                arguments = listOf(ValueKind.Text, ValueKind.Choice(listName = "Tone")),
                required = true,
            ),
            Parameter.Slot(
                name = "totals",
                accepts = SlotAccepts.Consumer,
                arguments = listOf(ValueKind.ListOf(element = ValueKind.Whole)),
                required = false,
            ),
        )

        // Act
        val result = compile(fixtureName = "SlotKindsArguments")

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        assertEquals(expected = expected, actual = readFragments().single().components.single().parameters)
    }

    @Test
    fun `given a slot that passes an enum, when compiled, then the fragment lists that choice`() {
        // Arrange
        val expected = CatalogFragment(
            source = "fixtures/consumer/SlotKindsEnum.fixture.kt",
            choices = listOf(ChoiceList(name = "Mood", entries = listOf("Happy", "Sad"))),
            components = listOf(
                ComponentDescriptor(
                    name = "Badge",
                    parameters = listOf(
                        Parameter.Slot(
                            name = "content",
                            arguments = listOf(ValueKind.Choice(listName = "Mood")),
                            required = true,
                        ),
                    ),
                ),
            ),
        )

        // Act
        val result = compile(fixtureName = "SlotKindsEnum")

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        assertEquals(expected = listOf(expected), actual = readFragments())
    }

    @Test
    fun `given a slot with a receiver, when compiled, then it fails at the parameter as unsupported`() {
        // Arrange
        val fixtureName = "SlotKindsReceiver"

        // Act
        val result = compile(fixtureName = fixtureName)

        // Assert
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val line = result.errorLines().single()
        assertTrue(actual = line.contains(other = RECEIVER_SLOT_LOCATION), message = result.messages)
        val expectedMessage = "The parameter title of the marked composable Header cannot be described in the " +
            "catalog: its type is not a supported value, choice, list or composable slot"
        assertTrue(actual = line.contains(other = expectedMessage), message = result.messages)
        assertEquals(expected = emptyList(), actual = readFragments())
    }

    @Test
    fun `given a slot with a context parameter, when compiled, then it fails at the parameter as unsupported`() {
        // Arrange
        val fixtureName = "SlotKindsContext"

        // Act
        val result = compile(fixtureName = fixtureName)

        // Assert
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val line = result.errorLines().single()
        assertTrue(actual = line.contains(other = CONTEXT_SLOT_LOCATION), message = result.messages)
        val expectedMessage = "The parameter title of the marked composable Title cannot be described in the " +
            "catalog: its type is not a supported value, choice, list or composable slot"
        assertTrue(actual = line.contains(other = expectedMessage), message = result.messages)
    }

    @Test
    fun `given a slot that passes a nullable value, when compiled, then it fails at the parameter`() {
        // Arrange
        val fixtureName = "SlotKindsNullableValue"

        // Act
        val result = compile(fixtureName = fixtureName)

        // Assert
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val line = result.errorLines().single()
        assertTrue(actual = line.contains(other = NULLABLE_VALUE_LOCATION), message = result.messages)
        val expectedMessage = "The parameter label of the marked composable Row cannot be described in the " +
            "catalog: its slot passes a type that is not text, a whole number, a decimal number, a flag, a choice " +
            "or a list, or is nullable"
        assertTrue(actual = line.contains(other = expectedMessage), message = result.messages)
        assertEquals(expected = emptyList(), actual = readFragments())
    }

    @Test
    fun `given a slot with arguments and both annotations, when compiled, then it fails naming both`() {
        // Arrange
        val fixtureName = "SlotKindsBothAnnotations"

        // Act
        val result = compile(fixtureName = fixtureName)

        // Assert
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val line = result.errorLines().single()
        assertTrue(actual = line.contains(other = BOTH_ANNOTATIONS_LOCATION), message = result.messages)
        val expectedMessage = "The slot content of the marked composable Footer " +
            "has both @ConsumerComposable and @ProducerComposable"
        assertTrue(actual = line.contains(other = expectedMessage), message = result.messages)
        assertEquals(expected = emptyList(), actual = readFragments())
    }

    @Test
    fun `given two slot enums of one name that differ, when compiled, then it fails naming the choice list`() {
        // Arrange
        val fixtureName = "SlotKindsEnumClash"

        // Act
        val result = compile(fixtureName = fixtureName)

        // Assert
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val line = result.errorLines().single()
        assertTrue(actual = line.contains(other = ENUM_CLASH_LOCATION), message = result.messages)
        val expectedMessage = "the choice list Style differs from another enum with the same name"
        assertTrue(actual = line.contains(other = expectedMessage), message = result.messages)
        assertEquals(expected = emptyList(), actual = readFragments())
    }

    @Test
    fun `given a clash next to an enum that clashes later, when compiled, then both clashes are reported`() {
        // Arrange
        val fixtureName = "SlotKindsTwoEnumClashes"

        // Act
        val result = compile(fixtureName = fixtureName)

        // Assert
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val lines = result.errorLines()
        assertEquals(expected = 2, actual = lines.size, message = result.messages)
        assertTrue(actual = lines.first().contains(other = FIRST_OF_TWO_CLASHES_LOCATION), message = result.messages)
        assertTrue(actual = lines.last().contains(other = SECOND_OF_TWO_CLASHES_LOCATION), message = result.messages)
    }

    private fun compile(fixtureName: String) =
        support.compile(
            fixtureName = fixtureName,
            options = FragmentsFolder(directory = fragmentsDir).options(),
        )

    private fun readFragments(): List<CatalogFragment> = FragmentsFolder(directory = fragmentsDir).read()
}
