package fixtures.consumer

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.annotation.ConsumerComposable

enum class Mood { Happy, Sad }

typealias Feeling = Mood

@ConsumerComposable
@Composable
fun Badge(
    content: @Composable (Feeling) -> Unit,
) {
}
