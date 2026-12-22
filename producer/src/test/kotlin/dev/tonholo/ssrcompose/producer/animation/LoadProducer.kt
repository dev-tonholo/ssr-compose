package dev.tonholo.ssrcompose.producer.animation

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.producer.DefaultProducer
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import dev.tonholo.ssrcompose.producer.internal.session.CATALOG
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import dev.tonholo.ssrcompose.producer.internal.session.screenIntroduction
import dev.tonholo.ssrcompose.producer.testing.testServerTextLayout
import kotlinx.coroutines.CoroutineDispatcher

/** A producer of [screens] by name, whose scenes run in [sceneContext]. */
internal fun loadProducer(screens: Map<String, @Composable () -> Unit>, sceneContext: CoroutineDispatcher): Producer =
    DefaultProducer(
        registration = Registration(
            screens = ScreenRegistry(screens = mapOf(CATALOG to screens)),
            contractVersions = setOf(screenIntroduction().contractVersion),
            fontVersions = emptySet(),
        ),
        limits = ProducerLimits(),
        environment = ProducerEnvironment(
            textLayout = testServerTextLayout(),
            codecs = mapOf(screenIntroduction().contractVersion to CODEC),
            sceneContext = sceneContext,
        ),
    )
