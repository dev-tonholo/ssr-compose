package dev.tonholo.ssrcompose.producer.internal.hole

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComponentHoleTest {
    @Test
    fun `given a hole nothing asked, when it is measured, then intrinsicsAsked is false`() {
        // Arrange
        val hole = ComponentHole()

        // Act
        hole.recordMeasure(isLookingAhead = false)

        // Assert
        assertFalse(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a query then two main measures with no request, when read, then intrinsicsAsked is true`() {
        // Arrange
        val hole = ComponentHole()

        // Act
        hole.recordIntrinsicQuery()
        hole.recordMeasure(isLookingAhead = false)
        hole.recordMeasure(isLookingAhead = false)

        // Assert
        assertTrue(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a query and a request, when the hole is not measured, then intrinsicsAsked is true`() {
        // Arrange
        val hole = ComponentHole()
        hole.recordIntrinsicQuery()

        // Act
        hole.requestMeasure()

        // Assert
        assertTrue(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a query then a request, when a main measure follows, then intrinsicsAsked is false`() {
        // Arrange
        val hole = ComponentHole()
        hole.recordIntrinsicQuery()

        // Act
        hole.requestMeasure()
        hole.recordMeasure(isLookingAhead = false)

        // Assert
        assertFalse(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a query then a request, when only a lookahead measure follows, then intrinsicsAsked is true`() {
        // Arrange
        val hole = ComponentHole()
        hole.recordIntrinsicQuery()

        // Act
        hole.requestMeasure()
        hole.recordMeasure(isLookingAhead = true)

        // Assert
        assertTrue(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a request and a main measure, when a query follows, then intrinsicsAsked is true`() {
        // Arrange
        val hole = ComponentHole()
        hole.recordIntrinsicQuery()
        hole.requestMeasure()
        hole.recordMeasure(isLookingAhead = false)

        // Act
        hole.recordIntrinsicQuery()

        // Assert
        assertTrue(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a request, a query and a main measure, when read, then intrinsicsAsked is true`() {
        // Arrange
        val hole = ComponentHole()
        hole.recordIntrinsicQuery()

        // Act
        hole.requestMeasure()
        hole.recordIntrinsicQuery()
        hole.recordMeasure(isLookingAhead = false)

        // Assert
        assertTrue(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a cleared hole, when a second request comes with no measure, then intrinsicsAsked is false`() {
        // Arrange
        val hole = ComponentHole()
        hole.recordIntrinsicQuery()
        hole.requestMeasure()
        hole.recordMeasure(isLookingAhead = false)

        // Act
        hole.requestMeasure()

        // Assert
        assertFalse(actual = hole.intrinsicsAsked)
    }
}
