package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

/** How many variants a [DocumentNode.Switcher] can have. */
@InternalSsrComposeApi
public val SWITCHER_VARIANT_COUNT: IntRange = 2..16
