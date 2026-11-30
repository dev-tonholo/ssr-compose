package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.RemoteAction1
import dev.tonholo.ssrcompose.producer.testing.OTHER_CATALOG
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.withRenderedScene
import kotlin.test.Test
import kotlin.test.assertEquals

private const val FIRST_COMPONENT = "Header"
private const val SECOND_COMPONENT = "Section"
private const val NESTED_COMPONENT = "PayButton"
private const val SLOT_NAME = "content"
private const val TITLE_KEY = "title"
private const val TITLE_VALUE = "Today"
private const val ACTION_KEY = "onClick"
private val FIRST_CATALOG = CatalogVersion(value = "1.0.0")

class HoleCallTest {
    @Test
    fun `given nested HoleLayouts in a scene, when holeCalls is called, then it returns every hole in document order`() {
        // Arrange
        val tapAction = RemoteAction1<String> {}
        val expected = listOf(
            HoleCall(
                name = FIRST_COMPONENT,
                catalogVersion = FIRST_CATALOG,
                values = emptyMap(),
                actions = emptyMap(),
                slots = emptyMap(),
            ),
            HoleCall(
                name = SECOND_COMPONENT,
                catalogVersion = FIRST_CATALOG,
                values = mapOf(TITLE_KEY to DataValue.Text(value = TITLE_VALUE)),
                actions = emptyMap(),
                slots = mapOf(
                    SLOT_NAME to listOf(
                        HoleCall(
                            name = NESTED_COMPONENT,
                            catalogVersion = OTHER_CATALOG,
                            values = emptyMap(),
                            actions = mapOf(ACTION_KEY to tapAction),
                            slots = emptyMap(),
                        ),
                    ),
                ),
            ),
        )
        val content: @Composable () -> Unit = {
            Column {
                HoleLayout(catalogVersion = FIRST_CATALOG, name = FIRST_COMPONENT)
                HoleLayout(
                    catalogVersion = FIRST_CATALOG,
                    name = SECOND_COMPONENT,
                    values = mapOf(TITLE_KEY to DataValue.Text(value = TITLE_VALUE)),
                    slots = mapOf(
                        SLOT_NAME to {
                            Box {
                                HoleLayout(
                                    catalogVersion = OTHER_CATALOG,
                                    name = NESTED_COMPONENT,
                                    actions = mapOf(ACTION_KEY to tapAction),
                                )
                            }
                        },
                    ),
                )
            }
        }

        // Act
        val actual = withRenderedScene(spec = SceneSpec(), content = content) { scene ->
            scene.read { roots -> holeCalls(roots = roots) }
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }
}
