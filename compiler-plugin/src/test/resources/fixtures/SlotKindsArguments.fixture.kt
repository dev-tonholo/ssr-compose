package fixtures.consumer

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.annotation.ConsumerComposable

enum class Tone { Calm, Loud }

@ConsumerComposable
@Composable
fun Picker(
    methodPicker: @Composable (String, Tone) -> Unit,
    totals: @ConsumerComposable @Composable (List<Long>) -> Unit = {},
) {
}
