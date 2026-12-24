package fixtures.consumer

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.annotation.ConsumerComposable

object First {
    enum class Style { a, b }
    enum class Mood { a, b }
}

object Second {
    enum class Style { a, c }
    enum class Mood { a, c }
}

@ConsumerComposable
@Composable
fun Clashes(
    content: @Composable (First.Style, Second.Style, First.Mood) -> Unit,
    mood: Second.Mood,
) {
}
