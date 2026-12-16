package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val REVISION = 5L
private const val INITIAL_CONTEXT = 0L
private const val DENSITY_ONE = 1f

class ReportApplierWindowTest {
    private val window = SendWindow()
    private val applier = ReportApplier(
        records = ComponentRecords(),
        observer = FakeMeasuringObserver(),
        window = window,
    )

    @Test
    fun `given a frame out, when its acknowledgement is applied, then the window has room and no read is owed`() {
        // Arrange
        window.sent(revision = REVISION)

        // Act
        val result = applier.apply(
            events = listOf(MeasuringEvent.Applied(revision = REVISION, shown = true)),
            density = Density(density = DENSITY_ONE),
            measuringContext = INITIAL_CONTEXT,
        )

        // Assert
        assertTrue(actual = window.hasRoom)
        assertFalse(actual = result.needsARead)
    }
}
