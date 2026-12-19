// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Theme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

// Point 38, way A: the search field takes the title's place in the floating header, as Material's AppBarWithSearch
// (its screenshot tests draw the bar and its field one in the other's place), and the page under the header does
// not move while the query is empty.
// https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AppBarWithSearch
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class SearchHeaderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun state() {
        initPreview(compose.activity)
        AudioAndHapticFeedbackManager.init(compose.activity)
    }

    private fun draw() {
        compose.activity.setContent {
            Theme(dark = false) {
                Box(Modifier.fillMaxSize()) {
                    SearchScreen<String>(
                        onClickBack = {},
                        title = { Text("Header title") },
                        filteredItems = { emptyList() },
                        itemContent = { Text(it) },
                        content = { SettingsPage { Text("Page", Modifier.testTag("page")) } }
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    // The round magnifier, not the pill's field (which carries the same label for TalkBack).
    private fun magnifier(): SemanticsMatcher =
        hasContentDescription(compose.activity.getString(R.string.label_search_key)) and hasClickAction() and !hasSetTextAction()

    private fun pageTop() = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot.top

    private fun openCloseAt(fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        try {
            draw()
            val closedTop = pageTop()
            compose.onNodeWithText("Header title").assertIsDisplayed()

            compose.onNode(magnifier()).performClick()
            compose.waitForIdle()
            assertEquals(closedTop, pageTop(), 0.5f)
            compose.onNode(hasSetTextAction()).assertIsDisplayed()
            compose.onNode(magnifier()).assertDoesNotExist()
            compose.onNodeWithText("Header title").assertDoesNotExist()

            // the pill's own cross closes it, empty
            compose.onNodeWithContentDescription("Close search").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Header title").assertIsDisplayed()
            compose.onNode(hasSetTextAction()).assertDoesNotExist()
            compose.onNode(magnifier()).assertIsDisplayed()
            assertEquals(closedTop, pageTop(), 0.5f)

            // Back closes the search first
            compose.onNode(magnifier()).performClick()
            compose.waitForIdle()
            compose.onNode(hasSetTextAction()).assertIsDisplayed()
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
            compose.onNodeWithText("Header title").assertIsDisplayed()
            compose.onNode(hasSetTextAction()).assertDoesNotExist()
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    @Test
    fun fieldTakesTheTitlesPlaceAtFontScale1() = openCloseAt(1f)

    @Test
    fun fieldTakesTheTitlesPlaceAtFontScale2() = openCloseAt(2f)
}
