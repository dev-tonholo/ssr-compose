package dev.tonholo.ssrcompose.producer

import kotlin.test.Test
import kotlin.test.assertEquals

class RemoteActionTest {
    @Test
    fun `given a lambda as RemoteAction0, when invoked, then it runs`() {
        // Arrange
        var runs = 0
        val action = RemoteAction0 { runs++ }

        // Act
        action()

        // Assert
        assertEquals(expected = 1, actual = runs)
    }

    @Test
    fun `given a lambda as RemoteAction2, when invoked, then it gets both arguments in order`() {
        // Arrange
        val received = mutableListOf<Any>()
        val action = RemoteAction2<String, Int> { first, second ->
            received.addAll(listOf(first, second))
        }

        // Act
        action("first", 2)

        // Assert
        assertEquals(expected = listOf<Any>("first", 2), actual = received)
    }

    @Test
    fun `given a lambda as RemoteAction3, when invoked, then it gets all three in order`() {
        // Arrange
        val received = mutableListOf<Any>()
        val action = RemoteAction3<String, Int, Boolean> { first, second, third ->
            received.addAll(listOf(first, second, third))
        }

        // Act
        action("first", 2, true)

        // Assert
        assertEquals(expected = listOf<Any>("first", 2, true), actual = received)
    }

    @Test
    fun `given a lambda as RemoteAction4, when invoked, then it gets all four in order`() {
        // Arrange
        val received = mutableListOf<Any>()
        val action = RemoteAction4<String, Int, Boolean, Char> { first, second, third, fourth ->
            received.addAll(listOf(first, second, third, fourth))
        }

        // Act
        action("first", 2, true, 'd')

        // Assert
        assertEquals(expected = listOf<Any>("first", 2, true, 'd'), actual = received)
    }
}
