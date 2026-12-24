package fixtures.consumer

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.annotation.ConsumerComposable

typealias Label = String?

@ConsumerComposable
@Composable
fun Row(
    label: @Composable (Label) -> Unit,
) {
}
