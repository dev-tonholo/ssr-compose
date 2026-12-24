package fixtures.consumer

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.annotation.ConsumerComposable
import dev.tonholo.ssrcompose.core.annotation.ProducerComposable

@ConsumerComposable
@Composable
fun Footer(
    content: @ConsumerComposable @ProducerComposable @Composable (String) -> Unit,
) {
}
