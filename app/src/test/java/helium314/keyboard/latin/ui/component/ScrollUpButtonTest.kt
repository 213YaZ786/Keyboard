// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The button shown and hidden, as androidx tests an AnimatedVisibility: the main clock advanced past the exit, then the
 * node asserted gone from the tree (no tap, no TalkBack focus). The set-up is GlassEffectsTest's.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/animation/animation/src/androidDeviceTest/kotlin/androidx/compose/animation/AnimatedVisibilityTest.kt#animateVisibilityExpandShrinkTest
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ScrollUpButtonTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val icon = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
    ).build()

    @Test
    fun hiddenButtonLeavesTheTree() {
        val visible = mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                ScrollUpButton(visible = visible.value, icon = icon, onClick = {})
            }
        }
        compose.onNodeWithContentDescription("Back to the top").assertExists()
        visible.value = false
        compose.mainClock.advanceTimeBy(2000L)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Back to the top").assertDoesNotExist()
    }
}
