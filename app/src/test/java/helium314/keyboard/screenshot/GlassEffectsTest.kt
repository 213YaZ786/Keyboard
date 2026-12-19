// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.screenshot

import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import helium314.keyboard.latin.ui.glass.glassGround
import helium314.keyboard.latin.utils.glassEffects
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.ui.glass.GlassLook
import helium314.keyboard.latin.ui.glass.LocalGlass
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.initPreview
import helium314.keyboard.settings.screens.AppearanceScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Settings > Appearance > Glass effects, turned off then on again on the real page, and read where the user meets it:
 * the keyboard's style (the preference the switch writes, which KeyboardTheme draws) and the settings' own glass (the
 * look Theme provides, null when off). The page is redrawn on each change of the preferences, as SettingsActivity's
 * prefChanged redraws it. Set up as Now in Android's screen tests (a ComponentActivity, the screen set on it):
 * https://github.com/android/nowinandroid/blob/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
 * the switch found and asserted with Compose's test APIs (isToggleable, assertIsOn, assertIsOff),
 * https://developer.android.com/develop/ui/compose/testing/apis
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class GlassEffectsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun glassEffectsBothWays() {
        RuntimeEnvironment.setQualifiers("w411dp-h914dp-420dpi")
        initPreview(compose.activity)
        val prefs = compose.activity.prefs()
        prefs.edit(commit = true) { remove(Settings.PREF_THEME_STYLE) }
        var changes by mutableIntStateOf(0)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> changes++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        var look: GlassLook? = null
        try {
            // SettingsActivity's frame, built once and never rebuilt: Theme, then the Box painting the glass ground. Theme
            // reads the style through glassEffects(), which SettingsActivity's prefChanged recomposes; a ComponentActivity
            // has no prefChanged, so the same counter (the listener above) is read in glassEffects()'s own way.
            compose.setContent {
                val glass = if (changes < 0) false else glassEffects()
                Theme(dark = false, glass = glass) {
                    look = LocalGlass.current
                    Box(Modifier.fillMaxSize().glassGround(LocalGlass.current, MaterialTheme.colorScheme.background)) {
                        AppearanceScreen {}
                    }
                }
            }
            compose.waitForIdle()
            // At first start: the default style is Glass, the settings in glass, the switch on.
            assertEquals(KeyboardTheme.STYLE_GLASS, Defaults.PREF_THEME_STYLE)
            assertNotNull(look)
            compose.onAllNodes(isToggleable()).onFirst().assertIsOn()

            // Off: the keyboard in Rounded, our layout without glass (Material You's keys), the settings without glass.
            compose.onAllNodesWithText("Glass effects").onFirst().performClick()
            compose.waitForIdle()
            assertEquals(KeyboardTheme.STYLE_ROUNDED, prefs.getString(Settings.PREF_THEME_STYLE, null))
            assertTrue(KeyboardTheme.isOwnLayout(prefs.getString(Settings.PREF_THEME_STYLE, null)!!))
            assertNull(look)
            compose.onAllNodes(isToggleable()).onFirst().assertIsOff()

            // On again: back to glass, both.
            compose.onAllNodesWithText("Glass effects").onFirst().performClick()
            compose.waitForIdle()
            assertEquals(KeyboardTheme.STYLE_GLASS, prefs.getString(Settings.PREF_THEME_STYLE, null))
            assertNotNull(look)
            compose.onAllNodes(isToggleable()).onFirst().assertIsOn()

            // A style stored before the switch (HeliBoard's Material, from the style list or a backup) reads as off.
            prefs.edit(commit = true) { putString(Settings.PREF_THEME_STYLE, KeyboardTheme.STYLE_MATERIAL) }
            compose.waitForIdle()
            assertNull(look)
            compose.onAllNodes(isToggleable()).onFirst().assertIsOff()
            // and the switch turns it on
            compose.onAllNodesWithText("Glass effects").onFirst().performClick()
            compose.waitForIdle()
            assertEquals(KeyboardTheme.STYLE_GLASS, prefs.getString(Settings.PREF_THEME_STYLE, null))
            compose.onAllNodes(isToggleable()).onFirst().assertIsOn()

            // The style list is gone: Appearance shows no "Style" row, the icon style stays.
            compose.onAllNodesWithText("Style").assertCountEquals(0)
            compose.onAllNodesWithText("Icon style").onFirst().assertExists()
        } finally {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            prefs.edit(commit = true) { remove(Settings.PREF_THEME_STYLE) }
        }
    }
}
