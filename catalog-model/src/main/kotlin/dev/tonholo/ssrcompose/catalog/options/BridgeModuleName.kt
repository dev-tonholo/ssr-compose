package dev.tonholo.ssrcompose.catalog.options

import java.util.Locale

private val OUTSIDE_THE_NAME = Regex(pattern = "[^a-z0-9]+")
private const val SEPARATOR = '_'
private const val ROOT_MODULE_NAME = "root"

/**
 * The name a server module gets from [text], its Gradle path or its Kotlin module name, when none is set. The
 * result can still be a name the compiler refuses, such as one that starts with a digit.
 */
public fun defaultBridgeModuleName(text: String): String =
    text.lowercase(locale = Locale.ROOT)
        .replace(regex = OUTSIDE_THE_NAME, replacement = SEPARATOR.toString())
        .trim(SEPARATOR)
        .ifEmpty { ROOT_MODULE_NAME }
