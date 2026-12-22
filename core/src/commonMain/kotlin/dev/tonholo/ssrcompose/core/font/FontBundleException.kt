package dev.tonholo.ssrcompose.core.font

/**
 * A file of a font bundle was refused: it is over its size cap, it does not hold what its name says, or it is a font
 * file that a bundle cannot have, such as a variable font.
 */
public class FontBundleException(message: String, cause: Throwable? = null) : Exception(message, cause)
