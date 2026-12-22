package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.ui.ImageComposeScene

private val sceneGraphics: Unit by lazy { ImageComposeScene(width = 1, height = 1).close() }

/** The first scene of the process registers the desktop graphics. */
internal actual fun prepareHeadlessGraphics() = sceneGraphics
