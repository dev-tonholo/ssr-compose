package fixtures.consumer

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.annotation.ConsumerComposable

object First {
    enum class Style { a, b }
}

object Second {
    enum class Style { a, c }
}

@ConsumerComposable
@Composable
fun Clash(
    content: @Composable (First.Style, Second.Style) -> Unit,
) {
}
