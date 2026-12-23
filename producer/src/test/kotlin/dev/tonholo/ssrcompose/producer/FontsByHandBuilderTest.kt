package dev.tonholo.ssrcompose.producer

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

private const val VERSION = "1"
private const val BRAND = "brand"
private const val REGULAR = 400
private const val BOLD = 700
private val BYTES = byteArrayOf(1, 2, 3)

class FontsByHandBuilderTest {
    @Test
    fun `given a version given by hand, when it is given again, then the call fails`() {
        // Arrange
        val builder = ProducerBuilder()
        builder.fonts(version = VERSION) { brand() }

        // Act
        val failure = assertFailsWith<IllegalArgumentException> { builder.fonts(version = VERSION) { brand() } }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "'$VERSION'")
    }

    @Test
    fun `given a family, when its name is given again with another face, then the call fails`() {
        // Arrange
        val builder = ProducerBuilder()

        // Act
        val failure = assertFailsWith<IllegalArgumentException> {
            builder.fonts(version = VERSION) {
                brand()
                family(name = BRAND) { font(bytes = BYTES, weight = BOLD) }
            }
        }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "'$BRAND'")
    }

    @Test
    fun `given a face, when its weight and style are given again, then the call fails`() {
        // Arrange
        val builder = ProducerBuilder()

        // Act
        val failure = assertFailsWith<IllegalArgumentException> {
            builder.fonts(version = VERSION) {
                family(name = BRAND) {
                    font(bytes = BYTES, weight = REGULAR)
                    font(bytes = BYTES, weight = REGULAR)
                }
            }
        }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND)
    }

    @Test
    fun `given a version that is no folder label, when given by hand, then the call fails`() {
        // Arrange
        val builder = ProducerBuilder()

        // Act
        val failure = assertFailsWith<IllegalArgumentException> { builder.fonts(version = "a/b") { brand() } }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "font bundle version")
    }

    @Test
    fun `given the family name default, when given by hand, then the call fails`() {
        // Arrange
        val builder = ProducerBuilder()

        // Act
        val failure = assertFailsWith<IllegalArgumentException> {
            builder.fonts(version = VERSION) {
                family(name = "default") { font(bytes = BYTES, weight = REGULAR) }
            }
        }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "default")
    }

    @Test
    fun `given a weight over 1000, when given by hand, then the call fails`() {
        // Arrange
        val builder = ProducerBuilder()

        // Act
        val failure = assertFailsWith<IllegalArgumentException> {
            builder.fonts(version = VERSION) {
                family(name = BRAND) { font(bytes = BYTES, weight = 1001) }
            }
        }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "1001")
    }

    @Test
    fun `given a fonts block with no family, when configured, then the call fails`() {
        // Arrange
        val builder = ProducerBuilder()

        // Act
        val failure = assertFailsWith<IllegalArgumentException> { builder.fonts(version = VERSION) {} }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "no family")
    }

    @Test
    fun `given a family with no font, when configured, then the call fails`() {
        // Arrange
        val builder = ProducerBuilder()

        // Act
        val failure = assertFailsWith<IllegalArgumentException> {
            builder.fonts(version = VERSION) { family(name = BRAND) {} }
        }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "no font")
    }
}

private fun FontsScope.brand() {
    family(name = BRAND) { font(bytes = BYTES, weight = REGULAR) }
}
