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

/** How to replace a bridge module name that cannot be used. */
public const val SET_ANOTHER_BRIDGE_MODULE_NAME: String =
    "Set another one with producer { moduleName = \"...\" }, or with the compiler option bridgeModule."

/** The error for a bridge module [name] with a character or a word the compiler plugin cannot use. */
public fun unusableBridgeModuleName(name: String): String =
    "The module name '$name' cannot be used. It must hold only a to z, 0 to 9 and _, start with a " +
        "letter, and be neither a Kotlin keyword nor a Windows device name. $SET_ANOTHER_BRIDGE_MODULE_NAME"
