package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private const val EXPECTED_STILL_SECONDS = 60
private const val EXPECTED_SCROLL_SECONDS = 30
private const val CUSTOM_STILL_SECONDS = 5
private const val CUSTOM_SCROLL_SECONDS = 7

class BenchmarkPlanTest {
    @Test
    fun `given no extras, when read, then it shows home with the default windows`() {
        // Arrange
        val extras = FakeExtras()

        // Act
        val plan = BenchmarkPlan.from(extras = extras)

        // Assert
        assertEquals(expected = "home", actual = plan.screen)
        assertEquals(expected = "run", actual = plan.label)
        assertEquals(expected = EXPECTED_STILL_SECONDS, actual = plan.stillSeconds)
        assertEquals(expected = EXPECTED_SCROLL_SECONDS, actual = plan.scrollSeconds)
        assertFalse(actual = plan.memoryOnly)
    }

    @Test
    fun `given every extra, when read, then the plan carries them`() {
        // Arrange
        val extras = FakeExtras(
            strings = mapOf(
                BenchmarkPlan.EXTRA_SCREEN to "rows-1000",
                BenchmarkPlan.EXTRA_LABEL to "rows-1000-r2",
            ),
            ints = mapOf(BenchmarkPlan.EXTRA_STILL_SECONDS to CUSTOM_STILL_SECONDS, BenchmarkPlan.EXTRA_SCROLL_SECONDS to CUSTOM_SCROLL_SECONDS),
            booleans = mapOf(BenchmarkPlan.EXTRA_MEMORY_ONLY to true),
        )

        // Act
        val plan = BenchmarkPlan.from(extras = extras)

        // Assert
        assertEquals(
            expected = BenchmarkPlan(
                screen = "rows-1000",
                label = "rows-1000-r2",
                stillSeconds = CUSTOM_STILL_SECONDS,
                scrollSeconds = CUSTOM_SCROLL_SECONDS,
                memoryOnly = true,
            ),
            actual = plan,
        )
    }
}

private class FakeExtras(
    private val strings: Map<String, String> = emptyMap(),
    private val ints: Map<String, Int> = emptyMap(),
    private val booleans: Map<String, Boolean> = emptyMap(),
) : IntentExtras {
    override fun string(key: String) = strings[key]

    override fun int(key: String, default: Int) = ints[key] ?: default

    override fun boolean(key: String, default: Boolean) = booleans[key] ?: default
}
