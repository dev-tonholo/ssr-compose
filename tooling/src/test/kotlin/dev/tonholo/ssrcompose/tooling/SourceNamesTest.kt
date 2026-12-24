package dev.tonholo.ssrcompose.tooling

import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceNamesTest {
    @TempDir
    lateinit var folder: File

    private fun source(path: String, text: String): File = File(folder, path).apply {
        parentFile.mkdirs()
        writeText(text)
    }

    @Test
    fun `given files with packages, when named, then each name is its package folders and file name`() {
        // Arrange
        val sources = listOf(
            source(path = "main/Banner.kt", text = "package app.home\n"),
            source(path = "main/Root.kt", text = "fun root() = Unit\n"),
            source(path = "main/Fun.kt", text = "package app.`fun`\n"),
            source(path = "main/Spread.kt", text = "package app\n    .home;\n"),
            source(path = "main/Marked.kt", text = """@Deprecated("old") fun packaged() = Unit"""),
            source(path = "main/Notes.java", text = "package app;\n"),
        )

        // Act
        val names = SourceNames.of(sources = sources)

        // Assert
        val expected = setOf("app/home/Banner.kt", "Root.kt", "app/fun/Fun.kt", "app/home/Spread.kt", "Marked.kt")
        assertEquals(expected = expected, actual = names)
    }

    @Test
    fun `given comments and file annotations before the package, when named, then they are skipped`() {
        // Arrange
        val quotes = "\"".repeat(n = 3)
        val headers = mapOf(
            "Nested.kt" to """
                /* package wrong /* nested */ package wrong */
                // package wrong
                package app
            """,
            "Name.kt" to """
                @file:JvmName(")package x")

                package app
            """,
            "List.kt" to """
                @file:[Suppress("]") OptIn(Some::class)]
                package app
            """,
            "Raw.kt" to """
                @file:Suppress(${quotes}a ")
                package x$quotes, "\")")
                package app
            """,
            "Template.kt" to $$$"""
                @file:JvmName("A${")"}")
                package app
            """,
            "Dollars.kt" to $$$"""
                @file:JvmName($$"${")
                package app
            """,
            "Char.kt" to """
                @file : kotlin.Suppress(names = [')'.toString()] /* ) */)
                package app
            """,
            "Script.kt" to "\uFEFF#!/usr/bin/env kotlin\npackage app",
            "Mark.kt" to "\uFEFF@file:JvmMultifileClass package app",
            "Typed.kt" to "@file:Flag<List<Int>>\npackage app",
        ).mapValues { [_, text] -> text.trimIndent() }
        val sources = headers.map { [name, text] -> source(path = name, text = text) }

        // Act
        val names = SourceNames.of(sources = sources)

        // Assert
        assertEquals(expected = headers.keys.map { "app/$it" }.toSet(), actual = names)
    }

    @Test
    fun `given file annotations that compare values, when named, then the package is still found`() {
        // Arrange
        val headers = mapOf(
            "Greater.kt" to "@file:Flag(2 > 1)\npackage app",
            "Less.kt" to "@file:Flag(1 < 2)\npackage app",
        )
        val sources = headers.map { [name, text] -> source(path = name, text = text) }

        // Act
        val names = SourceNames.of(sources = sources)

        // Assert
        assertEquals(expected = headers.keys.map { "app/$it" }.toSet(), actual = names)
    }
}
