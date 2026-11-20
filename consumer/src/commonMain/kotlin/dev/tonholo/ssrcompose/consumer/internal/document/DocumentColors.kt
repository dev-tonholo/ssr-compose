package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.graphics.Color
import dev.tonholo.ssrcompose.core.document.DocumentColor

internal fun DocumentColor.toColor(): Color = Color(color = argb.toInt())
