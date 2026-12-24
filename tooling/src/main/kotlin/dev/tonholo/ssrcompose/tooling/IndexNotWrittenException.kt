package dev.tonholo.ssrcompose.tooling

import java.io.IOException

/** Thrown when the index cannot be written. The saved catalog it was made from was read. */
public class IndexNotWrittenException(cause: IOException) : IOException(cause.message, cause)
