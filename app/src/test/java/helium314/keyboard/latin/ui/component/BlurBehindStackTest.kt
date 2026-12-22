// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ui.component

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import helium314.keyboard.latin.R
import helium314.keyboard.latin.ui.glass.LocalGlass
import helium314.keyboard.latin.ui.glass.glassLookOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * One dialog shown over another, each window's blur read after each step, as androidx's DialogTest reads a dialog
 * window's blur and shows or closes its dialog by a state:
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui/src/androidDeviceTest/kotlin/androidx/compose/ui/window/DialogTest.kt#dialogTest_blurProperties
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui/src/androidDeviceTest/kotlin/androidx/compose/ui/window/DialogTest.kt#setupDialogTest
 * A View gives no getter for its RenderEffect: the radius read is the one BlurBehind's holder on the view's tag draws.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class BlurBehindStackTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val showLower = mutableStateOf(true)
    private val showUpper = mutableStateOf(false)

    private fun setupDialogTest() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme {
                val glass = glassLookOf(MaterialTheme.colorScheme)
                androidx.compose.runtime.CompositionLocalProvider(LocalGlass provides glass) {
                    var lower by remember { showLower }
                    var upper by remember { showUpper }
                    if (lower) ZoneAlertDialog(onDismissRequest = { lower = false }, confirmButton = {}, text = { Text("lower") })
                    if (upper) ZoneAlertDialog(onDismissRequest = { upper = false }, confirmButton = {}, text = { Text("upper") })
                }
            }
        }
        settle()
    }

    // The held clock moved by hand; waitForIdle on both sides hands a state written by the test to the recomposer, then
    // lets the new window lay out.
    private fun settle() {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(500L)
        rule.waitForIdle()
    }

    private fun window(text: String): View =
        (rule.onNodeWithText(text).fetchSemanticsNode().root as ViewRootForTest).view.rootView

    private fun blurRadius(view: View): Float =
        rule.runOnUiThread<Float> { (view.getTag(R.drawable.ic_stat_keyboard) as BlurBehindHolder?)?.radius() ?: 0f }

    @Test
    fun dialogTest_blurUnderASecondDialog() {
        setupDialogTest()
        val activity = rule.activity.window.decorView
        val lower = window("lower")
        assertTrue(blurRadius(activity) > 0f)
        assertEquals(0f, blurRadius(lower))

        showUpper.value = true
        settle()
        val upper = window("upper")
        assertTrue(blurRadius(lower) > 0f)
        assertTrue(blurRadius(activity) > 0f)
        assertEquals(0f, blurRadius(upper))

        showUpper.value = false
        settle()
        assertEquals(0f, blurRadius(lower))
        assertTrue(blurRadius(activity) > 0f)

        showLower.value = false
        settle()
        assertEquals(0f, blurRadius(activity))
    }
}
