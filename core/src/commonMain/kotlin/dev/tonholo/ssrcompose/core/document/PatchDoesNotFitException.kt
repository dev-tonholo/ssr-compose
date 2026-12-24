package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

/** A patch cannot be put on the document it was applied to. */
@InternalSsrComposeApi
public class PatchDoesNotFitException(message: String) : Exception(message)
