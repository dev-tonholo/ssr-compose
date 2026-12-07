package dev.tonholo.ssrcompose.producer.internal.session

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class TriggerBudgetTest {
    @Test
    fun `given 100 available takes, when the budget fills, then it renews after one second`() {
        // Arrange
        val time = TestTimeSource()
        val capacity = 100
        val budget = TriggerBudget(perSecond = capacity, timeSource = time)

        // Act
        val initialTakes = List(size = capacity) { budget.tryTake() }
        val overflow = budget.tryTake()
        time += 1.seconds
        val renewedTakes = List(size = capacity) { budget.tryTake() }

        // Assert
        assertTrue(actual = initialTakes.all { it })
        assertFalse(actual = overflow)
        assertTrue(actual = renewedTakes.all { it })
    }

    @Test
    fun `given an idle budget, when first used, then the window lasts a full second`() {
        // Arrange
        val time = TestTimeSource()
        val budget = TriggerBudget(perSecond = 1, timeSource = time)
        time += 500.milliseconds

        // Act
        val first = budget.tryTake()
        time += 999.milliseconds
        val beforeExpiry = budget.tryTake()
        time += 1.milliseconds
        val afterExpiry = budget.tryTake()

        // Assert
        assertTrue(actual = first)
        assertFalse(actual = beforeExpiry)
        assertTrue(actual = afterExpiry)
    }
}
